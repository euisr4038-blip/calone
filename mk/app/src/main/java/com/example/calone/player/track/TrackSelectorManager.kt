package com.example.calone.player.track

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.calone.model.PlaybackSettings
import com.example.calone.model.SubtitleSelectionMode
import com.example.calone.model.TrackInfoItem
import com.example.calone.model.TrackType
import com.example.calone.model.TracksSnapshot

@OptIn(UnstableApi::class)
class TrackSelectorManager {

  fun createTrackSelector(context: Context, settings: PlaybackSettings): DefaultTrackSelector {
    val adaptiveFactory = AdaptiveTrackSelection.Factory(
      /* minDurationForQualityIncreaseMs = */ if (settings.abrAutoMode) 10_000 else 6_000,
      /* maxDurationForQualityDecreaseMs = */ 25_000,
      /* minDurationToRetainAfterDiscardMs = */ 25_000,
      /* bandwidthFraction = */ settings.bandwidthFraction.coerceIn(0.4f, 0.95f)
    )
    return DefaultTrackSelector(context, adaptiveFactory).apply {
      applySettings(this, null, settings)
    }
  }

  fun extractTracks(tracks: Tracks): TracksSnapshot {
    val videos = mutableListOf<TrackInfoItem>()
    val audios = mutableListOf<TrackInfoItem>()
    val subtitles = mutableListOf<TrackInfoItem>()

    tracks.groups.forEachIndexed { groupIdx, group ->
      val trackType = when (group.type) {
        C.TRACK_TYPE_VIDEO -> TrackType.VIDEO
        C.TRACK_TYPE_AUDIO -> TrackType.AUDIO
        C.TRACK_TYPE_TEXT -> TrackType.TEXT
        else -> null
      } ?: return@forEachIndexed

      for (trackIdx in 0 until group.length) {
        val format: Format = group.getTrackFormat(trackIdx)
        val isSupported = group.isTrackSupported(trackIdx)
        val isSelected = group.isTrackSelected(trackIdx)
        val id = "${trackType.name}:$groupIdx:$trackIdx:${format.width}x${format.height}:${format.bitrate}:${format.language.orEmpty()}"
        val item = TrackInfoItem(
          id = id,
          groupIndex = groupIdx,
          trackIndex = trackIdx,
          type = trackType,
          label = buildTrackLabel(trackType, format, trackIdx),
          language = format.language,
          mimeType = format.sampleMimeType,
          codecs = format.codecs,
          width = format.width.coerceAtLeast(0),
          height = format.height.coerceAtLeast(0),
          frameRate = if (format.frameRate > 0f) format.frameRate else 0f,
          bitrateBps = format.bitrate.coerceAtLeast(0),
          channelCount = format.channelCount.coerceAtLeast(0),
          isSupported = isSupported,
          isSelected = isSelected
        )
        when (trackType) {
          TrackType.VIDEO -> videos += item
          TrackType.AUDIO -> audios += item
          TrackType.TEXT -> subtitles += item
        }
      }
    }

    return TracksSnapshot(
      videoTracks = videos.sortedByDescending { it.height * 10_000 + (it.bitrateBps / 1000) },
      audioTracks = audios,
      subtitleTracks = subtitles
    )
  }

