package pl.zpi.seniorassistant.data.repository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.core.network.CategoryDto
import java.io.IOException

class CategoriesRepositoryTest {

    private val api = mockk<BackendApiService>()
    private val repository = CategoriesRepository(api)

    private fun category(id: String, code: String) = CategoryDto(
        id = id,
        code = code,
        requiresConfirmation = false,
        graceMinutes = null,
        notifyCaregiverOnMiss = false,
        allDay = false,
        showInCalendar = true,
        notifyMinutesBefore = emptyList()
    )

    private val categories = listOf(
        category("id-doctor", "DOCTOR"),
        category("id-event", "EVENT")
    )

    @Test
    fun idForCode_knownCode_returnsItsId() = runTest {
        coEvery { api.getCategories() } returns categories

        assertEquals("id-doctor", repository.idForCode("DOCTOR"))
        assertEquals("id-event", repository.idForCode("EVENT"))
    }

    @Test
    fun idForCode_calledRepeatedly_asksTheBackendOnlyOnce() = runTest {
        coEvery { api.getCategories() } returns categories

        repository.idForCode("DOCTOR")
        repository.idForCode("EVENT")
        repository.idForCode("DOCTOR")

        coVerify(exactly = 1) { api.getCategories() }
    }

    @Test
    fun idForCode_unknownCode_returnsNull() = runTest {
        coEvery { api.getCategories() } returns categories

        assertNull(repository.idForCode("SPORT"))
    }

    @Test
    fun idForCode_codeIsCaseSensitive() = runTest {
        coEvery { api.getCategories() } returns categories

        assertNull(repository.idForCode("doctor"))
    }

    @Test
    fun idForCode_networkError_returnsNull() = runTest {
        coEvery { api.getCategories() } throws IOException("offline")

        assertNull(repository.idForCode("DOCTOR"))
    }

    @Test
    fun idForCode_afterNetworkError_triesAgainAndSucceeds() = runTest {
        coEvery { api.getCategories() } throws IOException("offline") andThen categories

        assertNull(repository.idForCode("DOCTOR"))
        assertEquals("id-doctor", repository.idForCode("DOCTOR"))

        coVerify(exactly = 2) { api.getCategories() }
    }

    @Test
    fun idForCode_emptyCategoryList_returnsNullAndAsksAgainNextTime() = runTest {
        coEvery { api.getCategories() } returns emptyList() andThen categories

        assertNull(repository.idForCode("DOCTOR"))
        assertEquals("id-doctor", repository.idForCode("DOCTOR"))
    }
}
