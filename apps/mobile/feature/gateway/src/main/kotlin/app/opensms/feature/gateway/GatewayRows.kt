package app.opensms.feature.gateway

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat

/**
 * Rows that go together.
 *
 * @param note something to know about them, below.
 */
@Composable
internal fun Group(
    title: String? = null,
    note: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (title != null) Section(title)
    Column(
        modifier =
            Modifier
                .padding(start = 16.dp, top = if (title == null) 16.dp else 0.dp, end = 16.dp)
                .clip(RoundedCornerShape(GROUP_CORNER)),
        verticalArrangement = Arrangement.spacedBy(ROW_GAP),
        content = content,
    )
    if (note != null) Message(note)
}

/**
 * A row of a [Group].
 *
 * @param modifier what happens when the user touches it.
 * @param problem whether the detail says that something is wrong.
 * @param width the complete line, unless the row shares it.
 * @param titleLines the most that a long title can use.
 * @param accent whether the title stands out, because it adds something.
 */
@Composable
internal fun Item(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    @DrawableRes icon: Int? = null,
    problem: Boolean = false,
    width: Modifier = Modifier.fillMaxWidth(),
    titleLines: Int = Int.MAX_VALUE,
    accent: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            width
                .clip(RoundedCornerShape(ROW_CORNER))
                .background(colors.surfaceBright)
                .then(modifier)
                .semantics(mergeDescendants = true) {}
                .heightIn(min = 68.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon !=
            null
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = if (accent) colors.primary else colors.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (accent) colors.primary else colors.onSurface,
                overflow = TextOverflow.Ellipsis,
                maxLines = titleLines,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    color = if (problem) colors.error else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        trailing()
    }
}

@Composable
internal fun Option(
    title: String,
    onClick: () -> Unit,
    detail: String? = null,
    @DrawableRes icon: Int? = null,
    problem: Boolean = false,
    onClickLabel: String? = null,
    titleLines: Int = Int.MAX_VALUE,
    accent: Boolean = false,
    trailing: @Composable () -> Unit = {},
) = Item(
    title = title,
    modifier = Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick),
    detail = detail,
    icon = icon,
    problem = problem,
    titleLines = titleLines,
    accent = accent,
    trailing = trailing,
)

/** Something to read, which does nothing when the user touches it. */
@Composable
internal fun Fact(
    title: String,
    detail: String,
) = Item(title, detail = detail)

@Composable
internal fun SwitchOption(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    @DrawableRes icon: Int? = null,
    problem: Boolean = false,
) = Item(
    title = title,
    modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
    detail = detail,
    icon = icon,
    problem = problem,
    // The whole row is the switch.
    trailing = { Switch(checked, onCheckedChange = null) },
)

/** What the user chose, at the end of its row. */
@Composable
internal fun Value(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
}

/** At the end of a row that opens the settings of Android. */
@Composable
internal fun OpensOutside() {
    Icon(
        painter = painterResource(R.drawable.ic_gateway_open),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.outline,
    )
}

/** One row of a [Group] for several [Detail]. */
@Composable
internal fun Details(content: @Composable ColumnScope.() -> Unit) =
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ROW_CORNER))
                .background(MaterialTheme.colorScheme.surfaceBright)
                .padding(vertical = 8.dp),
        content = content,
    )

/** One fact, with its name. */
@Composable
internal fun Detail(
    @StringRes name: Int,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(name),
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(value, Modifier.weight(2f), style = MaterialTheme.typography.bodyMedium)
    }
}

/** How many there are of something, inside [Details]. */
@Composable
internal fun Count(
    name: String,
    count: Int,
    problem: Boolean,
) {
    val color = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier =
            Modifier
                .semantics(mergeDescendants = true) {}
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = NumberFormat.getIntegerInstance().format(count),
            color = color,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

internal val GROUP_CORNER = 20.dp
internal val ROW_CORNER = 4.dp
internal val ROW_GAP = 2.dp
