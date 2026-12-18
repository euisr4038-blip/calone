package com.example.calone.model

import androidx.media3.common.C
import java.util.UUID

enum class StreamProtocol(val displayName: String) {
  AUTO("Auto Detect"),
  MPEG_DASH("MPEG-DASH (.mpd)"),
  DASH_LIVE("DASH Live"),
  HLS("HLS (.m3u8)"),
  HLS_LIVE("HLS Live"),
  LL_HLS("Low-Latency HLS"),
  M3U_PLAYLIST("M3U Playlist"),
  M3U8_PLAYLIST("M3U8 Playlist"),
  PROGRESSIVE("Progressive Stream"),
  UNKNOWN("Unknown")
}

enum class VideoScaleMode(val label: String) {
  FIT("Sedang (Fit)"),
  FILL("Penuh (Stretch)"),
  ZOOM("Zoom (Crop)")
}

enum class ChannelSortMode(val label: String) {
  PLAYLIST_ORDER("Urutan Default"),
  PRIMARY_AND_BACKUP("Utama & Cadangan"),
  FAVORITES_FIRST("Favorit Teratas"),
  NAME_ASC("Nama A–Z")
}

enum class DrmSchemeType(val displayName: String, val uuid: UUID?) {
  NONE("None (Clear)", null),
  WIDEVINE("Widevine Modular", C.WIDEVINE_UUID),
  PLAYREADY("PlayReady SL2000", C.PLAYREADY_UUID),
  CLEARKEY("ClearKey (CENC)", C.CLEARKEY_UUID)
}

data class ChannelDrmConfig(
  val scheme: DrmSchemeType = DrmSchemeType.NONE,
  val licenseUrl: String = "",
  val authorizationHeader: String = "",
  val customHeaders: Map<String, String> = emptyMap(),
  val multiSession: Boolean = false,
  val forceClearSession: Boolean = false,
  val licenseTimeoutMs: Int = 15_000,
  val requireSecureDecoder: Boolean = false
) {
  val isEnabled: Boolean
    get() = scheme != DrmSchemeType.NONE && licenseUrl.isNotBlank()
}

data class IptvChannel(
  val id: String,
  val name: String,
  val streamUrl: String,
  val tvgId: String = "",
  val groupTitle: String = "General",
  val logoUrl: String = "",
  val mimeTypeHint: String? = null,
  val protocolOverride: StreamProtocol = StreamProtocol.AUTO,
  val userAgent: String = DEFAULT_USER_AGENT,
  val referrer: String = "",
  val isLive: Boolean = true,
  val isFavorite: Boolean = false,
  val sortOrder: Int = 0,
  val drmConfig: ChannelDrmConfig = ChannelDrmConfig(),
  val playlistId: Long = 0L
) {
  companion object {
    const val DEFAULT_USER_AGENT = "CALONE-IPTV-Engine/2.0 (Android; Media3)"
  }
}

enum class BufferPreset(val displayName: String, val description: String) {
  LOW_BUFFER("Low Buffer", "Ultra-fast channel zapping & low latency"),
  BALANCED("Balanced Buffer", "Optimal mix of fast start and stream stability"),
  HIGH_STABILITY("High Stability", "Deep buffer for unstable or congested networks"),
  CUSTOM("Custom Buffer", "Manual control of every Media3 LoadControl parameter")
}

data class BufferConfig(
  val preset: BufferPreset = BufferPreset.BALANCED,
  val minBufferMs: Int = 15_000,
  val maxBufferMs: Int = 50_000,
  val bufferForPlaybackMs: Int = 2_500,
  val bufferForPlaybackAfterRebufferMs: Int = 5_000,
  val backBufferDurationMs: Int = 10_000,
  val liveTargetOffsetMs: Int = 4_500,
  val networkTimeoutMs: Int = 12_000,
  val connectionRetryCount: Int = 3,
  val rebufferRecoveryEnabled: Boolean = true,
  val autoReconnectEnabled: Boolean = true,
  val targetBufferBytes: Int = 48 * 1024 * 1024
)

