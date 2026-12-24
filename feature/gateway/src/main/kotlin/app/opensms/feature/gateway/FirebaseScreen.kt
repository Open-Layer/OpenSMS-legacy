package app.opensms.feature.gateway

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** To receive requests from anywhere, through a project of the user in Firebase. */
@Composable
fun FirebaseScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<FirebaseViewModel>()
    val setup by viewModel.setup.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val file by viewModel.file.collectAsStateWithLifecycle()
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::load) }
    Page(stringResource(R.string.gateway_firebase), onBack, modifier) { padding ->
        PageColumn(padding) {
            Message(stringResource(R.string.gateway_firebase_intro))
            val current = setup
            when {
                current == null -> {}

                current.project == null -> {
                    // The type of these files changes from one phone to another.
                    FirebaseStart(viewModel.packageName, file, onChoose = { launcher.launch(arrayOf("*/*")) })
                }

                else -> {
                    FirebaseUse(current, status, viewModel)
                }
            }
            Guide()
        }
    }
}

/** What to do before using it. */
@Composable
private fun FirebaseStart(
    packageName: String,
    file: FirebaseFile?,
    onChoose: () -> Unit,
) {
    val copy = rememberCopy(stringResource(R.string.gateway_firebase_package))
    var noFiles by rememberSaveable { mutableStateOf(false) }
    Group(stringResource(R.string.gateway_firebase_start), stringResource(R.string.gateway_firebase_start_detail)) {
        Option(
            title = stringResource(R.string.gateway_firebase_package),
            onClick = { copy(packageName) },
            detail = packageName,
            icon = R.drawable.ic_gateway_copy,
            onClickLabel = stringResource(R.string.gateway_copy),
        )
        Option(
            title = stringResource(R.string.gateway_firebase_file),
            onClick = {
                try {
                    onChoose()
                } catch (_: ActivityNotFoundException) {
                    noFiles = true
                }
            },
            detail = stringResource(R.string.gateway_firebase_file_detail),
            icon = R.drawable.ic_gateway_add,
        )
    }
    when {
        noFiles -> {
            Message(stringResource(R.string.gateway_firebase_no_files), error = true)
        }

        file == FirebaseFile.NotValid -> {
            Message(stringResource(R.string.gateway_firebase_not_valid), error = true)
        }

        file == FirebaseFile.OtherApp -> {
            Message(stringResource(R.string.gateway_firebase_other_app, packageName), error = true)
        }
    }
}

@Composable
private fun FirebaseUse(
    setup: FirebaseSetup,
    status: FirebaseStatus,
    actions: FirebaseActions,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    if (setup.enabled && status == FirebaseStatus.READY) setup.address?.let { PhoneAddress(it) }
    Group {
        SwitchOption(
            title = stringResource(R.string.gateway_firebase_use),
            detail = stringResource(setup.explanation(status)),
            checked = setup.enabled,
            onChange = { on -> if (on) asking = true else actions.setEnabled(false) },
            icon = R.drawable.ic_gateway_cloud,
            problem = setup.isProblem(status),
        )
    }
    Group(stringResource(R.string.gateway_firebase_project)) {
        Details {
            Detail(R.string.gateway_firebase_name, setup.project?.id.orEmpty())
            Detail(R.string.gateway_firebase_last, setup.last.text())
        }
        Option(
            title = stringResource(R.string.gateway_firebase_forget),
            onClick = { forgetting = true },
            icon = R.drawable.ic_gateway_delete,
        )
    }
    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.gateway_firebase_warning),
            text = stringResource(R.string.gateway_firebase_warning_detail),
            action = stringResource(R.string.gateway_turn_on),
            onConfirm = { actions.setEnabled(true) },
            onDismiss = { asking = false },
        )
    }
    if (forgetting) {
        ConfirmDialog(
            title = stringResource(R.string.gateway_firebase_forget_title),
            text = stringResource(R.string.gateway_firebase_forget_detail),
            action = stringResource(R.string.gateway_firebase_forget),
            onConfirm = actions::forget,
            onDismiss = { forgetting = false },
        )
    }
}

/** What the systems of the user need to find this phone. */
@Composable
private fun PhoneAddress(address: String) {
    Highlight(stringResource(R.string.gateway_firebase_address), MaterialTheme.colorScheme.primaryContainer) {
        SelectionContainer {
            Text(address, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge)
        }
        CopyAddress(address)
    }
}

@Composable
private fun Guide() {
    val browser = LocalUriHandler.current
    Group {
        Option(
            title = stringResource(R.string.gateway_docs_guide),
            onClick = { browser.open(GUIDE) },
            detail = stringResource(R.string.gateway_docs_guide_detail),
        ) { OpensOutside() }
    }
}

/** The row that leads to this screen. */
@Composable
internal fun FirebaseOption(onClick: () -> Unit) {
    val viewModel = hiltViewModel<FirebaseViewModel>()
    val setup by viewModel.setup.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val current = setup ?: return
    Option(
        title = stringResource(R.string.gateway_firebase),
        onClick = onClick,
        detail =
            stringResource(
                if (current.project == null) R.string.gateway_firebase_none else current.explanation(status),
            ),
        icon = R.drawable.ic_gateway_cloud,
        problem = current.isProblem(status),
    )
}

private fun FirebaseSetup.isProblem(status: FirebaseStatus): Boolean =
    enabled && status in setOf(FirebaseStatus.OFF, FirebaseStatus.FAILED, FirebaseStatus.NOT_AVAILABLE)

@StringRes
private fun FirebaseSetup.explanation(status: FirebaseStatus): Int =
    when {
        !enabled -> R.string.gateway_firebase_off
        status == FirebaseStatus.OFF -> R.string.gateway_firebase_api_off
        status == FirebaseStatus.CONNECTING -> R.string.gateway_firebase_connecting
        status == FirebaseStatus.NOT_AVAILABLE -> R.string.gateway_firebase_not_available
        status == FirebaseStatus.FAILED -> R.string.gateway_firebase_failed
        else -> R.string.gateway_firebase_ready
    }

@Composable
private fun FirebaseResult?.text(): String {
    if (this == null) return stringResource(R.string.gateway_firebase_last_none)
    val result =
        when (problem) {
            null -> stringResource(R.string.gateway_firebase_accepted)
            FirebaseRequests.API_OFF -> stringResource(R.string.gateway_firebase_problem_api_off)
            FirebaseRequests.UNAUTHORIZED -> stringResource(R.string.gateway_firebase_problem_key)
            FirebaseRequests.TOO_OLD -> stringResource(R.string.gateway_firebase_problem_old)
            FirebaseRequests.LOST -> stringResource(R.string.gateway_firebase_problem_lost)
            else -> stringResource(R.string.gateway_firebase_rejected, problem)
        }
    return listOf(dateOf(receivedAt), result).joinToString(SEPARATOR)
}

private const val GUIDE = "https://github.com/Open-Layer/OpenSMS/blob/main/docs/firebase-guide.md"

@Preview
@Composable
private fun FirebasePreview() {
    val actions =
        object : FirebaseActions {
            override fun setEnabled(enabled: Boolean) = Unit

            override fun forget() = Unit
        }
    val project = FirebaseProject("my-sms", "1", "2", "3")
    val setup = FirebaseSetup(enabled = true, project, address = "cXbZ0fakeAddress12345", FirebaseResult(0, null))
    PreviewPage { FirebaseUse(setup, FirebaseStatus.READY, actions) }
}
