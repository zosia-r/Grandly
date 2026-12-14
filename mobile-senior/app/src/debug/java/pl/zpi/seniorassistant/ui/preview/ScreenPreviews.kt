package pl.zpi.seniorassistant.ui.preview

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.GreetingCategory
import pl.zpi.seniorassistant.data.model.MessageStatus
import pl.zpi.seniorassistant.data.model.Photo
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.feature.reminders.ReminderItem
import pl.zpi.seniorassistant.feature.reminders.RemindersContent
import pl.zpi.seniorassistant.feature.start.DialpadScreen
import pl.zpi.seniorassistant.feature.start.OnboardingScreen
import pl.zpi.seniorassistant.feature.start.PairedDialog
import pl.zpi.seniorassistant.feature.start.PairingState
import pl.zpi.seniorassistant.feature.start.QRScannerContent
import pl.zpi.seniorassistant.feature.start.SkipPairingInfoDialog
import pl.zpi.seniorassistant.feature.start.photos.PhotosContent
import pl.zpi.seniorassistant.feature.start.photos.PhotosUiState
import pl.zpi.seniorassistant.feature.start.photos.PhotosViewer
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.GreetingCardContent
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.GreetingCardError
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.GreetingCardStatus
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.GreetingCardUiState
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerState
import pl.zpi.seniorassistant.feature.start.photos.picker.SelectableContactRow
import pl.zpi.seniorassistant.feature.start.sms.SmsComposer
import pl.zpi.seniorassistant.feature.start.sms.SmsConversation
import pl.zpi.seniorassistant.feature.start.sms.SmsHeader
import pl.zpi.seniorassistant.feature.voice.ConsentContent
import pl.zpi.seniorassistant.feature.voice.HubContent
import pl.zpi.seniorassistant.feature.voice.VoiceGateStep
import pl.zpi.seniorassistant.feature.voice.VoiceGateUiState
import pl.zpi.seniorassistant.ui.components.ReminderCategory
import pl.zpi.seniorassistant.ui.components.TaskConfirmationContent
import pl.zpi.seniorassistant.ui.designsystem.LoadingIndicator
import pl.zpi.seniorassistant.ui.designsystem.MessageDialog

private val samplePhotos = (1L..9L).map { Photo(id = it, uri = "content://preview/photo_$it.jpg", dateTaken = 1_765_700_000_000L) }

private val sampleMessages = listOf(
    SmsMessage(1, "Cześć babciu! Przyjedziemy w niedzielę około 14:00, upieczesz sernik?", 0L, isFromMe = false),
    SmsMessage(2, "Tak, upiekę. Czekam na was.", 0L, isFromMe = true),
    SmsMessage(3, "Super, to do zobaczenia!", 0L, isFromMe = false),
    SmsMessage(4, "Nie wiem czy dojdzie", 0L, isFromMe = true, status = MessageStatus.FAILED)
)

private val sampleReminders = listOf(
    ReminderItem(1, "Leki na ciśnienie po śniadaniu", "8:00", ReminderCategory.MEDICATION, isDone = true),
    ReminderItem(2, "Zmierzyć ciśnienie i zapisać wynik w zeszycie", "12:00", ReminderCategory.MEASUREMENT, isDone = false, isMissed = true),
    ReminderItem(3, "Wizyta u kardiologa w przychodni na Grabiszyńskiej", "15:30", ReminderCategory.DOCTOR, isDone = false, isNext = true),
    ReminderItem(4, "Urodziny wnuczki Zuzanny", "", ReminderCategory.BIRTHDAY, isDone = false, allDay = true),
    ReminderItem(5, "Podlać kwiaty", "19:00", ReminderCategory.OTHER, isDone = false)
)

@ScreenStressPreviews
@Composable
private fun DialpadCallPreview() {
    ScreenFrame { DialpadScreen(onBackClick = {}) }
}

@ScreenStressPreviews
@Composable
private fun DialpadSmsPreview() {
    ScreenFrame { DialpadScreen(onBackClick = {}, isSmsMode = true) }
}

