package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CaloneDarkColorScheme = darkColorScheme(
  primary = SignalCyan,
  onPrimary = BroadcastObsidian,
  primaryContainer = SignalCyanDim,
  onPrimaryContainer = CrispWhite,
  secondary = BroadcastAmber,
  onSecondary = BroadcastObsidian,
  tertiary = EmeraldTelemetry,
  onTertiary = BroadcastObsidian,
  background = BroadcastObsidian,
  onBackground = CrispWhite,
  surface = DeckSurface,
  onSurface = CrispWhite,
  surfaceVariant = ElevatedDeck,
  onSurfaceVariant = SlateText,
  outline = DeckBorder,
  error = CrimsonAlert,
  onError = CrispWhite
)

private val CaloneShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp)
)

@Composable
fun CaloneTheme(
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = CaloneDarkColorScheme,
    typography = Typography,
    shapes = CaloneShapes,
    content = content
  )
}
