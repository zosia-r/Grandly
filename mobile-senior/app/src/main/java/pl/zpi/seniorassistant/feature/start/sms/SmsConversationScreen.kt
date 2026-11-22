package pl.zpi.seniorassistant.feature.start.sms

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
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
import pl.zpi.seniorassistant.core.utils.sendDirectSms
import pl.zpi.seniorassistant.data.repository.MMS_MAX_IMAGES
import pl.zpi.seniorassistant.feature.start.photos.PhotosPickerScreen
import pl.zpi.seniorassistant.feature.start.CallViewModel
import java.util.Locale

@Composable
fun SmsConversationScreen(
    contactName: String,
    contactNumber: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CallViewModel = hiltViewModel()
) {
    val messages by viewModel.messages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    var messageText by remember { mutableStateOf("") }
    var selectedImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showPhotoPicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<Int?>(null) }

    val context = LocalContext.current
    val listState = rememberLazyListState()

    val sendMessage = {
        val textToSend = messageText
        val images = selectedImages
        messageText = ""
        selectedImages = emptyList()
        if (images.isNotEmpty()) {
            viewModel.sendMms(contactNumber, images, textToSend) { queued ->
                if (!queued) errorMessage = R.string.error_mms_prepare
            }
        } else {
            sendDirectSms(context, contactNumber, textToSend)
            SmsNotificationRouter.saveSentSmsToSystemDb(context, contactNumber, textToSend)
        }
    }

    val readSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            viewModel.loadMessages(contactNumber)
        }
    }

    val sendSmsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted && (messageText.isNotBlank() || selectedImages.isNotEmpty())) {
            sendMessage()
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

    val speaker = rememberSmsSpeaker()

    LaunchedEffect(contactNumber) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            viewModel.loadMessages(contactNumber)
        } else {
            readSmsPermissionLauncher.launch(Manifest.permission.READ_SMS)
        }
    }

    DisposableEffect(contactNumber) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                    viewModel.loadMessages(contactNumber)
                }
            }
        }
        context.contentResolver.registerContentObserver(
            Telephony.Sms.CONTENT_URI,
            true,
            observer
        )
        context.contentResolver.registerContentObserver(
            Telephony.Mms.CONTENT_URI,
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

    if (showPhotoPicker) {
        PhotosPickerScreen(
            maxSelection = MMS_MAX_IMAGES,
            initialSelection = selectedImages,
            onBackClick = { showPhotoPicker = false },
            onConfirm = { uris ->
                selectedImages = uris
                showPhotoPicker = false
            }
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
    ) {
        errorMessage?.let { messageRes ->
            MessageDialog(text = stringResource(messageRes), close = { errorMessage = null })
        }

        Spacer(modifier = Modifier.height(12.dp))

        SmsHeader(
            title = contactName,
            onBackClick = onBackClick
        )

        Spacer(modifier = Modifier.height(24.dp))

        SmsConversation(
            contactName = contactName,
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
            canSend = messageText.isNotBlank() || selectedImages.isNotEmpty(),
            selectedImages = selectedImages,
            onPickImageClick = { showPhotoPicker = true },
            onRemoveImageClick = { uri -> selectedImages = selectedImages - uri },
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
                    sendMessage()
                } else {
                    sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                }
            }
        )
    }
}
