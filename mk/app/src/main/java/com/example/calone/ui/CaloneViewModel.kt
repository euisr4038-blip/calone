package com.example.calone.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import android.content.Context
import com.example.calone.data.local.CaloneDatabase
import com.example.calone.data.local.PlaylistEntity
import com.example.calone.data.repository.ChannelRepository
import com.example.calone.data.repository.ChannelSorter
import com.example.calone.data.repository.SettingsRepository
import com.example.calone.model.BufferConfig
import com.example.calone.model.BufferPreset
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.ChannelSortMode
import com.example.calone.model.DiagnosticsSnapshot
import com.example.calone.model.IptvChannel
import com.example.calone.model.LogEntry
import com.example.calone.model.PlaybackSettings
import com.example.calone.model.StreamProtocol
import com.example.calone.model.SubtitleSelectionMode
import com.example.calone.model.TrackInfoItem
import com.example.calone.model.TracksSnapshot
import com.example.calone.model.VideoScaleMode
import com.example.calone.player.engine.PlayerEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppDestination(val route: String) {
  PLAYER("player"),
  CHANNELS("channels"),
  SETTINGS("settings"),
  DIAGNOSTICS("diagnostics")
}

class CaloneViewModel(application: Application) : AndroidViewModel(application) {

  private val db = CaloneDatabase.getInstance(application)
  private val settingsRepository = SettingsRepository(application)
  private val channelRepository = ChannelRepository(db.channelDao(), db.playlistDao(), database = db)
  val playerEngine = PlayerEngine(application)

