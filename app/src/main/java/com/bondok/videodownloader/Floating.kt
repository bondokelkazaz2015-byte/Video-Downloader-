package com.bondok.videodownloader

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.bubbleSize() = dp(prefs().getInt("bubbleSize", 58))
fun Context.bubbleAlpha() = prefs().getInt("bubbleAlpha", 100) / 100f

private fun circle(value: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(value)
}

fun floatingIcon(context: Context) = ImageView(context).apply {
    setImageResource(R.drawable.ic_download)
    scaleType = ImageView.ScaleType.CENTER_INSIDE
    val pad = context.dp(12)
    setPadding(pad, pad, pad, pad)
    contentDescription = "تنزيل الفيديو"
    background = circle(context.color(R.color.accent))
}

/** The X the icon can be dropped on to hide it. */
fun closeTarget(context: Context) = TextView(context).apply {
    text = "✕"
    textSize = 26f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    background = circle(Color.parseColor("#CC222222"))
}

fun View.isUnder(x: Float, y: Float): Boolean {
    val at = IntArray(2)
    getLocationOnScreen(at)
    return hypot(x - (at[0] + width / 2f), y - (at[1] + height / 2f)) < width
}

/** Draggable view where a short touch is still a click. */
fun View.makeDraggable(
    onStart: () -> Unit,
    onMove: (dx: Int, dy: Int) -> Unit,
    onDrop: (x: Float, y: Float) -> Unit
) {
    var lastX = 0f
    var lastY = 0f
    var startX = 0f
    var startY = 0f
    var dragging = false
    val slop = ViewConfiguration.get(context).scaledTouchSlop
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.rawX; startY = e.rawY
                lastX = e.rawX; lastY = e.rawY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && (abs(e.rawX - startX) > slop || abs(e.rawY - startY) > slop)) {
                    dragging = true
                    onStart()
                }
                if (dragging) {
                    onMove((e.rawX - lastX).toInt(), (e.rawY - lastY).toInt())
                    lastX = e.rawX; lastY = e.rawY
                }
            }
            MotionEvent.ACTION_UP -> if (dragging) onDrop(e.rawX, e.rawY) else v.performClick()
            MotionEvent.ACTION_CANCEL -> if (dragging) onDrop(-1000f, -1000f)
        }
        true
    }
}
