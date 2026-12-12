package com.example.turismochocanoapp.data.repository

import kotlinx.coroutines.delay

class SplashRepository {
    suspend fun esperarBienvenida(duracionMs: Long = 5000L) {
        delay(duracionMs)
    }
}