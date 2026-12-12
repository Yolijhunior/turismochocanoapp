package com.example.turismochocanoapp.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.tasks.await

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {

    fun haySesionActiva(): Boolean = auth.currentUser != null

    suspend fun iniciarSesion(correo: String, contrasena: String): Result<Unit> {
        return try {
            auth.signInWithEmailAndPassword(correo.trim(), contrasena).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registrarUsuario(
        nombreCompleto: String,
        correo: String,
        contrasena: String
    ): Result<Unit> {
        return try {
            val resultado = auth.createUserWithEmailAndPassword(correo.trim(), contrasena).await()
            val perfil = UserProfileChangeRequest.Builder()
                .setDisplayName(nombreCompleto.trim())
                .build()
            resultado.user?.updateProfile(perfil)?.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}