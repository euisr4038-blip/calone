package com.example.calone.player.buffer

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.example.calone.model.BufferConfig
import com.example.calone.model.BufferPreset
import java.io.EOFException
import java.io.FileNotFoundException
import java.net.UnknownHostException
import kotlin.math.min

@OptIn(UnstableApi::class)
class BufferManager {

  companion object {
    const val MIN_BUFFER_FLOOR_MS = 1_500
    const val MAX_BUFFER_CEILING_MS = 120_000
    const val MAX_BACK_BUFFER_CEILING_MS = 60_000
    const val MIN_PLAYBACK_BUFFER_MS = 500
    const val MAX_PLAYBACK_BUFFER_MS = 15_000
    const val MIN_NETWORK_TIMEOUT_MS = 3_000
    const val MAX_NETWORK_TIMEOUT_MS = 60_000
    const val MAX_RETRY_COUNT = 10
    const val LOW_RAM_TARGET_BYTES = 32 * 1024 * 1024
    const val STANDARD_MAX_TARGET_BYTES = 96 * 1024 * 1024
  }

  fun presetConfig(preset: BufferPreset, base: BufferConfig = BufferConfig()): BufferConfig {
    return when (preset) {
      BufferPreset.LOW_BUFFER -> base.copy(
        preset = BufferPreset.LOW_BUFFER,
        minBufferMs = 2_500,
        maxBufferMs = 10_000,
        bufferForPlaybackMs = 750,
        bufferForPlaybackAfterRebufferMs = 1_500,
        backBufferDurationMs = 0,
        liveTargetOffsetMs = 1_800,
        targetBufferBytes = 16 * 1024 * 1024
      )
      BufferPreset.BALANCED -> base.copy(
        preset = BufferPreset.BALANCED,
        minBufferMs = 15_000,
        maxBufferMs = 50_000,
        bufferForPlaybackMs = 2_500,
        bufferForPlaybackAfterRebufferMs = 5_000,
        backBufferDurationMs = 10_000,
        liveTargetOffsetMs = 4_500,
        targetBufferBytes = 48 * 1024 * 1024
      )
      BufferPreset.HIGH_STABILITY -> base.copy(
        preset = BufferPreset.HIGH_STABILITY,
        minBufferMs = 30_000,
        maxBufferMs = 90_000,
        bufferForPlaybackMs = 5_000,
        bufferForPlaybackAfterRebufferMs = 10_000,
        backBufferDurationMs = 30_000,
        liveTargetOffsetMs = 8_000,
        targetBufferBytes = 72 * 1024 * 1024
      )
      BufferPreset.CUSTOM -> base.copy(preset = BufferPreset.CUSTOM)
    }
  }

  fun isLowRamDevice(context: Context): Boolean {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    return am?.isLowRamDevice == true
  }

  fun validateAndClamp(
    raw: BufferConfig,
    isLowRamDevice: Boolean = false
  ): BufferConfig {
    val safePlayback = raw.bufferForPlaybackMs.coerceIn(MIN_PLAYBACK_BUFFER_MS, MAX_PLAYBACK_BUFFER_MS)
    val safeRebuffer = raw.bufferForPlaybackAfterRebufferMs.coerceIn(safePlayback, MAX_PLAYBACK_BUFFER_MS * 2)
    val safeMin = raw.minBufferMs.coerceIn(maxOf(MIN_BUFFER_FLOOR_MS, safeRebuffer), MAX_BUFFER_CEILING_MS)
    val safeMax = raw.maxBufferMs.coerceIn(safeMin, MAX_BUFFER_CEILING_MS)
    val safeBack = raw.backBufferDurationMs.coerceIn(0, MAX_BACK_BUFFER_CEILING_MS)
    val safeLiveOffset = raw.liveTargetOffsetMs.coerceIn(500, 30_000)
    val safeTimeout = raw.networkTimeoutMs.coerceIn(MIN_NETWORK_TIMEOUT_MS, MAX_NETWORK_TIMEOUT_MS)
    val safeRetries = raw.connectionRetryCount.coerceIn(0, MAX_RETRY_COUNT)

    val maxTargetBytes = if (isLowRamDevice) LOW_RAM_TARGET_BYTES else STANDARD_MAX_TARGET_BYTES
    val safeTargetBytes = raw.targetBufferBytes.coerceIn(8 * 1024 * 1024, maxTargetBytes)

    return raw.copy(
      minBufferMs = safeMin,
      maxBufferMs = safeMax,
      bufferForPlaybackMs = safePlayback,
      bufferForPlaybackAfterRebufferMs = safeRebuffer,
      backBufferDurationMs = safeBack,
      liveTargetOffsetMs = safeLiveOffset,
      networkTimeoutMs = safeTimeout,
      connectionRetryCount = safeRetries,
      targetBufferBytes = safeTargetBytes
    )
  }

