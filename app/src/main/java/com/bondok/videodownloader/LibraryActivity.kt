package com.bondok.videodownloader

import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView

/** Lists the videos and audio this app has downloaded. */
class LibraryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val names = mutableListOf<String>()
        val uris = mutableListOf<Uri>()
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        contentResolver.query(
            collection,
            arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME),
            "mime_type LIKE 'video/%' OR mime_type LIKE 'audio/%'",
            null,
            "date_added DESC"
        )?.use {
            while (it.moveToNext()) {
                uris += ContentUris.withAppendedId(collection, it.getLong(0))
                names += it.getString(1)
            }
        }

        val list = ListView(this).apply {
            fitsSystemWindows = true
            adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, names)
            setOnItemClickListener { _, _, position, _ ->
                startActivity(Intent(context, PlayerActivity::class.java).setData(uris[position]))
            }
        }
        val empty = TextView(this).apply {
            text = "مفيش فيديوهات متنزلة لسه"
            textSize = 18f
        }
        setContentView(if (names.isEmpty()) empty.apply { setPadding(dp(24), dp(64), dp(24), 0) } else list)
    }
}
