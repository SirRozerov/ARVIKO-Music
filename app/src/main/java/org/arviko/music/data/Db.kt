package org.arviko.music.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlist")
data class PlaylistEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val coverPath: String? = null, val orden: Int = 0, val foto: String? = null) {
    /** La foto que eligió la persona va delante; sin ella, la del canal. */
    val portada get() = foto ?: coverPath
}

@Entity(tableName = "telegram_song", primaryKeys = ["chatId", "messageId"], indices = [Index("songId")])
data class TelegramSong(
    val chatId: Long,
    val messageId: Long,
    val songId: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val coverPath: String?,
    val downloadedAt: Long,
)

/** Lo que la persona cambió de una canción. Vive solo aquí: el archivo del teléfono no se toca. */
@Entity(tableName = "song_edit")
data class SongEdit(
    @PrimaryKey val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val year: String,
    val track: String,
    val composer: String,
    val comment: String,
    val coverPath: String?,
)

@Entity(tableName = "playlist_item", primaryKeys = ["playlistId", "position"])
data class PlaylistItem(val playlistId: Long, val position: Int, val songId: Long)

@Entity(tableName = "favorite")
data class Favorite(@PrimaryKey val songId: Long, val addedAt: Long)

@Entity(tableName = "play", indices = [Index("songId"), Index("playedAt")])
data class Play(@PrimaryKey(autoGenerate = true) val id: Long = 0, val songId: Long, val playedAt: Long, val listenedMs: Long = -1, @ColumnInfo(defaultValue = "") val titulo: String = "", @ColumnInfo(defaultValue = "") val artista: String = "")

/** Lo que se sabe de una canción en el historial. Sin nombre: nunca se vio, o la persona la ocultó. */
data class NombreGuardado(val songId: Long, val titulo: String, val artista: String)

data class PlayCount(val songId: Long, val total: Int)

/** Una misma canción puede estar varias veces en una lista: [vez] dice cuál de ellas es, contando desde 1. */
data class EnLista(val songId: Long, val vez: Int)

class Repeticiones {
    private val veces = HashMap<Long, Int>()
    fun siguiente(songId: Long) = EnLista(songId, veces.merge(songId, 1, Int::plus)!!)
}

/** Las canciones que ya no están en el teléfono no salen en pantalla ni en [orden]: conservan su sitio. */
fun reordenar(ids: List<Long>, orden: List<EnLista>): List<Long> {
    val sitios = Repeticiones().let { r -> ids.map(r::siguiente) }
    val hay = sitios.toSet()
    val movidas = orden.filter { it in hay }.distinct()
    val siguiente = movidas.iterator()
    val seMueven = movidas.toSet()
    return sitios.map { if (it in seMueven) siguiente.next().songId else it.songId }
}

data class TelegramKey(val chatId: Long, val messageId: Long, val songId: Long)

@Dao
interface MusicDao {
    @Query("SELECT * FROM playlist ORDER BY orden, id") fun playlists(): Flow<List<PlaylistEntity>>
    @Query("SELECT * FROM playlist_item ORDER BY playlistId, position") fun items(): Flow<List<PlaylistItem>>
    @Query("SELECT songId FROM playlist_item WHERE playlistId = :id ORDER BY position")
    suspend fun songIds(id: Long): List<Long>
    @Insert suspend fun insertarTalCual(p: PlaylistEntity): Long
    @Query("SELECT COALESCE(MAX(orden) + 1, 0) FROM playlist") suspend fun siguienteOrden(): Int
    @Query("UPDATE playlist SET orden = :orden WHERE id = :id") suspend fun ponerOrden(id: Long, orden: Int)
    @Query("UPDATE playlist SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM playlist WHERE id = :id") suspend fun deletePlaylist(id: Long)
    @Query("DELETE FROM playlist_item WHERE playlistId = :id") suspend fun clearItems(id: Long)
    @Insert suspend fun insertItems(items: List<PlaylistItem>)
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_item WHERE playlistId = :id")
    suspend fun nextPosition(id: Long): Int

