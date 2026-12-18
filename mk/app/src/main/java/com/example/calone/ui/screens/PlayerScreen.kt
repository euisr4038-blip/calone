package com.example.calone.ui.screens

import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.calone.model.DiagnosticsSnapshot
import com.example.calone.model.DrmSessionState
import com.example.calone.model.IptvChannel
import com.example.calone.model.PlaybackSettings
import com.example.calone.model.PlayerPlaybackState
import com.example.calone.model.SubtitleSelectionMode
import com.example.calone.model.TrackInfoItem
import com.example.calone.model.TracksSnapshot
import com.example.calone.model.VideoScaleMode
import com.example.calone.ui.components.SignalBadge
import com.example.calone.ui.components.TvFocusableCard
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeckBorder
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.ElevatedDeck
import com.example.ui.theme.EmeraldTelemetry
import com.example.ui.theme.SignalCyan
import kotlinx.coroutines.delay

enum class QuickSheetType { VIDEO, AUDIO, SUBTITLE, SOURCES }

@kotlin.OptIn(ExperimentalLayoutApi::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  exoPlayer: ExoPlayer?,
  activeChannel: IptvChannel?,
  siblingSources: List<IptvChannel>,
  diagnostics: DiagnosticsSnapshot,
  tracks: TracksSnapshot,
  settings: PlaybackSettings,
  isPlaying: Boolean,
  isFullscreen: Boolean,
  isWideScreen: Boolean,
  videoScaleMode: VideoScaleMode,
  onToggleFullscreen: () -> Unit,
  onSetFullscreen: (Boolean) -> Unit,
  onCycleVideoScale: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onZapChannel: (Int) -> Unit,
  onSwitchSource: (IptvChannel) -> Unit,
  onToggleFavorite: () -> Unit,
  onSeekToLiveEdge: () -> Unit,
  onRetry: () -> Unit,
  onOpenChannels: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenDiagnostics: () -> Unit,
  onSelectVideoAuto: () -> Unit,
  onSelectVideoManual: (TrackInfoItem) -> Unit,
  onSelectAudioAuto: () -> Unit,
  onSelectAudioManual: (TrackInfoItem) -> Unit,
  onSelectSubtitleMode: (SubtitleSelectionMode, TrackInfoItem?) -> Unit,
  modifier: Modifier = Modifier
) {
  var showOverlay by remember { mutableStateOf(true) }
  var showTelemetryHud by remember { mutableStateOf(false) }
  var activeQuickSheet by remember { mutableStateOf<QuickSheetType?>(null) }
  val playButtonFocus = remember { FocusRequester() }

  val targetResizeMode = when (videoScaleMode) {
    VideoScaleMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    VideoScaleMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    VideoScaleMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
  }

  LaunchedEffect(showOverlay, activeQuickSheet, isPlaying, isFullscreen) {
    if (isFullscreen && showOverlay && activeQuickSheet == null && isPlaying) {
      delay(5_500L)
      showOverlay = false
    }
  }

  BackHandler(enabled = activeQuickSheet != null || isFullscreen) {
    when {
      activeQuickSheet != null -> activeQuickSheet = null
      isFullscreen -> onSetFullscreen(false)
    }
  }

  val videoViewportContent: @Composable (Modifier) -> Unit = { boxModifier ->
    Box(modifier = boxModifier.background(BroadcastObsidian)) {
      if (activeChannel != null && exoPlayer != null) {
        AndroidView(
          modifier = Modifier
            .fillMaxSize()
            .testTag("exo_player_view"),
          factory = { ctx ->
            PlayerView(ctx).apply {
              layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
              )
              useController = false
              resizeMode = targetResizeMode
              setKeepContentOnPlayerReset(false)
              player = exoPlayer
            }
          },
          update = { view ->
            if (view.player !== exoPlayer) {
              view.player = exoPlayer
            }
            if (view.resizeMode != targetResizeMode) {
              view.resizeMode = targetResizeMode
            }
          }
        )
      } else {
        IdlePlayerBackdrop(
          onOpenChannels = onOpenChannels,
          modifier = Modifier.fillMaxSize()
        )
      }

      if (activeChannel != null && isFullscreen) {
        Surface(
          onClick = { showOverlay = !showOverlay },
          color = Color.Transparent,
          modifier = Modifier.fillMaxSize()
        ) {}
      }

      // Buffering / Reconnecting indicator
      if (diagnostics.playbackState == PlayerPlaybackState.BUFFERING ||
        diagnostics.playbackState == PlayerPlaybackState.RESOLVING ||
        diagnostics.playbackState == PlayerPlaybackState.RECONNECTING
      ) {
        Surface(
          modifier = Modifier.align(Alignment.Center),
          shape = RoundedCornerShape(16.dp),
          color = DeckSurface.copy(alpha = 0.88f),
          border = BorderStroke(1.dp, DeckBorder)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              color = SignalCyan,
              strokeWidth = 2.5.dp
            )
            Text(
              text = diagnostics.playbackState.label,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
          }
        }
      }

      // Error Banner
      if (diagnostics.playbackState == PlayerPlaybackState.ERROR && diagnostics.lastErrorMessage != null) {
        Surface(
          modifier = Modifier
            .align(Alignment.Center)
            .padding(16.dp),
          shape = RoundedCornerShape(16.dp),
          color = DeckSurface.copy(alpha = 0.95f),
          border = BorderStroke(1.5.dp, CrimsonAlert)
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(28.dp))
            Text("Stream Playback Issue", style = MaterialTheme.typography.titleMedium)
            Text(
              text = diagnostics.lastErrorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Button(
                onClick = onRetry,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("retry_stream_button")
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retry")
              }
              OutlinedButton(
                onClick = { onZapChannel(1) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("error_next_channel_button")
              ) {
                Text("Next Channel")
              }
              OutlinedButton(
                onClick = onOpenChannels,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              ) {
                Text("Channels")
              }
            }
          }
        }
      }

      // Fullscreen Cinema OSD Overlay
      if (isFullscreen) {
        AnimatedVisibility(
          visible = showOverlay && activeChannel != null,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier.fillMaxSize()
        ) {
          LaunchedEffect(Unit) {
            runCatching { playButtonFocus.requestFocus() }
          }

          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(
                    BroadcastObsidian.copy(alpha = 0.86f),
                    Color.Transparent,
                    Color.Transparent,
                    BroadcastObsidian.copy(alpha = 0.92f)
                  )
                )
              )
              .windowInsetsPadding(WindowInsets.displayCutout)
              .padding(20.dp)
          ) {
            // Top Broadcast Bar
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                  text = activeChannel?.name.orEmpty(),
                  style = MaterialTheme.typography.titleLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  SignalBadge(
                    text = diagnostics.streamingProtocol.displayName,
                    color = SignalCyan
                  )
                  if (diagnostics.isLiveStream) {
                    SignalBadge(
                      text = if (diagnostics.isLowLatencyLive) "LL-LIVE" else "LIVE",
                      color = BroadcastAmber
                    )
                  }
                  if (diagnostics.drmStatus == DrmSessionState.LICENSE_READY ||
                    activeChannel?.drmConfig?.isEnabled == true
                  ) {
                    SignalBadge(
                      text = "DRM ${diagnostics.drmSecurityLevel}",
                      color = EmeraldTelemetry
                    )
                  }
                  if (!activeChannel?.tvgId.isNullOrBlank()) {
                    SignalBadge(
                      text = "EPG: ${activeChannel.tvgId}",
                      color = SignalCyan
                    )
                  }
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                IconButton(
                  onClick = onToggleFavorite,
                  modifier = Modifier.testTag("player_favorite_button")
                ) {
                  Icon(
                    imageVector = if (activeChannel?.isFavorite == true) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorit",
                    tint = if (activeChannel?.isFavorite == true) BroadcastAmber else MaterialTheme.colorScheme.onSurface
                  )
                }
                if (siblingSources.size > 1) {
                  OutlinedButton(
                    onClick = { activeQuickSheet = QuickSheetType.SOURCES },
                    border = BorderStroke(1.dp, DeckBorder),
                    modifier = Modifier
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag("switch_source_button")
                  ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sumber (${siblingSources.size})", style = MaterialTheme.typography.labelMedium)
                  }
                }
                OutlinedButton(
                  onClick = onCycleVideoScale,
                  border = BorderStroke(1.dp, DeckBorder),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("cycle_scale_button")
                ) {
                  Icon(Icons.Filled.AspectRatio, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(videoScaleMode.label, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                  onClick = { showTelemetryHud = !showTelemetryHud },
                  border = BorderStroke(1.dp, if (showTelemetryHud) SignalCyan else DeckBorder),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("toggle_telemetry_hud_button")
                ) {
                  Text(
                    text = if (showTelemetryHud) "HUD ON" else "HUD",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (showTelemetryHud) SignalCyan else MaterialTheme.colorScheme.onSurface
                  )
                }
                Surface(
                  onClick = {
                    onSetFullscreen(false)
                    onOpenDiagnostics()
                  },
                  shape = RoundedCornerShape(12.dp),
                  color = ElevatedDeck.copy(alpha = 0.85f),
                  border = BorderStroke(1.dp, DeckBorder),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("open_diagnostics_pill")
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Icon(Icons.Filled.MonitorHeart, contentDescription = "Diagnostics", tint = SignalCyan, modifier = Modifier.size(18.dp))
                    Column {
                      Text(diagnostics.currentResolution, style = MaterialTheme.typography.labelMedium)
                      Text(
                        "${diagnostics.currentBitrate} • Buf ${diagnostics.bufferDurationMs / 1000}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  }
                }
                Button(
                  onClick = onToggleFullscreen,
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("toggle_fullscreen_button")
                ) {
                  Icon(Icons.Filled.FullscreenExit, contentDescription = "Mode Sedang", modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Sedang")
                }
              }
            }

            // Bottom Transport & Track Controls
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                IconButton(
                  onClick = { onZapChannel(-1) },
                  modifier = Modifier.testTag("prev_channel_button")
                ) {
                  Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous Channel")
                }

                Button(
                  onClick = onTogglePlayPause,
                  colors = ButtonDefaults.buttonColors(containerColor = SignalCyan),
                  modifier = Modifier
                    .focusRequester(playButtonFocus)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("play_pause_button")
                ) {
                  Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play"
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(if (isPlaying) "Pause" else "Play")
                }

                IconButton(
                  onClick = { onZapChannel(1) },
                  modifier = Modifier.testTag("next_channel_button")
                ) {
                  Icon(Icons.Filled.SkipNext, contentDescription = "Next Channel")
                }

                if (diagnostics.isLiveStream) {
                  OutlinedButton(
                    onClick = onSeekToLiveEdge,
                    border = BorderStroke(
                      1.dp,
                      if (diagnostics.isAtLiveEdge) EmeraldTelemetry else BroadcastAmber
                    ),
                    modifier = Modifier
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag("live_edge_button")
                  ) {
                    Icon(
                      Icons.Filled.FiberManualRecord,
                      contentDescription = null,
                      tint = if (diagnostics.isAtLiveEdge) EmeraldTelemetry else BroadcastAmber,
                      modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                      text = if (diagnostics.isAtLiveEdge) {
                        "LIVE EDGE"
                      } else {
                        "GO LIVE (-${diagnostics.liveOffsetMs / 1000}s)"
                      },
                      style = MaterialTheme.typography.labelMedium
                    )
                  }
                }
              }

              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                  onClick = { activeQuickSheet = QuickSheetType.VIDEO },
                  modifier = Modifier.testTag("quick_quality_button")
                ) {
                  Icon(Icons.Filled.HighQuality, contentDescription = "Video Quality")
                }
                IconButton(
                  onClick = { activeQuickSheet = QuickSheetType.AUDIO },
                  modifier = Modifier.testTag("quick_audio_button")
                ) {
                  Icon(Icons.Filled.Audiotrack, contentDescription = "Audio Track")
                }
                IconButton(
                  onClick = { activeQuickSheet = QuickSheetType.SUBTITLE },
                  modifier = Modifier.testTag("quick_subtitle_button")
                ) {
                  Icon(Icons.Filled.ClosedCaption, contentDescription = "Subtitles")
                }
                IconButton(
                  onClick = {
                    onSetFullscreen(false)
                    onOpenSettings()
                  },
                  modifier = Modifier.testTag("quick_settings_button")
                ) {
                  Icon(Icons.Filled.Settings, contentDescription = "Player Settings")
                }
              }
            }
          }
        }
      }

      // Persistent Live Telemetry HUD Overlay
      if (showTelemetryHud && activeChannel != null && activeQuickSheet == null) {
        PlaybackDiagnosticsOverlayHud(
          snapshot = diagnostics,
          onClose = { showTelemetryHud = false },
          onOpenFullDiagnostics = {
            onSetFullscreen(false)
            onOpenDiagnostics()
          },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = if (isFullscreen && showOverlay) 78.dp else 12.dp, end = 12.dp)
            .widthIn(max = 310.dp)
        )
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(BroadcastObsidian)
      .focusable()
      .onPreviewKeyEvent { event ->
        if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
        when (event.nativeKeyEvent.keyCode) {
          KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
            onTogglePlayPause()
            showOverlay = true
            true
          }
          KeyEvent.KEYCODE_CHANNEL_UP -> {
            onZapChannel(1)
            showOverlay = true
            true
          }
          KeyEvent.KEYCODE_CHANNEL_DOWN -> {
            onZapChannel(-1)
            showOverlay = true
            true
          }
          KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
            if (isFullscreen && !showOverlay) {
              showOverlay = true
              true
            } else {
              false
            }
          }
          KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
            if (isFullscreen && !showOverlay) {
              showOverlay = true
              true
            } else {
              false
            }
          }
          else -> false
        }
      }
  ) {
    if (isFullscreen) {
      videoViewportContent(Modifier.fillMaxSize())
    } else if (activeChannel == null) {
      IdlePlayerBackdrop(
        onOpenChannels = onOpenChannels,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      // MEDIUM ("Sedang") Mode: framed 16:9 / adaptive viewport + persistent controls deck
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = if (isWideScreen) 24.dp else 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Screen Mode Header Bar
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = DeckSurface,
          border = BorderStroke(1.dp, DeckBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          if (isWideScreen) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                  text = activeChannel.name,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = buildString {
                    append("${diagnostics.streamingProtocol.displayName} • ${diagnostics.currentResolution} • ${diagnostics.currentBitrate}")
                    if (activeChannel.tvgId.isNotBlank()) append(" • EPG: ${activeChannel.tvgId}")
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = onToggleFavorite,
                  modifier = Modifier.testTag("player_favorite_button")
                ) {
                  Icon(
                    imageVector = if (activeChannel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorit",
                    tint = if (activeChannel.isFavorite) BroadcastAmber else MaterialTheme.colorScheme.onSurface
                  )
                }
                if (siblingSources.size > 1) {
                  OutlinedButton(
                    onClick = { activeQuickSheet = QuickSheetType.SOURCES },
                    modifier = Modifier
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag("switch_source_button")
                  ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sumber (${siblingSources.size})", style = MaterialTheme.typography.labelSmall)
                  }
                }
                OutlinedButton(
                  onClick = onCycleVideoScale,
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("cycle_scale_button")
                ) {
                  Icon(Icons.Filled.AspectRatio, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(videoScaleMode.label, style = MaterialTheme.typography.labelSmall)
                }
                Button(
                  onClick = onToggleFullscreen,
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("toggle_fullscreen_button")
                ) {
                  Icon(Icons.Filled.Fullscreen, contentDescription = "Full Layar", modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Full Layar")
                }
              }
            }
          } else {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = activeChannel.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = buildString {
                      append("${diagnostics.streamingProtocol.displayName} • ${diagnostics.currentResolution} • ${diagnostics.currentBitrate}")
                      if (activeChannel.tvgId.isNotBlank()) append(" • EPG: ${activeChannel.tvgId}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
                IconButton(
                  onClick = onToggleFavorite,
                  modifier = Modifier.testTag("player_favorite_button")
                ) {
                  Icon(
                    imageVector = if (activeChannel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorit",
                    tint = if (activeChannel.isFavorite) BroadcastAmber else MaterialTheme.colorScheme.onSurface
                  )
                }
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                if (siblingSources.size > 1) {
                  OutlinedButton(
                    onClick = { activeQuickSheet = QuickSheetType.SOURCES },
                    modifier = Modifier
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag("switch_source_button")
                  ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sumber (${siblingSources.size})", style = MaterialTheme.typography.labelSmall)
                  }
                }
                OutlinedButton(
                  onClick = onCycleVideoScale,
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("cycle_scale_button")
                ) {
                  Icon(Icons.Filled.AspectRatio, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(videoScaleMode.label, style = MaterialTheme.typography.labelSmall)
                }
                Button(
                  onClick = onToggleFullscreen,
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("toggle_fullscreen_button")
                ) {
                  Icon(Icons.Filled.Fullscreen, contentDescription = "Full Layar", modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Full Layar")
                }
              }
            }
          }
        }

        // Framed Medium Video Viewport
        val viewportModifier = if (isWideScreen) {
          Modifier
            .fillMaxWidth()
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
        } else {
          Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
        }
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = BroadcastObsidian,
          border = BorderStroke(1.dp, DeckBorder),
          modifier = viewportModifier
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            videoViewportContent(Modifier.fillMaxSize())
            if (diagnostics.playbackState != PlayerPlaybackState.ERROR) {
              Surface(
                onClick = onToggleFullscreen,
                shape = RoundedCornerShape(12.dp),
                color = BroadcastObsidian.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, DeckBorder),
                modifier = Modifier
                  .align(Alignment.BottomEnd)
                  .padding(10.dp)
                  .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                  .testTag("viewport_fullscreen_button")
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                  Icon(
                    imageVector = Icons.Filled.Fullscreen,
                    contentDescription = "Buka Full Layar",
                    tint = SignalCyan,
                    modifier = Modifier.size(24.dp)
                  )
                }
              }
            }
          }
        }

        // Medium Mode Transport & Track Control Deck
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = DeckSurface,
          border = BorderStroke(1.dp, DeckBorder),
          modifier = if (isWideScreen) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().weight(1f)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .then(if (isWideScreen) Modifier else Modifier.verticalScroll(rememberScrollState()))
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              OutlinedButton(
                onClick = { onZapChannel(-1) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("prev_channel_button")
              ) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous Channel")
                Spacer(Modifier.width(4.dp))
                Text("Prev")
              }
              Button(
                onClick = onTogglePlayPause,
                colors = ButtonDefaults.buttonColors(containerColor = SignalCyan),
                modifier = Modifier
                  .focusRequester(playButtonFocus)
                  .defaultMinSize(minHeight = 48.dp)
                  .testTag("play_pause_button")
              ) {
                Icon(
                  imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (isPlaying) "Pause" else "Play"
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isPlaying) "Pause" else "Play")
              }
              OutlinedButton(
                onClick = { onZapChannel(1) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("next_channel_button")
              ) {
                Text("Next")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.SkipNext, contentDescription = "Next Channel")
              }
              if (diagnostics.isLiveStream) {
                OutlinedButton(
                  onClick = onSeekToLiveEdge,
                  border = BorderStroke(
                    1.dp,
                    if (diagnostics.isAtLiveEdge) EmeraldTelemetry else BroadcastAmber
                  ),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("live_edge_button")
                ) {
                  Icon(
                    Icons.Filled.FiberManualRecord,
                    contentDescription = null,
                    tint = if (diagnostics.isAtLiveEdge) EmeraldTelemetry else BroadcastAmber,
                    modifier = Modifier.size(12.dp)
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(if (diagnostics.isAtLiveEdge) "LIVE EDGE" else "GO LIVE")
                }
              }
            }

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              OutlinedButton(
                onClick = { activeQuickSheet = QuickSheetType.VIDEO },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("quick_quality_button")
              ) {
                Icon(Icons.Filled.HighQuality, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Quality")
              }
              OutlinedButton(
                onClick = { activeQuickSheet = QuickSheetType.AUDIO },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("quick_audio_button")
              ) {
                Icon(Icons.Filled.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Audio")
              }
              OutlinedButton(
                onClick = { activeQuickSheet = QuickSheetType.SUBTITLE },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("quick_subtitle_button")
              ) {
                Icon(Icons.Filled.ClosedCaption, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Subtitle")
              }
              OutlinedButton(
                onClick = { showTelemetryHud = !showTelemetryHud },
                border = BorderStroke(1.dp, if (showTelemetryHud) SignalCyan else DeckBorder),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("toggle_telemetry_hud_button")
              ) {
                Text(if (showTelemetryHud) "HUD ON" else "HUD")
              }
              OutlinedButton(
                onClick = onOpenDiagnostics,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("open_diagnostics_pill")
              ) {
                Icon(Icons.Filled.MonitorHeart, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Diagnostics")
              }
              OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("quick_settings_button")
              ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Settings")
              }
            }
          }
        }
      }
    }

    // Quick Track & Source Selector Overlay (D-pad friendly)
    if (activeQuickSheet != null) {
      QuickTrackPickerOverlay(
        sheetType = activeQuickSheet!!,
        tracks = tracks,
        settings = settings,
        activeChannel = activeChannel,
        siblingSources = siblingSources,
        onDismiss = { activeQuickSheet = null },
        onSelectVideoAuto = {
          onSelectVideoAuto()
          activeQuickSheet = null
        },
        onSelectVideoManual = {
          onSelectVideoManual(it)
          activeQuickSheet = null
        },
        onSelectAudioAuto = {
          onSelectAudioAuto()
          activeQuickSheet = null
        },
        onSelectAudioManual = {
          onSelectAudioManual(it)
          activeQuickSheet = null
        },
        onSelectSubtitleMode = { mode, track ->
          onSelectSubtitleMode(mode, track)
          activeQuickSheet = null
        },
        onSelectSource = { ch ->
          onSwitchSource(ch)
          activeQuickSheet = null
        }
      )
    }
  }
}

