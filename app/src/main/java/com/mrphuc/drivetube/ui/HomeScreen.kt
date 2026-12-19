package com.mrphuc.drivetube.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.mrphuc.drivetube.data.SearchSource
import com.mrphuc.drivetube.data.Song
import com.mrphuc.drivetube.data.isPlaylistLink

@Composable
fun HomeScreen(
    search: SearchViewModel = viewModel(),
    player: PlayerViewModel = viewModel(),
    library: LibraryViewModel = viewModel(),
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Tìm kiếm, 1 = Playlist
    var songToSave by remember { mutableStateOf<Song?>(null) }

    // Links shared from the YouTube app: playlists get imported, videos start playing.
    val incoming by IncomingLinks.link.collectAsState()
    LaunchedEffect(incoming) {
        val link = incoming ?: return@LaunchedEffect
        IncomingLinks.consume()
        if (isPlaylistLink(link)) {
            tab = 1
            library.import(link)
        } else {
            player.playLink(link)
        }
    }
    LaunchedEffect(library.message, player.message) {
        (library.message ?: player.message)?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            library.message = null
            player.message = null
        }
    }

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissKeyboard = { keyboard?.hide(); focusManager.clearFocus(force = true) }
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.let { search.search(it) }
    }

    BackHandler(enabled = search.showSuggestions && search.submittedQuery.isNotEmpty()) {
        search.hideSuggestions()
        dismissKeyboard()
    }

    Scaffold(
        topBar = {
            if (tab == 0) SearchBar(
                search = search,
                onSubmit = { dismissKeyboard(); search.search(it) },
                onVoice = {
                    dismissKeyboard()
                    try {
                        voiceLauncher.launch(vietnameseSpeechIntent())
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "Máy chưa có nhận giọng nói của Google", Toast.LENGTH_LONG).show()
                    }
                },
            )
        },
        bottomBar = {
            Column {
                if (player.nowPlaying != null) {
                    PlayerBar(player, onSave = { player.currentSong()?.let { songToSave = it } })
                }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Glyph("🔍︎", 20) }, label = { Text("Tìm kiếm") },
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1; dismissKeyboard() },
                        icon = { Glyph("☰", 20) }, label = { Text("Playlist") },
                    )
                }
            }
        },
        modifier = Modifier.imePadding(),
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (tab == 1) {
                LibraryScreen(library, player, onLongPress = { songToSave = it })
            } else if (search.showSuggestions && search.query.isNotEmpty()) {
                SuggestionList(
                    suggestions = search.suggestions,
                    onPick = { dismissKeyboard(); search.search(it) },
                    onFill = { search.onQueryChange("$it ") },
                )
            } else {
                Results(search, player, onLongPress = { songToSave = it })
            }
        }
    }

    songToSave?.let { song ->
        AddToPlaylistSheet(song, library, onDismiss = { songToSave = null })
    }
}

@Composable
private fun SearchBar(
    search: SearchViewModel,
    onSubmit: (String) -> Unit,
    onVoice: () -> Unit,
) {
    Column(
        Modifier
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        TextField(
            value = search.query,
            onValueChange = search::onQueryChange,
            placeholder = { Text("Tìm kiếm trên YouTube") },
            leadingIcon = { Glyph("🔍︎", 18) },
            trailingIcon = {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable {
                        if (search.query.isNotEmpty()) search.onQueryChange("") else onVoice()
                    },
                    contentAlignment = Alignment.Center,
                ) { Glyph(if (search.query.isNotEmpty()) "✕" else "🎤", 20) }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit(search.query) }),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) search.onFocusSearch() },
        )
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchSource.entries.forEach { src ->
                FilterChip(
                    selected = search.source == src,
                    onClick = { search.changeSource(src) },
                    label = { Text(src.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.onBackground,
                        selectedLabelColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SuggestionList(
    suggestions: List<String>,
    onPick: (String) -> Unit,
    onFill: (String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(suggestions) { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(s) }
                    .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph("🔍︎", 16)
                Text(
                    s,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 10.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Arrow puts the suggestion into the box to keep refining, like YouTube.
                Box(
                    Modifier.size(44.dp).clickable { onFill(s) },
                    contentAlignment = Alignment.Center,
                ) { Glyph("↖", 20) }
            }
        }
    }
}

@Composable
private fun Results(search: SearchViewModel, player: PlayerViewModel, onLongPress: (Song) -> Unit) {
    val listState = rememberLazyListState()
    val results = search.results

    // Infinite scroll: fetch the next page as the end comes into view.
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 4
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { nearEnd }.collect { if (it) search.loadMore() }
    }
    LaunchedEffect(search.submittedQuery, search.source) { listState.scrollToItem(0) }

    when {
        search.loading -> Centered { CircularProgressIndicator() }
        search.error != null -> Centered {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Không tải được kết quả", fontWeight = FontWeight.Bold)
                Text(
                    search.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp),
                )
                Button(onClick = { search.search(search.submittedQuery) }) { Text("Thử lại") }
            }
        }
        results.isEmpty() && search.submittedQuery.isEmpty() -> Centered {
            Text("Gõ tên bài hát hoặc ca sĩ để tìm", color = MaterialTheme.colorScheme.outline)
        }
        results.isEmpty() -> Centered { Text("Không có kết quả") }
        else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            search.correction?.let { (text, corrected) ->
                item {
                    CorrectionRow(text, corrected) { search.search(text) }
                }
            }
            itemsIndexed(results, key = { _, s -> s.url }) { i, song ->
                val playing = song.url == player.currentId
                val onClick = { player.play(results, i) }
                val onLong = { onLongPress(song) }
                if (search.source == SearchSource.YOUTUBE) VideoCard(song, playing, onClick, onLong)
                else SongRow(song, playing, onClick, onLong)
            }
            if (search.loadingMore) {
                item { Centered(Modifier.padding(16.dp)) { CircularProgressIndicator() } }
            }
        }
    }
}

@Composable
private fun CorrectionRow(text: String, corrected: Boolean, onClick: () -> Unit) {
    Text(
        text = if (corrected) "Đang hiển thị kết quả cho: $text" else "Có phải bạn muốn tìm: $text",
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
    )
}

/** Full-width card like YouTube's mobile search results. */
@Composable
private fun VideoCard(song: Song, playing: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 16.dp)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
            AsyncImage(
                model = song.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            DurationBadge(song.durationSec, Modifier.align(Alignment.BottomEnd).padding(8.dp))
            if (playing) NowPlayingBadge(Modifier.align(Alignment.BottomStart).padding(8.dp))
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (playing) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(song.channel, formatViews(song.views), song.uploaded)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Compact row like YouTube Music's song results. */
@Composable
fun SongRow(song: Song, playing: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = song.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(4.dp)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (playing) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(song.channel, formatDuration(song.durationSec))
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DurationBadge(sec: Long, modifier: Modifier) {
    val text = formatDuration(sec)
    if (text.isEmpty()) return
    Text(
        text,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Composable
private fun NowPlayingBadge(modifier: Modifier) {
    Text(
        "Đang phát",
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun Centered(modifier: Modifier = Modifier.fillMaxSize(), content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
}

/** Text-glyph icon (avoids pulling in the large material-icons library). */
@Composable
fun Glyph(symbol: String, sizeSp: Int, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(symbol, fontSize = sizeSp.sp, color = color)
}

/** Google speech recognition, forced to Vietnamese. */
private fun vietnameseSpeechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
    .putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói tên bài hát hoặc ca sĩ")
