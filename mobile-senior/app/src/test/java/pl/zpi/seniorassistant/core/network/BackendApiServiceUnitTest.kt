package pl.zpi.seniorassistant.core.network

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class BackendApiServiceUnitTest {

    @Test
    fun serviceInterface_canBeCreatedByRetrofit() {
        val retrofit = Retrofit.Builder()
            .baseUrl("http://localhost:8080/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val service = retrofit.create(BackendApiService::class.java)

        assertNotNull(service)
    }

    @Test
    fun remindersEndpoints_signaturesAndMocking() = runTest {
        val fakeService = object : BackendApiService {
            override suspend fun getRemindersForRange(startDate: String, endDate: String): List<ReminderDto> {
                assertEquals("2025-05-05", startDate)
                assertEquals("2025-05-11", endDate)
                return listOf(
                    ReminderDto(
                        id = "uuid-1",
                        title = "Aspiryna",
                        category = "MEDICATION",
                        timeLabel = "08:00",
                        date = "2025-05-05",
                        rule = "FREQ=DAILY",
                        isDone = false
                    )
                )
            }

            override suspend fun createReminder(request: CreateReminderRequestDto): ReminderDto {
                assertEquals("Aspiryna", request.title)
                assertEquals("MEDICATION", request.category)
                return ReminderDto(
                    id = "uuid-2",
                    title = request.title,
                    category = request.category,
                    timeLabel = request.timeLabel,
                    date = request.date,
                    rule = request.rule,
                    isDone = false
                )
            }

            override suspend fun updateReminderStatus(id: String, request: UpdateStatusRequestDto): Response<Unit> {
                assertEquals("uuid-2", id)
                assertTrue(request.isDone)
                return Response.success(Unit)
            }

            override suspend fun deleteReminder(id: String): Response<Unit> {
                assertEquals("uuid-2", id)
                return Response.success(Unit)
            }

            override suspend fun claimPairingCode(request: PairingClaimRequestDto): PairingClaimResponseDto =
                TODO("not used in this test")

            override suspend fun getSenior(authorization: String, seniorId: String): SeniorDto =
                TODO("not used in this test")
        }

        val list = fakeService.getRemindersForRange("2025-05-05", "2025-05-11")
        assertEquals(1, list.size)
        assertEquals("uuid-1", list[0].id)

        val created = fakeService.createReminder(
            CreateReminderRequestDto("Aspiryna", "MEDICATION", "08:00", "2025-05-05", "FREQ=DAILY")
        )
        assertEquals("uuid-2", created.id)

        val updateRes = fakeService.updateReminderStatus("uuid-2", UpdateStatusRequestDto(true))
        assertTrue(updateRes.isSuccessful)

        val deleteRes = fakeService.deleteReminder("uuid-2")
        assertTrue(deleteRes.isSuccessful)
    }
}
