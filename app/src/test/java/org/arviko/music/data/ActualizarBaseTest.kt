package org.arviko.music.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActualizarBaseTest {
    /** Las tablas son las de la 0.9.2, la versión que tiene la gente instalada. */
    @Test fun alActualizarDesdeLaPublicadaNoSePierdeNada() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val archivo = app.getDatabasePath("music.db").apply { parentFile!!.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { db ->
            listOf(
                "CREATE TABLE `playlist` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `coverPath` TEXT)",
                "CREATE TABLE `playlist_item` (`playlistId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `songId` INTEGER NOT NULL, PRIMARY KEY(`playlistId`, `position`))",
                "CREATE TABLE `favorite` (`songId` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))",
                "CREATE TABLE `play` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER NOT NULL, `playedAt` INTEGER NOT NULL, `listenedMs` INTEGER NOT NULL)",
                "CREATE INDEX `index_play_songId` ON `play` (`songId`)",
                "CREATE INDEX `index_play_playedAt` ON `play` (`playedAt`)",
                "CREATE TABLE `telegram_song` (`chatId` INTEGER NOT NULL, `messageId` INTEGER NOT NULL, `songId` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `coverPath` TEXT, `downloadedAt` INTEGER NOT NULL, PRIMARY KEY(`chatId`, `messageId`))",
                "CREATE INDEX `index_telegram_song_songId` ON `telegram_song` (`songId`)",
                "CREATE TABLE `song_edit` (`songId` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT NOT NULL, `genre` TEXT NOT NULL, `year` TEXT NOT NULL, `track` TEXT NOT NULL, `composer` TEXT NOT NULL, `comment` TEXT NOT NULL, `coverPath` TEXT, PRIMARY KEY(`songId`))",
                "INSERT INTO playlist VALUES (1, 'Viaje', NULL), (4, 'Fiesta', '/foto.jpg')",
                "INSERT INTO playlist_item VALUES (1, 0, 10), (1, 1, 11), (4, 0, 12)",
                "INSERT INTO favorite VALUES (10, 5)",
                "INSERT INTO play VALUES (1, 10, 6, 7000)",
            ).forEach(db::execSQL)
            db.version = 4
        }
        val base = MusicDb.create(app)
        runBlocking {
            val sql = base.openHelper.writableDatabase
            fun filas(q: String) = sql.query(q).use { c -> buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } }
            assertEquals(listOf(listOf("1", "Viaje", null, "1"), listOf("4", "Fiesta", "/foto.jpg", "4")), filas("SELECT id, name, coverPath, orden FROM playlist ORDER BY id"))
            assertEquals(listOf(listOf("10"), listOf("11"), listOf("12")), filas("SELECT songId FROM playlist_item ORDER BY playlistId, position"))
            assertEquals(listOf(listOf("10", "5")), filas("SELECT songId, addedAt FROM favorite"))
            assertEquals(listOf(listOf("10", "7000")), filas("SELECT songId, listenedMs FROM play"))
        }
        base.close()
    }
}
