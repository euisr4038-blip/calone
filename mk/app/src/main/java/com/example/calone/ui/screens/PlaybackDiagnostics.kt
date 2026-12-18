package com.example.calone.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.calone.model.DiagnosticsSnapshot
import com.example.calone.model.DrmSessionState
import com.example.calone.model.IptvChannel
import com.example.calone.model.LogEntry
import com.example.calone.model.LogLevel
import com.example.calone.model.PlayerPlaybackState
import com.example.calone.model.TracksSnapshot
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MetricCardSpec(
  val testTag: String,
  val title: String,
  val value: String,
  val detail: String,
  val secondaryDetail: String,
  val accent: Color,
  val icon: ImageVector
)

@Composable
fun PlaybackDiagnostics(
  snapshot: DiagnosticsSnapshot,
  activeChannel: IptvChannel?,
  tracks: TracksSnapshot,
  logs: List<LogEntry>,
  isWideScreen: Boolean,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier
) {
  val selectedVideoTrack = remember(tracks.videoTracks) {
    tracks.videoTracks.firstOrNull { it.isSelected }
  }
  val selectedAudioTrack = remember(tracks.audioTracks) {
    tracks.audioTracks.firstOrNull { it.isSelected }
  }

  val dropHealthAccent = when {
    snapshot.droppedFrames == 0L -> EmeraldTelemetry
    snapshot.droppedFrames <= 25L -> BroadcastAmber
    else -> CrimsonAlert
  }
  val dropHealthStatus = when {
    snapshot.droppedFrames == 0L -> "Healthy • No frame drops"
    snapshot.droppedFrames <= 25L -> "Minor decoder frame drops"
    else -> "High drop rate • Lower resolution or increase buffer"
  }

  val audioLayoutLabel = buildString {
    if (snapshot.audioChannels > 0) append("${snapshot.audioChannels}ch")
    if (snapshot.audioSampleRateHz > 0) {
      if (isNotEmpty()) append(" • ")
      append("${snapshot.audioSampleRateHz / 1000f} kHz")
    }
    selectedAudioTrack?.language?.takeIf { it.isNotBlank() }?.let { lang ->
      if (isNotEmpty()) append(" • ")
      append(lang.uppercase(Locale.ROOT))
    }
  }.ifBlank { "Auto audio pipeline" }

  val primaryCards = remember(snapshot, selectedVideoTrack, selectedAudioTrack, audioLayoutLabel) {
    listOf(
      MetricCardSpec(
        testTag = "diag_resolution_card",
        title = "Stream Resolution & FPS",
        value = snapshot.currentResolution,
        detail = selectedVideoTrack?.let { "Track: ${it.resolutionLabel} (${tracks.videoTracks.size} renditions)" }
          ?: "Active video surface output",
        secondaryDetail = "ABR switches: ${snapshot.abrSwitchCount}",
        accent = SignalCyan,
        icon = Icons.Filled.AspectRatio
      ),
      MetricCardSpec(
        testTag = "diag_bitrate_card",
        title = "Real-Time Bitrate",
        value = snapshot.currentBitrate,
        detail = "Video: ${snapshot.videoBitrateBps / 1000} kbps • Audio: ${snapshot.audioBitrateBps / 1000} kbps",
        secondaryDetail = "Est. Bandwidth: ${snapshot.estimatedBandwidthLabel}",
        accent = SignalCyan,
        icon = Icons.Filled.Speed
      ),
      MetricCardSpec(
        testTag = "diag_dropped_frames_card",
        title = "Dropped Frames",
        value = "${snapshot.droppedFrames}",
        detail = dropHealthStatus,
        secondaryDetail = "State: ${snapshot.playbackState.label}",
        accent = dropHealthAccent,
        icon = Icons.Filled.WarningAmber
      ),
      MetricCardSpec(
        testTag = "diag_codec_card",
        title = "Video & Audio Codecs",
        value = snapshot.currentVideoCodec,
        detail = "Audio: ${snapshot.currentAudioCodec}",
        secondaryDetail = audioLayoutLabel,
        accent = EmeraldTelemetry,
        icon = Icons.Filled.Memory
      )
    )
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = if (isWideScreen) 24.dp else 16.dp, vertical = 16.dp)
      .testTag("playback_diagnostics_screen"),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Header Banner
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = DeckSurface,
      border = BorderStroke(1.dp, DeckBorder),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Playback Diagnostics", style = MaterialTheme.typography.headlineMedium)
          Spacer(Modifier.height(2.dp))
          Text(
            text = activeChannel?.let { "${it.name} • ${snapshot.streamingProtocol.displayName}" }
              ?: "Idle • Start a channel to inspect live Media3 telemetry",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          if (snapshot.isLiveStream) {
            SignalBadge(
              text = if (snapshot.isLowLatencyLive) "LL-LIVE -${snapshot.liveOffsetMs / 1000}s"
              else "LIVE -${snapshot.liveOffsetMs / 1000}s",
              color = BroadcastAmber
            )
          }
          SignalBadge(
            text = snapshot.playbackState.label.uppercase(Locale.ROOT),
            color = when (snapshot.playbackState) {
              PlayerPlaybackState.READY -> EmeraldTelemetry
              PlayerPlaybackState.ERROR -> CrimsonAlert
              PlayerPlaybackState.BUFFERING, PlayerPlaybackState.RECONNECTING -> BroadcastAmber
              else -> SignalCyan
            }
          )
        }
      }
    }

    // Main Scrollable Telemetry + Logs
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .testTag("diagnostics_list"),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // 4 Primary Telemetry Metrics (Resolution, Bitrate, Dropped Frames, Codecs)
      item {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = if (isWideScreen) 240.dp else 165.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          userScrollEnabled = false,
          modifier = Modifier
            .fillMaxWidth()
            .height(if (isWideScreen) 172.dp else 330.dp)
            .testTag("diagnostics_grid")
        ) {
          items(primaryCards, key = { it.testTag }) { card ->
            TvFocusableCard(
              onClick = {},
              modifier = Modifier.testTag(card.testTag)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = card.icon,
                  contentDescription = null,
                  tint = card.accent,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = card.title,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Spacer(Modifier.height(6.dp))
              Text(
                text = card.value,
                style = MaterialTheme.typography.titleMedium,
                color = card.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text = card.detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = card.secondaryDetail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }

      // Live Bitrate & Bandwidth Sparkline Chart
      item {
        RealTimeBitrateChartCard(
          bitrateKbps = snapshot.bitrateHistoryKbps,
          bandwidthKbps = snapshot.bandwidthHistoryKbps,
          currentBitrate = snapshot.currentBitrate,
          estimatedBandwidth = snapshot.estimatedBandwidthLabel
        )
      }

      // Pipeline Breakdown: Buffer, DRM & Network
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = DeckSurface,
          border = BorderStroke(1.dp, DeckBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                Text("Buffer, DRM & Transport Matrix", style = MaterialTheme.typography.titleMedium)
              }
              Text(
                text = "Ahead: ${String.format(Locale.US, "%.1f", snapshot.bufferDurationMs / 1000f)}s",
                style = MaterialTheme.typography.labelMedium,
                color = if (snapshot.bufferDurationMs >= 2_000L) EmeraldTelemetry else BroadcastAmber
              )
            }

            val bufferProgress = (snapshot.bufferDurationMs / 30_000f).coerceIn(0f, 1f)
            LinearProgressIndicator(
              progress = { bufferProgress },
              color = if (snapshot.bufferDurationMs >= 2_000L) EmeraldTelemetry else BroadcastAmber,
              trackColor = ElevatedDeck,
              modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
            )

            HorizontalDivider(color = DeckBorder)

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("DRM Pipeline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                  text = "${snapshot.drmSchemeName} (${snapshot.drmSecurityLevel})",
                  style = MaterialTheme.typography.bodyMedium,
                  color = when (snapshot.drmStatus) {
                    DrmSessionState.LICENSE_READY -> EmeraldTelemetry
                    DrmSessionState.ERROR -> CrimsonAlert
                    DrmSessionState.CLEAR -> SignalCyan
                    else -> BroadcastAmber
                  }
                )
                snapshot.drmErrorDetail?.let {
                  Text(it, style = MaterialTheme.typography.labelSmall, color = CrimsonAlert)
                }
              }
              Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("Network Link", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                  text = "${snapshot.networkStatus.transport.label} • ${if (snapshot.networkStatus.isConnected) "Online" else "Offline"}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (snapshot.networkStatus.isConnected) EmeraldTelemetry else CrimsonAlert
                )
                Text(
                  text = "Reconnects: ${snapshot.networkStatus.reconnectAttempts}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        }
      }

      // Logs Section Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Engine Telemetry & Protocol Logs (${logs.size})", style = MaterialTheme.typography.titleMedium)
          OutlinedButton(
            onClick = onClearLogs,
            modifier = Modifier
              .defaultMinSize(minHeight = 48.dp)
              .testTag("clear_diagnostics_logs_button")
          ) {
            Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Clear Logs")
          }
        }
      }

      if (logs.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = ElevatedDeck,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "No telemetry events logged yet.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp)
            )
          }
        }
      } else {
        items(logs.asReversed()) { entry ->
          val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
          val color = when (entry.level) {
            LogLevel.ERROR -> CrimsonAlert
            LogLevel.WARN -> BroadcastAmber
            LogLevel.INFO -> SignalCyan
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = ElevatedDeck,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = timeFmt.format(Date(entry.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              SignalBadge(text = entry.tag, color = color)
              Text(
                text = entry.message,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RealTimeBitrateChartCard(
  bitrateKbps: List<Int>,
  bandwidthKbps: List<Int>,
  currentBitrate: String,
  estimatedBandwidth: String
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = DeckSurface,
    border = BorderStroke(1.dp, DeckBorder),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("bitrate_telemetry_chart")
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Real-Time Bitrate vs Bandwidth", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          SignalBadge(text = "Stream: $currentBitrate", color = SignalCyan)
          SignalBadge(text = "BW: $estimatedBandwidth", color = EmeraldTelemetry)
        }
      }

      if (bitrateKbps.size < 2 && bandwidthKbps.size < 2) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(84.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "Collecting real-time bitrate & bandwidth samples...",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      } else {
        val peakKbps = maxOf(
          bitrateKbps.maxOrNull() ?: 1000,
          bandwidthKbps.maxOrNull() ?: 1000,
          1000
        ).toFloat()

        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
        ) {
          val gridColor = DeckBorder.copy(alpha = 0.6f)
          for (i in 1..3) {
            val y = size.height * (i / 4f)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
          }

          fun buildLinePath(series: List<Int>): Path? {
            if (series.size < 2) return null
            val path = Path()
            val stepX = size.width / (series.size - 1).coerceAtLeast(1)
            series.forEachIndexed { idx, value ->
              val x = idx * stepX
              val normalized = (value.toFloat() / peakKbps).coerceIn(0f, 1f)
              val y = size.height - (normalized * (size.height - 8f)) - 4f
              if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            return path
          }

          buildLinePath(bandwidthKbps)?.let { bwPath ->
            drawPath(
              path = bwPath,
              color = EmeraldTelemetry.copy(alpha = 0.85f),
              style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
          }
          buildLinePath(bitrateKbps)?.let { brPath ->
            drawPath(
              path = brPath,
              color = SignalCyan,
              style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
          }
        }
      }
    }
  }
}

@Composable
fun PlaybackDiagnosticsOverlayHud(
  snapshot: DiagnosticsSnapshot,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  onOpenFullDiagnostics: (() -> Unit)? = null
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = BroadcastObsidian.copy(alpha = 0.88f),
    border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f)),
    modifier = modifier.testTag("player_diagnostics_hud")
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "LIVE TELEMETRY",
          style = MaterialTheme.typography.labelMedium,
          color = SignalCyan
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (onOpenFullDiagnostics != null) {
            OutlinedButton(
              onClick = onOpenFullDiagnostics,
              modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
              Text("Full", style = MaterialTheme.typography.labelSmall)
            }
          }
          OutlinedButton(
            onClick = onClose,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
          ) {
            Text("Hide", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
      Text(
        text = "Resolution: ${snapshot.currentResolution}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
      Text(
        text = "Bitrate: ${snapshot.currentBitrate} (BW ${snapshot.estimatedBandwidthLabel})",
        style = MaterialTheme.typography.labelMedium,
        color = SignalCyan
      )
      Text(
        text = "Video Codec: ${snapshot.currentVideoCodec}",
        style = MaterialTheme.typography.labelSmall,
        color = EmeraldTelemetry,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = "Audio Codec: ${snapshot.currentAudioCodec}",
        style = MaterialTheme.typography.labelSmall,
        color = EmeraldTelemetry,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = "Dropped Frames: ${snapshot.droppedFrames} • Buf ${snapshot.bufferDurationMs / 1000}s",
        style = MaterialTheme.typography.labelMedium,
        color = if (snapshot.droppedFrames > 25L) BroadcastAmber else MaterialTheme.colorScheme.onSurface
      )
    }
  }
}
