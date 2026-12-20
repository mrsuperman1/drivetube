package com.pdb.drivetube.ui

import android.graphics.SurfaceTexture
import android.view.Surface as VideoSurface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import coil3.compose.AsyncImage

/**
 * Full-screen player: opens by itself for a YouTube link, or from the player bar.
 * The switch at the top picks video (picture + sound) or audio only.
 */
@Composable
fun NowPlayingScreen(player: PlayerViewModel, onClose: () -> Unit, onSave: () -> Unit) {
    BackHandler(onBack = onClose)
    val videoMode by player.videoMode.collectAsState()
    val meta = player.nowPlaying
    TickPosition(player)

    // A soft neutral glow behind the cover in audio mode; plain black for video.
    val ground = if (videoMode) Modifier.background(Color.Black)
    else Modifier.background(Brush.radialGradient(0f to Color(0xFF1C1C1C), 0.7f to Lux.Black, radius = 900f))

    // Swipe down to shrink back to the mini player: the screen follows the finger, and
    // any real downward swipe (a short pull or a light flick) slides it away and closes.
    // Only a tiny or upward drag springs back. The offset is plain state updated in step
    // with the finger, so nothing queued can cancel the closing slide halfway.
    var offsetY by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val closePx = with(density) { 48.dp.toPx() }
    val flingPx = with(density) { 250.dp.toPx() }
    val drag = rememberDraggableState { delta ->
        offsetY = (offsetY + delta).coerceAtLeast(0f)
    }
    val swipe = Modifier.draggable(
        state = drag,
        orientation = Orientation.Vertical,
        onDragStopped = { velocity ->
            val close = velocity > flingPx || (offsetY > closePx && velocity >= -flingPx)
            if (close) {
                try {
                    animate(offsetY, heightPx.coerceAtLeast(offsetY), animationSpec = tween(160)) { v, _ ->
                        offsetY = v
                    }
                } finally {
                    onClose()
                }
            } else {
                animate(offsetY, 0f) { v, _ -> offsetY = v }
            }
        },
    )

    // Surface (not a bare Box) so touches don't fall through to the screen underneath.
    // The drag is read outside the moving layer so the finger's deltas stay steady.
    Surface(
        color = Lux.Black,
        modifier = Modifier.fillMaxSize()
            .onSizeChanged { heightPx = it.height.toFloat() }
            .then(swipe)
            .graphicsLayer { translationY = offsetY },
    ) { Box(Modifier.fillMaxSize().then(ground)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RingButton(Ic.ChevronDown, "Thu nhỏ", onClose)
                Spacer(Modifier.weight(1f))
                if (videoMode) ModeSwitch(videoMode, onChange = player::setVideoMode)
                else Eyebrow("Đang phát")
                Spacer(Modifier.weight(1f))
                RingButton(Ic.Plus, "Lưu vào playlist", onSave, enabled = meta != null)
            }

            if (!videoMode) {
                Spacer(Modifier.height(16.dp))
                ModeSwitch(videoMode, onChange = player::setVideoMode)
            }

            // Picture: the video in video mode, else the framed cover art. Takes the free space.
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .padding(horizontal = if (videoMode) 0.dp else 40.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (videoMode) {
                    VideoView(player)
                } else {
                    Box(
                        Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f)
                            .border(1.dp, Lux.Gold.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                            .padding(10.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Lux.Raised),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Ic.Note, 64.dp, Lux.Gold.copy(alpha = 0.5f))
                        AsyncImage(
                            model = meta?.artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (player.loadingLink || (player.isBuffering && videoMode)) {
                    CircularProgressIndicator(color = Lux.Gold)
                }
            }

            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalAlignment = if (videoMode) Alignment.Start else Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (player.loadingLink) "Đang mở link…" else meta?.title?.toString().orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = if (videoMode) TextAlign.Start else TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    meta?.artist?.toString().orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Lux.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            SeekBar(player)

            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BigButton(Ic.Prev, size = 64.dp, label = "Bài trước") { player.previous() }
                Box(contentAlignment = Alignment.Center) {
                    BigButton(
                        if (player.isPlaying) Ic.Pause else Ic.Play,
                        primary = true,
                        size = 84.dp,
                        label = if (player.isPlaying) "Tạm dừng" else "Phát",
                        onClick = { player.togglePlay() },
                    )
                    if (player.isBuffering) {
                        CircularProgressIndicator(Modifier.size(94.dp), color = Lux.Gold, strokeWidth = 2.dp)
                    }
                }
                BigButton(Ic.Next, size = 64.dp, label = "Bài tiếp") { player.next() }
            }
        }
    } }
}

@Composable
private fun RingButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).border(1.dp, Lux.LineStrong, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, 20.dp, if (enabled) Lux.Ivory else Lux.Faint, label) }
}

/** Two-segment switch: "Âm thanh" | "Video"; the chosen one is gold. */
@Composable
private fun ModeSwitch(video: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Lux.Field)
            .border(1.dp, Lux.Line, RoundedCornerShape(24.dp))
            .padding(4.dp),
    ) {
        Segment(Ic.Note, "Âm thanh", selected = !video) { onChange(false) }
        Segment(Ic.Video, "Video", selected = video) { onChange(true) }
    }
}

@Composable
private fun Segment(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val fg = if (selected) Lux.Black else Lux.Soft
    Row(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Lux.Gold else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Glyph(icon, 14.dp, fg)
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize), color = fg)
    }
}

/** The video picture, sized to the video's aspect ratio (16:9 until it is known). */
@Composable
private fun VideoView(player: PlayerViewModel) {
    // Video is downloaded / decoded only while this is visible and the app is in front.
    LifecycleStartEffect(player) {
        player.setVideoTrackEnabled(true)
        onStopOrDispose { player.setVideoTrackEnabled(false) }
    }
    val aspect = player.videoAspect.takeIf { it > 0f } ?: (16f / 9f)
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                keepScreenOn = true
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var surface: VideoSurface? = null
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        surface = VideoSurface(st).also(player::setSurface)
                    }
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        player.setSurface(null) // returns once the player has let go of it
                        surface?.release()
                        surface = null
                        return true
                    }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
        modifier = Modifier.fillMaxWidth().aspectRatio(aspect).background(Color.Black),
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(player: PlayerViewModel) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = player.durationMs
    val fraction = dragging
        ?: if (duration > 0) (player.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val colors = SliderDefaults.colors(
        activeTrackColor = Lux.Gold,
        inactiveTrackColor = Lux.Line,
        disabledActiveTrackColor = Lux.LineStrong,
        disabledInactiveTrackColor = Lux.Line,
    )
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { if (duration > 0) player.seekTo((it * duration).toLong()) }
                dragging = null
            },
            enabled = duration > 0,
            colors = colors,
            // Thin gold track with a round ivory knob (the default M3 thumb is a tall bar).
            thumb = {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Lux.Gold.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(18.dp).clip(CircleShape).background(if (duration > 0) Lux.Ivory else Lux.Faint)) }
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(4.dp),
                    enabled = duration > 0,
                    colors = colors,
                    drawStopIndicator = null,
                    thumbTrackGapSize = 0.dp,
                )
            },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text(time((fraction * duration).toLong()), style = MaterialTheme.typography.labelMedium, color = Lux.Muted)
            Spacer(Modifier.weight(1f))
            Text(time(duration), style = MaterialTheme.typography.labelMedium, color = Lux.Muted)
        }
    }
}

private fun time(ms: Long) = formatDuration(ms / 1000).ifEmpty { "0:00" }
