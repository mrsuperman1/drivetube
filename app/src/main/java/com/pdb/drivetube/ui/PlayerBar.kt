package com.pdb.drivetube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/** Big-target controls: usable at a glance while driving. */
@Composable
fun PlayerBar(player: PlayerViewModel, onOpen: () -> Unit, onSave: () -> Unit) {
    val meta = player.nowPlaying ?: return
    TickPosition(player)
    Column(Modifier.background(Lux.Surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lux.Line))
        val progress = if (player.durationMs > 0)
            (player.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(2.dp).background(Lux.Line)) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Lux.Gold))
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Tap opens the full player screen; long-press saves the song to a playlist.
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .combinedClickable(onClick = onOpen, onLongClick = onSave),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(meta.artworkUri, 48.dp, 10.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        meta.title?.toString().orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        meta.artist?.toString().orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Lux.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            BigButton(Ic.Prev, size = 44.dp, plain = true, label = "Bài trước") { player.previous() }
            Box(contentAlignment = Alignment.Center) {
                BigButton(
                    if (player.isPlaying) Ic.Pause else Ic.Play,
                    primary = true,
                    label = if (player.isPlaying) "Tạm dừng" else "Phát",
                    onClick = { player.togglePlay() },
                )
                if (player.isBuffering) {
                    CircularProgressIndicator(Modifier.size(58.dp), color = Lux.Gold, strokeWidth = 2.dp)
                }
            }
            BigButton(Ic.Next, size = 44.dp, plain = true, label = "Bài tiếp") { player.next() }
        }
    }
}

/**
 * Refreshes the play position once a second, only while the screen shows the app and
 * music plays: nothing runs in the background with the screen off.
 */
@Composable
fun TickPosition(player: PlayerViewModel) {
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
}

/**
 * Round media button. [primary]: gold fill; [plain]: icon only; otherwise a thin outlined ring.
 */
@Composable
fun BigButton(
    icon: ImageVector,
    primary: Boolean = false,
    plain: Boolean = false,
    size: Dp = 52.dp,
    label: String? = null,
    onClick: () -> Unit,
) {
    val base = Modifier.padding(horizontal = 2.dp).size(size)
    val styled = when {
        primary -> base.shadow(if (size > 60.dp) 18.dp else 0.dp, CircleShape, ambientColor = Lux.Gold, spotColor = Lux.Gold)
            .clip(CircleShape).background(Lux.Gold)
        plain -> base.clip(CircleShape)
        else -> base.clip(CircleShape).border(1.dp, Lux.LineStrong, CircleShape)
    }
    Box(styled.clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Glyph(
            icon,
            size = if (plain) 22.dp else size * 0.4f,
            tint = if (primary) Lux.Black else Lux.Ivory,
            contentDescription = label,
        )
    }
}

/** Rounded cover art with a dark placeholder while it loads (or when there is none). */
@Composable
fun Artwork(model: Any?, size: Dp, radius: Dp, highlighted: Boolean = false) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius)).background(Lux.Raised)
            .border(1.dp, if (highlighted) Lux.Gold.copy(alpha = 0.45f) else Lux.Line, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        if (model == null) Glyph(Ic.Note, size * 0.4f, Lux.Faint)
        else AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size))
    }
}
