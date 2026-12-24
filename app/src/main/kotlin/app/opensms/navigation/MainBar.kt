package app.opensms.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import app.opensms.R

private enum class MainScreen(
    val destination: NavKey,
    @param:StringRes val title: Int,
    @param:DrawableRes val icon: Int,
) {
    MESSAGES(Conversations, R.string.main_messages, R.drawable.ic_chat),
    API(Gateway, R.string.main_api, R.drawable.ic_api),
    SETTINGS(Settings, R.string.main_settings, R.drawable.ic_settings),
}

/** The main screens of the app. The other screens do not have it, but a button to go back. */
@Composable
internal fun MainBar(
    current: NavKey,
    onChoose: (NavKey) -> Unit,
) {
    NavigationBar {
        MainScreen.entries.forEach { screen ->
            NavigationBarItem(
                selected = screen.destination == current,
                onClick = { onChoose(screen.destination) },
                // The label already says it.
                icon = { Icon(painterResource(screen.icon), contentDescription = null) },
                label = { Text(stringResource(screen.title)) },
            )
        }
    }
}
