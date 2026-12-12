package com.example.turismochocanoapp.ui.home

import android.app.DatePickerDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.R
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.data.local.TicketRecord
import com.example.turismochocanoapp.databinding.ActivityManifiestoBinding
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ManifiestoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityManifiestoBinding
    private lateinit var dbHelper: ChocanoDbHelper

    private val calendarioViaje: Calendar = Calendar.getInstance()
    private val formatoIso = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val formatoVisual = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    private val terminales = listOf(
        "TODOS",
        "TERMINAL LIMA",
        "UCHIZA",
        "TOCACHE",
        "TINGO MARIA",
        "PUCALLPA",
        "HUANUCO"
    )

    private var pasajerosActuales: List<TicketRecord> = emptyList()
    private var origenSeleccionado: String = "TODOS"
    private var destinoSeleccionado: String = "TODOS"
    private var fechaIsoSeleccionada: String = ""
    private var fechaVisualSeleccionada: String = ""
    private var nombreUsuario: String = "OPERADOR"

    private val crearPdfManifiestoLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) {
            binding.tvEstadoManifiesto.text = "Guardado de PDF cancelado."
            return@registerForActivityResult
        }
        escribirPdfEnUri(uri)
    }

    private val crearExcelManifiestoLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) {
            binding.tvEstadoManifiesto.text = "Exportación cancelada."
            return@registerForActivityResult
        }
        escribirExcelEnUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityManifiestoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)
        nombreUsuario = intent.getStringExtra("NOMBRE_USUARIO").orEmpty().trim().ifBlank { "OPERADOR" }

        actualizarCampoFecha()

        binding.spOrigenManifiesto.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            terminales
        )
        binding.spDestinoManifiesto.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            terminales
        )

        configurarEventos()
        generarManifiesto()
    }

    private fun configurarEventos() {
        binding.btnVolverManifiesto.setOnClickListener { finish() }

        binding.etFechaManifiesto.setOnClickListener {
            DatePickerDialog(
                this,
                { _, anio, mes, dia ->
                    calendarioViaje.set(Calendar.YEAR, anio)
                    calendarioViaje.set(Calendar.MONTH, mes)
                    calendarioViaje.set(Calendar.DAY_OF_MONTH, dia)
                    actualizarCampoFecha()
                },
                calendarioViaje.get(Calendar.YEAR),
                calendarioViaje.get(Calendar.MONTH),
                calendarioViaje.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        binding.btnGenerarManifiesto.setOnClickListener { generarManifiesto() }

        binding.btnImprimirManifiesto.setOnClickListener {
            imprimirManifiesto()
        }

        binding.btnGuardarPdfManifiesto.setOnClickListener {
            crearPdfManifiestoLauncher.launch("${construirNombreBaseArchivo()}.pdf")
        }

        binding.btnExportarExcelManifiesto.setOnClickListener {
            crearExcelManifiestoLauncher.launch("${construirNombreBaseArchivo()}.csv")
        }
    }

    private fun construirNombreBaseArchivo(): String {
        return "manifiesto_${fechaIsoSeleccionada}_${origenSeleccionado}_${destinoSeleccionado}"
            .replace(" ", "_")
    }

    private fun actualizarCampoFecha() {
        fechaIsoSeleccionada = formatoIso.format(calendarioViaje.time)
        fechaVisualSeleccionada = formatoVisual.format(calendarioViaje.time)
        binding.etFechaManifiesto.setText(fechaVisualSeleccionada)
    }

    private fun generarManifiesto() {
        origenSeleccionado = binding.spOrigenManifiesto.selectedItem?.toString().orEmpty().ifBlank { "TODOS" }
        destinoSeleccionado = binding.spDestinoManifiesto.selectedItem?.toString().orEmpty().ifBlank { "TODOS" }

        if (origenSeleccionado != "TODOS" &&
            destinoSeleccionado != "TODOS" &&
            origenSeleccionado.equals(destinoSeleccionado, ignoreCase = true)
        ) {
            mostrarError("El origen y el destino no pueden ser iguales ($origenSeleccionado).")
            return
        }

        ocultarError()

        val reporte = dbHelper.consultarReporteVentasYEncomiendas(
            fechaInicio = fechaIsoSeleccionada,
            fechaFin = fechaIsoSeleccionada,
            origenFiltro = origenSeleccionado,
            destinoFiltro = destinoSeleccionado
        )

        pasajerosActuales = reporte.boletos.sortedWith(
            compareBy<TicketRecord> { it.piso }.thenBy { it.asiento }
        )

        binding.tvCabeceraManifiesto.text =
            "Fecha: $fechaVisualSeleccionada ($fechaIsoSeleccionada)\n" +
                    "Origen: $origenSeleccionado  |  Destino: $destinoSeleccionado\n" +
                    "Emitido por: $nombreUsuario"

        renderizarListaPasajeros(pasajerosActuales)

        val totalImporte = pasajerosActuales.sumOf { it.precio }
        binding.tvTotalesManifiesto.text = String.format(
            Locale.getDefault(),
            "Total Pasajeros: %d  •  Importe Total: S/ %.2f",
            pasajerosActuales.size,
            totalImporte
        )
    }

    private fun renderizarListaPasajeros(lista: List<TicketRecord>) {
        val dp = { valor: Int -> (valor * resources.displayMetrics.density).toInt() }
        binding.contenedorFilasManifiesto.removeAllViews()

        if (lista.isEmpty()) {
            binding.contenedorFilasManifiesto.addView(
                TextView(this).apply {
                    text = "No hay pasajeros registrados para la fecha y ruta seleccionadas."
                    textSize = 12f
                    setTextColor(Color.parseColor("#111827"))
                }
            )
            return
        }

        lista.forEachIndexed { index, boleto ->
            val fila = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(if (index % 2 == 0) Color.parseColor("#F9FAFB") else Color.WHITE)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }

                addView(
                    TextView(this@ManifiestoActivity).apply {
                        text = "Asiento ${boleto.asiento} (Piso ${boleto.piso}) • ${boleto.nombrePasajero.uppercase(Locale.getDefault())}"
                        textSize = 13f
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(Color.parseColor("#111827"))
                    }
                )
                addView(
                    TextView(this@ManifiestoActivity).apply {
                        text = "Doc: ${boleto.dniPasajero} • Destino: ${boleto.destino} • ${boleto.tipoOperacion} • ${formatoSoles(boleto.precio)}"
                        textSize = 12f
                        setTextColor(Color.parseColor("#111827"))
                    }
                )
            }
            binding.contenedorFilasManifiesto.addView(fila)
        }
    }

    private fun construirPdfDocumento(): PdfDocument {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val paintTitulo = Paint().apply {
            textSize = 15f
            isFakeBoldText = true
            color = Color.BLACK
        }
        val paintSubtitulo = Paint().apply {
            textSize = 11f
            isFakeBoldText = true
            color = Color.BLACK
        }
        val paintTexto = Paint().apply {
            textSize = 10f
            color = Color.BLACK
        }
        val paintLinea = Paint().apply {
            color = Color.DKGRAY
            strokeWidth = 1f
        }

        var y = 36f
        val logoBitmap: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.logo)
        if (logoBitmap != null) {
            val destinoLogo = Rect(40, y.toInt(), 96, (y + 38f).toInt())
            canvas.drawBitmap(logoBitmap, null, destinoLogo, null)
        }

        canvas.drawText("TURISMO CHOCANO", 108f, y + 14f, paintTitulo)
        canvas.drawText("MANIFIESTO DE PASAJEROS", 108f, y + 32f, paintSubtitulo)

        y += 52f
        canvas.drawLine(40f, y, 555f, y, paintLinea)
        y += 18f

        canvas.drawText("Fecha Viaje: $fechaVisualSeleccionada ($fechaIsoSeleccionada)", 40f, y, paintTexto)
        canvas.drawText("Emitido por: $nombreUsuario", 330f, y, paintTexto)
        y += 16f
        canvas.drawText("Origen: $origenSeleccionado", 40f, y, paintTexto)
        canvas.drawText("Destino: $destinoSeleccionado", 330f, y, paintTexto)
        y += 18f
        canvas.drawLine(40f, y, 555f, y, paintLinea)
        y += 16f

        canvas.drawText("ASIENTO", 40f, y, paintSubtitulo)
        canvas.drawText("PASAJERO", 105f, y, paintSubtitulo)
        canvas.drawText("DOC.", 310f, y, paintSubtitulo)
        canvas.drawText("DESTINO", 385f, y, paintSubtitulo)
        canvas.drawText("IMPORTE", 485f, y, paintSubtitulo)
        y += 8f
        canvas.drawLine(40f, y, 555f, y, paintLinea)
        y += 15f

        pasajerosActuales.forEach { b ->
            if (y > 780f) return@forEach
            canvas.drawText("${b.asiento} (P${b.piso})", 40f, y, paintTexto)
            canvas.drawText(b.nombrePasajero.take(28), 105f, y, paintTexto)
            canvas.drawText(b.dniPasajero.ifBlank { "-" }, 310f, y, paintTexto)
            canvas.drawText(b.destino.take(14), 385f, y, paintTexto)
            canvas.drawText(formatoSoles(b.precio), 485f, y, paintTexto)
            y += 16f
        }

        y += 8f
        canvas.drawLine(40f, y, 555f, y, paintLinea)
        y += 18f

        val totalImporte = pasajerosActuales.sumOf { it.precio }
        canvas.drawText(
            String.format(
                Locale.getDefault(),
                "TOTAL PASAJEROS: %d     |     IMPORTE TOTAL: S/ %.2f",
                pasajerosActuales.size,
                totalImporte
            ),
            40f,
            y,
            paintSubtitulo
        )

        doc.finishPage(page)
        return doc
    }

    private fun escribirPdfEnUri(uri: Uri) {
        try {
            val doc = construirPdfDocumento()
            contentResolver.openOutputStream(uri)?.use { out ->
                doc.writeTo(out)
            }
            doc.close()
            binding.tvEstadoManifiesto.text = "PDF guardado en la ubicación seleccionada."
        } catch (e: Exception) {
            binding.tvEstadoManifiesto.text = "Error al guardar PDF: ${e.message}"
        }
    }

    private fun construirContenidoCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("Fecha Viaje,Origen,Destino,Asiento,Piso,Pasajero,Documento,Operacion,Importe")
        pasajerosActuales.forEach { b ->
            sb.appendLine(
                "$fechaIsoSeleccionada,\"${b.origen}\",\"${b.destino}\",${b.asiento},${b.piso},\"${b.nombrePasajero}\",\"${b.dniPasajero}\",\"${b.tipoOperacion}\",${String.format(Locale.US, "%.2f", b.precio)}"
            )
        }
        val totalImporte = pasajerosActuales.sumOf { it.precio }
        sb.appendLine("TOTAL PASAJEROS,,,,,${pasajerosActuales.size},,,${String.format(Locale.US, "%.2f", totalImporte)}")
        return sb.toString()
    }

    private fun escribirExcelEnUri(uri: Uri) {
        try {
            val contenido = construirContenidoCsv()
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(contenido.toByteArray(Charsets.UTF_8))
            }
            binding.tvEstadoManifiesto.text = "Excel (CSV) guardado en la ubicación seleccionada."
        } catch (e: Exception) {
            binding.tvEstadoManifiesto.text = "Error al exportar Excel: ${e.message}"
        }
    }

    private fun imprimirManifiesto() {
        try {
            val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
            val jobName = "Manifiesto_Chocano_$fechaIsoSeleccionada"
            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onWriteCancelled()
                        return
                    }
                    val fd = destination ?: run {
                        callback?.onWriteFailed("Destino de impresión inválido")
                        return
                    }
                    val doc = construirPdfDocumento()
                    try {
                        FileOutputStream(fd.fileDescriptor).use { out ->
                            doc.writeTo(out)
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.message)
                    } finally {
                        doc.close()
                    }
                }
            }
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            binding.tvEstadoManifiesto.text = "Enviando manifiesto a impresión..."
        } catch (e: Exception) {
            binding.tvEstadoManifiesto.text = "No se pudo iniciar la impresión: ${e.message}"
        }
    }

    private fun formatoSoles(monto: Double): String {
        return String.format(Locale.getDefault(), "S/ %.2f", monto)
    }

    private fun mostrarError(mensaje: String) {
        binding.tvErrorManifiesto.text = mensaje
        binding.tvErrorManifiesto.visibility = android.view.View.VISIBLE
    }

    private fun ocultarError() {
        binding.tvErrorManifiesto.text = ""
        binding.tvErrorManifiesto.visibility = android.view.View.GONE
    }
}