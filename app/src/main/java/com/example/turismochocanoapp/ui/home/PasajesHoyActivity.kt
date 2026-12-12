package com.example.turismochocanoapp.ui.home

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.data.local.TicketRecord
import com.example.turismochocanoapp.databinding.ActivityPasajesHoyBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PasajesHoyActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPasajesHoyBinding
    private lateinit var dbHelper: ChocanoDbHelper
    private var boletosHoy: List<TicketRecord> = emptyList()
    private var fechaHoy: String = ""

    private val terminalesBase = listOf("TODOS", "TERMINAL LIMA", "UCHIZA", "TOCACHE")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPasajesHoyBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)
        fechaHoy = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        boletosHoy = dbHelper.obtenerBoletosVendidosHoy(fechaHoy)

        configurarFiltros()
        configurarAcciones()
        aplicarFiltroActual()
    }

    private fun configurarFiltros() {
        val extrasOrigen = boletosHoy
            .map { it.origen.trim().uppercase(Locale.getDefault()) }
            .filter { it.isNotBlank() && it !in terminalesBase }
            .distinct()
            .sorted()

        val extrasDestino = boletosHoy
            .map { it.destino.trim().uppercase(Locale.getDefault()) }
            .filter { it.isNotBlank() && it !in terminalesBase }
            .distinct()
            .sorted()

        val listaOrigenes = terminalesBase + extrasOrigen
        val listaDestinos = terminalesBase + extrasDestino

        binding.spFiltroOrigenHoy.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listaOrigenes
        )
        binding.spFiltroDestinoHoy.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listaDestinos
        )

        val listener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                aplicarFiltroActual()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        binding.spFiltroOrigenHoy.onItemSelectedListener = listener
        binding.spFiltroDestinoHoy.onItemSelectedListener = listener
    }

    private fun configurarAcciones() {
        binding.btnVolverPasajesHoy.setOnClickListener { finish() }

        binding.btnAplicarFiltroHoy.setOnClickListener {
            aplicarFiltroActual()
        }

        binding.btnTodosHoy.setOnClickListener {
            binding.spFiltroOrigenHoy.setSelection(0)
            binding.spFiltroDestinoHoy.setSelection(0)
            aplicarFiltroActual()
        }
    }

    private fun aplicarFiltroActual() {
        val origenSel = binding.spFiltroOrigenHoy.selectedItem?.toString().orEmpty().ifBlank { "TODOS" }
        val destinoSel = binding.spFiltroDestinoHoy.selectedItem?.toString().orEmpty().ifBlank { "TODOS" }

        if (origenSel != "TODOS" &&
            destinoSel != "TODOS" &&
            origenSel.equals(destinoSel, ignoreCase = true)
        ) {
            binding.tvResumenFiltroHoy.text = "El origen y el destino no pueden ser iguales ($origenSel)."
            binding.tvResumenFiltroHoy.setTextColor(Color.parseColor("#B91C1C"))
            binding.contenedorCartasPasajesHoy.removeAllViews()
            return
        }

        binding.tvResumenFiltroHoy.setTextColor(Color.parseColor("#1E3A8A"))

        val filtrados = boletosHoy.filter { boleto ->
            val cumpleOrigen = origenSel == "TODOS" || boleto.origen.equals(origenSel, ignoreCase = true)
            val cumpleDestino = destinoSel == "TODOS" || boleto.destino.equals(destinoSel, ignoreCase = true)
            cumpleOrigen && cumpleDestino
        }

        val totalMonto = filtrados.sumOf { it.precio }
        binding.tvResumenFiltroHoy.text = String.format(
            Locale.getDefault(),
            "Mostrando %d pasaje(s) • Total: S/ %.2f",
            filtrados.size,
            totalMonto
        )

        renderizarCartas(filtrados)
    }

    private fun renderizarCartas(lista: List<TicketRecord>) {
        val dp = { valor: Int -> (valor * resources.displayMetrics.density).toInt() }
        binding.contenedorCartasPasajesHoy.removeAllViews()

        if (lista.isEmpty()) {
            val tarjetaVacia = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.WHITE)
                setPadding(dp(14), dp(16), dp(14), dp(16))
            }
            val tvVacio = TextView(this).apply {
                text = "No hay pasajes vendidos hoy ($fechaHoy) con ese filtro."
                textSize = 13f
                setTextColor(Color.parseColor("#4B5563"))
            }
            tarjetaVacia.addView(tvVacio)
            binding.contenedorCartasPasajesHoy.addView(tarjetaVacia)
            return
        }

        lista.forEach { boleto ->
            val carta = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.WHITE)
                setPadding(dp(14), dp(14), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(10)
                }
            }

            val tvCabecera = TextView(this).apply {
                text = "Asiento ${boleto.asiento} (Piso ${boleto.piso}) • ${boleto.tipoOperacion}"
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E3A8A"))
            }

            val tvRuta = TextView(this).apply {
                text = "${boleto.origen} → ${boleto.destino} • Viaje: ${boleto.fechaViaje} (${boleto.horaSalida})"
                textSize = 12f
                setTextColor(Color.parseColor("#1F2937"))
                setPadding(0, dp(4), 0, dp(2))
            }

            val tvPasajero = TextView(this).apply {
                val tel = if (boleto.telefonoPasajero.isNotBlank()) " • Tel: ${boleto.telefonoPasajero}" else ""
                text = "Pasajero: ${boleto.nombrePasajero} (DNI: ${boleto.dniPasajero})$tel"
                textSize = 12f
                setTextColor(Color.parseColor("#374151"))
            }

            val tvPrecio = TextView(this).apply {
                text = String.format(
                    Locale.getDefault(),
                    "Monto: S/ %.2f • ID: %s",
                    boleto.precio,
                    boleto.id
                )
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#047857"))
                setPadding(0, dp(4), 0, 0)
            }

            carta.addView(tvCabecera)
            carta.addView(tvRuta)
            carta.addView(tvPasajero)
            carta.addView(tvPrecio)

            binding.contenedorCartasPasajesHoy.addView(carta)
        }
    }
}