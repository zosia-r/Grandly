package pl.zpi.seniorassistant.core.network

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenAuthenticator @Inject constructor(
    private val firebaseAuth: FirebaseAuth
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {

        if (response.priorResponse != null) return null

        val user = firebaseAuth.currentUser ?: return null
        val token = runCatching { Tasks.await(user.getIdToken(true)).token }.getOrNull()
            ?: return null

        return response.request.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
    }
}