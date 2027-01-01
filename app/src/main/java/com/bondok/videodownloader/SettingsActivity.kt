package com.bondok.videodownloader

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch

class SettingsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        fun add(view: View) = page.addView(
            view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
        )

        add(label("الإعدادات", 24f, bold = true))

        val preview = floatingIcon(this)
        fun showPreview() {
            preview.layoutParams = LinearLayout.LayoutParams(bubbleSize(), bubbleSize())
            preview.alpha = bubbleAlpha()
        }
        fun slider(title: String, key: String, from: Int, to: Int, start: Int) {
            add(label(title, bold = true))
            add(SeekBar(this).apply {
                min = from
                max = to
                progress = prefs().getInt(key, start)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                        prefs().edit().putInt(key, value).apply()
                        showPreview()
                    }

                    override fun onStartTrackingTouch(bar: SeekBar) = Unit

                    override fun onStopTrackingTouch(bar: SeekBar) {
                        if (BubbleService.running) {
                            startForegroundService(Intent(this@SettingsActivity, BubbleService::class.java))
                        }
                    }
                })
            })
        }
        slider("حجم الأيقونة الطايرة", "bubbleSize", 40, 90, 58)
        slider("وضوح الأيقونة (الشفافية)", "bubbleAlpha", 25, 100, 100)
        page.addView(preview)
        showPreview()

        add(label("المظهر", bold = true))
        add(RadioGroup(this).apply {
            val current = prefs().getInt("theme", 0)
            listOf("حسب الموبايل", "نهاري", "ليلي").forEachIndexed { index, name ->
                addView(RadioButton(context).apply {
                    text = name
                    id = View.generateViewId()
                    isChecked = index == current
                    setOnClickListener {
                        prefs().edit().putInt("theme", index).apply()
                        recreate()
                    }
                })
            }
        })

        add(Switch(this).apply {
            text = "التنزيل على الواي فاي فقط"
            textSize = 15f
            isChecked = prefs().getBoolean("wifiOnly", false)
            setOnCheckedChangeListener { _, on -> prefs().edit().putBoolean("wifiOnly", on).apply() }
        })

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(page)
        })
    }
}
