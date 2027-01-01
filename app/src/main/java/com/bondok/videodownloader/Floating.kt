package com.bondok.videodownloader

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.TextView
import kotlin.math.abs

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun floatingIcon(context: Context) = TextView(context).apply {
    text = "⬇"
    textSize = 26f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    contentDescription = "تنزيل الفيديو"
    background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.parseColor("#E53935"))
    }
}

/** Makes a view draggable while still treating a short touch as a click. */
fun View.makeDraggable(onMove: (dx: Int, dy: Int) -> Unit) {
    var lastX = 0f
    var lastY = 0f
    var startX = 0f
    var startY = 0f
    var dragging = false
    val slop = ViewConfiguration.get(context).scaledTouchSlop
    setOnTouchListener { v, e ->
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.rawX; startY = e.rawY
                lastX = e.rawX; lastY = e.rawY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(e.rawX - startX) > slop || abs(e.rawY - startY) > slop) dragging = true
                if (dragging) {
                    onMove((e.rawX - lastX).toInt(), (e.rawY - lastY).toInt())
                    lastX = e.rawX; lastY = e.rawY
                }
            }
            MotionEvent.ACTION_UP -> if (!dragging) v.performClick()
        }
        true
    }
}
