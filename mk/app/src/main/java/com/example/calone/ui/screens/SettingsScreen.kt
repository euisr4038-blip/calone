package com.example.calone.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.calone.model.BufferConfig
import com.example.calone.model.BufferPreset
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.PlaybackSettings
import com.example.calone.model.SettingsCategory
import com.example.calone.model.StreamProtocol
import com.example.calone.model.SubtitleSelectionMode
import com.example.calone.model.TrackInfoItem
import com.example.calone.model.TracksSnapshot
import com.example.calone.player.drm.DrmValidationResult
import com.example.calone.ui.components.AutoManualSelector
import com.example.calone.ui.components.FocusableFilterChip
import com.example.calone.ui.components.SettingToggleRow
import com.example.calone.ui.components.SignalBadge
import com.example.calone.ui.components.StepperSettingRow
import com.example.calone.ui.components.TvFocusableCard
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeckBorder
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.ElevatedDeck
import com.example.ui.theme.EmeraldTelemetry
import com.example.ui.theme.SignalCyan

@Composable
fun SettingsScreen(
  settings: PlaybackSettings,
  tracks: TracksSnapshot,
  estimateBufferRamMb: (BufferConfig) -> Int,
  validateDrm: (ChannelDrmConfig) -> DrmValidationResult,
  onUpdateSettings: ((PlaybackSettings) -> PlaybackSettings) -> Unit,
  onApplyBufferPreset: (BufferPreset) -> Unit,
  onUpdateBufferConfig: ((BufferConfig) -> BufferConfig) -> Unit,
  onSelectVideoAuto: () -> Unit,
  onSelectVideoManual: (TrackInfoItem) -> Unit,
  onSelectAudioAuto: () -> Unit,
  onSelectAudioManual: (TrackInfoItem) -> Unit,
  onSelectSubtitleMode: (SubtitleSelectionMode, TrackInfoItem?) -> Unit,
  onUpdateDefaultDrm: ((ChannelDrmConfig) -> ChannelDrmConfig) -> Unit,
  modifier: Modifier = Modifier
) {
  var selectedCategory by remember { mutableStateOf(SettingsCategory.PLAYBACK_ENGINE) }
  var showDetailOnCompact by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .padding(16.dp)
  ) {
    val isTwoPane = maxWidth >= 700.dp

    if (!isTwoPane) {
      BackHandler(enabled = showDetailOnCompact) {
        showDetailOnCompact = false
      }
    }

    if (isTwoPane) {
      Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        SettingsCategoryList(
          selectedCategory = selectedCategory,
          onSelect = { selectedCategory = it },
          modifier = Modifier
            .width(300.dp)
            .fillMaxHeight()
        )

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = DeckSurface,
          border = BorderStroke(1.dp, DeckBorder),
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
        ) {
          SettingsDetailPane(
            category = selectedCategory,
            settings = settings,
            tracks = tracks,
            estimateBufferRamMb = estimateBufferRamMb,
            validateDrm = validateDrm,
            onUpdateSettings = onUpdateSettings,
            onApplyBufferPreset = onApplyBufferPreset,
            onUpdateBufferConfig = onUpdateBufferConfig,
            onSelectVideoAuto = onSelectVideoAuto,
            onSelectVideoManual = onSelectVideoManual,
            onSelectAudioAuto = onSelectAudioAuto,
            onSelectAudioManual = onSelectAudioManual,
            onSelectSubtitleMode = onSelectSubtitleMode,
            onUpdateDefaultDrm = onUpdateDefaultDrm,
            showBackButton = false,
            onBack = {}
          )
        }
      }
    } else {
      if (!showDetailOnCompact) {
        SettingsCategoryList(
          selectedCategory = selectedCategory,
          onSelect = {
            selectedCategory = it
            showDetailOnCompact = true
          },
          modifier = Modifier.fillMaxSize()
        )
      } else {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = DeckSurface,
          border = BorderStroke(1.dp, DeckBorder),
          modifier = Modifier.fillMaxSize()
        ) {
          SettingsDetailPane(
            category = selectedCategory,
            settings = settings,
            tracks = tracks,
            estimateBufferRamMb = estimateBufferRamMb,
            validateDrm = validateDrm,
            onUpdateSettings = onUpdateSettings,
            onApplyBufferPreset = onApplyBufferPreset,
            onUpdateBufferConfig = onUpdateBufferConfig,
            onSelectVideoAuto = onSelectVideoAuto,
            onSelectVideoManual = onSelectVideoManual,
            onSelectAudioAuto = onSelectAudioAuto,
            onSelectAudioManual = onSelectAudioManual,
            onSelectSubtitleMode = onSelectSubtitleMode,
            onUpdateDefaultDrm = onUpdateDefaultDrm,
            showBackButton = true,
            onBack = { showDetailOnCompact = false }
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsCategoryList(
  selectedCategory: SettingsCategory,
  onSelect: (SettingsCategory) -> Unit,
  modifier: Modifier = Modifier
) {
  LazyColumn(
    modifier = modifier,
    contentPadding = PaddingValues(bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    item {
      Text(
        text = "CALONE Player Settings",
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(bottom = 6.dp)
      )
    }
    items(SettingsCategory.entries) { cat ->
      TvFocusableCard(
        selected = cat == selectedCategory,
        onClick = { onSelect(cat) },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_cat_${cat.name.lowercase()}")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Icon(
            imageVector = categoryIcon(cat),
            contentDescription = null,
            tint = if (cat == selectedCategory) SignalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(cat.title, style = MaterialTheme.typography.titleMedium)
            Text(
              cat.subtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsDetailPane(
  category: SettingsCategory,
  settings: PlaybackSettings,
  tracks: TracksSnapshot,
  estimateBufferRamMb: (BufferConfig) -> Int,
  validateDrm: (ChannelDrmConfig) -> DrmValidationResult,
  onUpdateSettings: ((PlaybackSettings) -> PlaybackSettings) -> Unit,
  onApplyBufferPreset: (BufferPreset) -> Unit,
  onUpdateBufferConfig: ((BufferConfig) -> BufferConfig) -> Unit,
  onSelectVideoAuto: () -> Unit,
  onSelectVideoManual: (TrackInfoItem) -> Unit,
  onSelectAudioAuto: () -> Unit,
  onSelectAudioManual: (TrackInfoItem) -> Unit,
  onSelectSubtitleMode: (SubtitleSelectionMode, TrackInfoItem?) -> Unit,
  onUpdateDefaultDrm: ((ChannelDrmConfig) -> ChannelDrmConfig) -> Unit,
  showBackButton: Boolean,
  onBack: () -> Unit
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (showBackButton) {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to settings categories")
          }
        }
        Column {
          Text(category.title, style = MaterialTheme.typography.titleLarge)
          Text(
            category.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
      Spacer(Modifier.height(6.dp))
    }

    when (category) {
      SettingsCategory.PLAYBACK_ENGINE -> {
        item {
          AutoManualSelector(
            isAuto = settings.engineAutoMode,
            onSelectAuto = { auto -> onUpdateSettings { it.copy(engineAutoMode = auto) } },
            testTagPrefix = "engine_mode"
          )
        }
        item {
          SettingToggleRow(
            title = "MediaCodec Async Buffer Queueing",
            subtitle = "Reduces dropped frames and jitter on high-bitrate & DRM streams",
            checked = settings.asyncBufferQueueing,
            enabled = !settings.engineAutoMode,
            onCheckedChange = { v -> onUpdateSettings { it.copy(asyncBufferQueueing = v) } }
          )
        }
        item {
          SettingToggleRow(
            title = "Software Decoder Fallback",
            subtitle = "Allow Media3 extension/software fallback if hardware codec fails",
            checked = settings.softwareDecoderFallback,
            enabled = !settings.engineAutoMode,
            onCheckedChange = { v -> onUpdateSettings { it.copy(softwareDecoderFallback = v) } }
          )
        }
        item {
          SettingToggleRow(
            title = "Android TV Tunneled Playback",
            subtitle = "Hardware A/V sync tunneling for 4K TVs where supported",
            checked = settings.tunneledPlayback,
            enabled = !settings.engineAutoMode,
            onCheckedChange = { v -> onUpdateSettings { it.copy(tunneledPlayback = v) } }
          )
        }
      }

      SettingsCategory.STREAMING_FORMAT -> {
        item {
          AutoManualSelector(
            isAuto = settings.streamingFormatAuto,
            onSelectAuto = { auto ->
              onUpdateSettings {
                it.copy(
                  streamingFormatAuto = auto,
                  forcedProtocol = if (auto) StreamProtocol.AUTO else it.forcedProtocol
                )
              }
            },
            testTagPrefix = "format_mode"
          )
        }
        val manualProtocols = listOf(
          StreamProtocol.MPEG_DASH,
          StreamProtocol.DASH_LIVE,
          StreamProtocol.HLS,
          StreamProtocol.HLS_LIVE,
          StreamProtocol.LL_HLS,
          StreamProtocol.PROGRESSIVE
        )
        items(manualProtocols) { proto ->
          TvFocusableCard(
            selected = !settings.streamingFormatAuto && settings.forcedProtocol == proto,
            onClick = {
              onUpdateSettings {
                it.copy(streamingFormatAuto = false, forcedProtocol = proto)
              }
            }
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(proto.displayName, style = MaterialTheme.typography.titleMedium)
              if (!settings.streamingFormatAuto && settings.forcedProtocol == proto) {
                SignalBadge("ACTIVE", SignalCyan)
              }
            }
          }
        }
      }

      SettingsCategory.VIDEO_QUALITY -> {
        item {
          AutoManualSelector(
            isAuto = settings.videoQualityAuto,
            onSelectAuto = { auto ->
              if (auto) onSelectVideoAuto() else tracks.videoTracks.firstOrNull { it.isSupported }?.let(onSelectVideoManual)
            },
            testTagPrefix = "video_quality_mode"
          )
        }
        item {
          StepperSettingRow(
            title = "Max Auto Resolution Cap",
            subtitle = "Upper resolution bound when Auto Quality is active",
            valueLabel = "${settings.maxAutoVideoHeight}p",
            enabled = settings.videoQualityAuto,
            onDecrement = {
              val next = when {
                settings.maxAutoVideoHeight > 1080 -> 1080
                settings.maxAutoVideoHeight > 720 -> 720
                settings.maxAutoVideoHeight > 480 -> 480
                else -> 360
              }
              onUpdateSettings { it.copy(maxAutoVideoHeight = next) }
            },
            onIncrement = {
              val next = when {
                settings.maxAutoVideoHeight < 480 -> 480
                settings.maxAutoVideoHeight < 720 -> 720
                settings.maxAutoVideoHeight < 1080 -> 1080
                else -> 2160
              }
              onUpdateSettings { it.copy(maxAutoVideoHeight = next) }
            }
          )
        }
        item {
          Text(
            text = if (tracks.videoTracks.isEmpty()) {
              "Start playing a stream to inspect and lock available video resolutions."
            } else {
              "Available Renditions in Active Stream (${tracks.videoTracks.size}):"
            },
            style = MaterialTheme.typography.labelLarge,
            color = SignalCyan
          )
        }
        items(tracks.videoTracks.filter { it.isSupported }) { track ->
          TvFocusableCard(
            selected = !settings.videoQualityAuto && track.isSelected,
            onClick = { onSelectVideoManual(track) }
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(track.resolutionLabel, style = MaterialTheme.typography.titleMedium)
                Text("${track.bitrateLabel} • ${track.codecs ?: track.mimeType.orEmpty()}", style = MaterialTheme.typography.labelSmall)
              }
              if (track.isSelected) SignalBadge("SELECTED", EmeraldTelemetry)
            }
          }
        }
      }

      SettingsCategory.ADAPTIVE_BITRATE -> {
        item {
          AutoManualSelector(
            isAuto = settings.abrAutoMode,
            onSelectAuto = { auto -> onUpdateSettings { it.copy(abrAutoMode = auto) } },
            testTagPrefix = "abr_mode"
          )
        }
        item {
          StepperSettingRow(
            title = "Minimum ABR Bitrate",
            valueLabel = "${settings.minAbrBitrateKbps} kbps",
            enabled = !settings.abrAutoMode,
            onDecrement = {
              onUpdateSettings { it.copy(minAbrBitrateKbps = (it.minAbrBitrateKbps - 250).coerceAtLeast(0)) }
            },
            onIncrement = {
              onUpdateSettings {
                it.copy(minAbrBitrateKbps = (it.minAbrBitrateKbps + 250).coerceAtMost(it.maxAbrBitrateKbps))
              }
            }
          )
        }
        item {
          StepperSettingRow(
            title = "Maximum ABR Bitrate",
            valueLabel = "${settings.maxAbrBitrateKbps} kbps",
            enabled = !settings.abrAutoMode,
            onDecrement = {
              onUpdateSettings {
                it.copy(maxAbrBitrateKbps = (it.maxAbrBitrateKbps - 1000).coerceAtLeast(maxOf(500, it.minAbrBitrateKbps)))
              }
            },
            onIncrement = {
              onUpdateSettings { it.copy(maxAbrBitrateKbps = (it.maxAbrBitrateKbps + 1000).coerceAtMost(50_000)) }
            }
          )
        }
        item {
          StepperSettingRow(
            title = "Bandwidth Estimation Fraction",
            subtitle = "Portion of measured bandwidth Media3 uses for ABR upgrades",
            valueLabel = "${(settings.bandwidthFraction * 100).toInt()}%",
            enabled = !settings.abrAutoMode,
            onDecrement = {
              onUpdateSettings { it.copy(bandwidthFraction = (it.bandwidthFraction - 0.05f).coerceAtLeast(0.40f)) }
            },
            onIncrement = {
              onUpdateSettings { it.copy(bandwidthFraction = (it.bandwidthFraction + 0.05f).coerceAtMost(0.95f)) }
            }
          )
        }
        item {
          SettingToggleRow(
            title = "Mixed MIME Type Adaptiveness",
            subtitle = "Allow ABR switching across H.264/HEVC adaptation sets when supported",
            checked = settings.allowMixedMimeTypeAdaptiveness,
            enabled = !settings.abrAutoMode,
            onCheckedChange = { v -> onUpdateSettings { it.copy(allowMixedMimeTypeAdaptiveness = v) } }
          )
        }
      }

      SettingsCategory.AUDIO_TRACK -> {
        item {
          AutoManualSelector(
            isAuto = settings.audioTrackAuto,
            onSelectAuto = { auto ->
              if (auto) onSelectAudioAuto() else tracks.audioTracks.firstOrNull { it.isSupported }?.let(onSelectAudioManual)
            },
            testTagPrefix = "audio_mode"
          )
        }
        item {
          Text("Preferred Audio Language", style = MaterialTheme.typography.labelLarge, color = SignalCyan)
          Spacer(Modifier.height(6.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("en", "id", "es", "fr", "de", "ja")) { lang ->
              FocusableFilterChip(
                label = lang.uppercase(),
                selected = settings.preferredAudioLanguage.equals(lang, ignoreCase = true),
                onClick = { onUpdateSettings { it.copy(preferredAudioLanguage = lang) } }
              )
            }
          }
        }
        items(tracks.audioTracks.filter { it.isSupported }) { track ->
          TvFocusableCard(
            selected = !settings.audioTrackAuto && track.isSelected,
            onClick = { onSelectAudioManual(track) }
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(track.label, style = MaterialTheme.typography.bodyLarge)
              if (track.isSelected) SignalBadge("ACTIVE", EmeraldTelemetry)
            }
          }
        }
      }

      SettingsCategory.SUBTITLE -> {
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SubtitleSelectionMode.entries) { mode ->
              FocusableFilterChip(
                label = mode.displayName,
                selected = settings.subtitleMode == mode,
                onClick = {
                  val track = if (mode == SubtitleSelectionMode.MANUAL) {
                    tracks.subtitleTracks.firstOrNull { it.isSupported }
                  } else null
                  onSelectSubtitleMode(mode, track)
                }
              )
            }
          }
        }
        item {
          Text("Preferred Subtitle Language", style = MaterialTheme.typography.labelLarge, color = SignalCyan)
          Spacer(Modifier.height(6.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("en", "id", "es", "fr", "ja")) { lang ->
              FocusableFilterChip(
                label = lang.uppercase(),
                selected = settings.preferredSubtitleLanguage.equals(lang, ignoreCase = true),
                onClick = { onUpdateSettings { it.copy(preferredSubtitleLanguage = lang) } }
              )
            }
          }
        }
        items(tracks.subtitleTracks.filter { it.isSupported }) { track ->
          TvFocusableCard(
            selected = settings.subtitleMode == SubtitleSelectionMode.MANUAL && track.isSelected,
            onClick = { onSelectSubtitleMode(SubtitleSelectionMode.MANUAL, track) }
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(track.label, style = MaterialTheme.typography.bodyLarge)
              if (track.isSelected) SignalBadge("ACTIVE", EmeraldTelemetry)
            }
          }
        }
      }

      SettingsCategory.DRM_SETTINGS -> {
        item {
          AutoManualSelector(
            isAuto = settings.drmAutoFromChannel,
            autoLabel = "Auto (Per-Channel)",
            manualLabel = "Manual Default",
            onSelectAuto = { auto -> onUpdateSettings { it.copy(drmAutoFromChannel = auto) } },
            testTagPrefix = "drm_mode"
          )
        }
        item {
          DrmSettingsSection(
            drmConfig = settings.defaultDrmConfig,
            validateDrm = validateDrm,
            onUpdateDrm = onUpdateDefaultDrm
          )
        }
      }

      SettingsCategory.BUFFER_SETTINGS -> {
        item {
          Text("Buffer Profile Preset", style = MaterialTheme.typography.labelLarge, color = SignalCyan)
          Spacer(Modifier.height(6.dp))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BufferPreset.entries.forEach { preset ->
              TvFocusableCard(
                selected = settings.bufferConfig.preset == preset,
                onClick = { onApplyBufferPreset(preset) },
                modifier = Modifier.testTag("buffer_preset_${preset.name.lowercase()}")
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(preset.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                      preset.description,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                  if (settings.bufferConfig.preset == preset) {
                    SignalBadge("ACTIVE", SignalCyan)
                  }
                }
              }
            }
          }
        }
        item {
          val ramMb = estimateBufferRamMb(settings.bufferConfig)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = ElevatedDeck,
            border = BorderStroke(1.dp, DeckBorder),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Validated Media3 LoadControl Footprint", style = MaterialTheme.typography.bodyMedium)
              SignalBadge("~$ramMb MB RAM", if (ramMb <= 56) EmeraldTelemetry else BroadcastAmber)
            }
          }
        }
        item {
          StepperSettingRow(
            title = "Minimum Buffer Duration",
            valueLabel = "${settings.bufferConfig.minBufferMs} ms",
            onDecrement = {
              onUpdateBufferConfig { it.copy(minBufferMs = it.minBufferMs - 1000) }
            },
            onIncrement = {
              onUpdateBufferConfig { it.copy(minBufferMs = it.minBufferMs + 1000) }
            }
          )
        }
        item {
          StepperSettingRow(
            title = "Maximum Buffer Duration",
            valueLabel = "${settings.bufferConfig.maxBufferMs} ms",
            onDecrement = {
              onUpdateBufferConfig { it.copy(maxBufferMs = it.maxBufferMs - 2500) }
            },
            onIncrement = {
              onUpdateBufferConfig { it.copy(maxBufferMs = it.maxBufferMs + 2500) }
            }
          )
        }
        item {
          StepperSettingRow(
            title = "Buffer For Playback",
            valueLabel = "${settings.bufferConfig.bufferForPlaybackMs} ms",
            onDecrement = {
              onUpdateBufferConfig { it.copy(bufferForPlaybackMs = it.bufferForPlaybackMs - 250) }
            },
            onIncrement = {
              onUpdateBufferConfig { it.copy(bufferForPlaybackMs = it.bufferForPlaybackMs + 250) }
            }
          )
        }
        item {
          StepperSettingRow(
            title = "Buffer For Playback After Rebuffer",
            valueLabel = "${settings.bufferConfig.bufferForPlaybackAfterRebufferMs} ms",
            onDecrement = {
              onUpdateBufferConfig {
                it.copy(bufferForPlaybackAfterRebufferMs = it.bufferForPlaybackAfterRebufferMs - 500)
              }
            },
            onIncrement = {
              onUpdateBufferConfig {
                it.copy(bufferForPlaybackAfterRebufferMs = it.bufferForPlaybackAfterRebufferMs + 500)
              }
            }
          )
        }
        item {
          StepperSettingRow(
            title = "Back Buffer Duration",
            valueLabel = "${settings.bufferConfig.backBufferDurationMs} ms",
            onDecrement = {
              onUpdateBufferConfig { it.copy(backBufferDurationMs = it.backBufferDurationMs - 2500) }
            },
            onIncrement = {
              onUpdateBufferConfig { it.copy(backBufferDurationMs = it.backBufferDurationMs + 2500) }
            }
          )
        }
      }

      SettingsCategory.NETWORK_SETTINGS -> {
        item {
          AutoManualSelector(
            isAuto = settings.networkAutoMode,
            onSelectAuto = { auto -> onUpdateSettings { it.copy(networkAutoMode = auto) } },
            testTagPrefix = "network_mode"
          )
        }
        item {
          StepperSettingRow(
            title = "Network Timeout",
            valueLabel = "${settings.bufferConfig.networkTimeoutMs} ms",
            onDecrement = {
              onUpdateBufferConfig { it.copy(networkTimeoutMs = it.networkTimeoutMs - 1000) }
            },
            onIncrement = {
              onUpdateBufferConfig { it.copy(networkTimeoutMs = it.networkTimeoutMs + 1000) }
            }
          )
        }
        item {
          StepperSettingRow(
            title = "Connection Retry Count",
            valueLabel = "${settings.bufferConfig.connectionRetryCount} retries",
            onDecrement = {
              onUpdateBufferConfig { it.copy(connectionRetryCount = it.connectionRetryCount - 1) }
            },
            onIncrement = {
              onUpdateBufferConfig { it.copy(connectionRetryCount = it.connectionRetryCount + 1) }
            }
          )
        }
        item {
          SettingToggleRow(
            title = "Rebuffer Recovery",
            subtitle = "Automatically recover stalled segment loads with exponential backoff",
            checked = settings.bufferConfig.rebufferRecoveryEnabled,
            onCheckedChange = { v -> onUpdateBufferConfig { it.copy(rebufferRecoveryEnabled = v) } }
          )
        }
        item {
          SettingToggleRow(
            title = "Auto Reconnect on Network Loss",
            subtitle = "Monitor ConnectivityManager and resume live stream on reconnect",
            checked = settings.bufferConfig.autoReconnectEnabled,
            onCheckedChange = { v -> onUpdateBufferConfig { it.copy(autoReconnectEnabled = v) } }
          )
        }
        item {
          var uaDraft by remember(settings.customUserAgent) { mutableStateOf(settings.customUserAgent) }
          OutlinedTextField(
            value = uaDraft,
            onValueChange = { uaDraft = it },
            enabled = !settings.networkAutoMode,
            label = { Text("HTTP User-Agent") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          if (!settings.networkAutoMode) {
            Spacer(Modifier.height(6.dp))
            Button(onClick = { onUpdateSettings { it.copy(customUserAgent = uaDraft) } }) {
              Text("Apply User-Agent")
            }
          }
        }
      }

      SettingsCategory.LIVE_STREAMING -> {
        item {
          AutoManualSelector(
            isAuto = settings.liveAutoMode,
            onSelectAuto = { auto -> onUpdateSettings { it.copy(liveAutoMode = auto) } },
            testTagPrefix = "live_mode"
          )
        }
        item {
          StepperSettingRow(
            title = "Live Target Offset",
            subtitle = "Target latency behind live broadcast edge",
            valueLabel = "${settings.bufferConfig.liveTargetOffsetMs} ms",
            onDecrement = {
              onUpdateBufferConfig { it.copy(liveTargetOffsetMs = it.liveTargetOffsetMs - 500) }
            },
            onIncrement = {
              onUpdateBufferConfig { it.copy(liveTargetOffsetMs = it.liveTargetOffsetMs + 500) }
            }
          )
        }
        item {
          SettingToggleRow(
            title = "Low-Latency HLS (LL-HLS)",
            subtitle = "Enable partial segment / block reload handling when supported",
            checked = settings.lowLatencyHlsEnabled,
            enabled = !settings.liveAutoMode,
            onCheckedChange = { v -> onUpdateSettings { it.copy(lowLatencyHlsEnabled = v) } }
          )
        }
        item {
          SettingToggleRow(
            title = "DASH Live Speed Control",
            subtitle = "Smooth 0.96x–1.04x playback speed adjustment to hold live target offset",
            checked = settings.dashLiveSpeedControlEnabled,
            enabled = !settings.liveAutoMode,
            onCheckedChange = { v -> onUpdateSettings { it.copy(dashLiveSpeedControlEnabled = v) } }
          )
        }
        item {
          SettingToggleRow(
            title = "Automatic Live Recovery",
            subtitle = "Auto seek to live edge on ERROR_CODE_BEHIND_LIVE_WINDOW",
            checked = settings.autoLiveRecoveryEnabled,
            onCheckedChange = { v -> onUpdateSettings { it.copy(autoLiveRecoveryEnabled = v) } }
          )
        }
      }
    }
  }
}

