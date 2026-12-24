package app.adblocker

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants.POLLIN
import android.system.StructPollfd
import android.util.Log
import app.adblocker.core.UdpPacket
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Reads packets from the VPN interface and answers each with whatever [handle] returns. */
class Tunnel(private val vpn: ParcelFileDescriptor, private val handle: (UdpPacket) -> ByteArray?) {
    private val wake = Os.pipe() // [read, write]; writing a byte ends the loop
    private val output = FileOutputStream(vpn.fileDescriptor)
    private val workers = ThreadPoolExecutor(
        THREADS, THREADS, 10, TimeUnit.SECONDS, ArrayBlockingQueue(256),
        ThreadPoolExecutor.DiscardOldestPolicy(), // under a flood, drop: DNS clients retry
    ).apply { allowCoreThreadTimeOut(true) }
    private val reader = Thread(::loop, "vpn-reader")

    fun start() = reader.start()

    fun close() {
        try {
            Os.write(wake[1], byteArrayOf(0), 0, 1)
        } catch (e: ErrnoException) {
            Log.w(TAG, "wake failed", e)
        }
        reader.join(2000)
        workers.shutdownNow()
        synchronized(output) { vpn.close() }
        wake.forEach { Os.close(it) }
    }

    private fun loop() {
        val input = FileInputStream(vpn.fileDescriptor)
        val buffer = ByteArray(MTU)
        val vpnPoll = StructPollfd().apply { fd = vpn.fileDescriptor; events = POLLIN.toShort() }
        val wakePoll = StructPollfd().apply { fd = wake[0]; events = POLLIN.toShort() }
        try {
            while (true) {
                Os.poll(arrayOf(vpnPoll, wakePoll), -1)
                if (wakePoll.revents.toInt() != 0) return
                if (vpnPoll.revents.toInt() and POLLIN == 0) {
                    if (vpnPoll.revents.toInt() != 0) return // interface is gone
                    continue
                }
                val packet = UdpPacket.parse(buffer, input.read(buffer)) ?: continue
                workers.execute { answer(packet) }
            }
        } catch (e: ErrnoException) {
            Log.w(TAG, "VPN loop ended", e)
        } catch (e: IOException) {
            Log.w(TAG, "VPN loop ended", e)
        }
    }

    private fun answer(packet: UdpPacket) {
        val data = handle(packet) ?: return
        try {
            synchronized(output) { output.write(packet.reply(data)) }
        } catch (e: IOException) {
            Log.d(TAG, "answer dropped: ${e.message}") // the tunnel closed while we were waiting
        }
    }

    companion object {
        private const val TAG = "AdBlocker"
        private const val THREADS = 16
        const val MTU = Upstream.MAX_ANSWER + UdpPacket.MAX_PAYLOAD_OVERHEAD
    }
}
