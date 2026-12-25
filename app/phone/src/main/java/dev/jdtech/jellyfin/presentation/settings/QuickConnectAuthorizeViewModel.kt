package dev.jdtech.jellyfin.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.repository.JellyfinRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

data class QuickConnectAuthorizeState(
    val isLoading: Boolean = false,
    val authorized: Boolean? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class QuickConnectAuthorizeViewModel
@Inject
constructor(private val repository: JellyfinRepository) : ViewModel() {
    private val _state = MutableStateFlow(QuickConnectAuthorizeState())
    val state = _state.asStateFlow()

    fun authorize(code: String) {
        viewModelScope.launch {
            _state.value = QuickConnectAuthorizeState(isLoading = true)
            try {
                val success = repository.authorizeQuickConnect(code)
                _state.value = QuickConnectAuthorizeState(isLoading = false, authorized = success)
            } catch (e: Exception) {
                Timber.e(e)
                _state.value =
                    QuickConnectAuthorizeState(
                        isLoading = false,
                        authorized = false,
                        errorMessage = e.localizedMessage,
                    )
            }
        }
    }

    fun reset() {
        _state.value = QuickConnectAuthorizeState()
    }
}
