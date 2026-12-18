package com.example.calone.data.repository

import com.example.calone.model.ChannelSortMode
import com.example.calone.model.IptvChannel
import java.util.Locale

/**
 * Non-destructive channel sorting and source-grouping utilities.
 *
 * Strictly preserves:
 * - [IptvChannel.name] (primary & backup source names remain intact so player favorites never break)
 * - [IptvChannel.tvgId] (EPG binding remains intact across every sort or reorder operation)
 * - [IptvChannel.isFavorite] and [IptvChannel.id]
 */
object ChannelSorter {

  private val REGEX_BACKUP_INDEX = Regex("""\((\d+)\)\s*$""")
  private val REGEX_TRAILING_PAREN = Regex("""\s*\([^)]*\)\s*$""")
  private val REGEX_TRAILING_BRACKET = Regex("""\s*\[[^\]]*\]\s*$""")
  private val REGEX_TVG_QUALITY_SUFFIX = Regex("""@(SD|HD|FHD|4K|UHD)$""", RegexOption.IGNORE_CASE)
  private val REGEX_MULTI_SPACE = Regex("""\s+""")

  fun sortChannels(
    channels: List<IptvChannel>,
    mode: ChannelSortMode
  ): List<IptvChannel> {
    if (channels.size <= 1) return channels
    return when (mode) {
      ChannelSortMode.PLAYLIST_ORDER -> channels
      ChannelSortMode.NAME_ASC -> {
        channels.sortedWith(
          compareBy<IptvChannel>(
            { normalizeBaseName(it.name) },
            { sourcePriorityRank(it) },
            { it.name.lowercase(Locale.ROOT) },
            { it.sortOrder }
          )
        )
      }
      ChannelSortMode.FAVORITES_FIRST -> {
        channels.sortedWith(
          compareBy<IptvChannel>(
            { if (it.isFavorite) 0 else 1 },
            { it.sortOrder },
            { it.name.lowercase(Locale.ROOT) }
          )
        )
      }
      ChannelSortMode.PRIMARY_AND_BACKUP -> sortPrimaryAndBackup(channels)
    }
  }

  /**
   * Groups streams that belong to the same channel (matching `tvg-id` first, or normalized base name)
   * and places the primary stream (e.g. `SCTV (Vidio)`) before backup streams (e.g. `SCTV (2)`),
   * without altering `name`, `tvgId`, or `isFavorite`.
   */
  private fun sortPrimaryAndBackup(channels: List<IptvChannel>): List<IptvChannel> {
    val firstGroupAppearance = LinkedHashMap<String, Int>(channels.size)
    val keyed = channels.mapIndexed { index, ch ->
      val key = groupingKey(ch)
      firstGroupAppearance.putIfAbsent(key, index)
      IndexedValue(index, ch)
    }
    return keyed
      .sortedWith(
        compareBy<IndexedValue<IptvChannel>>(
          { firstGroupAppearance[groupingKey(it.value)] ?: it.index },
          { sourcePriorityRank(it.value) },
          { it.value.sortOrder },
          { it.index }
        )
      )
      .map { it.value }
  }

  /**
   * Returns sibling streams sharing the same `tvg-id` (or normalized base name when `tvg-id` is empty),
   * ordered primary-first, so the player can switch between primary (`SCTV (Vidio)`) and backup (`SCTV (2)`).
   */
  fun findSiblingSources(
    channel: IptvChannel,
    allChannels: List<IptvChannel>
  ): List<IptvChannel> {
    val targetKey = groupingKey(channel)
    if (targetKey.isBlank()) return listOf(channel)
    val siblings = allChannels.filter { groupingKey(it) == targetKey }
    if (siblings.size <= 1) return siblings.ifEmpty { listOf(channel) }
    return siblings.sortedWith(
      compareBy<IptvChannel>(
        { sourcePriorityRank(it) },
        { it.sortOrder },
        { it.name.lowercase(Locale.ROOT) }
      )
    )
  }

  fun isBackupSource(channel: IptvChannel): Boolean = sourcePriorityRank(channel) > 0

  internal fun groupingKey(channel: IptvChannel): String {
    val rawTvgId = channel.tvgId.trim()
    if (rawTvgId.isNotEmpty()) {
      return "tvg:${rawTvgId.replace(REGEX_TVG_QUALITY_SUFFIX, "").lowercase(Locale.ROOT)}"
    }
    return "name:${normalizeBaseName(channel.name)}"
  }

  internal fun sourcePriorityRank(channel: IptvChannel): Int {
    val name = channel.name.trim()
    val urlLower = channel.streamUrl.lowercase(Locale.ROOT)
    val nameLower = name.lowercase(Locale.ROOT)

    val numberedMatch = REGEX_BACKUP_INDEX.find(name)
    if (numberedMatch != null) {
      val num = numberedMatch.groupValues[1].toIntOrNull() ?: 2
      if (num >= 2) return 10 + num
    }

    if (nameLower.contains("cadangan") ||
      nameLower.contains("backup") ||
      nameLower.contains("mirror") ||
      nameLower.contains("alt ") ||
      nameLower.contains("[geo-blocked]") ||
      nameLower.contains("[not 24/7]") ||
      urlLower.contains("cadangan") ||
      urlLower.contains("backup")
    ) {
      return 50
    }

    if (urlLower.contains("utama") ||
      nameLower.contains("utama") ||
      nameLower.contains("hd") ||
      nameLower.contains("fhd")
    ) {
      return 0
    }

    return 1
  }

  internal fun normalizeBaseName(rawName: String): String {
    var s = rawName.trim()
    repeat(2) {
      s = s.replace(REGEX_TRAILING_BRACKET, "")
        .replace(REGEX_TRAILING_PAREN, "")
        .trim()
    }
    return s.replace(REGEX_MULTI_SPACE, " ").lowercase(Locale.ROOT)
  }
}
