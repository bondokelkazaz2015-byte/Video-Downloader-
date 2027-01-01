package com.bondok.videodownloader

import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** Start page: Google search, paste-to-download and shortcuts. */
fun homeView(context: Context, open: (String) -> Unit, download: (String) -> Unit): View = context.run {
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(20), dp(32), dp(20), dp(20))
    }
    fun add(view: View, width: Int = MATCH_PARENT, height: Int = WRAP_CONTENT) = column.addView(
        view, LinearLayout.LayoutParams(width, height).apply { bottomMargin = dp(16) }
    )
    fun pill(view: View, fill: Int) = view.apply {
        background = GradientDrawable().apply {
            setColor(color(fill))
            cornerRadius = dp(28).toFloat()
        }
        setPadding(dp(20), dp(14), dp(20), dp(14))
    }

    add(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) }, dp(88), dp(88))
    add(label("منزل الفيديو", 24f, bold = true), WRAP_CONTENT)

    val search = EditText(this).apply {
        hint = "ابحث في جوجل أو اكتب رابط"
        setSingleLine()
        textSize = 15f
        imeOptions = EditorInfo.IME_ACTION_SEARCH
        setTextColor(color(R.color.text))
        setHintTextColor(color(R.color.muted))
        setOnEditorActionListener { _, _, _ ->
            if (text.isNotBlank()) open(text.toString())
            text.clear()
            true
        }
        pill(this, R.color.surface)
    }
    add(search)

    val paste = label("⬇  الصق الرابط ونزّل", 15f, bold = true).apply {
        gravity = Gravity.CENTER
        pill(this, R.color.accent)
        setTextColor(color(android.R.color.white))
        setOnClickListener {
            val clip = getSystemService(ClipboardManager::class.java).primaryClip
            val copied = clip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if ("http" in copied) download(copied)
            else Toast.makeText(context, "انسخ رابط الفيديو الأول", Toast.LENGTH_LONG).show()
        }
    }
    add(paste)

    val sites = LinearLayout(this)
    listOf(
        "YouTube" to "https://m.youtube.com",
        "Facebook" to "https://m.facebook.com",
        "Instagram" to "https://www.instagram.com",
        "TikTok" to "https://www.tiktok.com"
    ).forEach { (name, url) ->
        val chip = label(name, 12f).apply {
            gravity = Gravity.CENTER
            pill(this, R.color.surface)
            setPadding(0, dp(14), 0, dp(14))
            setOnClickListener { open(url) }
        }
        sites.addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
    }
    add(sites)

    ScrollView(this).apply {
        setBackgroundColor(color(R.color.bg))
        isFillViewport = true
        addView(column)
    }
}
