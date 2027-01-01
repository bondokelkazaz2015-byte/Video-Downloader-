package com.bondok.videodownloader

import android.app.AlertDialog
import android.content.ContentUris
import android.content.ContentValues
import android.content.ClipData
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.text.format.Formatter
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Running downloads with live details, then the finished files. */
class LibraryActivity : BaseActivity() {
    private class Row(val title: TextView, val bar: ProgressBar, val info: TextView)

    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private var sortBySize = false
    private val rows = mutableMapOf<String, Row>()
    private var shape: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            val now = Tasks.all.joinToString { it.id + it.status }
            if (now != shape) {
                shape = now
                build()
            }
            Tasks.all.forEach(::update)
            handler.postDelayed(this, 700)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Tasks.load(this)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        search = EditText(this).apply {
            hint = "ابحث باسم الفيديو أو الملف"
            setSingleLine()
            textSize = 14f
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextColor(color(R.color.text))
            setHintTextColor(color(R.color.muted))
            card(this)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { build() }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(list)
        })
    }

    override fun onResume() {
        super.onResume()
        shape = null
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun add(view: View) = list.addView(
        view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(10) }
    )

    private fun box() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        card(this)
    }

    private fun build() {
        list.removeAllViews()
        rows.clear()
        add(label("فيديوهاتي", 24f, bold = true))
        add(search)
        add(button(if (sortBySize) "الترتيب: الأكبر أولاً" else "الترتيب: الأحدث أولاً") {
            sortBySize = !sortBySize
            build()
        })
        val visibleTasks = Tasks.all.filter {
            it.title.contains(search.text.toString(), ignoreCase = true) ||
                it.url.contains(search.text.toString(), ignoreCase = true)
        }
        visibleTasks.forEach { add(taskView(it)) }

        var count = 0
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        contentResolver.query(
            collection,
            arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.SIZE
            ),
            "mime_type LIKE 'video/%' OR mime_type LIKE 'audio/%'",
            null,
            if (sortBySize) "${MediaStore.MediaColumns.SIZE} DESC" else "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use {
            while (it.moveToNext()) {
                val name = it.getString(1) ?: "فيديو"
                if (!name.contains(search.text.toString(), ignoreCase = true)) continue
                count++
                val uri = ContentUris.withAppendedId(collection, it.getLong(0))
                add(fileView(name, it.getLong(2), uri))
            }
        }
        if (count == 0 && visibleTasks.isEmpty()) {
            add(label(if (search.text.isNotBlank()) "مفيش نتائج مطابقة" else "مفيش فيديوهات لسه", muted = true))
        }
    }

    private fun fileView(name: String, size: Long, uri: Uri) = box().apply {
        addView(label("▶  $name", bold = true))
        addView(label(Formatter.formatFileSize(context, size), 13f, muted = true))
        setOnClickListener {
            startActivity(Intent(context, PlayerActivity::class.java).setData(uri))
        }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(button("مشاركة") { shareFile(name, uri) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(button("إعادة تسمية") { renameFile(name, uri) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(button("مسح") { confirmDelete(name, uri) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        })
    }

    private fun shareFile(name: String, uri: Uri) {
        val extension = name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "مشاركة الفيديو"))
    }

    private fun renameFile(oldName: String, uri: Uri) {
        val input = EditText(this).apply {
            setSingleLine()
            setText(oldName)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("إعادة تسمية الملف")
            .setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isBlank() || newName == oldName) return@setPositiveButton
                val updated = runCatching {
                    contentResolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, newName) },
                        null,
                        null
                    )
                }.getOrDefault(0)
                if (updated > 0) build()
                else Toast.makeText(this, "معرفتش أغيّر اسم الملف", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun confirmDelete(name: String, uri: Uri) {
        AlertDialog.Builder(this)
            .setTitle("مسح الملف؟")
            .setMessage("$name\n\nهيتمسح من الموبايل ومش هينفع ترجعه.")
            .setPositiveButton("مسح") { _, _ ->
                val deleted = runCatching { contentResolver.delete(uri, null, null) }.getOrDefault(0)
                if (deleted == 0) Toast.makeText(this, "معرفتش أمسح الملف", Toast.LENGTH_LONG).show()
                build()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun taskView(task: Task) = box().apply {
        val title = label(task.title, bold = true).apply { maxLines = 2 }
        val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(color(R.color.accent))
            minimumHeight = dp(24)
        }
        val info = label("", 13f, muted = true)
        val running = task.status == Status.QUEUED || task.status == Status.RUNNING
        val action = if (running) DownloadService.PAUSE else DownloadService.RESUME
        // Tapping the bar pauses or resumes.
        bar.setOnClickListener { act(action, task) }

        val buttons = LinearLayout(context)
        val toggle = when (task.status) {
            Status.PAUSED -> "استكمال"
            Status.FAILED -> "إعادة المحاولة"
            else -> "إيقاف مؤقت"
        }
        buttons.addView(button(toggle) { act(action, task) })
        buttons.addView(button("إلغاء") { act(DownloadService.CANCEL, task) })

        addView(title)
        addView(bar, MATCH_PARENT, WRAP_CONTENT)
        addView(info)
        addView(buttons)
        rows[task.id] = Row(title, bar, info)
    }

    private fun update(task: Task) {
        val row = rows[task.id] ?: return
        row.title.text = task.title
        row.bar.progress = (task.percent * 10).toInt()
        val detail = "%.1f%%  من %s  •  المتبقي %s".format(task.percent, task.total, task.remaining)
        row.info.text = when (task.status) {
            Status.QUEUED -> "في الانتظار"
            Status.PAUSED -> "متوقف مؤقتًا  •  $detail"
            Status.FAILED -> "فشل: ${task.error}"
            Status.RUNNING -> when {
                task.total.isEmpty() -> "جاري التجهيز"
                task.percent >= 100 -> "جاري الدمج والحفظ"
                else -> "$detail\nالسرعة ${task.speed}  •  الوقت المتوقع ${task.eta}" +
                    if (task.part > 1) "  •  الجزء ${task.part}" else ""
            }
        }
    }

    private fun act(action: String, task: Task) {
        DownloadService.send(this, action, task.id)
    }

    private fun button(text: String, action: () -> Unit) =
        Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            this.text = text
            setTextColor(color(R.color.accent))
            setOnClickListener { action() }
        }
}
