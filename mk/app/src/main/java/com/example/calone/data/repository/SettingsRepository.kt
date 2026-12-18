package com.example.calone.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.calone.model.BufferConfig
import com.example.calone.model.BufferPreset
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.IptvChannel
import com.example.calone.model.PlaybackSettings
import com.example.calone.model.StreamProtocol
import com.example.calone.model.SubtitleSelectionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.caloneSettingsStore: DataStore<Preferences> by preferencesDataStore(
  name = "calone_player_settings"
)

class SettingsRepository(private val context: Context) {

  private object Keys {
    val ENGINE_AUTO = booleanPreferencesKey("engine_auto")
    val ASYNC_QUEUE = booleanPreferencesKey("async_queue")
    val SW_FALLBACK = booleanPreferencesKey("sw_fallback")
    val TUNNELED_PLAYBACK = booleanPreferencesKey("tunneled_playback")

    val FORMAT_AUTO = booleanPreferencesKey("format_auto")
    val FORCED_PROTOCOL = stringPreferencesKey("forced_protocol")

    val VIDEO_QUALITY_AUTO = booleanPreferencesKey("video_quality_auto")
    val MAX_AUTO_HEIGHT = intPreferencesKey("max_auto_height")
    val SELECTED_VIDEO_TRACK = stringPreferencesKey("selected_video_track")

    val ABR_AUTO = booleanPreferencesKey("abr_auto")
    val MIN_ABR_KBPS = intPreferencesKey("min_abr_kbps")
    val MAX_ABR_KBPS = intPreferencesKey("max_abr_kbps")
    val BANDWIDTH_FRACTION = floatPreferencesKey("bandwidth_fraction")
    val MIXED_MIME_ADAPT = booleanPreferencesKey("mixed_mime_adapt")

    val AUDIO_AUTO = booleanPreferencesKey("audio_auto")
    val PREFERRED_AUDIO_LANG = stringPreferencesKey("preferred_audio_lang")
    val SELECTED_AUDIO_TRACK = stringPreferencesKey("selected_audio_track")

    val SUBTITLE_MODE = stringPreferencesKey("subtitle_mode")
    val PREFERRED_SUB_LANG = stringPreferencesKey("preferred_sub_lang")
    val SELECTED_SUB_TRACK = stringPreferencesKey("selected_sub_track")

    val DRM_AUTO_FROM_CHANNEL = booleanPreferencesKey("drm_auto_from_channel")
    val DRM_SCHEME = stringPreferencesKey("drm_scheme")
    val DRM_LICENSE_URL = stringPreferencesKey("drm_license_url")
    val DRM_AUTH_HEADER = stringPreferencesKey("drm_auth_header")
    val DRM_CUSTOM_HEADERS = stringPreferencesKey("drm_custom_headers")
    val DRM_MULTI_SESSION = booleanPreferencesKey("drm_multi_session")
    val DRM_FORCE_CLEAR = booleanPreferencesKey("drm_force_clear")
    val DRM_TIMEOUT_MS = intPreferencesKey("drm_timeout_ms")
    val DRM_SECURE_DECODER = booleanPreferencesKey("drm_secure_decoder")

    val BUFFER_PRESET = stringPreferencesKey("buffer_preset")
    val MIN_BUFFER_MS = intPreferencesKey("min_buffer_ms")
    val MAX_BUFFER_MS = intPreferencesKey("max_buffer_ms")
    val PLAYBACK_BUFFER_MS = intPreferencesKey("playback_buffer_ms")
    val REBUFFER_BUFFER_MS = intPreferencesKey("rebuffer_buffer_ms")
    val BACK_BUFFER_MS = intPreferencesKey("back_buffer_ms")
    val LIVE_TARGET_OFFSET_MS = intPreferencesKey("live_target_offset_ms")
    val TARGET_BUFFER_BYTES = intPreferencesKey("target_buffer_bytes")

    val NETWORK_AUTO = booleanPreferencesKey("network_auto")
    val NETWORK_TIMEOUT_MS = intPreferencesKey("network_timeout_ms")
    val RETRY_COUNT = intPreferencesKey("retry_count")
    val REBUFFER_RECOVERY = booleanPreferencesKey("rebuffer_recovery")
    val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
    val CUSTOM_USER_AGENT = stringPreferencesKey("custom_user_agent")

