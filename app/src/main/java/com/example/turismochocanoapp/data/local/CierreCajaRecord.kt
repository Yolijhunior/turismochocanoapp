package com.example.turismochocanoapp.data.local

data class CierreCajaRecord(
    val id: String,
    val fechaOperacion: String,
    val fechaCierre: String,
    val usuarioNombre: String,
    val totalEfectivo: Double,
    val totalYape: Double,
    val totalTarjeta: Double,
    val totalTransferencia: Double,
    val totalGeneral: Double,
    val efectivoContado: Double = totalEfectivo,
    val diferenciaEfectivo: Double = efectivoContado - totalEfectivo,
    val observaciones: String = ""
)