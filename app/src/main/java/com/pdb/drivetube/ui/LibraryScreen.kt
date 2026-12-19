package com.pdb.drivetube.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.pdb.drivetube.data.Playlist
import com.pdb.drivetube.data.Song
import com.pdb.drivetube.data.findYouTubeLink

@Composable
fun LibraryScreen(library: LibraryViewModel, player: PlayerViewModel, onLongPress: (Song) -> Unit) {
    val playlists by library.playlists.collectAsState()
    val open = playlists.firstOrNull { it.id == library.openPlaylistId }

    Column(Modifier.fillMaxSize().background(Lux.Black).statusBarsPadding()) {
        if (library.busy) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth(),
                color = Lux.Gold, trackColor = Lux.Line,
            )
        }
        if (open != null) {
            BackHandler { library.openPlaylistId = null }
            PlaylistDetail(open, library, player)
        } else {
            PlaylistList(playlists, library)
        }
    }
}

@Composable
private fun PlaylistList(playlists: List<Playlist>, library: LibraryViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Eyebrow("Thư viện", color = Lux.Gold)
                    Text("Playlist", style = MaterialTheme.typography.headlineLarge)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoldButton("Tạo playlist", Modifier.weight(1f), icon = Ic.Plus) { showCreate = true }
                    GoldOutlineButton("Nhập từ YouTube", Modifier.weight(1f), icon = Ic.Import) { showImport = true }
                }
            }
        }
        if (playlists.isEmpty()) {
            item {
                Text(
                    "Chưa có playlist. Bấm giữ một bài trong kết quả tìm để thêm, " +
                        "hoặc trong app YouTube bấm Chia sẻ → DriveTube để nhập cả playlist.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Lux.Muted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
        items(playlists, key = { it.id }) { p ->
            Row(
                Modifier.fillMaxWidth().clickable { library.openPlaylistId = p.id }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Artwork(p.songs.firstOrNull()?.thumbnail, 64.dp, 12.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        p.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    PlaylistMeta(p)
                }
                Glyph(Ic.ChevronRight, 18.dp, Lux.Faint)
            }
        }
    }

    if (showCreate) {
        NameDialog("Tạo playlist", "", onDismiss = { showCreate = false }) {
            library.create(it)
            showCreate = false
        }
    }
    if (showImport) ImportDialog(onDismiss = { showImport = false }) {
        library.import(it)
        showImport = false
    }
}

@Composable
private fun PlaylistMeta(p: Playlist) {
    Text(
        buildAnnotatedString {
            append("${p.songs.size} bài")
            if (p.sourceUrl != null) {
                append(" · ")
                withStyle(SpanStyle(color = Lux.Gold)) { append("từ YouTube") }
            }
        },
        style = MaterialTheme.typography.bodySmall,
        color = Lux.Muted,
    )
}

@Composable
private fun PlaylistDetail(p: Playlist, library: LibraryViewModel, player: PlayerViewModel) {
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(
                Modifier
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).border(1.dp, Lux.LineStrong, CircleShape)
                        .clickable { library.openPlaylistId = null },
                    contentAlignment = Alignment.Center,
                ) { Glyph(Ic.Back, 20.dp, Lux.Ivory, "Quay lại") }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Artwork(p.songs.firstOrNull()?.thumbnail, 104.dp, 16.dp, highlighted = true)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Tap the name to rename.
                        Text(
                            p.name,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { showRename = true },
                        )
                        PlaylistMeta(p)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoldButton("Phát tất cả", Modifier.weight(1f), icon = Ic.Play, enabled = p.songs.isNotEmpty()) {
                        player.play(p.songs, 0)
                    }
                    GoldOutlineButton("Trộn bài", Modifier.weight(1f), icon = Ic.Shuffle, enabled = p.songs.isNotEmpty()) {
                        player.play(p.songs.shuffled(), 0)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (p.sourceUrl != null) {
                        TextAction(Ic.Refresh, "Cập nhật từ YouTube", Lux.Soft) { library.refresh(p) }
                    }
                    TextAction(Ic.Trash, "Xoá playlist", Lux.Danger) { confirmDelete = true }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lux.Line))
        }
        itemsIndexed(p.songs, key = { _, s -> s.url }) { i, song ->
            Box {
                SongRow(
                    song,
                    playing = song.url == player.currentId,
                    onClick = { player.play(p.songs, i) },
                    onLongClick = { menuSong = song },
                    index = i + 1,
                )
                DropdownMenu(
                    expanded = menuSong == song,
                    onDismissRequest = { menuSong = null },
                    containerColor = Lux.Raised,
                ) {
                    DropdownMenuItem(
                        text = { Text("Xoá khỏi playlist") },
                        leadingIcon = { Glyph(Ic.Trash, 18.dp, Lux.Danger) },
                        onClick = { library.remove(p, song); menuSong = null },
                    )
                }
            }
        }
    }

    if (showRename) {
        NameDialog("Đổi tên", p.name, onDismiss = { showRename = false }) {
            library.rename(p, it)
            showRename = false
        }
    }
    if (confirmDelete) {
        LuxDialog(
            title = "Xoá \"${p.name}\"?",
            onDismiss = { confirmDelete = false },
            confirmText = "Xoá",
            confirmColor = Lux.Danger,
            onConfirm = { library.delete(p); confirmDelete = false },
        ) {
            Text("Chỉ xoá playlist trong DriveTube, không ảnh hưởng YouTube.", color = Lux.Muted)
        }
    }
}

