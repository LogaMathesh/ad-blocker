package app.adblocker.core

/** One visible thing on screen. [id] is the bare view id, without any package prefix. */
class ScreenItem(val id: String, val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Recognises ads by how each supported app lays them out. */
object AdRules {
    const val INSHORTS = "com.nis.app"
    const val YOUTUBE = "com.google.android.youtube"

    /** YouTube's Skip button, under the names it has used. */
    val youtubeSkipIds = listOf("skip_ad_button", "modern_skip_ad_button", "skip_ad_button_container")

    private val webAdIds = setOf("ad", "ad_bottom_full")

    /** True when the card filling the Inshorts feed is an ad. [items] is everything visible, in tree order. */
    fun isInshortsAd(items: List<ScreenItem>): Boolean {
        val feed = items.firstOrNull { it.id == "card_list" } ?: return false
        if (feed.height <= 0) return false
        // Halfway through a swipe two cards are visible; judge only what fills the feed.
        fun fills(i: ScreenItem) = i.width >= feed.width * 0.95 && i.height >= feed.height * 0.95
        val inFeed = items.filter {
            it !== feed && it.left >= feed.left && it.right <= feed.right && it.top >= feed.top && it.bottom <= feed.bottom
        }
        if (inFeed.any { fills(it) && it.id in webAdIds }) return true

        val news = inFeed.firstOrNull { it.id == "news_card" }
        if (news != null) {
            return fills(news) && inFeed.any {
                it.id == "tv_byline_combined" && it.text.contains("sponsored by", ignoreCase = true)
            }
        }
        // Google's full-page ads: a bare card that is one picture, or has only an action button.
        val card = inFeed.firstOrNull { it.id == "card" && fills(it) } ?: return false
        val inside = inFeed.filter { it !== card && it.id.isNotEmpty() }
        return inside.any { it.id == "image" && fills(it) } && inside.none { it.id == "header" } ||
            inside.any { it.id == "cta" } && inside.any { it.id == "media_container" }
    }
}
