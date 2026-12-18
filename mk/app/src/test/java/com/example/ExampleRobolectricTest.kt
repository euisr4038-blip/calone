package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.MediaItem
import androidx.test.core.app.ApplicationProvider
import com.example.calone.model.PlaybackSettings
import com.example.calone.player.buffer.BufferManager
import com.example.calone.player.drm.DrmManager
import com.example.calone.player.protocol.DashHandler
import com.example.calone.player.protocol.HlsHandler
import com.example.calone.player.track.TrackSelectorManager
import com.example.calone.ui.CaloneApp
import com.example.ui.theme.CaloneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `app name is CALONE`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("CALONE", context.getString(R.string.app_name))
  }

  @Test
  fun `media3 protocol handlers and track selector construct cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settings = PlaybackSettings()
    val bufferManager = BufferManager()
    val drmManager = DrmManager()
    val trackSelectorManager = TrackSelectorManager()
    val dashHandler = DashHandler()
    val hlsHandler = HlsHandler()

    val loadControl = bufferManager.buildLoadControl(settings.bufferConfig, isLowRamDevice = false)
    assertNotNull(loadControl)

    val trackSelector = trackSelectorManager.createTrackSelector(context, settings)
    assertNotNull(trackSelector)

    val dataSourceFactory = drmManager.buildHttpDataSourceFactory(
      userAgent = "CALONE-Test",
      timeoutMs = 10_000,
      headers = emptyMap()
    )
    val loadPolicy = bufferManager.buildLoadErrorHandlingPolicy(3, true)

    val dashSource = dashHandler.createMediaSource(
      mediaItem = MediaItem.fromUri("https://dash.akamaized.net/envivio/EnvivioDash3/manifest.mpd"),
      dataSourceFactory = dataSourceFactory,
      drmSessionManagerProvider = { androidx.media3.exoplayer.drm.DrmSessionManager.DRM_UNSUPPORTED },
      loadErrorHandlingPolicy = loadPolicy,
      settings = settings
    )
    assertNotNull(dashSource)

    val hlsSource = hlsHandler.createMediaSource(
      mediaItem = MediaItem.fromUri("https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
      dataSourceFactory = dataSourceFactory,
      drmSessionManagerProvider = { androidx.media3.exoplayer.drm.DrmSessionManager.DRM_UNSUPPORTED },
      loadErrorHandlingPolicy = loadPolicy,
      settings = settings
    )
    assertNotNull(hlsSource)
  }

  @Test
  fun `calone app navigates between channels settings and diagnostics`() {
    composeTestRule.setContent {
      CaloneTheme {
        CaloneApp()
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("CALONE Channel Deck").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("CALONE Player Settings").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_diagnostics").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Player Diagnostics").assertIsDisplayed()
  }
}
