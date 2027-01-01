package com.bondok.videodownloader

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** One icon with a small name under it. */
class NavItem(context: Context, icon: Int, name: String, action: () -> Unit) : LinearLayout(context) {
    private val image = ImageView(context).apply { setImageResource(icon) }
    private val text: TextView = context.label(name, 11f)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        contentDescription = name
        addView(image, context.dp(24), context.dp(24))
        addView(text, WRAP_CONTENT, WRAP_CONTENT)
        val ripple = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless))
        background = ripple.getDrawable(0)
        ripple.recycle()
        setOnClickListener { action() }
        active(false)
    }

    fun active(on: Boolean) {
        val tint = context.color(if (on) R.color.accent else R.color.muted)
        image.imageTintList = ColorStateList.valueOf(tint)
        text.setTextColor(tint)
    }
}

/** Rounded bar with a large download button in the middle. Items run right to left. */
fun Context.bottomBar(start: List<NavItem>, end: List<NavItem>, download: () -> Unit) =
    LinearLayout(this).apply {
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(6), dp(8), dp(6))
        background = GradientDrawable().apply {
            setColor(color(R.color.surface))
            cornerRadius = dp(28).toFloat()
        }
        fun slot(view: View) = addView(view, LinearLayout.LayoutParams(0, dp(56), 1f))

        start.forEach { slot(it) }
        val middle = LinearLayout(context).apply { gravity = Gravity.CENTER }
        middle.addView(floatingIcon(context).apply { setOnClickListener { download() } }, dp(56), dp(56))
        slot(middle)
        end.forEach { slot(it) }
    }
