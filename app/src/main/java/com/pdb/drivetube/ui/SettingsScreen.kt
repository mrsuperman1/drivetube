package com.pdb.drivetube.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pdb.drivetube.data.EqPreset
import com.pdb.drivetube.data.Library
import com.pdb.drivetube.playback.AudioFx

/** Sound and playback settings. Everything is saved on the phone right away. */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val highQuality by Library.highQuality.collectAsState()
    val eqPreset by Library.eqPreset.collectAsState()
    val normalize by Library.normalize.collectAsState()
    val skipSilence by Library.skipSilence.collectAsState()
    val autoplay by Library.autoplayRelated.collectAsState()
    val videoMode by Library.videoMode.collectAsState()
    val canNormalize = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    // The phone's own equalizer (Samsung: Dolby Atmos / Equalizer), bound to our session.
    val systemEq = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val openSystemEq = {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            .apply { if (AudioFx.current > 0) putExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioFx.current) }
        try {
            systemEq.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Máy này không có EQ hệ thống", Toast.LENGTH_LONG).show()
        }
    }

    // Surface (not a bare Box) so touches don't fall through to the screen underneath.
    Surface(color = Lux.Black, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).border(1.dp, Lux.LineStrong, CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Glyph(Ic.Back, 20.dp, Lux.Ivory, "Quay lại") }
            }
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Eyebrow("DriveTube", color = Lux.Gold, modifier = Modifier.secretTaps(10) {
                    val on = !Library.carVideoUnlocked.value
                    Library.setCarVideoUnlocked(on)
                    Toast.makeText(
                        context,
                        if (on) "Đã bật video trên Android Auto" else "Đã tắt video trên Android Auto",
                        Toast.LENGTH_SHORT,
                    ).show()
                })
                Text("Cài đặt", style = MaterialTheme.typography.headlineLarge)
            }

            Section("Âm thanh") {
                ToggleRow(
                    "Chất lượng cao nhất",
                    "Ưu tiên bản Opus ~160 kbps, trong hơn AAC 128 kbps. Tắt nếu hay bị lỗi khi tua. " +
                        "Áp dụng từ bài sau.",
                    highQuality, Library::setHighQuality,
                )
                Divider()
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Âm sắc (EQ)", style = MaterialTheme.typography.titleMedium)
                        Text(eqPreset.note, style = MaterialTheme.typography.bodySmall, color = Lux.Muted)
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EqPreset.entries.forEach { p ->
                            Chip(p.label, selected = eqPreset == p) { Library.setEqPreset(p) }
                        }
                    }
                    Text(
                        "Cắm Android Auto mà xe đã có EQ riêng thì nên để Mặc định.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Lux.Faint,
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                }
                Divider()
                ToggleRow(
                    "Cân bằng âm lượng",
                    if (canNormalize) "Bài to bài nhỏ nghe đều nhau, khỏi phải vặn volume khi lái"
                    else "Cần Android 9 trở lên",
                    normalize && canNormalize, Library::setNormalize,
                    enabled = canNormalize,
                )
                Divider()
                ToggleRow(
                    "Bỏ khoảng lặng",
                    "Rút ngắn đoạn im lặng ở đầu và cuối bài",
                    skipSilence, Library::setSkipSilence,
                )
                Divider()
                LinkRow(
                    "EQ của điện thoại",
                    "Mở Dolby Atmos / Equalizer có sẵn trong máy",
                    onClick = openSystemEq,
                )
            }

            Section("Phát nhạc") {
                ToggleRow(
                    "Tự phát bài liên quan",
                    "Hết hàng chờ thì tự thêm bài YouTube gợi ý, nhạc không bị ngắt khi lái",
                    autoplay, Library::setAutoplayRelated,
                )
                Divider()
                ToggleRow(
                    "Chế độ video",
                    "Phát cả hình lẫn tiếng (tốn data hơn). Đổi nhanh ở màn đang phát.",
                    videoMode, Library::setVideoMode,
                )
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        Eyebrow(title, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Lux.Surface)
                .border(1.dp, Lux.Line, RoundedCornerShape(16.dp)),
            content = content,
        )
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Lux.Line))
}

@Composable
private fun ToggleRow(
    title: String,
    note: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) Lux.Ivory else Lux.Faint)
            Text(note, style = MaterialTheme.typography.bodySmall, color = Lux.Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled, colors = luxSwitch())
    }
}

@Composable
private fun LinkRow(title: String, note: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = Lux.Muted)
        }
        Spacer(Modifier.size(4.dp))
        Glyph(Ic.ChevronRight, 18.dp, Lux.Faint)
    }
}

/**
 * Runs [action] after [count] quick taps in a row (no ripple, nothing on screen: a hidden
 * switch). A pause of more than 1.5 s between taps starts the count over.
 */
private fun Modifier.secretTaps(count: Int, action: () -> Unit): Modifier = composed {
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }
    clickable(interactionSource = null, indication = null) {
        val now = SystemClock.uptimeMillis()
        taps = if (now - lastTap > 1_500) 1 else taps + 1
        lastTap = now
        if (taps >= count) {
            taps = 0
            action()
        }
    }
}
