package pl.zpi.seniorassistant.data.repository

import pl.zpi.seniorassistant.core.network.BackendApiService
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoriesRepository @Inject constructor(
    private val api: BackendApiService
) {
    private var idsByCode: Map<String, String> = emptyMap()

    suspend fun idForCode(code: String): String? {
        if (idsByCode.isEmpty()) {
            idsByCode = try {
                api.getCategories().associate { it.code to it.id }
            } catch (e: Exception) {
                return null
            }
        }
        return idsByCode[code]
    }
}