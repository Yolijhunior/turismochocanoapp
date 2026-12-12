package com.example.turismochocanoapp.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HomeUiState(
    val nombreUsuario: String = "Usuario",
    val correoUsuario: String = "Sin correo",
    val uidUsuario: String = "No disponible",
    val pasajesVendidosHoy: Int = 0,
    val encomiendasHoy: Int = 0,
    val reservasHoy: Int = 0,
    val sesionCerrada: Boolean = false
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val dbHelper = ChocanoDbHelper(application)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        cargarDatosUsuario()
    }

    fun cargarDatosUsuario() {
        val user = auth.currentUser
        val correo = user?.email?.takeIf { it.isNotBlank() } ?: "Sin correo"
        val nombreDisplay = user?.displayName?.trim()?.takeIf { it.isNotEmpty() }
        val nombreDerivado = nombreDisplay
            ?: correo.substringBefore("@").replaceFirstChar { it.uppercase() }

        val ventasHoy = dbHelper.contarOperacionesHoy("VENTA")
        val reservasHoy = dbHelper.contarOperacionesHoy("RESERVA")
        val encomiendasHoy = dbHelper.contarEncomiendasHoy()

        _uiState.update {
            it.copy(
                nombreUsuario = nombreDerivado,
                correoUsuario = correo,
                uidUsuario = user?.uid ?: "No disponible",
                pasajesVendidosHoy = ventasHoy,
                encomiendasHoy = encomiendasHoy,
                reservasHoy = reservasHoy
            )
        }
    }

    fun refrescarEncomiendasHoy() {
        val totalHoy = dbHelper.contarEncomiendasHoy()
        _uiState.update { it.copy(encomiendasHoy = totalHoy) }
    }

    fun cerrarSesion() {
        auth.signOut()
        _uiState.update { it.copy(sesionCerrada = true) }
    }
}