  val channels: StateFlow<List<IptvChannel>> = channelRepository.channelsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val playlists: StateFlow<List<PlaylistEntity>> = channelRepository.playlistsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val settings: StateFlow<PlaybackSettings> = settingsRepository.settingsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlaybackSettings())

  val exoPlayer: StateFlow<ExoPlayer?> = playerEngine.exoPlayerFlow
  val activeChannel: StateFlow<IptvChannel?> = playerEngine.activeChannel
  val tracksSnapshot: StateFlow<TracksSnapshot> = playerEngine.tracksSnapshot
  val diagnostics: StateFlow<DiagnosticsSnapshot> = playerEngine.diagnostics.snapshot
  val logs: StateFlow<List<LogEntry>> = playerEngine.diagnostics.logs
  val isPlaying: StateFlow<Boolean> = playerEngine.isPlaying

  private val _selectedDestination = MutableStateFlow(AppDestination.CHANNELS)
  val selectedDestination: StateFlow<AppDestination> = _selectedDestination.asStateFlow()

  private val _selectedGroup = MutableStateFlow("All")
  val selectedGroup: StateFlow<String> = _selectedGroup.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _statusBanner = MutableStateFlow<String?>(null)
  val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

  private val _isImporting = MutableStateFlow(false)
  val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

  private val _isFullscreen = MutableStateFlow(false)
  val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

  private val _videoScaleMode = MutableStateFlow(VideoScaleMode.FIT)
  val videoScaleMode: StateFlow<VideoScaleMode> = _videoScaleMode.asStateFlow()

  private val sortPrefs = application.getSharedPreferences("calone_ui_prefs", Context.MODE_PRIVATE)
  private val _channelSortMode = MutableStateFlow(
    runCatching {
      ChannelSortMode.valueOf(sortPrefs.getString("channel_sort_mode", ChannelSortMode.PLAYLIST_ORDER.name).orEmpty())
    }.getOrDefault(ChannelSortMode.PLAYLIST_ORDER)
  )
  val channelSortMode: StateFlow<ChannelSortMode> = _channelSortMode.asStateFlow()

  init {
    viewModelScope.launch {
      _isImporting.value = true
      try {
        channelRepository.ensureSeedStreams(getApplication())
      } finally {
        _isImporting.value = false
      }
      val initialSettings = settingsRepository.settingsFlow.first()
      playerEngine.getOrCreatePlayer(initialSettings)
      launch {
        channelRepository.syncDhanyTvIfNeeded(forceRefresh = false)
          .onSuccess { count ->
            if (count > 0) {
              _statusBanner.value = "Synced $count channels from bit.ly/dhanytv"
            }
          }
          .onFailure { err ->
            playerEngine.diagnostics.log(
              "Playlist",
              "Auto-sync bit.ly/dhanytv skipped: ${err.localizedMessage ?: "offline"}",
              com.example.calone.model.LogLevel.WARN
            )
          }
      }
    }
  }

  fun reloadBundledPlaylists() {
    viewModelScope.launch {
      _isImporting.value = true
      try {
        channelRepository.ensureSeedStreams(getApplication())
      } finally {
        _isImporting.value = false
      }
    }
  }

  fun navigateTo(destination: AppDestination) {
    if (destination != AppDestination.PLAYER && _isFullscreen.value) {
      _isFullscreen.value = false
    }
    _selectedDestination.value = destination
  }

  fun setFullscreen(fullscreen: Boolean) {
    _isFullscreen.value = fullscreen
  }

  fun toggleFullscreen() {
    _isFullscreen.value = !_isFullscreen.value
  }

  fun cycleVideoScaleMode() {
    val modes = VideoScaleMode.entries
    val nextIdx = (modes.indexOf(_videoScaleMode.value) + 1) % modes.size
    _videoScaleMode.value = modes[nextIdx]
  }

  fun setVideoScaleMode(mode: VideoScaleMode) {
    _videoScaleMode.value = mode
  }

  fun setChannelSortMode(mode: ChannelSortMode) {
    _channelSortMode.value = mode
    sortPrefs.edit().putString("channel_sort_mode", mode.name).apply()
  }

  fun toggleFavorite(channelId: String) {
    viewModelScope.launch {
      val nextFav = channelRepository.toggleFavorite(channelId)
      val active = activeChannel.value
      if (active?.id == channelId) {
        playerEngine.updateActiveChannelMetadata(active.copy(isFavorite = nextFav))
      }
    }
  }

  fun moveChannel(channelId: String, delta: Int, visibleIds: List<String>) {
    if (_channelSortMode.value != ChannelSortMode.PLAYLIST_ORDER) {
      setChannelSortMode(ChannelSortMode.PLAYLIST_ORDER)
    }
    viewModelScope.launch {
      channelRepository.moveChannel(channelId, delta, visibleIds)
    }
  }

  fun selectGroup(group: String) {
    _selectedGroup.value = group
  }

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun clearStatusBanner() {
    _statusBanner.value = null
  }

  fun playChannel(channel: IptvChannel, openPlayerScreen: Boolean = true) {
    playerEngine.playChannel(channel, settings.value)
    if (openPlayerScreen) {
      _selectedDestination.value = AppDestination.PLAYER
    }
  }

  fun zapChannel(delta: Int) {
    val list = ChannelSorter.sortChannels(channels.value, _channelSortMode.value)
    if (list.isEmpty()) return
    val currentId = activeChannel.value?.id
    val currentIdx = list.indexOfFirst { it.id == currentId }
    val nextIdx = if (currentIdx < 0) 0 else (currentIdx + delta + list.size) % list.size
    playChannel(list[nextIdx], openPlayerScreen = false)
  }

  fun togglePlayPause() = playerEngine.togglePlayPause()

  fun seekToLiveEdge() = playerEngine.seekToLiveEdge()

  fun retryCurrentChannel() = playerEngine.retryCurrentChannel()

  fun updateSettings(transform: (PlaybackSettings) -> PlaybackSettings) {
    val updated = transform(settings.value)
    val validatedBuffer = playerEngine.bufferManager.validateAndClamp(
      updated.bufferConfig,
      playerEngine.bufferManager.isLowRamDevice(getApplication())
    )
    val finalSettings = updated.copy(bufferConfig = validatedBuffer)
    viewModelScope.launch {
      settingsRepository.saveSettings(finalSettings)
      playerEngine.applySettings(finalSettings)
    }
  }

  fun applyBufferPreset(preset: BufferPreset) {
    updateSettings { current ->
      val presetConfig = playerEngine.bufferManager.presetConfig(preset, current.bufferConfig)
      current.copy(bufferConfig = presetConfig)
    }
  }

  fun updateBufferConfig(transform: (BufferConfig) -> BufferConfig) {
    updateSettings { current ->
      val next = transform(current.bufferConfig).copy(preset = BufferPreset.CUSTOM)
      current.copy(bufferConfig = next)
    }
  }

  fun selectVideoTrackAuto() {
    updateSettings { it.copy(videoQualityAuto = true, selectedVideoTrackId = null) }
  }

  fun selectVideoTrackManual(track: TrackInfoItem) {
    updateSettings { it.copy(videoQualityAuto = false, selectedVideoTrackId = track.id) }
  }

  fun selectAudioTrackAuto() {
    updateSettings { it.copy(audioTrackAuto = true, selectedAudioTrackId = null) }
  }

  fun selectAudioTrackManual(track: TrackInfoItem) {
    updateSettings { it.copy(audioTrackAuto = false, selectedAudioTrackId = track.id) }
  }

  fun selectSubtitleMode(mode: SubtitleSelectionMode, track: TrackInfoItem? = null) {
    updateSettings {
      it.copy(
        subtitleMode = mode,
        selectedSubtitleTrackId = track?.id ?: it.selectedSubtitleTrackId
      )
    }
  }

  fun updateDefaultDrm(transform: (ChannelDrmConfig) -> ChannelDrmConfig) {
    updateSettings { current ->
      val nextDrm = transform(current.defaultDrmConfig)
      current.copy(defaultDrmConfig = nextDrm)
    }
  }

  fun saveChannel(channel: IptvChannel) {
    viewModelScope.launch {
      channelRepository.saveChannel(channel)
      _statusBanner.value = "Saved stream: ${channel.name}"
    }
  }

  fun deleteChannel(channelId: String) {
    viewModelScope.launch {
      channelRepository.deleteChannel(channelId)
      _statusBanner.value = "Channel removed"
    }
  }

  fun syncDhanyTv() {
    viewModelScope.launch {
      _isImporting.value = true
      val result = channelRepository.syncDhanyTvIfNeeded(forceRefresh = true)
      _isImporting.value = false
      result.onSuccess { count ->
        _statusBanner.value = "Synced $count channels from bit.ly/dhanytv"
      }.onFailure { err ->
        _statusBanner.value = "Sync bit.ly/dhanytv failed: ${err.localizedMessage ?: "Check connection"}"
      }
    }
  }

  fun importM3uUrl(name: String, url: String) {
    viewModelScope.launch {
      _isImporting.value = true
      val result = channelRepository.importM3uFromUrl(name, url)
      _isImporting.value = false
      result.onSuccess { count ->
        _statusBanner.value = "Imported $count channels from M3U playlist"
      }.onFailure { err ->
        _statusBanner.value = "Import failed: ${err.localizedMessage ?: "Check URL"}"
      }
    }
  }

  fun importM3uRaw(name: String, rawText: String) {
    viewModelScope.launch {
      _isImporting.value = true
      val result = channelRepository.importM3uRawText(name, rawText)
      _isImporting.value = false
      result.onSuccess { count ->
        _statusBanner.value = "Parsed and added $count channels"
      }.onFailure { err ->
        _statusBanner.value = "Parse failed: ${err.localizedMessage ?: "Invalid M3U format"}"
      }
    }
  }

  fun clearLogs() = playerEngine.diagnostics.clearLogs()

  fun estimateBufferRamMb(config: BufferConfig): Int {
    return playerEngine.bufferManager.estimateRamMb(config)
  }

  fun validateDrm(config: ChannelDrmConfig) = playerEngine.drmManager.validateDrmConfig(config)

  fun detectProtocolPreview(url: String): StreamProtocol {
    return playerEngine.streamResolver.detectProtocol(url)
  }

  override fun onCleared() {
    super.onCleared()
    playerEngine.release()
  }
}
