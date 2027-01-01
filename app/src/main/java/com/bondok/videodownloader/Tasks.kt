package com.bondok.videodownloader

import java.util.UUID

enum class Status { QUEUED, RUNNING, PAUSED, FAILED }

class Task(val url: String, val quality: String) {
    val id: String = UUID.randomUUID().toString()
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
        val PERCENT = Regex("([\\d.]+)%")
        val SIZE = Regex("of\\s+~?\\s*([\\d.]+)\\s*([KMGT]?i?B)")
        val SPEED = Regex("at\\s+~?\\s*([\\d.]+\\s*[KMGT]?i?B/s)")
        val ETA = Regex("ETA\\s+([\\d:]+)")
    }
}

/** Downloads that are not finished yet. Changed only on the main thread. */
object Tasks {
    val all = mutableListOf<Task>()
    fun find(id: String?) = all.firstOrNull { it.id == id }
}
