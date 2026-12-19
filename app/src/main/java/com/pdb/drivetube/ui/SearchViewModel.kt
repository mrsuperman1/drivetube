package com.pdb.drivetube.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdb.drivetube.data.Library
import com.pdb.drivetube.data.SearchSource
import com.pdb.drivetube.data.Song
import com.pdb.drivetube.data.YouTubeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler

class SearchViewModel : ViewModel() {

    var query by mutableStateOf("")
        private set
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set
    /** Past searches, newest first (kept on the device by [Library]). */
    var recent by mutableStateOf(Library.recentQueries())
        private set
    /** True while the user is typing: the suggestion list replaces the results. */
    var showSuggestions by mutableStateOf(false)
        private set
    var source by mutableStateOf(SearchSource.YOUTUBE)
        private set

    var results by mutableStateOf<List<Song>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var correction by mutableStateOf<Pair<String, Boolean>?>(null) // text, corrected?
        private set
    var submittedQuery by mutableStateOf("")
        private set

    private var handler: SearchQueryHandler? = null
    private var nextPage: Page? = null
    private var suggestJob: Job? = null
    private var searchJob: Job? = null

    fun onQueryChange(text: String) {
        query = text
        showSuggestions = true
        suggestJob?.cancel()
        if (text.isBlank()) {
            suggestions = emptyList()
            return
        }
        suggestJob = viewModelScope.launch {
            delay(200) // debounce like YouTube's search box
            suggestions = try {
                YouTubeRepository.suggestions(text)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    /** What the list under the box shows: matching past searches first, then YouTube's. */
    val suggestionItems: List<Suggestion>
        get() {
            val q = query.trim()
            val past = if (q.isEmpty()) recent
            else recent.filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }.take(4)
            val seen = past.mapTo(HashSet()) { it.lowercase() }
            val live = if (q.isEmpty()) emptyList() else suggestions.filter { it.lowercase() !in seen }
            return past.map { Suggestion(it, recent = true) } + live.map { Suggestion(it, recent = false) }
        }

    fun removeRecent(text: String) {
        Library.removeQuery(text)
        recent = Library.recentQueries()
    }

    fun onFocusSearch() {
        if (query.isNotEmpty()) onQueryChange(query) else showSuggestions = true
    }

    fun hideSuggestions() {
        showSuggestions = false
    }

    fun changeSource(newSource: SearchSource) {
        if (newSource == source) return
        source = newSource
        if (submittedQuery.isNotBlank()) search(submittedQuery)
    }

    fun search(text: String = query) {
        val q = text.trim()
        if (q.isEmpty()) return
        query = q
        submittedQuery = q
        Library.addQuery(q)
        recent = Library.recentQueries()
        showSuggestions = false
        suggestJob?.cancel()
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            loading = true
            error = null
            correction = null
            results = emptyList()
            try {
                val res = YouTubeRepository.search(q, source)
                results = res.songs
                handler = res.handler
                nextPage = res.nextPage
                correction = res.suggestion?.let { it to res.corrected }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                loading = false
            }
        }
    }

    fun loadMore() {
        val h = handler ?: return
        val page = nextPage ?: return
        if (loadingMore || loading) return
        loadingMore = true
        viewModelScope.launch {
            try {
                val (more, next) = YouTubeRepository.more(h, page)
                val known = results.mapTo(HashSet()) { it.url }
                results = results + more.filter { it.url !in known }
                nextPage = next
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                nextPage = null // stop retrying endlessly while scrolling
            } finally {
                loadingMore = false
            }
        }
    }
}

data class Suggestion(val text: String, val recent: Boolean)
