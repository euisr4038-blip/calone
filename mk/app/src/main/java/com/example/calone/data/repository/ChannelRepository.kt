package com.example.calone.data.repository

import android.content.Context
import android.util.Log
import com.example.calone.data.local.CaloneDatabase
import com.example.calone.data.local.ChannelDao
import com.example.calone.data.local.PlaylistDao
import com.example.calone.data.local.PlaylistEntity
import com.example.calone.data.local.toDomain
import com.example.calone.data.local.toEntity
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.IptvChannel
import com.example.calone.model.StreamProtocol
import com.example.calone.player.stream.StreamResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class ChannelRepository(
  private val channelDao: ChannelDao,
  private val playlistDao: PlaylistDao,
  private val streamResolver: StreamResolver = StreamResolver(),
  @Suppress("unused") private val database: CaloneDatabase? = null
) {

  companion object {
    const val REFERENCE_PLAYLIST_SOURCE = "local://reference"
    const val ID_PLAYLIST_ASSET = "id_iptv_playlist.m3u"
    const val ID_PLAYLIST_SOURCE = "local://asset/id_iptv_playlist.m3u"
    const val DHANYTV_ASSET = "dhanytv.m3u"
    const val DHANYTV_ASSET_SOURCE = "local://asset/dhanytv.m3u"
    const val DHANYTV_TELEVIZO_ID_ASSET = "dhanytv_televizo_id.m3u8"
    const val DHANYTV_TELEVIZO_ID_SOURCE = "local://asset/dhanytv_televizo_id.m3u8"
    const val DHANYTV_TELEVIZO_ASSET = "dhanytv_televizo.m3u8"
    const val DHANYTV_TELEVIZO_SOURCE = "local://asset/dhanytv_televizo.m3u8"
    const val LOKAL_CAMPUR_ASSET = "iptv_lokal_campur.m3u"
    const val LOKAL_CAMPUR_SOURCE = "local://asset/iptv_lokal_campur.m3u"
    const val DHANYTV_PLAYLIST_URL = "https://bit.ly/dhanytv"
    private const val SEED_PREFS = "calone_seed_prefs"
    private const val KEY_SEED_VERSION = "seed_version"
    private const val CURRENT_SEED_VERSION = 7
    private const val CHANNEL_QUERY_PAGE_SIZE = 150
  }

  private val _channelsState = MutableStateFlow<List<IptvChannel>>(emptyList())
  val channelsFlow: Flow<List<IptvChannel>> = _channelsState.asStateFlow()

  private suspend fun refreshFromDatabase() {
    val loaded = runCatching {
      channelDao.getAllChannelsChunked(pageSize = CHANNEL_QUERY_PAGE_SIZE).map { it.toDomain() }
    }.onFailure { err ->
      Log.e("CALONE:Repo", "Failed to load chunked channels from Room", err)
    }.getOrNull()
    if (loaded != null && (loaded.isNotEmpty() || _channelsState.value.isEmpty())) {
      _channelsState.value = loaded
    }
  }

  val playlistsFlow: Flow<List<PlaylistEntity>> = playlistDao.observePlaylists()

  suspend fun ensureSeedStreams(context: Context? = null) = withContext(Dispatchers.IO) {
    refreshFromDatabase()
    val favoriteStreamUrls = _channelsState.value
      .filter { it.isFavorite }
      .map { it.streamUrl }
      .toSet()
    val prefs = context?.getSharedPreferences(SEED_PREFS, Context.MODE_PRIVATE)
    val dbChannelCount = runCatching { channelDao.countChannels() }.getOrDefault(0)
    val forceRefreshBundled = prefs == null ||
      prefs.getInt(KEY_SEED_VERSION, 0) < CURRENT_SEED_VERSION ||
      dbChannelCount == 0
    val fallbackChannels = mutableListOf<IptvChannel>()

    if (context != null) {
      if (forceRefreshBundled) {
        runCatching {
          playlistDao.getBySourceUrl(DHANYTV_ASSET_SOURCE)?.let { legacy ->
            channelDao.deleteByPlaylistId(legacy.id)
            playlistDao.deletePlaylist(legacy.id)
          }
        }
      }
      val seededUrls = HashSet<String>()
      importBundledAssetPlaylist(
        context = context,
        assetFileName = DHANYTV_TELEVIZO_ID_ASSET,
        sourceKey = DHANYTV_TELEVIZO_ID_SOURCE,
        playlistName = "DhanyTV Indonesia (Televizo)",
        defaultGroup = "Indonesia Channels",
        sortOffset = -2_500,
        prioritizeAlwaysOn = false,
        forceReplace = forceRefreshBundled,
        recordedUrlsOut = seededUrls,
        parsedOut = fallbackChannels
      )
      importBundledAssetPlaylist(
        context = context,
        assetFileName = DHANYTV_TELEVIZO_ASSET,
        sourceKey = DHANYTV_TELEVIZO_SOURCE,
        playlistName = "DhanyTV Global (Televizo)",
        defaultGroup = "DhanyTV",
        sortOffset = -1_500,
        prioritizeAlwaysOn = false,
        forceReplace = forceRefreshBundled,
        skipStreamUrls = seededUrls,
        parsedOut = fallbackChannels
      )
      importBundledAssetPlaylist(
        context = context,
        assetFileName = ID_PLAYLIST_ASSET,
        sourceKey = ID_PLAYLIST_SOURCE,
        playlistName = "Indonesia IPTV Live",
        defaultGroup = "Indonesia IPTV",
        sortOffset = 1_000,
        prioritizeAlwaysOn = true,
        forceReplace = forceRefreshBundled,
        parsedOut = fallbackChannels
      )
      importBundledAssetPlaylist(
        context = context,
        assetFileName = LOKAL_CAMPUR_ASSET,
        sourceKey = LOKAL_CAMPUR_SOURCE,
        playlistName = "IPTV Lokal Campur",
        defaultGroup = "Lokal Campur",
        sortOffset = 5_000,
        prioritizeAlwaysOn = false,
        forceReplace = forceRefreshBundled,
        parsedOut = fallbackChannels
      )
    }

    val existingRef = playlistDao.getBySourceUrl(REFERENCE_PLAYLIST_SOURCE)
    if (existingRef == null || forceRefreshBundled) {
      if (existingRef != null) {
        channelDao.deleteByPlaylistId(existingRef.id)
        playlistDao.deletePlaylist(existingRef.id)
      }
      val playlistId = playlistDao.insertPlaylist(
        PlaylistEntity(
          name = "CALONE Protocol Reference",
          sourceUrl = REFERENCE_PLAYLIST_SOURCE,
          channelCount = 5
        )
      )

      val referenceStreams = listOf(
        IptvChannel(
          id = "ref_hls_mux",
          name = "Big Buck Bunny • HLS ABR",
          streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
          groupTitle = "Protocol Reference",
          protocolOverride = StreamProtocol.AUTO,
          isLive = false,
          playlistId = playlistId
        ),
        IptvChannel(
          id = "ref_hls_bipbop",
          name = "Apple BipBop • Multi-Audio & CC",
          streamUrl = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
          groupTitle = "Protocol Reference",
          protocolOverride = StreamProtocol.AUTO,
          isLive = false,
          playlistId = playlistId
        ),
        IptvChannel(
          id = "ref_dash_live",
          name = "DASH-IF Live Sim • Dynamic MPD",
          streamUrl = "https://livesim.dashif.org/livesim/testpic_2s/Manifest.mpd",
          groupTitle = "Protocol Reference",
          protocolOverride = StreamProtocol.DASH_LIVE,
          isLive = true,
          playlistId = playlistId
        ),
        IptvChannel(
          id = "ref_dash_vod",
          name = "Envivio MPEG-DASH • Multi-Bitrate",
          streamUrl = "https://dash.akamaized.net/envivio/EnvivioDash3/manifest.mpd",
          groupTitle = "Protocol Reference",
          protocolOverride = StreamProtocol.MPEG_DASH,
          isLive = false,
          playlistId = playlistId
        ),
        IptvChannel(
          id = "ref_dash_widevine",
          name = "Angel One • Widevine Modular DRM",
          streamUrl = "https://storage.googleapis.com/shaka-demo-assets/angel-one-widevine/dash.mpd",
          groupTitle = "DRM Protected",
          protocolOverride = StreamProtocol.MPEG_DASH,
          isLive = false,
          drmConfig = ChannelDrmConfig(
            scheme = DrmSchemeType.WIDEVINE,
            licenseUrl = "https://cwip-shaka-proxy.appspot.com/no_auth",
            multiSession = false,
            licenseTimeoutMs = 15_000
          ),
          playlistId = playlistId
        )
      )

      channelDao.upsertChannels(
        referenceStreams.mapIndexed { idx, ch ->
          val restoredFav = ch.streamUrl in favoriteStreamUrls
          ch.copy(isFavorite = restoredFav).toEntity(sortOrder = 2_000 + idx)
        }
      )
    }

    if (favoriteStreamUrls.isNotEmpty()) {
      _channelsState.value.forEach { ch ->
        if (!ch.isFavorite && ch.streamUrl in favoriteStreamUrls) {
          runCatching { channelDao.updateFavorite(ch.id, true) }
        }
      }
    }

    if (forceRefreshBundled && runCatching { channelDao.countChannels() }.getOrDefault(0) > 0) {
      prefs?.edit()?.putInt(KEY_SEED_VERSION, CURRENT_SEED_VERSION)?.apply()
    }
    refreshFromDatabase()
    if (_channelsState.value.isEmpty() && fallbackChannels.isNotEmpty()) {
      _channelsState.value = fallbackChannels
    }
  }

  suspend fun importBundledAssetPlaylist(
    context: Context,
    assetFileName: String,
    sourceKey: String,
    playlistName: String,
    defaultGroup: String = "General",
    sortOffset: Int = 0,
    prioritizeAlwaysOn: Boolean = false,
    forceReplace: Boolean = false,
    skipStreamUrls: Set<String> = emptySet(),
    recordedUrlsOut: MutableSet<String>? = null,
    parsedOut: MutableList<IptvChannel>? = null
  ): Int = withContext(Dispatchers.IO) {
    val existing = runCatching { playlistDao.getBySourceUrl(sourceKey) }.getOrNull()
    val preservedFavorites = _channelsState.value
      .filter { it.isFavorite }
      .map { it.streamUrl }
      .toSet()
    if (existing != null) {
      if (!forceReplace && existing.channelCount > 0) return@withContext 0
      runCatching {
        channelDao.deleteByPlaylistId(existing.id)
        playlistDao.deletePlaylist(existing.id)
      }
    }

    val content = runCatching {
      context.assets.open(assetFileName).bufferedReader().use { it.readText() }
    }.onFailure { err ->
      Log.e("CALONE:Repo", "Failed reading asset $assetFileName", err)
    }.getOrNull() ?: return@withContext 0

    val playlistId = runCatching {
      playlistDao.insertPlaylist(
        PlaylistEntity(
          name = playlistName,
          sourceUrl = sourceKey,
          channelCount = 0
        )
      )
    }.getOrDefault(kotlin.math.abs(sourceKey.hashCode().toLong()).coerceAtLeast(1L))

    val rawParsed = runCatching {
      streamResolver.parseM3uPlaylist(
        content = content,
        playlistId = playlistId,
        defaultGroup = defaultGroup
      )
    }.onFailure { err ->
      Log.e("CALONE:Repo", "Failed parsing asset $assetFileName", err)
    }.getOrDefault(emptyList()).let { list ->
      if (skipStreamUrls.isEmpty()) list
      else list.filterNot { it.streamUrl in skipStreamUrls }
    }
    recordedUrlsOut?.addAll(rawParsed.map { it.streamUrl })
    val parsed = if (prioritizeAlwaysOn) {
      rawParsed.sortedBy { ch ->
        val n = ch.name
        when {
          n.contains("[Geo-blocked]", ignoreCase = true) -> 2
          n.contains("[Not 24/7]", ignoreCase = true) -> 1
          else -> 0
        }
      }
    } else {
      rawParsed
    }
    if (parsed.isEmpty()) {
      runCatching { playlistDao.deletePlaylist(playlistId) }
      return@withContext 0
    }
    parsedOut?.addAll(parsed)
    runCatching {
      playlistDao.insertPlaylist(
        PlaylistEntity(
          id = playlistId,
          name = playlistName,
          sourceUrl = sourceKey,
          channelCount = parsed.size
        )
      )
      parsed.mapIndexed { idx, ch ->
        val fav = ch.isFavorite || ch.streamUrl in preservedFavorites
        ch.copy(isFavorite = fav, sortOrder = sortOffset + idx).toEntity(sortOrder = sortOffset + idx)
      }
        .chunked(300)
        .forEach { batch -> channelDao.upsertChannels(batch) }
    }.onFailure { err ->
      Log.e("CALONE:Repo", "Failed persisting asset $assetFileName to Room", err)
    }
    refreshFromDatabase()
    if (_channelsState.value.isEmpty() && parsedOut != null && parsedOut.isNotEmpty()) {
      _channelsState.value = parsedOut.toList()
    }
    parsed.size
  }

  suspend fun saveChannel(channel: IptvChannel) = withContext(Dispatchers.IO) {
    val existing = _channelsState.value.firstOrNull { it.id == channel.id }
    val resolvedOrder = if (existing != null) existing.sortOrder else channel.sortOrder
    channelDao.upsertChannel(channel.copy(sortOrder = resolvedOrder).toEntity(sortOrder = resolvedOrder))
    refreshFromDatabase()
  }

  suspend fun toggleFavorite(channelId: String): Boolean = withContext(Dispatchers.IO) {
    val current = _channelsState.value.firstOrNull { it.id == channelId } ?: return@withContext false
    val nextFav = !current.isFavorite
    channelDao.updateFavorite(channelId, nextFav)
    _channelsState.value = _channelsState.value.map { ch ->
      if (ch.id == channelId) ch.copy(isFavorite = nextFav) else ch
    }
    nextFav
  }

  /**
   * Reorders channels by adjusting only `sortOrder`, strictly preserving `name`, `tvgId`, and `isFavorite`.
   */
  suspend fun moveChannel(channelId: String, delta: Int, visibleIds: List<String>) = withContext(Dispatchers.IO) {
    if (delta == 0 || visibleIds.size < 2) return@withContext
    val pos = visibleIds.indexOf(channelId)
    if (pos < 0) return@withContext
    val targetPos = (pos + delta).coerceIn(0, visibleIds.lastIndex)
    if (targetPos == pos) return@withContext

    val neighborId = visibleIds[targetPos]
    val currentList = _channelsState.value
    val first = currentList.firstOrNull { it.id == channelId } ?: return@withContext
    val second = currentList.firstOrNull { it.id == neighborId } ?: return@withContext

    var firstNewOrder = second.sortOrder
    var secondNewOrder = first.sortOrder
    if (firstNewOrder == secondNewOrder) {
      val step = if (delta < 0) -1 else 1
      firstNewOrder = first.sortOrder + step
      secondNewOrder = first.sortOrder
    }

    channelDao.updateSortOrder(first.id, firstNewOrder)
    channelDao.updateSortOrder(second.id, secondNewOrder)
    refreshFromDatabase()
  }

  suspend fun deleteChannel(channelId: String) = withContext(Dispatchers.IO) {
    channelDao.deleteChannelById(channelId)
    refreshFromDatabase()
  }

  suspend fun syncDhanyTvIfNeeded(forceRefresh: Boolean = false): Result<Int> {
    val existing = playlistDao.getBySourceUrl(DHANYTV_PLAYLIST_URL)
    val bundledTelevizo = playlistDao.getBySourceUrl(DHANYTV_TELEVIZO_SOURCE)
    if (!forceRefresh &&
      ((existing != null && existing.channelCount > 0) ||
        (bundledTelevizo != null && bundledTelevizo.channelCount > 0))
    ) {
      return Result.success(0)
    }
    return importM3uFromUrl(
      name = "DhanyTV (bit.ly/dhanytv)",
      url = DHANYTV_PLAYLIST_URL,
      sortOffset = -2_000,
      defaultGroup = "DhanyTV"
    )
  }

  suspend fun importM3uFromUrl(
    name: String,
    url: String,
    sortOffset: Int = 0,
    defaultGroup: String = "General"
  ): Result<Int> = runCatching {
    val normalizedUrl = streamResolver.normalizePlaylistUrl(url)
    require(normalizedUrl.isNotBlank()) { "Playlist URL cannot be empty" }
    val existing = playlistDao.getBySourceUrl(normalizedUrl)
    val playlistName = name.ifBlank { "M3U Playlist" }
    val resolvedGroup = if (normalizedUrl.contains("dhanytv", ignoreCase = true) && defaultGroup == "General") {
      "DhanyTV"
    } else {
      defaultGroup
    }

    val tempPlaylistId = playlistDao.insertPlaylist(
      PlaylistEntity(
        name = playlistName,
        sourceUrl = normalizedUrl,
        channelCount = 0
      )
    )
    val parsed = try {
      streamResolver.fetchAndParseM3uPlaylist(
        playlistUrl = normalizedUrl,
        playlistId = tempPlaylistId,
        defaultGroup = resolvedGroup
      )
    } catch (t: Throwable) {
      playlistDao.deletePlaylist(tempPlaylistId)
      throw t
    }
    if (parsed.isEmpty()) {
      playlistDao.deletePlaylist(tempPlaylistId)
      error("No playable channels found in M3U/M3U8 playlist.")
    }

    val existingFavUrls = _channelsState.value
      .filter { it.isFavorite }
      .map { it.streamUrl }
      .toSet()

    if (existing != null) {
      channelDao.deleteByPlaylistId(existing.id)
      playlistDao.deletePlaylist(existing.id)
    }

    playlistDao.insertPlaylist(
      PlaylistEntity(
        id = tempPlaylistId,
        name = playlistName,
        sourceUrl = normalizedUrl,
        channelCount = parsed.size
      )
    )
    parsed.mapIndexed { idx, ch ->
      val fav = ch.isFavorite || ch.streamUrl in existingFavUrls
      ch.copy(isFavorite = fav, sortOrder = sortOffset + idx).toEntity(sortOrder = sortOffset + idx)
    }
      .chunked(300)
      .forEach { batch -> channelDao.upsertChannels(batch) }
    refreshFromDatabase()
    parsed.size
  }

  suspend fun importM3uRawText(name: String, rawContent: String): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val parsed = streamResolver.parseM3uPlaylist(rawContent)
      if (parsed.isEmpty()) {
        error("No valid stream URLs parsed from M3U content.")
      }
      val playlistId = playlistDao.insertPlaylist(
        PlaylistEntity(
          name = name.ifBlank { "Custom M3U" },
          sourceUrl = "local://pasted",
          channelCount = parsed.size
        )
      )
      parsed.mapIndexed { idx, ch -> ch.copy(playlistId = playlistId).toEntity(sortOrder = idx) }
        .chunked(300)
        .forEach { batch -> channelDao.upsertChannels(batch) }
      refreshFromDatabase()
      parsed.size
    }
  }

  suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
    channelDao.deleteByPlaylistId(playlistId)
    playlistDao.deletePlaylist(playlistId)
    refreshFromDatabase()
  }
}
