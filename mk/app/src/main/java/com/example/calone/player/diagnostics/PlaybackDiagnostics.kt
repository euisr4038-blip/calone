package com.example.calone.player.diagnostics

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.BandwidthMeter
import com.example.calone.model.DiagnosticsSnapshot
import com.example.calone.model.DrmSessionState
import com.example.calone.model.LogEntry
import com.example.calone.model.LogLevel
import com.example.calone.model.NetworkStatus
import com.example.calone.model.PlayerPlaybackState
import com.example.calone.model.StreamProtocol
import com.example.calone.player.drm.DrmManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

@OptIn(UnstableApi::class)
class PlaybackDiagnostics(
  private val drmManager: DrmManager = DrmManager()
) : AnalyticsListener, BandwidthMeter.EventListener {

  private val _snapshot = MutableStateFlow(DiagnosticsSnapshot())
  val snapshot: StateFlow<DiagnosticsSnapshot> = _snapshot.asStateFlow()

  private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
  val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

  private var cumulativeDroppedFrames: Long = 0L

  fun log(tag: String, message: String, level: LogLevel = LogLevel.INFO) {
    when (level) {
      LogLevel.INFO -> Log.i("CALONE:$tag", message)
      LogLevel.WARN -> Log.w("CALONE:$tag", message)
      LogLevel.ERROR -> Log.e("CALONE:$tag", message)
    }
    _logs.update { current ->
      (current + LogEntry(tag = tag, level = level, message = message)).takeLast(120)
    }
  }

  fun clearLogs() {
    _logs.value = emptyList()
  }

  fun resetForChannel(protocol: StreamProtocol, drmSchemeName: String, securityLevel: String) {
    cumulativeDroppedFrames = 0L
    _snapshot.update { current ->
      current.copy(
        currentResolution = "—",
        currentBitrate = "—",
        videoBitrateBps = 0,
        audioBitrateBps = 0,
        videoFps = 0f,
        audioChannels = 0,
        audioSampleRateHz = 0,
        currentVideoCodec = "—",
        currentAudioCodec = "—",
        streamingProtocol = protocol,
        bufferDurationMs = 0L,
        totalBufferedDurationMs = 0L,
        playbackState = PlayerPlaybackState.RESOLVING,
        droppedFrames = 0L,
        abrSwitchCount = 0,
        bitrateHistoryKbps = emptyList(),
        bandwidthHistoryKbps = emptyList(),
        drmStatus = if (drmSchemeName == "None") DrmSessionState.CLEAR else DrmSessionState.ACQUIRING_LICENSE,
        drmSchemeName = drmSchemeName,
        drmSecurityLevel = securityLevel,
        drmErrorDetail = null,
        lastErrorMessage = null
      )
    }
  }

  fun updateProtocol(protocol: StreamProtocol, isLive: Boolean, isLowLatency: Boolean) {
    _snapshot.update {
      it.copy(
        streamingProtocol = protocol,
        isLiveStream = isLive,
        isLowLatencyLive = isLowLatency
      )
    }
  }

  fun updatePlaybackState(state: PlayerPlaybackState, errorMessage: String? = null) {
    _snapshot.update {
      it.copy(
        playbackState = state,
        lastErrorMessage = errorMessage
      )
    }
  }

  fun updateNetworkStatus(status: NetworkStatus) {
    _snapshot.update { it.copy(networkStatus = status) }
  }

  fun refreshFromPlayer(player: ExoPlayer?, bandwidthMeter: BandwidthMeter?) {
    if (player == null) return
    val bufferedMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
    val totalBufferedMs = player.totalBufferedDuration.coerceAtLeast(0L)
    val videoFormat = player.videoFormat
    val audioFormat = player.audioFormat
    val bwEstimate = bandwidthMeter?.bitrateEstimate?.takeIf { it > 0L } ?: _snapshot.value.estimatedBandwidthBps

    val isLive = player.isCurrentMediaItemLive
    val liveOffset = if (isLive && player.currentLiveOffset != androidx.media3.common.C.TIME_UNSET) {
      player.currentLiveOffset.coerceAtLeast(0L)
    } else {
      0L
    }
    val atLiveEdge = isLive && liveOffset <= 8_000L

    val vBitrate = videoFormat?.bitrate?.takeIf { it > 0 } ?: _snapshot.value.videoBitrateBps
    val aBitrate = audioFormat?.bitrate?.takeIf { it > 0 } ?: _snapshot.value.audioBitrateBps
    val combinedBitrate = vBitrate + aBitrate
    val bitrateStr = when {
      combinedBitrate <= 0 -> "Adaptive"
      combinedBitrate >= 1_000_000 -> String.format("%.2f Mbps", combinedBitrate / 1_000_000f)
      else -> "${combinedBitrate / 1000} kbps"
    }

    val fpsVal = videoFormat?.frameRate?.takeIf { it > 0f } ?: _snapshot.value.videoFps
    val resolutionStr = if (videoFormat != null && videoFormat.width > 0 && videoFormat.height > 0) {
      val fpsSuffix = if (videoFormat.frameRate > 0f) " @ ${videoFormat.frameRate.toInt()}fps" else ""
      "${videoFormat.width}x${videoFormat.height}$fpsSuffix"
    } else {
      _snapshot.value.currentResolution
    }

    val vCodec = formatCodecLabel(videoFormat) ?: _snapshot.value.currentVideoCodec
    val aCodec = formatCodecLabel(audioFormat) ?: _snapshot.value.currentAudioCodec
    val aChannels = audioFormat?.channelCount?.takeIf { it > 0 } ?: _snapshot.value.audioChannels
    val aSampleRate = audioFormat?.sampleRate?.takeIf { it > 0 } ?: _snapshot.value.audioSampleRateHz

    val mappedState = when (player.playbackState) {
      Player.STATE_IDLE -> if (_snapshot.value.playbackState == PlayerPlaybackState.ERROR) {
        PlayerPlaybackState.ERROR
      } else {
        PlayerPlaybackState.IDLE
      }
      Player.STATE_BUFFERING -> PlayerPlaybackState.BUFFERING
      Player.STATE_READY -> if (player.playWhenReady) PlayerPlaybackState.READY else PlayerPlaybackState.PAUSED
      Player.STATE_ENDED -> PlayerPlaybackState.ENDED
      else -> _snapshot.value.playbackState
    }

    val shouldAppendSample = mappedState == PlayerPlaybackState.READY || mappedState == PlayerPlaybackState.BUFFERING

    _snapshot.update { prev ->
      val nextBitrateHistory = if (shouldAppendSample && combinedBitrate > 0) {
        (prev.bitrateHistoryKbps + (combinedBitrate / 1000)).takeLast(32)
      } else {
        prev.bitrateHistoryKbps
      }
      val nextBwHistory = if (shouldAppendSample && bwEstimate > 0L) {
        (prev.bandwidthHistoryKbps + (bwEstimate / 1000L).toInt()).takeLast(32)
      } else {
        prev.bandwidthHistoryKbps
      }
      prev.copy(
        currentResolution = resolutionStr,
        currentBitrate = bitrateStr,
        videoBitrateBps = vBitrate,
        audioBitrateBps = aBitrate,
        videoFps = fpsVal,
        audioChannels = aChannels,
        audioSampleRateHz = aSampleRate,
        currentVideoCodec = vCodec,
        currentAudioCodec = aCodec,
        bufferDurationMs = bufferedMs,
        totalBufferedDurationMs = totalBufferedMs,
        playbackState = mappedState,
        estimatedBandwidthBps = bwEstimate,
        bitrateHistoryKbps = nextBitrateHistory,
        bandwidthHistoryKbps = nextBwHistory,
        isLiveStream = isLive,
        liveOffsetMs = liveOffset,
        isAtLiveEdge = atLiveEdge
      )
    }
  }

  override fun onBandwidthSample(elapsedMs: Int, bytesTransferred: Long, bitrateEstimate: Long) {
    if (bitrateEstimate > 0L) {
      _snapshot.update { it.copy(estimatedBandwidthBps = bitrateEstimate) }
    }
  }

  override fun onVideoSizeChanged(eventTime: AnalyticsListener.EventTime, videoSize: VideoSize) {
    if (videoSize.width > 0 && videoSize.height > 0) {
      val fpsVal = _snapshot.value.videoFps
      val fpsSuffix = if (fpsVal > 0f) " @ ${fpsVal.toInt()}fps" else ""
      val res = "${videoSize.width}x${videoSize.height}$fpsSuffix"
      _snapshot.update { it.copy(currentResolution = res) }
      log("Video", "Resolution switched to $res")
    }
  }

  override fun onDownstreamFormatChanged(
    eventTime: AnalyticsListener.EventTime,
    mediaLoadData: MediaLoadData
  ) {
    val format = mediaLoadData.trackFormat ?: return
    when (mediaLoadData.trackType) {
      androidx.media3.common.C.TRACK_TYPE_VIDEO -> {
        val vBps = format.bitrate.coerceAtLeast(0)
        val vCodec = formatCodecLabel(format)
        val vFps = format.frameRate.takeIf { it > 0f } ?: _snapshot.value.videoFps
        _snapshot.update {
          it.copy(
            videoBitrateBps = if (vBps > 0) vBps else it.videoBitrateBps,
            videoFps = vFps,
            currentVideoCodec = vCodec ?: it.currentVideoCodec,
            abrSwitchCount = it.abrSwitchCount + 1
          )
        }
        if (vBps > 0) {
          log("ABR", "Video rendition switched: ${format.width}x${format.height} @ ${vBps / 1000} kbps")
        }
      }
      androidx.media3.common.C.TRACK_TYPE_AUDIO -> {
        val aBps = format.bitrate.coerceAtLeast(0)
        val aCodec = formatCodecLabel(format)
        _snapshot.update {
          it.copy(
            audioBitrateBps = if (aBps > 0) aBps else it.audioBitrateBps,
            audioChannels = format.channelCount.takeIf { ch -> ch > 0 } ?: it.audioChannels,
            audioSampleRateHz = format.sampleRate.takeIf { sr -> sr > 0 } ?: it.audioSampleRateHz,
            currentAudioCodec = aCodec ?: it.currentAudioCodec
          )
        }
      }
    }
  }

  override fun onDroppedVideoFrames(
    eventTime: AnalyticsListener.EventTime,
    droppedFrames: Int,
    elapsedMs: Long
  ) {
    cumulativeDroppedFrames += droppedFrames
    _snapshot.update { it.copy(droppedFrames = cumulativeDroppedFrames) }
    if (droppedFrames >= 10) {
      log("Decoder", "Dropped $droppedFrames video frames in ${elapsedMs}ms", LogLevel.WARN)
    }
  }

  override fun onLoadError(
    eventTime: AnalyticsListener.EventTime,
    loadEventInfo: LoadEventInfo,
    mediaLoadData: MediaLoadData,
    error: IOException,
    wasCanceled: Boolean
  ) {
    if (!wasCanceled) {
      log("Network", "Load error on ${loadEventInfo.uri}: ${error.message}", LogLevel.WARN)
    }
  }

  fun recordPlayerError(readableMessage: String, technicalDetail: String) {
    log("PlayerError", technicalDetail, LogLevel.WARN)
    _snapshot.update {
      it.copy(
        playbackState = PlayerPlaybackState.ERROR,
        lastErrorMessage = readableMessage
      )
    }
  }

  override fun onDrmSessionAcquired(eventTime: AnalyticsListener.EventTime, state: Int) {
    _snapshot.update { it.copy(drmStatus = DrmSessionState.ACQUIRING_LICENSE, drmErrorDetail = null) }
    log("DRM", "DRM session acquired (state=$state)")
  }

  override fun onDrmKeysLoaded(eventTime: AnalyticsListener.EventTime) {
    _snapshot.update { it.copy(drmStatus = DrmSessionState.LICENSE_READY, drmErrorDetail = null) }
    log("DRM", "Widevine / DRM license keys loaded successfully")
  }

  override fun onDrmKeysRestored(eventTime: AnalyticsListener.EventTime) {
    _snapshot.update { it.copy(drmStatus = DrmSessionState.LICENSE_READY, drmErrorDetail = null) }
    log("DRM", "DRM license keys restored")
  }

  override fun onDrmSessionManagerError(eventTime: AnalyticsListener.EventTime, error: Exception) {
    val detail = drmManager.mapDrmError(error)
    _snapshot.update {
      it.copy(drmStatus = DrmSessionState.ERROR, drmErrorDetail = detail)
    }
    log("DRM", "DRM Error: $detail", LogLevel.ERROR)
  }

  override fun onDrmSessionReleased(eventTime: AnalyticsListener.EventTime) {
    log("DRM", "DRM session released")
  }

  private fun formatCodecLabel(format: Format?): String? {
    if (format == null) return null
    val mime = format.sampleMimeType ?: return format.codecs
    val codecs = format.codecs?.takeIf { it.isNotBlank() }
    return if (codecs != null) "$mime ($codecs)" else mime
  }
}
