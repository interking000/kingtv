package com.kingtv.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import com.kingtv.app.data.TokenManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject

/**
 * Activity-scoped ViewModel that exposes app-wide events from TokenManager.
 * Consumed by AppNavigation to react to session expiry (401 Unauthorized).
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    tokenManager: TokenManager,
    api: com.kingtv.app.data.api.KingTVApi
) : ViewModel() {
    init {
        // Revisa cada 30 s si el usuario sigue habilitado
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                if (!tokenManager.getToken().firstOrNull().isNullOrEmpty()) {
                    runCatching { api.getCategories("live") }
                }
            }
        }
    }

    val unauthorizedEvent: SharedFlow<Unit> = tokenManager.unauthorizedEvent
}
