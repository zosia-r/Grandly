package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.designsystem.SeniorContactCard
import pl.zpi.seniorassistant.core.designsystem.SeniorFavoriteContactCard
import pl.zpi.seniorassistant.core.designsystem.avatarColorFor
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter
import pl.zpi.seniorassistant.core.utils.sendDirectSms
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.data.model.SmsMessage
import java.util.Locale
import pl.zpi.seniorassistant.ui.theme.seniorColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDialpadClick: (() -> Unit)? = null,
    viewModel: CallViewModel = hiltViewModel()
) {
    val contacts by viewModel.contacts.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val pendingPhoneNumber by SmsNotificationRouter.pendingPhoneNumber.collectAsState()

    var selectedContact by remember { mutableStateOf<SeniorContact?>(null) }
    var messageText by remember { mutableStateOf("") }

    val context = LocalContext.current
    val listState = rememberLazyListState()
    val isLoading by viewModel.isLoading.collectAsState()

    val readSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted && selectedContact != null) {
            viewModel.loadMessages(selectedContact!!.number)
        }
    }

    val sendSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted && selectedContact != null && messageText.isNotBlank()) {
            val textToSend = messageText
            val number = selectedContact!!.number
            sendDirectSms(context, number, textToSend)
            SmsNotificationRouter.saveSentSmsToSystemDb(context, number, textToSend)
            messageText = ""
        } else if (!isGranted) {
            Toast.makeText(context, context.getString(R.string.error_no_sms_permission), Toast.LENGTH_SHORT).show()
        }
    }

    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()

            if (!spokenText.isNullOrBlank()) {
                messageText = if (messageText.isEmpty()) spokenText else "$messageText $spokenText"
            }
        }
    }

    val initialPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.READ_CONTACTS] == true) {
            viewModel.fetchContacts()
        }
    }

    val defaultSmsAppLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val neededPermissions = mutableListOf(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        initialPermissionsLauncher.launch(neededPermissions.toTypedArray())
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            viewModel.fetchContacts()
        }

        val isAlreadyDefaultSms = Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        if (!isAlreadyDefaultSms) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    defaultSmsAppLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
                }
            } else {
                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
                defaultSmsAppLauncher.launch(intent)
            }
        } else {
            val neededPermissions = mutableListOf(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            val allGranted = neededPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
            if (!allGranted) {
                initialPermissionsLauncher.launch(neededPermissions.toTypedArray())
            }
        }
    }

    LaunchedEffect(contacts, pendingPhoneNumber) {
        val targetNumber = pendingPhoneNumber
        if (targetNumber != null && contacts.isNotEmpty()) {
            val matchedContact = contacts.firstOrNull { contact ->
                pl.zpi.seniorassistant.core.utils.PhoneUtils.isSamePhoneNumber(contact.number, targetNumber)
            } ?: SeniorContact(
                id = -1L,
                name = targetNumber,
                number = targetNumber,
                isFavorite = false
            )
            selectedContact = matchedContact
            SmsNotificationRouter.pendingPhoneNumber.value = null
        }
    }

    LaunchedEffect(selectedContact) {
        selectedContact?.let { contact ->
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                viewModel.loadMessages(contact.number)
            } else {
                readSmsPermissionLauncher.launch(Manifest.permission.READ_SMS)
            }
        }
    }

    DisposableEffect(selectedContact) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                selectedContact?.let { contact ->
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.loadMessages(contact.number)
                    }
                }
            }
        }
        context.contentResolver.registerContentObserver(
            Telephony.Sms.CONTENT_URI,
            true,
            observer
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Górny pasek
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ElevatedButton(
                onClick = {
                    if (selectedContact != null) {
                        selectedContact = null // Powrót do listy kontaktów
                    } else {
                        onBackClick() // Wyjście z SmsScreen
                    }
                },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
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
                text = selectedContact?.name ?: stringResource(R.string.title_send_sms),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (selectedContact == null) {
            val favorites = remember(contacts) { contacts.filter { it.isFavorite } }
            val otherContacts = remember(contacts) { contacts.filter { !it.isFavorite } }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (favorites.isNotEmpty()) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = MaterialTheme.seniorColors.amber.solid,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.section_favorites),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (favorites.size == 1) {
                        val contact = favorites.first()
                        item(key = "fav_${contact.id}") {
                            SeniorFavoriteContactCard(
                                initials = contact.initials,
                                name = contact.name,
                                circleColor = avatarColorFor(contact.id),
                                onCallClick = { selectedContact = contact },
                                isFullWidth = true,
                                photoUri = contact.photoUri,
                                actionIcon = Icons.Default.Message
                            )
                        }
                    } else {
                        val pairs = favorites.chunked(2)
                        items(pairs, key = { pair -> "fav_row_${pair.first().id}" }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                for (contact in pair) {
                                    SeniorFavoriteContactCard(
                                        initials = contact.initials,
                                        name = contact.name,
                                        circleColor = avatarColorFor(contact.id),
                                        onCallClick = { selectedContact = contact },
                                        modifier = Modifier.weight(1f),
                                        isFullWidth = false,
                                        photoUri = contact.photoUri,
                                        actionIcon = Icons.Default.Message
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (otherContacts.isNotEmpty()) {
                    if (favorites.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.section_other_contacts),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                    }

                    items(otherContacts, key = { "other_${it.id}" }) { contact ->
                        SeniorContactCard(
                            initials = contact.initials,
                            name = contact.name,
                            circleColor = avatarColorFor(contact.id),
                            isFavorite = false,
                            onCallClick = { selectedContact = contact },
                            photoUri = contact.photoUri,
                            actionIcon = Icons.Default.Message
                        )
                    }
                }

                if (contacts.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.empty_contacts),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            ElevatedButton(
                onClick = { onDialpadClick?.invoke() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Icon(Icons.Default.Dialpad, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = stringResource(R.string.btn_enter_number),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (messages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.sms_no_messages_prompt, selectedContact!!.name),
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
                        items(messages, key = { it.id }) { msg ->
                            SmsBubble(message = msg)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp, max = 92.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                TextField(
                    value = messageText,
                    onValueChange = { messageText = it },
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
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ElevatedButton(
                    onClick = {
                        val promptText = context.getString(R.string.speech_prompt)
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, promptText)
                        }
                        try {
                            speechRecognizerLauncher.launch(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, context.getString(R.string.speech_not_supported), Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(72.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.btn_dictate),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                val canSend = selectedContact != null && messageText.isNotBlank()
                val sendColor = if (canSend) MaterialTheme.seniorColors.green.strong else MaterialTheme.seniorColors.gray.solid

                ElevatedButton(
                    onClick = {
                        if (canSend) {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                                val textToSend = messageText
                                val number = selectedContact!!.number
                                sendDirectSms(context, number, textToSend)
                                SmsNotificationRouter.saveSentSmsToSystemDb(context, number, textToSend)
                                messageText = ""
                            } else {
                                sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(72.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = sendColor,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.btn_send),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SmsBubble(message: SmsMessage) {
    val isFromMe = message.isFromMe
    val bubbleColor = if (isFromMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val textColor = if (isFromMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        ElevatedCard(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .border(
                    width = if (isFromMe) 0.dp else 2.dp,
                    color = if (isFromMe) Color.Transparent else MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(20.dp)
                ),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = bubbleColor),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp)
        ) {
            Text(
                text = message.body,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                lineHeight = 26.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}