package com.example.calone.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.calone.data.repository.ChannelSorter
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.ChannelSortMode
import com.example.calone.model.DrmSchemeType
import com.example.calone.model.IptvChannel
import com.example.calone.model.StreamProtocol
import com.example.calone.ui.components.FocusableFilterChip
import com.example.calone.ui.components.SignalBadge
import com.example.calone.ui.components.TvFocusableCard
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.DeckBorder
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.ElevatedDeck
import com.example.ui.theme.EmeraldTelemetry
import com.example.ui.theme.SignalCyan
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChannelsScreen(
  channels: List<IptvChannel>,
  activeChannel: IptvChannel?,
  selectedGroup: String,
  searchQuery: String,
  sortMode: ChannelSortMode,
  isImporting: Boolean,
  statusBanner: String?,
  isWideScreen: Boolean,
  onSelectGroup: (String) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectSortMode: (ChannelSortMode) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onMoveChannel: (String, Int, List<String>) -> Unit,
  onPlayChannel: (IptvChannel) -> Unit,
  onSaveChannel: (IptvChannel) -> Unit,
  onDeleteChannel: (String) -> Unit,
  onImportM3uUrl: (String, String) -> Unit,
  onImportM3uRaw: (String, String) -> Unit,
  onSyncDhanyTv: () -> Unit,
  onDetectProtocol: (String) -> StreamProtocol,
  onDismissStatus: () -> Unit,
  modifier: Modifier = Modifier
) {
  var editingChannel by remember { mutableStateOf<IptvChannel?>(null) }
  var showNewChannelDialog by remember { mutableStateOf(false) }
  var showImportM3uDialog by remember { mutableStateOf(false) }
  var isReorderMode by remember { mutableStateOf(false) }

  val groups = remember(channels) {
    listOf("All", "Favorit") + channels.map { it.groupTitle }.distinct().sorted()
  }
  val filteredChannels = remember(channels, selectedGroup, searchQuery, sortMode) {
    val byGroup = when (selectedGroup) {
      "All" -> channels
      "Favorit" -> channels.filter { it.isFavorite }
      else -> channels.filter { it.groupTitle == selectedGroup }
    }
    val q = searchQuery.trim()
    val searched = if (q.isEmpty()) {
      byGroup
    } else {
      byGroup.filter {
        it.name.contains(q, ignoreCase = true) ||
          it.groupTitle.contains(q, ignoreCase = true) ||
          it.tvgId.contains(q, ignoreCase = true)
      }
    }
    ChannelSorter.sortChannels(searched, sortMode)
  }
  val visibleIds = remember(filteredChannels) { filteredChannels.map { it.id } }

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = if (isWideScreen) 24.dp else 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Header Banner
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = DeckSurface,
      border = BorderStroke(1.dp, DeckBorder),
      modifier = Modifier.fillMaxWidth()
    ) {
      Box(modifier = Modifier.fillMaxWidth()) {
        Image(
          painter = painterResource(id = R.drawable.img_tv_banner),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          alpha = 0.25f,
          modifier = Modifier.matchParentSize()
        )
        val headerActions: @Composable () -> Unit = {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = onSyncDhanyTv,
              enabled = !isImporting,
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("sync_dhanytv_button")
            ) {
              Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("bit.ly/dhanytv")
            }
            OutlinedButton(
              onClick = { showImportM3uDialog = true },
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("import_m3u_button")
            ) {
              Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Import M3U")
            }
            Button(
              onClick = { showNewChannelDialog = true },
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("add_stream_button")
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Add Stream")
            }
          }
        }

        if (isWideScreen) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text("CALONE Channel Deck", style = MaterialTheme.typography.headlineMedium)
              Text(
                "${channels.size} streams ready • DASH, HLS, Live & Widevine Modular",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            headerActions()
          }
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Text("CALONE Channel Deck", style = MaterialTheme.typography.titleLarge)
              Text(
                "${channels.size} streams ready • DASH, HLS & DRM",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            headerActions()
          }
        }
      }
    }

    if (statusBanner != null) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = SignalCyan.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, SignalCyan),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(statusBanner, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
          TextButton(onClick = onDismissStatus) { Text("OK") }
        }
      }
    }

    if (isImporting) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("Fetching & parsing M3U/M3U8 playlist...", style = MaterialTheme.typography.bodyMedium)
      }
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChange,
      placeholder = { Text("Search ${channels.size} channels (RCTI, SCTV, CNN, TVRI, Sport...)") },
      leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(onClick = { onSearchQueryChange("") }) {
            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("channel_search_input")
    )

    // Group Filter Chips
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(groups) { grp ->
        FocusableFilterChip(
          label = grp,
          selected = grp == selectedGroup,
          onClick = { onSelectGroup(grp) }
        )
      }
    }

    // Non-destructive Sort & Reorder Bar (preserves channel name, favorite, and tvg-id)
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      items(ChannelSortMode.entries) { mode ->
        FocusableFilterChip(
          label = mode.label,
          selected = sortMode == mode,
          onClick = { onSelectSortMode(mode) }
        )
      }
      item {
        FocusableFilterChip(
          label = if (isReorderMode) "Selesai Urut" else "Geser Urutan",
          selected = isReorderMode,
          onClick = { isReorderMode = !isReorderMode }
        )
      }
    }

    // Channel Grid / List
    if (filteredChannels.isEmpty() && !isImporting) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = DeckSurface,
        border = BorderStroke(1.dp, DeckBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = if (channels.isEmpty()) "No IPTV channels loaded yet" else "No channels match \"$searchQuery\"",
            style = MaterialTheme.typography.titleMedium
          )
          Text(
            text = if (channels.isEmpty()) {
              "Tap Reload / bit.ly/dhanytv or Import M3U to load the Televizo & Indonesia IPTV channel lists."
            } else {
              "Clear search or switch category filter to view all ${channels.size} channels."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (channels.isEmpty()) {
              Button(
                onClick = onSyncDhanyTv,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              ) {
                Text("Sync bit.ly/dhanytv")
              }
            } else {
              OutlinedButton(
                onClick = {
                  onSelectGroup("All")
                  onSearchQueryChange("")
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              ) {
                Text("Show All Channels")
              }
            }
          }
        }
      }
    }

    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = if (isWideScreen) 310.dp else 280.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
    ) {
      items(filteredChannels, key = { it.id }) { channel ->
        val isActive = channel.id == activeChannel?.id
        val protocol = if (channel.protocolOverride != StreamProtocol.AUTO) {
          channel.protocolOverride
        } else {
          onDetectProtocol(channel.streamUrl)
        }

        TvFocusableCard(
          selected = isActive,
          onClick = { onPlayChannel(channel) },
          modifier = Modifier.testTag("channel_card_${channel.id}")
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Box(
              modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ElevatedDeck),
              contentAlignment = Alignment.Center
            ) {
              if (channel.logoUrl.isNotBlank()) {
                AsyncImage(
                  model = channel.logoUrl,
                  contentDescription = "${channel.name} logo",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              } else {
                Icon(
                  Icons.Filled.PlayArrow,
                  contentDescription = null,
                  tint = if (isActive) SignalCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = channel.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = if (channel.tvgId.isNotBlank()) {
                  "${channel.groupTitle} • EPG: ${channel.tvgId}"
                } else {
                  channel.groupTitle
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }

            IconButton(
              onClick = { onToggleFavorite(channel.id) },
              modifier = Modifier.testTag("favorite_channel_${channel.id}")
            ) {
              Icon(
                imageVector = if (channel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (channel.isFavorite) "Hapus dari Favorit" else "Tandai Favorit",
                tint = if (channel.isFavorite) BroadcastAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
              )
            }
          }

          Spacer(Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.weight(1f)
            ) {
              SignalBadge(text = protocol.displayName, color = SignalCyan)
              if (channel.isLive) {
                SignalBadge(text = "LIVE", color = BroadcastAmber)
              }
              if (channel.drmConfig.isEnabled) {
                SignalBadge(text = "DRM", color = EmeraldTelemetry)
              }
            }

            Row {
              if (isReorderMode) {
                IconButton(
                  onClick = { onMoveChannel(channel.id, -1, visibleIds) },
                  modifier = Modifier.testTag("move_up_${channel.id}")
                ) {
                  Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Geser Naik", modifier = Modifier.size(20.dp))
                }
                IconButton(
                  onClick = { onMoveChannel(channel.id, 1, visibleIds) },
                  modifier = Modifier.testTag("move_down_${channel.id}")
                ) {
                  Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Geser Turun", modifier = Modifier.size(20.dp))
                }
              }
              IconButton(
                onClick = { editingChannel = channel },
                modifier = Modifier.testTag("edit_channel_${channel.id}")
              ) {
                Icon(Icons.Filled.Edit, contentDescription = "Configure Channel & DRM", modifier = Modifier.size(18.dp))
              }
              IconButton(
                onClick = { onDeleteChannel(channel.id) },
                modifier = Modifier.testTag("delete_channel_${channel.id}")
              ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete Channel", modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }
  }

  if (showNewChannelDialog || editingChannel != null) {
    ChannelEditorDialog(
      initial = editingChannel,
      onDismiss = {
        showNewChannelDialog = false
        editingChannel = null
      },
      onSave = { updated ->
        onSaveChannel(updated)
        showNewChannelDialog = false
        editingChannel = null
      }
    )
  }

  if (showImportM3uDialog) {
    ImportM3uDialog(
      onDismiss = { showImportM3uDialog = false },
      onImportUrl = { name, url ->
        onImportM3uUrl(name, url)
        showImportM3uDialog = false
      },
      onImportRaw = { name, raw ->
        onImportM3uRaw(name, raw)
        showImportM3uDialog = false
      }
    )
  }
}

@Composable
private fun ChannelEditorDialog(
  initial: IptvChannel?,
  onDismiss: () -> Unit,
  onSave: (IptvChannel) -> Unit
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var tvgId by remember { mutableStateOf(initial?.tvgId.orEmpty()) }
  var streamUrl by remember { mutableStateOf(initial?.streamUrl.orEmpty()) }
  var group by remember { mutableStateOf(initial?.groupTitle ?: "Custom") }
  var isLive by remember { mutableStateOf(initial?.isLive ?: true) }
  var protocol by remember { mutableStateOf(initial?.protocolOverride ?: StreamProtocol.AUTO) }

  var drmScheme by remember { mutableStateOf(initial?.drmConfig?.scheme ?: DrmSchemeType.NONE) }
  var licenseUrl by remember { mutableStateOf(initial?.drmConfig?.licenseUrl.orEmpty()) }
  var authHeader by remember { mutableStateOf(initial?.drmConfig?.authorizationHeader.orEmpty()) }
  var customHeadersText by remember {
    mutableStateOf(
      initial?.drmConfig?.customHeaders?.entries?.joinToString("\n") { "${it.key}: ${it.value}" }.orEmpty()
    )
  }
  var multiSession by remember { mutableStateOf(initial?.drmConfig?.multiSession ?: false) }
  var secureDecoder by remember { mutableStateOf(initial?.drmConfig?.requireSecureDecoder ?: false) }
  var timeoutMsText by remember { mutableStateOf((initial?.drmConfig?.licenseTimeoutMs ?: 15_000).toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DeckSurface,
    title = { Text(if (initial == null) "Add IPTV Stream & DRM" else "Edit Stream & DRM") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Channel Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = tvgId,
          onValueChange = { tvgId = it },
          label = { Text("EPG ID (tvg-id)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = streamUrl,
          onValueChange = { streamUrl = it },
          label = { Text("Stream URL (.mpd, .m3u8, .m3u)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = group,
          onValueChange = { group = it },
          label = { Text("Group / Category") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Live Broadcast Stream", style = MaterialTheme.typography.bodyLarge)
          Switch(checked = isLive, onCheckedChange = { isLive = it })
        }

        Text("Protocol Override", style = MaterialTheme.typography.labelLarge, color = SignalCyan)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          val protocols = listOf(
            StreamProtocol.AUTO,
            StreamProtocol.MPEG_DASH,
            StreamProtocol.DASH_LIVE,
            StreamProtocol.HLS,
            StreamProtocol.HLS_LIVE,
            StreamProtocol.LL_HLS
          )
          items(protocols) { p ->
            FocusableFilterChip(
              label = p.displayName,
              selected = protocol == p,
              onClick = { protocol = p }
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Filled.Lock, contentDescription = null, tint = EmeraldTelemetry, modifier = Modifier.size(16.dp))
          Text("Per-Channel DRM Configuration", style = MaterialTheme.typography.labelLarge, color = EmeraldTelemetry)
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(DrmSchemeType.entries) { scheme ->
            FocusableFilterChip(
              label = scheme.displayName,
              selected = drmScheme == scheme,
              onClick = { drmScheme = scheme }
            )
          }
        }

        if (drmScheme != DrmSchemeType.NONE) {
          OutlinedTextField(
            value = licenseUrl,
            onValueChange = { licenseUrl = it },
            label = { Text("License Server URL (HTTPS)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = authHeader,
            onValueChange = { authHeader = it },
            label = { Text("Authorization Header (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = customHeadersText,
            onValueChange = { customHeadersText = it },
            label = { Text("Custom Headers (Key: Value per line)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = timeoutMsText,
            onValueChange = { timeoutMsText = it.filter(Char::isDigit) },
            label = { Text("License Timeout (ms)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Multi-Session (Key Rotation)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = multiSession, onCheckedChange = { multiSession = it })
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Require Secure Decoder (L1)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = secureDecoder, onCheckedChange = { secureDecoder = it })
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = streamUrl.isNotBlank(),
        onClick = {
          val parsedHeaders = customHeadersText.lines()
            .mapNotNull { line ->
              val idx = line.indexOf(':')
              if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
            }
            .toMap()

          val updated = IptvChannel(
            id = initial?.id ?: UUID.randomUUID().toString(),
            name = name.ifBlank { "Custom Channel" },
            streamUrl = streamUrl.trim(),
            tvgId = tvgId.trim(),
            groupTitle = group.ifBlank { "Custom" },
            logoUrl = initial?.logoUrl.orEmpty(),
            mimeTypeHint = initial?.mimeTypeHint,
            protocolOverride = protocol,
            userAgent = initial?.userAgent ?: IptvChannel.DEFAULT_USER_AGENT,
            referrer = initial?.referrer.orEmpty(),
            isLive = isLive,
            isFavorite = initial?.isFavorite ?: false,
            sortOrder = initial?.sortOrder ?: 0,
            drmConfig = ChannelDrmConfig(
              scheme = drmScheme,
              licenseUrl = licenseUrl.trim(),
              authorizationHeader = authHeader.trim(),
              customHeaders = parsedHeaders,
              multiSession = multiSession,
              licenseTimeoutMs = (timeoutMsText.toIntOrNull() ?: 15_000).coerceIn(2_000, 60_000),
              requireSecureDecoder = secureDecoder
            ),
            playlistId = initial?.playlistId ?: 0L
          )
          onSave(updated)
        }
      ) {
        Text("Save Stream")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}

@Composable
private fun ImportM3uDialog(
  onDismiss: () -> Unit,
  onImportUrl: (String, String) -> Unit,
  onImportRaw: (String, String) -> Unit
) {
  var isUrlMode by remember { mutableStateOf(true) }
  var playlistName by remember { mutableStateOf("My IPTV Playlist") }
  var playlistUrl by remember { mutableStateOf("") }
  var rawM3uText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DeckSurface,
    title = { Text("Import M3U / M3U8 Playlist") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FocusableFilterChip(
            label = "From URL",
            selected = isUrlMode,
            onClick = { isUrlMode = true }
          )
          FocusableFilterChip(
            label = "Paste M3U Text",
            selected = !isUrlMode,
            onClick = { isUrlMode = false }
          )
        }
        OutlinedTextField(
          value = playlistName,
          onValueChange = { playlistName = it },
          label = { Text("Playlist Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        if (isUrlMode) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FocusableFilterChip(
              label = "Preset: bit.ly/dhanytv",
              selected = playlistUrl.trim().contains("bit.ly/dhanytv", ignoreCase = true),
              onClick = {
                playlistName = "DhanyTV (bit.ly/dhanytv)"
                playlistUrl = "https://bit.ly/dhanytv"
              }
            )
          }
          OutlinedTextField(
            value = playlistUrl,
            onValueChange = { playlistUrl = it },
            label = { Text("M3U / M3U8 URL (e.g. bit.ly/dhanytv)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        } else {
          OutlinedTextField(
            value = rawM3uText,
            onValueChange = { rawM3uText = it },
            label = { Text("Paste #EXTM3U playlist content") },
            minLines = 5,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    },
    confirmButton = {
      Button(
        enabled = if (isUrlMode) playlistUrl.isNotBlank() else rawM3uText.isNotBlank(),
        onClick = {
          if (isUrlMode) {
            onImportUrl(playlistName, playlistUrl)
          } else {
            onImportRaw(playlistName, rawM3uText)
          }
        }
      ) {
        Text("Import")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}
