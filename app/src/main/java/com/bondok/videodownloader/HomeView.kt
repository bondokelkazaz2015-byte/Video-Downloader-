package com.bondok.videodownloader

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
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

/** Refined start screen with a clear download action and quick browser shortcuts. */
fun homeView(context: Context, open: (String) -> Unit, download: (String) -> Unit): View = context.run {
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(22))
    }
    fun add(view: View, width: Int = MATCH_PARENT, height: Int = WRAP_CONTENT, bottom: Int = 12) =
        column.addView(view, LinearLayout.LayoutParams(width, height).apply { bottomMargin = dp(bottom) })
    fun rounded(fill: Int, radius: Int = 18) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }
    fun tile(title: String, subtitle: String, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(14), dp(8), dp(14))
        background = rounded(color(R.color.surface), 16)
        addView(label(title, 14f, bold = true).apply { gravity = Gravity.CENTER })
        addView(label(subtitle, 11f, muted = true).apply { gravity = Gravity.CENTER })
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    val hero = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(20), dp(18), dp(20))
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(15, 32, 57), Color.rgb(29, 77, 119))
        ).apply { cornerRadius = dp(22).toFloat() }
    }
    hero.addView(ImageView(this).apply {
        setImageResource(R.mipmap.ic_launcher)
        scaleType = ImageView.ScaleType.FIT_CENTER
    }, dp(58), dp(58))
    hero.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), 0, 0, 0)
        addView(label("Video Downloader", 19f, bold = true).apply {
            setTextColor(Color.WHITE)
        })
        addView(label("نزّل فيديوهاتك بسهولة", 13f).apply {
            setTextColor(Color.rgb(218, 230, 244))
        })
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    add(hero, bottom = 16)

    add(label("ابحث أو الصق رابط الفيديو", 17f, bold = true), bottom = 8)
    val search = EditText(this).apply {
        hint = "اكتب رابط أو ابحث في الإنترنت"
        setSingleLine()
        textSize = 15f
        imeOptions = EditorInfo.IME_ACTION_GO
        setTextColor(color(R.color.text))
        setHintTextColor(color(R.color.muted))
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = rounded(color(R.color.surface), 16)
        setOnEditorActionListener { _, _, _ ->
            val value = text.toString().trim()
            if (value.isNotEmpty()) open(value)
            true
        }
    }
    add(search, bottom = 10)

    val paste = label("⬇   لصق الرابط وبدء التنزيل", 15f, bold = true).apply {
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = rounded(color(R.color.accent), 16)
        isClickable = true
        isFocusable = true
        setOnClickListener {
            val clip = getSystemService(ClipboardManager::class.java).primaryClip
            val copied = clip?.getItemAt(0)?.coerceToText(this@run)?.toString().orEmpty()
            if (copied.contains("http")) download(copied)
            else Toast.makeText(this@run, "انسخ رابط الفيديو الأول", Toast.LENGTH_LONG).show()
        }
    }
    add(paste, bottom = 18)

    add(label("مواقع سريعة", 16f, bold = true), bottom = 8)
    val sites = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    listOf(
        Triple("YouTube", "فيديوهات", "https://m.youtube.com"),
        Triple("Facebook", "ريلز", "https://m.facebook.com"),
        Triple("Instagram", "ريلز", "https://www.instagram.com"),
        Triple("TikTok", "مقاطع", "https://www.tiktok.com")
    ).forEach { (name, detail, url) ->
        sites.addView(tile(name, detail) { open(url) },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
    }
    add(sites, bottom = 18)

    val downloads = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = rounded(color(R.color.surface), 16)
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("التنزيلات الحالية", 15f, bold = true))
            addView(label("${Tasks.all.size} مهمة في القائمة", 12f, muted = true))
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(label("فتح فيديوهاتي  ›", 13f, bold = true).apply {
            setTextColor(color(R.color.accent))
        })
        setOnClickListener { startActivity(Intent(this@run, LibraryActivity::class.java)) }
    }
    add(downloads, bottom = 0)

    ScrollView(this).apply {
        setBackgroundColor(color(R.color.bg))
        isFillViewport = true
        addView(column)
    }
}
