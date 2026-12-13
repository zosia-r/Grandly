package pl.zpi.seniorassistant.data.repository

import android.util.Log
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import pl.zpi.seniorassistant.data.network.BackendApiService
import pl.zpi.seniorassistant.data.network.PairingClaimRequestDto
import pl.zpi.seniorassistant.data.network.StandaloneSeniorRegisterDto
import retrofit2.HttpException
import java.io.IOException
import java.time.ZoneId
import javax.inject.Inject

private const val HTTP_BAD_REQUEST = 400

enum class PairingError { INVALID_CODE, NO_CONNECTION, SIGN_IN, GENERIC }

sealed interface PairingResult {
    data object Success : PairingResult
    data class Failure(val error: PairingError) : PairingResult
}

class PairingRepository @Inject constructor(
    private val api: BackendApiService,
    private val firebaseAuth: FirebaseAuth,
    private val session: SeniorSession
) {

    fun hasStandaloneAccount(): Boolean = session.isStandalone() && firebaseAuth.currentUser != null

    suspend fun claimCode(code: String): PairingResult = try {
        val response = api.claimPairingCode(PairingClaimRequestDto(code))
        firebaseAuth.signInWithCustomToken(response.customToken).await()
        session.setStandalone(false)
        PairingResult.Success
    } catch (e: HttpException) {
        if (e.code() == HTTP_BAD_REQUEST) {
            PairingResult.Failure(PairingError.INVALID_CODE)
        } else {
            PairingResult.Failure(PairingError.GENERIC)
        }
    } catch (e: IOException) {
        PairingResult.Failure(PairingError.NO_CONNECTION)
    } catch (e: FirebaseException) {
        PairingResult.Failure(PairingError.SIGN_IN)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("PairingRepository", "Pairing failed: ${e.javaClass.simpleName}")
        PairingResult.Failure(PairingError.GENERIC)
    }

    suspend fun registerStandalone(): PairingResult {
        val result = try {
            if (firebaseAuth.currentUser?.isAnonymous != true) {
                firebaseAuth.signInAnonymously().await()
            }
            api.registerStandaloneSenior(StandaloneSeniorRegisterDto(ZoneId.systemDefault().id))
            session.setStandalone(true)
            PairingResult.Success
        } catch (e: IOException) {
            PairingResult.Failure(PairingError.NO_CONNECTION)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PairingRepository", "Standalone sign-up failed: ${e.javaClass.simpleName}")
            PairingResult.Failure(PairingError.GENERIC)
        }
        if (result is PairingResult.Failure && firebaseAuth.currentUser?.isAnonymous == true) {
            firebaseAuth.signOut()
        }
        return result
    }
}
