package pl.zpi.seniorassistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dagger.hilt.android.AndroidEntryPoint
import pl.zpi.seniorassistant.core.designsystem.SeniorBottomBar
import pl.zpi.seniorassistant.core.designsystem.SeniorTopBar
import pl.zpi.seniorassistant.core.navigation.NavRoute
import pl.zpi.seniorassistant.feature.start.StartScreen

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // TODO our theme
            MainLayout()
        }
    }
}

@Composable
fun MainLayout() {
    Scaffold(
        containerColor = Color(0xFFF5F5F5),
        topBar = { SeniorTopBar() },
        bottomBar = {
            SeniorBottomBar(
                currentRoute = NavRoute.Start,
                onNavigate = {
                // TODO NavController }
                }
            )
        }
    ) { innerPadding ->
        StartScreen(
            modifier = Modifier.padding(innerPadding),
            onCallClick = { /* TODO */ },
            onSmsClick = { /* TODO */ },
            onPhotosClick = { /* TODO */ }
        )
    }
}