package app.adblocker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.system.OsConstants
import android.util.Log
import app.adblocker.core.Dns
import app.adblocker.core.UdpPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * A VPN that stays on the phone. Only DNS lookups enter it; all other traffic takes its normal path.
 * Lookups for blocked domains are refused, the rest go to the network's own DNS server.
 */
class BlockerService : VpnService() {
    private val app get() = application as App
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val upstream = Upstream({ protect(it) }, { protect(it) })
    private val labels = ConcurrentHashMap<Int, String>()
    private val handler = Handler(Looper.getMainLooper())
    private val reopen = Runnable { openTunnel() }
    private var tunnel: Tunnel? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, link: LinkProperties) {
            upstream.servers = link.dnsServers
        }
    }

    override fun onCreate() {
        super.onCreate()
        // The default network would be this very VPN, so ask for the best one that isn't a VPN.
        val real = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        if (Build.VERSION.SDK_INT >= 31) {
            connectivity.registerBestMatchingNetworkCallback(real, networkCallback, handler)
        } else {
            connectivity.requestNetwork(real, networkCallback)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            app.wantedOn = false
            shutDown()
            return START_NOT_STICKY
        }
        if (prepare(this) != null) { // VPN access was withdrawn before the system restarted us
            stopSelf()
            return START_NOT_STICKY
        }
        showNotification()
        if (intent?.action == ACTION_RELOAD) {
            // Android caches DNS answers for as long as a VPN lives. Let the old one go completely
            // before opening the next, or a newly blocked domain would keep working from that cache.
            closeTunnel()
            handler.postDelayed(reopen, REOPEN_DELAY_MS)
            return START_STICKY
        }
        if (tunnel == null) openTunnel()
        return if (tunnel != null) START_STICKY else START_NOT_STICKY
    }

    private fun closeTunnel() {
        handler.removeCallbacks(reopen)
        tunnel?.close()
        tunnel = null
    }

    private fun openTunnel() {
        handler.removeCallbacks(reopen)
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .addAddress(LOCAL_ADDRESS, 32)
            .addDnsServer(DNS_ADDRESS)
            .addRoute(DNS_ADDRESS, 32) // nothing but DNS goes through the VPN
            .allowFamily(OsConstants.AF_INET6) // otherwise Android would cut off IPv6
            .allowBypass()
            .setMtu(Tunnel.MTU)
            .setMetered(false)
            .setConfigureIntent(openAppIntent())
        for (pkg in app.skippedApps + packageName) {
            try {
                builder.addDisallowedApplication(pkg)
            } catch (_: PackageManager.NameNotFoundException) {
                // Uninstalled since it was switched off.
            }
        }
        val vpn = builder.establish() // null when the user has not granted, or has withdrawn, VPN access
        if (vpn == null) {
            Log.w(TAG, "VPN permission missing")
            shutDown()
            return
        }
        tunnel = Tunnel(vpn, ::answer).also { it.start() }
        running = true
        app.wantedOn = true
    }

    private fun answer(packet: UdpPacket): ByteArray? {
        if (packet.destinationPort != 53) return null
        val query = packet.payload
        val question = Dns.parseQuery(query) ?: return null
        val blocked = app.filter.isBlocked(question.name)
        RequestLog.add(question.name, appName(packet), blocked)
        if (blocked) return Dns.emptyReply(query, question, Dns.NXDOMAIN)
        return upstream.resolve(query, question) ?: Dns.emptyReply(query, question, Dns.SERVFAIL)
    }

    /** The app that made this lookup, when Android can tell us. */
    private fun appName(packet: UdpPacket): String? {
        val uid = try {
            connectivity.getConnectionOwnerUid(
                OsConstants.IPPROTO_UDP,
                InetSocketAddress(InetAddress.getByAddress(packet.source), packet.sourcePort),
                InetSocketAddress(InetAddress.getByAddress(packet.destination), packet.destinationPort),
            )
        } catch (_: SecurityException) {
            return null
        }
        if (uid < FIRST_APP_UID) return null
        return labels.getOrPut(uid) {
            val pkg = packageManager.getPackagesForUid(uid)?.firstOrNull() ?: return null
            try {
                packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                pkg
            }
        }
    }

    /** Another VPN took over, or the user turned this one off in system settings. */
    override fun onRevoke() {
        app.wantedOn = false
        shutDown()
    }

    private fun shutDown() {
        running = false
        closeTunnel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        connectivity.unregisterNetworkCallback(networkCallback)
        running = false
        closeTunnel()
        super.onDestroy()
    }

    private fun showNotification() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel), NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, BlockerService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(getString(R.string.notification))
            .setContentIntent(openAppIntent())
            .addAction(Notification.Action.Builder(null, getString(R.string.turn_off), stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(1, notification)
        }
    }

    private fun openAppIntent() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val TAG = "AdBlocker"
        private const val CHANNEL = "status"
        private const val ACTION_STOP = "app.adblocker.STOP"
        private const val ACTION_RELOAD = "app.adblocker.RELOAD"
        private const val LOCAL_ADDRESS = "10.111.222.1"
        private const val DNS_ADDRESS = "10.111.222.2"
        private const val FIRST_APP_UID = 10_000
        private const val REOPEN_DELAY_MS = 500L

        @Volatile var running = false
            private set

        fun start(context: Context) {
            context.startForegroundService(Intent(context, BlockerService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, BlockerService::class.java).setAction(ACTION_STOP))
        }

        /** Applies a changed app list or domain choice, both of which need the VPN to be reopened. */
        fun reload(context: Context) {
            if (running) context.startService(Intent(context, BlockerService::class.java).setAction(ACTION_RELOAD))
        }
    }
}