    @Query("UPDATE playlist SET coverPath = :path WHERE id = :id") suspend fun setPlaylistCover(id: Long, path: String?)
    @Query("UPDATE playlist SET foto = :ruta WHERE id = :id") suspend fun ponerFoto(id: Long, ruta: String?): Int

    @Query("SELECT * FROM telegram_song") suspend fun telegramSongs(): List<TelegramSong>
    @Query("SELECT * FROM telegram_song WHERE chatId = :chatId AND messageId = :messageId")
    suspend fun telegramSong(chatId: Long, messageId: Long): TelegramSong?
    @Query("SELECT * FROM telegram_song WHERE chatId = :chatId ORDER BY messageId") suspend fun telegramSongsOf(chatId: Long): List<TelegramSong>
    @Query("SELECT chatId, messageId, songId FROM telegram_song") fun telegramKeys(): Flow<List<TelegramKey>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTelegramSong(s: TelegramSong)

    @Query("SELECT * FROM song_edit") suspend fun songEdits(): List<SongEdit>
    @Query("SELECT * FROM song_edit") fun songEditsFlow(): Flow<List<SongEdit>>
    @Query("SELECT * FROM song_edit WHERE songId = :id") suspend fun songEdit(id: Long): SongEdit?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSongEdit(e: SongEdit)
    @Query("DELETE FROM song_edit WHERE songId = :id") suspend fun deleteSongEdit(id: Long)

    @Query("SELECT songId FROM favorite ORDER BY addedAt DESC") fun favorites(): Flow<List<Long>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addFavorite(f: Favorite)
    @Query("DELETE FROM favorite WHERE songId = :id") suspend fun removeFavorite(id: Long)

    @Insert suspend fun addPlay(p: Play): Long
    @Query("UPDATE play SET listenedMs = MAX(listenedMs, :ms) WHERE id = :id") suspend fun setListened(id: Long, ms: Long)
    // Hasta la 0.6.6 se guardaba el tiempo desde el encendido en vez de la fecha: esas reproducciones salían como de 1970.
    @Query("UPDATE play SET playedAt = playedAt + :encendido WHERE playedAt < 1000000000000")
    suspend fun repararFechas(encendido: Long)
    @Query("SELECT songId FROM play ORDER BY id DESC LIMIT 200") fun history(): Flow<List<Long>>
    @Query("SELECT songId, COUNT(*) AS total FROM play GROUP BY songId ORDER BY total DESC LIMIT 100")
    fun mostPlayed(): Flow<List<PlayCount>>
    @Query("SELECT songId, COUNT(*) AS total FROM play WHERE playedAt >= :since GROUP BY songId ORDER BY total DESC LIMIT 30")
    fun mostPlayedSince(since: Long): Flow<List<PlayCount>>
    @Query("SELECT * FROM play") fun allPlays(): Flow<List<Play>>
    @Query("DELETE FROM play") suspend fun clearHistory()
    @Query("SELECT DISTINCT songId, titulo, artista FROM play") suspend fun nombresGuardados(): List<NombreGuardado>
    @Query("UPDATE play SET titulo = :titulo, artista = :artista WHERE songId = :songId") suspend fun ponerNombre(songId: Long, titulo: String, artista: String)

