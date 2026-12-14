package pl.zpi.seniorassistant.feature.start.photos.greetingCard

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.designsystem.MessageDialog
import pl.zpi.seniorassistant.ui.designsystem.FitText
import pl.zpi.seniorassistant.data.model.GreetingCategory
import pl.zpi.seniorassistant.ui.components.FormErrorMessage
import pl.zpi.seniorassistant.feature.start.photos.PhotosTopBar
import pl.zpi.seniorassistant.feature.start.photos.picker.ContactPickerPane
import pl.zpi.seniorassistant.feature.start.photos.picker.MediaSendResult
import pl.zpi.seniorassistant.ui.theme.BrandDark
import pl.zpi.seniorassistant.ui.theme.Lavender100
import pl.zpi.seniorassistant.ui.theme.seniorColors

@Composable
fun GreetingCardScreen(
    onBackClick: () -> Unit,
    onFinished: () -> Unit,
    viewModel: GreetingCardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    GreetingCardContent(
        state = state,
        onBackClick = onBackClick,
        onCategoryCleared = viewModel::onCategoryCleared,
        onCategorySelected = viewModel::onCategorySelected,
        onCharacterChanged = viewModel::onCharacterChanged,
        onTextChanged = viewModel::onTextChanged,
        onNotesChanged = viewModel::onNotesChanged,
        onCreateClick = viewModel::onCreateClicked,
        onErrorDismissed = viewModel::onErrorDismissed,
        onFinished = onFinished,
        onSendToFriendClick = viewModel::onSendToFriendClicked,
        onContactToggled = viewModel::onContactToggled,
        onContactPickerDismissed = viewModel::onContactPickerDismissed,
        onSendToContactsClick = viewModel::onSendToContactsClicked,
        onContactsPermissionGranted = viewModel::loadContacts,
        onSendResultDismissed = viewModel::onSendResultDismissed
    )
}

