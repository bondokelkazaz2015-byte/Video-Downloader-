package com.bondok.videodownloader

import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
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

        add(label("معلومة", bold = true))
        add(label("التنزيلات تعمل في الخلفية، ويتم حفظ المهام المتوقفة أو الفاشلة لتقدر تراجعها أو تعيد المحاولة. التنزيلات تعمل واحدة تلو الأخرى حاليًا.", 13f, muted = true))

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(page)
        })
    }

}
