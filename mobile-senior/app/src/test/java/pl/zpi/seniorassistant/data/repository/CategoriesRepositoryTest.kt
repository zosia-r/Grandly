package pl.zpi.seniorassistant.data.repository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zpi.seniorassistant.data.network.BackendApiService
import pl.zpi.seniorassistant.data.network.CategoryDto
import pl.zpi.seniorassistant.data.database.CategoryDao
import pl.zpi.seniorassistant.data.database.CategoryEntity
import java.io.IOException

class CategoriesRepositoryTest {

    private val api = mockk<BackendApiService>()
    private val dao = mockk<CategoryDao> {
        coEvery { getAllCategories() } returns emptyList()
        coEvery { replaceAllCategories(any()) } returns Unit
    }
    private val repository = CategoriesRepository(api, dao)

    private fun category(
        id: String,
        code: String,
        graceMinutes: Int? = null,
        allDay: Boolean = false
    ) = CategoryDto(
        id = id,
        code = code,
        requiresConfirmation = false,
        graceMinutes = graceMinutes,
        notifyCaregiverOnMiss = false,
        allDay = allDay,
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

    @Test
    fun idForCode_savedInTheDatabase_doesNotAskTheBackend() = runTest {
        coEvery { dao.getAllCategories() } returns listOf(CategoryEntity("DOCTOR", "id-doctor", null, false))

        assertEquals("id-doctor", repository.idForCode("DOCTOR"))

        coVerify(exactly = 0) { api.getCategories() }
    }

    @Test
    fun idForCode_onlyTheBuiltInDefaults_returnsNullBecauseTheyHaveNoId() = runTest {
        coEvery { api.getCategories() } throws IOException("offline")

        assertNull(repository.idForCode("MEDICATION"))
    }

    @Test
    fun find_savedInTheDatabase_returnsItWithoutTheBackend() = runTest {
        val saved = CategoryEntity("MEDICATION", "id-med", 45, false)
        coEvery { dao.getAllCategories() } returns listOf(saved)

        val found = repository.find("MEDICATION")

        assertEquals(saved, found)
        coVerify(exactly = 0) { api.getCategories() }
    }

    @Test
    fun find_calledRepeatedly_readsTheDatabaseOnlyOnce() = runTest {
        coEvery { dao.getAllCategories() } returns listOf(CategoryEntity("DOCTOR", "id-doctor", null, false))

        repository.find("DOCTOR")
        repository.find("DOCTOR")
        repository.find("DOCTOR")

        coVerify(exactly = 1) { dao.getAllCategories() }
    }

    @Test
    fun find_emptyDatabase_downloadsTheCategoriesAndSavesThem() = runTest {
        val saved = slot<List<CategoryEntity>>()
        coEvery { dao.replaceAllCategories(capture(saved)) } returns Unit
        coEvery { api.getCategories() } returns listOf(
            category("id-med", "MEDICATION", graceMinutes = 30),
            category("id-birthday", "BIRTHDAY", allDay = true)
        )

        repository.find("MEDICATION")

        assertEquals(
            listOf(
                CategoryEntity("MEDICATION", "id-med", 30, false),
                CategoryEntity("BIRTHDAY", "id-birthday", null, true)
            ),
            saved.captured
        )
    }

    @Test
    fun find_afterDownloading_returnsTheDownloadedValues() = runTest {
        coEvery { api.getCategories() } returns listOf(category("id-med", "MEDICATION", graceMinutes = 99))

        val found = repository.find("MEDICATION")

        assertEquals("id-med", found?.id)
        assertEquals(99, found?.graceMinutes)
    }

    @Test
    fun find_codeMissingInTheDatabase_downloadsAgainAndFindsIt() = runTest {
        coEvery { dao.getAllCategories() } returns listOf(CategoryEntity("DOCTOR", "id-doctor", null, false))
        coEvery { api.getCategories() } returns listOf(
            category("id-doctor", "DOCTOR"),
            category("id-new", "SPORT", graceMinutes = 10)
        )

        val found = repository.find("SPORT")

        assertEquals("id-new", found?.id)
        assertEquals(10, found?.graceMinutes)
    }

    @Test
    fun find_offlineAndNothingSaved_fallsBackToTheBuiltInDefaults() = runTest {
        coEvery { api.getCategories() } throws IOException("offline")

        val medication = repository.find("MEDICATION")
        val measurement = repository.find("MEASUREMENT")
        val birthday = repository.find("BIRTHDAY")
        val doctor = repository.find("DOCTOR")

        assertEquals(30, medication?.graceMinutes)
        assertEquals(60, measurement?.graceMinutes)
        assertNull(doctor?.graceMinutes)
        assertTrue(birthday?.allDay == true)
        assertFalse(medication?.allDay == true)
    }

    @Test
    fun find_unknownCodeAndOffline_returnsNull() = runTest {
        coEvery { api.getCategories() } throws IOException("offline")

        assertNull(repository.find("SPORT"))
    }

    @Test
    fun find_withoutFetching_neverAsksTheBackend() = runTest {
        repository.find("MEDICATION", fetchIfMissing = false)

        coVerify(exactly = 0) { api.getCategories() }
    }

    @Test
    fun find_withoutFetching_nothingSaved_fallsBackToTheBuiltInDefaults() = runTest {
        val found = repository.find("MEDICATION", fetchIfMissing = false)

        assertEquals(30, found?.graceMinutes)
        assertFalse(found?.allDay == true)
    }

    @Test
    fun find_withoutFetching_savedValuesWinOverTheDefaults() = runTest {
        coEvery { dao.getAllCategories() } returns listOf(CategoryEntity("MEDICATION", "id-med", 45, false))

        val found = repository.find("MEDICATION", fetchIfMissing = false)

        assertEquals(45, found?.graceMinutes)
    }

    @Test
    fun find_withoutFetching_unknownCode_returnsNull() = runTest {
        assertNull(repository.find("SPORT", fetchIfMissing = false))
    }

    @Test
    fun refresh_success_replacesWhatIsSavedAndUpdatesTheMemory() = runTest {
        coEvery { dao.getAllCategories() } returns listOf(CategoryEntity("MEDICATION", "id-med", 30, false))
        coEvery { api.getCategories() } returns listOf(category("id-med", "MEDICATION", graceMinutes = 15))

        repository.refresh()
        val found = repository.find("MEDICATION", fetchIfMissing = false)

        coVerify(exactly = 1) { dao.replaceAllCategories(any()) }
        assertEquals(15, found?.graceMinutes)
        coVerify(exactly = 0) { dao.getAllCategories() }
    }

    @Test
    fun refresh_networkError_keepsWhatIsSaved() = runTest {
        coEvery { api.getCategories() } throws IOException("offline")

        repository.refresh()

        coVerify(exactly = 0) { dao.replaceAllCategories(any()) }
    }

    @Test
    fun refresh_emptyList_keepsWhatIsSaved() = runTest {
        coEvery { api.getCategories() } returns emptyList()

        repository.refresh()

        coVerify(exactly = 0) { dao.replaceAllCategories(any()) }
    }
}
