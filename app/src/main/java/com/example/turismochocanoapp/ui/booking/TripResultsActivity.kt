package com.example.turismochocanoapp.ui.booking

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.data.local.TripSchedule
import com.example.turismochocanoapp.databinding.ActivityTripResultsBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TripResultsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTripResultsBinding
    private lateinit var dbHelper: ChocanoDbHelper

    private var origen = ""
    private var destino = ""
    private var fechaIso = ""
    private var fechaLegible = ""
    private var fechaMillis = 0L
    private var numPasajeros = 1
    private var viajeActual: TripSchedule? = null

    private val formatoIso = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val formatoLegible = SimpleDateFormat("dd 'de' MMMM 'de' yyyy", Locale("es", "PE"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTripResultsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)

        origen = intent.getStringExtra("ORIGEN").orEmpty()
        destino = intent.getStringExtra("DESTINO").orEmpty()
        fechaMillis = intent.getLongExtra("FECHA_MILLIS", System.currentTimeMillis())
        fechaIso = intent.getStringExtra("FECHA_ISO").orEmpty().ifBlank {
            formatoIso.format(fechaMillis)
        }
        fechaLegible = intent.getStringExtra("FECHA_LEGIBLE").orEmpty().ifBlank {
            formatoLegible.format(fechaMillis)
        }
        numPasajeros = intent.getIntExtra("NUM_PASAJEROS", 1)

        binding.btnVolverResultados.setOnClickListener { finish() }

        iniciarAnimacionYBuscar()
    }

    override fun onResume() {
        super.onResume()
        viajeActual?.let { actualizarEstadoViaje(it) }
    }

    private fun iniciarAnimacionYBuscar() {
        val busAnim = ObjectAnimator.ofFloat(binding.ivBusAnimado, "translationX", -22f, 22f).apply {
            duration = 550
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        lifecycleScope.launch {
            delay(1700)
            busAnim.cancel()
            cargarResultados()
            binding.layoutAnimacionBusqueda.visibility = View.GONE
            binding.layoutResultados.visibility = View.VISIBLE
        }
    }

    private fun cambiarFecha(deltaDias: Int) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = fechaMillis
            add(Calendar.DAY_OF_MONTH, deltaDias)
        }
        fechaMillis = cal.timeInMillis
        fechaIso = formatoIso.format(cal.time)
        fechaLegible = formatoLegible.format(cal.time)
        cargarResultados()
    }

    private fun cargarResultados() {
        binding.tvTituloRutaResultados.text = "$origen → $destino"
        configurarTiraDias(fechaMillis)

        binding.cardDiaAnterior.setOnClickListener { cambiarFecha(-1) }
        binding.cardDiaSiguiente.setOnClickListener { cambiarFecha(1) }

        val viajes = dbHelper.buscarViajes(origen, destino)
        val viaje = viajes.firstOrNull() ?: TripSchedule(
            id = "TC-01",
            origen = origen,
            destino = destino,
            servicio = "BUS CAMA",
            terminal = origen,
            horaSalida = "5:30 PM",
            precioPiso1 = 100.0,
            precioPiso2 = 90.0
        )
        viajeActual = viaje

        binding.tvServicioViaje.text = viaje.servicio
        binding.tvPrecioPiso1.text = String.format(Locale.getDefault(), "S/ %.2f", viaje.precioPiso1)
        binding.tvPrecioPiso2.text = String.format(Locale.getDefault(), "S/ %.2f", viaje.precioPiso2)

        actualizarEstadoViaje(viaje)
    }

    private fun actualizarEstadoViaje(viaje: TripSchedule) {
        val libres = dbHelper.contarAsientosLibres(viaje.id, fechaIso, viaje.totalAsientos)
        binding.tvAsientosDisponibles.text = libres.toString()

        val yaSalioHoy = esSalidaVencidaParaFecha(fechaIso, viaje.horaSalida)
        if (yaSalioHoy) {
            binding.tvTerminalSalida.text =
                "Terminal: ${viaje.terminal} • Salida: ${viaje.horaSalida} (Ya salió hoy)"
            binding.btnVerAsientos.isEnabled = false
            binding.btnVerAsientos.alpha = 0.5f
            binding.btnVerAsientos.text = "Bus de hoy ya salió • Elige mañana"
            binding.btnSeleccionarManana?.visibility = View.VISIBLE
            binding.btnSeleccionarManana?.setOnClickListener {
                cambiarFecha(1)
            }
        } else {
            binding.tvTerminalSalida.text =
                "Terminal: ${viaje.terminal} • Salida: ${viaje.horaSalida}"
            binding.btnVerAsientos.isEnabled = libres > 0
            binding.btnVerAsientos.alpha = if (libres > 0) 1f else 0.5f
            binding.btnVerAsientos.text = if (libres > 0) "›  Ver asientos" else "Sin asientos libres"
            binding.btnSeleccionarManana?.visibility = View.GONE

            binding.btnVerAsientos.setOnClickListener {
                val intent = Intent(this, SeatSelectionActivity::class.java).apply {
                    putExtra("VIAJE_ID", viaje.id)
                    putExtra("ORIGEN", viaje.origen)
                    putExtra("DESTINO", viaje.destino)
                    putExtra("SERVICIO", viaje.servicio)
                    putExtra("HORA_SALIDA", viaje.horaSalida)
                    putExtra("PRECIO_PISO1", viaje.precioPiso1)
                    putExtra("PRECIO_PISO2", viaje.precioPiso2)
                    putExtra("FECHA_ISO", fechaIso)
                    putExtra("FECHA_LEGIBLE", fechaLegible)
                    putExtra("NUM_PASAJEROS", numPasajeros)
                }
                startActivity(intent)
            }
        }
    }

    private fun esSalidaVencidaParaFecha(fechaViajeIso: String, horaSalidaTexto: String): Boolean {
        val hoyIso = formatoIso.format(Calendar.getInstance().time)
        if (fechaViajeIso != hoyIso) return false

        val horaSalidaCal = parsearHoraSalidaHoy(horaSalidaTexto) ?: return false
        val ahoraCal = Calendar.getInstance()
        return ahoraCal.after(horaSalidaCal)
    }

    private fun parsearHoraSalidaHoy(horaTexto: String): Calendar? {
        val limpia = horaTexto.trim().uppercase(Locale.getDefault())
        val formatos = listOf(
            SimpleDateFormat("h:mm a", Locale.US),
            SimpleDateFormat("hh:mm a", Locale.US),
            SimpleDateFormat("HH:mm", Locale.getDefault())
        )
        for (fmt in formatos) {
            try {
                val parsed = fmt.parse(limpia) ?: continue
                val tmp = Calendar.getInstance().apply { time = parsed }
                return Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, tmp.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, tmp.get(Calendar.MINUTE))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            } catch (_: Exception) {
                // Probar siguiente formato
            }
        }
        return null
    }

    private fun configurarTiraDias(millisBase: Long) {
        val formatoDia = SimpleDateFormat("d", Locale.getDefault())
        val formatoMesAnio = SimpleDateFormat("MMM yyyy", Locale("es", "PE"))

        val calSel = Calendar.getInstance().apply { timeInMillis = millisBase }
        val calAnt = (calSel.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
        val calSig = (calSel.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }

        binding.tvDiaAntNum.text = formatoDia.format(calAnt.time)
        binding.tvDiaAntMes.text = formatoMesAnio.format(calAnt.time).uppercase()

        binding.tvDiaSelNum.text = formatoDia.format(calSel.time)
        binding.tvDiaSelMes.text = formatoMesAnio.format(calSel.time).uppercase()

        binding.tvDiaSigNum.text = formatoDia.format(calSig.time)
        binding.tvDiaSigMes.text = formatoMesAnio.format(calSig.time).uppercase()
    }
}