@Composable
private fun IdlePlayerBackdrop(
  onOpenChannels: () -> Unit,
  modifier: Modifier = Modifier
) {
  Box(modifier = modifier) {
    Image(
      painter = painterResource(id = R.drawable.img_channel_placeholder),
      contentDescription = "CALONE idle broadcast canvas",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(BroadcastObsidian.copy(alpha = 0.55f))
    )
    Column(
      modifier = Modifier
        .align(Alignment.Center)
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      SignalBadge(text = "CALONE MEDIA3 ENGINE READY", color = SignalCyan)
      Text(
        text = "Select an IPTV Channel to Stream",
        style = MaterialTheme.typography.headlineMedium
      )
      Text(
        text = "Supports MPEG-DASH, HLS, LL-HLS, M3U/M3U8 Playlists, ABR & Widevine Modular DRM",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Button(
        onClick = onOpenChannels,
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .testTag("browse_channels_button")
      ) {
        Text("Browse Channels")
      }
    }
  }
}

@Composable
private fun QuickTrackPickerOverlay(
  sheetType: QuickSheetType,
  tracks: TracksSnapshot,
  settings: PlaybackSettings,
  activeChannel: IptvChannel?,
  siblingSources: List<IptvChannel>,
  onDismiss: () -> Unit,
  onSelectVideoAuto: () -> Unit,
  onSelectVideoManual: (TrackInfoItem) -> Unit,
  onSelectAudioAuto: () -> Unit,
  onSelectAudioManual: (TrackInfoItem) -> Unit,
  onSelectSubtitleMode: (SubtitleSelectionMode, TrackInfoItem?) -> Unit,
  onSelectSource: (IptvChannel) -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BroadcastObsidian.copy(alpha = 0.72f))
      .padding(24.dp),
    contentAlignment = Alignment.CenterEnd
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = DeckSurface,
      border = BorderStroke(1.dp, DeckBorder),
      modifier = Modifier
        .fillMaxWidth(0.65f)
        .defaultMinSize(minWidth = 280.dp)
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = when (sheetType) {
              QuickSheetType.VIDEO -> "Video Quality (ABR)"
              QuickSheetType.AUDIO -> "Audio Track"
              QuickSheetType.SUBTITLE -> "Subtitles & Captions"
              QuickSheetType.SOURCES -> "Sumber Utama & Cadangan"
            },
            style = MaterialTheme.typography.titleLarge
          )
          OutlinedButton(onClick = onDismiss) {
            Text("Close")
          }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(
          contentPadding = PaddingValues(vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          when (sheetType) {
            QuickSheetType.VIDEO -> {
              item {
                TvFocusableCard(
                  selected = settings.videoQualityAuto,
                  onClick = onSelectVideoAuto
                ) {
                  Text("Auto (Adaptive Bitrate)", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Automatic resolution switching via Media3 AdaptiveTrackSelection",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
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
                      Text(
                        "${track.bitrateLabel} • ${track.codecs ?: track.mimeType.orEmpty()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                    if (track.isSelected) {
                      SignalBadge("ACTIVE", EmeraldTelemetry)
                    }
                  }
                }
              }
            }
            QuickSheetType.AUDIO -> {
              item {
                TvFocusableCard(
                  selected = settings.audioTrackAuto,
                  onClick = onSelectAudioAuto
                ) {
                  Text("Auto (Preferred: ${settings.preferredAudioLanguage.uppercase()})", style = MaterialTheme.typography.titleMedium)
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
                    if (track.isSelected) {
                      SignalBadge("ACTIVE", EmeraldTelemetry)
                    }
                  }
                }
              }
            }
            QuickSheetType.SUBTITLE -> {
              item {
                TvFocusableCard(
                  selected = settings.subtitleMode == SubtitleSelectionMode.OFF,
                  onClick = { onSelectSubtitleMode(SubtitleSelectionMode.OFF, null) }
                ) {
                  Text("Off", style = MaterialTheme.typography.titleMedium)
                }
              }
              item {
                TvFocusableCard(
                  selected = settings.subtitleMode == SubtitleSelectionMode.AUTO,
                  onClick = { onSelectSubtitleMode(SubtitleSelectionMode.AUTO, null) }
                ) {
                  Text("Auto (${settings.preferredSubtitleLanguage.uppercase()})", style = MaterialTheme.typography.titleMedium)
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
                    if (track.isSelected) {
                      SignalBadge("ACTIVE", EmeraldTelemetry)
                    }
                  }
                }
              }
            }
            QuickSheetType.SOURCES -> {
              items(siblingSources, key = { it.id }) { source ->
                val isCurrent = source.id == activeChannel?.id
                TvFocusableCard(
                  selected = isCurrent,
                  onClick = { onSelectSource(source) }
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                      Text(source.name, style = MaterialTheme.typography.titleMedium)
                      if (source.tvgId.isNotBlank()) {
                        Text(
                          "tvg-id: ${source.tvgId}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                      }
                    }
                    if (isCurrent) {
                      SignalBadge("ACTIVE", EmeraldTelemetry)
                    } else if (com.example.calone.data.repository.ChannelSorter.isBackupSource(source)) {
                      SignalBadge("CADANGAN", BroadcastAmber)
                    } else {
                      SignalBadge("UTAMA", SignalCyan)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
