package com.example.turismochocanoapp.ui.home

import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.data.local.CierreCajaRecord
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.databinding.ActivityCierreCajaBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CierreCajaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCierreCajaBinding
    private lateinit var dbHelper: ChocanoDbHelper

    private val formatoIso = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val formatoVisual = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    private var fechaOperacionIso: String = formatoIso.format(Date())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCierreCajaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)

        val fechaHoy = Date()
        fechaOperacionIso = formatoIso.format(fechaHoy)
        binding.etFechaCierreCaja.setText(formatoVisual.format(fechaHoy))

        val nombreVendedora = intent.getStringExtra("NOMBRE_VENDEDORA").orEmpty().trim()
        binding.etUsuarioCierreCaja.setText(nombreVendedora.ifBlank { "VENDEDORA" })

        configurarEventos()
        refrescarResumen()
        refrescarHistorial()
    }

    private fun configurarEventos() {
        binding.btnVolverCierreCaja.setOnClickListener { finish() }

        binding.btnGuardarCierreCaja.setOnClickListener {
            guardarCierre()
        }
    }

    private fun refrescarResumen() {
        val usuario = binding.etUsuarioCierreCaja.text.toString().trim().ifBlank { "VENDEDORA" }
        val resumen = dbHelper.obtenerResumenCajaDia(fechaOperacionIso, usuario)

        binding.tvTotalEfectivoCaja.text = formatoSoles(resumen.totalEfectivo)
        binding.tvTotalYapeCaja.text = formatoSoles(resumen.totalYape)
        binding.tvTotalTarjetaCaja.text = formatoSoles(resumen.totalTarjeta)
        binding.tvTotalTransferenciaCaja.text = formatoSoles(resumen.totalTransferencia)
        binding.tvTotalGeneralCaja.text = "TOTAL GENERAL: ${formatoSoles(resumen.totalGeneral)}"
    }

    private fun guardarCierre() {
        val usuario = binding.etUsuarioCierreCaja.text.toString().trim().ifBlank { "VENDEDORA" }
        val resumenActual = dbHelper.obtenerResumenCajaDia(fechaOperacionIso, usuario)

        val guardado = dbHelper.guardarCierreCaja(
            fechaOperacion = fechaOperacionIso,
            usuarioNombre = usuario,
            efectivoContado = resumenActual.totalEfectivo,
            observaciones = ""
        )

        binding.tvEstadoCierreCaja.text =
            "Cierre guardado (${formatoVisual.format(Date())}) • Total: ${formatoSoles(guardado.totalGeneral)}"

        refrescarResumen()
        refrescarHistorial()
    }

    private fun refrescarHistorial() {
        val dp = { valor: Int -> (valor * resources.displayMetrics.density).toInt() }
        binding.contenedorHistorialCierres.removeAllViews()

        val cierres: List<CierreCajaRecord> = dbHelper.obtenerCierresCaja()
        if (cierres.isEmpty()) {
            binding.contenedorHistorialCierres.addView(
                TextView(this).apply {
                    text = "Aún no hay cierres de caja registrados."
                    textSize = 12f
                    setTextColor(Color.parseColor("#111827"))
                }
            )
            return
        }

        cierres.forEach { cierre ->
            val fechaFormateada = try {
                val parsed = formatoIso.parse(cierre.fechaOperacion)
                if (parsed != null) formatoVisual.format(parsed) else cierre.fechaOperacion
            } catch (_: Exception) {
                cierre.fechaOperacion
            }

            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.parseColor("#F9FAFB"))
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }

                addView(
                    TextView(this@CierreCajaActivity).apply {
                        text = "$fechaFormateada • ${cierre.usuarioNombre} • ${formatoSoles(cierre.totalGeneral)}"
                        textSize = 13f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(Color.parseColor("#111827"))
                    }
                )
                addView(
                    TextView(this@CierreCajaActivity).apply {
                        text = "Efectivo: ${formatoSoles(cierre.totalEfectivo)} | Yape: ${formatoSoles(cierre.totalYape)} | Tarjeta: ${formatoSoles(cierre.totalTarjeta)} | Transf.: ${formatoSoles(cierre.totalTransferencia)}"
                        textSize = 11f
                        setTextColor(Color.parseColor("#111827"))
                    }
                )
            }
            binding.contenedorHistorialCierres.addView(item)
        }
    }

    private fun formatoSoles(monto: Double): String {
        return String.format(Locale.getDefault(), "S/ %.2f", monto)
    }
}