  fun estimateRamMb(config: BufferConfig): Int {
    val validated = validateAndClamp(config)
    val estimatedByDuration = ((validated.maxBufferMs + validated.backBufferDurationMs) / 1000) * 1.1f
    val capMb = validated.targetBufferBytes / (1024 * 1024)
    return min(estimatedByDuration.toInt().coerceAtLeast(8), capMb)
  }

  fun buildLoadControl(
    config: BufferConfig,
    isLowRamDevice: Boolean = false
  ): DefaultLoadControl {
    val safe = validateAndClamp(config, isLowRamDevice)
    return DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        safe.minBufferMs,
        safe.maxBufferMs,
        safe.bufferForPlaybackMs,
        safe.bufferForPlaybackAfterRebufferMs
      )
      .setBackBuffer(safe.backBufferDurationMs, /* retainBackBufferFromKeyframe= */ true)
      .setTargetBufferBytes(safe.targetBufferBytes)
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()
  }

  fun buildLoadErrorHandlingPolicy(
    retryCount: Int,
    rebufferRecoveryEnabled: Boolean
  ): LoadErrorHandlingPolicy {
    val boundedRetries = retryCount.coerceIn(0, MAX_RETRY_COUNT)
    return CaloneLoadErrorHandlingPolicy(boundedRetries, rebufferRecoveryEnabled)
  }

  fun isFatalOrExhaustedError(ex: Throwable, errorCount: Int): Boolean {
    if (ex is ParserException || ex is FileNotFoundException || ex is UnknownHostException) {
      return true
    }
    if (ex is HttpDataSource.CleartextNotPermittedException) {
      return true
    }
    if (ex is HttpDataSource.InvalidResponseCodeException &&
      ex.responseCode in setOf(400, 401, 403, 404, 410, 451)
    ) {
      return true
    }
    val causeMsg = generateSequence(ex) { it.cause }
      .mapNotNull { it.message }
      .joinToString(" | ")
    if ((ex is EOFException || causeMsg.contains("unexpected end of stream", ignoreCase = true)) &&
      errorCount > 1
    ) {
      return true
    }
    return false
  }

  private inner class CaloneLoadErrorHandlingPolicy(
    private val maxRetryCount: Int,
    private val rebufferRecoveryEnabled: Boolean
  ) : DefaultLoadErrorHandlingPolicy(maxRetryCount) {

    override fun getMinimumLoadableRetryCount(dataType: Int): Int {
      return if (rebufferRecoveryEnabled) {
        maxRetryCount.coerceAtLeast(1)
      } else {
        maxRetryCount
      }
    }

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
      if (isFatalOrExhaustedError(loadErrorInfo.exception, loadErrorInfo.errorCount)) {
        return C.TIME_UNSET
      }
      if (loadErrorInfo.errorCount > maxRetryCount) {
        return C.TIME_UNSET
      }
      val baseDelay = super.getRetryDelayMsFor(loadErrorInfo)
      return if (baseDelay != C.TIME_UNSET) {
        baseDelay
      } else {
        C.TIME_UNSET
      }
    }
  }
}
