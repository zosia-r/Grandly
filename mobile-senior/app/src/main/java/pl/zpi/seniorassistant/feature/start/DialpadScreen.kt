package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.designsystem.LimitedFontScale
import pl.zpi.seniorassistant.ui.navigation.SmsNotificationRouter
import pl.zpi.seniorassistant.core.utils.makeDirectCall
import pl.zpi.seniorassistant.ui.theme.seniorColors

@Composable
fun DialpadScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSmsMode: Boolean = false,
    onSmsNumberConfirmed: ((String) -> Unit)? = null
) {
    var typedNumber by remember { mutableStateOf("") }
    val context = LocalContext.current

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted && typedNumber.isNotEmpty()) {
            makeDirectCall(context, typedNumber)
        }
    }

    val buttons = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("*", "0", "#")
    )

    val isEnabled = typedNumber.isNotEmpty()

    val buttonColor = if (isEnabled) {
        if (isSmsMode) MaterialTheme.colorScheme.primary else MaterialTheme.seniorColors.green.strong
    } else MaterialTheme.colorScheme.surface

    val contentColor = if (isEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.seniorColors.gray.solid
    val actionIcon = if (isSmsMode) Icons.Default.Message else Icons.Default.Call
    val actionTextRes = if (isSmsMode) R.string.title_send_sms else R.string.btn_call

    var isDeleting by remember { mutableStateOf(false) }
    var repeatStarted by remember { mutableStateOf(false) }
    val removeDigitLabel = stringResource(R.string.remove_digit)

    LaunchedEffect(isDeleting) {
        if (isDeleting) {
            delay(400)
            repeatStarted = true
            while (isDeleting && typedNumber.isNotEmpty()) {
                typedNumber = typedNumber.dropLast(1)
                delay(100)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        LimitedFontScale {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ElevatedButton(
                    onClick = onBackClick,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.btn_back),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = stringResource(R.string.btn_enter_number),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = typedNumber,
                    style = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 16.sp,
                        maxFontSize = 32.sp
                    ),
                    modifier = Modifier.weight(1f)
                )
                if (typedNumber.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitFirstDown()
                                        repeatStarted = false
                                        isDeleting = true
                                        val up = waitForUpOrCancellation()
                                        if (up != null && !repeatStarted && typedNumber.isNotEmpty()) {
                                            typedNumber = typedNumber.dropLast(1)
                                        }
                                        isDeleting = false
                                    }
                                }
                            }
                            .semantics {
                                contentDescription = removeDigitLabel
                                role = Role.Button
                                onClick {
                                    typedNumber = typedNumber.dropLast(1)
                                    true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            buttons.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    row.forEach { char ->
                        ElevatedCard(
                            onClick = { typedNumber += char },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = char,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        ElevatedButton(
            onClick = {
                if (isEnabled) {
                    if (isSmsMode) {
                        if (onSmsNumberConfirmed != null) {
                            onSmsNumberConfirmed(typedNumber)
                        } else {
                            SmsNotificationRouter.pendingPhoneNumber.value = typedNumber
                            onBackClick()
                        }
                    } else {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                            makeDirectCall(context, typedNumber)
                        } else {
                            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.elevatedButtonColors(
                containerColor = buttonColor,
                contentColor = contentColor
            )
        ) {
            Icon(actionIcon, contentDescription = null, tint = contentColor, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = stringResource(actionTextRes),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = contentColor
            )
        }
    }
}