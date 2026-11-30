package pl.zpi.seniorassistant.feature.start.sms

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.theme.seniorColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsComposer(
    messageText: String,
    onMessageChange: (String) -> Unit,
    canSend: Boolean,
    selectedImages: List<Uri>,
    onPickImageClick: () -> Unit,
    onRemoveImageClick: (Uri) -> Unit,
    onDictateClick: () -> Unit,
    onSendClick: () -> Unit
) {
    if (selectedImages.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(selectedImages, key = { it.toString() }) { uri ->
                SelectedImagePreview(uri = uri, onRemoveClick = { onRemoveImageClick(uri) })
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp, max = 92.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        TextField(
            value = messageText,
            onValueChange = onMessageChange,
            placeholder = {
                Text(
                    stringResource(R.string.hint_type_message),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 16.sp
                )
            },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
            textStyle = LocalTextStyle.current.copy(fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            )
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SmsActionButton(
            icon = Icons.Default.AddPhotoAlternate,
            label = stringResource(R.string.btn_add_photo),
            containerColor = MaterialTheme.colorScheme.primary,
            onClick = onPickImageClick,
            modifier = Modifier.weight(1f)
        )

        SmsActionButton(
            icon = Icons.Default.Mic,
            label = stringResource(R.string.btn_dictate),
            containerColor = MaterialTheme.colorScheme.primary,
            onClick = onDictateClick,
            modifier = Modifier.weight(1f)
        )

        SmsActionButton(
            icon = Icons.Default.Send,
            label = stringResource(R.string.btn_send),
            containerColor = if (canSend) MaterialTheme.seniorColors.green.strong else MaterialTheme.seniorColors.gray.solid,
            onClick = { if (canSend) onSendClick() },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SelectedImagePreview(uri: Uri, onRemoveClick: () -> Unit) {
    Box {
        AsyncImage(
            model = uri,
            contentDescription = stringResource(R.string.mms_photo_spoken),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(112.dp)
                .clip(RoundedCornerShape(16.dp))
        )
        FilledIconButton(
            onClick = onRemoveClick,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(48.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.remove_photo),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun SmsActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.elevatedButtonColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                label,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
