package com.example.calone.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.calone.data.repository.ChannelSorter
import com.example.calone.model.ChannelSortMode
import com.example.calone.model.IptvChannel
import com.example.calone.model.VideoScaleMode
import com.example.calone.ui.screens.ChannelsScreen
import com.example.calone.ui.screens.DiagnosticsScreen
import com.example.calone.ui.screens.PlayerScreen
import com.example.calone.ui.screens.SettingsScreen
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.SignalCyan

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

@Composable
fun CaloneApp(
  viewModel: CaloneViewModel = viewModel()
) {
  val destination by viewModel.selectedDestination.collectAsStateWithLifecycle()
  val channels by viewModel.channels.collectAsStateWithLifecycle()
  val activeChannel by viewModel.activeChannel.collectAsStateWithLifecycle()
  val selectedGroup by viewModel.selectedGroup.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val exoPlayer by viewModel.exoPlayer.collectAsStateWithLifecycle()
  val tracks by viewModel.tracksSnapshot.collectAsStateWithLifecycle()
  val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
  val logs by viewModel.logs.collectAsStateWithLifecycle()
  val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
  val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
  val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
  val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
  val videoScaleMode by viewModel.videoScaleMode.collectAsStateWithLifecycle()
  val channelSortMode by viewModel.channelSortMode.collectAsStateWithLifecycle()

  val siblingSources = remember(activeChannel, channels) {
    if (activeChannel == null) emptyList()
    else ChannelSorter.findSiblingSources(activeChannel!!, channels)
  }

  val isPlayerFullscreen = destination == AppDestination.PLAYER && isFullscreen

  val context = LocalContext.current
  val view = LocalView.current
  DisposableEffect(isPlayerFullscreen) {
    val activity = context.findActivity()
    val window = activity?.window
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, view)
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (isPlayerFullscreen) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
    onDispose {
      if (isPlayerFullscreen && activity != null && window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.show(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
  }

  BackHandler(enabled = isPlayerFullscreen || destination != AppDestination.CHANNELS) {
    if (isPlayerFullscreen) {
      viewModel.setFullscreen(false)
    } else {
      viewModel.navigateTo(AppDestination.CHANNELS)
    }
  }

  val navItems = listOf(
    Triple(AppDestination.CHANNELS, "Channels", Icons.Filled.LiveTv to Icons.Outlined.LiveTv),
    Triple(AppDestination.PLAYER, "Player", Icons.Filled.PlayCircle to Icons.Outlined.PlayCircle),
    Triple(AppDestination.SETTINGS, "Settings", Icons.Filled.Settings to Icons.Outlined.Settings),
    Triple(AppDestination.DIAGNOSTICS, "Diagnostics", Icons.Filled.MonitorHeart to Icons.Outlined.MonitorHeart)
  )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWideScreen = maxWidth >= 700.dp

    if (isPlayerFullscreen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(BroadcastObsidian)
      ) {
        CaloneScreenContent(
          destination = destination,
          isWideScreen = true,
          isFullscreen = true,
          videoScaleMode = videoScaleMode,
          channelSortMode = channelSortMode,
          siblingSources = siblingSources,
          viewModel = viewModel,
          channels = channels,
          activeChannel = activeChannel,
          selectedGroup = selectedGroup,
          searchQuery = searchQuery,
          settings = settings,
          exoPlayer = exoPlayer,
          tracks = tracks,
          diagnostics = diagnostics,
          logs = logs,
          isPlaying = isPlaying,
          statusBanner = statusBanner,
          isImporting = isImporting
        )
      }
    } else if (isWideScreen) {
      Scaffold(
        containerColor = BroadcastObsidian,
        contentWindowInsets = WindowInsets.safeDrawing
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        ) {
          NavigationRail(
            containerColor = DeckSurface,
            header = {
              Text(
                text = "CALONE",
                style = MaterialTheme.typography.labelLarge,
                color = SignalCyan,
                modifier = Modifier.padding(vertical = 12.dp)
              )
            }
          ) {
            navItems.forEach { (dest, label, icons) ->
              val selected = destination == dest
              NavigationRailItem(
                selected = selected,
                onClick = { viewModel.navigateTo(dest) },
                icon = {
                  Icon(
                    imageVector = if (selected) icons.first else icons.second,
                    contentDescription = label
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("nav_${dest.route}")
              )
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            CaloneScreenContent(
              destination = destination,
              isWideScreen = true,
              isFullscreen = false,
              videoScaleMode = videoScaleMode,
              channelSortMode = channelSortMode,
              siblingSources = siblingSources,
              viewModel = viewModel,
              channels = channels,
              activeChannel = activeChannel,
              selectedGroup = selectedGroup,
              searchQuery = searchQuery,
              settings = settings,
              exoPlayer = exoPlayer,
              tracks = tracks,
              diagnostics = diagnostics,
              logs = logs,
              isPlaying = isPlaying,
              statusBanner = statusBanner,
              isImporting = isImporting
            )
          }
        }
      }
    } else {
      Scaffold(
        containerColor = BroadcastObsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          NavigationBar(
            containerColor = DeckSurface,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
          ) {
            navItems.forEach { (dest, label, icons) ->
              val selected = destination == dest
              NavigationBarItem(
                selected = selected,
                onClick = { viewModel.navigateTo(dest) },
                icon = {
                  Icon(
                    imageVector = if (selected) icons.first else icons.second,
                    contentDescription = label
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("nav_${dest.route}")
              )
            }
          }
        }
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        ) {
          CaloneScreenContent(
            destination = destination,
            isWideScreen = false,
            isFullscreen = false,
            videoScaleMode = videoScaleMode,
            channelSortMode = channelSortMode,
            siblingSources = siblingSources,
            viewModel = viewModel,
            channels = channels,
            activeChannel = activeChannel,
            selectedGroup = selectedGroup,
            searchQuery = searchQuery,
            settings = settings,
            exoPlayer = exoPlayer,
            tracks = tracks,
            diagnostics = diagnostics,
            logs = logs,
            isPlaying = isPlaying,
            statusBanner = statusBanner,
            isImporting = isImporting
          )
        }
      }
    }
  }
}

@Composable
private fun CaloneScreenContent(
  destination: AppDestination,
  isWideScreen: Boolean,
  isFullscreen: Boolean,
  videoScaleMode: VideoScaleMode,
  channelSortMode: ChannelSortMode,
  siblingSources: List<IptvChannel>,
  viewModel: CaloneViewModel,
  channels: List<IptvChannel>,
  activeChannel: IptvChannel?,
  selectedGroup: String,
  searchQuery: String,
  settings: com.example.calone.model.PlaybackSettings,
  exoPlayer: androidx.media3.exoplayer.ExoPlayer?,
  tracks: com.example.calone.model.TracksSnapshot,
  diagnostics: com.example.calone.model.DiagnosticsSnapshot,
  logs: List<com.example.calone.model.LogEntry>,
  isPlaying: Boolean,
  statusBanner: String?,
  isImporting: Boolean
) {
  when (destination) {
    AppDestination.PLAYER -> PlayerScreen(
      exoPlayer = exoPlayer,
      activeChannel = activeChannel,
      siblingSources = siblingSources,
      diagnostics = diagnostics,
      tracks = tracks,
      settings = settings,
      isPlaying = isPlaying,
      isFullscreen = isFullscreen,
      isWideScreen = isWideScreen,
      videoScaleMode = videoScaleMode,
      onToggleFullscreen = viewModel::toggleFullscreen,
      onSetFullscreen = viewModel::setFullscreen,
      onCycleVideoScale = viewModel::cycleVideoScaleMode,
      onTogglePlayPause = viewModel::togglePlayPause,
      onZapChannel = viewModel::zapChannel,
      onSwitchSource = { ch -> viewModel.playChannel(ch, openPlayerScreen = false) },
      onToggleFavorite = { activeChannel?.let { viewModel.toggleFavorite(it.id) } },
      onSeekToLiveEdge = viewModel::seekToLiveEdge,
      onRetry = viewModel::retryCurrentChannel,
      onOpenChannels = { viewModel.navigateTo(AppDestination.CHANNELS) },
      onOpenSettings = { viewModel.navigateTo(AppDestination.SETTINGS) },
      onOpenDiagnostics = { viewModel.navigateTo(AppDestination.DIAGNOSTICS) },
      onSelectVideoAuto = viewModel::selectVideoTrackAuto,
      onSelectVideoManual = viewModel::selectVideoTrackManual,
      onSelectAudioAuto = viewModel::selectAudioTrackAuto,
      onSelectAudioManual = viewModel::selectAudioTrackManual,
      onSelectSubtitleMode = viewModel::selectSubtitleMode
    )

    AppDestination.CHANNELS -> ChannelsScreen(
      channels = channels,
      activeChannel = activeChannel,
      selectedGroup = selectedGroup,
      searchQuery = searchQuery,
      sortMode = channelSortMode,
      isImporting = isImporting,
      statusBanner = statusBanner,
      isWideScreen = isWideScreen,
      onSelectGroup = viewModel::selectGroup,
      onSearchQueryChange = viewModel::updateSearchQuery,
      onSelectSortMode = viewModel::setChannelSortMode,
      onToggleFavorite = viewModel::toggleFavorite,
      onMoveChannel = viewModel::moveChannel,
      onPlayChannel = { ch -> viewModel.playChannel(ch, openPlayerScreen = true) },
      onSaveChannel = viewModel::saveChannel,
      onDeleteChannel = viewModel::deleteChannel,
      onImportM3uUrl = viewModel::importM3uUrl,
      onImportM3uRaw = viewModel::importM3uRaw,
      onSyncDhanyTv = viewModel::syncDhanyTv,
      onDetectProtocol = viewModel::detectProtocolPreview,
      onDismissStatus = viewModel::clearStatusBanner
    )

    AppDestination.SETTINGS -> SettingsScreen(
      settings = settings,
      tracks = tracks,
      estimateBufferRamMb = viewModel::estimateBufferRamMb,
      validateDrm = viewModel::validateDrm,
      onUpdateSettings = viewModel::updateSettings,
      onApplyBufferPreset = viewModel::applyBufferPreset,
      onUpdateBufferConfig = viewModel::updateBufferConfig,
      onSelectVideoAuto = viewModel::selectVideoTrackAuto,
      onSelectVideoManual = viewModel::selectVideoTrackManual,
      onSelectAudioAuto = viewModel::selectAudioTrackAuto,
      onSelectAudioManual = viewModel::selectAudioTrackManual,
      onSelectSubtitleMode = viewModel::selectSubtitleMode,
      onUpdateDefaultDrm = viewModel::updateDefaultDrm
    )

    AppDestination.DIAGNOSTICS -> DiagnosticsScreen(
      snapshot = diagnostics,
      activeChannel = activeChannel,
      logs = logs,
      isWideScreen = isWideScreen,
      onClearLogs = viewModel::clearLogs,
      tracks = tracks
    )
  }
}
