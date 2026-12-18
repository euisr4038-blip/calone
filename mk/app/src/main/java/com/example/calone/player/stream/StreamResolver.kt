package com.example.calone.player.stream

import androidx.media3.common.MimeTypes
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.IptvChannel
import com.example.calone.model.StreamProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit

data class StreamResolution(
  val originalUrl: String,
  val resolvedUrl: String,
  val mimeType: String?,
  val protocol: StreamProtocol,
  val isLiveHint: Boolean,
  val isPlaylist: Boolean,
  val parsedChannels: List<IptvChannel> = emptyList(),
  val headers: Map<String, String> = emptyMap(),
  val detectedDrmConfig: ChannelDrmConfig? = null,
  val preferPlatformHttp: Boolean = false,
  val errorMessage: String? = null
)

class StreamResolver(
  private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .protocols(listOf(Protocol.HTTP_1_1))
    .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
    .followRedirects(true)
    .followSslRedirects(true)
    .retryOnConnectionFailure(true)
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .build()
) {

  companion object {
    private val REGEX_DURATION_PREFIX = Regex("""^-?\d+\s*""")
    private val REGEX_EXTINF_ATTR_STRIP = Regex("""(?:group-title|tvg-logo|tvg-id|tvg-name)\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE)
    private val REGEX_TRAILING_URL = Regex("""https?://\S+$""", RegexOption.IGNORE_CASE)
    private val REGEX_EXTHTTP_PAIR = Regex(""""([^"]+)"\s*:\s*"((?:\\.|[^"\\])*)"""")
    private val REGEX_NUMERIC_M3U8 = Regex("""\d+\.m3u8""")
    private val REGEX_TVG_ID = Regex("""tvg-id\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val REGEX_TVG_NAME = Regex("""tvg-name\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val REGEX_GROUP_TITLE = Regex("""group-title\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val REGEX_TVG_LOGO = Regex("""tvg-logo\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
  }

  fun detectProtocol(
    url: String,
    mimeType: String? = null,
    manifestSnippet: String? = null
  ): StreamProtocol {
    val cleanUrl = url.trim().lowercase(Locale.ROOT)
    val cleanMime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()

    if (!manifestSnippet.isNullOrBlank()) {
      val snippetProtocol = inspectPlaylistMetadata(manifestSnippet)
      if (snippetProtocol != StreamProtocol.UNKNOWN) {
        return snippetProtocol
      }
    }

    when {
      cleanMime == MimeTypes.APPLICATION_MPD.lowercase(Locale.ROOT) ||
        cleanMime.contains("dash+xml") -> return StreamProtocol.MPEG_DASH
      cleanMime == MimeTypes.APPLICATION_M3U8.lowercase(Locale.ROOT) ||
        cleanMime.contains("mpegurl") ||
        cleanMime.contains("vnd.apple.mpegurl") -> return StreamProtocol.HLS
      cleanMime.startsWith("video/") -> return StreamProtocol.PROGRESSIVE
    }

    val pathWithoutQuery = cleanUrl.substringBefore('?').substringBefore('#')
    return when {
      pathWithoutQuery.endsWith(".mpd") ||
        cleanUrl.contains(".mpd?") ||
        cleanUrl.contains("format=mpd") ||
        cleanUrl.contains("/dash/") -> StreamProtocol.MPEG_DASH
      pathWithoutQuery.endsWith(".m3u8") ||
        cleanUrl.contains(".m3u8?") ||
        cleanUrl.contains("format=m3u8") ||
        cleanUrl.contains("/hls/") -> StreamProtocol.HLS
      pathWithoutQuery.endsWith(".m3u") ||
        cleanUrl.contains(".m3u?") ||
        cleanUrl.contains("type=m3u") -> StreamProtocol.M3U_PLAYLIST
      pathWithoutQuery.endsWith(".mp4") ||
        pathWithoutQuery.endsWith(".mkv") ||
        pathWithoutQuery.endsWith(".ts") ||
        pathWithoutQuery.endsWith(".webm") -> StreamProtocol.PROGRESSIVE
      else -> StreamProtocol.UNKNOWN
    }
  }

  fun inspectPlaylistMetadata(content: String): StreamProtocol {
    val normalized = content.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    if (normalized.isEmpty()) return StreamProtocol.UNKNOWN

    val upper = normalized.uppercase(Locale.ROOT)
    if (upper.contains("<MPD") || upper.contains("URN:MPEG:DASH:SCHEMA:MPD")) {
      return if (upper.contains("TYPE=\"DYNAMIC\"") || upper.contains("TYPE='DYNAMIC'")) {
        StreamProtocol.DASH_LIVE
      } else {
        StreamProtocol.MPEG_DASH
      }
    }

    if (upper.startsWith("#EXTM3U") || upper.contains("#EXT-X-")) {
      val hasHlsTags = upper.contains("#EXT-X-STREAM-INF") ||
        upper.contains("#EXT-X-TARGETDURATION") ||
        upper.contains("#EXT-X-MEDIA-SEQUENCE") ||
        upper.contains("#EXT-X-VERSION")
      if (hasHlsTags) {
        val isLlHls = upper.contains("#EXT-X-PART-INF") ||
          upper.contains("#EXT-X-PART:") ||
          upper.contains("CAN-BLOCK-RELOAD=YES")
        if (isLlHls) return StreamProtocol.LL_HLS
        val hasTargetDuration = upper.contains("#EXT-X-TARGETDURATION")
        val hasEndList = upper.contains("#EXT-X-ENDLIST")
        return if (hasTargetDuration && !hasEndList) {
          StreamProtocol.HLS_LIVE
        } else {
          StreamProtocol.HLS
        }
      }
      if (upper.contains("#EXTINF")) {
        return StreamProtocol.M3U_PLAYLIST
      }
    }

    return StreamProtocol.UNKNOWN
  }

  fun resolveMimeType(protocol: StreamProtocol, explicitMimeType: String? = null): String? {
    if (!explicitMimeType.isNullOrBlank()) return explicitMimeType
    return when (protocol) {
      StreamProtocol.MPEG_DASH,
      StreamProtocol.DASH_LIVE -> MimeTypes.APPLICATION_MPD
      StreamProtocol.HLS,
      StreamProtocol.HLS_LIVE,
      StreamProtocol.LL_HLS,
      StreamProtocol.M3U8_PLAYLIST -> MimeTypes.APPLICATION_M3U8
      StreamProtocol.PROGRESSIVE -> MimeTypes.VIDEO_MP4
      StreamProtocol.M3U_PLAYLIST,
      StreamProtocol.AUTO,
      StreamProtocol.UNKNOWN -> null
    }
  }

  suspend fun resolveStream(
    url: String,
    explicitMimeType: String? = null,
    protocolOverride: StreamProtocol = StreamProtocol.AUTO,
    headers: Map<String, String> = emptyMap(),
    timeoutMs: Int = 12_000,
    probeNetwork: Boolean = true
  ): StreamResolution = withContext(Dispatchers.IO) {
    val trimmedUrl = url.trim()
    val initialDetected = detectProtocol(trimmedUrl, explicitMimeType)
    val isHttp = trimmedUrl.startsWith("http://", ignoreCase = true) ||
      trimmedUrl.startsWith("https://", ignoreCase = true)

    val effectiveHeaders = LinkedHashMap<String, String>(headers.size + 1).apply {
      putAll(headers)
      if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
        put("User-Agent", IptvChannel.DEFAULT_USER_AGENT)
      }
    }

    if (probeNetwork && isHttp) {
      when (val probe = probeHttpEndpoint(trimmedUrl, effectiveHeaders, timeoutMs)) {
        is HttpProbeOutcome.Failure -> {
          val fallbackProtocol = if (protocolOverride != StreamProtocol.AUTO) {
            protocolOverride
          } else {
            initialDetected
          }
          return@withContext StreamResolution(
            originalUrl = trimmedUrl,
            resolvedUrl = trimmedUrl,
            mimeType = resolveMimeType(fallbackProtocol, explicitMimeType),
            protocol = fallbackProtocol,
            isLiveHint = true,
            isPlaylist = false,
            headers = effectiveHeaders,
            preferPlatformHttp = probe.preferPlatformHttp,
            errorMessage = probe.message
          )
        }

        is HttpProbeOutcome.Success -> {
          if (protocolOverride != StreamProtocol.AUTO &&
            protocolOverride != StreamProtocol.M3U_PLAYLIST &&
            protocolOverride != StreamProtocol.M3U8_PLAYLIST
          ) {
            val mime = resolveMimeType(protocolOverride, explicitMimeType ?: probe.mimeType)
            val liveHint = protocolOverride == StreamProtocol.HLS_LIVE ||
              protocolOverride == StreamProtocol.LL_HLS ||
              protocolOverride == StreamProtocol.DASH_LIVE
            return@withContext StreamResolution(
              originalUrl = trimmedUrl,
              resolvedUrl = probe.finalUrl,
              mimeType = mime,
              protocol = protocolOverride,
              isLiveHint = liveHint,
              isPlaylist = false,
              headers = effectiveHeaders,
              preferPlatformHttp = probe.preferPlatformHttp
            )
          }

          if (probe.isBinaryMedia) {
            return@withContext StreamResolution(
              originalUrl = trimmedUrl,
              resolvedUrl = probe.finalUrl,
              mimeType = probe.mimeType ?: MimeTypes.VIDEO_MP4,
              protocol = StreamProtocol.PROGRESSIVE,
              isLiveHint = true,
              isPlaylist = false,
              headers = effectiveHeaders,
              preferPlatformHttp = probe.preferPlatformHttp
            )
          }

          val bodyProtocol = inspectPlaylistMetadata(probe.bodyText)
          if (bodyProtocol == StreamProtocol.M3U_PLAYLIST) {
            val channels = parseM3uPlaylist(probe.bodyText)
            return@withContext StreamResolution(
              originalUrl = trimmedUrl,
              resolvedUrl = probe.finalUrl,
              mimeType = probe.mimeType,
              protocol = if (trimmedUrl.lowercase(Locale.ROOT).contains(".m3u8")) {
                StreamProtocol.M3U8_PLAYLIST
              } else {
                StreamProtocol.M3U_PLAYLIST
              },
              isLiveHint = true,
              isPlaylist = true,
              parsedChannels = channels,
              headers = effectiveHeaders,
              preferPlatformHttp = probe.preferPlatformHttp
            )
          }

          val detectedFromProbe = if (bodyProtocol != StreamProtocol.UNKNOWN) {
            bodyProtocol
          } else {
            detectProtocol(probe.finalUrl, probe.mimeType ?: explicitMimeType, probe.bodyText)
          }
          val finalProtocol = if (detectedFromProbe == StreamProtocol.UNKNOWN ||
            detectedFromProbe == StreamProtocol.M3U_PLAYLIST
          ) {
            StreamProtocol.HLS
          } else {
            detectedFromProbe
          }
          return@withContext StreamResolution(
            originalUrl = trimmedUrl,
            resolvedUrl = probe.finalUrl,
            mimeType = resolveMimeType(finalProtocol, probe.mimeType ?: explicitMimeType),
            protocol = finalProtocol,
            isLiveHint = finalProtocol == StreamProtocol.HLS_LIVE ||
              finalProtocol == StreamProtocol.LL_HLS ||
              finalProtocol == StreamProtocol.DASH_LIVE ||
              finalProtocol == StreamProtocol.HLS,
            isPlaylist = false,
            headers = effectiveHeaders,
            preferPlatformHttp = probe.preferPlatformHttp
          )
        }
      }
    }

    if (protocolOverride != StreamProtocol.AUTO &&
      protocolOverride != StreamProtocol.M3U_PLAYLIST &&
      protocolOverride != StreamProtocol.M3U8_PLAYLIST
    ) {
      val mime = resolveMimeType(protocolOverride, explicitMimeType)
      val liveHint = protocolOverride == StreamProtocol.HLS_LIVE ||
        protocolOverride == StreamProtocol.LL_HLS ||
        protocolOverride == StreamProtocol.DASH_LIVE
      return@withContext StreamResolution(
        originalUrl = trimmedUrl,
        resolvedUrl = trimmedUrl,
        mimeType = mime,
        protocol = protocolOverride,
        isLiveHint = liveHint,
        isPlaylist = false,
        headers = effectiveHeaders
      )
    }

    // Never route .m3u / unknown IPTV endpoints to ProgressiveMediaPeriod; default to HLS
    val finalProtocol = if (initialDetected == StreamProtocol.UNKNOWN ||
      initialDetected == StreamProtocol.M3U_PLAYLIST
    ) {
      StreamProtocol.HLS
    } else {
      initialDetected
    }
    StreamResolution(
      originalUrl = trimmedUrl,
      resolvedUrl = trimmedUrl,
      mimeType = resolveMimeType(finalProtocol, explicitMimeType),
      protocol = finalProtocol,
      isLiveHint = finalProtocol == StreamProtocol.HLS_LIVE ||
        finalProtocol == StreamProtocol.LL_HLS ||
        finalProtocol == StreamProtocol.DASH_LIVE ||
        finalProtocol == StreamProtocol.HLS,
      isPlaylist = false,
      headers = effectiveHeaders
    )
  }

  private sealed interface HttpProbeOutcome {
    data class Success(
      val finalUrl: String,
      val mimeType: String?,
      val bodyText: String,
      val preferPlatformHttp: Boolean,
      val isBinaryMedia: Boolean
    ) : HttpProbeOutcome

    data class Failure(
      val message: String,
      val preferPlatformHttp: Boolean = false
    ) : HttpProbeOutcome
  }

  private fun probeHttpEndpoint(
    url: String,
    headers: Map<String, String>,
    timeoutMs: Int
  ): HttpProbeOutcome {
    val boundedTimeout = timeoutMs.toLong().coerceIn(3_500L, 7_500L)
    val hostLabel = runCatching { URI(url).host }.getOrNull()
      ?.takeIf { it.isNotBlank() }
      ?.let { " ($it)" }
      .orEmpty()

    val okHttpError: Throwable? = try {
      val client = okHttpClient.newBuilder()
        .connectTimeout(boundedTimeout, TimeUnit.MILLISECONDS)
        .readTimeout(boundedTimeout, TimeUnit.MILLISECONDS)
        .build()
      val requestBuilder = Request.Builder().url(url)
      headers.forEach { (key, value) -> requestBuilder.header(key, value) }
      client.newCall(requestBuilder.build()).execute().use { response ->
        if (!response.isSuccessful) {
          return HttpProbeOutcome.Failure("Channel returned HTTP ${response.code}$hostLabel. Try another channel.")
        }
        val responseMime = response.header("Content-Type")?.substringBefore(';')?.trim()
        val finalUrl = response.request.url.toString()
        val expectBinary = isBinaryStreamHint(finalUrl, responseMime)
        if (expectBinary) {
          return HttpProbeOutcome.Success(
            finalUrl = finalUrl,
            mimeType = responseMime,
            bodyText = "",
            preferPlatformHttp = false,
            isBinaryMedia = true
          )
        }
        val bodyStream = response.body?.byteStream()
        val (snippet, looksBinary) = readSafeSnippet(bodyStream)
        return HttpProbeOutcome.Success(
          finalUrl = finalUrl,
          mimeType = responseMime,
          bodyText = if (looksBinary) "" else snippet,
          preferPlatformHttp = false,
          isBinaryMedia = looksBinary
        )
      }
    } catch (t: Throwable) {
      t
    }

    if (okHttpError != null && isUnexpectedEofThrowable(okHttpError)) {
      return probeWithHttpUrlConnection(url, headers, boundedTimeout.toInt(), hostLabel)
    }

    return HttpProbeOutcome.Failure(
      message = "Stream server unreachable or offline$hostLabel. Try another channel."
    )
  }

  private fun probeWithHttpUrlConnection(
    url: String,
    headers: Map<String, String>,
    timeoutMs: Int,
    hostLabel: String
  ): HttpProbeOutcome {
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("Connection", "close")
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
      }
      val code = conn.responseCode
      if (code !in 200..299) {
        return HttpProbeOutcome.Failure(
          message = "Channel returned HTTP $code$hostLabel. Try another channel.",
          preferPlatformHttp = true
        )
      }
      val responseMime = conn.contentType?.substringBefore(';')?.trim()
      val finalUrl = conn.url?.toString() ?: url
      if (isBinaryStreamHint(finalUrl, responseMime)) {
        HttpProbeOutcome.Success(
          finalUrl = finalUrl,
          mimeType = responseMime,
          bodyText = "",
          preferPlatformHttp = true,
          isBinaryMedia = true
        )
      } else {
        val (snippet, looksBinary) = readSafeSnippet(conn.inputStream)
        HttpProbeOutcome.Success(
          finalUrl = finalUrl,
          mimeType = responseMime,
          bodyText = if (looksBinary) "" else snippet,
          preferPlatformHttp = true,
          isBinaryMedia = looksBinary
        )
      }
    } catch (_: Throwable) {
      HttpProbeOutcome.Failure(
        message = "Stream server unreachable or offline$hostLabel. Try another channel.",
        preferPlatformHttp = true
      )
    } finally {
      runCatching { conn?.disconnect() }
    }
  }

  private fun isBinaryStreamHint(url: String, mimeType: String?): Boolean {
    val cleanMime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val path = url.lowercase(Locale.ROOT).substringBefore('?').substringBefore('#')
    if (path.endsWith(".m3u8") || path.endsWith(".mpd") || path.endsWith(".m3u")) {
      return false
    }
    return cleanMime.startsWith("video/") ||
      cleanMime.startsWith("audio/") ||
      cleanMime == "application/octet-stream" ||
      path.endsWith(".ts") ||
      path.endsWith(".mp4") ||
      path.endsWith(".mkv") ||
      path.endsWith(".webm")
  }

  private fun readSafeSnippet(input: java.io.InputStream?, maxBytes: Int = 128 * 1024): Pair<String, Boolean> {
    if (input == null) return "" to false
    val buffer = ByteArray(4096)
    val out = ByteArrayOutputStream()
    var firstChunkChecked = false
    while (out.size() < maxBytes) {
      val toRead = minOf(buffer.size, maxBytes - out.size())
      val read = input.read(buffer, 0, toRead)
      if (read <= 0) break
      if (!firstChunkChecked) {
        firstChunkChecked = true
        // MPEG-TS sync byte 0x47 or non-text binary magic bytes
        if (buffer[0] == 0x47.toByte() || buffer.take(minOf(read, 32)).any { b ->
            val u = b.toInt() and 0xFF
            u < 0x09 || (u in 0x0E..0x1F)
          }
        ) {
          return "" to true
        }
      }
      out.write(buffer, 0, read)
    }
    return out.toString(Charsets.UTF_8.name()) to false
  }

  private fun isUnexpectedEofThrowable(error: Throwable): Boolean {
    return generateSequence(error) { it.cause }.any { cause ->
      cause is EOFException ||
        cause is ProtocolException ||
        (cause is IOException &&
          (cause.message?.contains("unexpected end of stream", ignoreCase = true) == true ||
            cause.message?.contains("end of stream", ignoreCase = true) == true))
    }
  }

  fun normalizePlaylistUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.contains("://")) {
      trimmed
    } else {
      "https://$trimmed"
    }
  }

  suspend fun fetchAndParseM3uPlaylist(
    playlistUrl: String,
    headers: Map<String, String> = emptyMap(),
    timeoutMs: Int = 15_000,
    playlistId: Long = 0L,
    defaultGroup: String = "General"
  ): List<IptvChannel> = withContext(Dispatchers.IO) {
    val targetUrl = normalizePlaylistUrl(playlistUrl)
    require(targetUrl.isNotBlank()) { "Playlist URL cannot be empty" }

    val effectiveHeaders = LinkedHashMap<String, String>(headers.size + 2).apply {
      putAll(headers)
      if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
        put("User-Agent", IptvChannel.DEFAULT_USER_AGENT)
      }
      if (keys.none { it.equals("Accept", ignoreCase = true) }) {
        put("Accept", "*/*")
      }
    }

    val body = try {
      val client = okHttpClient.newBuilder()
        .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
        .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
        .build()
      val requestBuilder = Request.Builder().url(targetUrl)
      effectiveHeaders.forEach { (key, value) -> requestBuilder.header(key, value) }
      client.newCall(requestBuilder.build()).execute().use { response ->
        if (!response.isSuccessful) {
          throw IllegalStateException("HTTP ${response.code}: Failed to download playlist")
        }
        response.body?.string().orEmpty()
      }
    } catch (okErr: Throwable) {
      fetchTextViaHttpUrlConnection(targetUrl, effectiveHeaders, timeoutMs)
        ?: throw okErr
    }

    val trimmedStart = body.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    if (trimmedStart.startsWith("<!DOCTYPE", ignoreCase = true) ||
      trimmedStart.startsWith("<html", ignoreCase = true)
    ) {
      throw IllegalStateException("URL returned an HTML page instead of an M3U playlist.")
    }

    parseM3uPlaylist(body, playlistId = playlistId, defaultGroup = defaultGroup)
  }

  private fun fetchTextViaHttpUrlConnection(
    url: String,
    headers: Map<String, String>,
    timeoutMs: Int
  ): String? {
    var currentUrl = url
    for (hop in 0 until 6) {
      var conn: HttpURLConnection? = null
      try {
        conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = false
          connectTimeout = timeoutMs
          readTimeout = timeoutMs
          headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val code = conn.responseCode
        if (code in 300..399) {
          val location = conn.getHeaderField("Location")?.trim().orEmpty()
          if (location.isBlank()) return null
          currentUrl = URL(URL(currentUrl), location).toString()
          continue
        }
        if (code !in 200..299) {
          return null
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
      } catch (_: Throwable) {
        return null
      } finally {
        runCatching { conn?.disconnect() }
      }
    }
    return null
  }

  fun parseM3uPlaylist(
    content: String,
    playlistId: Long = 0L,
    defaultGroup: String = "General"
  ): List<IptvChannel> {
    val lines = content.replace("\r\n", "\n").replace("\r", "\n").lines()
    val channels = mutableListOf<IptvChannel>()

    var pendingName = ""
    var pendingTvgId = ""
    var pendingGroup = defaultGroup
    var pendingLogo = ""
    var pendingUserAgent = IptvChannel.DEFAULT_USER_AGENT
    var pendingReferrer = ""
    var pendingProtocol = StreamProtocol.AUTO
    var pendingLicenseType: DrmSchemeType = DrmSchemeType.NONE
    var pendingLicenseKey = ""
    var pendingStreamHeaders = mutableMapOf<String, String>()

    fun resetPending() {
      pendingName = ""
      pendingTvgId = ""
      pendingGroup = defaultGroup
      pendingLogo = ""
      pendingUserAgent = IptvChannel.DEFAULT_USER_AGENT
      pendingReferrer = ""
      pendingProtocol = StreamProtocol.AUTO
      pendingLicenseType = DrmSchemeType.NONE
      pendingLicenseKey = ""
      pendingStreamHeaders = mutableMapOf()
    }

    for (rawLine in lines) {
      val line = rawLine.trim()
      if (line.isEmpty() || line.startsWith("#EXTM3U") || line.startsWith("#PLAYLIST:")) continue

      when {
        line.startsWith("#EXTINF:", ignoreCase = true) -> {
          val lastExtinfIdx = line.lastIndexOf("#EXTINF:", ignoreCase = true)
          val effectiveExtinf = if (lastExtinfIdx > 0) line.substring(lastExtinfIdx) else line
          val afterColon = effectiveExtinf.substringAfter(":")

          // Use last comma outside quotes so malformed extra attributes with commas (e.g. UA leak) don't pollute title
          val commaIdx = findLastTitleCommaIndex(afterColon)
          val rawTitlePart = if (commaIdx >= 0) {
            afterColon.substring(commaIdx + 1).trim()
          } else {
            afterColon.replace(REGEX_DURATION_PREFIX, "").trim()
          }

          val tvgId = REGEX_TVG_ID.find(afterColon)?.groupValues?.getOrNull(1)?.trim().orEmpty()
          val tvgName = REGEX_TVG_NAME.find(afterColon)?.groupValues?.getOrNull(1)?.trim().orEmpty()
          val group = REGEX_GROUP_TITLE.find(afterColon)?.groupValues?.getOrNull(1)?.trim().orEmpty()
          val logo = REGEX_TVG_LOGO.find(afterColon)?.groupValues?.getOrNull(1)?.trim().orEmpty()

          val cleanedTitle = rawTitlePart
            .replace(REGEX_EXTINF_ATTR_STRIP, "")
            .replace(REGEX_TRAILING_URL, "")
            .trim()

          pendingTvgId = tvgId
          pendingName = cleanedTitle.ifBlank { tvgName }
          if (group.isNotBlank() && !group.equals("Undefined", ignoreCase = true)) {
            pendingGroup = group.substringBefore(';').trim()
          }
          if (logo.isNotBlank()) pendingLogo = logo
        }

        line.startsWith("#EXTGRP:", ignoreCase = true) -> {
          val grp = line.substringAfter(":").trim()
          if (grp.isNotBlank()) pendingGroup = grp
        }

        line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
          val opt = line.substringAfter(":").trim()
          when {
            opt.startsWith("http-user-agent=", ignoreCase = true) -> {
              pendingUserAgent = opt.substringAfter("=").trim()
            }
            opt.startsWith("http-referrer=", ignoreCase = true) ||
              opt.startsWith("http-referer=", ignoreCase = true) -> {
              pendingReferrer = opt.substringAfter("=").trim()
            }
            opt.startsWith("http-origin=", ignoreCase = true) -> {
              val origin = opt.substringAfter("=").trim()
              if (origin.isNotBlank()) pendingStreamHeaders["Origin"] = origin
            }
          }
        }

        line.startsWith("#EXTHTTP:", ignoreCase = true) -> {
          val jsonPart = line.substringAfter(":").trim()
          REGEX_EXTHTTP_PAIR.findAll(jsonPart).forEach { match ->
            val hKey = match.groupValues[1].trim()
            val hVal = match.groupValues[2].replace("\\/", "/").replace("\\\"", "\"").trim()
            if (hKey.isNotBlank() && hVal.isNotBlank()) {
              when {
                hKey.equals("User-Agent", ignoreCase = true) -> pendingUserAgent = hVal
                hKey.equals("Referer", ignoreCase = true) || hKey.equals("Referrer", ignoreCase = true) -> pendingReferrer = hVal
                else -> pendingStreamHeaders[hKey] = hVal
              }
            }
          }
        }

        line.startsWith("#KODIPROP:", ignoreCase = true) -> {
          val prop = line.substringAfter(":").trim()
          val key = prop.substringBefore("=").trim().lowercase(Locale.ROOT)
          val value = prop.substringAfter("=", "").trim()
          when (key) {
            "inputstream.adaptive.manifest_type" -> {
              pendingProtocol = when (value.lowercase(Locale.ROOT)) {
                "mpd", "dash" -> StreamProtocol.MPEG_DASH
                "hls", "m3u8" -> StreamProtocol.HLS
                else -> StreamProtocol.AUTO
              }
            }
            "inputstream.adaptive.license_type" -> {
              pendingLicenseType = when {
                value.contains("widevine", ignoreCase = true) -> DrmSchemeType.WIDEVINE
                value.contains("playready", ignoreCase = true) -> DrmSchemeType.PLAYREADY
                value.contains("clearkey", ignoreCase = true) -> DrmSchemeType.CLEARKEY
                else -> DrmSchemeType.NONE
              }
            }
            "inputstream.adaptive.license_key" -> {
              pendingLicenseKey = value
            }
            "inputstream.adaptive.stream_headers" -> {
              value.split("&", "|").forEach { pair ->
                val hKey = pair.substringBefore("=").trim()
                val hVal = pair.substringAfter("=", "").trim()
                if (hKey.isNotBlank() && hVal.isNotBlank()) {
                  when {
                    hKey.equals("User-Agent", ignoreCase = true) -> pendingUserAgent = hVal
                    hKey.equals("Referer", ignoreCase = true) ||
                      hKey.equals("Referrer", ignoreCase = true) -> pendingReferrer = hVal
                    else -> pendingStreamHeaders[hKey] = hVal
                  }
                }
              }
            }
          }
        }

        line.startsWith("#") -> {
          // Ignore comments or HLS tags inside mixed playlists
        }

        else -> {
          if (line.startsWith("http://", ignoreCase = true) ||
            line.startsWith("https://", ignoreCase = true) ||
            line.startsWith("rtsp://", ignoreCase = true) ||
            line.startsWith("udp://", ignoreCase = true)
          ) {
            val streamUrl = line.substringBefore("|").trim().trimEnd('"')
            val lowerPath = streamUrl.lowercase(Locale.ROOT).substringBefore('?').substringBefore('#')
            if (lowerPath.endsWith(".jpg") ||
              lowerPath.endsWith(".jpeg") ||
              lowerPath.endsWith(".png") ||
              lowerPath.endsWith(".webp") ||
              lowerPath.endsWith(".gif")
            ) {
              resetPending()
              continue
            }

            val pipeParams = if (line.contains("|")) line.substringAfter("|") else ""
            pipeParams.split("&", "|").forEach { pair ->
              val k = pair.substringBefore("=").trim().lowercase(Locale.ROOT)
              val v = pair.substringAfter("=", "").trim()
              if (k == "user-agent" && v.isNotBlank()) pendingUserAgent = v
              if ((k == "referer" || k == "referrer") && v.isNotBlank()) pendingReferrer = v
            }

            val detectedProtocol = if (pendingProtocol != StreamProtocol.AUTO) {
              pendingProtocol
            } else {
              detectProtocol(streamUrl)
            }
            val resolvedName = pendingName.ifBlank {
              val segment = streamUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Channel" }
              if (segment.equals("index.m3u8", true) ||
                segment.equals("playlist.m3u8", true) ||
                segment.matches(REGEX_NUMERIC_M3U8)
              ) {
                val parent = streamUrl.substringBeforeLast('/').substringAfterLast('/', "Stream")
                "$parent (${channels.size + 1})"
              } else {
                "$segment (${channels.size + 1})"
              }
            }
            val parsedDrm = parseKodiLicenseKey(pendingLicenseType, pendingLicenseKey, pendingStreamHeaders)

            channels += IptvChannel(
              id = "m3u_${playlistId}_${channels.size}_${streamUrl.hashCode().toUInt()}",
              name = resolvedName,
              streamUrl = streamUrl,
              tvgId = pendingTvgId,
              groupTitle = pendingGroup,
              logoUrl = pendingLogo,
              mimeTypeHint = resolveMimeType(detectedProtocol),
              protocolOverride = pendingProtocol,
              userAgent = pendingUserAgent,
              referrer = pendingReferrer,
              isLive = detectedProtocol != StreamProtocol.PROGRESSIVE,
              sortOrder = channels.size,
              drmConfig = parsedDrm,
              playlistId = playlistId
            )
            resetPending()
          }
        }
      }
    }
    return channels
  }

  private fun parseKodiLicenseKey(
    scheme: DrmSchemeType,
    licenseKeyRaw: String,
    extraHeaders: Map<String, String>
  ): ChannelDrmConfig {
    val cleanStreamHeaders = extraHeaders.filterKeys { key ->
      !key.equals("User-Agent", ignoreCase = true) &&
        !key.equals("Referer", ignoreCase = true) &&
        !key.equals("Referrer", ignoreCase = true)
    }
    if (scheme == DrmSchemeType.NONE || licenseKeyRaw.isBlank()) {
      return ChannelDrmConfig(customHeaders = cleanStreamHeaders)
    }
    val segments = licenseKeyRaw.split("|")
    val licenseUrl = segments.firstOrNull()?.trim().orEmpty()
    val headers = cleanStreamHeaders.toMutableMap()
    var authHeader = ""
    if (segments.size > 1) {
      segments[1].split("&").forEach { pair ->
        val k = pair.substringBefore("=").trim()
        val v = pair.substringAfter("=", "").trim()
        if (k.equals("Authorization", ignoreCase = true)) {
          authHeader = v
        } else if (k.isNotBlank()) {
          headers[k] = v
        }
      }
    }
    return ChannelDrmConfig(
      scheme = scheme,
      licenseUrl = licenseUrl,
      authorizationHeader = authHeader,
      customHeaders = headers
    )
  }

  private fun findLastTitleCommaIndex(text: String): Int {
    var inQuotes = false
    var lastComma = -1
    for (i in text.indices) {
      when (text[i]) {
        '"' -> inQuotes = !inQuotes
        ',' -> if (!inQuotes) lastComma = i
      }
    }
    return if (inQuotes) text.lastIndexOf(',') else lastComma
  }

  private fun extractAttribute(meta: String, key: String): String {
    val regex = Regex("""$key\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    return regex.find(meta)?.groupValues?.getOrNull(1)?.trim().orEmpty()
  }
}
