package com.example.turismochocanoapp.ui.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.turismochocanoapp.data.repository.SplashRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SplashViewModel(
    private val repository: SplashRepository = SplashRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SplashUiState())
    val uiState: StateFlow<SplashUiState> = _uiState.asStateFlow()

    init {
        iniciarTemporizadorSplash()
    }

    private fun iniciarTemporizadorSplash() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, navigateToNext = false) }
            repository.esperarBienvenida(5000L)
            _uiState.update { it.copy(isLoading = false, navigateToNext = true) }
        }
    }
}