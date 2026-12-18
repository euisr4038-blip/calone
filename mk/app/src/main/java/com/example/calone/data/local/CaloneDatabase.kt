package com.example.calone.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.IptvChannel
import com.example.calone.model.StreamProtocol
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

@Entity(tableName = "playlists")
data class PlaylistEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val sourceUrl: String,
  val channelCount: Int,
  val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "channels")
data class ChannelEntity(
  @PrimaryKey val id: String,
  val name: String,
  val streamUrl: String,
  val tvgId: String = "",
  val groupTitle: String,
  val logoUrl: String,
  val mimeTypeHint: String?,
  val protocolOverride: String,
  val userAgent: String,
  val referrer: String,
  val isLive: Boolean,
  val isFavorite: Boolean = false,
  val drmScheme: String,
  val drmLicenseUrl: String,
  val drmAuthHeader: String,
  val drmCustomHeadersJson: String,
  val drmMultiSession: Boolean,
  val drmForceClearSession: Boolean,
  val drmLicenseTimeoutMs: Int,
  val drmRequireSecureDecoder: Boolean,
  val playlistId: Long,
  val sortOrder: Int = 0
)

fun ChannelEntity.toDomain(): IptvChannel {
  val parsedHeaders = mutableMapOf<String, String>()
  if (drmCustomHeadersJson.isNotBlank()) {
    runCatching {
      val obj = JSONObject(drmCustomHeadersJson)
      obj.keys().forEach { key ->
        parsedHeaders[key] = obj.optString(key, "")
      }
    }
  }
  return IptvChannel(
    id = id,
    name = name,
    streamUrl = streamUrl,
    tvgId = tvgId,
    groupTitle = groupTitle,
    logoUrl = logoUrl,
    mimeTypeHint = mimeTypeHint,
    protocolOverride = runCatching { StreamProtocol.valueOf(protocolOverride) }.getOrDefault(StreamProtocol.AUTO),
    userAgent = userAgent,
    referrer = referrer,
    isLive = isLive,
    isFavorite = isFavorite,
    sortOrder = sortOrder,
    drmConfig = ChannelDrmConfig(
      scheme = runCatching { DrmSchemeType.valueOf(drmScheme) }.getOrDefault(DrmSchemeType.NONE),
      licenseUrl = drmLicenseUrl,
      authorizationHeader = drmAuthHeader,
      customHeaders = parsedHeaders,
      multiSession = drmMultiSession,
      forceClearSession = drmForceClearSession,
      licenseTimeoutMs = drmLicenseTimeoutMs,
      requireSecureDecoder = drmRequireSecureDecoder
    ),
    playlistId = playlistId
  )
}

fun IptvChannel.toEntity(sortOrder: Int = this.sortOrder): ChannelEntity {
  val headersJson = JSONObject().apply {
    drmConfig.customHeaders.forEach { (k, v) -> put(k, v) }
  }.toString()
  return ChannelEntity(
    id = id,
    name = name,
    streamUrl = streamUrl,
    tvgId = tvgId,
    groupTitle = groupTitle,
    logoUrl = logoUrl,
    mimeTypeHint = mimeTypeHint,
    protocolOverride = protocolOverride.name,
    userAgent = userAgent,
    referrer = referrer,
    isLive = isLive,
    isFavorite = isFavorite,
    drmScheme = drmConfig.scheme.name,
    drmLicenseUrl = drmConfig.licenseUrl,
    drmAuthHeader = drmConfig.authorizationHeader,
    drmCustomHeadersJson = headersJson,
    drmMultiSession = drmConfig.multiSession,
    drmForceClearSession = drmConfig.forceClearSession,
    drmLicenseTimeoutMs = drmConfig.licenseTimeoutMs,
    drmRequireSecureDecoder = drmConfig.requireSecureDecoder,
    playlistId = playlistId,
    sortOrder = sortOrder
  )
}

@Dao
interface ChannelDao {
  @Query("SELECT COUNT(*) || ':' || COALESCE(SUM(LENGTH(name) + LENGTH(streamUrl)), 0) FROM channels")
  fun observeChannelSignature(): Flow<String>

  @Query("SELECT * FROM channels ORDER BY sortOrder ASC, name ASC LIMIT :limit OFFSET :offset")
  suspend fun getChannelsPage(limit: Int, offset: Int): List<ChannelEntity>

  suspend fun getAllChannelsChunked(pageSize: Int = 150): List<ChannelEntity> {
    val result = ArrayList<ChannelEntity>()
    var offset = 0
    while (true) {
      val page = getChannelsPage(limit = pageSize, offset = offset)
      if (page.isEmpty()) break
      result.addAll(page)
      if (page.size < pageSize) break
      offset += pageSize
    }
    return result
  }

  @Query("SELECT COUNT(*) FROM channels")
  suspend fun countChannels(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChannel(channel: ChannelEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChannels(channels: List<ChannelEntity>)

  @Query("UPDATE channels SET isFavorite = :isFavorite WHERE id = :id")
  suspend fun updateFavorite(id: String, isFavorite: Boolean)

  @Query("UPDATE channels SET sortOrder = :sortOrder WHERE id = :id")
  suspend fun updateSortOrder(id: String, sortOrder: Int)

  @Query("DELETE FROM channels WHERE id = :id")
  suspend fun deleteChannelById(id: String)

  @Query("DELETE FROM channels WHERE playlistId = :playlistId")
  suspend fun deleteByPlaylistId(playlistId: Long)
}

@Dao
interface PlaylistDao {
  @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
  fun observePlaylists(): Flow<List<PlaylistEntity>>

  @Query("SELECT * FROM playlists WHERE sourceUrl = :sourceUrl LIMIT 1")
  suspend fun getBySourceUrl(sourceUrl: String): PlaylistEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlaylist(playlist: PlaylistEntity): Long

  @Query("DELETE FROM playlists WHERE id = :id")
  suspend fun deletePlaylist(id: Long)
}

@Database(
  entities = [ChannelEntity::class, PlaylistEntity::class],
  version = 2,
  exportSchema = false
)
abstract class CaloneDatabase : RoomDatabase() {
  abstract fun channelDao(): ChannelDao
  abstract fun playlistDao(): PlaylistDao

  companion object {
    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE channels ADD COLUMN tvgId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE channels ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
      }
    }

    @Volatile
    private var INSTANCE: CaloneDatabase? = null

    fun getInstance(context: Context): CaloneDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          CaloneDatabase::class.java,
          "calone_iptv.db"
        )
          .addMigrations(MIGRATION_1_2)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