enum class SubtitleSelectionMode(val displayName: String) {
  AUTO("Auto (Stream Default)"),
  OFF("Off"),
  MANUAL("Manual Track")
}

data class PlaybackSettings(
  // 1. Playback Engine
  val engineAutoMode: Boolean = true,
  val asyncBufferQueueing: Boolean = true,
  val softwareDecoderFallback: Boolean = true,
  val tunneledPlayback: Boolean = false,
  // 2. Streaming Format
  val streamingFormatAuto: Boolean = true,
  val forcedProtocol: StreamProtocol = StreamProtocol.AUTO,
  // 3. Video Quality
  val videoQualityAuto: Boolean = true,
  val maxAutoVideoHeight: Int = 2160,
  val selectedVideoTrackId: String? = null,
  // 4. Adaptive Bitrate
  val abrAutoMode: Boolean = true,
  val minAbrBitrateKbps: Int = 0,
  val maxAbrBitrateKbps: Int = 25_000,
  val bandwidthFraction: Float = 0.75f,
  val allowMixedMimeTypeAdaptiveness: Boolean = true,
  // 5. Audio Track
  val audioTrackAuto: Boolean = true,
  val preferredAudioLanguage: String = "en",
  val selectedAudioTrackId: String? = null,
  // 6. Subtitle
  val subtitleMode: SubtitleSelectionMode = SubtitleSelectionMode.AUTO,
  val preferredSubtitleLanguage: String = "en",
  val selectedSubtitleTrackId: String? = null,
  // 7. DRM Settings
  val drmAutoFromChannel: Boolean = true,
  val defaultDrmConfig: ChannelDrmConfig = ChannelDrmConfig(),
  // 8. Buffer Settings
  val bufferConfig: BufferConfig = BufferConfig(),
  // 9. Network Settings
  val networkAutoMode: Boolean = true,
  val customUserAgent: String = IptvChannel.DEFAULT_USER_AGENT,
  // 10. Live Streaming Settings
  val liveAutoMode: Boolean = true,
  val liveMinOffsetMs: Int = 1_500,
  val liveMaxOffsetMs: Int = 20_000,
  val lowLatencyHlsEnabled: Boolean = true,
  val dashLiveSpeedControlEnabled: Boolean = true,
  val autoLiveRecoveryEnabled: Boolean = true
)

enum class SettingsCategory(val title: String, val subtitle: String) {
  PLAYBACK_ENGINE("Playback Engine", "Hardware decode, async queueing & TV tunneling"),
  STREAMING_FORMAT("Streaming Format", "Auto-detect or override DASH / HLS / M3U8"),
  VIDEO_QUALITY("Video Quality", "Resolution selection & quality cap"),
  ADAPTIVE_BITRATE("Adaptive Bitrate", "ABR switching & bandwidth estimation"),
  AUDIO_TRACK("Audio Track", "Language preference & manual audio stream"),
  SUBTITLE("Subtitle", "Closed captions, WebVTT & TTML tracks"),
  DRM_SETTINGS("DRM Settings", "Widevine Modular, headers & license timeouts"),
  BUFFER_SETTINGS("Buffer Settings", "Presets, LoadControl durations & RAM limits"),
  NETWORK_SETTINGS("Network Settings", "Timeouts, retries & auto-reconnect"),
  LIVE_STREAMING("Live Streaming", "Live edge offset, LL-HLS & recovery")
}

enum class TrackType { VIDEO, AUDIO, TEXT }

