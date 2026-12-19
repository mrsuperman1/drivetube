package com.mrphuc.drivetube.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Playlist(
    val id: String,
    val name: String,
    val songs: List<Song>,
    /** YouTube playlist it was imported from, so it can be refreshed. */
    val sourceUrl: String? = null,
)

/** On-device store: recent searches, recently played, playlists and settings. */
object Library {
    private const val MAX_QUERIES = 20
    private const val MAX_HISTORY = 50

    private lateinit var prefs: SharedPreferences

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _autoplayRelated = MutableStateFlow(true)
    val autoplayRelated: StateFlow<Boolean> = _autoplayRelated.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
        _playlists.value = loadPlaylists()
        _autoplayRelated.value = prefs.getBoolean("autoplay_related", true)
    }

    // ---- Settings ----

    fun setAutoplayRelated(on: Boolean) {
        _autoplayRelated.value = on
        prefs.edit().putBoolean("autoplay_related", on).apply()
    }

    // ---- Recent searches ----

    @Synchronized
    fun recentQueries(): List<String> {
        val a = JSONArray(prefs.getString("recent", "[]"))
        return List(a.length()) { a.getString(it) }
    }

    @Synchronized
    fun addQuery(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val list = (listOf(q) + recentQueries().filterNot { it.equals(q, ignoreCase = true) })
            .take(MAX_QUERIES)
        prefs.edit().putString("recent", JSONArray(list).toString()).apply()
    }

    // ---- History ----

    @Synchronized
    fun history(): List<Song> = songsFrom(JSONArray(prefs.getString("history", "[]")))

    @Synchronized
    fun addHistory(song: Song) {
        val list = (listOf(song) + history().filterNot { it.url == song.url }).take(MAX_HISTORY)
        prefs.edit().putString("history", songsJson(list).toString()).apply()
    }

    // ---- Playlists ----

    fun playlist(id: String): Playlist? = _playlists.value.firstOrNull { it.id == id }

    @Synchronized
    fun createPlaylist(name: String, songs: List<Song> = emptyList(), sourceUrl: String? = null): Playlist {
        val p = Playlist(UUID.randomUUID().toString(), name.trim().ifEmpty { "Playlist" }, songs, sourceUrl)
        savePlaylists(_playlists.value + p)
        return p
    }

    @Synchronized
    fun addToPlaylist(id: String, song: Song) = update(id) {
        if (it.songs.any { s -> s.url == song.url }) it else it.copy(songs = it.songs + song)
    }

    @Synchronized
    fun removeFromPlaylist(id: String, url: String) = update(id) {
        it.copy(songs = it.songs.filterNot { s -> s.url == url })
    }

    @Synchronized
    fun replaceSongs(id: String, songs: List<Song>) = update(id) { it.copy(songs = songs) }

    @Synchronized
    fun renamePlaylist(id: String, name: String) = update(id) { it.copy(name = name.trim().ifEmpty { it.name }) }

    @Synchronized
    fun deletePlaylist(id: String) = savePlaylists(_playlists.value.filterNot { it.id == id })

    private fun update(id: String, change: (Playlist) -> Playlist) =
        savePlaylists(_playlists.value.map { if (it.id == id) change(it) else it })

    private fun savePlaylists(list: List<Playlist>) {
        _playlists.value = list
        val a = JSONArray(list.map {
            JSONObject().put("id", it.id).put("name", it.name)
                .put("source", it.sourceUrl ?: "").put("songs", songsJson(it.songs))
        })
        prefs.edit().putString("playlists", a.toString()).apply()
    }

    private fun loadPlaylists(): List<Playlist> {
        val a = JSONArray(prefs.getString("playlists", "[]"))
        return List(a.length()) {
            val o = a.getJSONObject(it)
            Playlist(
                id = o.getString("id"),
                name = o.optString("name"),
                songs = songsFrom(o.optJSONArray("songs") ?: JSONArray()),
                sourceUrl = o.optString("source").ifEmpty { null },
            )
        }
    }

    // ---- JSON ----

    private fun songsJson(songs: List<Song>) = JSONArray(songs.map {
        JSONObject().put("url", it.url).put("title", it.title).put("channel", it.channel)
            .put("duration", it.durationSec).put("thumb", it.thumbnail ?: "")
    })

    private fun songsFrom(a: JSONArray): List<Song> = List(a.length()) {
        val o = a.getJSONObject(it)
        Song(
            url = o.getString("url"),
            title = o.optString("title"),
            channel = o.optString("channel"),
            durationSec = o.optLong("duration"),
            views = -1,
            uploaded = null,
            thumbnail = o.optString("thumb").ifEmpty { null },
        )
    }
}
