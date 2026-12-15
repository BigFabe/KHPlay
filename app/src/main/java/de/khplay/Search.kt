package de.khplay

import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONArray
import kotlin.random.Random

private const val SEARCHES = "searches"
private const val LIVE_DELAY = 650L
internal const val LIVE_MIN = 3

/** Most recent first, case-insensitive duplicates removed, bounded. */
internal fun addSearch(searches: List<String>, query: String, limit: Int = 8): List<String> {
    val q = query.trim()
    if (q.isEmpty()) return searches
    return (listOf(q) + searches.filterNot { it.equals(q, true) }).take(limit)
}

/** A shuffled selection from KHInsider's public lists, preferring albums the user hasn't met yet. */
internal fun browseAlbums(
    feeds: Map<Feed,List<Album>>, samples: Map<String,AlbumDetails>, familiar: Set<String>, seed: Long, size: Int = 24
): List<Album> {
    val related = samples.values.flatMap { it.related }
    val pool = (feeds.values.flatten() + related).distinctBy { it.url }.filter { it.cover.isNotBlank() || it.url in samples }
    val (fresh, known) = pool.partition { it.url !in familiar }
    return (fresh.shuffled(Random(seed)) + known.shuffled(Random(seed + 1))).take(size)
}

@Stable
internal class SearchState(private val prefs: SharedPreferences) {
    var query by mutableStateOf("")
    /** The query KHInsider is asked for, and whether the user submitted it (opens a direct hit). */
    var submitted by mutableStateOf("")
        private set
    var explicit by mutableStateOf(false)
        private set
    var results by mutableStateOf<List<Album>?>(null)
    var recent by mutableStateOf(read())
        private set
    var browseSeed by mutableLongStateOf(System.nanoTime())
    var roll by mutableIntStateOf(0)
    var rolling by mutableStateOf(false)
    var failed by mutableStateOf(false)

    private fun read(): List<String> = runCatching {
        val data = JSONArray(prefs.getString(SEARCHES, "[]"))
        List(data.length()) { data.getString(it) }
    }.getOrDefault(emptyList())

    fun remember(q: String) {
        recent = addSearch(recent, q)
        prefs.edit().putString(SEARCHES, JSONArray(recent).toString()).apply()
    }

    fun clearRecent() {
        recent = emptyList()
        prefs.edit().remove(SEARCHES).apply()
    }

    fun edit(text: String) {
        query = text
        if (!text.trim().equals(submitted, true)) { submitted = ""; results = null; failed = false }
    }

