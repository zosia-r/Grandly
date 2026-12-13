package pl.zpi.seniorassistant.feature.start.sms

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.MessageStatus
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.ui.theme.seniorColors

@Composable
fun SmsConversation(
    contactName: String,
    messages: List<SmsMessage>,
    isLoading: Boolean,
    listState: LazyListState,
    speakingId: String?,
    onMessageClick: (SmsMessage) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (messages.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.sms_no_messages_prompt, contactName),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.key }) { msg ->
                    SmsBubble(
                        message = msg,
                        isSpeaking = speakingId == msg.key,
                        onClick = { onMessageClick(msg) }
                    )
                }
            }
        }
    }
}

@Composable
fun SmsBubble(message: SmsMessage, isSpeaking: Boolean = false, onClick: () -> Unit = {}) {
    val isFromMe = message.isFromMe
    val directionLabel = stringResource(if (isFromMe) R.string.sms_sent else R.string.sms_received)
    val bubbleColor = if (isSpeaking) MaterialTheme.seniorColors.amber.soft else if (isFromMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val textColor = if (isSpeaking) MaterialTheme.colorScheme.onSurface else if (isFromMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        ElevatedCard(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .semantics { stateDescription = directionLabel }
                .border(
                    width = if (isFromMe) 0.dp else 2.dp,
                    color = if (isFromMe) Color.Transparent else MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(20.dp)
                )
                .clip(RoundedCornerShape(20.dp))
                .clickable(
                    onClickLabel = stringResource(R.string.read_mesage),
                    role = Role.Button,
                    onClick = onClick
                ),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = bubbleColor),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                message.attachments.forEach { attachment ->
                    AsyncImage(
                        model = attachment.uri,
                        contentDescription = stringResource(R.string.mms_photo_spoken),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .widthIn(max = 240.dp)
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (isSpeaking || message.body.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSpeaking) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        if (message.body.isNotBlank()) {
                            Text(
                                text = message.body,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                lineHeight = 26.sp
                            )
                        }
                    }
                }

                MessageStatusLabel(status = message.status, color = textColor)
            }
        }
    }
}

@Composable
private fun MessageStatusLabel(status: MessageStatus, color: Color) {
    if (status != MessageStatus.FAILED) return
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.mms_failed),
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = color
    )
}
