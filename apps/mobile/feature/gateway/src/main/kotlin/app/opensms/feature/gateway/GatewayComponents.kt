package app.opensms.feature.gateway

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A screen with its title, which the user can close. */
@Composable
internal fun Page(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) = PageLayout(
    title = { Text(title) },
    modifier = modifier,
    navigation = {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_gateway_back), stringResource(R.string.gateway_back))
        }
    },
    content = content,
)

/** @param bar the main one of the app, because this screen is one of its options. */
@Composable
internal fun MainPage(
    title: String,
    bar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) = PageLayout(
    title = {
        // In line with the titles of the groups.
        Text(title, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.headlineMedium)
    },
    modifier = modifier,
    bar = bar,
    content = content,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageLayout(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigation: @Composable () -> Unit = {},
    bar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val background = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = title,
                navigationIcon = navigation,
                colors = TopAppBarDefaults.topAppBarColors(background, background),
            )
        },
        bottomBar = bar,
        containerColor = background,
        content = content,
    )
}

/** The content of a screen that is not a long list. */
@Composable
internal fun PageColumn(
    padding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier =
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(bottom = 24.dp),
    content = content,
)

/** The title of a group of options. */
@Composable
internal fun Section(title: String) {
    Text(
        text = title,
        modifier = Modifier.semantics { heading() }.padding(start = 32.dp, top = 16.dp, end = 32.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** @param indent less than in the rest of the screen if it is inside a row. */
@Composable
internal fun Message(
    text: String,
    error: Boolean = false,
    indent: Dp = 32.dp,
) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = indent, vertical = 8.dp),
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** The details of something, and what the user can do with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() }.padding(horizontal = 32.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            content()
        }
    }
}

/**
 * A list that reads more elements when the user reaches its end.
 *
 * @param items `null` while they load.
 * @param onMore receives how many elements it has now.
 */
@Composable
internal fun <T> GrowingList(
    items: List<T>?,
    key: (T) -> Any,
    onMore: (Int) -> Unit,
    padding: PaddingValues,
    header: @Composable () -> Unit,
    content: @Composable (T) -> Unit,
) {
    val shown = items.orEmpty()
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { header() }
        itemsIndexed(shown, key = { _, item -> key(item) }) { index, item ->
            // It looks like a group, although it can be too long to be one.
            val top = if (index == 0) GROUP_CORNER else ROW_CORNER
            val bottom = if (index == shown.lastIndex) GROUP_CORNER else ROW_CORNER
            Box(
                Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = ROW_GAP)
                    .clip(RoundedCornerShape(top, top, bottom, bottom)),
            ) { content(item) }
            if (index == shown.lastIndex) LaunchedEffect(shown.size) { onMore(shown.size) }
        }
    }
}

/** The background of a screen, for the previews of its groups. */
@Composable
internal fun PreviewPage(content: @Composable ColumnScope.() -> Unit) =
    MaterialTheme {
        Column(
            Modifier.background(MaterialTheme.colorScheme.surfaceContainer).padding(bottom = 24.dp),
            content = content,
        )
    }