@ScreenStressPreviews
@Composable
private fun SmsConversationLayoutPreview() {
    ScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            SmsHeader(title = "ICE Mama Krystyna Kowalska-Nowakowska", onBackClick = {})
            Spacer(modifier = Modifier.height(16.dp))
            SmsConversation(
                contactName = "ICE Mama Krystyna Kowalska-Nowakowska",
                messages = sampleMessages,
                isLoading = false,
                listState = rememberLazyListState(),
                speakingId = sampleMessages[1].key,
                onMessageClick = {},
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            SmsComposer(
                messageText = "Kupić coś po drodze?",
                onMessageChange = {},
                canSend = true,
                selectedImages = emptyList(),
                onPickImageClick = {},
                onRemoveImageClick = {},
                onDictateClick = {},
                onSendClick = {}
            )
        }
    }
}

@Composable
private fun RemindersStatePreview(
    reminders: List<ReminderItem>,
    isLoading: Boolean = false,
    wakeUpPending: Boolean = false
) {
    ScreenFrame {
        RemindersContent(
            reminders = reminders,
            isLoading = isLoading,
            isRefreshing = false,
            wakeUpPending = wakeUpPending,
            wakeUpSending = false,
            onRefresh = {},
            onWakeUpClick = {},
            onAddNewClick = {},
            onReminderClick = {}
        )
    }
}

@ScreenStressPreviews
@Composable
private fun RemindersScreenListPreview() = RemindersStatePreview(reminders = sampleReminders)

@ScreenStressPreviews
@Composable
private fun RemindersScreenWithWakeUpPreview() = RemindersStatePreview(reminders = sampleReminders, wakeUpPending = true)

@ScreenStressPreviews
@Composable
private fun RemindersScreenEmptyPreview() = RemindersStatePreview(reminders = emptyList())

@ScreenStressPreviews
@Composable
private fun RemindersScreenLoadingPreview() = RemindersStatePreview(reminders = emptyList(), isLoading = true)

@ScreenStressPreviews
@Composable
private fun EventConfirmationPreview() {
    ScreenFrame {
        TaskConfirmationContent(
            title = "Urodziny wnuczki Zuzanny",
            timeStr = "",
            allDay = true,
            categoryIcon = ReminderCategory.BIRTHDAY.icon,
            categoryColor = ReminderCategory.BIRTHDAY.color,
            categoryNameRes = ReminderCategory.BIRTHDAY.displayNameRes,
            showMarkAsDone = false,
            isDone = false,
            onMarkDone = {},
            onDelete = {},
            onCancel = {}
        )
    }
}

@Composable
private fun PhotosStatePreview(state: PhotosUiState) {
    ScreenFrame {
        PhotosContent(
            state = state,
            onBackClick = {},
            onRequestPermission = {},
            onPhotoClick = {},
            onTakePhotoClick = {},
            onCreateCardClick = {}
        )
    }
}

@ScreenStressPreviews
@Composable
private fun PhotosGridPreview() = PhotosStatePreview(PhotosUiState.Success(samplePhotos))

@ScreenStressPreviews
@Composable
private fun PhotosPermissionPreview() = PhotosStatePreview(PhotosUiState.PermissionRequired)

@ScreenStressPreviews
@Composable
private fun PhotosEmptyPreview() = PhotosStatePreview(PhotosUiState.Empty)

@ScreenStressPreviews
@Composable
private fun PhotosLoadingPreview() = PhotosStatePreview(PhotosUiState.Loading)

@ScreenStressPreviews
@Composable
private fun PhotosViewerPreview() {
    ScreenFrame {
        PhotosViewer(
            photos = samplePhotos,
            pagerState = rememberPagerState(initialPage = 3) { samplePhotos.size },
            onBackClick = {},
            onSendPhotoClick = {},
            onPhotoClick = {},
            onTakePhotoClick = {}
        )
    }
}

@Composable
internal fun GreetingCardStatePreview(state: GreetingCardUiState) {
    ScreenFrame {
        GreetingCardContent(
            state = state,
            onBackClick = {},
            onCategoryCleared = {},
            onCategorySelected = {},
            onCharacterChanged = {},
            onTextChanged = {},
            onNotesChanged = {},
            onCreateClick = {},
            onErrorDismissed = {},
            onFinished = {}
        )
    }
}

@ScreenStressPreviews
@Composable
private fun GreetingCardCategoriesPreview() = GreetingCardStatePreview(GreetingCardUiState())

