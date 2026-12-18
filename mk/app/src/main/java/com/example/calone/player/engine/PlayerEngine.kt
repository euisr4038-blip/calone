package com.example.calone.player.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.IptvChannel
import com.example.calone.model.LogLevel
import com.example.calone.model.NetworkStatus
import com.example.calone.model.NetworkTransport
import com.example.calone.model.PlaybackSettings
import com.example.calone.model.PlayerPlaybackState
import com.example.calone.model.StreamProtocol
import com.example.calone.model.TracksSnapshot
import com.example.calone.player.buffer.BufferManager
import com.example.calone.player.diagnostics.PlaybackDiagnostics
import com.example.calone.player.drm.DrmManager
import com.example.calone.player.protocol.DashHandler
import com.example.calone.player.protocol.HlsHandler
import com.example.calone.player.stream.StreamResolver
import com.example.calone.player.track.TrackSelectorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.EOFException
import java.net.URI
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class PlayerEngine(
  private val context: Context,
  val streamResolver: StreamResolver = StreamResolver(),
  val dashHandler: DashHandler = DashHandler(),
  val hlsHandler: HlsHandler = HlsHandler(),
  val drmManager: DrmManager = DrmManager(),
  val bufferManager: BufferManager = BufferManager(),
  val trackSelectorManager: TrackSelectorManager = TrackSelectorManager(),
  val diagnostics: PlaybackDiagnostics = PlaybackDiagnostics(drmManager)
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val mainHandler = Handler(Looper.getMainLooper())

  private val _exoPlayerFlow = MutableStateFlow<ExoPlayer?>(null)
  val exoPlayerFlow: StateFlow<ExoPlayer?> = _exoPlayerFlow.asStateFlow()

  private val _activeChannel = MutableStateFlow<IptvChannel?>(null)
  val activeChannel: StateFlow<IptvChannel?> = _activeChannel.asStateFlow()

  private val _tracksSnapshot = MutableStateFlow(TracksSnapshot())
  val tracksSnapshot: StateFlow<TracksSnapshot> = _tracksSnapshot.asStateFlow()

  private val _isPlaying = MutableStateFlow(false)
  val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

  private var currentSettings: PlaybackSettings = PlaybackSettings()
  private var exoPlayer: ExoPlayer? = null
  private var trackSelector: DefaultTrackSelector? = null
  private var bandwidthMeter: DefaultBandwidthMeter? = null
  private var telemetryJob: Job? = null
  private var resolveJob: Job? = null
  private var reconnectJob: Job? = null
  private var reconnectAttemptCounter = 0
  private var usePlatformHttpFallback = false
  private var lastLiveEdgeSnapMs = 0L

  private val sharedOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .protocols(listOf(Protocol.HTTP_1_1))
      .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
      .retryOnConnectionFailure(true)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  private var connectivityManager: ConnectivityManager? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  init {
    registerNetworkMonitor()
    startTelemetryTicker()
  }

  fun getOrCreatePlayer(settings: PlaybackSettings = currentSettings): ExoPlayer {
    currentSettings = settings
    val existing = exoPlayer
    if (existing != null) return existing

    val isLowRam = bufferManager.isLowRamDevice(context)
    val loadControl = bufferManager.buildLoadControl(settings.bufferConfig, isLowRam)
    val selector = trackSelectorManager.createTrackSelector(context, settings)
    val meter = DefaultBandwidthMeter.Builder(context)
      .setResetOnNetworkTypeChange(true)
      .build()
      .apply {
        addEventListener(mainHandler, diagnostics)
      }

    val renderersFactory = DefaultRenderersFactory(context).apply {
      if (settings.engineAutoMode || settings.asyncBufferQueueing) {
        forceEnableMediaCodecAsynchronousQueueing()
      }
      setExtensionRendererMode(
        if (settings.softwareDecoderFallback) {
          DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        } else {
          DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }
      )
    }

    val liveSpeedControl = if (settings.liveAutoMode || settings.dashLiveSpeedControlEnabled) {
      DefaultLivePlaybackSpeedControl.Builder()
        .setFallbackMinPlaybackSpeed(1.0f)
        .setFallbackMaxPlaybackSpeed(1.06f)
        .build()
    } else {
      DefaultLivePlaybackSpeedControl.Builder()
        .setFallbackMinPlaybackSpeed(1.0f)
        .setFallbackMaxPlaybackSpeed(1.0f)
        .build()
    }

    val builder = ExoPlayer.Builder(context, renderersFactory)
      .setTrackSelector(selector)
      .setLoadControl(loadControl)
      .setBandwidthMeter(meter)
      .setLivePlaybackSpeedControl(liveSpeedControl)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(C.USAGE_MEDIA)
          .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
          .build(),
        /* handleAudioFocus = */ true
      )
      .setHandleAudioBecomingNoisy(true)

    val player = builder.build().apply {
      addListener(playerListener)
      addAnalyticsListener(diagnostics)
    }

    trackSelector = selector
    bandwidthMeter = meter
    exoPlayer = player
    _exoPlayerFlow.value = player

    diagnostics.log(
      "Engine",
      "Initialized Media3 ExoPlayer (async=${settings.asyncBufferQueueing}, lowRam=$isLowRam)"
    )
    return player
  }

  fun playChannel(channel: IptvChannel, settings: PlaybackSettings = currentSettings) {
    currentSettings = settings
    _activeChannel.value = channel
    reconnectAttemptCounter = 0
    usePlatformHttpFallback = false
    resolveJob?.cancel()
    reconnectJob?.cancel()

    val effectiveDrm = resolveEffectiveDrm(channel, settings)
    val drmValidation = drmManager.validateDrmConfig(effectiveDrm)
    if (!drmValidation.isValid) {
      diagnostics.updatePlaybackState(
        PlayerPlaybackState.ERROR,
        drmValidation.errorMessage
      )
      diagnostics.log("DRM", drmValidation.errorMessage ?: "Invalid DRM config", LogLevel.ERROR)
      return
    }

    val securityLevel = if (effectiveDrm.isEnabled && effectiveDrm.scheme == DrmSchemeType.WIDEVINE) {
      drmManager.queryWidevineSecurityLevel()
    } else {
      "N/A"
    }

    val protocolHint = if (!settings.streamingFormatAuto && settings.forcedProtocol != StreamProtocol.AUTO) {
      settings.forcedProtocol
    } else if (channel.protocolOverride != StreamProtocol.AUTO) {
      channel.protocolOverride
    } else {
      streamResolver.detectProtocol(channel.streamUrl, channel.mimeTypeHint)
    }

    diagnostics.resetForChannel(
      protocol = protocolHint,
      drmSchemeName = effectiveDrm.scheme.displayName,
      securityLevel = securityLevel
    )
    diagnostics.log("Engine", "Resolving stream: ${channel.name} (${channel.streamUrl})")

    resolveJob = scope.launch {
      val headers = buildChannelHeaders(channel)
      val resolverHeaders = buildResolverHeaders(channel, settings)
      val resolution = streamResolver.resolveStream(
        url = channel.streamUrl,
        explicitMimeType = channel.mimeTypeHint,
        protocolOverride = protocolHint,
        headers = resolverHeaders,
        timeoutMs = settings.bufferConfig.networkTimeoutMs
      )

      if (resolution.errorMessage != null) {
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        _isPlaying.value = false
        diagnostics.log("Resolver", resolution.errorMessage, LogLevel.WARN)
        diagnostics.updatePlaybackState(PlayerPlaybackState.ERROR, resolution.errorMessage)
        return@launch
      }

      if (resolution.isPlaylist && resolution.parsedChannels.isNotEmpty()) {
        val firstChannel = resolution.parsedChannels.first()
        diagnostics.log(
          "Resolver",
          "Resolved M3U playlist (${resolution.parsedChannels.size} channels); starting ${firstChannel.name}"
        )
        playChannel(firstChannel, settings)
        return@launch
      }

      if (resolution.preferPlatformHttp) {
        usePlatformHttpFallback = true
      }

      diagnostics.updateProtocol(
        protocol = resolution.protocol,
        isLive = resolution.isLiveHint || channel.isLive,
        isLowLatency = resolution.protocol == StreamProtocol.LL_HLS
      )
      diagnostics.log(
        "Resolver",
        "Detected protocol=${resolution.protocol.displayName}, mime=${resolution.mimeType ?: "auto"}"
      )

      val player = getOrCreatePlayer(settings)
      val dataSourceFactory = createHttpDataSourceFactory(channel, settings, headers)
      val loadPolicy = bufferManager.buildLoadErrorHandlingPolicy(
        retryCount = settings.bufferConfig.connectionRetryCount,
        rebufferRecoveryEnabled = settings.bufferConfig.rebufferRecoveryEnabled
      )
      val drmProvider = buildDrmProvider(effectiveDrm, channel, settings)

      val mediaItemBuilder = MediaItem.Builder()
        .setUri(resolution.resolvedUrl)
        .apply {
          resolution.mimeType?.let { setMimeType(it) }
          drmManager.buildMediaItemDrmConfiguration(effectiveDrm)?.let { setDrmConfiguration(it) }
          if ((channel.isLive || resolution.isLiveHint) && !settings.liveAutoMode) {
            val targetOffset = settings.bufferConfig.liveTargetOffsetMs.toLong()
            setLiveConfiguration(
              MediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(targetOffset)
                .setMinOffsetMs(settings.liveMinOffsetMs.toLong().coerceAtMost(targetOffset))
                .setMaxOffsetMs(settings.liveMaxOffsetMs.toLong().coerceAtLeast(targetOffset))
                .setMinPlaybackSpeed(1.0f)
                .setMaxPlaybackSpeed(if (settings.dashLiveSpeedControlEnabled) 1.06f else 1.0f)
                .build()
            )
          }
        }

      val mediaItem = mediaItemBuilder.build()
      val mediaSource: MediaSource = when (resolution.protocol) {
        StreamProtocol.MPEG_DASH,
        StreamProtocol.DASH_LIVE -> {
          dashHandler.createMediaSource(
            mediaItem = mediaItem,
            dataSourceFactory = dataSourceFactory,
            drmSessionManagerProvider = drmProvider,
            loadErrorHandlingPolicy = loadPolicy,
            settings = settings
          )
        }
        StreamProtocol.HLS,
        StreamProtocol.HLS_LIVE,
        StreamProtocol.LL_HLS,
        StreamProtocol.M3U8_PLAYLIST -> {
          hlsHandler.createMediaSource(
            mediaItem = mediaItem,
            dataSourceFactory = dataSourceFactory,
            drmSessionManagerProvider = drmProvider,
            loadErrorHandlingPolicy = loadPolicy,
            settings = settings
          )
        }
        else -> {
          DefaultMediaSourceFactory(dataSourceFactory)
            .setDrmSessionManagerProvider(drmProvider)
            .setLoadErrorHandlingPolicy(loadPolicy)
            .createMediaSource(mediaItem)
        }
      }

      player.setMediaSource(mediaSource)
      player.prepare()
      player.playWhenReady = true
      trackSelector?.let { trackSelectorManager.applySettings(it, player.currentTracks, settings) }
    }
  }

  fun applySettings(newSettings: PlaybackSettings) {
    val previous = currentSettings
    currentSettings = newSettings

    val requiresRebuild = previous.bufferConfig != newSettings.bufferConfig ||
      previous.asyncBufferQueueing != newSettings.asyncBufferQueueing ||
      previous.softwareDecoderFallback != newSettings.softwareDecoderFallback ||
      previous.engineAutoMode != newSettings.engineAutoMode ||
      previous.dashLiveSpeedControlEnabled != newSettings.dashLiveSpeedControlEnabled ||
      previous.liveAutoMode != newSettings.liveAutoMode ||
      previous.streamingFormatAuto != newSettings.streamingFormatAuto ||
      previous.forcedProtocol != newSettings.forcedProtocol ||
      previous.drmAutoFromChannel != newSettings.drmAutoFromChannel ||
      previous.defaultDrmConfig != newSettings.defaultDrmConfig

    if (requiresRebuild && exoPlayer != null) {
      val currentChannel = _activeChannel.value
      val wasPlaying = exoPlayer?.playWhenReady == true
      val positionMs = exoPlayer?.currentPosition ?: 0L
      val isLive = exoPlayer?.isCurrentMediaItemLive == true

      releasePlayerOnly()
      val newPlayer = getOrCreatePlayer(newSettings)
      diagnostics.log("Settings", "Applied structural settings (LoadControl / Renderers / DRM)")
      if (currentChannel != null) {
        playChannel(currentChannel, newSettings)
        if (!isLive && positionMs > 0L) {
          newPlayer.seekTo(positionMs)
        }
        newPlayer.playWhenReady = wasPlaying
      }
    } else {
      val selector = trackSelector
      val player = exoPlayer
      if (selector != null) {
        trackSelectorManager.applySettings(selector, player?.currentTracks, newSettings)
        diagnostics.log("Settings", "Updated TrackSelector / ABR parameters dynamically")
      }
    }
  }

  fun togglePlayPause() {
    val player = exoPlayer ?: return
    if (player.isPlaying) {
      player.pause()
    } else {
      if (currentSettings.autoLiveRecoveryEnabled && isNearLiveWindowBackEdge(player)) {
        player.seekToDefaultPosition()
      }
      if (player.playbackState == Player.STATE_IDLE) {
        player.prepare()
      }
      player.play()
    }
  }

  fun seekToLiveEdge() {
    val player = exoPlayer ?: return
    player.seekToDefaultPosition()
    if (player.playbackState == Player.STATE_IDLE) {
      player.prepare()
    }
    player.play()
    diagnostics.log("Live", "Jumped to live edge")
  }

  fun retryCurrentChannel() {
    val channel = _activeChannel.value ?: return
    diagnostics.log("Engine", "Manual retry requested for ${channel.name}")
    playChannel(channel, currentSettings)
  }

  fun release() {
    telemetryJob?.cancel()
    resolveJob?.cancel()
    reconnectJob?.cancel()
    unregisterNetworkMonitor()
    releasePlayerOnly()
  }

  private fun releasePlayerOnly() {
    bandwidthMeter?.removeEventListener(diagnostics)
    exoPlayer?.removeListener(playerListener)
    exoPlayer?.removeAnalyticsListener(diagnostics)
    exoPlayer?.release()
    exoPlayer = null
    trackSelector = null
    bandwidthMeter = null
    _exoPlayerFlow.value = null
  }

  private fun resolveEffectiveDrm(channel: IptvChannel, settings: PlaybackSettings): ChannelDrmConfig {
    return if (settings.drmAutoFromChannel) {
      if (channel.drmConfig.isEnabled) channel.drmConfig else settings.defaultDrmConfig
    } else {
      settings.defaultDrmConfig
    }
  }

  private fun buildChannelHeaders(channel: IptvChannel): Map<String, String> {
    val map = LinkedHashMap<String, String>()
    channel.drmConfig.customHeaders.forEach { (key, value) ->
      if (key.isNotBlank() && value.isNotBlank() && !key.equals("User-Agent", ignoreCase = true)) {
        map[key.trim()] = value.trim()
      }
    }
    if (channel.referrer.isNotBlank()) {
      map["Referer"] = channel.referrer.trim()
    }
    return map
  }

  private fun buildResolverHeaders(channel: IptvChannel, settings: PlaybackSettings): Map<String, String> {
    val map = buildChannelHeaders(channel).toMutableMap()
    val userAgent = if (!settings.networkAutoMode && settings.customUserAgent.isNotBlank()) {
      settings.customUserAgent.trim()
    } else {
      channel.userAgent.ifBlank { IptvChannel.DEFAULT_USER_AGENT }
    }
    map["User-Agent"] = userAgent
    return map
  }

  private fun createHttpDataSourceFactory(
    channel: IptvChannel,
    settings: PlaybackSettings,
    headers: Map<String, String>
  ): DataSource.Factory {
    val timeoutMs = settings.bufferConfig.networkTimeoutMs.coerceIn(3_000, 60_000)
    val userAgent = if (!settings.networkAutoMode && settings.customUserAgent.isNotBlank()) {
      settings.customUserAgent.trim()
    } else {
      channel.userAgent.ifBlank { IptvChannel.DEFAULT_USER_AGENT }
    }

    if (usePlatformHttpFallback) {
      return DefaultHttpDataSource.Factory()
        .setUserAgent(userAgent)
        .setConnectTimeoutMs(timeoutMs)
        .setReadTimeoutMs(timeoutMs)
        .setAllowCrossProtocolRedirects(true)
        .apply {
          if (headers.isNotEmpty()) {
            setDefaultRequestProperties(headers)
          }
        }
    }

    val client = sharedOkHttpClient.newBuilder()
      .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
      .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
      .build()

    return OkHttpDataSource.Factory(client)
      .setUserAgent(userAgent)
      .apply {
        if (headers.isNotEmpty()) {
          setDefaultRequestProperties(headers)
        }
      }
  }

  private fun buildDrmProvider(
    drmConfig: ChannelDrmConfig,
    channel: IptvChannel,
    settings: PlaybackSettings
  ): DrmSessionManagerProvider {
    if (!drmConfig.isEnabled) {
      return DrmSessionManagerProvider { androidx.media3.exoplayer.drm.DrmSessionManager.DRM_UNSUPPORTED }
    }
    val userAgent = if (!settings.networkAutoMode && settings.customUserAgent.isNotBlank()) {
      settings.customUserAgent
    } else {
      channel.userAgent
    }
    val sessionManager = drmManager.buildDrmSessionManager(
      config = drmConfig,
      userAgent = userAgent
    )
    return DrmSessionManagerProvider { sessionManager }
  }

  private val playerListener = object : Player.Listener {
    override fun onPlaybackStateChanged(playbackState: Int) {
      diagnostics.refreshFromPlayer(exoPlayer, bandwidthMeter)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
      _isPlaying.value = isPlaying
      diagnostics.refreshFromPlayer(exoPlayer, bandwidthMeter)
    }

    override fun onTracksChanged(tracks: Tracks) {
      val snapshot = trackSelectorManager.extractTracks(tracks)
      _tracksSnapshot.value = snapshot
      diagnostics.refreshFromPlayer(exoPlayer, bandwidthMeter)
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
      val manifest = exoPlayer?.currentManifest
      dashHandler.inspectManifest(manifest)?.let { meta ->
        diagnostics.updateProtocol(
          protocol = if (meta.isDynamicLive) StreamProtocol.DASH_LIVE else StreamProtocol.MPEG_DASH,
          isLive = meta.isDynamicLive,
          isLowLatency = meta.hasLowLatencyServiceDescription
        )
      }
      hlsHandler.inspectManifest(manifest)?.let { meta ->
        val protocol = when {
          meta.isLowLatency -> StreamProtocol.LL_HLS
          meta.isLive -> StreamProtocol.HLS_LIVE
          else -> StreamProtocol.HLS
        }
        diagnostics.updateProtocol(
          protocol = protocol,
          isLive = meta.isLive,
          isLowLatency = meta.isLowLatency
        )
      }
      diagnostics.refreshFromPlayer(exoPlayer, bandwidthMeter)
    }

    override fun onPlayerError(error: PlaybackException) {
      if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
        currentSettings.autoLiveRecoveryEnabled
      ) {
        reconnectAttemptCounter = 0
        diagnostics.log("Live", "Behind live window detected; recovering to live edge", LogLevel.WARN)
        exoPlayer?.seekToDefaultPosition()
        exoPlayer?.prepare()
        exoPlayer?.play()
        return
      }

      val rootCauseMsg = generateSequence(error as Throwable) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" | ")
      val isUnexpectedEof = rootCauseMsg.contains("unexpected end of stream", ignoreCase = true) ||
        error.cause is EOFException

      if (isUnexpectedEof && !usePlatformHttpFallback && _activeChannel.value != null) {
        usePlatformHttpFallback = true
        diagnostics.log(
          "Network",
          "OkHttp hit unexpected EOF; switching HTTP stack to platform HttpURLConnection fallback",
          LogLevel.WARN
        )
        val ch = _activeChannel.value!!
        playChannelWithCurrentFallback(ch)
        return
      }

      val isPermanentHttpError = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
        error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
        error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
        error.errorCode == PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED

      val canAutoReconnect = !isPermanentHttpError &&
        !(isUnexpectedEof && usePlatformHttpFallback) &&
        currentSettings.bufferConfig.autoReconnectEnabled

      val maxRetries = currentSettings.bufferConfig.connectionRetryCount.coerceAtMost(2)
      if (canAutoReconnect && reconnectAttemptCounter < maxRetries) {
        scheduleAutoReconnect(error.errorCodeName)
      } else {
        val host = _activeChannel.value?.streamUrl
          ?.let { runCatching { URI(it).host }.getOrNull() }
          ?.takeIf { it.isNotBlank() }
        val readableError = when (error.errorCode) {
          PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
          PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
          PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
            val hostLabel = host?.let { " ($it)" }.orEmpty()
            "Stream server unreachable or offline$hostLabel. Try another channel."
          }
          else -> "${error.errorCodeName}: ${error.localizedMessage ?: "Stream playback failed"}"
        }
        diagnostics.recordPlayerError(
          readableMessage = readableError,
          technicalDetail = "${error.errorCodeName}: ${error.message}"
        )
      }
    }
  }

  private fun playChannelWithCurrentFallback(channel: IptvChannel) {
    val savedFallback = usePlatformHttpFallback
    val settings = currentSettings
    resolveJob?.cancel()
    reconnectJob?.cancel()
    resolveJob = scope.launch {
      val headers = buildChannelHeaders(channel)
      val resolution = streamResolver.resolveStream(
        url = channel.streamUrl,
        explicitMimeType = channel.mimeTypeHint,
        protocolOverride = channel.protocolOverride,
        headers = buildResolverHeaders(channel, settings),
        timeoutMs = settings.bufferConfig.networkTimeoutMs,
        probeNetwork = false
      )
      usePlatformHttpFallback = savedFallback
      val player = getOrCreatePlayer(settings)
      val dataSourceFactory = createHttpDataSourceFactory(channel, settings, headers)
      val loadPolicy = bufferManager.buildLoadErrorHandlingPolicy(
        retryCount = settings.bufferConfig.connectionRetryCount,
        rebufferRecoveryEnabled = settings.bufferConfig.rebufferRecoveryEnabled
      )
      val drmProvider = buildDrmProvider(resolveEffectiveDrm(channel, settings), channel, settings)
      val mediaItem = MediaItem.Builder()
        .setUri(resolution.resolvedUrl)
        .apply { resolution.mimeType?.let { setMimeType(it) } }
        .build()
      val mediaSource = when (resolution.protocol) {
        StreamProtocol.MPEG_DASH,
        StreamProtocol.DASH_LIVE -> dashHandler.createMediaSource(mediaItem, dataSourceFactory, drmProvider, loadPolicy, settings)
        else -> hlsHandler.createMediaSource(mediaItem, dataSourceFactory, drmProvider, loadPolicy, settings)
      }
      player.setMediaSource(mediaSource)
      player.prepare()
      player.playWhenReady = true
    }
  }

  private fun scheduleAutoReconnect(reason: String) {
    reconnectJob?.cancel()
    reconnectAttemptCounter += 1
    val attempt = reconnectAttemptCounter
    val backoffMs = (1_500L * attempt).coerceAtMost(8_000L)
    diagnostics.updatePlaybackState(PlayerPlaybackState.RECONNECTING)
    diagnostics.updateNetworkStatus(
      diagnostics.snapshot.value.networkStatus.copy(reconnectAttempts = attempt)
    )
    diagnostics.log(
      "Reconnect",
      "Auto-reconnecting (attempt $attempt/${currentSettings.bufferConfig.connectionRetryCount}) after $reason in ${backoffMs}ms",
      LogLevel.WARN
    )
    reconnectJob = scope.launch {
      delay(backoffMs)
      val player = exoPlayer
      val channel = _activeChannel.value
      if (player != null && channel != null) {
        if (player.isCurrentMediaItemLive) {
          player.seekToDefaultPosition()
        }
        player.prepare()
        player.play()
      }
    }
  }

  private fun isNearLiveWindowBackEdge(player: ExoPlayer): Boolean {
    if (!player.isCurrentMediaItemLive) return false
    val windowDurationMs = player.duration
    val liveOffsetMs = player.currentLiveOffset
    if (windowDurationMs == C.TIME_UNSET || windowDurationMs <= 5_000L) return false
    if (liveOffsetMs == C.TIME_UNSET || liveOffsetMs <= 3_000L) return false
    val thresholdMs = minOf(
      (windowDurationMs * 0.70).toLong(),
      (windowDurationMs - 4_500L).coerceAtLeast(3_000L)
    )
    return liveOffsetMs >= thresholdMs
  }

  private fun guardLiveWindowEdge(player: ExoPlayer?) {
    if (player == null || !currentSettings.autoLiveRecoveryEnabled) return
    if (!player.playWhenReady || player.playbackState == Player.STATE_IDLE) return
    val now = System.currentTimeMillis()
    if (now - lastLiveEdgeSnapMs < 5_000L) return
    if (isNearLiveWindowBackEdge(player)) {
      lastLiveEdgeSnapMs = now
      player.seekToDefaultPosition()
      diagnostics.log("Live", "Approached live window edge; snapped to live edge", LogLevel.INFO)
    }
  }

  private fun startTelemetryTicker() {
    telemetryJob?.cancel()
    telemetryJob = scope.launch {
      while (isActive) {
        guardLiveWindowEdge(exoPlayer)
        diagnostics.refreshFromPlayer(exoPlayer, bandwidthMeter)
        delay(500L)
      }
    }
  }

  private fun registerNetworkMonitor() {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    connectivityManager = cm
    updateCurrentNetworkStatus(cm)

    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        mainHandler.post {
          val wasOffline = !diagnostics.snapshot.value.networkStatus.isConnected
          updateCurrentNetworkStatus(cm)
          if (wasOffline &&
            currentSettings.bufferConfig.autoReconnectEnabled &&
            _activeChannel.value != null
          ) {
            diagnostics.log("Network", "Network restored; auto-reconnecting stream")
            scheduleAutoReconnect("NETWORK_RESTORED")
          }
        }
      }

      override fun onLost(network: Network) {
        mainHandler.post {
          updateCurrentNetworkStatus(cm)
          diagnostics.log("Network", "Network connection lost", LogLevel.WARN)
        }
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        mainHandler.post { updateCurrentNetworkStatus(cm) }
      }
    }
    networkCallback = callback
    runCatching {
      val request = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
      cm.registerNetworkCallback(request, callback)
    }
  }

  private fun unregisterNetworkMonitor() {
    val cm = connectivityManager ?: return
    val cb = networkCallback ?: return
    runCatching { cm.unregisterNetworkCallback(cb) }
  }

  private fun updateCurrentNetworkStatus(cm: ConnectivityManager) {
    val activeNetwork = cm.activeNetwork
    val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val isConnected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    val transport = when {
      !isConnected -> NetworkTransport.OFFLINE
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
      caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
      caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
      caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
      else -> NetworkTransport.UNKNOWN
    }
    val metered = caps?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) } ?: false
    diagnostics.updateNetworkStatus(
      diagnostics.snapshot.value.networkStatus.copy(
        isConnected = isConnected,
        transport = transport,
        isMetered = metered
      )
    )
  }

  fun updateActiveChannelMetadata(updated: IptvChannel) {
    val current = _activeChannel.value ?: return
    if (current.id == updated.id) {
      _activeChannel.value = updated
    }
  }
}
