package com.pdb.drivetube.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import com.pdb.drivetube.data.findYouTubeLink
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so system bar icons are always light.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33) {
            // So the playback notification (lock-screen controls) is visible.
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) handleShare(intent) // not again on rotation
        setContent {
            DriveTubeTheme { HomeScreen() }
        }
    }
}

/** "Share → DriveTube", or a YouTube link opened with DriveTube. */
private fun handleShare(intent: Intent?) {
    val text = when (intent?.action) {
        Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
        Intent.ACTION_VIEW -> intent.dataString
        else -> null
    } ?: return
    findYouTubeLink(text)?.let(IncomingLinks::offer)
}
