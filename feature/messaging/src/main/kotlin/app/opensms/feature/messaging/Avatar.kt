package app.opensms.feature.messaging

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.opensms.core.model.SimCard

/** The initial of a contact, or a figure for the numbers without a name. Each one always has the same color. */
@Composable
internal fun Avatar(
    name: String?,
    key: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors =
        listOf(
            scheme.primaryContainer to scheme.onPrimaryContainer,
            scheme.secondaryContainer to scheme.onSecondaryContainer,
            scheme.tertiaryContainer to scheme.onTertiaryContainer,
        )
    val (background, content) = colors[key.hashCode().mod(colors.size)]
    val initial = name?.firstOrNull { it.isLetter() }?.uppercase()
    Box(
        // The name is next to it, so a screen reader must not read it twice.
        modifier = modifier.size(44.dp).background(background, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (initial != null) {
            Text(initial, color = content, style = MaterialTheme.typography.titleMedium)
        } else {
            Icon(painterResource(R.drawable.ic_person), contentDescription = null, tint = content)
        }
    }
}

/** The number of the SIM of a message, as it is next to the slot. */
@Composable
internal fun SimBadge(
    sim: SimCard,
    modifier: Modifier = Modifier,
) {
    val label = sim.label()
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = (sim.slot + 1).toString(),
        modifier =
            modifier
                .clearAndSetSemantics { contentDescription = label }
                .border(1.dp, color, RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp),
        color = color,
        style = MaterialTheme.typography.labelSmall,
    )
}

/** For example, "SIM 1 · Carrier". The number is the one that the phone has next to the slot. */
@Composable
internal fun SimCard.label(): String {
    val number = stringResource(R.string.sim_number, slot + 1)
    return if (name.isBlank() || name == number) number else "$number · $name"
}