    val LIVE_AUTO = booleanPreferencesKey("live_auto")
    val LIVE_MIN_OFFSET_MS = intPreferencesKey("live_min_offset_ms")
    val LIVE_MAX_OFFSET_MS = intPreferencesKey("live_max_offset_ms")
    val LL_HLS_ENABLED = booleanPreferencesKey("ll_hls_enabled")
    val DASH_LIVE_SPEED = booleanPreferencesKey("dash_live_speed")
    val AUTO_LIVE_RECOVERY = booleanPreferencesKey("auto_live_recovery")
  }

  val settingsFlow: Flow<PlaybackSettings> = context.caloneSettingsStore.data.map { prefs ->
    val defaults = PlaybackSettings()
    val customHeadersMap = mutableMapOf<String, String>()
    prefs[Keys.DRM_CUSTOM_HEADERS]?.takeIf { it.isNotBlank() }?.let { raw ->
      runCatching {
        val obj = JSONObject(raw)
        obj.keys().forEach { k -> customHeadersMap[k] = obj.optString(k, "") }
      }
    }

    PlaybackSettings(
      engineAutoMode = prefs[Keys.ENGINE_AUTO] ?: defaults.engineAutoMode,
      asyncBufferQueueing = prefs[Keys.ASYNC_QUEUE] ?: defaults.asyncBufferQueueing,
      softwareDecoderFallback = prefs[Keys.SW_FALLBACK] ?: defaults.softwareDecoderFallback,
      tunneledPlayback = prefs[Keys.TUNNELED_PLAYBACK] ?: defaults.tunneledPlayback,
      streamingFormatAuto = prefs[Keys.FORMAT_AUTO] ?: defaults.streamingFormatAuto,
      forcedProtocol = prefs[Keys.FORCED_PROTOCOL]?.let {
        runCatching { StreamProtocol.valueOf(it) }.getOrDefault(defaults.forcedProtocol)
      } ?: defaults.forcedProtocol,
      videoQualityAuto = prefs[Keys.VIDEO_QUALITY_AUTO] ?: defaults.videoQualityAuto,
      maxAutoVideoHeight = prefs[Keys.MAX_AUTO_HEIGHT] ?: defaults.maxAutoVideoHeight,
      selectedVideoTrackId = prefs[Keys.SELECTED_VIDEO_TRACK],
      abrAutoMode = prefs[Keys.ABR_AUTO] ?: defaults.abrAutoMode,
      minAbrBitrateKbps = prefs[Keys.MIN_ABR_KBPS] ?: defaults.minAbrBitrateKbps,
      maxAbrBitrateKbps = prefs[Keys.MAX_ABR_KBPS] ?: defaults.maxAbrBitrateKbps,
      bandwidthFraction = prefs[Keys.BANDWIDTH_FRACTION] ?: defaults.bandwidthFraction,
      allowMixedMimeTypeAdaptiveness = prefs[Keys.MIXED_MIME_ADAPT] ?: defaults.allowMixedMimeTypeAdaptiveness,
      audioTrackAuto = prefs[Keys.AUDIO_AUTO] ?: defaults.audioTrackAuto,
      preferredAudioLanguage = prefs[Keys.PREFERRED_AUDIO_LANG] ?: defaults.preferredAudioLanguage,
      selectedAudioTrackId = prefs[Keys.SELECTED_AUDIO_TRACK],
      subtitleMode = prefs[Keys.SUBTITLE_MODE]?.let {
        runCatching { SubtitleSelectionMode.valueOf(it) }.getOrDefault(defaults.subtitleMode)
      } ?: defaults.subtitleMode,
      preferredSubtitleLanguage = prefs[Keys.PREFERRED_SUB_LANG] ?: defaults.preferredSubtitleLanguage,
      selectedSubtitleTrackId = prefs[Keys.SELECTED_SUB_TRACK],
      drmAutoFromChannel = prefs[Keys.DRM_AUTO_FROM_CHANNEL] ?: defaults.drmAutoFromChannel,
      defaultDrmConfig = ChannelDrmConfig(
        scheme = prefs[Keys.DRM_SCHEME]?.let {
          runCatching { DrmSchemeType.valueOf(it) }.getOrDefault(DrmSchemeType.NONE)
        } ?: DrmSchemeType.NONE,
        licenseUrl = prefs[Keys.DRM_LICENSE_URL].orEmpty(),
        authorizationHeader = prefs[Keys.DRM_AUTH_HEADER].orEmpty(),
        customHeaders = customHeadersMap,
        multiSession = prefs[Keys.DRM_MULTI_SESSION] ?: false,
        forceClearSession = prefs[Keys.DRM_FORCE_CLEAR] ?: false,
        licenseTimeoutMs = prefs[Keys.DRM_TIMEOUT_MS] ?: 15_000,
        requireSecureDecoder = prefs[Keys.DRM_SECURE_DECODER] ?: false
      ),
      bufferConfig = BufferConfig(
        preset = prefs[Keys.BUFFER_PRESET]?.let {
          runCatching { BufferPreset.valueOf(it) }.getOrDefault(BufferPreset.BALANCED)
        } ?: BufferPreset.BALANCED,
        minBufferMs = prefs[Keys.MIN_BUFFER_MS] ?: defaults.bufferConfig.minBufferMs,
        maxBufferMs = prefs[Keys.MAX_BUFFER_MS] ?: defaults.bufferConfig.maxBufferMs,
        bufferForPlaybackMs = prefs[Keys.PLAYBACK_BUFFER_MS] ?: defaults.bufferConfig.bufferForPlaybackMs,
        bufferForPlaybackAfterRebufferMs = prefs[Keys.REBUFFER_BUFFER_MS]
          ?: defaults.bufferConfig.bufferForPlaybackAfterRebufferMs,
        backBufferDurationMs = prefs[Keys.BACK_BUFFER_MS] ?: defaults.bufferConfig.backBufferDurationMs,
        liveTargetOffsetMs = prefs[Keys.LIVE_TARGET_OFFSET_MS] ?: defaults.bufferConfig.liveTargetOffsetMs,
        networkTimeoutMs = prefs[Keys.NETWORK_TIMEOUT_MS] ?: defaults.bufferConfig.networkTimeoutMs,
        connectionRetryCount = prefs[Keys.RETRY_COUNT] ?: defaults.bufferConfig.connectionRetryCount,
        rebufferRecoveryEnabled = prefs[Keys.REBUFFER_RECOVERY] ?: defaults.bufferConfig.rebufferRecoveryEnabled,
        autoReconnectEnabled = prefs[Keys.AUTO_RECONNECT] ?: defaults.bufferConfig.autoReconnectEnabled,
        targetBufferBytes = prefs[Keys.TARGET_BUFFER_BYTES] ?: defaults.bufferConfig.targetBufferBytes
      ),
      networkAutoMode = prefs[Keys.NETWORK_AUTO] ?: defaults.networkAutoMode,
      customUserAgent = prefs[Keys.CUSTOM_USER_AGENT] ?: IptvChannel.DEFAULT_USER_AGENT,
      liveAutoMode = prefs[Keys.LIVE_AUTO] ?: defaults.liveAutoMode,
      liveMinOffsetMs = prefs[Keys.LIVE_MIN_OFFSET_MS] ?: defaults.liveMinOffsetMs,
      liveMaxOffsetMs = prefs[Keys.LIVE_MAX_OFFSET_MS] ?: defaults.liveMaxOffsetMs,
      lowLatencyHlsEnabled = prefs[Keys.LL_HLS_ENABLED] ?: defaults.lowLatencyHlsEnabled,
      dashLiveSpeedControlEnabled = prefs[Keys.DASH_LIVE_SPEED] ?: defaults.dashLiveSpeedControlEnabled,
      autoLiveRecoveryEnabled = prefs[Keys.AUTO_LIVE_RECOVERY] ?: defaults.autoLiveRecoveryEnabled
    )
  }

