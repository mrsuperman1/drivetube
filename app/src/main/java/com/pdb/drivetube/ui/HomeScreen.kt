package com.pdb.drivetube.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.pdb.drivetube.data.SearchSource
import com.pdb.drivetube.data.Song
import com.pdb.drivetube.data.isPlaylistLink

@Composable
fun HomeScreen(
    search: SearchViewModel = viewModel(),
    player: PlayerViewModel = viewModel(),
    library: LibraryViewModel = viewModel(),
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Tìm kiếm, 1 = Playlist
    var songToSave by remember { mutableStateOf<Song?>(null) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    // Links shared from the YouTube app: playlists get imported, videos start playing.
    val incoming by IncomingLinks.link.collectAsState()
    LaunchedEffect(incoming) {
        val link = incoming ?: return@LaunchedEffect
        IncomingLinks.consume()
        if (isPlaylistLink(link)) {
            tab = 1
            library.import(link)
        } else {
            showPlayer = true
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

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Lux.Black,
            topBar = {
                if (tab == 0) SearchBar(
                    search = search,
                    onSubmit = { dismissKeyboard(); search.search(it) },
                    onSettings = { dismissKeyboard(); showSettings = true },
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
                        PlayerBar(
                            player,
                            onOpen = { showPlayer = true; dismissKeyboard() },
                            onSave = { player.currentSong()?.let { songToSave = it } },
                        )
                    }
                    BottomNav(tab) { picked ->
                        tab = picked
                        if (picked == 1) dismissKeyboard()
                    }
                }
            },
            modifier = Modifier.imePadding(),
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                if (tab == 1) {
                    LibraryScreen(library, player, onLongPress = { songToSave = it })
                } else if (
                    (search.showSuggestions || search.submittedQuery.isEmpty()) &&
                    search.suggestionItems.isNotEmpty()
                ) {
                    // Typing, or nothing searched yet: past searches + YouTube's suggestions.
                    SuggestionList(
                        items = search.suggestionItems,
                        onPick = { dismissKeyboard(); search.search(it) },
                        onFill = { search.onQueryChange("$it ") },
                        onRemove = search::removeRecent,
                    )
                } else {
                    Results(search, player, onLongPress = { songToSave = it })
                }
            }
        }

        if (showSettings) {
            SettingsScreen(onClose = { showSettings = false })
        }

        if (showPlayer && (player.nowPlaying != null || player.loadingLink)) {
            NowPlayingScreen(
                player,
                onClose = { showPlayer = false },
                onSave = { player.currentSong()?.let { songToSave = it } },
            )
        }
    }

    songToSave?.let { song ->
        AddToPlaylistSheet(song, library, onDismiss = { songToSave = null })
    }
}

/** Two big tabs; the selected one turns gold. */
@Composable
private fun BottomNav(tab: Int, onPick: (Int) -> Unit) {
    Column(Modifier.background(Lux.Black).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Lux.Line))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            NavItem(Ic.Search, "Tìm kiếm", tab == 0, Modifier.weight(1f)) { onPick(0) }
            NavItem(Ic.Library, "Playlist", tab == 1, Modifier.weight(1f)) { onPick(1) }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (selected) Lux.Gold else Lux.Faint
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Glyph(icon, 24.dp, color)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = color,
        )
    }
}

/** "DriveTube" with the second half in gold. */
@Composable
fun Wordmark() {
    Text(
        buildAnnotatedString {
            append("Drive")
            withStyle(SpanStyle(color = Lux.Gold)) { append("Tube") }
        },
        fontFamily = Playfair,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        color = Lux.Ivory,
    )
}

/** Small spaced-out caps label above a title. */
@Composable
fun Eyebrow(text: String, color: Color = Lux.Muted, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, modifier = modifier)
}

@Composable
private fun SearchBar(
    search: SearchViewModel,
    onSubmit: (String) -> Unit,
    onSettings: () -> Unit,
    onVoice: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .background(Lux.Black)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(CircleShape).border(1.dp, Lux.LineStrong, CircleShape)
                    .clickable(onClick = onSettings),
                contentAlignment = Alignment.Center,
            ) { Glyph(Ic.Tune, 20.dp, Lux.Soft, "Cài đặt") }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(27.dp))
                .background(Lux.Field)
                .border(1.dp, if (focused) Lux.Gold else Lux.Line, RoundedCornerShape(27.dp))
                .padding(start = 18.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Ic.Search, 20.dp, Lux.Muted)
            Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (search.query.isEmpty()) {
                    Text("Tìm kiếm trên YouTube", style = MaterialTheme.typography.bodyLarge, color = Lux.Faint)
                }
                BasicTextField(
                    value = search.query,
                    onValueChange = search::onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Lux.Ivory, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(Lux.Gold),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit(search.query) }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) search.onFocusSearch()
                    },
                )
            }
            val clearing = search.query.isNotEmpty()
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .then(if (clearing) Modifier else Modifier.border(1.dp, Lux.Gold, CircleShape))
                    .clickable { if (clearing) search.onQueryChange("") else onVoice() },
                contentAlignment = Alignment.Center,
            ) {
                if (clearing) Glyph(Ic.Close, 18.dp, Lux.Soft, "Xoá")
                else Glyph(Ic.Mic, 20.dp, Lux.Gold, "Tìm bằng giọng nói")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchSource.entries.forEach { src ->
                Chip(
                    label = src.label,
                    selected = search.source == src,
                ) { search.changeSource(src) }
            }
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (selected) Modifier.background(Lux.Gold)
                else Modifier.border(1.dp, Lux.LineStrong, RoundedCornerShape(18.dp))
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Lux.Black else Lux.Soft,
        )
    }
}

