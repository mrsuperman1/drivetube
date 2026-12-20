package com.pdb.drivetube.data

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

    /** Play video + audio instead of audio only (the switch on the player screen). */
    private val _videoMode = MutableStateFlow(false)
    val videoMode: StateFlow<Boolean> = _videoMode.asStateFlow()

    /**
     * The DriveTube Video car app may show video on the Android Auto screen. Hidden: turned
     * on / off by tapping "DriveTube" at the top of Settings 10 times.
     */
    private val _carVideoUnlocked = MutableStateFlow(false)
    val carVideoUnlocked: StateFlow<Boolean> = _carVideoUnlocked.asStateFlow()

    /** Pick the best-sounding stream (usually Opus ~160 kbps) instead of AAC 128 kbps. */
    private val _highQuality = MutableStateFlow(true)
    val highQuality: StateFlow<Boolean> = _highQuality.asStateFlow()

    private val _eqPreset = MutableStateFlow(EqPreset.OFF)
    val eqPreset: StateFlow<EqPreset> = _eqPreset.asStateFlow()

    /** Squeeze loud and quiet songs toward the same level. */
    private val _normalize = MutableStateFlow(false)
    val normalize: StateFlow<Boolean> = _normalize.asStateFlow()

    private val _skipSilence = MutableStateFlow(false)
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
        _playlists.value = loadPlaylists()
        _autoplayRelated.value = prefs.getBoolean("autoplay_related", true)
        _videoMode.value = prefs.getBoolean("video_mode", false)
        _carVideoUnlocked.value = prefs.getBoolean("car_video_unlocked", false)
        _highQuality.value = prefs.getBoolean("high_quality", true)
        _eqPreset.value = EqPreset.entries.firstOrNull { it.name == prefs.getString("eq_preset", null) }
            ?: EqPreset.OFF
        _normalize.value = prefs.getBoolean("normalize", false)
        _skipSilence.value = prefs.getBoolean("skip_silence", false)
    }

    // ---- Settings ----

    fun setAutoplayRelated(on: Boolean) {
        _autoplayRelated.value = on
        prefs.edit().putBoolean("autoplay_related", on).apply()
    }

    fun setVideoMode(on: Boolean) {
        _videoMode.value = on
        prefs.edit().putBoolean("video_mode", on).apply()
    }

    fun setCarVideoUnlocked(on: Boolean) {
        _carVideoUnlocked.value = on
        prefs.edit().putBoolean("car_video_unlocked", on).apply()
    }

    fun setHighQuality(on: Boolean) {
        _highQuality.value = on
        prefs.edit().putBoolean("high_quality", on).apply()
    }

    fun setEqPreset(preset: EqPreset) {
        _eqPreset.value = preset
        prefs.edit().putString("eq_preset", preset.name).apply()
    }

    fun setNormalize(on: Boolean) {
        _normalize.value = on
        prefs.edit().putBoolean("normalize", on).apply()
    }

    fun setSkipSilence(on: Boolean) {
        _skipSilence.value = on
        prefs.edit().putBoolean("skip_silence", on).apply()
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

    @Synchronized
    fun removeQuery(query: String) {
        val list = recentQueries().filterNot { it.equals(query, ignoreCase = true) }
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

/**
 * Equalizer presets. [gainDb] gives the boost (dB) at a frequency; the device's bands
 * (usually 5: 60 Hz, 230 Hz, 910 Hz, 3.6 kHz, 14 kHz) each take the value at their centre.
 */
enum class EqPreset(val label: String, val note: String) {
    OFF("Mặc định", "Nguyên bản"),
    BASS("Tăng bass", "Trống, bass dày hơn"),
    VOCAL("Giọng hát", "Lời rõ, giọng nổi"),
    CAR("Trên xe", "Bù tiếng ồn đường"),
    BRIGHT("Trong trẻo", "Sáng, chi tiết");

    fun gainDb(hz: Int): Float = when (this) {
        OFF -> 0f
        BASS -> when { hz < 120 -> 6f; hz < 400 -> 3.5f; hz < 2000 -> 0f; else -> 0.5f }
        VOCAL -> when { hz < 120 -> -2f; hz < 400 -> -0.5f; hz < 2000 -> 2.5f; hz < 6000 -> 3.5f; else -> 1f }
        CAR -> when { hz < 120 -> 4f; hz < 400 -> 1.5f; hz < 2000 -> 0f; hz < 6000 -> 2.5f; else -> 3f }
        BRIGHT -> when { hz < 120 -> 0f; hz < 400 -> -1f; hz < 2000 -> 0f; hz < 6000 -> 2.5f; else -> 4.5f }
    }
}