  suspend fun saveSettings(settings: PlaybackSettings) {
    context.caloneSettingsStore.edit { prefs ->
      prefs[Keys.ENGINE_AUTO] = settings.engineAutoMode
      prefs[Keys.ASYNC_QUEUE] = settings.asyncBufferQueueing
      prefs[Keys.SW_FALLBACK] = settings.softwareDecoderFallback
      prefs[Keys.TUNNELED_PLAYBACK] = settings.tunneledPlayback

      prefs[Keys.FORMAT_AUTO] = settings.streamingFormatAuto
      prefs[Keys.FORCED_PROTOCOL] = settings.forcedProtocol.name

      prefs[Keys.VIDEO_QUALITY_AUTO] = settings.videoQualityAuto
      prefs[Keys.MAX_AUTO_HEIGHT] = settings.maxAutoVideoHeight
      if (settings.selectedVideoTrackId != null) {
        prefs[Keys.SELECTED_VIDEO_TRACK] = settings.selectedVideoTrackId
      } else {
        prefs.remove(Keys.SELECTED_VIDEO_TRACK)
      }

      prefs[Keys.ABR_AUTO] = settings.abrAutoMode
      prefs[Keys.MIN_ABR_KBPS] = settings.minAbrBitrateKbps
      prefs[Keys.MAX_ABR_KBPS] = settings.maxAbrBitrateKbps
      prefs[Keys.BANDWIDTH_FRACTION] = settings.bandwidthFraction
      prefs[Keys.MIXED_MIME_ADAPT] = settings.allowMixedMimeTypeAdaptiveness

      prefs[Keys.AUDIO_AUTO] = settings.audioTrackAuto
      prefs[Keys.PREFERRED_AUDIO_LANG] = settings.preferredAudioLanguage
      if (settings.selectedAudioTrackId != null) {
        prefs[Keys.SELECTED_AUDIO_TRACK] = settings.selectedAudioTrackId
      } else {
        prefs.remove(Keys.SELECTED_AUDIO_TRACK)
      }

      prefs[Keys.SUBTITLE_MODE] = settings.subtitleMode.name
      prefs[Keys.PREFERRED_SUB_LANG] = settings.preferredSubtitleLanguage
      if (settings.selectedSubtitleTrackId != null) {
        prefs[Keys.SELECTED_SUB_TRACK] = settings.selectedSubtitleTrackId
      } else {
        prefs.remove(Keys.SELECTED_SUB_TRACK)
      }

      prefs[Keys.DRM_AUTO_FROM_CHANNEL] = settings.drmAutoFromChannel
      prefs[Keys.DRM_SCHEME] = settings.defaultDrmConfig.scheme.name
      prefs[Keys.DRM_LICENSE_URL] = settings.defaultDrmConfig.licenseUrl
      prefs[Keys.DRM_AUTH_HEADER] = settings.defaultDrmConfig.authorizationHeader
      prefs[Keys.DRM_CUSTOM_HEADERS] = JSONObject().apply {
        settings.defaultDrmConfig.customHeaders.forEach { (k, v) -> put(k, v) }
      }.toString()
      prefs[Keys.DRM_MULTI_SESSION] = settings.defaultDrmConfig.multiSession
      prefs[Keys.DRM_FORCE_CLEAR] = settings.defaultDrmConfig.forceClearSession
      prefs[Keys.DRM_TIMEOUT_MS] = settings.defaultDrmConfig.licenseTimeoutMs
      prefs[Keys.DRM_SECURE_DECODER] = settings.defaultDrmConfig.requireSecureDecoder

      prefs[Keys.BUFFER_PRESET] = settings.bufferConfig.preset.name
      prefs[Keys.MIN_BUFFER_MS] = settings.bufferConfig.minBufferMs
      prefs[Keys.MAX_BUFFER_MS] = settings.bufferConfig.maxBufferMs
      prefs[Keys.PLAYBACK_BUFFER_MS] = settings.bufferConfig.bufferForPlaybackMs
      prefs[Keys.REBUFFER_BUFFER_MS] = settings.bufferConfig.bufferForPlaybackAfterRebufferMs
      prefs[Keys.BACK_BUFFER_MS] = settings.bufferConfig.backBufferDurationMs
      prefs[Keys.LIVE_TARGET_OFFSET_MS] = settings.bufferConfig.liveTargetOffsetMs
      prefs[Keys.TARGET_BUFFER_BYTES] = settings.bufferConfig.targetBufferBytes

      prefs[Keys.NETWORK_AUTO] = settings.networkAutoMode
      prefs[Keys.NETWORK_TIMEOUT_MS] = settings.bufferConfig.networkTimeoutMs
      prefs[Keys.RETRY_COUNT] = settings.bufferConfig.connectionRetryCount
      prefs[Keys.REBUFFER_RECOVERY] = settings.bufferConfig.rebufferRecoveryEnabled
      prefs[Keys.AUTO_RECONNECT] = settings.bufferConfig.autoReconnectEnabled
      prefs[Keys.CUSTOM_USER_AGENT] = settings.customUserAgent

      prefs[Keys.LIVE_AUTO] = settings.liveAutoMode
      prefs[Keys.LIVE_MIN_OFFSET_MS] = settings.liveMinOffsetMs
      prefs[Keys.LIVE_MAX_OFFSET_MS] = settings.liveMaxOffsetMs
      prefs[Keys.LL_HLS_ENABLED] = settings.lowLatencyHlsEnabled
      prefs[Keys.DASH_LIVE_SPEED] = settings.dashLiveSpeedControlEnabled
      prefs[Keys.AUTO_LIVE_RECOVERY] = settings.autoLiveRecoveryEnabled
    }
  }
}