    @Query("SELECT * FROM playlist ORDER BY orden, id") suspend fun todasLasListas(): List<PlaylistEntity>
    @Query("SELECT * FROM playlist_item ORDER BY playlistId, position") suspend fun todoLoDeLasListas(): List<PlaylistItem>
    @Query("SELECT * FROM favorite") suspend fun todasLasFavoritas(): List<Favorite>
    @Query("SELECT * FROM play ORDER BY id") suspend fun todasLasReproducciones(): List<Play>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addFavorites(l: List<Favorite>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addSongEdits(l: List<SongEdit>)
    @Insert suspend fun addPlays(l: List<Play>)

    /** Una canción borrada del teléfono sigue contando en los resúmenes por su nombre; el de una oculta se olvida, para que no aparezca ahí si luego la borran. */
    @Transaction
    suspend fun ponerNombresAlDia(aLaVista: Map<Long, Song>, ocultas: Set<Long>) {
        val guardados = nombresGuardados()
        for ((id, filas) in guardados.groupBy { it.songId }) {
            val titulo: String; val artista: String
            val s = aLaVista[id]
            if (s != null) { titulo = s.title; artista = s.artist } else if (id in ocultas) { titulo = ""; artista = "" } else continue
            if (filas.any { it.titulo != titulo || it.artista != artista }) ponerNombre(id, titulo, artista)
        }
    }

    /** Una lista nueva va siempre al final. */
    @Transaction
    suspend fun insert(p: PlaylistEntity): Long = insertarTalCual(p.copy(orden = siguienteOrden()))

    @Transaction
    suspend fun ordenarListas(ids: List<Long>) = ids.forEachIndexed { i, id -> ponerOrden(id, i) }

    @Transaction
    suspend fun ordenarCanciones(id: Long, orden: List<EnLista>) {
        val nuevas = reordenar(songIds(id), orden)
        clearItems(id)
        insertItems(nuevas.mapIndexed { i, s -> PlaylistItem(id, i, s) })
    }

    @Transaction
    suspend fun ponerCanciones(id: Long, songIds: List<Long>) {
        clearItems(id)
        insertItems(songIds.mapIndexed { i, s -> PlaylistItem(id, i, s) })
    }

    @Transaction
    suspend fun appendToPlaylist(id: Long, songIds: List<Long>) {
        var pos = nextPosition(id)
        insertItems(songIds.map { PlaylistItem(id, pos++, it) })
    }

    /** Lo que añade la persona va de primero, en el orden en que lo eligió. */
    @Transaction
    suspend fun ponerDePrimeras(id: Long, nuevas: List<Long>) = ponerCanciones(id, nuevas + songIds(id))

    @Transaction
    suspend fun removeFromPlaylist(id: Long, quitar: Set<EnLista>) {
        val vistas = Repeticiones()
        val kept = songIds(id).filter { vistas.siguiente(it) !in quitar }
        clearItems(id)
        insertItems(kept.mapIndexed { i, s -> PlaylistItem(id, i, s) })
    }
}

@Database(entities = [PlaylistEntity::class, PlaylistItem::class, Favorite::class, Play::class, TelegramSong::class, SongEdit::class], version = 7, exportSchema = false)
abstract class MusicDb : RoomDatabase() {
    abstract fun dao(): MusicDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `playlist` ADD COLUMN `coverPath` TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `telegram_song` (`chatId` INTEGER NOT NULL, `messageId` INTEGER NOT NULL, " +
                        "`songId` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, " +
                        "`coverPath` TEXT, `downloadedAt` INTEGER NOT NULL, PRIMARY KEY(`chatId`, `messageId`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_telegram_song_songId` ON `telegram_song` (`songId`)")
            }
        }

        // Las reproducciones antiguas se quedan con -1: se siguen contando con la duración completa, como antes.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `play` ADD COLUMN `listenedMs` INTEGER NOT NULL DEFAULT -1")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `song_edit` (`songId` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT NOT NULL, " +
                        "`genre` TEXT NOT NULL, `year` TEXT NOT NULL, `track` TEXT NOT NULL, `composer` TEXT NOT NULL, `comment` TEXT NOT NULL, `coverPath` TEXT, PRIMARY KEY(`songId`))",
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `playlist` ADD COLUMN `orden` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `playlist` SET `orden` = `id`")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE `playlist` ADD COLUMN `foto` TEXT")
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `play` ADD COLUMN `titulo` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `play` ADD COLUMN `artista` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): MusicDb =
            Room.databaseBuilder(context, MusicDb::class.java, "music.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
    }
}
