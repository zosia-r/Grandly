package pl.zpi.seniorassistant.data.repository

import kotlinx.coroutines.CancellationException
import pl.zpi.seniorassistant.core.network.BackendApiService
import pl.zpi.seniorassistant.data.database.CategoryDao
import pl.zpi.seniorassistant.data.database.CategoryEntity
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoriesRepository @Inject constructor(
    private val api: BackendApiService,
    private val categoryDao: CategoryDao
) {

    private companion object {
        val FALLBACK = mapOf(
            "MEDICATION" to CategoryEntity("MEDICATION", "", 30, false),
            "MEASUREMENT" to CategoryEntity("MEASUREMENT", "", 60, false),
            "DOCTOR" to CategoryEntity("DOCTOR", "", null, false),
            "BIRTHDAY" to CategoryEntity("BIRTHDAY", "", null, true),
            "EVENT" to CategoryEntity("EVENT", "", null, false),
            "OTHER" to CategoryEntity("OTHER", "", null, false)
        )
    }
    private var categoriesByCode: Map<String, CategoryEntity> = emptyMap()

    suspend fun find(code: String, fetchIfMissing: Boolean = true): CategoryEntity? {
        categoriesByCode[code]?.let { return it }
        if (categoriesByCode.isEmpty()) {
            categoriesByCode = categoryDao.getAllCategories().associateBy { it.code }
            categoriesByCode[code]?.let { return it }
        }
        if (fetchIfMissing) refresh()
        return categoriesByCode[code] ?: FALLBACK[code]
    }

    suspend fun refresh() {
        val fetched = try {
            api.getCategories()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        if (fetched.isEmpty()) return

        val entities = fetched.map {
            CategoryEntity(
                code = it.code,
                id = it.id,
                graceMinutes = it.graceMinutes,
                allDay = it.allDay
            )
        }
        categoryDao.replaceAllCategories(entities)
        categoriesByCode = entities.associateBy { it.code }
    }

    suspend fun idForCode(code: String): String? = find(code)?.id?.takeIf { it.isNotEmpty() }
}