package com.example.calone.player.protocol

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.example.calone.model.PlaybackSettings

data class HlsManifestMetadata(
  val isLive: Boolean,
  val isLowLatency: Boolean,
  val variantCount: Int,
  val targetDurationSec: Long
)

@OptIn(UnstableApi::class)
class HlsHandler {

  fun createMediaSource(
    mediaItem: MediaItem,
    dataSourceFactory: DataSource.Factory,
    drmSessionManagerProvider: DrmSessionManagerProvider,
    loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    settings: PlaybackSettings
  ): MediaSource {
    val hlsMediaItem = mediaItem.buildUpon()
      .setMimeType(MimeTypes.APPLICATION_M3U8)
      .build()

    val factory = HlsMediaSource.Factory(dataSourceFactory)
      .setDrmSessionManagerProvider(drmSessionManagerProvider)
      .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
      .setAllowChunklessPreparation(true)
      .setTimestampAdjusterInitializationTimeoutMs(
        settings.bufferConfig.networkTimeoutMs.toLong().coerceIn(3_000L, 60_000L)
      )

    return factory.createMediaSource(hlsMediaItem)
  }

  fun inspectManifest(manifest: Any?): HlsManifestMetadata? {
    val hlsManifest = manifest as? HlsManifest ?: return null
    val mediaPlaylist = hlsManifest.mediaPlaylist
    val multivariant = hlsManifest.multivariantPlaylist
    val isLive = !mediaPlaylist.hasEndTag
    val isLowLatency = mediaPlaylist.partTargetDurationUs != C.TIME_UNSET ||
      mediaPlaylist.serverControl.canBlockReload
    val targetDurationSec = if (mediaPlaylist.targetDurationUs != C.TIME_UNSET) {
      mediaPlaylist.targetDurationUs / 1_000_000L
    } else {
      0L
    }
    return HlsManifestMetadata(
      isLive = isLive,
      isLowLatency = isLowLatency,
      variantCount = multivariant.variants.size,
      targetDurationSec = targetDurationSec
    )
  }
}
