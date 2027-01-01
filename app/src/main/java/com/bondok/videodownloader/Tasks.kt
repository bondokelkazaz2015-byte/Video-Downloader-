package com.bondok.videodownloader

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class Status { QUEUED, RUNNING, PAUSED, FAILED }

class Task(
    val url: String,
    val quality: String,
    val id: String = UUID.randomUUID().toString()
) {
    @Volatile var status = Status.QUEUED
    /** Bumped on pause, cancel and resume so an older worker knows to stop. */
    @Volatile var run = 0
    @Volatile var title = url
    @Volatile var percent = 0f
    @Volatile var total = ""
    @Volatile var remaining = ""
    @Volatile var speed = ""
    @Volatile var eta = ""
    @Volatile var part = 0
    @Volatile var error = ""
    @Volatile var lastPersist = 0L

    fun parse(line: String) {
        if ("Destination:" in line) {
            part++
            title = line.substringAfter("Destination:").trim().substringAfterLast('/')
        }
        SIZE.find(line)?.let {
            val size = it.groupValues[1].toFloat()
            val unit = it.groupValues[2]
            percent = PERCENT.find(line)?.groupValues?.get(1)?.toFloat() ?: percent
            total = "%.1f %s".format(size, unit)
            remaining = "%.1f %s".format(size * (100 - percent) / 100, unit)
            speed = SPEED.find(line)?.groupValues?.get(1) ?: ""
            eta = ETA.find(line)?.groupValues?.get(1) ?: ""
        }
    }

    private companion object {
        val PERCENT = Regex("([\\\\d.]+)%")
        val SIZE = Regex("of\\\\s+~?\\\\s*([\\\\d.]+)\\\\s*([KMGT]?i?B)")
        val SPEED = Regex("at\\\\s+~?\\\\s*([\\\\d.]+\\\\s*[KMGT]?i?B/s)")
        val ETA = Regex("ETA\\\\s+([\\\\d:]+)")
    }
}

/** Persist active jobs so process death does not erase the queue or partial downloads. */
object Tasks {
    private const val PREFS = "download_queue"
    private const val KEY = "tasks"
    val all = mutableListOf<Task>()

    @Synchronized
    fun load(context: Context) {
        if (all.isNotEmpty()) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val task = Task(item.getString("url"), item.getString("quality"), item.getString("id"))
                task.title = item.optString("title", task.url)
                task.percent = item.optDouble("percent", 0.0).toFloat()
                task.total = item.optString("total")
                task.remaining = item.optString("remaining")
                task.error = item.optString("error")
                // A process cannot safely resume a live yt-dlp process. Keep its partial
                // files and present it as paused so the user can resume it explicitly.
                task.status = if (item.optString("status") == Status.FAILED.name) Status.FAILED else Status.PAUSED
                all.add(task)
            }
        }
    }

    @Synchronized
    fun save(context: Context) {
        val array = JSONArray()
        all.forEach { task ->
            array.put(JSONObject().apply {
                put("id", task.id)
                put("url", task.url)
                put("quality", task.quality)
                put("title", task.title)
                put("status", task.status.name)
                put("percent", task.percent.toDouble())
                put("total", task.total)
                put("remaining", task.remaining)
                put("error", task.error)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, array.toString()).apply()
    }

    fun find(id: String?) = all.firstOrNull { it.id == id }
}
