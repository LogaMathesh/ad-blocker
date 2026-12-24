package app.adblocker

import android.app.Application
import android.content.Context
import app.adblocker.core.DomainFilter
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/** Holds the pieces shared by the screens and the services. */
class App : Application() {
    lateinit var filter: DomainFilter
        private set
    private lateinit var builtIn: Set<String>
    private val prefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }
    private val listFile by lazy { File(filesDir, "blocklist.txt") }

    override fun onCreate() {
        super.onCreate()
        builtIn = assets.open("blocklist.txt").bufferedReader().useLines(DomainFilter::parse)
        filter = DomainFilter(builtIn)
        filter.userAllowed = read(ALLOWED)
        filter.userBlocked = read(BLOCKED)
        // The downloaded list is large. Blocking starts with the built-in one while it loads.
        if (listFile.exists()) thread {
            try {
                filter.blocklist = builtIn + listFile.bufferedReader().useLines(DomainFilter::parse)
            } catch (_: IOException) {
                // Unreadable: the built-in list still applies and the user can download again.
            }
        }
    }

    /** When the bigger list was last downloaded, or 0 if it never was. */
    val listDate get() = listFile.lastModified()

    /** Blocks while downloading, so call it off the main thread. */
    fun updateList() {
        filter.blocklist = builtIn + BlocklistDownload.fetch(listFile)
    }

    /** True while the user wants blocking on, so it can resume after a restart. */
    var wantedOn: Boolean
        get() = prefs.getBoolean(WANTED_ON, false)
        set(value) = prefs.edit().putBoolean(WANTED_ON, value).apply()

    /** Packages whose traffic is left alone. */
    val skippedApps: Set<String> get() = read(SKIPPED)

    fun setSkipped(pkg: String, skipped: Boolean) =
        write(SKIPPED, if (skipped) skippedApps + pkg else skippedApps - pkg)

    /** Records the user's own choice for [domain], replacing any earlier one. */
    fun setDomain(domain: String, blocked: Boolean) {
        filter.userAllowed = if (blocked) filter.userAllowed - domain else filter.userAllowed + domain
        filter.userBlocked = if (blocked) filter.userBlocked + domain else filter.userBlocked - domain
        write(ALLOWED, filter.userAllowed)
        write(BLOCKED, filter.userBlocked)
    }

    private fun read(key: String): Set<String> = prefs.getStringSet(key, null)?.toSet().orEmpty()
    private fun write(key: String, value: Set<String>) = prefs.edit().putStringSet(key, value).apply()

    private companion object {
        const val WANTED_ON = "wanted_on"
        const val SKIPPED = "skipped_apps"
        const val ALLOWED = "allowed_domains"
        const val BLOCKED = "blocked_domains"
    }
}
