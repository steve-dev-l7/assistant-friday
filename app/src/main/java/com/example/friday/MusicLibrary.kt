package com.example.friday

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import java.io.File
import androidx.core.content.edit


data class Track(
    val id: Long, val title: String, val artist: String,
    val album: String, val folder: String, val uri: Uri
)

data class MusicFolder(val path: String, val count: Int, val suggested: Boolean)

object MusicLibrary {
    private const val REQUIRE_IS_MUSIC = true
    private const val MIN_MS = 80_000L
    private val BAD_EXT = setOf("opus", "amr", "3gp", "awb")
    private val SUSPICIOUS = listOf( "whatsapp", "telegram", "record", "call", "voice",
        "ringtone", "notification", "alarm", "/android/media/", "/android/data/")

    private fun suspicious(path: String) = path.lowercase().let{p -> SUSPICIOUS.any{it in p}}
    private fun prefs(c: Context) = c.getSharedPreferences("music", Context.MODE_PRIVATE)

    private fun scanAll(ctx: Context): List<Track>{
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DATA,
        )
        var sel = "${MediaStore.Audio.Media.DURATION} >= $MIN_MS"
        if (REQUIRE_IS_MUSIC) sel += " AND ${MediaStore.Audio.Media.IS_MUSIC} != 0"

        val out = ArrayList<Track>()
        ctx.contentResolver.query(
            collection, projection, sel, null, "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { c ->
            val idC = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleC = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistC = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumC = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val dataC = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            while (c.moveToNext()) {
                val path = c.getString(dataC) ?: continue
                if (path.substringAfterLast('.', "").lowercase() in BAD_EXT) continue
                val id = c.getLong(idC)
                out += Track(
                    id = id,
                    title = c.getString(titleC) ?: "Unknown",
                    artist = c.getString(artistC)?.takeIf { it != "<unknown>" } ?: "",
                    album = c.getString(albumC) ?: "",
                    folder = File(path).parent ?: "",
                    uri = ContentUris.withAppendedId(collection, id)
                )
            }
        }
        return out
    }
    // User folders select pannirundha adhu, illana auto-filter
    fun tracks(ctx: Context): List<Track> {
        val all = scanAll(ctx)
        Log.d("MusicLibrary", "tracks: $all")
        val enabled = prefs(ctx).getStringSet("folders", null)
        return if (enabled != null) all.filter { it.folder in enabled }
        else all.filter { !suspicious(it.folder) }


    }

    fun folders(ctx: Context): List<MusicFolder> =
        scanAll(ctx).groupBy { it.folder }
            .map { (f, l) -> MusicFolder(f, l.size, !suspicious(f)) }
            .sortedByDescending { it.count }

    fun saveEnabledFolders(ctx: Context, folders: Set<String>) =
        prefs(ctx).edit { putStringSet("folders", folders) }
}