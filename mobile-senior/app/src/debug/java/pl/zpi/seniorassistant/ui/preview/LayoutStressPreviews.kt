package pl.zpi.seniorassistant.ui.preview

import android.net.Uri
import pl.zpi.seniorassistant.data.model.GreetingCategory
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.GreetingCardStatus
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.GreetingCardUiState
import pl.zpi.seniorassistant.feature.start.photos.picker.MediaSendResult
import pl.zpi.seniorassistant.ui.components.TaskConfirmationContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.data.model.MessageStatus
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.data.model.SmsMessage
import pl.zpi.seniorassistant.feature.calendar.CalendarDayRow
import pl.zpi.seniorassistant.feature.calendar.CalendarEvent
import pl.zpi.seniorassistant.feature.start.photos.PhotosCreateCardButton
import pl.zpi.seniorassistant.feature.start.photos.PhotosTakePhotoButton
import pl.zpi.seniorassistant.feature.start.photos.greetingCard.CategoryList
import pl.zpi.seniorassistant.feature.start.sms.SmsBubble
import pl.zpi.seniorassistant.feature.start.sms.SmsContactList
import pl.zpi.seniorassistant.ui.components.AddFormScreen
import pl.zpi.seniorassistant.ui.components.CategoryPicker
import pl.zpi.seniorassistant.ui.components.EntryFormSections
import pl.zpi.seniorassistant.ui.components.ReminderCategory
import pl.zpi.seniorassistant.ui.components.rememberEntryFormState
import pl.zpi.seniorassistant.ui.designsystem.SeniorActionCard
import pl.zpi.seniorassistant.ui.designsystem.SeniorBottomBar
import pl.zpi.seniorassistant.ui.designsystem.SeniorContactCard
import pl.zpi.seniorassistant.ui.designsystem.SeniorFavoriteContactCard
import pl.zpi.seniorassistant.ui.designsystem.avatarColorFor
import pl.zpi.seniorassistant.ui.navigation.NavRoute
import pl.zpi.seniorassistant.ui.theme.SeniorAssistantTheme
import pl.zpi.seniorassistant.ui.theme.seniorColors
import java.time.LocalDate

@Preview(name = "1. Normalny 411dp", widthDp = 411, locale = "pl", showBackground = true)
@Preview(name = "2. Wąski 320dp · czcionka 1.5x", widthDp = 320, fontScale = 1.5f, locale = "pl", showBackground = true)
@Preview(name = "3. Wąski 320dp · czcionka 2x", widthDp = 320, fontScale = 2f, locale = "pl", showBackground = true)
annotation class ComponentStressPreviews

@Preview(name = "1. Normalny 411x891", widthDp = 411, heightDp = 891, locale = "pl", showBackground = true)
@Preview(name = "2. Mały 320x640 · czcionka 1.5x", widthDp = 320, heightDp = 640, fontScale = 1.5f, locale = "pl", showBackground = true)
@Preview(name = "3. Mały 320x640 · czcionka 2x", widthDp = 320, heightDp = 640, fontScale = 2f, locale = "pl", showBackground = true)
annotation class ScreenStressPreviews

internal const val FAKE_PHOTO = "content://preview/photo.jpg"

internal val sampleContacts = listOf(
    SeniorContact(1, "Babcia", "+48600100200", isFavorite = true),
    SeniorContact(2, "Maryna", "+48600100201", isFavorite = true, photoUri = FAKE_PHOTO),
    SeniorContact(3, "ICE Mama Krystyna Kowalska-Nowakowska", "+48600100202", isFavorite = true),
    SeniorContact(4, "Dziadek Zbigniew Wiśniewski", "+48600100203", isFavorite = true, photoUri = FAKE_PHOTO),
    SeniorContact(5, "Pan Zdzisław Hydraulik od Kranu w Łazience", "+48600100204", isFavorite = false),
    SeniorContact(6, "Ola", "+48600100205", isFavorite = false, photoUri = FAKE_PHOTO)
)

@Composable
internal fun ComponentFrame(content: @Composable ColumnScope.() -> Unit) {
    SeniorAssistantTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content
            )
        }
    }
}

