package com.example.turismochocanoapp.data.remote

import com.example.turismochocanoapp.data.local.ClienteRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object ConsultaDocumentoApi {

    var baseUrl: String = ""
    var bearerToken: String = ""
    var usarMockSiSinApi: Boolean = true

    private val mockClientes = mapOf(
        "45127890" to ClienteRecord(
            documento = "45127890",
            tipoDocumento = "DNI",
            nombre = "CARLOS ALBERTO MENDOZA QUISPE",
            telefono = "987654321",
            origenDato = "MOCK"
        ),
        "70841236" to ClienteRecord(
            documento = "70841236",
            tipoDocumento = "DNI",
            nombre = "VALERIA SOFIA PAREDES FLORES",
            telefono = "945112233",
            origenDato = "MOCK"
        ),
        "20601234561" to ClienteRecord(
            documento = "20601234561",
            tipoDocumento = "RUC",
            nombre = "COMERCIAL SELVA ORIENTE S.A.C.",
            telefono = "966789123",
            origenDato = "MOCK"
        )
    )

    suspend fun consultarDocumento(documento: String): ClienteRecord? = withContext(Dispatchers.IO) {
        val doc = documento.trim()
        if (!doc.matches(Regex("^\\d{8}$|^\\d{11}$"))) return@withContext null

        if (baseUrl.isNotBlank()) {
            val remoto = consultarEndpointRest(doc)
            if (remoto != null) return@withContext remoto
        }

        if (usarMockSiSinApi) {
            return@withContext mockClientes[doc]
        }

        null
    }

    private fun consultarEndpointRest(doc: String): ClienteRecord? {
        val tipo = if (doc.length == 11) "ruc" else "dni"
        val endpoint = buildEndpoint(baseUrl, tipo, doc)

        var connection: HttpURLConnection? = null
        return try {
            val url = URL(endpoint)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/json")
                if (bearerToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
            }

            if (connection.responseCode !in 200..299) return null

            val respuesta = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            if (respuesta.isBlank()) return null

            val json = JSONObject(respuesta)
            val dataObj = json.optJSONObject("data") ?: json
            val nombre = if (doc.length == 8) {
                extraerNombreDni(dataObj)
            } else {
                extraerRazonSocialRuc(dataObj)
            }.trim().uppercase(Locale.getDefault())

            if (nombre.isBlank()) return null

            ClienteRecord(
                documento = doc,
                tipoDocumento = if (doc.length == 11) "RUC" else "DNI",
                nombre = nombre,
                telefono = dataObj.optString("telefono", "").trim(),
                origenDato = "API"
            )
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun buildEndpoint(base: String, tipo: String, numero: String): String {
        val limpio = base.trim().trimEnd('/')
        return when {
            limpio.contains("{tipo}") || limpio.contains("{numero}") -> {
                limpio.replace("{tipo}", tipo).replace("{numero}", numero)
            }
            limpio.endsWith("/$tipo", ignoreCase = true) -> "$limpio/$numero"
            else -> "$limpio/$tipo/$numero"
        }
    }

    private fun extraerNombreDni(obj: JSONObject): String {
        val directo = listOf(
            obj.optString("nombre_completo", ""),
            obj.optString("nombreCompleto", ""),
            obj.optString("full_name", ""),
            obj.optString("nombre", "")
        ).firstOrNull { it.isNotBlank() }

        if (!directo.isNullOrBlank()) return directo

        val nombres = obj.optString("nombres", "").trim()
        val apellidoPaterno = obj.optString(
            "apellido_paterno",
            obj.optString("apellidoPaterno", "")
        ).trim()
        val apellidoMaterno = obj.optString(
            "apellido_materno",
            obj.optString("apellidoMaterno", "")
        ).trim()

        return listOf(nombres, apellidoPaterno, apellidoMaterno)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    private fun extraerRazonSocialRuc(obj: JSONObject): String {
        return listOf(
            obj.optString("razon_social", ""),
            obj.optString("razonSocial", ""),
            obj.optString("nombre_o_razon_social", ""),
            obj.optString("nombre", "")
        ).firstOrNull { it.isNotBlank() }.orEmpty()
    }
}