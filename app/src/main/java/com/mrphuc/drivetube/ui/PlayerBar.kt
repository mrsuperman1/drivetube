package com.mrphuc.drivetube.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Big-target controls: usable at a glance while driving. */
@Composable
fun PlayerBar(player: PlayerViewModel, onSave: () -> Unit) {
    val meta = player.nowPlaying ?: return
    // Progress ticks only while the screen shows the app and music plays: nothing runs
    // in the background with the screen off.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(player.isPlaying, lifecycle) {
        if (player.isPlaying) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    player.refreshPosition()
                    delay(1000)
                }
            }
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            val progress = if (player.durationMs > 0)
                (player.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = meta.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)),
                )
                // Tap the title to save the current song to a playlist.
                Column(Modifier.weight(1f).clickable(onClick = onSave).padding(horizontal = 10.dp)) {
                    Text(
                        meta.title?.toString().orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        meta.artist?.toString().orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BigButton(MediaIcon.PREV, onClick = { player.previous() })
                Box(contentAlignment = Alignment.Center) {
                    BigButton(
                        if (player.isPlaying) MediaIcon.PAUSE else MediaIcon.PLAY,
                        primary = true,
                        onClick = { player.togglePlay() },
                    )
                    if (player.isBuffering) {
                        CircularProgressIndicator(Modifier.size(60.dp), strokeWidth = 2.dp)
                    }
                }
                BigButton(MediaIcon.NEXT, onClick = { player.next() })
            }
        }
    }
}

@Composable
private fun BigButton(icon: MediaIcon, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .padding(horizontal = 2.dp)
            .size(56.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = CircleShape, color = bg, modifier = Modifier.size(52.dp)) {
            Box(contentAlignment = Alignment.Center) { DrawnIcon(icon, fg, Modifier.size(22.dp)) }
        }
    }
}

enum class MediaIcon { PLAY, PAUSE, PREV, NEXT }

/** Simple vector media icons (unicode ⏸/▶ render as color emoji on some phones). */
@Composable
private fun DrawnIcon(icon: MediaIcon, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun triangle(left: Float, right: Float, pointRight: Boolean) = Path().apply {
            if (pointRight) {
                moveTo(left, 0f); lineTo(right, h / 2); lineTo(left, h)
            } else {
                moveTo(right, 0f); lineTo(left, h / 2); lineTo(right, h)
            }
            close()
        }
        when (icon) {
            MediaIcon.PLAY -> drawPath(triangle(w * 0.15f, w * 0.95f, true), color)
            MediaIcon.PAUSE -> {
                drawRect(color, Offset(w * 0.15f, 0f), Size(w * 0.25f, h))
                drawRect(color, Offset(w * 0.6f, 0f), Size(w * 0.25f, h))
            }
            MediaIcon.NEXT -> {
                drawPath(triangle(0f, w * 0.8f, true), color)
                drawRect(color, Offset(w * 0.8f, 0f), Size(w * 0.15f, h))
            }
            MediaIcon.PREV -> {
                drawRect(color, Offset(w * 0.05f, 0f), Size(w * 0.15f, h))
                drawPath(triangle(w * 0.2f, w, false), color)
            }
        }
    }
}