    fun submit(q: String = query, direct: Boolean = true) {
        val text = q.trim()
        if (text.isEmpty()) return
        query = q
        if (direct) remember(text)
        if (text.equals(submitted, true) && results != null) { explicit = direct; return }
        submitted = text
        explicit = direct
        results = null
        failed = false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchPage(
    state: SearchState, grid: LazyGridState, local: List<Album>, browse: List<Album>,
    open: (Album) -> Unit, received: (AlbumDetails) -> Unit
) {
    val focus = LocalFocusManager.current
    fun openResult(a: Album) {
        if (state.query.isNotBlank()) state.remember(state.query)
        open(a)
    }
    // Ask KHInsider while typing, once the input has settled.
    LaunchedEffect(state.query) {
        val text = state.query.trim()
        if (text.length < LIVE_MIN || text.equals(state.submitted, true)) return@LaunchedEffect
        delay(LIVE_DELAY)
        state.submit(state.query, direct = false)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Heading(stringResource(R.string.search)) }
            FilledTonalButton(onClick = { state.roll++; state.rolling = true }, enabled = !state.rolling) {
                if (state.rolling) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Casino, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Label(stringResource(R.string.random_album), 14, color = accent)
            }
        }
        if (state.rolling) key(state.roll) {
            Lookup("$BASE/random-album?n=${state.roll}", background = true, onFailure = {
                state.rolling = false
                state.failed = true
            }) { doc ->
                state.rolling = false
                val url = doc.location().albumUrl()
                if (url.startsWith("$BASE/game-soundtracks/album/")) {
                    val a = Album(doc.selectFirst("h2")?.text() ?: "", url).withCoverFrom(doc)
                    received(parseDetails(doc, a))
                    open(a)
                } else state.failed = true
            }
        }
        OutlinedTextField(state.query, state::edit, Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            shape = RoundedCornerShape(22.dp), singleLine = true,
            placeholder = { Label(stringResource(R.string.search_label), 16, false, quiet) },
            leadingIcon = {
                if (state.query.isBlank()) Icon(Icons.Rounded.Search, null, tint = quiet)
                else Action(Icons.Rounded.Search, stringResource(R.string.submit), tint = accent) {
                    focus.clearFocus()
                    state.submit()
                }
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) Action(Icons.Rounded.Close, stringResource(R.string.clear_search)) { state.edit("") }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); state.submit() }))
        Spacer(Modifier.height(8.dp))
        val submitted = state.submitted
        if (submitted.isNotBlank() && state.results == null && !state.failed) key(submitted) {
            Lookup("$BASE/search?search=" + Uri.encode(submitted), background = !state.explicit,
                onFailure = if (state.explicit) null else ({ state.failed = true })) { doc ->
                val url = doc.location().albumUrl()
                if (url.startsWith("$BASE/game-soundtracks/album/")) {
                    val a = Album(doc.selectFirst("h2")?.text() ?: submitted, url).withCoverFrom(doc)
                    received(parseDetails(doc, a))
                    state.results = listOf(a)
                    if (state.explicit) open(a)
                } else state.results = parseAlbums(doc)
            }
            if (!state.explicit) LoadingBar(Modifier.padding(horizontal = 22.dp).height(2.dp))
        }
        if (state.failed && !state.rolling) TextButton(onClick = { state.failed = false; if (state.query.isNotBlank()) state.submit() },
            modifier = Modifier.padding(horizontal = 12.dp)) { Text(stringResource(R.string.connection_error)) }

        val typing = state.query.isNotBlank()
        // Results and browsing are different lists: start each at the top.
        LaunchedEffect(typing) { grid.scrollToItem(0) }
        val shown = if (typing) (state.results.orEmpty() + local).distinctBy { it.url } else emptyList()
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + LocalOverlayBottom.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
            if (typing) {
                if (state.query.trim().length < LIVE_MIN && submitted.isBlank() && !state.failed) {
                    item(span = full) {
                        Label(pluralStringResource(R.plurals.search_short, LIVE_MIN, LIVE_MIN), 14, false, quiet, Int.MAX_VALUE,
                            Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
                    }
                }
                if (shown.isEmpty() && state.results != null) item(span = full) { Heading(stringResource(R.string.none)) }
                items(shown, key = { "r" + it.url }, span = { full() }) { a ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).albumClick { openResult(a) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Cover(a, Modifier.size(60.dp))
                        Spacer(Modifier.width(14.dp))
                        Label(a.name, 16, lines = 3, mod = Modifier.weight(1f))
                    }
                }
            } else {
                if (state.recent.isNotEmpty()) {
                    item(span = full, key = "recent") {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Label(stringResource(R.string.recent_searches), 18, mod = Modifier.weight(1f).padding(start = 4.dp))
                                TextButton(onClick = state::clearRecent) { Label(stringResource(R.string.clear), 14, color = accent) }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.recent.forEach { q ->
                                    AssistChip(onClick = { focus.clearFocus(); state.submit(q) },
                                        label = { Label(q, 14, false) },
                                        leadingIcon = { Icon(Icons.Rounded.History, null, Modifier.size(16.dp)) })
                                }
                            }
                        }
                    }
                }
                if (browse.isNotEmpty()) item(span = full, key = "browse") {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Label(stringResource(R.string.browse), 18, mod = Modifier.weight(1f).padding(start = 4.dp))
                        TextButton(onClick = { state.browseSeed++ }) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Label(stringResource(R.string.remix), 14, color = accent)
                        }
                    }
                }
                items(browse, key = { "b" + it.url }) { a ->
                    Column(Modifier.clip(RoundedCornerShape(14.dp)).albumClick { open(a) }.padding(bottom = 10.dp)) {
                        Cover(a, Modifier.fillMaxWidth().aspectRatio(1f))
                        Spacer(Modifier.height(7.dp))
                        Label(a.name, 14, lines = 2)
                    }
                }
            }
        }
    }
}
