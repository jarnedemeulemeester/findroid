package dev.jdtech.jellyfin.presentation.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.TimeoutException
import timber.log.Timber

data class QuickConnectAuthorizeState(
    val isLoading: Boolean = false,
    val authorized: Boolean? = null,
    @param:StringRes val errorMessageRes: Int? = null,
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
                _state.value =
                    QuickConnectAuthorizeState(
                        isLoading = false,
                        authorized = success,
                        errorMessageRes =
                            if (success) null else CoreR.string.quick_connect_authorize_failed,
                    )
            } catch (e: Exception) {
                Timber.e(e)
                val errorRes =
                    when {
                        e is InvalidStatusException && e.status == 404 ->
                            CoreR.string.quick_connect_authorize_invalid_code
                        e is InvalidStatusException && (e.status == 401 || e.status == 403) ->
                            CoreR.string.quick_connect_authorize_disabled
                        e is TimeoutException || e is IOException ->
                            CoreR.string.quick_connect_authorize_connection_error
                        else -> CoreR.string.quick_connect_authorize_failed
                    }
                _state.value =
                    QuickConnectAuthorizeState(
                        isLoading = false,
                        authorized = false,
                        errorMessageRes = errorRes,
                    )
            }
        }
    }

    fun reset() {
        _state.value = QuickConnectAuthorizeState()
    }
}
