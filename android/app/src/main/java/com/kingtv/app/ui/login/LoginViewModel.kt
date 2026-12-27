package com.kingtv.app.ui.login

import android.content.Context
import android.util.Log
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kingtv.app.BuildConfig
import com.kingtv.app.R
import com.kingtv.app.data.SavedAccount
import com.kingtv.app.data.TokenManager
import com.kingtv.app.data.api.AuthInterceptor
import com.kingtv.app.data.api.BaseUrlInterceptor
import com.kingtv.app.data.api.LoginRequest
import com.kingtv.app.data.api.KingTVApi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import retrofit2.HttpException

data class LoginState(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val isLoggedIn: Boolean = false,
    val rememberMe: Boolean = true,
    val savedAccounts: List<SavedAccount> = emptyList(),
    val savedServers: List<String> = emptyList()
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: KingTVApi,
    private val tokenManager: TokenManager,
    private val authInterceptor: AuthInterceptor,
    private val baseUrlInterceptor: BaseUrlInterceptor
) : ViewModel() {
    companion object {
        private const val TAG = "LoginViewModel"
    }

    private val _state = MutableStateFlow(LoginState())
    val state: StateFlow<LoginState> = _state

    init {
        viewModelScope.launch {
            val server = BuildConfig.SERVER_URL
            val previous = tokenManager.getServerUrl().firstOrNull()
            // Si cambio el dominio, la sesion anterior no sirve
            if (previous != null && previous != server) tokenManager.clear()
            tokenManager.saveServerUrl(server)
            authInterceptor.updateCachedCredentials()
            baseUrlInterceptor.updateCachedServerUrl()

            val savedToken = tokenManager.getToken().firstOrNull()
            val accounts = (tokenManager.getSavedAccounts().firstOrNull() ?: emptyList())
                .filter { it.serverUrl == server }
            _state.value = _state.value.copy(
                serverUrl = server,
                username = accounts.firstOrNull()?.username ?: "",
                savedAccounts = accounts
            )

            if (!savedToken.isNullOrEmpty()) {
                _state.value = _state.value.copy(isLoading = true)
                val valid = try {
                    api.me()
                    true
                } catch (e: HttpException) {
                    e.code() != 401
                } catch (e: Exception) {
                    // Sin conexion: se mantiene la sesion
                    Timber.w(e, "Could not validate session")
                    true
                }
                if (!valid) tokenManager.clear()
                _state.value = _state.value.copy(isLoading = false, isLoggedIn = valid)
            }
            tokenManager.blockedMessage?.let { _state.value = _state.value.copy(error = it) }
        }
    }

    fun updateServerUrl(url: String) {
        _state.value = _state.value.copy(serverUrl = url, error = null)
    }

    fun updateUsername(username: String) {
        _state.value = _state.value.copy(username = username, error = null)
    }

    fun updatePassword(password: String) {
        _state.value = _state.value.copy(password = password, error = null)
    }

    fun updateRememberMe(value: Boolean) {
        _state.value = _state.value.copy(rememberMe = value)
    }

    /** Pre-fill server URL and username from a saved account entry. */
    fun selectSavedAccount(account: SavedAccount) {
        _state.value = _state.value.copy(
            serverUrl = account.serverUrl,
            username = account.username,
            error = null
        )
        // Con la clave guardada entra directo
        val saved = PasswordStore.load(context, account.username)
        if (saved != null) {
            _state.value = _state.value.copy(password = saved, rememberMe = true)
            login()
        }
    }

    /** Pre-fill server URL from a saved server. */
    fun selectServer(url: String) {
        _state.value = _state.value.copy(
            serverUrl = url,
            error = null
        )
    }

    /** Remove a server from the saved list. */
    fun removeServer(url: String) {
        viewModelScope.launch {
            tokenManager.removeServer(url)
            val updated = tokenManager.getSavedServers().firstOrNull() ?: emptyList()
            _state.value = _state.value.copy(savedServers = updated)
        }
    }

    fun login() {
        val s = _state.value
        if (s.serverUrl.isBlank() || s.username.isBlank() || s.password.isBlank()) {
            _state.value = s.copy(error = context.getString(R.string.error_fields_required))
            return
        }

        // Validate URL format
        val cleanUrl = s.serverUrl.trimEnd('/')
        if (!isValidUrl(cleanUrl)) {
            _state.value = s.copy(error = context.getString(R.string.error_invalid_url))
            return
        }

        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                tokenManager.saveServerUrl(cleanUrl)
                baseUrlInterceptor.updateCachedServerUrl()
                authInterceptor.updateCachedCredentials()
                val response = api.login(LoginRequest(s.username, s.password))
                if (response.success && response.data != null) {
                    tokenManager.blockedMessage = null
                    tokenManager.saveToken(response.data.accessToken)
                    tokenManager.saveUser(response.data.user)
                    tokenManager.saveServer(cleanUrl)
                    if (s.rememberMe) {
                        tokenManager.saveAccount(cleanUrl, s.username)
                        PasswordStore.save(context, s.username, s.password)
                    }
                    // Update interceptors with new credentials synchronously
                    // This prevents them from reading stale values from DataStore
                    authInterceptor.updateCachedCredentials()
                    baseUrlInterceptor.updateCachedServerUrl()
                    Log.i(TAG, "Login successful, credentials cached in interceptors")
                    _state.value = _state.value.copy(isLoading = false, isLoggedIn = true)
                } else {
                    _state.value = _state.value.copy(
                        isLoading = false,
                        error = response.message ?: context.getString(R.string.error_invalid_credentials)
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Login failed", e)
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = loginError(e)
                )
            }
        }
    }

    private fun loginError(e: Exception): String {
        if (e !is HttpException) return "${context.getString(R.string.error_network)}: ${e.localizedMessage}"
        val msg = runCatching {
            org.json.JSONObject(e.response()?.errorBody()?.string() ?: "").getString("message")
        }.getOrNull()
        return when {
            msg?.contains("bloqueado") == true -> msg
            e.code() == 401 -> "Usuario o contraseña incorrectos"
            else -> msg ?: "Error del servidor (${e.code()})"
        }
    }

    private fun isValidUrl(url: String): Boolean {
        return try {
            val urlObj = java.net.URL(url)
            // Must have http or https scheme
            val scheme = urlObj.protocol
            (scheme == "http" || scheme == "https") &&
            // Must have a host
            !urlObj.host.isNullOrEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "Invalid URL format: $url", e)
            false
        }
    }
}
