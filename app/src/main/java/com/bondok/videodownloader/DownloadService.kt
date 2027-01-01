package com.bondok.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

private const val NO_WIFI = "مفيش واي فاي، والتنزيل متظبط على الواي فاي فقط"

class DownloadService : Service() {
    private val queue = Executors.newSingleThreadExecutor()
    private var updated = false
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val root by lazy { File(cacheDir, "downloads") }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel("downloads", "التنزيلات", NotificationManager.IMPORTANCE_LOW)
        )
        // Remove partial files left by tasks that no longer exist.
        root.listFiles()?.filter { Tasks.find(it.name) == null }?.forEach { it.deleteRecursively() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(2, notification("جاري التجهيز", 0))
        val task = Tasks.find(intent?.getStringExtra("id"))
        when (intent?.action) {
            ADD, RESUME -> task?.let { start(it) }
            PAUSE -> task?.let { stop(it); it.status = Status.PAUSED }
            CANCEL -> task?.let {
                stop(it)
                Tasks.all.remove(it)
                // The worker thread deletes the files after the process has ended.
                queue.execute { File(root, it.id).deleteRecursively() }
            }
        }
        stopIfIdle()
        return START_NOT_STICKY
    }

    private fun stop(task: Task) {
        task.run++
        YoutubeDL.getInstance().destroyProcessById(task.id)
    }

    private fun start(task: Task) {
        task.status = Status.QUEUED
        task.error = ""
        val run = ++task.run
        queue.execute {
            if (task.run != run) return@execute
            task.status = Status.RUNNING
            val result = runCatching { download(task, run) }
            mainExecutor.execute { finish(task, run, result) }
        }
    }

    private fun finish(task: Task, run: Int, result: Result<String>) {
        if (task.run != run) return stopIfIdle()
        result.fold({
            Tasks.all.remove(task)
            notify(task.id.hashCode(), notification("تم التنزيل: $it", null))
        }, {
            Log.e("Downloader", "download failed", it)
            task.status = Status.FAILED
            task.error = it.message?.takeLast(300) ?: "خطأ غير معروف"
            notify(task.id.hashCode(), notification("فشل التنزيل، افتح فيديوهاتي", null))
        })
        stopIfIdle()
    }

    private fun stopIfIdle() {
        if (Tasks.all.none { it.status == Status.QUEUED || it.status == Status.RUNNING }) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun download(task: Task, run: Int): String {
        check(networkAllowed()) { NO_WIFI }
        YoutubeDL.getInstance().init(applicationContext)
        FFmpeg.getInstance().init(applicationContext)
        // Sites change often, so refresh yt-dlp. A failed update is not fatal.
        if (!updated) updated = runCatching {
            YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
        }.isSuccess

        // Kept while paused or failed, so yt-dlp continues from the partial file.
        val work = File(root, task.id).apply { mkdirs() }
        val request = YoutubeDLRequest(task.url)
        request.addOption("--no-playlist")
        request.addOption("-o", "${work.absolutePath}/%(title).80B.%(ext)s")
        if (task.quality == "mp3") {
            request.addOption("-x")
            request.addOption("--audio-format", "mp3")
        } else {
            val limit = if (task.quality == "best") "" else "[height<=${task.quality}]"
            request.addOption("-f", "bv*$limit+ba/b$limit/b")
            request.addOption("--merge-output-format", "mp4")
        }
        check(task.run == run) { "stopped" }
        task.part = 0
        var lostWifi = false
        var shown = 0L
        val result = runCatching {
            YoutubeDL.getInstance().execute(request, task.id) { _, _, line ->
                if (!networkAllowed()) lostWifi = true
                if (lostWifi || task.run != run) YoutubeDL.getInstance().destroyProcessById(task.id)
                task.parse(line)
                val now = System.currentTimeMillis()
                if (now - shown > 1000 && task.run == run) {
                    shown = now
                    notify(2, notification("${task.percent.toInt()}%  ${task.speed}", task.percent.toInt()))
                }
            }
        }
        check(!lostWifi) { NO_WIFI }
        result.getOrThrow()
        check(task.run == run) { "stopped" }

        val files = work.listFiles().orEmpty().filter { it.isFile && it.extension != "part" }
        check(files.isNotEmpty()) { "مفيش ملف اتنزل" }
        files.forEach(::saveToDownloads)
        work.deleteRecursively()
        return files.first().name
    }

    private fun networkAllowed(): Boolean {
        if (!prefs().getBoolean("wifiOnly", false)) return true
        val manager = getSystemService(ConnectivityManager::class.java)
        return manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private fun saveToDownloads(file: File) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(
                MediaStore.Downloads.MIME_TYPE,
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                    ?: "application/octet-stream"
            )
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = checkNotNull(contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(contentResolver.openOutputStream(uri)).use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun notify(id: Int, notification: Notification) = notifications.notify(id, notification)

    private fun notification(text: String, progress: Int?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, LibraryActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Notification.Builder(this, "downloads")
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle("منزل الفيديو")
            .setContentText(text)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
        if (progress != null) builder.setProgress(100, progress, progress == 0)
        return builder.build()
    }

    override fun onDestroy() {
        queue.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ADD = "add"
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val CANCEL = "cancel"

        fun send(context: Context, action: String, id: String) {
            context.startForegroundService(
                Intent(context, DownloadService::class.java).setAction(action).putExtra("id", id)
            )
        }
    }
}
