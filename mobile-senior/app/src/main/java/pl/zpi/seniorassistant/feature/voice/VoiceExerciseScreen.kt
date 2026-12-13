package pl.zpi.seniorassistant.feature.voice

import pl.zpi.seniorassistant.data.model.QualityIssue
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import pl.zpi.seniorassistant.ui.theme.seniorColors
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.components.FormErrorMessage

@Composable
fun VoiceExerciseScreen(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceExerciseViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val speaker = rememberVoiceExerciseSpeaker()
    val task = state.tasks.getOrNull(state.currentIndex)
    val instruction = task?.instruction.orEmpty()
    val context = LocalContext.current
    var micDenied by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micDenied = false
            viewModel.onStartClick()
        } else {
            micDenied = true
        }
    }

    val startWithMic: () -> Unit = {
        speaker.stop()
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            micDenied = false
            viewModel.onStartClick()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val issueMessage = (state.phase as? TaskPhase.Rejected)?.issue?.let { issue ->
        stringResource(
            when (issue) {
                QualityIssue.TOO_SHORT -> R.string.voice_quality_too_short
                QualityIssue.SILENCE -> R.string.voice_quality_silence
                QualityIssue.TOO_QUIET -> R.string.voice_quality_too_quiet
            }
        )
    }

    LaunchedEffect(issueMessage, speaker.status) {
        if (issueMessage != null) {
            speaker.speakMessage(issueMessage)
        }
    }

    LaunchedEffect(task?.recordingId, speaker.status) {
        if (task != null && state.phase == TaskPhase.ReadingInstruction) {
            speaker.speakInstruction(instruction) { viewModel.onInstructionRead() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (state.isLoading) {
            CircularProgressIndicator()
        } else if (state.loadError || task == null) {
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
            ElevatedButton(
                onClick = { viewModel.loadSession() },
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
                    text = stringResource(R.string.voice_reload),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else if (state.isExerciseFinished) {
            SuccessBanner(text = stringResource(R.string.voice_exercise_finished))
            Spacer(Modifier.height(40.dp))
            ElevatedButton(
                onClick = onFinish,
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
                    text = stringResource(R.string.voice_back_home),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            if (state.phase == TaskPhase.Completed) {
                SuccessBanner(text = stringResource(R.string.voice_task_done, state.currentIndex + 1, state.tasks.size))
                Spacer(Modifier.height(32.dp))
            } else {
                Text(
                    text = stringResource(R.string.voice_task_counter, state.currentIndex + 1, state.tasks.size),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = instruction,
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(24.dp))
                val imageRes = voiceImageRes(task.imageKey)
                if (imageRes != null) {
                    Image(
                        painter = painterResource(imageRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
            if (state.phase == TaskPhase.Running) {
                Text(
                    text = state.secondsLeft.toString(),
                    fontSize = 72.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(24.dp))
            } else if (state.phase == TaskPhase.ReadingInstruction) {
                ReadingIndicator()
                Spacer(Modifier.height(24.dp))
            }

            val elapsedSeconds = task.durationSeconds - state.secondsLeft
            val (labelRes, enabled, onClick) = when (state.phase) {
                TaskPhase.ReadingInstruction -> Triple(R.string.voice_start, false, {})
                TaskPhase.ReadyToStart -> Triple(R.string.voice_start, true, startWithMic)
                TaskPhase.Running ->
                    if (task.task == VoiceTask.CTD) {
                        Triple(
                            R.string.voice_finish,
                            elapsedSeconds >= task.minSeconds,
                            { viewModel.onFinishEarly() }
                        )
                    } else {
                        Triple(R.string.voice_start, false, {})
                    }
                TaskPhase.Completed -> Triple(R.string.voice_next, true, { viewModel.onNextTask() })
                is TaskPhase.Rejected -> Triple(R.string.voice_retry, true, startWithMic)
            }

            if (micDenied) {
                FormErrorMessage(stringResource(R.string.voice_mic_permission_denied))
                Spacer(Modifier.height(24.dp))
            }

            if (issueMessage != null) {
                FormErrorMessage(issueMessage)
                Spacer(Modifier.height(24.dp))
            }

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
                    text = stringResource(labelRes),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ReadingIndicator() {
    val transition = rememberInfiniteTransition(label = "reading")
    val iconAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "readingAlpha"
    )
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(24.dp)
                .size(56.dp)
                .alpha(iconAlpha)
        )
    }
}

@Composable
private fun SuccessBanner(text: String) {
    val scale = remember { Animatable(0.5f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
        )
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .background(MaterialTheme.seniorColors.green.soft)
                .border(4.dp, MaterialTheme.seniorColors.green.strong, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.seniorColors.green.strong,
                modifier = Modifier.size(84.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = text,
            fontSize = 32.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.seniorColors.green.strong,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}
