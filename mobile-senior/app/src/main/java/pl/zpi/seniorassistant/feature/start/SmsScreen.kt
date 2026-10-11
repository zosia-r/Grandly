package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.telephony.PhoneNumberUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.utils.SmsNotificationRouter
import pl.zpi.seniorassistant.core.utils.sendDirectSms
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.data.model.SmsMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CallViewModel = hiltViewModel()
) {
    val contacts by viewModel.contacts.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val pendingPhoneNumber by SmsNotificationRouter.pendingPhoneNumber.collectAsState()

    var selectedContact by remember { mutableStateOf<SeniorContact?>(null) }
    var messageText by remember { mutableStateOf("") }
    var isDropdownExpanded by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val listState = rememberLazyListState()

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
            viewModel.addOptimisticSentMessage(textToSend)
            messageText = ""
        } else if (!isGranted) {
            Toast.makeText(context, "Brak uprawnień do wysłania SMS", Toast.LENGTH_SHORT).show()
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
                PhoneNumberUtils.compare(contact.number, targetNumber)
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
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Górny pasek z przyciskiem Wróć
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ElevatedButton(
                onClick = onBackClick,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.elevatedButtonColors(containerColor = Color.White),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Color(0xFF003366))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.btn_back),
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF003366),
                    fontSize = 16.sp
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.title_send_sms),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF003366)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Wybór odbiorcy (Dropdown)
        Column(modifier = Modifier.fillMaxWidth()) {
            ElevatedCard(
                onClick = { isDropdownExpanded = !isDropdownExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedContact?.name ?: stringResource(R.string.hint_select_recipient),
                        fontSize = 18.sp,
                        fontWeight = if (selectedContact != null) FontWeight.Bold else FontWeight.Normal,
                        color = if (selectedContact != null) Color(0xFF003366) else Color.Gray,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.Gray)
                }
            }

            if (isDropdownExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 250.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(contacts) { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedContact = contact
                                        isDropdownExpanded = false
                                    }
                                    .padding(horizontal = 24.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = contact.name,
                                    fontSize = 18.sp,
                                    color = Color(0xFF003366),
                                    fontWeight = if (contact.isFavorite) FontWeight.Bold else FontWeight.Normal
                                )
                                if (contact.isFavorite) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFFFC107),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Sekcja historii wiadomości (Czat)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                selectedContact == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Wybierz osobę z listy powyżej,\naby zobaczyć rozmowę.",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                messages.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Brak wiadomości z: ${selectedContact!!.name}.\nNapisz pierwszą wiadomość poniżej!",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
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
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Kompaktowe pole do wpisywania nowej wiadomości
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp, max = 92.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
        ) {
            TextField(
                value = messageText,
                onValueChange = { messageText = it },
                placeholder = {
                    Text(
                        stringResource(R.string.hint_type_message),
                        color = Color.Gray,
                        fontSize = 16.sp
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
                textStyle = LocalTextStyle.current.copy(fontSize = 18.sp, color = Color(0xFF003366)),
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
                onClick = { /* TODO: Dyktowanie głosowe */ },
                modifier = Modifier
                    .weight(1f)
                    .height(72.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = Color(0xFF1976D2),
                    contentColor = Color.White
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
            val sendColor = if (canSend) Color(0xFF4CAF50) else Color.LightGray

            ElevatedButton(
                onClick = {
                    if (canSend) {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                            val textToSend = messageText
                            val number = selectedContact!!.number
                            sendDirectSms(context, number, textToSend)
                            SmsNotificationRouter.saveSentSmsToSystemDb(context, number, textToSend)
                            viewModel.addOptimisticSentMessage(textToSend)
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
                    contentColor = Color.White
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

@Composable
fun SmsBubble(message: SmsMessage) {
    val isFromMe = message.isFromMe
    val bubbleColor = if (isFromMe) Color(0xFF0052CC) else Color.White
    val textColor = if (isFromMe) Color.White else Color(0xFF003366)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        ElevatedCard(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .border(
                    width = if (isFromMe) 0.dp else 2.dp,
                    color = if (isFromMe) Color.Transparent else Color(0xFF1976D2),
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