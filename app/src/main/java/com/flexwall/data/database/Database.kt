package com.flexwall.data.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import com.flexwall.domain.model.MediaType
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.QualityMode
import com.flexwall.domain.model.ScaleMode
import com.flexwall.domain.model.WallpaperSource
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "wallpapers", indices = [Index("mediaUri", unique = true), Index("createdAt")])
data class WallpaperEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String?,
    val category: String?,
    val mediaType: MediaType,
    val mimeType: String,
    val source: WallpaperSource,
    val thumbnailUri: String?,
    val mediaUri: String,
    val width: Int,
    val height: Int,
    val durationMs: Long?,
    val sizeBytes: Long,
    val author: String?,
    val license: String?,
    val attribution: String?,
    val createdAt: Long,
)

@Entity(
    tableName = "favorites",
    foreignKeys = [ForeignKey(WallpaperEntity::class, ["id"], ["wallpaperId"], onDelete = ForeignKey.CASCADE)],
)
data class FavoriteEntity(@PrimaryKey val wallpaperId: String, val createdAt: Long)

/** Una fila por fondo: la última vez que se abrió. */
@Entity(
    tableName = "history",
    foreignKeys = [ForeignKey(WallpaperEntity::class, ["id"], ["wallpaperId"], onDelete = ForeignKey.CASCADE)],
)
data class HistoryEntity(@PrimaryKey val wallpaperId: String, val viewedAt: Long)

@Entity(
    tableName = "screen_profiles",
    foreignKeys = [ForeignKey(WallpaperEntity::class, ["id"], ["wallpaperId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("wallpaperId")],
)
data class ScreenProfileEntity(
    @PrimaryKey val profileId: ProfileId,
    val wallpaperId: String?,
    val scaleMode: ScaleMode,
    val zoom: Float,
    val positionX: Float,
    val positionY: Float,
    val muted: Boolean,
    val loopEnabled: Boolean,
    val qualityMode: QualityMode,
)

data class WallpaperRow(@Embedded val wallpaper: WallpaperEntity, val favorite: Boolean)

private const val SELECT =
    "SELECT w.*, EXISTS(SELECT 1 FROM favorites f WHERE f.wallpaperId = w.id) AS favorite FROM wallpapers w"

@Dao
interface LibraryDao {
    @Query("$SELECT ORDER BY w.createdAt DESC")
    fun observeAll(): Flow<List<WallpaperRow>>

    @Query("$SELECT WHERE w.id = :id")
    fun observe(id: String): Flow<WallpaperRow?>

    @Query("$SELECT JOIN history h ON h.wallpaperId = w.id ORDER BY h.viewedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<WallpaperRow>>

    @Query("SELECT * FROM wallpapers WHERE id = :id")
    suspend fun find(id: String): WallpaperEntity?

    @Query("SELECT id FROM wallpapers WHERE mediaUri = :uri")
    suspend fun findIdByUri(uri: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(items: List<WallpaperEntity>)

    @Query("UPDATE wallpapers SET title = :title WHERE id = :id")
    suspend fun rename(id: String, title: String)

    @Query("DELETE FROM wallpapers WHERE id = :id")
    suspend fun delete(id: String)

    @Upsert
    suspend fun addFavorite(item: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE wallpaperId = :id")
    suspend fun removeFavorite(id: String)

    @Upsert
    suspend fun addHistory(item: HistoryEntity)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query("SELECT * FROM screen_profiles")
    fun observeProfiles(): Flow<List<ScreenProfileEntity>>

    @Upsert
    suspend fun saveProfile(profile: ScreenProfileEntity)
}

/** Al cambiar el esquema hay que subir la versión y añadir una Migration: nunca se borra la base del usuario. */
@Database(
    entities = [WallpaperEntity::class, FavoriteEntity::class, HistoryEntity::class, ScreenProfileEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class FlexwallDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
}
