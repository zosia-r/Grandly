package pl.zpi.seniorassistant.feature.start

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.designsystem.SeniorActionCard
import androidx.compose.material3.MaterialTheme
import pl.zpi.seniorassistant.ui.theme.seniorColors

@Composable
fun StartScreen(
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit,
    onPhotosClick: () -> Unit,
    onSosClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StartViewModel = hiltViewModel()
) {
    val seniorName by viewModel.seniorName.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        seniorName?.let { name ->
            Text(
                text = name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        Text(
            text = stringResource(id = R.string.title_communication),
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SeniorActionCard(
                title = stringResource(id = R.string.btn_call),
                icon = Icons.Default.Call,
                iconTint = MaterialTheme.seniorColors.green.strong,
                onClick = onCallClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            SeniorActionCard(
                title = stringResource(id = R.string.btn_sms),
                icon = Icons.Default.Email,
                iconTint = MaterialTheme.colorScheme.primary,
                onClick = onSmsClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        SeniorActionCard(
            title = stringResource(id = R.string.btn_photos),
            icon = Icons.Default.PhotoCamera,
            iconTint = MaterialTheme.colorScheme.secondary,
            onClick = onPhotosClick,
            modifier = Modifier.fillMaxWidth().weight(0.5f)
        )
        Spacer(modifier = Modifier.height(16.dp))

        SeniorActionCard(
            title = stringResource(id = R.string.btn_sos),
            icon = Icons.Default.Warning,
            iconTint = MaterialTheme.seniorColors.red.strong,
            onClick = onSosClick,
            containerColor = MaterialTheme.seniorColors.red.soft,
            borderColor = MaterialTheme.seniorColors.red.strong,
            modifier = Modifier.fillMaxWidth().weight(0.5f)
        )
    }
}