package com.nis.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

/** A feed of blank cards using Inshorts' view ids. Swipe up for the next card, down for the previous. */
class StandInActivity : Activity() {
    private val cards = listOf("news 1", "AD full page", "news 2", "AD sponsored", "news 3", "news 4", "AD full page 2", "news 5")
    private var at = 0
    private lateinit var feed: FrameLayout
    private lateinit var gestures: GestureDetector

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        feed = FrameLayout(this).apply { id = R.id.card_list }
        setContentView(feed)
        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean { Log.i("StandIn", "TAPPED ${cards[at]}"); return true }
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
                at = (at + if (vy < 0) 1 else -1).coerceIn(cards.indices)
                show()
                return true
            }
        })
        show()
    }

    override fun dispatchTouchEvent(e: MotionEvent) = gestures.onTouchEvent(e)

    private fun show() {
        val name = cards[at]
        Log.i("StandIn", "card: $name")
        feed.removeAllViews()
        fun label(viewId: Int, text: String, top: Int) = TextView(this).apply { id = viewId; this.text = text; textSize = 22f; setPadding(60, top, 60, 0) }
        val card = FrameLayout(this)
        if (name.startsWith("AD full")) {
            card.id = R.id.card
            card.addView(View(this).apply { id = R.id.image; setBackgroundColor(Color.YELLOW); contentDescription = name })
        } else {
            card.id = R.id.news_card
            card.addView(label(R.id.news_title, name, 300))
            card.addView(label(R.id.tv_byline_combined, if (name == "AD sponsored") "1 day ago | sponsored by Someone" else "few hours ago", 900))
        }
        feed.addView(card)
    }
}
