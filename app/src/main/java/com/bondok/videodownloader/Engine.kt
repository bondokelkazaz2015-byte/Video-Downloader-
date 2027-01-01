package com.bondok.videodownloader

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject

fun Context.networkAllowed(): Boolean {
    if (!prefs().getBoolean("wifiOnly", false)) return true
    val manager = getSystemService(ConnectivityManager::class.java)
    return manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}

/** One downloadable quality. A size of 0 means the site does not tell. */
class Choice(val label: String, val format: String, val size: Long)

class Info(val title: String, val choices: List<Choice>)

object Engine {
    private var updated = false

    @Synchronized
    fun prepare(context: Context) {
        val app = context.applicationContext
        YoutubeDL.getInstance().init(app)
        FFmpeg.getInstance().init(app)
        // Sites change often, so refresh yt-dlp. A failed update is not fatal.
        if (!updated && app.networkAllowed()) updated = runCatching {
            YoutubeDL.getInstance().updateYoutubeDL(app, YoutubeDL.UpdateChannel.NIGHTLY)
        }.isSuccess
    }

    fun info(context: Context, url: String): Info {
        prepare(context)
        val request = YoutubeDLRequest(url)
        request.addOption("--no-playlist")
        request.addOption("-J")
        val json = JSONObject(YoutubeDL.getInstance().execute(request).out)
        val duration = json.optDouble("duration", 0.0)
        val array = json.optJSONArray("formats")
        val formats = (0 until (array?.length() ?: 0)).map { array!!.getJSONObject(it) }

        fun size(f: JSONObject): Long {
            val exact = f.optLong("filesize", 0).takeIf { it > 0 } ?: f.optLong("filesize_approx", 0)
            return if (exact > 0) exact else (f.optDouble("tbr", 0.0) * 125 * duration).toLong()
        }
        fun none(f: JSONObject, key: String) = f.optString(key) == "none"

        val audio = formats.filter { none(it, "vcodec") && !none(it, "acodec") }
            .maxByOrNull { it.optDouble("abr", it.optDouble("tbr", 0.0)) }

        val choices = formats
            .filter { !none(it, "vcodec") && it.optInt("height", 0) > 0 }
            .groupBy { it.optInt("height") }
            .toSortedMap(reverseOrder())
            .map { (height, same) ->
                val best = same.maxByOrNull { it.optDouble("tbr", 0.0) }!!
                val id = best.getString("format_id")
                var total = size(best)
                var format = "$id/b[height<=$height]/b"
                if (none(best, "acodec") && audio != null) {
                    format = "$id+${audio.getString("format_id")}/bv*[height<=$height]+ba/b"
                    val extra = size(audio)
                    total = if (total > 0 && extra > 0) total + extra else 0
                }
                Choice("${height}p", format, total)
            }
            .ifEmpty { listOf(Choice("أفضل جودة متاحة", "bv*+ba/b", size(json))) }

        // MP3 is converted at 128 kbit/s, which is 16,000 bytes a second.
        val mp3 = Choice("صوت فقط MP3", "mp3", (duration * 16000).toLong())
        return Info(json.optString("title", "فيديو"), choices + mp3)
    }
}
