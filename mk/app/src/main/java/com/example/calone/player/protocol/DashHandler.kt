package com.example.calone.player.protocol

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.example.calone.model.PlaybackSettings

data class DashManifestMetadata(
  val isDynamicLive: Boolean,
  val minBufferTimeMs: Long,
  val periodCount: Int,
  val hasLowLatencyServiceDescription: Boolean
)

@OptIn(UnstableApi::class)
class DashHandler {

  fun createMediaSource(
    mediaItem: MediaItem,
    dataSourceFactory: DataSource.Factory,
    drmSessionManagerProvider: DrmSessionManagerProvider,
    loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    settings: PlaybackSettings
  ): MediaSource {
    val dashMediaItem = mediaItem.buildUpon()
      .setMimeType(MimeTypes.APPLICATION_MPD)
      .build()

    val factory = DashMediaSource.Factory(dataSourceFactory)
      .setDrmSessionManagerProvider(drmSessionManagerProvider)
      .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
      .setFallbackTargetLiveOffsetMs(
        settings.bufferConfig.liveTargetOffsetMs.toLong().coerceIn(500L, 30_000L)
      )

    return factory.createMediaSource(dashMediaItem)
  }

  fun inspectManifest(manifest: Any?): DashManifestMetadata? {
    val dashManifest = manifest as? DashManifest ?: return null
    val hasServiceDesc = dashManifest.serviceDescription != null
    val minBufferMs = if (dashManifest.minBufferTimeMs != C.TIME_UNSET) {
      dashManifest.minBufferTimeMs
    } else {
      0L
    }
    return DashManifestMetadata(
      isDynamicLive = dashManifest.dynamic,
      minBufferTimeMs = minBufferMs,
      periodCount = dashManifest.periodCount,
      hasLowLatencyServiceDescription = hasServiceDesc
    )
  }
}
