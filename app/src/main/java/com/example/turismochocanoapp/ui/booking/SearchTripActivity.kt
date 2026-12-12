package com.example.turismochocanoapp.ui.booking

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.data.local.ChocanoRules
import com.example.turismochocanoapp.databinding.ActivitySearchTripBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class SearchTripActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySearchTripBinding
    private var fechaSeleccionadaMillis: Long = 0L
    private var fechaIso: String = ""
    private var fechaLegible: String = ""

    private val ciudades = listOf(
        "TERMINAL LIMA",
        "TOCACHE",
        "UCHIZA",
        "TINGO MARIA",
        "PUCALLPA",
        "HUANUCO"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySearchTripBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configurarSpinners()
        configurarFecha()
        configurarAcciones()
    }

    private fun configurarSpinners() {
        val adapterCiudades = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            ciudades
        )
        binding.spOrigen.adapter = adapterCiudades
        binding.spDestino.adapter = adapterCiudades
        binding.spOrigen.setSelection(0) // TERMINAL LIMA
        binding.spDestino.setSelection(1) // TOCACHE

        val pasajeros = listOf("1 Pasajero", "2 Pasajeros", "3 Pasajeros", "4 Pasajeros", "5 Pasajeros")
        val adapterPasajeros = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            pasajeros
        )
        binding.spPasajeros.adapter = adapterPasajeros
    }

    private fun configurarFecha() {
        binding.etFechaViaje.setOnClickListener {
            val cal = Calendar.getInstance()
            val dialog = DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    val elegido = Calendar.getInstance().apply {
                        set(year, month, dayOfMonth, 0, 0, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    fechaSeleccionadaMillis = elegido.timeInMillis
                    fechaIso = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(elegido.time)
                    fechaLegible = SimpleDateFormat("dd 'de' MMMM yyyy", Locale("es", "PE")).format(elegido.time)
                    binding.etFechaViaje.setText(fechaLegible)
                    binding.tilFechaViaje.error = null
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            dialog.datePicker.minDate = System.currentTimeMillis() - 1000
            dialog.show()
        }
    }

    private fun configurarAcciones() {
        binding.btnVolverBuscar.setOnClickListener { finish() }

        binding.btnBuscarViajes.setOnClickListener {
            val origen = binding.spOrigen.selectedItem.toString()
            val destino = binding.spDestino.selectedItem.toString()
            val numPasajeros = binding.spPasajeros.selectedItemPosition + 1

            if (!ChocanoRules.esRutaValidaConLima(origen, destino)) {
                val fechaTexto = if (fechaLegible.isNotBlank()) fechaLegible else "Sin fecha seleccionada"
                mostrarAvisoModal(
                    titulo = "Ruta no disponible",
                    detalle = "Todas las rutas operan hacia o desde ${ChocanoRules.TERMINAL_LIMA}.\n" +
                            "Origen: $origen\nDestino: $destino\nFecha: $fechaTexto"
                )
                return@setOnClickListener
            }

            if (fechaIso.isBlank()) {
                binding.tilFechaViaje.error = "Selecciona una fecha de viaje"
                mostrarAvisoModal(
                    titulo = "Fecha requerida",
                    detalle = "Selecciona una fecha de salida antes de buscar programaciones."
                )
                return@setOnClickListener
            }

            val intent = Intent(this, TripResultsActivity::class.java).apply {
                putExtra("ORIGEN", origen)
                putExtra("DESTINO", destino)
                putExtra("FECHA_ISO", fechaIso)
                putExtra("FECHA_LEGIBLE", fechaLegible)
                putExtra("FECHA_MILLIS", fechaSeleccionadaMillis)
                putExtra("NUM_PASAJEROS", numPasajeros)
            }
            startActivity(intent)
        }
    }

    private fun mostrarAvisoModal(titulo: String, detalle: String) {
        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 48, 48, 24)
        }

        val circuloAlerta = TextView(this).apply {
            text = "!"
            textSize = 30f
            setTextColor(Color.parseColor("#E89B4C"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(5, Color.parseColor("#F5C78E"))
                setColor(Color.parseColor("#FFF9F2"))
            }
            val size = (72 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
        }

        val tvTitulo = TextView(this).apply {
            text = titulo
            textSize = 20f
            setTextColor(Color.parseColor("#222222"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 12)
        }

        val tvDetalle = TextView(this).apply {
            text = detalle
            textSize = 14f
            setTextColor(Color.parseColor("#555555"))
            gravity = Gravity.CENTER
            setLineSpacing(6f, 1.1f)
        }

        contenedor.addView(circuloAlerta)
        contenedor.addView(tvTitulo)
        contenedor.addView(tvDetalle)

        AlertDialog.Builder(this)
            .setView(contenedor)
            .setCancelable(false)
            .setPositiveButton("Aceptar", null)
            .show()
    }
}