package com.bondok.videodownloader

import android.content.Intent
import android.os.Bundle
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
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
    private var bubbleSwitch: Switch? = null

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

        add(label("التنزيلات", bold = true))
        add(Switch(this).apply {
            text = "التنزيل على الواي فاي فقط"
            textSize = 15f
            isChecked = prefs().getBoolean("wifiOnly", false)
            setOnCheckedChangeListener { _, on -> prefs().edit().putBoolean("wifiOnly", on).apply() }
        })

        add(label("الأيقونة العائمة", bold = true))
        bubbleSwitch = Switch(this).apply {
            text = "تشغيل الأيقونة فوق التطبيقات"
            textSize = 15f
            isChecked = BubbleService.running
            setOnCheckedChangeListener { _, on ->
                prefs().edit().putBoolean("bubbleEnabled", on).apply()
                if (on && !Settings.canDrawOverlays(this@SettingsActivity)) {
                    Toast.makeText(this@SettingsActivity, "اسمح بالظهور فوق التطبيقات ثم ارجع هنا", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } else if (on) {
                    startForegroundService(Intent(this@SettingsActivity, BubbleService::class.java))
                } else {
                    stopService(Intent(this@SettingsActivity, BubbleService::class.java))
                }
            }
        }
        add(bubbleSwitch!!)

        add(label("معلومة", bold = true))
        add(label("التنزيلات تعمل في الخلفية، ويتم حفظ المهام المتوقفة أو الفاشلة لتقدر تراجعها أو تعيد المحاولة. التنزيلات تعمل واحدة تلو الأخرى حاليًا.", 13f, muted = true))

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(page)
        })
    }

    override fun onResume() {
        super.onResume()
        val enabled = prefs().getBoolean("bubbleEnabled", false)
        bubbleSwitch?.isChecked = enabled && Settings.canDrawOverlays(this)
        if (enabled && Settings.canDrawOverlays(this) && !BubbleService.running) {
            startForegroundService(Intent(this, BubbleService::class.java))
        } else if (enabled && !Settings.canDrawOverlays(this)) {
            prefs().edit().putBoolean("bubbleEnabled", false).apply()
        }
    }
}
