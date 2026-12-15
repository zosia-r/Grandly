package pl.zpi.seniorassistant.feature.voice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.components.FormErrorMessage
import pl.zpi.seniorassistant.ui.theme.seniorColors

@Composable
fun VoiceEntryScreen(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceGateViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    when (state.step) {
        VoiceGateStep.EXERCISE -> VoiceExerciseScreen(
            onFinish = onExit,
            modifier = modifier,
            viewModel = hiltViewModel(key = "voice_exercise_${state.exerciseRun}")
        )

        VoiceGateStep.LOADING -> CenteredColumn(modifier) {
            CircularProgressIndicator()
        }

        VoiceGateStep.LOAD_ERROR -> CenteredColumn(modifier) {
            Text(
                text = stringResource(R.string.voice_load_error),
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Spacer(Modifier.height(24.dp))
            BigButton(
                text = stringResource(R.string.voice_reload),
                onClick = viewModel::load
            )
        }

        VoiceGateStep.CONSENT -> ConsentContent(
            state = state,
            onCheckedChange = viewModel::onConsentCheckedChange,
            onAccept = viewModel::onAcceptClick,
            onDecline = onExit,
            modifier = modifier
        )

        VoiceGateStep.UNAVAILABLE -> CenteredColumn(modifier) {
            Text(
                text = stringResource(R.string.voice_unavailable),
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            state.nextWindowText?.let { next ->
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.voice_unavailable_next, next),
                    fontSize = 22.sp,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(32.dp))
            BigButton(
                text = stringResource(R.string.voice_back_home),
                onClick = onExit
            )
        }

        VoiceGateStep.HUB -> HubContent(
            state = state,
            onStart = viewModel::onStartExerciseClick,
            onWithdraw = viewModel::onWithdrawClick,
            onWithdrawConfirm = viewModel::onWithdrawConfirm,
            onWithdrawDismiss = viewModel::onWithdrawDismiss,
            modifier = modifier
        )
    }
}

@Composable
internal fun ConsentContent(
    state: VoiceGateUiState,
    onCheckedChange: (Boolean) -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.voice_consent_title),
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (state.withdrawnNotice) {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.seniorColors.green.soft),
                    border = BorderStroke(2.dp, MaterialTheme.seniorColors.green.strong)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.seniorColors.green.strong,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.voice_consent_withdrawn_notice),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.seniorColors.green.strong,
                            lineHeight = 24.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.seniorColors.amber.soft)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.seniorColors.amber.strong,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.voice_consent_not_diagnostic),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 24.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.voice_consent_card_title),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    ConsentStep(stepNumber = "1", text = stringResource(R.string.voice_consent_what))
                    ConsentStep(stepNumber = "2", text = stringResource(R.string.voice_consent_who))
                    ConsentStep(stepNumber = "3", text = stringResource(R.string.voice_consent_how_long))
                    ConsentStep(stepNumber = "4", text = stringResource(R.string.voice_consent_voluntary))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .toggleable(
                                value = state.consentChecked,
                                role = Role.Checkbox,
                                enabled = !state.isBusy,
                                onValueChange = onCheckedChange
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = state.consentChecked, onCheckedChange = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.voice_consent_checkbox),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 24.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (state.actionError) {
                FormErrorMessage(stringResource(R.string.voice_action_error))
                Spacer(modifier = Modifier.height(16.dp))
            }

            ElevatedButton(
                onClick = onAccept,
                enabled = state.consentChecked && !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = stringResource(R.string.voice_consent_accept),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            ElevatedButton(
                onClick = onDecline,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text(
                    text = stringResource(R.string.voice_consent_decline),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun ConsentStep(
    stepNumber: String,
    text: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stepNumber,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 24.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun HubContent(
    state: VoiceGateUiState,
    onStart: () -> Unit,
    onWithdraw: () -> Unit,
    onWithdrawConfirm: () -> Unit,
    onWithdrawDismiss: () -> Unit,
    modifier: Modifier
) {
    CenteredColumn(modifier) {
        Text(
            text = stringResource(R.string.voice_hub_title),
            fontSize = 32.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.voice_hub_description),
            fontSize = 24.sp,
            lineHeight = 32.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(32.dp))
        if (state.actionError) {
            FormErrorMessage(stringResource(R.string.voice_action_error))
            Spacer(Modifier.height(16.dp))
        }
        BigButton(
            text = stringResource(R.string.voice_hub_start),
            onClick = onStart,
            enabled = !state.isBusy
        )
        Spacer(Modifier.height(16.dp))
        TextButton(
            onClick = onWithdraw,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
        ) {
            Text(
                text = stringResource(R.string.voice_withdraw),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (state.showWithdrawDialog) {
        AlertDialog(
            onDismissRequest = onWithdrawDismiss,
            title = { Text(stringResource(R.string.voice_withdraw_dialog_title), fontSize = 26.sp) },
            text = { Text(stringResource(R.string.voice_withdraw_dialog_text), fontSize = 20.sp, lineHeight = 28.sp) },
            confirmButton = {
                TextButton(
                    onClick = onWithdrawConfirm,
                    modifier = Modifier.heightIn(min = 64.dp)
                ) {
                    Text(stringResource(R.string.voice_withdraw_confirm), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onWithdrawDismiss,
                    modifier = Modifier.heightIn(min = 64.dp)
                ) {
                    Text(stringResource(R.string.voice_cancel), fontSize = 22.sp)
                }
            }
        )
    }
}

@Composable
private fun CenteredColumn(
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
    }
}

@Composable
private fun BigButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    ElevatedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 100.dp),
        shape = RoundedCornerShape(32.dp),
        colors = ButtonDefaults.elevatedButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Text(
            text = text,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
