package com.bondok.videodownloader

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageButton
import android.widget.TextView

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.prefs() = getSharedPreferences("settings", Context.MODE_PRIVATE)
fun Context.color(id: Int) = resources.getColor(id, theme)

/** 0 = follow the phone, 1 = light, 2 = dark. */
fun Context.withChosenTheme(): Context {
    val mode = prefs().getInt("theme", 0)
    if (mode == 0) return this
    val config = Configuration(resources.configuration)
    val night = if (mode == 2) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    return createConfigurationContext(config)
}

abstract class BaseActivity : Activity() {
    private var shownTheme = 0

    override fun attachBaseContext(base: Context) {
        shownTheme = base.prefs().getInt("theme", 0)
        super.attachBaseContext(base.withChosenTheme())
    }

    override fun onResume() {
        super.onResume()
        if (prefs().getInt("theme", 0) != shownTheme) recreate()
    }
}

fun Context.label(value: String, size: Float = 15f, muted: Boolean = false, bold: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color(if (muted) R.color.muted else R.color.text))
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
    }

fun Context.card(view: View) = view.apply {
    background = GradientDrawable().apply {
        setColor(color(R.color.surface))
        cornerRadius = dp(16).toFloat()
    }
}

fun Context.iconButton(icon: Int, description: String, action: () -> Unit) = ImageButton(this).apply {
    setImageResource(icon)
    imageTintList = ColorStateList.valueOf(color(R.color.text))
    contentDescription = description
    tooltipText = description
    val ripple = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless))
    background = ripple.getDrawable(0)
    ripple.recycle()
    setOnClickListener { action() }
}
