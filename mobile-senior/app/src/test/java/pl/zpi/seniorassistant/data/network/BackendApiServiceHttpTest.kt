package pl.zpi.seniorassistant.data.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/** The real Retrofit service against a fake server: checks addresses, parameters and bodies. */
class BackendApiServiceHttpTest {

    private lateinit var server: MockWebServer
    private lateinit var api: BackendApiService

    private val categoryJson = """
        {
            "id": "c1", "code": "DOCTOR", "requires_confirmation": false,
            "grace_minutes": null, "notify_caregiver_on_miss": false,
            "all_day": false, "show_in_calendar": true,
            "notify_minutes_before": [1440, 60]
        }
    """.trimIndent()

    private val occurrenceJson = """
        {
            "id": null, "reminder_id": "r1",
            "original_scheduled_at": "2026-11-02T07:00:00Z",
            "scheduled_at": "2026-11-02T07:00:00Z",
            "status": "PENDING", "completed_at": null,
            "title": "Wizyta", "description": null,
            "category": $categoryJson
        }
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(BackendApiService::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun respond(body: String, code: Int = 200) {
        server.enqueue(
            MockResponse()
                .setResponseCode(code)
                .setHeader("Content-Type", "application/json")
                .setBody(body)
        )
    }

    @Test
    fun getOccurrences_callsSeniorsOccurrencesWithFromAndTo() = runTest {
        respond("[$occurrenceJson]")

        val result = api.getOccurrences(
            seniorId = "abc-123",
            from = "2026-11-02T00:00:00+01:00",
            to = "2026-11-09T00:00:00+01:00"
        )

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/v1/seniors/abc-123/occurrences", request.requestUrl!!.encodedPath)
        assertEquals("2026-11-02T00:00:00+01:00", request.requestUrl!!.queryParameter("from"))
        assertEquals("2026-11-09T00:00:00+01:00", request.requestUrl!!.queryParameter("to"))
        assertEquals(1, result.size)
        assertEquals("r1", result[0].reminderId)
        assertEquals("DOCTOR", result[0].category.code)
    }

    @Test
    fun getOccurrences_plusInOffsetIsEscaped() = runTest {
        respond("[]")

        api.getOccurrences("abc-123", "2026-11-02T00:00:00+01:00", "2026-11-09T00:00:00+01:00")

        val rawQuery = server.takeRequest().requestUrl!!.encodedQuery!!
        assertFalse("a raw '+' would be read as a space", rawQuery.contains("+"))
        assertTrue(rawQuery.contains("%2B01"))
    }

    @Test
    fun getOccurrences_emptyList_returnsEmptyList() = runTest {
        respond("[]")

        val result = api.getOccurrences("abc-123", "2026-11-02T00:00:00Z", "2026-11-09T00:00:00Z")

        assertTrue(result.isEmpty())
    }

    @Test
    fun getCategories_callsCategoriesWithTrailingSlash() = runTest {
        respond("[$categoryJson]")

        val result = api.getCategories()

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/v1/categories/", request.requestUrl!!.encodedPath)
        assertEquals(1, result.size)
        assertEquals("c1", result[0].id)
        assertTrue(result[0].showInCalendar)
    }

    @Test
    fun createReminder_postsToRemindersWithTrailingSlashAndBackendFieldNames() = runTest {
        respond(
            """
            {
                "id": "r9", "senior_id": "s1", "category_id": "c1",
                "title": "Tabletka", "description": null,
                "starts_at_local": "2026-11-02T08:00:00",
                "rrule": "FREQ=DAILY", "is_active": true
            }
            """.trimIndent(),
            code = 201
        )

        val created = api.createReminder(
            CreateReminderBodyDto(
                seniorId = "s1",
                categoryId = "c1",
                title = "Tabletka",
                startsAtLocal = "2026-11-02T08:00:00",
                rrule = "FREQ=DAILY"
            )
        )

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/reminders/", request.requestUrl!!.encodedPath)

        val body = Gson().fromJson(request.body.readUtf8(), JsonObject::class.java)
        assertEquals("s1", body.get("senior_id").asString)
        assertEquals("c1", body.get("category_id").asString)
        assertEquals("2026-11-02T08:00:00", body.get("starts_at_local").asString)
        assertEquals("FREQ=DAILY", body.get("rrule").asString)

        assertEquals("r9", created.id)
        assertTrue(created.isActive)
    }

    @Test
    fun completeOccurrence_postsToOccurrencesCompleteOfTheReminder() = runTest {
        respond(occurrenceJson.replace("\"PENDING\"", "\"DONE\""))

        val result = api.completeOccurrence(
            reminderId = "r1",
            body = CompleteOccurrenceRequestDto(
                originalScheduledAt = "2026-11-02T07:00:00Z",
                completedAt = "2026-11-02T07:05:00Z"
            )
        )

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/reminders/r1/occurrences/complete", request.requestUrl!!.encodedPath)

        val body = Gson().fromJson(request.body.readUtf8(), JsonObject::class.java)
        assertEquals("2026-11-02T07:00:00Z", body.get("original_scheduled_at").asString)
        assertEquals("2026-11-02T07:05:00Z", body.get("completed_at").asString)

        assertEquals("DONE", result.status)
    }

    @Test
    fun deleteReminder_sendsDeleteAndAcceptsEmpty204() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        val response = api.deleteReminder("r1")

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/reminders/r1", request.requestUrl!!.encodedPath)
        assertTrue(response.isSuccessful)
        assertEquals(204, response.code())
    }

    @Test
    fun deleteReminder_notFound_isReportedAsUnsuccessfulResponse() = runTest {
        respond("""{"detail": "Reminder not found"}""", code = 404)

        val response = api.deleteReminder("missing")

        assertFalse(response.isSuccessful)
        assertEquals(404, response.code())
    }

    @Test
    fun getSenior_callsSeniorByIdAndReadsTimezone() = runTest {
        respond(
            """{"id": "s1", "first_name": "Anna", "last_name": "Kowalska", "timezone": "Europe/Warsaw"}"""
        )

        val senior = api.getSenior("s1")

        val request = server.takeRequest()
        assertEquals("/api/v1/seniors/s1", request.requestUrl!!.encodedPath)
        assertNull(request.getHeader("Authorization"))
        assertEquals("Europe/Warsaw", senior.timezone)
    }
}
