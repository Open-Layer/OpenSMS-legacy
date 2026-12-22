package app.opensms.feature.gateway

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.opensms.core.messaging.SendLimitSettings
import app.opensms.core.messaging.SendLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** How much the clients of the API can send. */
@Composable
fun SendLimitsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<SendLimitsViewModel>()
    val limits by viewModel.limits.collectAsStateWithLifecycle()
    SendLimitsLayout(limits, viewModel::update, onBack, modifier)
}

@HiltViewModel
internal class SendLimitsViewModel
    @Inject
    constructor(
        private val settings: SendLimitSettings,
    ) : ViewModel() {
        val limits: StateFlow<SendLimits> = settings.limits

        fun update(limits: SendLimits) = settings.update { limits }
    }

private enum class Limit(
    @param:StringRes val title: Int,
    val value: (SendLimits) -> Int,
    val change: SendLimits.(Int) -> SendLimits,
) {
    SIM(R.string.gateway_limit_sim, { it.sim }, { copy(sim = it) }),
    SIM_DAY(R.string.gateway_limit_day, { it.simDay }, { copy(simDay = it) }),
    RECIPIENT(R.string.gateway_limit_recipient, { it.recipient }, { copy(recipient = it) }),
}

@Composable
private fun SendLimitsLayout(
    limits: SendLimits,
    onChange: (SendLimits) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by rememberSaveable { mutableStateOf<Limit?>(null) }
    Page(stringResource(R.string.gateway_limits), onBack, modifier) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            Message(stringResource(R.string.gateway_limits_explanation))
            Limit.entries.forEach { limit ->
                val value = limit.value(limits)
                Option(
                    title = stringResource(limit.title),
                    detail = pluralStringResource(R.plurals.gateway_sms, value, value),
                    onClick = { editing = limit },
                )
            }
            SwitchOption(
                title = stringResource(R.string.gateway_special),
                detail = stringResource(R.string.gateway_special_detail),
                checked = limits.specialNumbers,
                onChange = { onChange(limits.copy(specialNumbers = it)) },
            )
        }
    }
    editing?.let { limit ->
        NumberDialog(
            title = stringResource(limit.title),
            value = limit.value(limits),
            range = SendLimits.RANGE,
            onChange = { onChange(limit.change(limits, it)) },
            onDismiss = { editing = null },
        )
    }
}

@Preview
@Composable
private fun SendLimitsPreview() {
    MaterialTheme { SendLimitsLayout(SendLimits(), onChange = {}, onBack = {}) }
}
