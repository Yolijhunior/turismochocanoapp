package com.example.turismochocanoapp.ui.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.turismochocanoapp.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthViewModel(
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val regexPalabraLetras = Regex("^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ]{2,}$")

    fun limpiarErrores() {
        _uiState.update {
            it.copy(
                nombreError = null,
                correoError = null,
                contrasenaError = null,
                generalError = null
            )
        }
    }

    fun login(
        correo: String,
        contrasena: String,
        errCorreoVacio: String,
        errCorreoInvalido: String,
        errContrasenaVacia: String,
        errContrasenaCorta: String
    ) {
        val correoValidado = validarCorreo(correo, errCorreoVacio, errCorreoInvalido)
        val passValidada = validarContrasena(contrasena, errContrasenaVacia, errContrasenaCorta)

        _uiState.update {
            it.copy(
                nombreError = null,
                correoError = correoValidado,
                contrasenaError = passValidada,
                generalError = null
            )
        }

        if (correoValidado != null || passValidada != null) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, generalError = null) }
            val result = repository.iniciarSesion(correo, contrasena)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isLoading = false, isSuccess = true) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            generalError = mapearErrorAuth(
                                error = error,
                                mensajePorDefecto = "No se pudo iniciar sesión"
                            )
                        )
                    }
                }
            )
        }
    }

    fun registro(
        nombre: String,
        correo: String,
        contrasena: String,
        errNombreVacio: String,
        errNombreCorto: String,
        errCorreoVacio: String,
        errCorreoInvalido: String,
        errContrasenaVacia: String,
        errContrasenaCorta: String
    ) {
        val nombreValidado = validarNombreCompleto(nombre, errNombreVacio, errNombreCorto)
        val correoValidado = validarCorreo(correo, errCorreoVacio, errCorreoInvalido)
        val passValidada = validarContrasena(contrasena, errContrasenaVacia, errContrasenaCorta)

        _uiState.update {
            it.copy(
                nombreError = nombreValidado,
                correoError = correoValidado,
                contrasenaError = passValidada,
                generalError = null
            )
        }

        if (nombreValidado != null || correoValidado != null || passValidada != null) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, generalError = null) }
            val nombreNormalizado = nombre.trim().replace(Regex("\\s+"), " ")
            val result = repository.registrarUsuario(nombreNormalizado, correo, contrasena)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isLoading = false, isSuccess = true) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            generalError = mapearErrorAuth(
                                error = error,
                                mensajePorDefecto = "No se pudo crear la cuenta"
                            )
                        )
                    }
                }
            )
        }
    }

    private fun validarNombreCompleto(
        nombre: String,
        errVacio: String,
        errCorto: String
    ): String? {
        val limpio = nombre.trim().replace(Regex("\\s+"), " ")
        if (limpio.isEmpty()) return errVacio

        val palabras = limpio.split(" ")
        if (palabras.size < 2) {
            return "Ingresa al menos nombre y apellido (2 palabras)"
        }

        val todasValidas = palabras.all { palabra ->
            palabra.length >= 2 && regexPalabraLetras.matches(palabra)
        }
        if (!todasValidas) {
            return "Cada palabra debe tener al menos 2 letras y sin números"
        }

        if (limpio.length < 5) return errCorto
        return null
    }

    private fun validarCorreo(
        correo: String,
        errVacio: String,
        errInvalido: String
    ): String? {
        val limpio = correo.trim()
        return when {
            limpio.isEmpty() -> errVacio
            !Patterns.EMAIL_ADDRESS.matcher(limpio).matches() -> errInvalido
            else -> null
        }
    }

    private fun validarContrasena(
        contrasena: String,
        errVacio: String,
        errCorta: String
    ): String? {
        return when {
            contrasena.isEmpty() -> errVacio
            contrasena.length < 6 -> errCorta
            else -> null
        }
    }

    private fun mapearErrorAuth(error: Throwable, mensajePorDefecto: String): String {
        val msg = error.localizedMessage.orEmpty()
        return when {
            msg.contains("email address is already in use", ignoreCase = true) ||
                    msg.contains("already exists", ignoreCase = true) ->
                "Este correo ya está registrado"

            msg.contains("credential", ignoreCase = true) ||
                    msg.contains("password", ignoreCase = true) ||
                    msg.contains("user", ignoreCase = true) ->
                "Correo o contraseña incorrectos"

            msg.contains("network", ignoreCase = true) ->
                "Sin conexión a internet. Verifica tu red"

            else -> msg.ifBlank { mensajePorDefecto }
        }
    }
}