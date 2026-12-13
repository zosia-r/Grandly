package pl.zpi.seniorassistant

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import pl.zpi.seniorassistant.data.repository.AccountRepository
import pl.zpi.seniorassistant.ui.navigation.NavRoute
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val accountRepository: AccountRepository
) : ViewModel() {

    val startDestination: String = when {
        !accountRepository.isOnboardingCompleted() -> NavRoute.Onboarding.route
        accountRepository.needsPairing() -> NavRoute.Pairing.route
        else -> NavRoute.Start.route
    }

    fun signedOut(): Flow<Unit> = accountRepository.signedOut()

    fun onOnboardingFinished(): String {
        accountRepository.setOnboardingCompleted()
        return if (accountRepository.needsPairing()) NavRoute.Pairing.route else NavRoute.Start.route
    }
}