@Composable
private fun TextAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Glyph(icon, 16.dp, color)
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = color)
    }
}

@Composable
fun luxSwitch() = SwitchDefaults.colors(
    checkedThumbColor = Lux.Black,
    checkedTrackColor = Lux.Gold,
    checkedBorderColor = Lux.Gold,
    uncheckedThumbColor = Lux.Muted,
    uncheckedTrackColor = Lux.Field,
    uncheckedBorderColor = Lux.LineStrong,
)

/** Dark dialog with a serif title and gold actions. */
@Composable
fun LuxDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    confirmColor: Color = Lux.Gold,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Lux.Raised,
        titleContentColor = Lux.Ivory,
        textContentColor = Lux.Ivory,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = content,
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmText, style = MaterialTheme.typography.labelLarge, color = if (confirmEnabled) confirmColor else Lux.Faint)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Huỷ", style = MaterialTheme.typography.labelLarge, color = Lux.Muted)
            }
        },
    )
}

@Composable
fun luxFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Lux.Gold,
    unfocusedBorderColor = Lux.LineStrong,
    cursorColor = Lux.Gold,
    focusedTextColor = Lux.Ivory,
    unfocusedTextColor = Lux.Ivory,
    focusedPlaceholderColor = Lux.Faint,
    unfocusedPlaceholderColor = Lux.Faint,
    focusedContainerColor = Lux.Field,
    unfocusedContainerColor = Lux.Field,
)

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    LuxDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = "OK",
        confirmEnabled = name.isNotBlank(),
        onConfirm = { onConfirm(name) },
    ) {
        OutlinedTextField(
            value = name, onValueChange = { name = it }, singleLine = true,
            placeholder = { Text("Tên playlist") },
            shape = RoundedCornerShape(14.dp),
            colors = luxFieldColors(),
        )
    }
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (String) -> Unit) {
    val context = LocalContext.current
    // Pre-fill with a YouTube link from the clipboard, if any.
    var url by remember { mutableStateOf(clipboardYouTubeLink(context).orEmpty()) }
    LuxDialog(
        title = "Nhập playlist YouTube",
        onDismiss = onDismiss,
        confirmText = "Nhập",
        confirmEnabled = findYouTubeLink(url) != null,
        onConfirm = { findYouTubeLink(url)?.let(onImport) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Dán link playlist (youtube.com/playlist?list=…). " +
                    "Mẹo: trong app YouTube bấm Chia sẻ → DriveTube là nhập luôn.",
                style = MaterialTheme.typography.bodySmall,
                color = Lux.Muted,
            )
            OutlinedTextField(
                value = url, onValueChange = { url = it }, singleLine = true,
                placeholder = { Text("https://youtube.com/playlist?list=…") },
                shape = RoundedCornerShape(14.dp),
                colors = luxFieldColors(),
            )
        }
    }
}

private fun clipboardYouTubeLink(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
    return text?.toString()?.let(::findYouTubeLink)
}
