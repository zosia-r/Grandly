package pl.zpi.seniorassistant.feature.calendar

import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import io.mockk.verify
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase
import java.time.LocalDate

class CalendarScreenTest : ScreenTestBase() {

    private val eventsFlow = MutableStateFlow<Map<LocalDate, List<CalendarEvent>>>(emptyMap())
    private val refreshingFlow = MutableStateFlow(false)
    private val vm = mockk<CalendarViewModel>(relaxed = true) {
        every { events } returns eventsFlow
        every { isRefreshing } returns refreshingFlow
    }

    private fun show(
        eventsMap: Map<LocalDate, List<CalendarEvent>> = emptyMap(),
        onAddEvent: () -> Unit = {},
        onDayClick: (LocalDate) -> Unit = {},
        onEventClick: (Long) -> Unit = {}
    ) {
        eventsFlow.value = eventsMap
        setScreen {
            CalendarScreen(
                onAddEventClick = onAddEvent,
                onDayClick = onDayClick,
                onEventClick = onEventClick,
                viewModel = vm
            )
        }
    }

    @Test
    fun calendarScreen_clickingToday_reportsTheDate() {
        val clicked = mutableListOf<LocalDate>()
        show(onDayClick = { clicked += it })

        rule.onNodeWithText(LocalDate.now().dayOfMonth.toString()).performClick()

        assertEquals(listOf(LocalDate.now()), clicked)
    }

    @Test
    fun calendarScreen_clickingPastDay_doesNothing() {
        val clicked = mutableListOf<LocalDate>()
        show(onDayClick = { clicked += it })
        rule.onNodeWithContentDescription(str(R.string.calendar_prev_week)).performClick()

        rule.onNodeWithText(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1).dayOfMonth.toString())
            .performClick()

        assertEquals(emptyList<LocalDate>(), clicked)
    }

    @Test
    fun calendarScreen_displaysNavigationAndAddNewButton() {
        show()

        rule.onNodeWithContentDescription(str(R.string.calendar_prev_week)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.calendar_next_week)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_add_new_event)).assertIsDisplayed()
    }

    @Test
    fun calendarScreen_navigatingWeeks_showsBackToTodayButton() {
        show()

        rule.onNodeWithContentDescription(str(R.string.calendar_next_week)).performClick()

        rule.onNodeWithText(str(R.string.calendar_back_to_today).uppercase()).assertIsDisplayed()

        rule.onNodeWithText(str(R.string.calendar_back_to_today).uppercase()).performClick()

        rule.onNodeWithText(str(R.string.calendar_back_to_today).uppercase()).assertDoesNotExist()
    }

    @Test
    fun calendarScreen_clickingPrevWeek_showsBackToTodayButton() {
        show()

        rule.onNodeWithContentDescription(str(R.string.calendar_prev_week)).performClick()

        rule.onNodeWithText(str(R.string.calendar_back_to_today).uppercase()).assertIsDisplayed()
    }

    @Test
    fun calendarScreen_rendersEventsForToday() {
        val today = LocalDate.now()
        val event = CalendarEvent(1L, "Lekarz", "10:00", today)
        show(mapOf(today to listOf(event)))

        rule.onNodeWithText("10:00").assertIsDisplayed()
        rule.onNodeWithText("LEKARZ").assertIsDisplayed()
    }

    @Test
    fun calendarScreen_clickingTodaysEvent_opensTheEventNotTheDay() {
        val today = LocalDate.now()
        val dayClicks = mutableListOf<LocalDate>()
        val eventClicks = mutableListOf<Long>()
        show(
            eventsMap = mapOf(today to listOf(CalendarEvent(7L, "Lekarz", "10:00", today))),
            onDayClick = { dayClicks += it },
            onEventClick = { eventClicks += it }
        )

        rule.onNodeWithText("LEKARZ").performClick()

        assertEquals(listOf(7L), eventClicks)
        assertEquals(emptyList<LocalDate>(), dayClicks)
    }

    @Test
    fun calendarScreen_eventIsAnnouncedAsButtonWithOpenLabel() {
        val today = LocalDate.now()
        show(mapOf(today to listOf(CalendarEvent(7L, "Lekarz", "10:00", today))))

        rule.onNodeWithText("LEKARZ")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(
                SemanticsMatcher("has open event label") {
                    it.config.getOrNull(SemanticsActions.OnClick)?.label == str(R.string.calendar_open_event)
                }
            )
    }

    @Test
    fun calendarScreen_clickingAddNew_invokesCallback() {
        var addClicked = false
        show(onAddEvent = { addClicked = true })

        rule.onNodeWithText(str(R.string.btn_add_new_event)).performClick()

        assertEquals(true, addClicked)
    }

    @Test
    fun calendarScreen_supportsCustomModifier() {
        setScreen {
            CalendarScreen(
                onAddEventClick = {},
                onDayClick = {},
                onEventClick = {},
                modifier = androidx.compose.ui.Modifier,
                viewModel = vm
            )
        }
        rule.onNodeWithContentDescription(str(R.string.calendar_prev_week)).assertIsDisplayed()
    }

    private fun thisMonday(): LocalDate =
        LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    @Test
    fun calendarScreen_enteringTheScreen_loadsTheCurrentWeek() {
        show()

        verify(atLeast = 1) { vm.loadEventsForWeek(thisMonday()) }
    }

    @Test
    fun calendarScreen_pullingDown_refreshesTheCurrentWeek() {
        show()

        rule.onNodeWithText(LocalDate.now().dayOfMonth.toString()).performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 800f, durationMillis = 400)
        }
        rule.waitForIdle()

        verify(atLeast = 1) { vm.pullToRefresh(thisMonday()) }
    }

    @Test
    fun calendarScreen_pullingDownAfterChangingTheWeek_refreshesThatWeek() {
        show()
        rule.onNodeWithContentDescription(str(R.string.calendar_next_week)).performClick()
        val nextMonday = thisMonday().plusWeeks(1)

        rule.onNodeWithText(nextMonday.dayOfMonth.toString()).performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 800f, durationMillis = 400)
        }
        rule.waitForIdle()

        verify(atLeast = 1) { vm.pullToRefresh(nextMonday) }
    }

    @Test
    fun calendarScreen_changingTheWeek_loadsThatWeek() {
        show()

        rule.onNodeWithContentDescription(str(R.string.calendar_next_week)).performClick()
        rule.waitForIdle()

        verify(atLeast = 1) { vm.loadEventsForWeek(thisMonday().plusWeeks(1)) }
    }

    @Test
    fun calendarScreen_whileRefreshing_theEventsAreStillShown() {
        val today = LocalDate.now()
        refreshingFlow.value = true
        show(mapOf(today to listOf(CalendarEvent(1L, "Lekarz", "10:00", today))))

        rule.onNodeWithText("LEKARZ").assertIsDisplayed()
    }
}
