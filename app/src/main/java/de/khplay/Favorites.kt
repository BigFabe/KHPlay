package de.khplay

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.jsoup.nodes.Document

// Only send the next change once KHInsider has returned the updated list.
internal class FavoriteChanges {
    private val queue = mutableStateListOf<Pair<Album, Boolean>>()
    val pending get() = queue.firstOrNull()

    fun busy(album: Album) = queue.any { it.first.url == album.url }
    fun enqueue(album: Album, add: Boolean) {
        if (!busy(album)) queue.add(album to add)
    }
    fun confirmed() {
        if (queue.isNotEmpty()) queue.removeAt(0)
    }
    fun clear() = queue.clear()
}

const val FAVORITE_ORDER = "favorite_order"
const val FAVORITE_SORT = "favorite_sort"

/** When the album was saved (epoch seconds, approximate) and KHInsider's album id. */
data class FavoriteInfo(val added: Long?, val id: Long?)

enum class FavoriteSort(val label: Int) {
    Added(R.string.sort_added), Name(R.string.sort_name), Year(R.string.sort_year), Catalog(R.string.sort_catalog)
}

private val agoPattern = Regex("""^(a|an|one|\d+)\s+(second|minute|hour|day|week|month|year)s?\s+ago$""", RegexOption.IGNORE_CASE)

/** KHInsider only shows a relative age such as "3 days ago". Returns it in seconds. */
internal fun parseAgo(text: String): Long? {
    val t = text.trim().lowercase()
    when (t) { "just now", "now", "today" -> return 0; "yesterday" -> return 86_400 }
    val m = agoPattern.matchEntire(t) ?: return null
    val n = m.groupValues[1].toLongOrNull() ?: 1
    val unit = when (m.groupValues[2].lowercase()) {
        "second" -> 1L; "minute" -> 60L; "hour" -> 3_600L; "day" -> 86_400L
        "week" -> 604_800L; "month" -> 2_592_000L; else -> 31_536_000L
    }
    return n * unit
}

internal fun releaseYear(name: String): Int? =
    Regex("""\((\d{4})\)""").findAll(name).lastOrNull()?.groupValues?.get(1)?.toInt()

internal fun parseFavoriteInfo(doc: Document, now: Long): Map<String, FavoriteInfo> =
    doc.select("td[data-added], td[data-id]").mapNotNull { cell ->
        val url = cell.selectFirst("a[href]")?.absUrl("href")?.albumUrl() ?: return@mapNotNull null
        url to FavoriteInfo(parseAgo(cell.attr("data-added"))?.let { now - it }, cell.attr("data-id").toLongOrNull())
    }.toMap()

// The site rounds ages more coarsely over time. Only use them to order new
// arrivals, retaining the server's row order when their reported ages tie.
internal fun mergeFavoriteOrder(
    albums: List<Album>, info: Map<String, FavoriteInfo>, previous: List<String>
): List<Album> {
    val remaining = albums.associateByTo(linkedMapOf()) { it.url }
    val known = previous.mapNotNull { remaining.remove(it) }
    return remaining.values.sortedByDescending { info[it.url]?.added } + known
}

internal fun sortFavorites(albums: List<Album>, info: Map<String, FavoriteInfo>, sort: FavoriteSort): List<Album> {
    val byName = compareBy<Album, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    return when (sort) {
        FavoriteSort.Name -> albums.sortedWith(byName)
        FavoriteSort.Added -> albums
        FavoriteSort.Year -> albums.sortedWith(compareByDescending<Album> { releaseYear(it.name) ?: Int.MIN_VALUE }.then(byName))
        FavoriteSort.Catalog -> albums.sortedWith(compareByDescending<Album> { info[it.url]?.id ?: Long.MIN_VALUE }.then(byName))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesPage(
    options: SharedPreferences, favorites: List<Album>?, info: Map<String, FavoriteInfo>,
    refreshing: Boolean, busy: Boolean, failed: Boolean, guest: Boolean,
    refresh: () -> Unit, signIn: () -> Unit, open: (Album) -> Unit, loader: @Composable () -> Unit
) {
    var sort by remember {
        mutableStateOf(FavoriteSort.entries.firstOrNull { it.name == options.getString(FAVORITE_SORT, null) } ?: FavoriteSort.Added)
    }
    var menu by remember { mutableStateOf(false) }
    val shown = remember(favorites, info, sort) { favorites?.let { sortFavorites(it, info, sort) } }
    val behavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val list = rememberLazyListState()
    var sorted by remember { mutableStateOf(sort) }
    LaunchedEffect(sort) {
        if (sorted != sort) { sorted = sort; list.scrollToItem(0); behavior.state.heightOffset = 0f }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().nestedScroll(behavior.nestedScrollConnection)) {
        TopAppBar(
            title = {
                Column {
                    Label(stringResource(R.string.favorites), 22)
                    if (favorites != null) Label(stringResource(R.string.count, favorites.size) + " · " + stringResource(sort.label), 13, false, quiet)
                }
            },
            actions = {
                if (favorites != null) Box {
                    Action(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort)) { menu = true }
                    DropdownMenu(menu, { menu = false }) {
                        FavoriteSort.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(stringResource(option.label)) },
                                leadingIcon = { if (option == sort) Icon(Icons.Rounded.Check, null, tint = accent) else Spacer(Modifier.size(24.dp)) },
                                onClick = {
                                    sort = option
                                    menu = false
                                    options.edit().putString(FAVORITE_SORT, option.name).apply()
                                })
                        }
                    }
                }
            },
            windowInsets = WindowInsets(0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = bg, scrolledContainerColor = bg),
            scrollBehavior = behavior
        )
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(refreshing, refresh, Modifier.fillMaxWidth().weight(1f), pull,
            enabled = !busy, threshold = 64.dp,
            indicator = {
                PullToRefreshDefaults.Indicator(state = pull, isRefreshing = refreshing, modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = panel, color = accent)
                // The WebView and access prompt must never resize or move the list.
                if (refreshing) Column(Modifier.align(Alignment.TopCenter).background(bg)) {
                    loader()
                }
            }) {
            LazyColumn(Modifier.fillMaxSize(), list, overscrollEffect = null, contentPadding = PaddingValues(bottom = 12.dp + LocalOverlayBottom.current)) {
                if (!refreshing && (failed || shown.isNullOrEmpty())) item("status") {
                    Column {
                        when {
                            failed -> TextButton(onClick = refresh, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(stringResource(R.string.retry_list))
                            }
                            favorites == null -> Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                                Label(stringResource(if (guest) R.string.sign_hint else R.string.sign_info), 16, false, quiet, 4)
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = signIn) { Text(stringResource(R.string.sign_in)) }
                            }
                            favorites.isEmpty() -> Label(stringResource(R.string.none), 14, false, quiet, mod = Modifier.padding(20.dp))
                        }
                    }
                }
                items(shown.orEmpty(), key = { it.url }) { a ->
                    Row(Modifier.fillMaxWidth().albumClick { open(a) }.padding(horizontal = 20.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Cover(a, Modifier.size(76.dp))
                        Spacer(Modifier.width(15.dp))
                        Label(a.name, 16, lines = 3, mod = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, null, tint = quiet)
                    }
                }
            }
        }
    }
}
