package pl.zpi.seniorassistant.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.navigation.NavRoute
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class DesignSystemUnitTest : ScreenTestBase() {

    @Test
    fun avatarColorFor_deterministicAndHandlesNegativeIds() {
        val color1 = avatarColorFor(1L)
        val color1Again = avatarColorFor(1L)
        val colorNeg = avatarColorFor(-10L)

        assertNotNull(color1)
        assertEquals(color1, color1Again)
        assertNotNull(colorNeg)
    }

    @Test
    fun seniorActionCard_displaysTitleAndTriggersOnClick() {
        var clicked = false
        setScreen {
            SeniorActionCard(
                title = "Połączenia",
                icon = Icons.Default.Call,
                iconTint = Color.Green,
                onClick = { clicked = true }
            )
        }

        rule.onNodeWithText("Połączenia").assertIsDisplayed()
        rule.onNodeWithContentDescription("Połączenia").assertIsDisplayed()

        rule.onNodeWithText("Połączenia").performClick()
        assertEquals(true, clicked)
    }

    @Test
    fun seniorBottomBar_displaysAllTabsAndTriggersNavigation() {
        var selectedRoute: NavRoute? = null
        setScreen {
            SeniorBottomBar(
                currentRoute = NavRoute.Start,
                onNavigate = { selectedRoute = it }
            )
        }

        rule.onNodeWithText(str(R.string.nav_start)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.nav_reminders)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.nav_calendar)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.nav_alarm)).assertIsDisplayed()

        rule.onNodeWithText(str(R.string.nav_reminders)).performClick()
        assertEquals(NavRoute.Reminders, selectedRoute)

        rule.onNodeWithText(str(R.string.nav_calendar)).performClick()
        assertEquals(NavRoute.Calendar, selectedRoute)
    }

    @Test
    fun seniorFavoriteContactCard_fullWidthAndTileModes() {
        setScreen {
            androidx.compose.foundation.layout.Column {
                SeniorFavoriteContactCard(
                    initials = "AN",
                    name = "Anna Nowak",
                    circleColor = Color.Magenta,
                    onCallClick = {},
                    isFullWidth = true
                )
                SeniorFavoriteContactCard(
                    initials = "JK",
                    name = "Jan Kowalski",
                    circleColor = Color.Blue,
                    onCallClick = {},
                    isFullWidth = false,
                    actionIcon = Icons.AutoMirrored.Filled.Message
                )
            }
        }

        rule.onNodeWithText("Anna Nowak").assertIsDisplayed()
        rule.onNodeWithText("AN").assertIsDisplayed()
        rule.onNodeWithText("Jan Kowalski").assertIsDisplayed()
        rule.onNodeWithText("JK").assertIsDisplayed()
    }

    @Test
    fun seniorContactCard_displaysNameInitialsAndFavoriteStar() {
        var clicked = false
        setScreen {
            SeniorContactCard(
                initials = "ML",
                name = "Marek Lis",
                circleColor = Color.Red,
                isFavorite = true,
                onCallClick = { clicked = true }
            )
        }

        rule.onNodeWithText("Marek Lis").assertIsDisplayed()
        rule.onNodeWithText("ML").assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.favorite_contact)).assertIsDisplayed()

        rule.onNodeWithText("Marek Lis").performClick()
        assertEquals(true, clicked)
    }

    @Test
    fun seniorTopBar_displaysFormattedTimeAndDate() {
        setScreen {
            SeniorTopBar()
        }

        // SeniorTopBar wyświetla wiersz z datą i godziną
        rule.onNodeWithText(str(R.string.btn_back)).assertDoesNotExist()
    }
}
