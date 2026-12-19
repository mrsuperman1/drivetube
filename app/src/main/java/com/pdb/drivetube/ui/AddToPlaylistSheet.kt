package com.pdb.drivetube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pdb.drivetube.data.Song

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(song: Song, library: LibraryViewModel, onDismiss: () -> Unit) {
    val playlists by library.playlists.collectAsState()
    var creating by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Lux.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier.padding(top = 12.dp, bottom = 18.dp).size(40.dp, 4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(Lux.LineStrong)
            )
        },
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp).verticalScroll(rememberScrollState())) {
            Row(
                Modifier.padding(start = 24.dp, end = 24.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Artwork(song.thumbnail, 56.dp, 10.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Thêm vào playlist", style = MaterialTheme.typography.titleLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize * 0.92f))
                    Text(
                        song.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = Lux.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Lux.Line))

            SheetRow(onClick = { creating = true }) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Lux.Gold, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { Glyph(Ic.Plus, 20.dp, Lux.Gold) }
                Text("Playlist mới", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Lux.Gold)
            }
            playlists.forEach { p ->
                val has = p.songs.any { it.url == song.url }
                SheetRow(onClick = {
                    if (!has) library.add(p, song)
                    onDismiss()
                }) {
                    Artwork(p.songs.firstOrNull()?.thumbnail, 44.dp, 12.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (has) "Đã có bài này" else "${p.songs.size} bài",
                            style = MaterialTheme.typography.bodySmall,
                            color = Lux.Muted,
                        )
                    }
                    if (has) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Lux.Gold),
                            contentAlignment = Alignment.Center,
                        ) { Glyph(Ic.Check, 16.dp, Lux.Black, "Đã có") }
                    }
                }
            }
        }
    }

    if (creating) {
        NameDialog("Playlist mới", "", onDismiss = { creating = false }) { name ->
            val p = library.create(name, firstSong = song)
            library.message = "Đã thêm vào \"${p.name}\""
            creating = false
            onDismiss()
        }
    }
}

@Composable
private fun SheetRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}
