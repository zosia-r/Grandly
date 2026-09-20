package pl.zpi.seniorassistant.feature.start

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.modifier.modifierLocalConsumer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.designsystem.SeniorActionCard

@Composable
fun StartScreen(
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit,
    onPhotosClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(id = R.string.title_communication),
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF003366)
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
                iconTint = Color(0xFF4CAF50),
                onClick = onCallClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            SeniorActionCard(
                title = stringResource(id = R.string.btn_sms),
                icon = Icons.Default.Email,
                iconTint = Color(0xFF2196F3),
                onClick = onSmsClick,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        SeniorActionCard(
            title = stringResource(id = R.string.btn_photos),
            icon = Icons.Default.PhotoCamera,
            iconTint = Color(0xFF9C27B0),
            onClick = onPhotosClick,
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}