@Composable
internal fun ScreenFrame(content: @Composable () -> Unit) {
    SeniorAssistantTheme {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

@ComponentStressPreviews
@Composable
private fun FavoriteCallTilesPreview() {
    ComponentFrame {
        sampleContacts.filter { it.isFavorite }.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                pair.forEach { contact ->
                    SeniorFavoriteContactCard(
                        initials = contact.initials,
                        name = contact.name,
                        circleColor = avatarColorFor(contact.id),
                        onCallClick = {},
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        photoUri = contact.photoUri
                    )
                }
            }
        }
        SeniorFavoriteContactCard(
            initials = sampleContacts[2].initials,
            name = sampleContacts[2].name,
            circleColor = avatarColorFor(sampleContacts[2].id),
            onCallClick = {},
            isFullWidth = true,
            actionIcon = Icons.Default.Message
        )
    }
}

@ComponentStressPreviews
@Composable
private fun ContactListCardsPreview() {
    ComponentFrame {
        sampleContacts.forEach { contact ->

            SeniorContactCard(
                initials = contact.initials,
                name = contact.name,
                circleColor = avatarColorFor(contact.id),
                isFavorite = contact.isFavorite,
                onCallClick = {},
                photoUri = contact.photoUri
            )
        }
    }
}

@ScreenStressPreviews
@Composable
private fun SmsContactListPreview() {
    ScreenFrame {
        SmsContactList(
            contacts = sampleContacts,
            onContactClick = {},
            onDialpadClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}

@ScreenStressPreviews
@Composable
private fun StartScreenLayoutPreview() {
    ScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.title_communication),
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SeniorActionCard(
                    title = stringResource(R.string.btn_call),
                    icon = Icons.Default.Call,
                    iconTint = MaterialTheme.seniorColors.green.strong,
                    onClick = {},
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                SeniorActionCard(
                    title = stringResource(R.string.btn_sms),
                    icon = Icons.Default.Email,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = {},
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            SeniorActionCard(
                title = stringResource(R.string.btn_photos),
                icon = Icons.Default.PhotoCamera,
                iconTint = MaterialTheme.colorScheme.secondary,
                onClick = {},
                modifier = Modifier.fillMaxWidth().weight(0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            SeniorActionCard(
                title = stringResource(R.string.btn_sos),
                icon = Icons.Default.Warning,
                iconTint = MaterialTheme.seniorColors.red.strong,
                onClick = {},
                containerColor = MaterialTheme.seniorColors.red.soft,
                borderColor = MaterialTheme.seniorColors.red.strong,
                modifier = Modifier.fillMaxWidth().weight(0.5f)
            )
        }
    }
}

@ComponentStressPreviews
@Composable
private fun CategoryPickersPreview() {
    ComponentFrame {
        CategoryPicker(
            categories = listOf(ReminderCategory.DOCTOR, ReminderCategory.BIRTHDAY, ReminderCategory.EVENT),
            selected = ReminderCategory.BIRTHDAY,
            onSelect = { _, _ -> }
        )
        CategoryPicker(
            categories = listOf(ReminderCategory.MEDICATION, ReminderCategory.MEASUREMENT, ReminderCategory.OTHER),
            selected = ReminderCategory.MEDICATION,
            onSelect = { _, _ -> }
        )
    }
}

@ScreenStressPreviews
@Composable
private fun AddEventFormPreview() {
    ScreenFrame {
        val categories = listOf(ReminderCategory.DOCTOR, ReminderCategory.BIRTHDAY, ReminderCategory.EVENT)
        val date = LocalDate.of(2026, 12, 14)
        val state = rememberEntryFormState(categories, date)
        AddFormScreen(title = "Nowe wydarzenie", onBackClick = {}, onSaveClick = {}) {
            EntryFormSections(state = state, categories = categories, minDate = date, showTime = false)
        }
    }
}

@ScreenStressPreviews
@Composable
private fun AddReminderFormPreview() {
    ScreenFrame {
        val categories = listOf(ReminderCategory.MEDICATION, ReminderCategory.MEASUREMENT, ReminderCategory.OTHER)
        val date = LocalDate.of(2026, 12, 14)
        val state = rememberEntryFormState(categories, date)
        AddFormScreen(
            title = "Nowe przypomnienie",
            onBackClick = {},
            onSaveClick = {},
            errorMessage = stringResource(R.string.error_title_required)
        ) {
            EntryFormSections(state = state, categories = categories, minDate = date)
        }
    }
}

@ScreenStressPreviews
@Composable
private fun GreetingCategoryListPreview() {
    ScreenFrame {
        Column(modifier = Modifier.padding(16.dp)) {
            CategoryList(onCategorySelected = {})
        }
    }
}

@ComponentStressPreviews
@Composable
private fun CalendarDayRowsPreview() {
    val monday = LocalDate.of(2026, 12, 14)
    ComponentFrame {
        CalendarDayRow(
            date = monday,
            isToday = true,
            events = listOf(
                CalendarEvent(1, "Wizyta u kardiologa w przychodni na Grabiszyńskiej", "10:30", monday),
                CalendarEvent(2, "Urodziny wnuczki Zuzanny", "", monday, allDay = true, categoryName = "BIRTHDAY")
            )
        )
        CalendarDayRow(date = monday.plusDays(2), isToday = false, events = emptyList())
        CalendarDayRow(
            date = monday.plusDays(6),
            isToday = false,
            events = listOf(CalendarEvent(3, "Msza", "9:00", monday.plusDays(6)))
        )
    }
}

@ComponentStressPreviews
@Composable
private fun BottomBarPreview() {
    ComponentFrame {
        SeniorBottomBar(currentRoute = NavRoute.Reminders, onNavigate = {})
        SeniorBottomBar(currentRoute = NavRoute.Start, onNavigate = {})
    }
}

@ComponentStressPreviews
@Composable
private fun SmsBubblesPreview() {
    ComponentFrame {
        SmsBubble(
            message = SmsMessage(1, "Cześć babciu! Przyjedziemy w niedzielę około 14:00, upieczesz sernik?", 0L, isFromMe = false)
        )
        SmsBubble(
            message = SmsMessage(2, "Tak, upiekę. Czekam na was.", 0L, isFromMe = true),
            isSpeaking = true
        )
        SmsBubble(
            message = SmsMessage(3, "Nie wiem czy dojdzie", 0L, isFromMe = true, status = MessageStatus.FAILED)
        )
        SmsBubble(
            message = SmsMessage(4, "Dziękuję", 0L, isFromMe = false)
        )
    }
}

@ComponentStressPreviews
@Composable
private fun PhotosButtonsPreview() {
    ComponentFrame {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PhotosTakePhotoButton(
                onClick = {},
                fontSize = 16.sp,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 64.dp)
            )
            PhotosCreateCardButton(
                onClick = {},
                fontSize = 16.sp,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 64.dp)
            )
        }
    }
}