@Composable
private fun DrmSettingsSection(
  drmConfig: ChannelDrmConfig,
  validateDrm: (ChannelDrmConfig) -> DrmValidationResult,
  onUpdateDrm: ((ChannelDrmConfig) -> ChannelDrmConfig) -> Unit
) {
  var licenseUrl by remember(drmConfig.licenseUrl) { mutableStateOf(drmConfig.licenseUrl) }
  var authHeader by remember(drmConfig.authorizationHeader) { mutableStateOf(drmConfig.authorizationHeader) }
  var customHeaders by remember(drmConfig.customHeaders) {
    mutableStateOf(drmConfig.customHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" })
  }

  val validation = validateDrm(drmConfig)

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("DRM Scheme UUID", style = MaterialTheme.typography.labelLarge, color = SignalCyan)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(DrmSchemeType.entries) { scheme ->
        FocusableFilterChip(
          label = scheme.displayName,
          selected = drmConfig.scheme == scheme,
          onClick = { onUpdateDrm { it.copy(scheme = scheme) } }
        )
      }
    }

    if (drmConfig.scheme != DrmSchemeType.NONE) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = ElevatedDeck,
        border = BorderStroke(1.dp, if (validation.isValid) EmeraldTelemetry else CrimsonAlert),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = if (validation.isValid) {
            "UUID: ${drmConfig.scheme.uuid}"
          } else {
            validation.errorMessage ?: "Invalid DRM Config"
          },
          style = MaterialTheme.typography.labelSmall,
          color = if (validation.isValid) EmeraldTelemetry else CrimsonAlert,
          modifier = Modifier.padding(10.dp)
        )
      }

      OutlinedTextField(
        value = licenseUrl,
        onValueChange = { licenseUrl = it },
        label = { Text("License Server URL") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      OutlinedTextField(
        value = authHeader,
        onValueChange = { authHeader = it },
        label = { Text("Authorization Header") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      OutlinedTextField(
        value = customHeaders,
        onValueChange = { customHeaders = it },
        label = { Text("Custom Request Headers (Key: Value)") },
        minLines = 2,
        modifier = Modifier.fillMaxWidth()
      )
      Button(
        onClick = {
          val parsed = customHeaders.lines().mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
          }.toMap()
          onUpdateDrm {
            it.copy(
              licenseUrl = licenseUrl.trim(),
              authorizationHeader = authHeader.trim(),
              customHeaders = parsed
            )
          }
        }
      ) {
        Text("Save Global DRM Config")
      }

      StepperSettingRow(
        title = "License Request Timeout",
        valueLabel = "${drmConfig.licenseTimeoutMs} ms",
        onDecrement = {
          onUpdateDrm { it.copy(licenseTimeoutMs = (it.licenseTimeoutMs - 1000).coerceAtLeast(2_000)) }
        },
        onIncrement = {
          onUpdateDrm { it.copy(licenseTimeoutMs = (it.licenseTimeoutMs + 1000).coerceAtMost(60_000)) }
        }
      )
      SettingToggleRow(
        title = "Multi-Session DRM",
        subtitle = "Enable key rotation and multi-key license sessions",
        checked = drmConfig.multiSession,
        onCheckedChange = { v -> onUpdateDrm { it.copy(multiSession = v) } }
      )
      SettingToggleRow(
        title = "Require Secure Decoder (L1)",
        subtitle = "Prefer hardware-backed secure media path when supported by device",
        checked = drmConfig.requireSecureDecoder,
        onCheckedChange = { v -> onUpdateDrm { it.copy(requireSecureDecoder = v) } }
      )
    }
  }
}

private fun categoryIcon(cat: SettingsCategory): ImageVector = when (cat) {
  SettingsCategory.PLAYBACK_ENGINE -> Icons.Filled.Tune
  SettingsCategory.STREAMING_FORMAT -> Icons.Filled.SettingsInputAntenna
  SettingsCategory.VIDEO_QUALITY -> Icons.Filled.HighQuality
  SettingsCategory.ADAPTIVE_BITRATE -> Icons.Filled.Speed
  SettingsCategory.AUDIO_TRACK -> Icons.Filled.Audiotrack
  SettingsCategory.SUBTITLE -> Icons.Filled.ClosedCaption
  SettingsCategory.DRM_SETTINGS -> Icons.Filled.Lock
  SettingsCategory.BUFFER_SETTINGS -> Icons.Filled.Memory
  SettingsCategory.NETWORK_SETTINGS -> Icons.Filled.NetworkCheck
  SettingsCategory.LIVE_STREAMING -> Icons.Filled.LiveTv
}
