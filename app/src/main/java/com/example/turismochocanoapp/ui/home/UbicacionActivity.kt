package com.example.turismochocanoapp.ui.home

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.WebSettings
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.databinding.ActivityUbicacionBinding
import java.net.URLEncoder

class UbicacionActivity : AppCompatActivity() {

    private data class TerminalUbicacion(
        val nombre: String,
        val direccion: String,
        val queryMapa: String
    )

    private lateinit var binding: ActivityUbicacionBinding

    private val terminales = listOf(
        TerminalUbicacion(
            nombre = "Terminal Lima",
            direccion = "Av. 28 de Julio Nº 1520 La Victoria - Lima",
            queryMapa = "Av. 28 de Julio 1520, La Victoria, Lima, Peru"
        ),
        TerminalUbicacion(
            nombre = "Terminal Uchiza",
            direccion = "Av. Leoncio Prado 937 (Jr. Leoncio Prado 937), Uchiza, Tocache, San Martín",
            queryMapa = "Av. Leoncio Prado 937, Uchiza, Tocache, San Martin, Peru"
        )
    )

    private var terminalActual = terminales.first()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUbicacionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.wvMapaTerminal.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        binding.wvMapaTerminal.webViewClient = WebViewClient()

        binding.btnVolverUbicacion.setOnClickListener { finish() }

        binding.btnTerminalLima.setOnClickListener { seleccionarTerminal(0) }
        binding.btnTerminalUchiza.setOnClickListener { seleccionarTerminal(1) }

        binding.btnAbrirGoogleMaps.setOnClickListener {
            abrirEnGoogleMaps(terminalActual)
        }

        seleccionarTerminal(0)
    }

    private fun seleccionarTerminal(indice: Int) {
        val elegido = terminales.getOrElse(indice) { terminales.first() }
        terminalActual = elegido

        actualizarBotones(indice)
        binding.tvTituloTerminal.text = elegido.nombre
        binding.tvDireccionTerminal.text = elegido.direccion

        val encodedQuery = URLEncoder.encode(elegido.queryMapa, "UTF-8")
        val srcMapa = "https://maps.google.com/maps?q=$encodedQuery&t=&z=16&ie=UTF8&iwloc=&output=embed"
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <style>
                    html, body, iframe {
                        margin: 0;
                        padding: 0;
                        width: 100%;
                        height: 100%;
                        border: 0;
                    }
                </style>
            </head>
            <body>
                <iframe src="$srcMapa" allowfullscreen loading="lazy" referrerpolicy="no-referrer-when-downgrade"></iframe>
            </body>
            </html>
        """.trimIndent()

        binding.wvMapaTerminal.loadDataWithBaseURL(
            "https://maps.google.com/",
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    private fun actualizarBotones(indiceActivo: Int) {
        val rojo = Color.parseColor("#C62828")
        val blanco = Color.WHITE
        val botones = listOf(
            binding.btnTerminalLima,
            binding.btnTerminalUchiza
        )

        botones.forEachIndexed { idx, boton ->
            if (idx == indiceActivo) {
                boton.setBackgroundColor(rojo)
                boton.setTextColor(blanco)
            } else {
                boton.setBackgroundColor(blanco)
                boton.setTextColor(rojo)
            }
        }
    }

    private fun abrirEnGoogleMaps(terminal: TerminalUbicacion) {
        try {
            val encodedQuery = URLEncoder.encode(terminal.queryMapa, "UTF-8")
            val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$encodedQuery")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.apps.maps")
            }
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo abrir Google Maps: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}