package pl.zpi.seniorassistant.feature.start

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.TextStyle
import pl.zpi.seniorassistant.ui.designsystem.FitText
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.utils.makeDirectCall
import pl.zpi.seniorassistant.ui.theme.seniorColors

@Composable
fun CallConfirmationScreen(
    contactName: String,
    contactNumber: String,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CallConfirmationViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val photoUri by viewModel.photoUri.collectAsState()
    var numberToCall by remember { mutableStateOf<String?>(null) }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            numberToCall?.let { makeDirectCall(context, it) }
        }
        numberToCall = null
    }

    val hasPhoto = !photoUri.isNullOrEmpty()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = if (hasPhoto) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
            }.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (hasPhoto) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(photoUri)
                            .size(Size(1024, 1024))
                            .build(),
                        contentDescription = contactName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                            .clip(RoundedCornerShape(32.dp))
                            .border(4.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(32.dp))
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            val displayIdentifier = if (contactName.isNotBlank() && contactName != "null") {
                contactName
            } else {
                contactNumber
            }

            Text(
                text = stringResource(id = R.string.call_confirm_message),
                fontSize = 28.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            BasicText(
                text = displayIdentifier,
                style = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 2,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 20.sp,
                    maxFontSize = 40.sp
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            ElevatedButton(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                        makeDirectCall(context, contactNumber)
                    } else {
                        numberToCall = contactNumber
                        callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp),
                shape = RoundedCornerShape(32.dp),
                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = MaterialTheme.seniorColors.green.strong,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                FitText(
                    text = stringResource(id = R.string.btn_call),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = LocalContentColor.current,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(24.dp))

            OutlinedButton(
                onClick = onCancelClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp),
                shape = RoundedCornerShape(32.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.seniorColors.red.strong
                )
            ) {
                FitText(
                    text = stringResource(id = R.string.btn_cancel),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = LocalContentColor.current,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
