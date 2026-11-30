package pl.zpi.seniorassistant.feature.start.sms

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.notifications.SmsNotificationRouter
import pl.zpi.seniorassistant.core.utils.PhoneUtils
import pl.zpi.seniorassistant.data.model.SeniorContact
import pl.zpi.seniorassistant.feature.start.CallViewModel

@Composable
fun SmsScreen(
    onBackClick: () -> Unit,
    onContactClick: (SeniorContact) -> Unit,
    modifier: Modifier = Modifier,
    onDialpadClick: (() -> Unit)? = null,
    viewModel: CallViewModel = hiltViewModel()
) {
    val contacts by viewModel.contacts.collectAsState()
    val isContactsLoading by viewModel.isContactsLoading.collectAsState()
    val pendingPhoneNumber by SmsNotificationRouter.pendingPhoneNumber.collectAsState()

    val context = LocalContext.current

    val initialPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.READ_CONTACTS] == true) {
            viewModel.fetchContacts()
        } else {
            viewModel.onContactsUnavailable()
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
        val hasContactsPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasContactsPermission) {
            viewModel.fetchContacts()
        }

        val isAlreadyDefaultSms = Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        if (!isAlreadyDefaultSms) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    defaultSmsAppLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
                } else if (!hasContactsPermission) {
                    viewModel.onContactsUnavailable()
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
            SmsNotificationRouter.pendingPhoneNumber.value = null
            onContactClick(matchedContact)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        SmsHeader(
            title = stringResource(R.string.title_send_sms),
            onBackClick = onBackClick
        )

        Spacer(modifier = Modifier.height(24.dp))

        SmsContactList(
            contacts = contacts,
            onContactClick = onContactClick,
            onDialpadClick = { onDialpadClick?.invoke() },
            modifier = Modifier.weight(1f),
            isLoading = isContactsLoading
        )
    }
}
