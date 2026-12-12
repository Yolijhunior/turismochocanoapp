package com.example.turismochocanoapp.ui.booking

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.R
import com.example.turismochocanoapp.data.local.BusSeat
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.data.local.MetodoPagoMulticanal
import com.example.turismochocanoapp.data.local.SeatStatus
import com.example.turismochocanoapp.data.local.TripSchedule
import com.example.turismochocanoapp.data.remote.MockDniApiService
import com.example.turismochocanoapp.databinding.ActivitySeatSelectionBinding
import com.example.turismochocanoapp.ui.home.HomeActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.util.Locale

class SeatSelectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySeatSelectionBinding
    private lateinit var dbHelper: ChocanoDbHelper

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobConsultaPasajero: Job? = null
    private var ultimoNombreAutoPasajero: String? = null
    private var ultimoTelAutoPasajero: String? = null

    private lateinit var viaje: TripSchedule
    private var fechaIso = ""
    private var fechaLegible = ""
    private var maxPasajeros = 1
    private var pisoActual = 2
    private var enPasoDatosPasajero = false

    private var asientosOcupadosDb = setOf<Int>()
    private val asientosSeleccionados = linkedMapOf<Int, BusSeat>()

    private var uriCapturaPago: Uri? = null

    private var ultimaVistaComprobante: View? = null
    private var ultimoNombreArchivoBase: String = "boleta_chocano"

    private val seleccionarCapturaPagoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        uriCapturaPago = uri
        binding.imgPreviewCapturaPasaje.setImageURI(uri)
        binding.imgPreviewCapturaPasaje.visibility = View.VISIBLE
        binding.tvEstadoCapturaPasaje.text = "Captura / voucher adjuntado correctamente."
        binding.tvEstadoCapturaPasaje.setTextColor(Color.parseColor("#047857"))
    }

    private val crearPdfLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        val vista = ultimaVistaComprobante ?: return@registerForActivityResult
        guardarVistaComoPdfEnUri(uri, vista)
    }

    private val crearJpgLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        val vista = ultimaVistaComprobante ?: return@registerForActivityResult
        guardarVistaComoJpgEnUri(uri, vista)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySeatSelectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)

        viaje = TripSchedule(
            id = intent.getStringExtra("VIAJE_ID") ?: "TC-01",
            origen = intent.getStringExtra("ORIGEN") ?: "TERMINAL LIMA",
            destino = intent.getStringExtra("DESTINO") ?: "TOCACHE",
            servicio = intent.getStringExtra("SERVICIO") ?: "BUS CAMA",
            terminal = intent.getStringExtra("ORIGEN") ?: "LIMA",
            horaSalida = intent.getStringExtra("HORA_SALIDA") ?: "5:30 PM",
            precioPiso1 = intent.getDoubleExtra("PRECIO_PISO1", 100.0),
            precioPiso2 = intent.getDoubleExtra("PRECIO_PISO2", 90.0)
        )
        fechaIso = intent.getStringExtra("FECHA_ISO").orEmpty()
        fechaLegible = intent.getStringExtra("FECHA_LEGIBLE").orEmpty()
        maxPasajeros = intent.getIntExtra("NUM_PASAJEROS", 1)

        refrescarOcupadosDesdeDb()

        configurarVistaInicial()
        configurarBotonesPiso()
        configurarOpcionesPago()
        configurarAutocompletadoDniPasajero()
        configurarNavegacion()
        dibujarCroquisBus()
    }

    override fun onResume() {
        super.onResume()
        refrescarOcupadosDesdeDb()
        if (!enPasoDatosPasajero) {
            dibujarCroquisBus()
        }
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }

    private fun configurarAutocompletadoDniPasajero() {
        binding.etDniPasajero.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val dni = s?.toString()?.trim().orEmpty()
                jobConsultaPasajero?.cancel()
                if (dni.length == 8) {
                    jobConsultaPasajero = uiScope.launch {
                        autocompletarDatosPasajero(dni)
                    }
                }
            }
        })
    }

    private suspend fun autocompletarDatosPasajero(documento: String) {
        val local = withContext(Dispatchers.IO) {
            dbHelper.buscarClientePorDocumento(documento)
        }

        val mockResponse = if (local == null) {
            withContext(Dispatchers.IO) {
                MockDniApiService.consultarPorDni(documento)
            }
        } else {
            null
        }

        if (mockResponse != null) {
            withContext(Dispatchers.IO) {
                dbHelper.guardarClienteCache(
                    documento = mockResponse.documento,
                    nombre = mockResponse.nombreCompleto,
                    telefono = mockResponse.telefono,
                    origenDato = mockResponse.origenDato
                )
            }
        }

        val nombreResuelto = local?.nombre ?: mockResponse?.nombreCompleto.orEmpty()
        val telefonoResuelto = local?.telefono ?: mockResponse?.telefono.orEmpty()
        if (nombreResuelto.isBlank() && telefonoResuelto.isBlank()) return

        if (binding.etDniPasajero.text?.toString()?.trim() != documento) return

        val nombreActual = binding.etNombrePasajero.text?.toString()?.trim().orEmpty()
        val puedePonerNombre = nombreActual.isEmpty() ||
                nombreActual.equals(ultimoNombreAutoPasajero, ignoreCase = true)

        if (puedePonerNombre && nombreResuelto.isNotBlank()) {
            binding.etNombrePasajero.setText(nombreResuelto)
            binding.tilNombrePasajero.error = null
            ultimoNombreAutoPasajero = nombreResuelto
        }

        val telActual = binding.etTelefonoPasajero.text?.toString()?.trim().orEmpty()
        val puedePonerTel = telActual.isEmpty() || telActual == ultimoTelAutoPasajero

        if (puedePonerTel && telefonoResuelto.isNotBlank()) {
            binding.etTelefonoPasajero.setText(telefonoResuelto)
            binding.tilTelefonoPasajero.error = null
            ultimoTelAutoPasajero = telefonoResuelto
        }

        binding.tilDniPasajero.error = null
    }

    private fun refrescarOcupadosDesdeDb() {
        asientosOcupadosDb = dbHelper.obtenerAsientosOcupados(viaje.id, fechaIso)
        val removidos = asientosSeleccionados.keys.filter { asientosOcupadosDb.contains(it) }
        if (removidos.isNotEmpty()) {
            removidos.forEach { asientosSeleccionados.remove(it) }
            actualizarResumenSeleccion()
            Toast.makeText(
                this,
                "El asiento ${removidos.joinToString(", ")} ya fue ocupado.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun configurarVistaInicial() {
        binding.tvRutaCroquis.text =
            "RUTA: ${viaje.origen} - ${viaje.destino} ($fechaLegible • ${viaje.horaSalida})"
        binding.btnPiso1.text = "Piso 1 (S/ ${viaje.precioPiso1.toInt()})"
        binding.btnPiso2.text = "Piso 2 (S/ ${viaje.precioPiso2.toInt()})"
        actualizarResumenSeleccion()
    }

    private fun configurarBotonesPiso() {
        binding.btnPiso1.setOnClickListener {
            pisoActual = 1
            actualizarEstiloBotonesPiso()
            dibujarCroquisBus()
        }

        binding.btnPiso2.setOnClickListener {
            pisoActual = 2
            actualizarEstiloBotonesPiso()
            dibujarCroquisBus()
        }
        actualizarEstiloBotonesPiso()
    }

    private fun actualizarEstiloBotonesPiso() {
        val azul = Color.parseColor("#0D6EFD")
        val blanco = Color.WHITE

        if (pisoActual == 1) {
            binding.btnPiso1.setBackgroundColor(azul)
            binding.btnPiso1.setTextColor(blanco)
            binding.btnPiso2.setBackgroundColor(blanco)
            binding.btnPiso2.setTextColor(azul)
            binding.tvEtiquetaPisoBus.text = "PISO 1"
        } else {
            binding.btnPiso2.setBackgroundColor(azul)
            binding.btnPiso2.setTextColor(blanco)
            binding.btnPiso1.setBackgroundColor(blanco)
            binding.btnPiso1.setTextColor(azul)
            binding.tvEtiquetaPisoBus.text = "PISO 2"
        }
    }

    private fun configurarOpcionesPago() {
        binding.rgTipoOperacion.setOnCheckedChangeListener { _, checkedId ->
            val esVenta = checkedId == R.id.rbVenta
            binding.layoutOpcionesPagoPasaje.visibility = if (esVenta) View.VISIBLE else View.GONE
            recalcularVueltoPasaje()
        }

        binding.rgMetodoPagoPasaje.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.rbPagoEfectivoPasaje -> {
                    binding.layoutPagoEfectivoPasaje.visibility = View.VISIBLE
                    binding.layoutCapturaPagoPasaje.visibility = View.GONE
                }
                else -> {
                    binding.layoutPagoEfectivoPasaje.visibility = View.GONE
                    binding.layoutCapturaPagoPasaje.visibility = View.VISIBLE
                    actualizarEstadoCaptura()
                    desplazarHaciaCampoPago()
                }
            }
            recalcularVueltoPasaje()
        }

        binding.btnAdjuntarCapturaPasaje.setOnClickListener {
            seleccionarCapturaPagoLauncher.launch("image/*")
        }

        binding.etPagaConPasaje.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                desplazarHaciaCampoPago()
            }
        }

        binding.etPagaConPasaje.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                recalcularVueltoPasaje()
                desplazarHaciaCampoPago()
            }
        })
    }

    private fun actualizarEstadoCaptura() {
        if (uriCapturaPago != null) {
            binding.imgPreviewCapturaPasaje.setImageURI(uriCapturaPago)
            binding.imgPreviewCapturaPasaje.visibility = View.VISIBLE
            binding.tvEstadoCapturaPasaje.text = "Captura / voucher adjuntado correctamente."
            binding.tvEstadoCapturaPasaje.setTextColor(Color.parseColor("#047857"))
        } else {
            binding.imgPreviewCapturaPasaje.visibility = View.GONE
            binding.tvEstadoCapturaPasaje.text =
                "Obligatorio adjuntar imagen de captura o voucher para este método."
            binding.tvEstadoCapturaPasaje.setTextColor(Color.parseColor("#B91C1C"))
        }
    }

    private fun desplazarHaciaCampoPago() {
        binding.scrollCroquis.post {
            binding.scrollCroquis.smoothScrollTo(0, binding.layoutOpcionesPagoPasaje.bottom)
        }
    }

    private fun obtenerTotalActual(): Double {
        return asientosSeleccionados.values.sumOf { it.precio }
    }

    private fun obtenerMetodoPagoSeleccionado(): MetodoPagoMulticanal {
        if (binding.rgMetodoPagoPasaje.checkedRadioButtonId == R.id.rbPagoBilleteraPasaje) {
            return MetodoPagoMulticanal.YAPE
        }
        if (binding.rgMetodoPagoPasaje.checkedRadioButtonId == R.id.rbPagoTarjetaPasaje) {
            return MetodoPagoMulticanal.entries.firstOrNull { entrada ->
                entrada.name.contains("TARJETA", ignoreCase = true) ||
                        entrada.name.contains("POS", ignoreCase = true)
            } ?: MetodoPagoMulticanal.EFECTIVO
        }
        return MetodoPagoMulticanal.EFECTIVO
    }

    private fun recalcularVueltoPasaje() {
        val total = obtenerTotalActual()
        if (!binding.rbVenta.isChecked || obtenerMetodoPagoSeleccionado() != MetodoPagoMulticanal.EFECTIVO) {
            binding.tvVueltoPasaje.text = "Vuelto: S/ 0.00"
            return
        }

        val pagaCon = binding.etPagaConPasaje.text?.toString()?.trim()?.toDoubleOrNull() ?: 0.0
        val vuelto = (pagaCon - total).coerceAtLeast(0.0)
        binding.tvVueltoPasaje.text = String.format(Locale.getDefault(), "Vuelto: S/ %.2f", vuelto)
    }

    private fun dibujarCroquisBus() {
        binding.contenedorFilasBus.removeAllViews()

        val filas: List<List<String>> = if (pisoActual == 1) {
            listOf(
                listOf("49", "50", "TV", "EMPTY", "51"),
                listOf("52", "53", "AISLE", "EMPTY", "54"),
                listOf("55", "56", "AISLE", "EMPTY", "57"),
                listOf("58", "59", "AISLE", "EMPTY", "60")
            )
        } else {
            listOf(
                listOf("1", "2", "TV", "4", "3"),
                listOf("5", "6", "AISLE", "8", "7"),
                listOf("9", "10", "AISLE", "ESC", "EMPTY"),
                listOf("11", "12", "AISLE", "EMPTY", "EMPTY"),
                listOf("13", "14", "TV", "16", "15"),
                listOf("17", "18", "AISLE", "20", "19"),
                listOf("21", "22", "AISLE", "24", "23"),
                listOf("25", "26", "AISLE", "28", "27"),
                listOf("29", "30", "TV", "32", "31"),
                listOf("33", "34", "AISLE", "36", "35"),
                listOf("37", "38", "AISLE", "40", "39"),
                listOf("41", "42", "AISLE", "44", "43"),
                listOf("45", "46", "AISLE", "48", "47")
            )
        }

        val precioPiso = if (pisoActual == 1) viaje.precioPiso1 else viaje.precioPiso2

        filas.forEach { fila ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpToPx(8) }
            }

            fila.forEach { celda ->
                when (celda) {
                    "AISLE" -> {
                        val pasadizo = View(this).apply {
                            layoutParams = LinearLayout.LayoutParams(dpToPx(28), dpToPx(42))
                        }
                        rowLayout.addView(pasadizo)
                    }
                    "TV" -> {
                        val tvContainer = LinearLayout(this).apply {
                            gravity = Gravity.CENTER
                            layoutParams = LinearLayout.LayoutParams(dpToPx(28), dpToPx(42))
                        }
                        val tvIcon = ImageView(this).apply {
                            setImageResource(R.drawable.ic_tv)
                            contentDescription = "TV"
                            layoutParams = LinearLayout.LayoutParams(dpToPx(22), dpToPx(22))
                        }
                        tvContainer.addView(tvIcon)
                        rowLayout.addView(tvContainer)
                    }
                    "EMPTY" -> {
                        val espacioAsiento = View(this).apply {
                            layoutParams = LinearLayout.LayoutParams(dpToPx(48), dpToPx(42)).apply {
                                marginStart = dpToPx(3)
                                marginEnd = dpToPx(3)
                            }
                            visibility = View.INVISIBLE
                        }
                        rowLayout.addView(espacioAsiento)
                    }
                    "ESC" -> {
                        val escIcon = ImageView(this).apply {
                            setImageResource(R.drawable.ic_escalera)
                            contentDescription = "Escalera"
                            scaleType = ImageView.ScaleType.CENTER_INSIDE
                            setBackgroundResource(R.drawable.bg_input_box)
                            layoutParams = LinearLayout.LayoutParams(dpToPx(48), dpToPx(42)).apply {
                                marginStart = dpToPx(3)
                                marginEnd = dpToPx(3)
                            }
                        }
                        rowLayout.addView(escIcon)
                    }
                    else -> {
                        val numeroAsiento = celda.toInt()
                        val estado = when {
                            asientosOcupadosDb.contains(numeroAsiento) -> SeatStatus.OCUPADO
                            asientosSeleccionados.containsKey(numeroAsiento) -> SeatStatus.ELEGIDO
                            else -> SeatStatus.LIBRE
                        }

                        val seatView = TextView(this).apply {
                            text = numeroAsiento.toString()
                            gravity = Gravity.CENTER
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setTypeface(null, Typeface.BOLD)
                            layoutParams = LinearLayout.LayoutParams(dpToPx(48), dpToPx(42)).apply {
                                marginStart = dpToPx(3)
                                marginEnd = dpToPx(3)
                            }

                            when (estado) {
                                SeatStatus.LIBRE -> {
                                    background = crearDrawableButaca(
                                        relleno = Color.parseColor("#E8F8F0"),
                                        borde = Color.parseColor("#00A859"),
                                        respaldo = Color.parseColor("#00A859")
                                    )
                                    setTextColor(Color.parseColor("#007A3D"))
                                }
                                SeatStatus.OCUPADO -> {
                                    background = crearDrawableButaca(
                                        relleno = Color.parseColor("#FDECEC"),
                                        borde = Color.parseColor("#E57373"),
                                        respaldo = Color.parseColor("#C62828")
                                    )
                                    setTextColor(Color.parseColor("#C62828"))
                                }
                                SeatStatus.ELEGIDO -> {
                                    background = crearDrawableButaca(
                                        relleno = Color.parseColor("#E7F1FF"),
                                        borde = Color.parseColor("#0D6EFD"),
                                        respaldo = Color.parseColor("#0D6EFD")
                                    )
                                    setTextColor(Color.parseColor("#0D6EFD"))
                                }
                            }

                            setOnClickListener {
                                manejarClickAsiento(numeroAsiento, pisoActual, precioPiso)
                            }
                        }
                        rowLayout.addView(seatView)
                    }
                }
            }

            binding.contenedorFilasBus.addView(rowLayout)
        }
    }

    private fun crearDrawableButaca(relleno: Int, borde: Int, respaldo: Int): LayerDrawable {
        val cuerpo = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(8).toFloat()
            setColor(relleno)
            setStroke(dpToPx(2), borde)
        }

        val cabecera = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(
                dpToPx(7).toFloat(), dpToPx(7).toFloat(),
                dpToPx(7).toFloat(), dpToPx(7).toFloat(),
                0f, 0f,
                0f, 0f
            )
            setColor(respaldo)
        }

        return LayerDrawable(arrayOf(cuerpo, cabecera)).apply {
            setLayerHeight(1, dpToPx(7))
            setLayerGravity(1, Gravity.TOP)
        }
    }

    private fun manejarClickAsiento(numero: Int, piso: Int, precio: Double) {
        refrescarOcupadosDesdeDb()
        if (asientosOcupadosDb.contains(numero)) {
            dibujarCroquisBus()
            Toast.makeText(this, "El asiento $numero ya está ocupado o reservado", Toast.LENGTH_SHORT).show()
            return
        }

        if (asientosSeleccionados.containsKey(numero)) {
            asientosSeleccionados.remove(numero)
        } else {
            if (asientosSeleccionados.size >= maxPasajeros) {
                Toast.makeText(
                    this,
                    "Solo puedes elegir hasta $maxPasajeros asiento(s) según tu búsqueda",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            asientosSeleccionados[numero] = BusSeat(numero, piso, precio, SeatStatus.ELEGIDO)
        }

        actualizarResumenSeleccion()
        dibujarCroquisBus()
    }

    private fun actualizarResumenSeleccion() {
        val elegidos = asientosSeleccionados.keys.toList()
        binding.tvContadorPasajeros.text = "${elegidos.size} / $maxPasajeros elegidos"
        binding.tvAsientosElegidosResumen.text = if (elegidos.isEmpty()) {
            "ASIENTOS ELEGIDOS: Ninguno"
        } else {
            "ASIENTOS ELEGIDOS: ${elegidos.joinToString(", ")}"
        }

        val total = obtenerTotalActual()
        binding.tvTotalOperacion.text = String.format(Locale.getDefault(), "Total: S/ %.2f", total)
        recalcularVueltoPasaje()
    }

    private fun configurarNavegacion() {
        binding.btnVolverCroquis.setOnClickListener {
            if (enPasoDatosPasajero) {
                enPasoDatosPasajero = false
                refrescarOcupadosDesdeDb()
                dibujarCroquisBus()
                binding.layoutPasoPasajero.visibility = View.GONE
                binding.layoutPasoCroquis.visibility = View.VISIBLE
                binding.btnSiguienteAsientos.text = "Siguiente  >"
                binding.tvStep2.setTextColor(Color.parseColor("#C62828"))
                binding.tvStep3.setTextColor(Color.parseColor("#757575"))
            } else {
                finish()
            }
        }

        binding.btnSiguienteAsientos.setOnClickListener {
            if (!enPasoDatosPasajero) {
                refrescarOcupadosDesdeDb()
                if (asientosSeleccionados.isEmpty()) {
                    dibujarCroquisBus()
                    Toast.makeText(this, "Selecciona al menos un asiento libre", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (binding.etPagaConPasaje.text.isNullOrBlank()) {
                    binding.etPagaConPasaje.setText(
                        String.format(Locale.US, "%.2f", obtenerTotalActual())
                    )
                }
                recalcularVueltoPasaje()
                enPasoDatosPasajero = true
                binding.layoutPasoCroquis.visibility = View.GONE
                binding.layoutPasoPasajero.visibility = View.VISIBLE
                binding.btnSiguienteAsientos.text = "Confirmar Operación"
                binding.tvStep2.setTextColor(Color.parseColor("#757575"))
                binding.tvStep3.setTextColor(Color.parseColor("#C62828"))
            } else {
                confirmarYGuardarOperacion()
            }
        }
    }

    private fun confirmarYGuardarOperacion() {
        refrescarOcupadosDesdeDb()
        if (asientosSeleccionados.isEmpty()) {
            enPasoDatosPasajero = false
            binding.layoutPasoPasajero.visibility = View.GONE
            binding.layoutPasoCroquis.visibility = View.VISIBLE
            binding.btnSiguienteAsientos.text = "Siguiente  >"
            dibujarCroquisBus()
            Toast.makeText(
                this,
                "El asiento seleccionado ya fue ocupado. Elige otro asiento libre.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val dni = binding.etDniPasajero.text?.toString()?.trim().orEmpty()
        val nombre = binding.etNombrePasajero.text?.toString()?.trim().orEmpty()
        val telefono = binding.etTelefonoPasajero.text?.toString()?.trim().orEmpty()

        binding.tilDniPasajero.error =
            if (dni.length != 8) "Ingresa un DNI válido de 8 dígitos" else null
        binding.tilNombrePasajero.error =
            if (nombre.length < 3) "Ingresa el nombre completo del pasajero" else null
        binding.tilTelefonoPasajero.error =
            if (telefono.length < 9) "Ingresa un celular de 9 dígitos" else null

        if (dni.length != 8 || nombre.length < 3 || telefono.length < 9) return

        val tipoOperacion = if (binding.rbVenta.isChecked) "VENTA" else "RESERVA"
        val listaAsientos = asientosSeleccionados.values.toList()
        val total = obtenerTotalActual()

        val metodoPago = if (tipoOperacion == "VENTA") {
            obtenerMetodoPagoSeleccionado()
        } else {
            MetodoPagoMulticanal.EFECTIVO
        }

        var montoRecibido = total
        var vuelto = 0.0
        var codigoOperacion = ""

        if (tipoOperacion == "VENTA") {
            when (metodoPago) {
                MetodoPagoMulticanal.EFECTIVO -> {
                    val pagaCon = binding.etPagaConPasaje.text?.toString()?.trim()?.toDoubleOrNull()
                    if (pagaCon == null || pagaCon < total) {
                        binding.etPagaConPasaje.error =
                            "Ingresa un monto igual o mayor a S/ ${String.format(Locale.getDefault(), "%.2f", total)}"
                        desplazarHaciaCampoPago()
                        return
                    }
                    binding.etPagaConPasaje.error = null
                    montoRecibido = pagaCon
                    vuelto = (pagaCon - total).coerceAtLeast(0.0)
                }
                else -> {
                    if (uriCapturaPago == null) {
                        actualizarEstadoCaptura()
                        desplazarHaciaCampoPago()
                        Toast.makeText(
                            this,
                            "Debes adjuntar una imagen de captura o voucher para continuar.",
                            Toast.LENGTH_LONG
                        ).show()
                        return
                    }
                    codigoOperacion = uriCapturaPago.toString()
                }
            }
        }

        val guardado = dbHelper.registrarOperacionAsientos(
            viaje = viaje,
            fechaViaje = fechaIso,
            asientosSeleccionados = listaAsientos,
            tipoOperacion = tipoOperacion,
            dni = dni,
            nombre = nombre,
            telefono = telefono,
            metodoPago = metodoPago,
            montoRecibido = montoRecibido,
            vuelto = vuelto,
            codigoOperacion = codigoOperacion
        )

        if (!guardado) {
            refrescarOcupadosDesdeDb()
            enPasoDatosPasajero = false
            binding.layoutPasoPasajero.visibility = View.GONE
            binding.layoutPasoCroquis.visibility = View.VISIBLE
            binding.btnSiguienteAsientos.text = "Siguiente  >"
            dibujarCroquisBus()
            Toast.makeText(
                this,
                "Uno de los asientos ya fue tomado. Intenta nuevamente.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        mostrarComprobanteBoleto(
            tipoOperacion = tipoOperacion,
            listaAsientos = listaAsientos,
            dni = dni,
            nombre = nombre.uppercase(Locale.getDefault()),
            telefono = telefono,
            total = total
        )
    }

    private fun mostrarComprobanteBoleto(
        tipoOperacion: String,
        listaAsientos: List<BusSeat>,
        dni: String,
        nombre: String,
        telefono: String,
        total: Double
    ) {
        val asientosTexto = listaAsientos.joinToString(", ") { "${it.numero} (P${it.piso})" }
        val tituloComprobante = if (tipoOperacion == "VENTA") {
            "BOLETA DE VENTA - TURISMO CHOCANO"
        } else {
            "CONSTANCIA DE RESERVA - TURISMO CHOCANO"
        }

        val vistaBoleto = layoutInflater.inflate(R.layout.dialog_comprobante_boleto, null)

        vistaBoleto.findViewById<TextView>(R.id.tvTituloComprobante).text = tituloComprobante
        vistaBoleto.findViewById<TextView>(R.id.tvEmbarqueBoleto).text =
            "Embarque: ${viaje.origen} (${viaje.terminal})"
        vistaBoleto.findViewById<TextView>(R.id.tvRutaBoleto).text =
            "Ruta: ${viaje.origen} - ${viaje.destino}"
        vistaBoleto.findViewById<TextView>(R.id.tvServicioBoleto).text =
            "Servicio: ${viaje.servicio}"
        vistaBoleto.findViewById<TextView>(R.id.tvAsientoBoleto).text =
            "Asiento(s): $asientosTexto"
        vistaBoleto.findViewById<TextView>(R.id.tvPaxBoleto).text =
            "PAX: $nombre"
        vistaBoleto.findViewById<TextView>(R.id.tvDniBoleto).text =
            "DNI: $dni   |   Tel: $telefono"
        vistaBoleto.findViewById<TextView>(R.id.tvFechaHoraViajeBoleto).text =
            "Fecha Viaje: $fechaLegible\nHora Viaje: ${viaje.horaSalida}"

        vistaBoleto.findViewById<TextView>(R.id.tvTotalBoleto).text =
            String.format(Locale.getDefault(), "TOTAL (S/):  S/ %.2f", total)

        ultimoNombreArchivoBase = "boleta_${fechaIso}_${listaAsientos.joinToString("-") { it.numero.toString() }}"

        val dialog = AlertDialog.Builder(this)
            .setView(vistaBoleto)
            .setCancelable(false)
            .setPositiveButton("Volver al Inicio") { _, _ ->
                startActivity(Intent(this, HomeActivity::class.java))
                finishAffinity()
            }
            .create()

        val areaCapturable = vistaBoleto.findViewById<View>(R.id.layoutAreaBoleto) ?: vistaBoleto
        ultimaVistaComprobante = areaCapturable

        vistaBoleto.findViewById<View>(R.id.btnGuardarPdfBoleto)?.setOnClickListener {
            ultimaVistaComprobante = areaCapturable
            crearPdfLauncher.launch("$ultimoNombreArchivoBase.pdf")
        }

        vistaBoleto.findViewById<View>(R.id.btnGuardarJpgBoleto)?.setOnClickListener {
            ultimaVistaComprobante = areaCapturable
            crearJpgLauncher.launch("$ultimoNombreArchivoBase.jpg")
        }

        vistaBoleto.findViewById<View>(R.id.btnImprimirBoleto)?.setOnClickListener {
            imprimirVistaComprobante(areaCapturable, ultimoNombreArchivoBase)
        }

        dialog.show()
    }

    private fun crearBitmapDesdeVista(vista: View): Bitmap {
        val width = vista.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val height = vista.height.takeIf { it > 0 } ?: dpToPx(420)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        vista.draw(canvas)
        return bitmap
    }

    private fun guardarVistaComoPdfEnUri(uri: Uri, vista: View) {
        try {
            val bitmap = crearBitmapDesdeVista(vista)
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val maxWidth = 515f
            val scale = maxWidth / bitmap.width.toFloat()
            val scaledHeight = (bitmap.height * scale).coerceAtMost(760f)
            val scaledBitmap = Bitmap.createScaledBitmap(
                bitmap,
                maxWidth.toInt(),
                scaledHeight.toInt(),
                true
            )
            canvas.drawBitmap(scaledBitmap, 40f, 36f, null)
            doc.finishPage(page)

            contentResolver.openOutputStream(uri)?.use { out ->
                doc.writeTo(out)
            }
            doc.close()
            Toast.makeText(this, "Boleta PDF guardada correctamente.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error al guardar PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun guardarVistaComoJpgEnUri(uri: Uri, vista: View) {
        try {
            val bitmap = crearBitmapDesdeVista(vista)
            contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            Toast.makeText(this, "Boleta JPG guardada correctamente.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error al guardar JPG: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun imprimirVistaComprobante(vista: View, nombreJob: String) {
        try {
            val bitmap = crearBitmapDesdeVista(vista)
            val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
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
                    val info = PrintDocumentInfo.Builder("$nombreJob.pdf")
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
                    val doc = PdfDocument()
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                        val page = doc.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)

                        val maxWidth = 515f
                        val scale = maxWidth / bitmap.width.toFloat()
                        val scaledHeight = (bitmap.height * scale).coerceAtMost(760f)
                        val scaledBitmap = Bitmap.createScaledBitmap(
                            bitmap,
                            maxWidth.toInt(),
                            scaledHeight.toInt(),
                            true
                        )
                        canvas.drawBitmap(scaledBitmap, 40f, 36f, null)
                        doc.finishPage(page)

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
            printManager.print(nombreJob, adapter, PrintAttributes.Builder().build())
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo imprimir: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}