@ScreenStressPreviews
@Composable
private fun ReminderManagePreview() {
    ScreenFrame {
        TaskConfirmationContent(
            title = "Zmierzyć ciśnienie i zapisać wynik w zeszycie",
            timeStr = "12:00",
            allDay = false,
            categoryIcon = ReminderCategory.MEASUREMENT.icon,
            categoryColor = ReminderCategory.MEASUREMENT.color,
            categoryNameRes = ReminderCategory.MEASUREMENT.displayNameRes,
            showMarkAsDone = true,
            isDone = false,
            onMarkDone = {},
            onDelete = {},
            onCancel = {}
        )
    }
}

@ScreenStressPreviews
@Composable
private fun GreetingCardFormPreview() = GreetingCardStatePreview(
    GreetingCardUiState(
        category = GreetingCategory.BIRTHDAY,
        character = "Wnuczka Zuzia",
        text = "Wszystkiego najlepszego z okazji 10. urodzin, kochana Zuziu!",
        notes = "Lubi koniki i kolor fioletowy"
    )
)

@ScreenStressPreviews
@Composable
private fun GreetingCardDonePreview() = GreetingCardStatePreview(
    GreetingCardUiState(
        category = GreetingCategory.BIRTHDAY,
        status = GreetingCardStatus.Done(Uri.parse("content://preview/card.png"))
    )
)

@ScreenStressPreviews
@Composable
private fun GreetingCardSentPreview() = GreetingCardStatePreview(
    GreetingCardUiState(
        category = GreetingCategory.BIRTHDAY,
        status = GreetingCardStatus.Done(Uri.parse("content://preview/card.png")),
        sendResult = MediaSendResult.Sent(3)
    )
)
