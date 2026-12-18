package com.example.calone.ui.components

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.DeckBorder
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.ElevatedDeck
import com.example.ui.theme.EmeraldTelemetry
import com.example.ui.theme.SignalCyan

@Composable
fun TvFocusableCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  containerColor: Color = DeckSurface,
  selectedColor: Color = ElevatedDeck,
  content: @Composable ColumnScope.() -> Unit
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.02f else 1.0f,
    animationSpec = spring(),
    label = "tvCardScale"
  )
  val borderColor by animateColorAsState(
    targetValue = when {
      isFocused -> SignalCyan
      selected -> SignalCyan.copy(alpha = 0.65f)
      else -> DeckBorder
    },
    label = "tvCardBorder"
  )

  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    modifier = modifier
      .scale(scale)
      .defaultMinSize(minHeight = 48.dp),
    shape = RoundedCornerShape(14.dp),
    color = if (selected || isFocused) selectedColor else containerColor,
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor),
    tonalElevation = if (isFocused) 6.dp else 1.dp
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      content = content
    )
  }
}

@Composable
fun SignalBadge(
  text: String,
  color: Color,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .background(color.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
      .padding(horizontal = 8.dp, vertical = 3.dp)
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
fun AutoManualSelector(
  isAuto: Boolean,
  onSelectAuto: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  autoLabel: String = "Auto",
  manualLabel: String = "Manual",
  testTagPrefix: String = "mode"
) {
  Row(
    modifier = modifier
      .background(ElevatedDeck, RoundedCornerShape(10.dp))
      .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    ModePill(
      label = autoLabel,
      selected = isAuto,
      onClick = { onSelectAuto(true) },
      modifier = Modifier
        .weight(1f)
        .testTag("${testTagPrefix}_auto")
    )
    ModePill(
      label = manualLabel,
      selected = !isAuto,
      onClick = { onSelectAuto(false) },
      modifier = Modifier
        .weight(1f)
        .testTag("${testTagPrefix}_manual")
    )
  }
}

@Composable
private fun ModePill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    modifier = modifier.defaultMinSize(minHeight = 48.dp),
    shape = RoundedCornerShape(8.dp),
    color = if (selected) SignalCyan else Color.Transparent,
    border = if (isFocused) BorderStroke(2.dp, BroadcastAmber) else null
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  Surface(
    onClick = { if (enabled) onCheckedChange(!checked) },
    enabled = enabled,
    interactionSource = interactionSource,
    modifier = modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 56.dp),
    shape = RoundedCornerShape(12.dp),
    color = ElevatedDeck.copy(alpha = if (enabled) 1f else 0.45f),
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) SignalCyan else DeckBorder)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Switch(
        checked = checked,
        onCheckedChange = if (enabled) onCheckedChange else null,
        colors = SwitchDefaults.colors(
          checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
          checkedTrackColor = SignalCyan
        )
      )
    }
  }
}

@Composable
fun StepperSettingRow(
  title: String,
  valueLabel: String,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  enabled: Boolean = true
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .focusable(enabled = enabled, interactionSource = interactionSource)
      .onPreviewKeyEvent { event ->
        if (!enabled || event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
        when (event.nativeKeyEvent.keyCode) {
          KeyEvent.KEYCODE_DPAD_LEFT -> {
            onDecrement()
            true
          }
          KeyEvent.KEYCODE_DPAD_RIGHT -> {
            onIncrement()
            true
          }
          else -> false
        }
      },
    shape = RoundedCornerShape(12.dp),
    color = ElevatedDeck.copy(alpha = if (enabled) 1f else 0.45f),
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) SignalCyan else DeckBorder)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (!subtitle.isNullOrBlank()) {
          Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Spacer(Modifier.height(2.dp))
        Text(
          text = valueLabel,
          style = MaterialTheme.typography.labelMedium,
          color = if (enabled) EmeraldTelemetry else MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onDecrement,
          enabled = enabled
        ) {
          Icon(
            imageVector = Icons.Filled.Remove,
            contentDescription = "Decrease $title",
            modifier = Modifier.size(20.dp)
          )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(
          onClick = onIncrement,
          enabled = enabled
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = "Increase $title",
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }
  }
}

@Composable
fun FocusableFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    modifier = modifier.defaultMinSize(minHeight = 48.dp),
    shape = RoundedCornerShape(24.dp),
    color = if (selected) SignalCyan.copy(alpha = 0.2f) else ElevatedDeck,
    border = BorderStroke(
      width = if (isFocused) 2.dp else 1.dp,
      color = when {
        isFocused -> SignalCyan
        selected -> SignalCyan
        else -> DeckBorder
      }
    )
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) SignalCyan else MaterialTheme.colorScheme.onSurface
      )
    }
  }
}
