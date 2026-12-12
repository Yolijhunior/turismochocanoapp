package com.example.turismochocanoapp.ui.home

import android.app.DatePickerDialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.data.local.ReporteOperacionesResumen
import com.example.turismochocanoapp.databinding.ActivityReportesBinding
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ReportesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReportesBinding
    private lateinit var dbHelper: ChocanoDbHelper
    private var ultimoReporte: ReporteOperacionesResumen? = null

    private val calendarioInicio: Calendar = Calendar.getInstance()
    private val calendarioFin: Calendar = Calendar.getInstance()
    private val formatoIso = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val formatoVisual = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    private val terminales = listOf("TODOS", "TERMINAL LIMA", "UCHIZA", "TOCACHE", "TINGO MARIA", "PUCALLPA", "HUANUCO")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReportesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)

        actualizarCamposFecha()

        binding.spOrigenReporte.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            terminales
        )
        binding.spDestinoReporte.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            terminales
        )

        configurarEventos()
        generarReporte()
    }

    private fun configurarEventos() {
        binding.btnVolverReportes.setOnClickListener { finish() }

        binding.etFechaInicioReporte.setOnClickListener {
            mostrarSelectorFecha(calendarioInicio) {
                actualizarCamposFecha()
            }
        }

        binding.etFechaFinReporte.setOnClickListener {
            mostrarSelectorFecha(calendarioFin) {
                actualizarCamposFecha()
            }
        }

        binding.btnGenerarReporte.setOnClickListener { generarReporte() }

        binding.btnExportarPdf.setOnClickListener {
            val reporte = ultimoReporte ?: return@setOnClickListener
            exportarPdf(reporte)
        }

        binding.btnExportarExcel.setOnClickListener {
            val reporte = ultimoReporte ?: return@setOnClickListener
            exportarExcelCsv(reporte)
        }
    }

    private fun mostrarSelectorFecha(calendario: Calendar, alSeleccionar: () -> Unit) {
        DatePickerDialog(
            this,
            { _, anio, mes, dia ->
                calendario.set(Calendar.YEAR, anio)
                calendario.set(Calendar.MONTH, mes)
                calendario.set(Calendar.DAY_OF_MONTH, dia)
                alSeleccionar()
            },
            calendario.get(Calendar.YEAR),
            calendario.get(Calendar.MONTH),
            calendario.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun actualizarCamposFecha() {
        binding.etFechaInicioReporte.setText(formatoVisual.format(calendarioInicio.time))
        binding.etFechaFinReporte.setText(formatoVisual.format(calendarioFin.time))
    }

    private fun generarReporte() {
        val inicioIso = formatoIso.format(calendarioInicio.time)
        val finIso = formatoIso.format(calendarioFin.time)
        val origen = binding.spOrigenReporte.selectedItem?.toString().orEmpty().ifBlank { "TODOS" }
        val destino = binding.spDestinoReporte.selectedItem?.toString().orEmpty().ifBlank { "TODOS" }

        if (inicioIso > finIso) {
            mostrarError("La fecha de inicio no puede ser mayor que la fecha fin.")
            return
        }

        if (origen != "TODOS" && destino != "TODOS" && origen.equals(destino, ignoreCase = true)) {
            mostrarError("El origen y el destino no pueden ser iguales ($origen).")
            return
        }

        ocultarError()

        val resumen = dbHelper.consultarReporteVentasYEncomiendas(
            fechaInicio = inicioIso,
            fechaFin = finIso,
            origenFiltro = origen,
            destinoFiltro = destino
        )
        ultimoReporte = resumen

        binding.tvResumenBoletosReporte.text = String.format(
            Locale.getDefault(),
            "Pasajes: %d • Ingreso: S/ %.2f",
            resumen.cantidadBoletos,
            resumen.totalBoletos
        )
        binding.tvResumenEncomiendasReporte.text = String.format(
            Locale.getDefault(),
            "Encomiendas: %d • Ingreso: S/ %.2f",
            resumen.cantidadEncomiendas,
            resumen.totalEncomiendas
        )
        binding.tvTotalGeneralReporte.text = String.format(
            Locale.getDefault(),
            "INGRESO TOTAL: S/ %.2f",
            resumen.totalGeneral
        )

        renderizarDetalle(resumen)
    }

    private fun renderizarDetalle(resumen: ReporteOperacionesResumen) {
        val dp = { valor: Int -> (valor * resources.displayMetrics.density).toInt() }
        binding.contenedorDetalleReporte.removeAllViews()

        if (resumen.boletos.isEmpty() && resumen.encomiendas.isEmpty()) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.WHITE)
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            card.addView(
                TextView(this).apply {
                    text = "No se encontraron ventas ni encomiendas en el rango y ruta seleccionados."
                    textSize = 13f
                    setTextColor(Color.parseColor("#111827"))
                }
            )
            binding.contenedorDetalleReporte.addView(card)
            return
        }

        resumen.boletos.forEach { boleto ->
            val card = crearTarjetaItem(
                titulo = "BOLETO • Asiento ${boleto.asiento} (${boleto.tipoOperacion})",
                subtitulo = "${boleto.origen} → ${boleto.destino} • ${boleto.fechaRegistro}",
                detalle = "Pasajero: ${boleto.nombrePasajero} • S/ ${String.format(Locale.getDefault(), "%.2f", boleto.precio)}",
                dp = dp
            )
            binding.contenedorDetalleReporte.addView(card)
        }

        resumen.encomiendas.forEach { enc ->
            val card = crearTarjetaItem(
                titulo = "ENCOMIENDA • Orden ${enc.numeroOrden} (${enc.codigoRastreo})",
                subtitulo = "${enc.origen} → ${enc.destino} • Estado: ${enc.estado.etiqueta}",
                detalle = "Remitente: ${enc.remitenteNombre} • S/ ${String.format(Locale.getDefault(), "%.2f", enc.total)}",
                dp = dp
            )
            binding.contenedorDetalleReporte.addView(card)
        }
    }

    private fun crearTarjetaItem(
        titulo: String,
        subtitulo: String,
        detalle: String,
        dp: (Int) -> Int
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(14), dp(12), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }

            addView(
                TextView(this@ReportesActivity).apply {
                    text = titulo
                    textSize = 13f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#111827"))
                }
            )
            addView(
                TextView(this@ReportesActivity).apply {
                    text = subtitulo
                    textSize = 12f
                    setTextColor(Color.parseColor("#111827"))
                    setPadding(0, dp(3), 0, dp(2))
                }
            )
            addView(
                TextView(this@ReportesActivity).apply {
                    text = detalle
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#111827"))
                }
            )
        }
    }

    private fun exportarPdf(reporte: ReporteOperacionesResumen) {
        try {
            val dir = File(getExternalFilesDir(null), "reportes").apply { mkdirs() }
            val nombreArchivo = "reporte_chocano_${reporte.fechaInicio}_${reporte.fechaFin}.pdf"
            val archivo = File(dir, nombreArchivo)

            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val paintTitulo = Paint().apply {
                textSize = 16f
                isFakeBoldText = true
                color = Color.BLACK
            }
            val paintTexto = Paint().apply {
                textSize = 12f
                color = Color.DKGRAY
            }

            var y = 45f
            canvas.drawText("TURISMO CHOCANO - REPORTE DE OPERACIONES", 40f, y, paintTitulo)
            y += 28f
            canvas.drawText("Rango: ${reporte.fechaInicio} a ${reporte.fechaFin}", 40f, y, paintTexto)
            y += 20f
            canvas.drawText("Ruta: ${reporte.origen} -> ${reporte.destino}", 40f, y, paintTexto)
            y += 26f
            canvas.drawText(
                String.format(Locale.getDefault(), "Pasajes: %d | Total Pasajes: S/ %.2f", reporte.cantidadBoletos, reporte.totalBoletos),
                40f,
                y,
                paintTexto
            )
            y += 20f
            canvas.drawText(
                String.format(Locale.getDefault(), "Encomiendas: %d | Total Encomiendas: S/ %.2f", reporte.cantidadEncomiendas, reporte.totalEncomiendas),
                40f,
                y,
                paintTexto
            )
            y += 24f
            canvas.drawText(
                String.format(Locale.getDefault(), "INGRESO TOTAL: S/ %.2f", reporte.totalGeneral),
                40f,
                y,
                paintTitulo
            )

            doc.finishPage(page)
            FileOutputStream(archivo).use { out -> doc.writeTo(out) }
            doc.close()

            binding.tvEstadoExportacion.text = "PDF guardado en: ${archivo.absolutePath}"
        } catch (e: Exception) {
            binding.tvEstadoExportacion.text = "Error al exportar PDF: ${e.message}"
        }
    }

    private fun exportarExcelCsv(reporte: ReporteOperacionesResumen) {
        try {
            val dir = File(getExternalFilesDir(null), "reportes").apply { mkdirs() }
            val nombreArchivo = "reporte_chocano_${reporte.fechaInicio}_${reporte.fechaFin}.csv"
            val archivo = File(dir, nombreArchivo)

            val sb = StringBuilder()
            sb.appendLine("Tipo,ID/Orden,Fecha,Origen,Destino,Detalle,Monto")
            reporte.boletos.forEach { b ->
                sb.appendLine(
                    "BOLETO,${b.id},${b.fechaRegistro},\"${b.origen}\",\"${b.destino}\",\"Asiento ${b.asiento} - ${b.nombrePasajero}\",${String.format(Locale.US, "%.2f", b.precio)}"
                )
            }
            reporte.encomiendas.forEach { e ->
                sb.appendLine(
                    "ENCOMIENDA,${e.numeroOrden},${e.fechaEmision.take(10)},\"${e.origen}\",\"${e.destino}\",\"${e.codigoRastreo} - ${e.remitenteNombre}\",${String.format(Locale.US, "%.2f", e.total)}"
                )
            }
            sb.appendLine("TOTAL_PASAJES,,,\"${reporte.origen}\",\"${reporte.destino}\",\"${reporte.cantidadBoletos} boletos\",${String.format(Locale.US, "%.2f", reporte.totalBoletos)}")
            sb.appendLine("TOTAL_ENCOMIENDAS,,,\"${reporte.origen}\",\"${reporte.destino}\",\"${reporte.cantidadEncomiendas} encomiendas\",${String.format(Locale.US, "%.2f", reporte.totalEncomiendas)}")
            sb.appendLine("TOTAL_GENERAL,,,\"${reporte.origen}\",\"${reporte.destino}\",\"\",${String.format(Locale.US, "%.2f", reporte.totalGeneral)}")

            archivo.writeText(sb.toString(), Charsets.UTF_8)
            binding.tvEstadoExportacion.text = "Excel (CSV) guardado en: ${archivo.absolutePath}"
        } catch (e: Exception) {
            binding.tvEstadoExportacion.text = "Error al exportar Excel: ${e.message}"
        }
    }

    private fun mostrarError(mensaje: String) {
        binding.tvErrorReporte.text = mensaje
        binding.tvErrorReporte.visibility = View.VISIBLE
    }

    private fun ocultarError() {
        binding.tvErrorReporte.text = ""
        binding.tvErrorReporte.visibility = View.GONE
    }
}