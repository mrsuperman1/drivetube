package com.mrphuc.drivetube.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import com.mrphuc.drivetube.data.findYouTubeLink
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33) {
            // So the playback notification (lock-screen controls) is visible.
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleShare(intent)
        setContent {
            DriveTubeTheme { HomeScreen() }
        }
    }
}

private fun handleShare(intent: Intent?) {
    if (intent?.action != Intent.ACTION_SEND) return
    val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
    findYouTubeLink(text)?.let(IncomingLinks::offer)
}

private val YtRed = Color(0xFFE62117)

@Composable
fun DriveTubeTheme(content: @Composable () -> Unit) {
    // Always dark with true black: on the A50's AMOLED screen black pixels are off,
    // which saves battery and is easier on the eyes at night in the car.
    val scheme = darkColorScheme(
        primary = YtRed, onPrimary = Color.White,
        background = Color.Black, surface = Color.Black,
        surfaceVariant = Color(0xFF222222), surfaceContainer = Color(0xFF161616),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