@Composable
fun GreetingCardContent(
    state: GreetingCardUiState,
    onBackClick: () -> Unit,
    onCategoryCleared: () -> Unit,
    onCategorySelected: (GreetingCategory) -> Unit,
    onCharacterChanged: (String) -> Unit,
    onTextChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onCreateClick: () -> Unit,
    onErrorDismissed: () -> Unit,
    onFinished: () -> Unit,
    onSendToFriendClick: () -> Unit = {},
    onContactToggled: (String) -> Unit = {},
    onContactPickerDismissed: () -> Unit = {},
    onSendToContactsClick: () -> Unit = {},
    onContactsPermissionGranted: () -> Unit = {},
    onSendResultDismissed: () -> Unit = {}
) {
    val inForm = state.category != null && state.status == GreetingCardStatus.Editing

    BackHandler(enabled = inForm, onBack = onCategoryCleared)
    BackHandler(enabled = state.status is GreetingCardStatus.Failed, onBack = onErrorDismissed)

    when (val result = state.sendResult) {
        is MediaSendResult.Sent -> MessageDialog(
            text = pluralStringResource(R.plurals.greeting_card_sent, result.count, result.count),
            close = onSendResultDismissed,
            showIcon = false
        )
        MediaSendResult.Failed -> MessageDialog(
            text = stringResource(R.string.greeting_card_send_failed),
            close = onSendResultDismissed
        )
        null -> Unit
    }

    val contactPicker = state.contactPicker
    if (contactPicker != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            ContactPickerPane(
                state = contactPicker,
                onBackClick = onContactPickerDismissed,
                onContactToggled = onContactToggled,
                onSendClick = onSendToContactsClick,
                onPermissionGranted = onContactsPermissionGranted
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        PhotosTopBar(
            backText = stringResource(R.string.btn_back),
            title = stringResource(R.string.greeting_card_title),
            onBackClick = if (inForm) onCategoryCleared else onBackClick
        )
        Spacer(modifier = Modifier.height(12.dp))

        when (val status = state.status) {
            GreetingCardStatus.Generating -> GeneratingPane()
            is GreetingCardStatus.Done -> DonePane(
                uri = status.uri,
                onFinished = onFinished,
                onSendToFriendClick = onSendToFriendClick
            )
            is GreetingCardStatus.Failed -> FailedPane(
                error = status.error,
                onTryAgain = onErrorDismissed
            )
            GreetingCardStatus.Editing -> {
                val category = state.category
                if (category == null) {
                    CategoryList(onCategorySelected = onCategorySelected)
                } else {
                    CardForm(
                        state = state,
                        category = category,
                        onCharacterChanged = onCharacterChanged,
                        onTextChanged = onTextChanged,
                        onNotesChanged = onNotesChanged,
                        onCreateClick = onCreateClick
                    )
                }
            }
        }
    }
}

@Composable
internal fun CategoryList(onCategorySelected: (GreetingCategory) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.greeting_card_choose_category),
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BrandDark,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .semantics { heading() }
        )
        GreetingCategory.values().toList().chunked(2).forEach { rowCategories ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                rowCategories.forEach { category ->
                    CategoryCard(
                        category = category,
                        onClick = { onCategorySelected(category) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: GreetingCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = Lavender100),
        border = BorderStroke(2.dp, BrandDark),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .heightIn(min = 120.dp)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = BrandDark,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(categoryLabel(category)),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = BrandDark,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@StringRes
private fun categoryLabel(category: GreetingCategory): Int = when (category) {
    GreetingCategory.MORNING -> R.string.card_category_morning
    GreetingCategory.EVENING -> R.string.card_category_evening
    GreetingCategory.BIRTHDAY -> R.string.card_category_birthday
    GreetingCategory.NAME_DAY -> R.string.card_category_name_day
    GreetingCategory.CHRISTMAS -> R.string.card_category_christmas
    GreetingCategory.EASTER -> R.string.card_category_easter
    GreetingCategory.WELL_WISHES -> R.string.card_category_well_wishes
    GreetingCategory.THANKS -> R.string.card_category_thanks
    GreetingCategory.OTHER -> R.string.card_category_other
}

private fun categoryIcon(category: GreetingCategory): ImageVector = when (category) {
    GreetingCategory.MORNING -> Icons.Default.WbSunny
    GreetingCategory.EVENING -> Icons.Default.NightsStay
    GreetingCategory.BIRTHDAY -> Icons.Default.Cake
    GreetingCategory.NAME_DAY -> Icons.Default.CardGiftcard
    GreetingCategory.CHRISTMAS -> Icons.Default.AcUnit
    GreetingCategory.EASTER -> Icons.Default.LocalFlorist
    GreetingCategory.WELL_WISHES -> Icons.Default.Star
    GreetingCategory.THANKS -> Icons.Default.Favorite
    GreetingCategory.OTHER -> Icons.Default.Brush
}

@Composable
private fun CategoryBadge(category: GreetingCategory) {
    OutlinedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = Lavender100),
        border = BorderStroke(2.dp, BrandDark),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = BrandDark,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            FitText(
                text = stringResource(categoryLabel(category)),
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = BrandDark
            )
        }
    }
}

