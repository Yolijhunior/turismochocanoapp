package com.example.turismochocanoapp.ui.auth

data class AuthUiState(
    val isLoading: Boolean = false,
    val nombreError: String? = null,
    val correoError: String? = null,
    val contrasenaError: String? = null,
    val generalError: String? = null,
    val isSuccess: Boolean = false
)