@Composable
private fun SuggestionList(
    items: List<Suggestion>,
    onPick: (String) -> Unit,
    onFill: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(items, key = { (if (it.recent) "r:" else "s:") + it.text }) { item ->
            val s = item.text
            Row(
                Modifier
                    .fillMaxWidth()
                    // Long-press a past search to forget it.
                    .combinedClickable(
                        onClick = { onPick(s) },
                        onLongClick = if (item.recent) ({ onRemove(s) }) else null,
                    )
                    .padding(start = 22.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (item.recent) Glyph(Ic.Clock, 18.dp, Lux.Muted, "Đã tìm")
                else Glyph(Ic.Search, 18.dp, Lux.Faint)
                Text(
                    s,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Arrow puts the suggestion into the box to keep refining, like YouTube.
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { onFill(s) },
                    contentAlignment = Alignment.Center,
                ) { Glyph(Ic.FillIn, 20.dp, Lux.Muted, "Điền vào ô tìm") }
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
        search.loading -> Centered { CircularProgressIndicator(color = Lux.Gold) }
        search.error != null -> Centered {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Không tải được kết quả", style = MaterialTheme.typography.headlineSmall)
                Text(
                    search.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Lux.Muted,
                )
                GoldButton("Thử lại") { search.search(search.submittedQuery) }
            }
        }
        results.isEmpty() && search.submittedQuery.isEmpty() -> Centered {
            EmptyNote(Ic.Note, "Gõ tên bài hát hoặc ca sĩ để tìm")
        }
        results.isEmpty() -> Centered { EmptyNote(Ic.Search, "Không có kết quả") }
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
                item { Centered(Modifier.padding(16.dp)) { CircularProgressIndicator(color = Lux.Gold) } }
            }
        }
    }
}

@Composable
private fun EmptyNote(icon: ImageVector, text: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).border(1.dp, Lux.Gold.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Glyph(icon, 26.dp, Lux.Gold) }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Lux.Muted)
    }
}

@Composable
private fun CorrectionRow(text: String, corrected: Boolean, onClick: () -> Unit) {
    Text(
        buildAnnotatedString {
            append(if (corrected) "Đang hiển thị kết quả cho: " else "Có phải bạn muốn tìm: ")
            withStyle(SpanStyle(color = Lux.Gold, fontWeight = FontWeight.SemiBold)) { append(text) }
        },
        style = MaterialTheme.typography.bodySmall,
        color = Lux.Muted,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

/** Full-width rounded card for YouTube video results. */
@Composable
private fun VideoCard(song: Song, playing: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 18.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(Lux.Raised)
                .border(1.dp, if (playing) Lux.Gold.copy(alpha = 0.6f) else Lux.Line, RoundedCornerShape(16.dp)),
        ) {
            AsyncImage(
                model = song.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            DurationBadge(song.durationSec, Modifier.align(Alignment.BottomEnd).padding(12.dp))
            if (playing) NowPlayingBadge(Modifier.align(Alignment.BottomStart).padding(12.dp))
        }
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
                color = if (playing) Lux.Gold else Lux.Ivory,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(song.channel, formatViews(song.views), song.uploaded)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = Lux.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Compact row for song results and playlists. [index]: track number shown on the left. */
@Composable
fun SongRow(
    song: Song,
    playing: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    index: Int? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (playing) Lux.Surface else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (index != null) {
            Text(
                "$index",
                style = MaterialTheme.typography.bodySmall,
                color = if (playing) Lux.Gold else Lux.Faint,
                modifier = Modifier.padding(end = 2.dp),
            )
        }
        Box(contentAlignment = Alignment.Center) {
            Artwork(song.thumbnail, if (index != null) 48.dp else 56.dp, 10.dp, highlighted = playing)
            if (playing) {
                Box(
                    Modifier.size(if (index != null) 48.dp else 56.dp).clip(RoundedCornerShape(10.dp))
                        .background(Lux.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) { Glyph(Ic.Bars, 18.dp, Lux.Gold) }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (playing) Lux.Gold else Lux.Ivory,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(song.channel, formatDuration(song.durationSec))
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = Lux.Muted,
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
        color = Lux.Ivory,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier
            .background(Lux.Black.copy(alpha = 0.82f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun NowPlayingBadge(modifier: Modifier) {
    Row(
        modifier
            .background(Lux.Gold, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Glyph(Ic.Bars, 10.dp, Lux.Black)
        Text(
            "ĐANG PHÁT",
            color = Lux.Black,
            fontFamily = BeVietnam,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 0.6.sp,
        )
    }
}

/** Gold pill button (main action). */
@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(24.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = Lux.Gold, contentColor = Lux.Black,
            disabledContainerColor = Lux.Raised, disabledContentColor = Lux.Faint,
        ),
    ) {
        if (icon != null) { Glyph(icon, 18.dp); Spacer(Modifier.size(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Gold-outlined pill button (secondary action). */
@Composable
fun GoldOutlineButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(24.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) Lux.Gold else Lux.Line),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            contentColor = Lux.Gold, disabledContentColor = Lux.Faint,
        ),
    ) {
        if (icon != null) { Glyph(icon, 18.dp); Spacer(Modifier.size(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Centered(modifier: Modifier = Modifier.fillMaxSize(), content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
}

/** Google speech recognition, forced to Vietnamese. */
private fun vietnameseSpeechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
    .putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói tên bài hát hoặc ca sĩ")
