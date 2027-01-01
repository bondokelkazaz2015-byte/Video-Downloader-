package com.bondok.videodownloader

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.util.concurrent.Executors
import kotlin.math.abs

private const val JUMP = 10_000L
/** A swipe across the whole screen moves this far. */
private const val SWIPE_RANGE = 120_000L

/** Double tap jumps 10 seconds, a horizontal swipe scrubs with a thumbnail preview. */
class PlayerGestures(
    private val activity: Activity,
    private val playerView: PlayerView,
    root: FrameLayout,
    uri: Uri,
    private val player: () -> ExoPlayer?
) {
    private val image = ImageView(activity).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val time = TextView(activity).apply {
        textSize = 16f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        textDirection = View.TEXT_DIRECTION_LTR
    }
    private val preview = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val pad = activity.dp(8)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            setColor(0xCC000000.toInt())
            cornerRadius = activity.dp(12).toFloat()
        }
        visibility = View.GONE
        addView(image, activity.dp(176), activity.dp(99))
        addView(time)
    }

    // The retriever is only touched on this one thread.
    private val worker = Executors.newSingleThreadExecutor()
    private val retriever = MediaMetadataRetriever()
    private var loading = false
    private var scrubbing = false
    private var from = 0L
    private var target = 0L
    private var shownFrame = -1L

    private val hide = Runnable { preview.visibility = View.GONE }

    private val detector = GestureDetector(activity, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (playerView.isControllerFullyVisible) playerView.hideController()
            else playerView.showController()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            val exo = player() ?: return true
            val forward = e.x > playerView.width / 2
            exo.seekTo(limit(exo, exo.currentPosition + if (forward) JUMP else -JUMP))
            preview.removeCallbacks(hide)
            image.visibility = View.GONE
            time.text = if (forward) "+10 ⏩" else "⏪ -10"
            preview.visibility = View.VISIBLE
            preview.postDelayed(hide, 700)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            val exo = player() ?: return false
            if (e1 == null || e2.pointerCount > 1 || exo.duration <= 0) return false
            val dx = e2.x - e1.x
            if (!scrubbing) {
                if (abs(dx) < abs(e2.y - e1.y)) return false
                scrubbing = true
                from = exo.currentPosition
                shownFrame = -1
                preview.removeCallbacks(hide)
                image.setImageDrawable(null)
                preview.visibility = View.VISIBLE
            }
            val range = minOf(SWIPE_RANGE, exo.duration)
            target = limit(exo, from + (dx / playerView.width * range).toLong())
            val change = (target - from) / 1000
            time.text = "${clock(target)}  (${if (change >= 0) "+" else ""}$change)"
            loadFrame()
            return true
        }
    }).apply { setIsLongpressEnabled(false) }

    init {
        root.addView(preview, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL or Gravity.TOP)
            .apply { topMargin = activity.dp(56) })
        worker.execute { runCatching { retriever.setDataSource(activity.applicationContext, uri) } }
        playerView.setOnTouchListener { view, event ->
            if (activity.isInPictureInPictureMode) return@setOnTouchListener false
            detector.onTouchEvent(event)
            if (scrubbing && event.actionMasked == MotionEvent.ACTION_UP) {
                player()?.seekTo(target)
                stopScrub()
            } else if (scrubbing && event.actionMasked == MotionEvent.ACTION_CANCEL) {
                stopScrub()
            }
            if (event.actionMasked == MotionEvent.ACTION_UP) view.performClickSilently()
            true
        }
    }

    // Accessibility services still get a click, without toggling the controls twice.
    private fun View.performClickSilently() =
        sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED)

    private fun stopScrub() {
        scrubbing = false
        preview.visibility = View.GONE
    }

    private fun limit(exo: ExoPlayer, position: Long) =
        position.coerceIn(0L, exo.duration.coerceAtLeast(0L))

    // One frame at a time; when it arrives, fetch the newest position if the finger moved on.
    private fun loadFrame() {
        val wanted = target / 1000
        if (loading || wanted == shownFrame || worker.isShutdown) return
        loading = true
        worker.execute {
            val frame: Bitmap? = runCatching {
                retriever.getScaledFrameAtTime(
                    wanted * 1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 180
                )
            }.getOrNull()
            playerView.post {
                loading = false
                shownFrame = wanted
                // Audio files have no frames, so only the time is shown.
                image.visibility = if (frame == null) View.GONE else View.VISIBLE
                image.setImageBitmap(frame)
                if (scrubbing) loadFrame()
            }
        }
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else "%02d:%02d".format(s / 60, s % 60)
    }

    fun release() {
        worker.execute { runCatching { retriever.release() } }
        worker.shutdown()
    }
}