@ScreenStressPreviews
@Composable
private fun GreetingCardGeneratingPreview() = GreetingCardStatePreview(
    GreetingCardUiState(category = GreetingCategory.BIRTHDAY, status = GreetingCardStatus.Generating)
)

@ScreenStressPreviews
@Composable
private fun GreetingCardFailedPreview() = GreetingCardStatePreview(
    GreetingCardUiState(
        category = GreetingCategory.BIRTHDAY,
        status = GreetingCardStatus.Failed(GreetingCardError.LIMIT_REACHED)
    )
)

@ScreenStressPreviews
@Composable
private fun GreetingCardContactPickerPreview() = GreetingCardStatePreview(
    GreetingCardUiState(
        category = GreetingCategory.BIRTHDAY,
        status = GreetingCardStatus.Done(Uri.parse("content://preview/card.png")),
        contactPicker = ContactPickerState(contacts = sampleContacts, isLoading = false)
    )
)

@ComponentStressPreviews
@Composable
private fun SelectableContactRowsPreview() {
    ComponentFrame {
        sampleContacts.forEachIndexed { index, contact ->
            SelectableContactRow(
                contact = contact,
                isSelected = index % 2 == 0,
                enabled = true,
                onToggle = {}
            )
        }
    }
}

@Composable
private fun QrStatePreview(hasCameraPermission: Boolean, pairingState: PairingState, manualCode: String = "") {
    ScreenFrame {
        QRScannerContent(
            hasCameraPermission = hasCameraPermission,
            onRequestPermission = {},
            pairingState = pairingState,
            manualCode = manualCode,
            onManualCodeChange = {},
            onManualSubmit = {},
            onSkipClick = {},
            camera = { modifier -> Box(modifier.background(Color.DarkGray)) }
        )
    }
}

@ScreenStressPreviews
@Composable
private fun QrScanningPreview() = QrStatePreview(hasCameraPermission = true, pairingState = PairingState.Scanning)

@ScreenStressPreviews
@Composable
private fun QrNoCameraPermissionPreview() = QrStatePreview(hasCameraPermission = false, pairingState = PairingState.Scanning)

@ScreenStressPreviews
@Composable
private fun QrConnectingPreview() = QrStatePreview(hasCameraPermission = true, pairingState = PairingState.Connecting, manualCode = "ABCD-1234")

@ScreenStressPreviews
@Composable
private fun QrFailedPreview() = QrStatePreview(
    hasCameraPermission = true,
    pairingState = PairingState.Failed(R.string.pairing_error_no_connection)
)

@ComponentStressPreviews
@Composable
private fun PairedDialogPreview() {
    ScreenFrame { PairedDialog(onContinue = {}) }
}

@ComponentStressPreviews
@Composable
private fun SkipPairingDialogPreview() {
    ScreenFrame { SkipPairingInfoDialog(onConfirm = {}, onDismiss = {}) }
}

@ComponentStressPreviews
@Composable
private fun MessageDialogPreview() {
    ScreenFrame { MessageDialog(text = "Kartka została wysłana do 3 osób", close = {}) }
}

@ScreenStressPreviews
@Composable
private fun OnboardingPreview() {
    ScreenFrame { OnboardingScreen(onFinishOnboarding = {}) }
}

@ScreenStressPreviews
@Composable
private fun VoiceConsentPreview() {
    ScreenFrame {
        ConsentContent(
            state = VoiceGateUiState(step = VoiceGateStep.CONSENT),
            onCheckedChange = {},
            onAccept = {},
            onDecline = {},
            modifier = Modifier.fillMaxSize()
        )
    }
}

@ScreenStressPreviews
@Composable
private fun VoiceHubPreview() {
    ScreenFrame {
        HubContent(
            state = VoiceGateUiState(step = VoiceGateStep.HUB, withdrawnNotice = false),
            onStart = {},
            onWithdraw = {},
            onWithdrawConfirm = {},
            onWithdrawDismiss = {},
            modifier = Modifier.fillMaxSize()
        )
    }
}

@ScreenStressPreviews
@Composable
private fun LoadingPreview() {
    ScreenFrame {
        LoadingIndicator(label = "Wczytywanie kontaktów…", modifier = Modifier.fillMaxSize())
    }
}