  fun applySettings(
    trackSelector: DefaultTrackSelector,
    currentTracks: Tracks?,
    settings: PlaybackSettings
  ) {
    val builder = trackSelector.buildUponParameters()
      .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
      .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
      .clearOverridesOfType(C.TRACK_TYPE_TEXT)
      .setTunnelingEnabled(!settings.engineAutoMode && settings.tunneledPlayback)
      .setAllowVideoMixedMimeTypeAdaptiveness(
        settings.abrAutoMode || settings.allowMixedMimeTypeAdaptiveness
      )

    // 1. Video Quality & ABR constraints
    if (settings.abrAutoMode) {
      builder.setMinVideoBitrate(0)
      builder.setMaxVideoBitrate(Int.MAX_VALUE)
    } else {
      val minBps = settings.minAbrBitrateKbps.coerceAtLeast(0) * 1000
      val maxBps = settings.maxAbrBitrateKbps.coerceAtLeast(200) * 1000
      builder.setMinVideoBitrate(minBps)
      builder.setMaxVideoBitrate(maxOf(minBps, maxBps))
    }

    if (settings.videoQualityAuto) {
      val capHeight = settings.maxAutoVideoHeight.coerceIn(240, 4320)
      val capWidth = (capHeight * 16) / 9 + 128
      builder.setMaxVideoSize(capWidth, capHeight)
    } else if (currentTracks != null && settings.selectedVideoTrackId != null) {
      val snapshot = extractTracks(currentTracks)
      val target = snapshot.videoTracks.firstOrNull {
        it.id == settings.selectedVideoTrackId && it.isSupported
      }
      if (target != null && target.groupIndex in currentTracks.groups.indices) {
        val mediaGroup = currentTracks.groups[target.groupIndex].mediaTrackGroup
        builder.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        builder.setOverrideForType(TrackSelectionOverride(mediaGroup, target.trackIndex))
      }
    }

    // 2. Audio Track Selection
    if (settings.audioTrackAuto) {
      if (settings.preferredAudioLanguage.isNotBlank()) {
        builder.setPreferredAudioLanguage(settings.preferredAudioLanguage.trim())
      } else {
        builder.setPreferredAudioLanguages()
      }
    } else if (currentTracks != null && settings.selectedAudioTrackId != null) {
      val snapshot = extractTracks(currentTracks)
      val target = snapshot.audioTracks.firstOrNull {
        it.id == settings.selectedAudioTrackId && it.isSupported
      }
      if (target != null && target.groupIndex in currentTracks.groups.indices) {
        val mediaGroup = currentTracks.groups[target.groupIndex].mediaTrackGroup
        builder.setOverrideForType(TrackSelectionOverride(mediaGroup, target.trackIndex))
      }
    } else if (settings.preferredAudioLanguage.isNotBlank()) {
      builder.setPreferredAudioLanguage(settings.preferredAudioLanguage.trim())
    }

    // 3. Subtitle Selection
    when (settings.subtitleMode) {
      SubtitleSelectionMode.OFF -> {
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
      }
      SubtitleSelectionMode.AUTO -> {
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        if (settings.preferredSubtitleLanguage.isNotBlank()) {
          builder.setPreferredTextLanguage(settings.preferredSubtitleLanguage.trim())
        } else {
          builder.setPreferredTextLanguages()
        }
      }
      SubtitleSelectionMode.MANUAL -> {
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        val snapshot = currentTracks?.let { extractTracks(it) }
        val target = snapshot?.subtitleTracks?.firstOrNull {
          it.id == settings.selectedSubtitleTrackId && it.isSupported
        }
        if (currentTracks != null && target != null && target.groupIndex in currentTracks.groups.indices) {
          val mediaGroup = currentTracks.groups[target.groupIndex].mediaTrackGroup
          builder.setOverrideForType(TrackSelectionOverride(mediaGroup, target.trackIndex))
        } else if (settings.preferredSubtitleLanguage.isNotBlank()) {
          builder.setPreferredTextLanguage(settings.preferredSubtitleLanguage.trim())
        }
      }
    }

    trackSelector.parameters = builder.build()
  }

  private fun buildTrackLabel(type: TrackType, format: Format, index: Int): String {
    return when (type) {
      TrackType.VIDEO -> {
        val res = if (format.width > 0 && format.height > 0) "${format.height}p" else "Video #${index + 1}"
        val fps = if (format.frameRate > 0f) " ${format.frameRate.toInt()}fps" else ""
        val br = if (format.bitrate > 0) " • ${format.bitrate / 1000} kbps" else ""
        "$res$fps$br"
      }
      TrackType.AUDIO -> {
        val lang = format.language?.uppercase() ?: "UND"
        val ch = if (format.channelCount > 0) "${format.channelCount}ch" else ""
        val label = format.label?.takeIf { it.isNotBlank() } ?: "Audio"
        listOf(label, lang, ch).filter { it.isNotBlank() }.joinToString(" • ")
      }
      TrackType.TEXT -> {
        val lang = format.language?.uppercase() ?: "UND"
        val label = format.label?.takeIf { it.isNotBlank() } ?: "Subtitle #${index + 1}"
        "$label ($lang)"
      }
    }
  }
}
