package app.adblocker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.adblocker.core.AdRules
import app.adblocker.core.ScreenItem

/**
 * Gets past ads the domain blocker can't stop: swipes past ad cards in Inshorts and presses Skip in
 * YouTube. res/xml/skipper.xml limits it to those two apps. Nothing it reads is stored or sent.
 */
class AdSkipperService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val check = Runnable { look() }
    private var checkPending = false

    private var swipes = 0          // tries at the ad now on screen
    private var lastSwipe = 0L
    private var lastPassed = 0L     // when we last got past an ad
    private var leaveAlone = false  // the user went back to an ad on purpose
    private var lastPress = 0L

    override fun onServiceConnected() {
        active = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = lookSoon(SETTLE_MS)

    private fun lookSoon(delay: Long) {
        if (checkPending) return
        checkPending = true
        handler.postDelayed(check, delay)
    }

    private fun look() {
        checkPending = false
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg in (application as App).skippedApps) return
        when (pkg) {
            AdRules.INSHORTS -> inshorts(root)
            AdRules.YOUTUBE -> youtube(root)
        }
    }

    private fun inshorts(root: AccessibilityNodeInfo) {
        val items = ArrayList<ScreenItem>()
        collect(root, items)
        val now = SystemClock.uptimeMillis()
        if (!AdRules.isInshortsAd(items)) {
            if (swipes > 0) {
                lastPassed = now
                skipped++
            }
            swipes = 0
            leaveAlone = false
            return
        }
        // Swiping back within a few seconds means the user wants to see this one.
        if (swipes == 0 && now - lastPassed < WENT_BACK_MS) leaveAlone = true
        if (leaveAlone || swipes >= MAX_SWIPES) return
        if (now - lastSwipe >= SWIPE_GAP_MS) {
            val feed = items.first { it.id == "card_list" }
            val x = (feed.left + feed.right) / 2f
            val path = Path().apply {
                moveTo(x, feed.top + feed.height * 0.75f)
                lineTo(x, feed.top + feed.height * 0.2f)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 180))
                .build()
            if (dispatchGesture(gesture, null, null)) {
                swipes++
                lastSwipe = now
                Log.d(TAG, "swiped past an Inshorts ad (try $swipes)")
            }
        }
        lookSoon(SWIPE_GAP_MS) // an ad may stay still and send no more events
    }

    private fun collect(node: AccessibilityNodeInfo, into: MutableList<ScreenItem>) {
        if (into.size >= MAX_ITEMS || !node.isVisibleToUser) return
        val r = Rect().also(node::getBoundsInScreen)
        into += ScreenItem(
            node.viewIdResourceName.orEmpty().substringAfterLast('/'),
            node.text?.toString().orEmpty(), r.left, r.top, r.right, r.bottom,
        )
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, into) }
    }

    private fun youtube(root: AccessibilityNodeInfo) {
        val now = SystemClock.uptimeMillis()
        if (now - lastPress < PRESS_GAP_MS) return
        val button = AdRules.youtubeSkipIds.asSequence()
            .flatMap { root.findAccessibilityNodeInfosByViewId("${AdRules.YOUTUBE}:id/$it").asSequence() }
            .firstOrNull { it.isVisibleToUser && it.isEnabled } ?: return
        val target = generateSequence(button) { it.parent }.take(4).firstOrNull { it.isClickable } ?: button
        val pressed = target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Log.d(TAG, "YouTube Skip button found, pressed=$pressed")
        if (pressed) {
            lastPress = now
            skipped++
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        active = false
        handler.removeCallbacksAndMessages(null)
        return super.onUnbind(intent)
    }

    companion object {
        private const val TAG = "AdSkipper"
        private const val SETTLE_MS = 250L
        private const val SWIPE_GAP_MS = 1200L
        private const val PRESS_GAP_MS = 1500L
        private const val WENT_BACK_MS = 5000L
        private const val MAX_SWIPES = 3
        private const val MAX_ITEMS = 600

        @Volatile var active = false
            private set
        @Volatile var skipped = 0
            private set
    }
}
