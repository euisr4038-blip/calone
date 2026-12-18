package com.example.calone.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.calone.model.DiagnosticsSnapshot
import com.example.calone.model.IptvChannel
import com.example.calone.model.LogEntry
import com.example.calone.model.TracksSnapshot

@Composable
fun DiagnosticsScreen(
  snapshot: DiagnosticsSnapshot,
  activeChannel: IptvChannel?,
  logs: List<LogEntry>,
  isWideScreen: Boolean,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier,
  tracks: TracksSnapshot = TracksSnapshot()
) {
  PlaybackDiagnostics(
    snapshot = snapshot,
    activeChannel = activeChannel,
    tracks = tracks,
    logs = logs,
    isWideScreen = isWideScreen,
    onClearLogs = onClearLogs,
    modifier = modifier
  )
}