@Composable
private fun CardForm(
    state: GreetingCardUiState,
    category: GreetingCategory,
    onCharacterChanged: (String) -> Unit,
    onTextChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onCreateClick: () -> Unit
) {
    val characterLabel = stringResource(R.string.greeting_card_character_label)
    val textLabel = stringResource(R.string.greeting_card_text_label)
    val notesLabel = stringResource(
        if (category == GreetingCategory.OTHER) {
            R.string.greeting_card_notes_label_required
        } else {
            R.string.greeting_card_notes_label
        }
    )
    val missingField = when {
        state.character.isBlank() -> characterLabel
        state.text.isBlank() -> textLabel
        category == GreetingCategory.OTHER && state.notes.isBlank() -> notesLabel
        else -> null
    }
    var showMissingField by remember(category) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            CategoryBadge(category)

            CardFormSection(title = characterLabel) {
                CardTextField(
                    value = state.character,
                    onValueChange = onCharacterChanged,
                    label = characterLabel,
                    placeholder = stringResource(R.string.greeting_card_character_hint),
                    singleLine = true
                )
            }

            CardFormSection(title = textLabel) {
                CardTextField(
                    value = state.text,
                    onValueChange = onTextChanged,
                    label = textLabel,
                    minLines = 2,
                    maxLines = 3
                )
            }

            CardFormSection(title = notesLabel) {
                CardTextField(
                    value = state.notes,
                    onValueChange = onNotesChanged,
                    label = notesLabel,
                    minLines = 3,
                    maxLines = 5
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        if (showMissingField && missingField != null) {
            FormErrorMessage(stringResource(R.string.greeting_card_missing_field, missingField))
            Spacer(modifier = Modifier.height(12.dp))
        }
        CardPrimaryButton(
            text = stringResource(R.string.greeting_card_create),
            onClick = {
                if (missingField != null) {
                    showMissingField = true
                } else {
                    onCreateClick()
                }
            },
            enabled = state.status != GreetingCardStatus.Generating
        )
    }
}

@Composable
private fun CardFormSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(bottom = 12.dp)
                .semantics { heading() }
        )
        content()
    }
}

@Composable
private fun CardTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .semantics { contentDescription = label },
        placeholder = { if (placeholder != null) Text(text = placeholder, fontSize = 22.sp) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        maxLines = if (singleLine) 1 else maxLines,
        shape = RoundedCornerShape(20.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline
        ),
        textStyle = LocalTextStyle.current.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)
    )
}

@Composable
private fun CardPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    ElevatedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.elevatedButtonColors(
            containerColor = MaterialTheme.seniorColors.green.strong,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        FitText(
            text = text,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = LocalContentColor.current,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun GeneratingPane() {
    val transition = rememberInfiniteTransition(label = "coffee")
    val scale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "coffeeScale"
    )
    val alpha by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "coffeeAlpha"
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Coffee,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(96.dp)
                .scale(scale)
                .alpha(alpha)
        )
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = stringResource(R.string.greeting_card_generating),
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun DonePane(
    uri: Uri,
    onFinished: () -> Unit,
    onSendToFriendClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = uri,
            contentDescription = stringResource(R.string.greeting_card_done),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DoneActionButton(
                text = stringResource(R.string.greeting_card_done_button),
                icon = Icons.Default.PhotoLibrary,
                containerColor = MaterialTheme.colorScheme.primary,
                onClick = onFinished,
                modifier = Modifier.weight(1f)
            )
            DoneActionButton(
                text = stringResource(R.string.greeting_card_send_button),
                icon = Icons.AutoMirrored.Filled.Send,
                containerColor = MaterialTheme.seniorColors.green.strong,
                onClick = onSendToFriendClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DoneActionButton(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 96.dp),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(8.dp),
        colors = ButtonDefaults.elevatedButtonColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = text,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FailedPane(
    error: GreetingCardError,
    onTryAgain: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        FormErrorMessage(text = stringResource(errorMessage(error)))
        Spacer(modifier = Modifier.height(24.dp))
        CardPrimaryButton(
            text = stringResource(R.string.greeting_card_try_again),
            onClick = onTryAgain
        )
    }
}

@StringRes
private fun errorMessage(error: GreetingCardError): Int = when (error) {
    GreetingCardError.LIMIT_REACHED -> R.string.greeting_card_error_limit
    GreetingCardError.INVALID_DATA -> R.string.greeting_card_error_invalid
    GreetingCardError.SERVER -> R.string.greeting_card_error_server
    GreetingCardError.UNKNOWN -> R.string.greeting_card_error_unknown
}
