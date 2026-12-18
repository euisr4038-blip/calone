package com.example.calone.player.drm

import android.media.MediaDrm
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import android.util.Base64
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallbackException
import com.example.calone.model.ChannelDrmConfig
import com.example.calone.model.DrmSchemeType
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

data class DrmValidationResult(
  val isValid: Boolean,
  val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
class DrmManager {

  fun validateDrmConfig(config: ChannelDrmConfig): DrmValidationResult {
    if (config.scheme == DrmSchemeType.NONE) {
      return DrmValidationResult(isValid = true)
    }
    if (config.scheme.uuid == null) {
      return DrmValidationResult(isValid = false, errorMessage = "Unsupported DRM scheme UUID.")
    }
    if (config.licenseUrl.isBlank()) {
      return DrmValidationResult(
        isValid = false,
        errorMessage = "License Server URL or ClearKey key is required for ${config.scheme.displayName}."
      )
    }
    if (config.scheme == DrmSchemeType.CLEARKEY && isInlineClearKey(config.licenseUrl)) {
      return DrmValidationResult(isValid = true)
    }
    val parsedUri = runCatching { URI(config.licenseUrl.trim()) }.getOrNull()
    val scheme = parsedUri?.scheme?.lowercase()
    if (parsedUri == null || (scheme != "https" && scheme != "http")) {
      return DrmValidationResult(
        isValid = false,
        errorMessage = "License Server URL must be a valid HTTP/HTTPS endpoint."
      )
    }
    if (config.licenseTimeoutMs !in 2_000..60_000) {
      return DrmValidationResult(
        isValid = false,
        errorMessage = "License request timeout must be between 2,000 ms and 60,000 ms."
      )
    }
    return DrmValidationResult(isValid = true)
  }

  private fun isInlineClearKey(value: String): Boolean {
    val trimmed = value.trim()
    return trimmed.startsWith("{") || (trimmed.contains(":") && !trimmed.contains("://"))
  }

  fun buildCombinedHeaders(config: ChannelDrmConfig): Map<String, String> {
    val headers = LinkedHashMap<String, String>()
    config.customHeaders.forEach { (key, value) ->
      if (key.isNotBlank() && value.isNotBlank()) {
        headers[key.trim()] = value.trim()
      }
    }
    if (config.authorizationHeader.isNotBlank()) {
      headers["Authorization"] = config.authorizationHeader.trim()
    }
    return headers
  }

  fun buildHttpDataSourceFactory(
    userAgent: String,
    timeoutMs: Int,
    headers: Map<String, String>
  ): DefaultHttpDataSource.Factory {
    val safeTimeout = timeoutMs.coerceIn(2_000, 60_000)
    return DefaultHttpDataSource.Factory()
      .setUserAgent(userAgent)
      .setConnectTimeoutMs(safeTimeout)
      .setReadTimeoutMs(safeTimeout)
      .setAllowCrossProtocolRedirects(true)
      .apply {
        if (headers.isNotEmpty()) {
          setDefaultRequestProperties(headers)
        }
      }
  }

  fun buildMediaDrmCallback(
    config: ChannelDrmConfig,
    userAgent: String
  ): MediaDrmCallback {
    if (config.scheme == DrmSchemeType.CLEARKEY && isInlineClearKey(config.licenseUrl)) {
      val jwkBytes = buildClearKeyJwkJson(config.licenseUrl).toByteArray(Charsets.UTF_8)
      return LocalMediaDrmCallback(jwkBytes)
    }
    val headers = buildCombinedHeaders(config)
    val dataSourceFactory = buildHttpDataSourceFactory(
      userAgent = userAgent,
      timeoutMs = config.licenseTimeoutMs,
      headers = headers
    )
    return HttpMediaDrmCallback(config.licenseUrl.trim(), dataSourceFactory).apply {
      headers.forEach { (key, value) ->
        setKeyRequestProperty(key, value)
      }
    }
  }

  private fun buildClearKeyJwkJson(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.startsWith("{")) return trimmed
    val keysArray = JSONArray()
    trimmed.split(",").forEach { pair ->
      val kidHex = pair.substringBefore(":").trim().replace("-", "")
      val keyHex = pair.substringAfter(":", "").trim().replace("-", "")
      if (kidHex.isNotEmpty() && keyHex.isNotEmpty()) {
        val kidB64 = hexToBase64Url(kidHex)
        val keyB64 = hexToBase64Url(keyHex)
        keysArray.put(
          JSONObject().apply {
            put("kty", "oct")
            put("k", keyB64)
            put("kid", kidB64)
          }
        )
      }
    }
    return JSONObject().apply {
      put("keys", keysArray)
      put("type", "temporary")
    }.toString()
  }

  private fun hexToBase64Url(hex: String): String {
    val clean = if (hex.length % 2 == 0) hex else "0$hex"
    val bytes = ByteArray(clean.length / 2) { idx ->
      clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
    return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
  }

  fun buildMediaItemDrmConfiguration(config: ChannelDrmConfig): MediaItem.DrmConfiguration? {
    val uuid = config.scheme.uuid ?: return null
    if (config.licenseUrl.isBlank()) return null
    if (config.scheme == DrmSchemeType.CLEARKEY && isInlineClearKey(config.licenseUrl)) {
      return MediaItem.DrmConfiguration.Builder(uuid)
        .setMultiSession(config.multiSession)
        .setForceSessionsForAudioAndVideoTracks(config.forceClearSession)
        .build()
    }
    val headers = buildCombinedHeaders(config)
    return MediaItem.DrmConfiguration.Builder(uuid)
      .setLicenseUri(config.licenseUrl.trim())
      .setLicenseRequestHeaders(headers)
      .setMultiSession(config.multiSession)
      .setForceSessionsForAudioAndVideoTracks(config.forceClearSession)
      .build()
  }

  fun buildDrmSessionManager(
    config: ChannelDrmConfig,
    userAgent: String
  ): DrmSessionManager {
    val uuid: UUID = config.scheme.uuid ?: return DrmSessionManager.DRM_UNSUPPORTED
    if (config.licenseUrl.isBlank()) return DrmSessionManager.DRM_UNSUPPORTED
    if (!MediaDrm.isCryptoSchemeSupported(uuid)) {
      return DrmSessionManager.DRM_UNSUPPORTED
    }

    val callback = buildMediaDrmCallback(config, userAgent)
    return runCatching {
      DefaultDrmSessionManager.Builder()
        .setUuidAndExoMediaDrmProvider(uuid) { requestedUuid ->
          val mediaDrm = FrameworkMediaDrm.newInstance(requestedUuid)
          if (config.requireSecureDecoder && requestedUuid == C.WIDEVINE_UUID) {
            runCatching {
              val currentLevel = mediaDrm.getPropertyString("securityLevel")
              if (currentLevel != "L1") {
                mediaDrm.setPropertyString("securityLevel", "L1")
              }
            }
          }
          mediaDrm
        }
        .setMultiSession(config.multiSession)
        .setPlayClearSamplesWithoutKeys(config.forceClearSession)
        .build(callback)
    }.getOrElse { DrmSessionManager.DRM_UNSUPPORTED }
  }

  fun queryWidevineSecurityLevel(): String {
    if (!MediaDrm.isCryptoSchemeSupported(C.WIDEVINE_UUID)) {
      return "Unsupported"
    }
    return runCatching {
      val drm = MediaDrm(C.WIDEVINE_UUID)
      val level = drm.getPropertyString("securityLevel")
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        drm.close()
      } else {
        @Suppress("DEPRECATION")
        drm.release()
      }
      level.ifBlank { "Supported" }
    }.getOrElse { "Unavailable" }
  }

  fun mapDrmError(error: Throwable?): String {
    if (error == null) return "Unknown DRM error"
    return when {
      error is MediaDrmCallbackException ->
        "License server request failed (${error.dataSpec.uri}): ${error.cause?.message ?: error.message}"
      error.message?.contains("401") == true || error.message?.contains("403") == true ->
        "License authorization rejected (check Authorization / custom headers)."
      error.message?.contains("timeout", ignoreCase = true) == true ->
        "License request timed out. Increase DRM timeout in settings."
      error.message?.contains("PROVISION", ignoreCase = true) == true ->
        "Device Widevine provisioning failed or unreachable."
      else -> error.message ?: error.javaClass.simpleName
    }
  }
}
