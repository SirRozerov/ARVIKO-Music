package org.arviko.music.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import java.text.Normalizer

data class ListEntry(val path: String? = null, val title: String? = null, val artist: String? = null, val songId: Long? = null)

data class FoundList(val name: String, val source: String, val entries: List<ListEntry>)

data class MatchResult(val songs: List<Song>, val missing: List<String>)

object PlaylistImporter {
    fun scan(context: Context): List<FoundList> = scanFiles(context) + scanSystem(context)

    private fun scanFiles(context: Context): List<FoundList> {
        val uri = MediaStore.Files.getContentUri("external")
        val out = ArrayList<FoundList>()
        val sel = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME), sel, arrayOf("%.m3u", "%.m3u8"), null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    val text = runCatching { context.contentResolver.openInputStream(ContentUris.withAppendedId(uri, c.getLong(0)))?.bufferedReader()?.readText() }.getOrNull() ?: continue
                    val entries = parseM3u(text)
                    if (entries.isNotEmpty()) out += FoundList(name.substringBeforeLast('.'), "Archivo $name", entries)
                }
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun scanSystem(context: Context): List<FoundList> {
        val out = ArrayList<FoundList>()
        runCatching {
            context.contentResolver.query(MediaStore.Audio.Playlists.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Playlists._ID, MediaStore.Audio.Playlists.NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val ids = ArrayList<ListEntry>()
                    context.contentResolver.query(MediaStore.Audio.Playlists.Members.getContentUri("external", id), arrayOf(MediaStore.Audio.Playlists.Members.AUDIO_ID), null, null, MediaStore.Audio.Playlists.Members.PLAY_ORDER)?.use { m ->
                        while (m.moveToNext()) ids += ListEntry(songId = m.getLong(0))
                    }
                    if (ids.isNotEmpty()) out += FoundList(c.getString(1) ?: "Lista", "Lista del sistema", ids)
                }
            }
        }
        return out
    }

    fun parseM3u(text: String): List<ListEntry> {
        val out = ArrayList<ListEntry>()
        var title: String? = null
        var artist: String? = null
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", true)) {
                val label = line.substringAfter(',', "")
                if (label.contains(" - ")) { artist = label.substringBefore(" - ").trim(); title = label.substringAfter(" - ").trim() } else { artist = null; title = label.trim().ifBlank { null } }
            } else if (!line.startsWith("#")) {
                out += ListEntry(path = line, title = title, artist = artist)
                title = null; artist = null
            }
        }
        return out
    }

    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    private fun cleanPath(p: String) = p.replace('\\', '/').removePrefix("file://").lowercase()

    fun match(list: FoundList, songs: List<Song>): MatchResult {
        val byId = songs.associateBy { it.id }
        val byName = songs.groupBy { cleanPath(it.path).substringAfterLast('/') }
        val byTitle = songs.groupBy { norm(it.title) }
        val found = ArrayList<Song>()
        val missing = ArrayList<String>()
        for (e in list.entries) {
            val song = e.songId?.let { byId[it] } ?: matchPath(e, byName) ?: matchTitle(e, byTitle)
            if (song != null) found += song else missing += e.path?.replace('\\', '/')?.substringAfterLast('/') ?: "Canción ${e.songId}"
        }
        return MatchResult(found, missing)
    }

    private fun matchPath(e: ListEntry, byName: Map<String, List<Song>>): Song? {
        val path = cleanPath(e.path ?: return null)
        val candidates = byName[path.substringAfterLast('/')] ?: return null
        return candidates.maxByOrNull { c -> val cp = cleanPath(c.path); if (path.endsWith(cp) || cp.endsWith(path)) cp.length + 1000 else commonTail(path, cp) }
    }

    private fun commonTail(a: String, b: String): Int { var i = 0; while (i < a.length && i < b.length && a[a.length - 1 - i] == b[b.length - 1 - i]) i++; return i }

    private fun matchTitle(e: ListEntry, byTitle: Map<String, List<Song>>): Song? {
        val title = e.title ?: e.path?.replace('\\', '/')?.substringAfterLast('/')?.substringBeforeLast('.') ?: return null
        val c = byTitle[norm(title)] ?: return null
        val artist = e.artist?.let { norm(it) }
        return if (artist != null) c.firstOrNull { norm(it.artist) == artist } ?: c.first() else c.first()
    }
}
