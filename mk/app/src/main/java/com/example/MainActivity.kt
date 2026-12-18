package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.calone.ui.CaloneApp
import com.example.ui.theme.CaloneTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      CaloneTheme {
        CaloneApp()
      }
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    return super.dispatchKeyEvent(event)
  }
}
