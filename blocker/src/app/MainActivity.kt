package app.adblocker

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.IOException
import java.util.Date
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private class AppRow(val pkg: String, val label: String, val icon: Drawable)

    private val app get() = application as App
    private val handler = Handler(Looper.getMainLooper())
    private var allApps = emptyList<AppRow>()
    private var page = 0
    private var shownLog = -1

    private val pages by lazy { listOf(R.id.page_home, R.id.page_apps, R.id.page_log).map { findViewById<View>(it) } }
    private val tabs by lazy { listOf(R.id.tab_home, R.id.tab_apps, R.id.tab_log).map { findViewById<Button>(it) } }
    private val onlyBlocked by lazy { findViewById<Switch>(R.id.only_blocked) }

    private val refresher = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.main)

        tabs.forEachIndexed { i, tab -> tab.setOnClickListener { showPage(i) } }
        showPage(state?.getInt("page") ?: 0)

        findViewById<Button>(R.id.toggle).setOnClickListener { toggle() }
        findViewById<Button>(R.id.list_update).setOnClickListener { updateList() }

        findViewById<Button>(R.id.skipper_open).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<ListView>(R.id.apps).adapter = appsAdapter
        findViewById<EditText>(R.id.search).addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) = showApps(s.toString())
            override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
        })

        findViewById<ListView>(R.id.log).apply {
            adapter = logAdapter
            setOnItemClickListener { _, _, i, _ -> askAbout(logAdapter.items[i].domain) }
        }
        onlyBlocked.setOnCheckedChangeListener { _, _ -> shownLog = -1; refresh() }
        findViewById<Button>(R.id.clear).setOnClickListener { RequestLog.clear(); refresh() }
        loadApps()
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        refresher.run()
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    private fun showPage(i: Int) {
        page = i
        currentFocus?.let {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0)
            it.clearFocus()
        }
        pages.forEachIndexed { n, v -> v.visibility = if (n == i) View.VISIBLE else View.GONE }
        tabs.forEachIndexed { n, tab ->
            tab.isSelected = n == i
            tab.setTextColor(getColor(if (n == i) R.color.accent else R.color.muted))
        }
    }

    // --- Turning on and off ---

    private fun toggle() {
        if (BlockerService.running) {
            BlockerService.stop(this)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            // Blocking works either way; this only decides whether the status notification shows.
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } else {
            requestVpn()
        }
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<String>, results: IntArray) {
        if (request == REQUEST_NOTIFICATIONS) requestVpn()
    }

    private fun requestVpn() {
        val consent = VpnService.prepare(this)
        if (consent == null) BlockerService.start(this) else startActivityForResult(consent, REQUEST_VPN)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (request != REQUEST_VPN) return
        if (result == RESULT_OK) BlockerService.start(this)
        else Toast.makeText(this, R.string.vpn_denied, Toast.LENGTH_LONG).show()
    }

    private fun updateList() {
        downloading = true
        refresh()
        val app = app // outlives this screen, unlike the activity
        thread {
            val message = try {
                app.updateList()
                BlockerService.reload(app)
                R.string.list_done
            } catch (e: IOException) {
                Log.w("AdBlocker", "blocklist download failed", e)
                R.string.list_failed
            }
            Handler(Looper.getMainLooper()).post {
                downloading = false
                Toast.makeText(app, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    // --- Refreshing ---

    private fun refresh() {
        val on = BlockerService.running
        setText(R.id.status, getString(if (on) R.string.status_on else R.string.status_off))
        setText(R.id.detail, getString(if (on) R.string.detail_on else R.string.detail_off))
        findViewById<ImageView>(R.id.shield).setColorFilter(getColor(if (on) R.color.accent else R.color.muted))
        setText(R.id.list_size, getString(R.string.list_size, app.filter.size))
        val updated = app.listDate
        setText(
            R.id.list_status,
            if (updated == 0L) getString(R.string.list_small)
            else getString(R.string.list_updated, DateFormat.getMediumDateFormat(this).format(Date(updated))),
        )
        findViewById<Button>(R.id.list_update).isEnabled = !downloading
        val action = if (updated == 0L) R.string.list_get else R.string.list_update
        setText(R.id.list_update, getString(if (downloading) R.string.list_loading else action))
        setText(R.id.toggle, getString(if (on) R.string.turn_off else R.string.turn_on))
        setText(R.id.blocked_count, "%,d".format(RequestLog.blocked))
        setText(R.id.total_count, "%,d".format(RequestLog.total))

        setText(
            R.id.skipper_status,
            if (AdSkipperService.active) getString(R.string.skipper_on, AdSkipperService.skipped)
            else getString(R.string.skipper_off),
        )

        val connectivity = getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION") // the active network is our own VPN, so look at all of them
        val privateDns = connectivity.allNetworks.firstNotNullOfOrNull {
            connectivity.getLinkProperties(it)?.privateDnsServerName
        }
        findViewById<TextView>(R.id.warning).visibility = if (privateDns == null) View.GONE else View.VISIBLE
        if (privateDns != null) setText(R.id.warning, getString(R.string.private_dns_warning, privateDns))

        if (shownLog != RequestLog.version) {
            shownLog = RequestLog.version
            logAdapter.items = RequestLog.snapshot().filter { it.blocked || !onlyBlocked.isChecked }
            logAdapter.notifyDataSetChanged()
            findViewById<View>(R.id.log_empty).visibility =
                if (logAdapter.items.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    /** Only touches the view on a real change, so screen readers don't repeat themselves. */
    private fun setText(id: Int, value: String) {
        val view = findViewById<TextView>(id)
        if (view.text.toString() != value) view.text = value
    }

    // --- Apps ---

    private fun loadApps() = thread {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != packageName }
            .map { AppRow(it.packageName, it.loadLabel(packageManager).toString(), it.loadIcon(packageManager)) }
            .sortedBy { it.label.lowercase() }
        runOnUiThread {
            allApps = found
            showApps(findViewById<EditText>(R.id.search).text.toString())
        }
    }

    private fun showApps(search: String) {
        appsAdapter.items = allApps.filter { it.label.contains(search.trim(), ignoreCase = true) }
        appsAdapter.notifyDataSetChanged()
        findViewById<View>(R.id.apps_empty).visibility =
            if (allApps.isNotEmpty() && appsAdapter.items.isEmpty()) View.VISIBLE else View.GONE
    }

    private val appsAdapter = object : Rows<AppRow>(R.layout.row_app) {
        override fun bind(row: View, item: AppRow) {
            row.findViewById<ImageView>(R.id.icon).setImageDrawable(item.icon)
            row.findViewById<Switch>(R.id.enabled).apply {
                setOnCheckedChangeListener(null) // rows are reused: don't fire for the previous app
                text = item.label
                isChecked = item.pkg !in app.skippedApps
                setOnCheckedChangeListener { _, checked ->
                    app.setSkipped(item.pkg, !checked)
                    BlockerService.reload(this@MainActivity)
                }
            }
        }
    }

    // --- Log ---

    private val logAdapter = object : Rows<RequestLog.Entry>(R.layout.row_log) {
        override fun bind(row: View, item: RequestLog.Entry) {
            row.findViewById<TextView>(R.id.domain).text = item.domain
            val time = DateFormat.getTimeFormat(this@MainActivity).format(Date(item.time))
            val times = if (item.count > 1) " · ${item.count}×" else ""
            row.findViewById<TextView>(R.id.source).text =
                "${item.app ?: getString(R.string.unknown_app)} · $time$times"
            row.findViewById<TextView>(R.id.result).apply {
                text = getString(if (item.blocked) R.string.blocked else R.string.allowed)
                setTextColor(getColor(if (item.blocked) R.color.blocked else R.color.muted))
            }
        }
    }

    private fun askAbout(domain: String) {
        val blocked = app.filter.isBlocked(domain)
        AlertDialog.Builder(this)
            .setTitle(domain)
            .setMessage(R.string.domain_scope)
            .setPositiveButton(if (blocked) R.string.allow_domain else R.string.block_domain) { _, _ ->
                app.setDomain(domain, !blocked)
                BlockerService.reload(this)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private abstract inner class Rows<T>(private val layout: Int) : BaseAdapter() {
        var items = emptyList<T>()
        override fun getCount() = items.size
        override fun getItem(i: Int): Any? = items[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, reused: View?, parent: ViewGroup): View =
            (reused ?: layoutInflater.inflate(layout, parent, false)).also { bind(it, items[i]) }

        abstract fun bind(row: View, item: T)
    }

    private companion object {
        const val REQUEST_VPN = 1
        const val REQUEST_NOTIFICATIONS = 2

        /** Shared, so rotating the screen doesn't start a second download. */
        @Volatile var downloading = false
    }
}