data class TrackInfoItem(
  val id: String,
  val groupIndex: Int,
  val trackIndex: Int,
  val type: TrackType,
  val label: String,
  val language: String?,
  val mimeType: String?,
  val codecs: String?,
  val width: Int,
  val height: Int,
  val frameRate: Float,
  val bitrateBps: Int,
  val channelCount: Int,
  val isSupported: Boolean,
  val isSelected: Boolean
) {
  val resolutionLabel: String
    get() = if (width > 0 && height > 0) "${height}p (${width}x${height})" else "Unknown"

  val bitrateLabel: String
    get() = when {
      bitrateBps <= 0 -> "Adaptive"
      bitrateBps >= 1_000_000 -> String.format("%.2f Mbps", bitrateBps / 1_000_000f)
      else -> "${bitrateBps / 1000} kbps"
    }
}

data class TracksSnapshot(
  val videoTracks: List<TrackInfoItem> = emptyList(),
  val audioTracks: List<TrackInfoItem> = emptyList(),
  val subtitleTracks: List<TrackInfoItem> = emptyList()
)

enum class PlayerPlaybackState(val label: String) {
  IDLE("Idle"),
  RESOLVING("Resolving Stream"),
  BUFFERING("Buffering"),
  READY("Playing / Ready"),
  PAUSED("Paused"),
  ENDED("Ended"),
  RECONNECTING("Reconnecting"),
  ERROR("Error")
}

enum class DrmSessionState(val label: String) {
  CLEAR("Clear (No DRM)"),
  PROVISIONING("Provisioning Device"),
  ACQUIRING_LICENSE("Acquiring License"),
  LICENSE_READY("Widevine / DRM Active"),
  ERROR("DRM Error")
}

enum class NetworkTransport(val label: String) {
  WIFI("Wi-Fi"),
  ETHERNET("Ethernet"),
  CELLULAR("Cellular"),
  VPN("VPN"),
  OFFLINE("Offline"),
  UNKNOWN("Checking")
}

data class NetworkStatus(
  val isConnected: Boolean = true,
  val transport: NetworkTransport = NetworkTransport.UNKNOWN,
  val isMetered: Boolean = false,
  val reconnectAttempts: Int = 0
)

data class DiagnosticsSnapshot(
  val currentResolution: String = "—",
  val currentBitrate: String = "—",
  val videoBitrateBps: Int = 0,
  val audioBitrateBps: Int = 0,
  val videoFps: Float = 0f,
  val audioChannels: Int = 0,
  val audioSampleRateHz: Int = 0,
  val currentVideoCodec: String = "—",
  val currentAudioCodec: String = "—",
  val streamingProtocol: StreamProtocol = StreamProtocol.UNKNOWN,
  val bufferDurationMs: Long = 0L,
  val totalBufferedDurationMs: Long = 0L,
  val playbackState: PlayerPlaybackState = PlayerPlaybackState.IDLE,
  val estimatedBandwidthBps: Long = 0L,
  val droppedFrames: Long = 0L,
  val abrSwitchCount: Int = 0,
  val bitrateHistoryKbps: List<Int> = emptyList(),
  val bandwidthHistoryKbps: List<Int> = emptyList(),
  val drmStatus: DrmSessionState = DrmSessionState.CLEAR,
  val drmSchemeName: String = "None",
  val drmSecurityLevel: String = "N/A",
  val drmErrorDetail: String? = null,
  val networkStatus: NetworkStatus = NetworkStatus(),
  val isLiveStream: Boolean = false,
  val isLowLatencyLive: Boolean = false,
  val liveOffsetMs: Long = 0L,
  val isAtLiveEdge: Boolean = false,
  val lastErrorMessage: String? = null
) {
  val estimatedBandwidthLabel: String
    get() = when {
      estimatedBandwidthBps <= 0L -> "Measuring..."
      estimatedBandwidthBps >= 1_000_000L ->
        String.format("%.2f Mbps", estimatedBandwidthBps / 1_000_000.0)
      else -> "${estimatedBandwidthBps / 1000L} kbps"
    }
}

enum class LogLevel { INFO, WARN, ERROR }

data class LogEntry(
  val timestampMs: Long = System.currentTimeMillis(),
  val tag: String,
  val level: LogLevel,
  val message: String
)
