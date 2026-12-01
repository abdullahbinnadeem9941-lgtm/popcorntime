package app.popcorntime.tv.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.popcorntime.tv.R
import app.popcorntime.tv.data.model.Title
import app.popcorntime.tv.ui.components.Backdrop
import app.popcorntime.tv.ui.components.MediaCardView
import app.popcorntime.tv.ui.theme.Safe

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    signedIn: Boolean,
    onOpen: (Int) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onSignIn: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf<Title?>(null) }

    // Focus starts on the first poster, and coming back to home returns it to what opened the
    // other screen: a header button or a card. Saved with the back stack entry.
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    val search = remember { FocusRequester() }
    val settingsButton = remember { FocusRequester() }
    val signInButton = remember { FocusRequester() }
    val card = remember { FocusRequester() }
    val content = state as? HomeUiState.Content
    LaunchedEffect(content != null) {
        if (content == null) return@LaunchedEffect
        val target = when (returnTo) {
            SEARCH -> search
            SETTINGS -> settingsButton
            SIGN_IN -> if (signedIn) search else signInButton
            else -> card
        }
        withFrameNanos { } // Let the rows lay out first: their cards are created then.
        // The target may not be on screen (a card scrolled away): fall back to Search.
        runCatching { target.requestFocus() }.onFailure { runCatching { search.requestFocus() } }
    }

    Box(Modifier.fillMaxSize()) {
        val hero = focused ?: (state as? HomeUiState.Content)?.rows?.topMovies?.firstOrNull()
        Backdrop(hero?.backdrop, Modifier.fillMaxWidth().height(360.dp))

        Column(Modifier.fillMaxSize().padding(vertical = Safe.vertical)) {
            Row(
                Modifier.padding(horizontal = Safe.horizontal),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Button(onClick = { returnTo = SEARCH; onSearch() }, modifier = Modifier.focusRequester(search)) {
                    Text(stringResource(R.string.nav_search))
                }
                Button(onClick = { returnTo = SETTINGS; onSettings() }, modifier = Modifier.focusRequester(settingsButton)) {
                    Text(stringResource(R.string.settings_title))
                }
                if (!signedIn) {
                    Button(onClick = { returnTo = SIGN_IN; onSignIn() }, modifier = Modifier.focusRequester(signInButton)) {
                        Text(stringResource(R.string.guest_sign_in))
                    }
                }
            }
            Hero(hero, Modifier.padding(horizontal = Safe.horizontal).height(180.dp))
            when (val s = state) {
                HomeUiState.Loading -> Centered { Text(stringResource(R.string.loading)) }
                HomeUiState.Error -> Centered {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.home_error), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = vm::load) { Text(stringResource(R.string.retry)) }
                    }
                }
                is HomeUiState.Content -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    contentPadding = PaddingValues(bottom = 48.dp),
                ) {
                    val rows = listOf(
                        R.string.home_top_movies to s.rows.topMovies,
                        R.string.home_top_shows to s.rows.topShows,
                        R.string.home_new_movies to s.rows.newMovies,
                        R.string.home_new_shows to s.rows.newShows,
                    )
                    // The card to focus: the one that was opened, else the first poster.
                    val opened = returnTo?.takeIf { it.startsWith(CARD) }?.removePrefix(CARD)
                    val first = rows.firstOrNull { it.second.isNotEmpty() }?.let { "${it.first}:${it.second.first().id}" }
                    val focusKey = opened ?: first
                    rows.forEach { (title, items) ->
                        item {
                            MediaRow(
                                title, items,
                                onOpen = { id -> returnTo = "$CARD$title:$id"; onOpen(id) },
                                focusId = focusKey?.takeIf { it.startsWith("$title:") }?.substringAfter(':')?.toIntOrNull(),
                                focusRequester = card,
                            ) { focused = it }
                        }
                    }
                }
            }
        }
    }
}

/** Title and overview of the focused card, over its backdrop. */
@Composable
private fun Hero(title: Title?, modifier: Modifier) {
    Column(modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.Center) {
        if (title == null) return@Column
        Text(title.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        title.year?.let { Text(it.toString(), style = MaterialTheme.typography.bodyMedium) }
        title.overview?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MediaRow(
    @StringRes title: Int,
    items: List<Title>,
    onOpen: (Int) -> Unit,
    focusId: Int?,
    focusRequester: FocusRequester,
    onFocus: (Title) -> Unit,
) {
    if (items.isEmpty()) return
    Column {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Safe.horizontal),
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Safe.horizontal),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(items, key = { it.id }) { media ->
                MediaCardView(
                    media,
                    onClick = { onOpen(media.id) },
                    onFocus = { onFocus(media) },
                    modifier = if (media.id == focusId) Modifier.focusRequester(focusRequester) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

// What opened the screen on top of home, to return focus to it.
private const val SEARCH = "search"
private const val SETTINGS = "settings"
private const val SIGN_IN = "sign-in"
private const val CARD = "card:"
