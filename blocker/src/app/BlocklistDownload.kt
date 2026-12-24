package app.adblocker

import app.adblocker.core.DomainFilter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Fetches a larger public blocklist when the user asks for it. */
object BlocklistDownload {
    /** HaGeZi's "Light" list: the variant meant to block ads and trackers without breaking apps. */
    private const val ADDRESS =
        "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/light-onlydomains.txt"
    private const val MAX_BYTES = 20_000_000
    private const val MIN_DOMAINS = 1_000

    /** Downloads the list to [target] and returns its domains. The old file survives any failure. */
    fun fetch(target: File): Set<String> {
        val bytes = download()
        val domains = DomainFilter.parse(bytes.toString(Charsets.UTF_8).lineSequence())
        if (domains.size < MIN_DOMAINS) throw IOException("not a blocklist: ${domains.size} domains")
        val part = File(target.path + ".part")
        part.writeBytes(bytes)
        if (!part.renameTo(target)) throw IOException("could not save the list")
        return domains
    }

    private fun download(): ByteArray {
        val c = URL(ADDRESS).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            c.inputStream.use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) throw IOException("list is too large")
                }
            }
            return out.toByteArray()
        } finally {
            c.disconnect()
        }
    }
}
