package com.example.calone

import androidx.media3.common.MimeTypes
import com.example.calone.data.repository.ChannelSorter
import com.example.calone.model.BufferConfig
import com.example.calone.model.BufferPreset
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.ChannelSortMode
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.StreamProtocol
import com.example.calone.player.buffer.BufferManager
import com.example.calone.player.drm.DrmManager
import com.example.calone.player.stream.StreamResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaloneProtocolUnitTest {

  private val streamResolver = StreamResolver()
  private val bufferManager = BufferManager()
  private val drmManager = DrmManager()

  @Test
  fun `stream resolver detects DASH, HLS, LL-HLS, and M3U protocols accurately`() {
    assertEquals(
      StreamProtocol.MPEG_DASH,
      streamResolver.detectProtocol("https://cdn.example.com/live/manifest.mpd")
    )
    assertEquals(
      StreamProtocol.HLS,
      streamResolver.detectProtocol("https://cdn.example.com/video/master.m3u8")
    )
    assertEquals(
      StreamProtocol.M3U_PLAYLIST,
      streamResolver.detectProtocol("https://iptv.example.com/channels.m3u")
    )
    assertEquals(
      StreamProtocol.MPEG_DASH,
      streamResolver.detectProtocol("https://cdn.example.com/stream", MimeTypes.APPLICATION_MPD)
    )
    assertEquals(
      StreamProtocol.HLS,
      streamResolver.detectProtocol("https://cdn.example.com/stream", MimeTypes.APPLICATION_M3U8)
    )
  }

  @Test
  fun `stream resolver inspects live DASH, live HLS, and LL-HLS manifest metadata`() {
    val dashDynamic = """<MPD type="dynamic" minBufferTime="PT2S"></MPD>"""
    assertEquals(StreamProtocol.DASH_LIVE, streamResolver.inspectPlaylistMetadata(dashDynamic))

    val hlsLive = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\nseg1.ts"
    assertEquals(StreamProtocol.HLS_LIVE, streamResolver.inspectPlaylistMetadata(hlsLive))

    val llHls = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-PART-INF:PART-TARGET=0.5\n#EXT-X-SERVER-CONTROL:CAN-BLOCK-RELOAD=YES"
    assertEquals(StreamProtocol.LL_HLS, streamResolver.inspectPlaylistMetadata(llHls))

    val hlsVod = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\nseg1.ts\n#EXT-X-ENDLIST"
    assertEquals(StreamProtocol.HLS, streamResolver.inspectPlaylistMetadata(hlsVod))
  }

  @Test
  fun `stream resolver parses M3U playlist with EXTINF, EXTVLCOPT, and KODIPROP Widevine DRM`() {
    val m3u = """
      #EXTM3U
      #EXTINF:-1 tvg-id="ch1" tvg-logo="https://img.example.com/1.png" group-title="Sports",Arena HD
      #EXTVLCOPT:http-user-agent=CaloneTV/1.0
      #KODIPROP:inputstream.adaptive.license_type=com.widevine.alpha
      #KODIPROP:inputstream.adaptive.license_key=https://license.example.com/wv|Authorization=Bearer tok123&X-Tenant=calone
      https://stream.example.com/arena/manifest.mpd
      #EXTINF:-1 group-title="News",World News 24
      https://stream.example.com/news/master.m3u8
    """.trimIndent()

    val channels = streamResolver.parseM3uPlaylist(m3u)
    assertEquals(2, channels.size)

    val ch1 = channels[0]
    assertEquals("Arena HD", ch1.name)
    assertEquals("Sports", ch1.groupTitle)
    assertEquals("CaloneTV/1.0", ch1.userAgent)
    assertEquals(DrmSchemeType.WIDEVINE, ch1.drmConfig.scheme)
    assertEquals("https://license.example.com/wv", ch1.drmConfig.licenseUrl)
    assertEquals("Bearer tok123", ch1.drmConfig.authorizationHeader)
    assertEquals("calone", ch1.drmConfig.customHeaders["X-Tenant"])

    val ch2 = channels[1]
    assertEquals("World News 24", ch2.name)
    assertEquals("News", ch2.groupTitle)
    assertEquals(DrmSchemeType.NONE, ch2.drmConfig.scheme)
  }

  @Test
  fun `buffer manager validates presets and clamps excessive RAM usage`() {
    val low = bufferManager.presetConfig(BufferPreset.LOW_BUFFER)
    val high = bufferManager.presetConfig(BufferPreset.HIGH_STABILITY)
    assertTrue(low.minBufferMs < high.minBufferMs)

    val unsafe = BufferConfig(
      preset = BufferPreset.CUSTOM,
      minBufferMs = 999_999,
      maxBufferMs = 999_999,
      bufferForPlaybackMs = 50_000,
      bufferForPlaybackAfterRebufferMs = 10_000,
      backBufferDurationMs = 500_000,
      targetBufferBytes = 1024 * 1024 * 1024
    )
    val clampedLowRam = bufferManager.validateAndClamp(unsafe, isLowRamDevice = true)
    assertTrue(clampedLowRam.maxBufferMs <= BufferManager.MAX_BUFFER_CEILING_MS)
    assertTrue(clampedLowRam.backBufferDurationMs <= BufferManager.MAX_BACK_BUFFER_CEILING_MS)
    assertTrue(clampedLowRam.targetBufferBytes <= BufferManager.LOW_RAM_TARGET_BYTES)
    assertTrue(clampedLowRam.bufferForPlaybackMs <= clampedLowRam.bufferForPlaybackAfterRebufferMs)
    assertTrue(clampedLowRam.bufferForPlaybackAfterRebufferMs <= clampedLowRam.minBufferMs)
    assertTrue(clampedLowRam.minBufferMs <= clampedLowRam.maxBufferMs)
  }

  @Test
  fun `drm manager validates Widevine config and combines auth and custom headers`() {
    val invalid = ChannelDrmConfig(scheme = DrmSchemeType.WIDEVINE, licenseUrl = "")
    assertFalse(drmManager.validateDrmConfig(invalid).isValid)

    val valid = ChannelDrmConfig(
      scheme = DrmSchemeType.WIDEVINE,
      licenseUrl = "https://cwip-shaka-proxy.appspot.com/no_auth",
      authorizationHeader = "Bearer secret",
      customHeaders = mapOf("X-Custom-Device" to "CaloneTV"),
      multiSession = true,
      licenseTimeoutMs = 12_000
    )
    assertTrue(drmManager.validateDrmConfig(valid).isValid)
    val headers = drmManager.buildCombinedHeaders(valid)
    assertEquals("Bearer secret", headers["Authorization"])
    assertEquals("CaloneTV", headers["X-Custom-Device"])
    assertNotNull(drmManager.buildMediaDrmCallback(valid, "CALONE-Test"))
  }

  @Test
  fun `stream resolver parses real-world IPTV Lokal Campur quirks cleanly`() {
    val sample = """
      #EXTM3U
      #EXTINF:-1,INEWS+ https://live.rctiplus.id/rctiplus/inews_720p.m3u8
      https://live.rctiplus.id/rctiplus/inews_720p.m3u8
      #EXTINF:-1,group-title="LOKAL"MNCTV http://id6.indostreamingtv.com/live/mnctv/index.m3u8
      http://id6.indostreamingtv.com/live/mnctv/index.m3u8
      #EXTINF:-1,tvg-logo=""Discovery ID
      http://80.80.160.168/live/5/500000/live.m3u8
      #EXTINF:-1,O FHD#EXTINF:0 group-title="NEWS"ABC NEWS
      http://live.field59.com/wwsb/ngrp:wwsb1_all/playlist.m3u8
      #EXTINF:-1,http://oi65.tinypic.com/vwq45x.jpg"
      http://oi65.tinypic.com/vwq45x.jpg"
    """.trimIndent()

    val parsed = streamResolver.parseM3uPlaylist(sample, defaultGroup = "Lokal Campur")
    assertEquals(4, parsed.size)
    assertEquals("INEWS+", parsed[0].name)
    assertEquals("Lokal Campur", parsed[0].groupTitle)
    assertEquals("MNCTV", parsed[1].name)
    assertEquals("LOKAL", parsed[1].groupTitle)
    assertEquals("Discovery ID", parsed[2].name)
    assertEquals("ABC NEWS", parsed[3].name)
    assertEquals("NEWS", parsed[3].groupTitle)

    val assetFile = java.io.File("src/main/assets/iptv_lokal_campur.m3u")
    if (assetFile.exists()) {
      val allParsed = streamResolver.parseM3uPlaylist(
        assetFile.readText(),
        defaultGroup = "Lokal Campur"
      )
      assertTrue("Expected > 250 playable channels in iptv_lokal_campur.m3u", allParsed.size > 250)
    }

    val idSample = """
      #EXTM3U
      #PLAYLIST:Popular Indonesia IPTV - CODECS.COM
      #EXTINF:-1 tvg-id="ANTV.id@SD" tvg-logo="https://img.example.com/antv.png" group-title="General",like Gecko) Chrome/65.0.3325.181 Safari/537.36" group-title="General",ANTV (Indonesia) (720p)
      http://103.58.160.157:8278/720-ANTV/playlist.m3u8
    """.trimIndent()
    val idParsed = streamResolver.parseM3uPlaylist(idSample, defaultGroup = "Indonesia IPTV")
    assertEquals(1, idParsed.size)
    assertEquals("ANTV (Indonesia) (720p)", idParsed[0].name)
    assertEquals("General", idParsed[0].groupTitle)

    val idAsset = java.io.File("src/main/assets/id_iptv_playlist.m3u")
    if (idAsset.exists()) {
      val idAll = streamResolver.parseM3uPlaylist(idAsset.readText(), defaultGroup = "Indonesia IPTV")
      assertTrue("Expected > 100 channels in id_iptv_playlist.m3u", idAll.size > 100)
    }
  }

  @Test
  fun `buffer manager flags fatal parser, host, and repeated EOF errors as non-retryable`() {
    assertTrue(bufferManager.isFatalOrExhaustedError(java.net.UnknownHostException("dead.host"), 1))
    assertTrue(bufferManager.isFatalOrExhaustedError(java.io.FileNotFoundException("404"), 1))
    assertFalse(
      bufferManager.isFatalOrExhaustedError(
        java.io.IOException("unexpected end of stream on http://id6.indostreamingtv.com/..."),
        1
      )
    )
    assertTrue(
      bufferManager.isFatalOrExhaustedError(
        java.io.IOException("unexpected end of stream on http://id6.indostreamingtv.com/..."),
        2
      )
    )
  }

  @Test
  fun `stream resolver normalizes schemeless playlist shortcuts like bit ly dhanytv`() {
    assertEquals("https://bit.ly/dhanytv", streamResolver.normalizePlaylistUrl("bit.ly/dhanytv"))
    assertEquals("https://bit.ly/dhanytv", streamResolver.normalizePlaylistUrl(" https://bit.ly/dhanytv "))
    assertEquals("http://example.com/list.m3u", streamResolver.normalizePlaylistUrl("http://example.com/list.m3u"))
  }

  @Test
  fun `stream resolver parses DhanyTV ClearKey, http-referer, manifest_type dash, and pipe-delimited stream_headers`() {
    val dhanySample = """
      #EXTM3U
      #EXTINF:-1 tvg-id="tvri" group-title="DhanyTV Nasional",TVRI Sport HD
      #EXTVLCOPT:http-user-agent=Mozilla/5.0 (Windows NT 10.0)
      #EXTVLCOPT:http-referer=https://player.dhanytv.example/
      #KODIPROP:inputstream.adaptive.manifest_type=dash
      #KODIPROP:inputstream.adaptive.license_type=org.w3.clearkey
      #KODIPROP:inputstream.adaptive.license_key=0123456789abcdef0123456789abcdef:fedcba9876543210fedcba9876543210
      #KODIPROP:inputstream.adaptive.stream_headers=User-Agent=CustomPipeUA|Referer=https://ref.dhanytv.example/|Origin=https://origin.dhanytv.example
      https://cdn.dhanytv.example/live/tvri/manifest
      #EXTINF:-1 group-title="DhanyTV Nasional",TVOne HD
      #EXTVLCOPT:http-referer=https://www.dens.tv/
      #EXTVLCOPT:http-origin=https://www.dens.tv
      #EXTHTTP:{"Referer":"https://www.dens.tv/","Origin":"https://www.dens.tv","User-Agent":"TelevizoUA/2.0"}
      https://op-group1-densxvisionhd-1.dens.tv/h/h40/01.m3u8
    """.trimIndent()

    val parsed = streamResolver.parseM3uPlaylist(dhanySample, defaultGroup = "DhanyTV")
    assertEquals(2, parsed.size)
    val channel = parsed[0]
    assertEquals("TVRI Sport HD", channel.name)
    assertEquals(StreamProtocol.MPEG_DASH, channel.protocolOverride)
    assertEquals(MimeTypes.APPLICATION_MPD, channel.mimeTypeHint)
    assertEquals(DrmSchemeType.CLEARKEY, channel.drmConfig.scheme)
    assertEquals(
      "0123456789abcdef0123456789abcdef:fedcba9876543210fedcba9876543210",
      channel.drmConfig.licenseUrl
    )
    assertTrue(drmManager.validateDrmConfig(channel.drmConfig).isValid)
    assertEquals("CustomPipeUA", channel.userAgent)
    assertEquals("https://ref.dhanytv.example/", channel.referrer)
    assertEquals("https://origin.dhanytv.example", channel.drmConfig.customHeaders["Origin"])

    val tvOne = parsed[1]
    assertEquals("https://www.dens.tv/", tvOne.referrer)
    assertEquals("TelevizoUA/2.0", tvOne.userAgent)
    assertEquals("https://www.dens.tv", tvOne.drmConfig.customHeaders["Origin"])

    val televizoIdAsset = java.io.File("src/main/assets/dhanytv_televizo_id.m3u8")
    if (televizoIdAsset.exists()) {
      val idChannels = streamResolver.parseM3uPlaylist(televizoIdAsset.readText(), defaultGroup = "Indonesia Channels")
      assertTrue("Expected > 100 channels in dhanytv_televizo_id.m3u8", idChannels.size > 100)
    }
    val televizoAllAsset = java.io.File("src/main/assets/dhanytv_televizo.m3u8")
    if (televizoAllAsset.exists()) {
      val allChannels = streamResolver.parseM3uPlaylist(televizoAllAsset.readText(), defaultGroup = "DhanyTV")
      assertTrue("Expected > 1000 channels in dhanytv_televizo.m3u8", allChannels.size > 1000)
    }
  }

  @Test
  fun `channel dao chunked pagination reads over 1500 rows across pages without gaps or overflow`() =
    kotlinx.coroutines.test.runTest {
      val backingRows = (0 until 1542).map { idx ->
        com.example.calone.data.local.ChannelEntity(
          id = "ch_$idx",
          name = "Channel $idx",
          streamUrl = "https://stream.example.com/$idx/index.m3u8",
          groupTitle = "DhanyTV",
          logoUrl = "",
          mimeTypeHint = null,
          protocolOverride = StreamProtocol.AUTO.name,
          userAgent = "CALONE",
          referrer = "",
          isLive = true,
          drmScheme = DrmSchemeType.NONE.name,
          drmLicenseUrl = "",
          drmAuthHeader = "",
          drmCustomHeadersJson = "{}",
          drmMultiSession = false,
          drmForceClearSession = false,
          drmLicenseTimeoutMs = 15_000,
          drmRequireSecureDecoder = false,
          playlistId = 1L,
          sortOrder = idx
        )
      }

      val fakeDao = object : com.example.calone.data.local.ChannelDao {
        override fun observeChannelSignature() = kotlinx.coroutines.flow.flowOf("${backingRows.size}:0")
        override suspend fun getChannelsPage(limit: Int, offset: Int) =
          if (offset >= backingRows.size) emptyList()
          else backingRows.subList(offset, minOf(offset + limit, backingRows.size))
        override suspend fun countChannels() = backingRows.size
        override suspend fun upsertChannel(channel: com.example.calone.data.local.ChannelEntity) {}
        override suspend fun upsertChannels(channels: List<com.example.calone.data.local.ChannelEntity>) {}
        override suspend fun updateFavorite(id: String, isFavorite: Boolean) {}
        override suspend fun updateSortOrder(id: String, sortOrder: Int) {}
        override suspend fun deleteChannelById(id: String) {}
        override suspend fun deleteByPlaylistId(playlistId: Long) {}
      }

      val loaded = fakeDao.getAllChannelsChunked(pageSize = 150)
      assertEquals(1542, loaded.size)
      assertEquals("ch_0", loaded.first().id)
      assertEquals("ch_1026", loaded[1026].id)
      assertEquals("ch_1541", loaded.last().id)
    }

  @Test
  fun `channel sorter pairs primary and backup streams while preserving name, tvg-id, and favorites`() {
    val m3u = """
      #EXTM3U
      #EXTINF:-1 tvg-id="SCTV.id" group-title="Indonesia",SCTV (2)
      https://stream.example.com/sctv-cadangan.m3u8
      #EXTINF:-1 tvg-id="Indosiar.id" group-title="Indonesia",Indosiar
      https://stream.example.com/indosiar.m3u8
      #EXTINF:-1 tvg-id="SCTV.id" group-title="Indonesia",SCTV (Vidio)
      https://stream.example.com/sctv-utama.m3u8
    """.trimIndent()

    val parsed = streamResolver.parseM3uPlaylist(m3u)
    assertEquals(3, parsed.size)
    assertEquals("SCTV.id", parsed[0].tvgId)
    assertEquals("SCTV (2)", parsed[0].name)
    assertEquals("SCTV.id", parsed[2].tvgId)
    assertEquals("SCTV (Vidio)", parsed[2].name)

    // Mark primary SCTV (Vidio) as favorite before sorting
    val withFav = parsed.map { ch ->
      if (ch.name == "SCTV (Vidio)") ch.copy(isFavorite = true) else ch
    }

    val sortedPrimaryBackup = ChannelSorter.sortChannels(withFav, ChannelSortMode.PRIMARY_AND_BACKUP)
    assertEquals(listOf("SCTV (Vidio)", "SCTV (2)", "Indosiar"), sortedPrimaryBackup.map { it.name })
    assertEquals(listOf("SCTV.id", "SCTV.id", "Indosiar.id"), sortedPrimaryBackup.map { it.tvgId })
    assertTrue(sortedPrimaryBackup.first { it.name == "SCTV (Vidio)" }.isFavorite)
    assertFalse(sortedPrimaryBackup.first { it.name == "SCTV (2)" }.isFavorite)

    val sortedFav = ChannelSorter.sortChannels(withFav, ChannelSortMode.FAVORITES_FIRST)
    assertEquals("SCTV (Vidio)", sortedFav.first().name)
    assertEquals("SCTV.id", sortedFav.first().tvgId)
    assertTrue(sortedFav.first().isFavorite)

    val siblings = ChannelSorter.findSiblingSources(sortedPrimaryBackup[1], sortedPrimaryBackup)
    assertEquals(listOf("SCTV (Vidio)", "SCTV (2)"), siblings.map { it.name })
    assertTrue(siblings.all { it.tvgId == "SCTV.id" })
  }
}
