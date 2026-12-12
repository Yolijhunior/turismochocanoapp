package com.example.turismochocanoapp.ui.encomiendas

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.data.local.EncomiendaEstado
import com.example.turismochocanoapp.data.local.EncomiendaRecord
import com.example.turismochocanoapp.databinding.ActivityEncomiendaTrackingBinding
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class EncomiendaTrackingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEncomiendaTrackingBinding
    private lateinit var dbHelper: ChocanoDbHelper

    private val estadosDisponibles = EncomiendaEstado.entries
    private var encomiendaSeleccionada: EncomiendaRecord? = null

    private var cameraExecutor: ExecutorService? = null
    private var qrDetectadoEnSesion = false

    private val pedirPermisoCamaraLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido ->
        if (concedido) {
            iniciarCamaraQr()
        } else {
            mostrarAviso("Se necesita permiso de cámara para escanear el QR de la boleta.", esError = true)
        }
    }

    private val seleccionarImagenQrLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            escanearQrDesdeImagen(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEncomiendaTrackingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)
        cameraExecutor = Executors.newSingleThreadExecutor()

        configurarSpinnerEstados()
        configurarAcciones()
        cargarEncomiendas("")
    }

    override fun onResume() {
        super.onResume()
        dbHelper.sincronizarPendientes()
        cargarEncomiendas(binding.etBuscarEncomienda.text?.toString()?.trim().orEmpty())
    }

    override fun onDestroy() {
        super.onDestroy()
        detenerCamaraQr()
        cameraExecutor?.shutdown()
    }

    private fun crearScannerSoloQr(): BarcodeScanner {
        val opciones = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        return BarcodeScanning.getClient(opciones)
    }

    private fun configurarSpinnerEstados() {
        val etiquetas = estadosDisponibles.map { it.etiqueta }
        binding.spNuevoEstadoEncomienda.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            etiquetas
        )
    }

    private fun configurarAcciones() {
        binding.btnVolverSeguimiento.setOnClickListener {
            detenerCamaraQr()
            finish()
        }

        binding.btnBuscarEncomienda.setOnClickListener {
            val query = binding.etBuscarEncomienda.text?.toString()?.trim().orEmpty()
            cargarEncomiendas(query)
        }

        binding.btnEscanearQrCamara.setOnClickListener {
            verificarPermisoEIniciarCamara()
        }

        binding.btnLeerQrImagen.setOnClickListener {
            detenerCamaraQr()
            seleccionarImagenQrLauncher.launch("image/*")
        }

        binding.btnCerrarCamaraQr.setOnClickListener {
            detenerCamaraQr()
        }

        binding.btnVerTodasEncomiendas.setOnClickListener {
            detenerCamaraQr()
            binding.etBuscarEncomienda.text?.clear()
            cargarEncomiendas("")
        }

        binding.btnGuardarEstadoEncomienda.setOnClickListener {
            guardarNuevoEstado()
        }
    }

    private fun verificarPermisoEIniciarCamara() {
        val permisoOk = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (permisoOk) {
            iniciarCamaraQr()
        } else {
            pedirPermisoCamaraLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun iniciarCamaraQr() {
        qrDetectadoEnSesion = false
        binding.layoutCamaraQr.visibility = View.VISIBLE

        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.previewViewQr.surfaceProvider)
            }

            val scanner = crearScannerSoloQr()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { imageAnalysis ->
                    imageAnalysis.setAnalyzer(cameraExecutor!!) { imageProxy ->
                        analizarFrameQr(imageProxy, scanner)
                    }
                }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            } catch (_: Exception) {
                mostrarAviso("No se pudo iniciar la cámara para escanear QR.", esError = true)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analizarFrameQr(
        imageProxy: ImageProxy,
        scanner: BarcodeScanner
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null || qrDetectadoEnSesion) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val raw = barcodes.firstOrNull()?.rawValue?.trim().orEmpty()
                if (raw.isNotEmpty() && !qrDetectadoEnSesion) {
                    qrDetectadoEnSesion = true
                    runOnUiThread {
                        detenerCamaraQr()
                        aplicarResultadoQr(raw)
                    }
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun detenerCamaraQr() {
        binding.layoutCamaraQr.visibility = View.GONE
        try {
            ProcessCameraProvider.getInstance(this).get().unbindAll()
        } catch (_: Exception) {
            // Ignorar si aún no estaba inicializada
        }
    }

    private fun escanearQrDesdeImagen(uri: Uri) {
        try {
            val imagen = InputImage.fromFilePath(this, uri)
            val scanner = crearScannerSoloQr()
            scanner.process(imagen)
                .addOnSuccessListener { barcodes ->
                    val raw = barcodes.firstOrNull()?.rawValue?.trim().orEmpty()
                    if (raw.isNotEmpty()) {
                        aplicarResultadoQr(raw)
                    } else {
                        mostrarAviso("No se encontró un código QR válido en la imagen.", esError = true)
                    }
                }
                .addOnFailureListener {
                    mostrarAviso("No se pudo leer el QR de la imagen.", esError = true)
                }
        } catch (_: Exception) {
            mostrarAviso("No se pudo abrir la imagen seleccionada.", esError = true)
        }
    }

    private fun aplicarResultadoQr(contenidoQr: String) {
        val partes = contenidoQr.split("|")
        val codExtraido = partes.firstOrNull { it.startsWith("COD:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
        val ordenExtraida = partes.firstOrNull { it.startsWith("ORDEN:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()

        val filtro = when {
            !codExtraido.isNullOrBlank() -> codExtraido
            !ordenExtraida.isNullOrBlank() -> ordenExtraida
            else -> contenidoQr.trim()
        }

        binding.etBuscarEncomienda.setText(filtro)
        cargarEncomiendas(filtro)
    }

    private fun cargarEncomiendas(filtro: String) {
        val lista: List<EncomiendaRecord> = dbHelper.buscarEncomiendas(filtro)

        binding.contenedorResultadosEncomiendas.removeAllViews()
        if (lista.isEmpty()) {
            encomiendaSeleccionada = null
            binding.cardCambioEstado.visibility = View.GONE
            mostrarAviso(
                if (filtro.isBlank()) "No hay encomiendas registradas."
                else "No se encontraron encomiendas para \"$filtro\".",
                esError = true
            )
            return
        }

        ocultarAviso()
        lista.forEach { item ->
            agregarTarjetaEncomienda(item)
        }
        seleccionarEncomiendaParaEstado(lista.first())
    }

    private fun agregarTarjetaEncomienda(record: EncomiendaRecord) {
        val tarjeta = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            val pad = (14 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * resources.displayMetrics.density).toInt()
            }
        }

        val tvTitulo = TextView(this).apply {
            text = "ORDEN ${record.numeroOrden}  •  CÓD ${record.codigoRastreo}"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
        }

        val tvInfo = TextView(this).apply {
            text = """
                Ruta: ${record.origen} → ${record.destino} | Estado: ${record.estado.etiqueta}
                Remitente: ${record.remitenteNombre} (${record.remitenteDoc})
                Destinatario: ${record.destinatarioNombre} (${record.destinatarioDoc})
                Pago: ${record.metodoPago} | Total: S/ ${String.format(Locale.getDefault(), "%.2f", record.total)}
            """.trimIndent()
            textSize = 12f
            setTextColor(Color.parseColor("#374151"))
            setPadding(0, 6, 0, 8)
        }

        val btnSeleccionar = Button(this).apply {
            text = "Gestionar estado"
            textSize = 12f
            setOnClickListener {
                seleccionarEncomiendaParaEstado(record)
            }
        }

        tarjeta.addView(tvTitulo)
        tarjeta.addView(tvInfo)
        tarjeta.addView(btnSeleccionar)
        binding.contenedorResultadosEncomiendas.addView(tarjeta)
    }

    private fun seleccionarEncomiendaParaEstado(record: EncomiendaRecord) {
        encomiendaSeleccionada = record
        binding.cardCambioEstado.visibility = View.VISIBLE
        binding.tvEncomiendaSeleccionada.text =
            "Orden ${record.numeroOrden} (${record.codigoRastreo}) — Actual: ${record.estado.etiqueta}"

        val indice = estadosDisponibles.indexOf(record.estado).coerceAtLeast(0)
        binding.spNuevoEstadoEncomienda.setSelection(indice)
    }

    private fun guardarNuevoEstado() {
        val actual = encomiendaSeleccionada ?: return
        val nuevoEstado = estadosDisponibles[binding.spNuevoEstadoEncomienda.selectedItemPosition]

        val actualizado = dbHelper.actualizarEstadoEncomienda(actual.id, nuevoEstado)
        if (actualizado) {
            mostrarAviso(
                "Estado actualizado a ${nuevoEstado.etiqueta} para la orden ${actual.numeroOrden}.",
                esError = false
            )
            cargarEncomiendas(binding.etBuscarEncomienda.text?.toString()?.trim().orEmpty())
        } else {
            mostrarAviso("No se pudo actualizar el estado de la encomienda.", esError = true)
        }
    }

    private fun mostrarAviso(mensaje: String, esError: Boolean) {
        binding.tvMensajeSeguimiento.visibility = View.VISIBLE
        binding.tvMensajeSeguimiento.text = mensaje
        if (esError) {
            binding.tvMensajeSeguimiento.setBackgroundColor(Color.parseColor("#FEE2E2"))
            binding.tvMensajeSeguimiento.setTextColor(Color.parseColor("#991B1B"))
        } else {
            binding.tvMensajeSeguimiento.setBackgroundColor(Color.parseColor("#D1FAE5"))
            binding.tvMensajeSeguimiento.setTextColor(Color.parseColor("#065F46"))
        }
    }

    private fun ocultarAviso() {
        binding.tvMensajeSeguimiento.visibility = View.GONE
        binding.tvMensajeSeguimiento.text = ""
    }
}