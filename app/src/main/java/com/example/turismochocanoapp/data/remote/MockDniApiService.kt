package com.example.turismochocanoapp.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

data class MockDniResponse(
    val success: Boolean,
    val documento: String,
    val nombres: String,
    val apellidoPaterno: String,
    val apellidoMaterno: String,
    val nombreCompleto: String,
    val telefono: String,
    val origenDato: String = "MOCKAPI_WEB"
)

object MockDniApiService {

    private const val MOCK_API_BASE_URL = "https://6b1c7b057373e3cd83eca86b.mockapi.io/api/v1/dni"

    private val registrosPredefinidos: Map<String, MockDniResponse> = mapOf(
        "71344740" to MockDniResponse(
            success = true,
            documento = "71344740",
            nombres = "YOLI JHUNIOR",
            apellidoPaterno = "VALDIVIEZO",
            apellidoMaterno = "ATERO",
            nombreCompleto = "VALDIVIEZO ATERO YOLI JHUNIOR",
            telefono = "935875705",
            origenDato = "MOCK_LOCAL_FALLBACK"
        ),
        "41308640" to MockDniResponse(
            success = true,
            documento = "41308640",
            nombres = "NELIDA MAFALDA",
            apellidoPaterno = "ATERO",
            apellidoMaterno = "BERROSPE",
            nombreCompleto = "ATERO BERROSPE NELIDA MAFALDA",
            telefono = "987654321",
            origenDato = "MOCK_LOCAL_FALLBACK"
        ),
        "11112222" to MockDniResponse(
            success = true,
            documento = "11112222",
            nombres = "CARLOS ANDRES",
            apellidoPaterno = "QUISPE",
            apellidoMaterno = "FLORES",
            nombreCompleto = "QUISPE FLORES CARLOS ANDRES",
            telefono = "911112222",
            origenDato = "MOCK_LOCAL_FALLBACK"
        ),
        "33334444" to MockDniResponse(
            success = true,
            documento = "33334444",
            nombres = "MARIA LUISA",
            apellidoPaterno = "MENDOZA",
            apellidoMaterno = "ROJAS",
            nombreCompleto = "MENDOZA ROJAS MARIA LUISA",
            telefono = "933334444",
            origenDato = "MOCK_LOCAL_FALLBACK"
        ),
        "55556666" to MockDniResponse(
            success = true,
            documento = "55556666",
            nombres = "LUIS ENRIQUE",
            apellidoPaterno = "GARCIA",
            apellidoMaterno = "SILVA",
            nombreCompleto = "GARCIA SILVA LUIS ENRIQUE",
            telefono = "955556666",
            origenDato = "MOCK_LOCAL_FALLBACK"
        )
    )

    private val nombresLista = listOf(
        "JUAN CARLOS", "MARIA JOSE", "JOSE LUIS", "CARMEN ROSA",
        "PEDRO PABLO", "ROSA MARIA", "DIEGO ARMANDO", "FIORELLA ANDREA"
    )

    private val paternosLista = listOf(
        "QUISPE", "FLORES", "MENDOZA", "ROJAS",
        "PEREZ", "SILVA", "GUTIERREZ", "SANCHEZ"
    )

    private val maternosLista = listOf(
        "MAMANI", "HUAMAN", "CHAVEZ", "CASTRO",
        "VARGAS", "RAMOS", "TORRES", "REYES"
    )

    suspend fun consultarPorDni(dniEntrada: String): MockDniResponse? = withContext(Dispatchers.IO) {
        val dni = dniEntrada.filter { it.isDigit() }
        if (dni.length != 8) return@withContext null

        consultarDesdeMockApiWeb(dni)?.let { return@withContext it }
        registrosPredefinidos[dni]?.let { return@withContext it }

        val seed = abs(dni.hashCode())
        val nombres = nombresLista[seed % nombresLista.size]
        val pat = paternosLista[(seed / nombresLista.size) % paternosLista.size]
        val mat = maternosLista[(seed / (nombresLista.size * paternosLista.size)) % maternosLista.size]
        val cuerpoCelular = (seed % 90_000_000) + 10_000_000

        MockDniResponse(
            success = true,
            documento = dni,
            nombres = nombres,
            apellidoPaterno = pat,
            apellidoMaterno = mat,
            nombreCompleto = "$pat $mat $nombres",
            telefono = "9$cuerpoCelular",
            origenDato = "MOCK_GENERADO"
        )
    }

    private fun consultarDesdeMockApiWeb(dni: String): MockDniResponse? {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(dni, "UTF-8")
            val url = URL("$MOCK_API_BASE_URL?documento=$encoded")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Accept", "application/json")
            }

            if (conn.responseCode !in 200..299) return null

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            if (array.length() == 0) return null

            val obj: JSONObject = array.getJSONObject(0)
            val nombres = obj.optString("nombres", "").trim()
            val pat = obj.optString("apellidoPaterno", "").trim()
            val mat = obj.optString("apellidoMaterno", "").trim()
            val fullName = obj.optString("nombreCompleto", "").trim().ifBlank {
                listOf(pat, mat, nombres).filter { it.isNotBlank() }.joinToString(" ")
            }
            val tel = obj.optString("telefono", "").trim()

            if (fullName.isBlank()) return null

            MockDniResponse(
                success = true,
                documento = obj.optString("documento", dni).ifBlank { dni },
                nombres = nombres,
                apellidoPaterno = pat,
                apellidoMaterno = mat,
                nombreCompleto = fullName,
                telefono = tel,
                origenDato = "MOCKAPI_WEB"
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}