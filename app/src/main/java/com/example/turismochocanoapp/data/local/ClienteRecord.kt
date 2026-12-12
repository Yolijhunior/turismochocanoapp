package com.example.turismochocanoapp.data.local

data class ClienteRecord(
    val documento: String,
    val tipoDocumento: String,
    val nombre: String,
    val telefono: String = "",
    val origenDato: String = "CACHE"
)