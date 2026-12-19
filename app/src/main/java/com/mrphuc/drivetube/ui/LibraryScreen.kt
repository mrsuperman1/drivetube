package com.mrphuc.drivetube.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mrphuc.drivetube.data.Playlist
import com.mrphuc.drivetube.data.Song
import com.mrphuc.drivetube.data.findYouTubeLink

@Composable
fun LibraryScreen(library: LibraryViewModel, player: PlayerViewModel, onLongPress: (Song) -> Unit) {
    val playlists by library.playlists.collectAsState()
    val open = playlists.firstOrNull { it.id == library.openPlaylistId }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (library.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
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
    val autoplay by library.autoplayRelated.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                "Playlist",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(16.dp),
            )
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { showCreate = true }) { Text("+ Tạo playlist") }
                OutlinedButton(onClick = { showImport = true }) { Text("Nhập từ YouTube") }
            }
        }
        if (playlists.isEmpty()) {
            item {
                Text(
                    "Chưa có playlist. Bấm giữ một bài trong kết quả tìm để thêm, " +
                        "hoặc trong app YouTube bấm Chia sẻ → DriveTube để nhập cả playlist.",
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        items(playlists, key = { it.id }) { p ->
            Row(
                Modifier.fillMaxWidth().clickable { library.openPlaylistId = p.id }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(p.songs.firstOrNull()?.thumbnail)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${p.songs.size} bài" + if (p.sourceUrl != null) " · từ YouTube" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clickable { library.setAutoplay(!autoplay) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Tự phát bài liên quan", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Hết hàng chờ thì tự thêm bài YouTube gợi ý, nhạc không bị ngắt khi lái",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                Switch(checked = autoplay, onCheckedChange = library::setAutoplay)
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
private fun PlaylistDetail(p: Playlist, library: LibraryViewModel, player: PlayerViewModel) {
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clickable { library.openPlaylistId = null },
                    contentAlignment = Alignment.Center,
                ) { Glyph("←", 22) }
                Text(
                    p.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { showRename = true },
                )
            }
            Text(
                "${p.songs.size} bài",
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { player.play(p.songs, 0) }, enabled = p.songs.isNotEmpty()) {
                    Text("▶\uFE0E Phát tất cả")
                }
                OutlinedButton(
                    onClick = { player.play(p.songs.shuffled(), 0) },
                    enabled = p.songs.isNotEmpty(),
                ) { Text("Trộn bài") }
            }
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (p.sourceUrl != null) {
                    TextButton(onClick = { library.refresh(p) }) { Text("Cập nhật từ YouTube") }
                }
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Xoá playlist", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        itemsIndexed(p.songs, key = { _, s -> s.url }) { i, song ->
            Box {
                SongRow(
                    song,
                    playing = song.url == player.currentId,
                    onClick = { player.play(p.songs, i) },
                    onLongClick = { menuSong = song },
                )
                DropdownMenu(expanded = menuSong == song, onDismissRequest = { menuSong = null }) {
                    DropdownMenuItem(
                        text = { Text("Xoá khỏi playlist") },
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
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Xoá \"${p.name}\"?") },
            text = { Text("Chỉ xoá playlist trong DriveTube, không ảnh hưởng YouTube.") },
            confirmButton = {
                TextButton(onClick = { library.delete(p); confirmDelete = false }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Huỷ") } },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true,
                placeholder = { Text("Tên playlist") })
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (String) -> Unit) {
    val context = LocalContext.current
    // Pre-fill with a YouTube link from the clipboard, if any.
    var url by remember { mutableStateOf(clipboardYouTubeLink(context).orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nhập playlist YouTube") },
        text = {
            Column {
                Text(
                    "Dán link playlist (youtube.com/playlist?list=…). " +
                        "Mẹo: trong app YouTube bấm Chia sẻ → DriveTube là nhập luôn.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it }, singleLine = true,
                    placeholder = { Text("https://youtube.com/playlist?list=…") },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { findYouTubeLink(url)?.let(onImport) },
                enabled = findYouTubeLink(url) != null,
            ) { Text("Nhập") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

private fun clipboardYouTubeLink(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
    return text?.toString()?.let(::findYouTubeLink)
}

@Composable
private fun Cover(url: String?) {
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize())
        } else {
            Glyph("♪", 24)
        }
    }
}
