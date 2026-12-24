package app.adblocker.core

/** Decides which domains to refuse. An entry covers the domain itself and all its subdomains. */
class DomainFilter(blocklist: Set<String>) {
    @Volatile var blocklist: Set<String> = blocklist

    /** The user's own choices. The most specific one wins, and both beat the blocklist. */
    @Volatile var userAllowed: Set<String> = emptySet()
    @Volatile var userBlocked: Set<String> = emptySet()

    val size get() = blocklist.size

    fun isBlocked(domain: String): Boolean {
        val allowed = userAllowed
        val blocked = userBlocked
        val listed = blocklist
        val names = generateSequence(domain) { d ->
            d.indexOf('.').takeIf { it >= 0 }?.let { d.substring(it + 1) }
        }
        for (n in names) {
            if (n in allowed) return false
            if (n in blocked) return true
        }
        return names.any { it in listed }
    }

    companion object {
        /** Reads plain domain lists and hosts files; `#` starts a comment. */
        fun parse(lines: Sequence<String>): Set<String> = lines
            .map { it.substringBefore('#').trim().lowercase() }
            .filter { it.isNotEmpty() }
            .map { it.split(' ', '\t').last().trimEnd('.') }
            .filter { '.' in it }
            .toHashSet()
    }
}
