package com.example.turismochocanoapp.data.local

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.round

object ChocanoRules {

    const val TERMINAL_LIMA = "TERMINAL LIMA"
    const val LIMITE_HORAS_ANTES_RESERVA = 5L
    const val DURACION_RESERVA_HORAS = 1L

    private val destinosEncomienda = setOf("LIMA", "UCHIZA", "TOCACHE")

    fun esRutaValidaConLima(origen: String, destino: String): Boolean {
        val o = origen.trim().uppercase(Locale.getDefault())
        val d = destino.trim().uppercase(Locale.getDefault())
        if (o.isBlank() || d.isBlank() || o == d) return false
        return o == TERMINAL_LIMA || d == TERMINAL_LIMA
    }

    fun mensajeErrorRuta(origen: String, destino: String): String? {
        val o = origen.trim().uppercase(Locale.getDefault())
        val d = destino.trim().uppercase(Locale.getDefault())
        return when {
            o == d -> "El origen y destino no pueden ser iguales"
            o != TERMINAL_LIMA && d != TERMINAL_LIMA ->
                "Todas las rutas pasan por $TERMINAL_LIMA (elige $TERMINAL_LIMA como origen o destino)"
            else -> null
        }
    }

    fun puedeReservarHastaCincoHorasAntes(
        fechaIso: String,
        horaSalida12h: String,
        ahoraMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val salidaMillis = parsearFechaYHoraSalida(fechaIso, horaSalida12h) ?: return true
        val limiteMillis = salidaMillis - (LIMITE_HORAS_ANTES_RESERVA * 60L * 60L * 1000L)
        return ahoraMillis <= limiteMillis
    }

    fun reservaExpirada(
        timestampCreacionMillis: Long,
        ahoraMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val expiracionMillis = timestampCreacionMillis + (DURACION_RESERVA_HORAS * 60L * 60L * 1000L)
        return ahoraMillis >= expiracionMillis
    }

    fun normalizarCiudadEncomienda(ciudad: String): String {
        val limpia = ciudad.trim().uppercase(Locale.getDefault())
        return if (limpia == "TERMINAL LIMA") "LIMA" else limpia
    }

    fun esRutaEncomiendaValida(origen: String, destino: String): Boolean {
        val o = normalizarCiudadEncomienda(origen)
        val d = normalizarCiudadEncomienda(destino)
        if (o !in destinosEncomienda || d !in destinosEncomienda || o == d) return false
        return o == "LIMA" || d == "LIMA"
    }

    fun mensajeErrorRutaEncomienda(origen: String, destino: String): String? {
        val o = normalizarCiudadEncomienda(origen)
        val d = normalizarCiudadEncomienda(destino)
        return when {
            o == d -> "El origen y destino de la encomienda no pueden ser iguales."
            !esRutaEncomiendaValida(o, d) ->
                "Encomiendas disponibles solo en rutas LIMA ↔ UCHIZA y LIMA ↔ TOCACHE (ida y vuelta)."
            else -> null
        }
    }

    fun calcularTarifaBulto(
        tipo: EncomiendaTipoProducto,
        cantidad: Int,
        largoCm: Double,
        anchoCm: Double,
        altoCm: Double,
        pesoKg: Double
    ): Double {
        val cant = cantidad.coerceAtLeast(1)
        val unitario = when (tipo) {
            EncomiendaTipoProducto.OTRA_MEDIDA -> {
                val volumenDm3 = (
                        largoCm.coerceAtLeast(1.0) *
                                anchoCm.coerceAtLeast(1.0) *
                                altoCm.coerceAtLeast(1.0)
                        ) / 1000.0
                val pesoReal = pesoKg.coerceAtLeast(0.5)
                val factor = maxOf(volumenDm3 * 1.4, pesoReal * 4.5)
                maxOf(tipo.tarifaBase, factor)
            }
            else -> {
                val extraPeso = if (pesoKg > 0.0) pesoKg * 1.5 else 0.0
                tipo.tarifaBase + extraPeso
            }
        }
        return round((unitario * cant) * 100.0) / 100.0
    }

    private fun parsearFechaYHoraSalida(fechaIso: String, horaSalida12h: String): Long? {
        return try {
            val calFecha = Calendar.getInstance().apply {
                val partes = fechaIso.split("-")
                if (partes.size == 3) {
                    set(Calendar.YEAR, partes[0].toInt())
                    set(Calendar.MONTH, partes[1].toInt() - 1)
                    set(Calendar.DAY_OF_MONTH, partes[2].toInt())
                }
            }
            val sdfHora = SimpleDateFormat("h:mm a", Locale.US)
            val horaParsed = sdfHora.parse(horaSalida12h.trim().uppercase(Locale.US)) ?: return null
            val calHora = Calendar.getInstance().apply { time = horaParsed }

            calFecha.set(Calendar.HOUR_OF_DAY, calHora.get(Calendar.HOUR_OF_DAY))
            calFecha.set(Calendar.MINUTE, calHora.get(Calendar.MINUTE))
            calFecha.set(Calendar.SECOND, 0)
            calFecha.set(Calendar.MILLISECOND, 0)
            calFecha.timeInMillis
        } catch (_: Exception) {
            null
        }
    }
}