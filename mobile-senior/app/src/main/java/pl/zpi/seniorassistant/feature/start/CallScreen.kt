package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.designsystem.LimitedFontScale
import pl.zpi.seniorassistant.ui.designsystem.OneLineFitText
import pl.zpi.seniorassistant.ui.designsystem.ScreenTitle
import pl.zpi.seniorassistant.ui.designsystem.LoadingIndicator
import pl.zpi.seniorassistant.ui.designsystem.SeniorContactCard
import pl.zpi.seniorassistant.ui.designsystem.SeniorFavoriteContactCard
import pl.zpi.seniorassistant.ui.designsystem.avatarColorFor
import pl.zpi.seniorassistant.ui.theme.seniorColors

@Composable
fun CallScreen(
    onBackClick: () -> Unit,
    onDialpadClick: () -> Unit,
    onContactClick: (String, String, Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CallViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val contacts by viewModel.contacts.collectAsState()
    val isContactsLoading by viewModel.isContactsLoading.collectAsState()
    val loadingLabel = stringResource(R.string.contacts_loading)

    val favorites = remember(contacts) { contacts.filter { it.isFavorite } }
    val otherContacts = remember(contacts) { contacts.filter { !it.isFavorite } }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            viewModel.fetchContacts()
        } else {
            viewModel.onContactsUnavailable()
        }
    }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            viewModel.fetchContacts()
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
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

                ScreenTitle(
                    text = stringResource(R.string.title_who_to_call),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isContactsLoading && contacts.isEmpty()) {
                item {
                    LoadingIndicator(label = loadingLabel, modifier = Modifier.fillParentMaxSize())
                }
            }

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
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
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
                            onCallClick = { onContactClick(contact.name, contact.number, contact.id) },
                            isFullWidth = true,
                            photoUri = contact.photoUri
                        )
                    }
                } else {
                    val pairs = favorites.chunked(2)
                    items(pairs, key = { pair -> "fav_row_${pair.first().id}" }) { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            for (contact in pair) {
                                SeniorFavoriteContactCard(
                                    initials = contact.initials,
                                    name = contact.name,
                                    circleColor = avatarColorFor(contact.id),
                                    onCallClick = { onContactClick(contact.name, contact.number, contact.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    isFullWidth = false,
                                    photoUri = contact.photoUri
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
                            modifier = Modifier
                                .padding(top = 8.dp, bottom = 4.dp)
                                .semantics { heading() }
                        )
                    }
                }

                items(otherContacts, key = { "other_${it.id}" }) { contact ->
                    SeniorContactCard(
                        initials = contact.initials,
                        name = contact.name,
                        circleColor = avatarColorFor(contact.id),
                        isFavorite = false,
                        onCallClick = {
                            onContactClick(contact.name, contact.number, contact.id)
                        },
                        photoUri = contact.photoUri
                    )
                }
            }

            if (contacts.isEmpty() && !isContactsLoading) {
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
            onClick = onDialpadClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Icon(Icons.Default.Dialpad, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(16.dp))
            OneLineFitText(
                text = stringResource(R.string.btn_enter_number),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}
