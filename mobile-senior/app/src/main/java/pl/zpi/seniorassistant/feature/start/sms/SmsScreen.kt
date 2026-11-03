package pl.zpi.seniorassistant.feature.start.sms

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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.designsystem.MessageDialog
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter
import pl.zpi.seniorassistant.core.utils.PhoneUtils
import pl.zpi.seniorassistant.core.utils.sendDirectSms
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.feature.start.CallViewModel
import java.util.Locale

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

    var errorMessage by remember { mutableStateOf<Int?>(null) }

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
            errorMessage = R.string.error_no_sms_permission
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

    val speaker = rememberSmsSpeaker()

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
                PhoneUtils.isSamePhoneNumber(contact.number, targetNumber)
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
        errorMessage?.let { messageRes ->
            MessageDialog(text = stringResource(messageRes), close = { errorMessage = null })
        }

        Spacer(modifier = Modifier.height(12.dp))

        SmsHeader(
            title = selectedContact?.name ?: stringResource(R.string.title_send_sms),
            onBackClick = {
                if (selectedContact != null) {
                    selectedContact = null
                } else {
                    onBackClick()
                }
            }
        )

        Spacer(modifier = Modifier.height(24.dp))

        val contact = selectedContact
        if (contact == null) {
            SmsContactList(
                contacts = contacts,
                onContactClick = { selectedContact = it },
                onDialpadClick = { onDialpadClick?.invoke() },
                modifier = Modifier.weight(1f)
            )
        } else {
            SmsConversation(
                contactName = contact.name,
                messages = messages,
                isLoading = isLoading,
                listState = listState,
                speakingId = speaker.speakingId,
                onMessageClick = { message ->
                    speaker.toggle(message) { errorMessage = R.string.tts_not_available }
                },
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.height(8.dp))

            SmsComposer(
                messageText = messageText,
                onMessageChange = { messageText = it },
                canSend = messageText.isNotBlank(),
                onDictateClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.speech_prompt))
                    }
                    try {
                        speechRecognizerLauncher.launch(intent)
                    } catch (e: Exception) {
                        errorMessage = R.string.speech_not_supported
                    }
                },
                onSendClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                        val textToSend = messageText
                        val number = contact.number
                        sendDirectSms(context, number, textToSend)
                        SmsNotificationRouter.saveSentSmsToSystemDb(context, number, textToSend)
                        messageText = ""
                    } else {
                        sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                    }
                }
            )
        }
    }
}
