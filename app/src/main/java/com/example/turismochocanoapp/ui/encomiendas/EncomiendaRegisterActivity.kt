package com.example.turismochocanoapp.ui.encomiendas

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.print.PrintHelper
import com.example.turismochocanoapp.R
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.data.local.ChocanoRules
import com.example.turismochocanoapp.data.local.EncomiendaBulto
import com.example.turismochocanoapp.data.local.EncomiendaRecord
import com.example.turismochocanoapp.data.local.EncomiendaTipoProducto
import com.example.turismochocanoapp.data.local.EstadoPago
import com.example.turismochocanoapp.data.local.MetodoPagoMulticanal
import com.example.turismochocanoapp.data.local.MomentoCobro
import com.example.turismochocanoapp.data.remote.MockDniApiService
import com.example.turismochocanoapp.databinding.ActivityEncomiendaRegisterBinding
import com.example.turismochocanoapp.ui.home.HomeActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class EncomiendaRegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEncomiendaRegisterBinding
    private lateinit var dbHelper: ChocanoDbHelper

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobRemitente: Job? = null
    private var jobDestinatario: Job? = null

    private var ultimoNombreAutoRemitente: String? = null
    private var ultimoTelAutoRemitente: String? = null
    private var ultimoNombreAutoDestinatario: String? = null
    private var ultimoTelAutoDestinatario: String? = null

    private val ciudadesEncomienda = listOf("LIMA", "UCHIZA", "TOCACHE")
    private val bultosAgregados = mutableListOf<EncomiendaBulto>()
    private var fechaTrasladoIso: String = ""
    private var fechaTrasladoLegible: String = ""
    private var uriCapturaPago: Uri? = null

    private var vistaBoletaActual: LinearLayout? = null
    private var tvEstadoExportActual: TextView? = null

    private var layoutEfectivoInline: LinearLayout? = null
    private var etMontoRecibidoInline: EditText? = null
    private var tvVueltoInline: TextView? = null

    private val seleccionarCapturaPagoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            uriCapturaPago = uri
            binding.ivCapturaPago.visibility = View.VISIBLE
            binding.ivCapturaPago.setImageURI(uri)
            binding.tvEstadoCapturaPago.text = "Captura / foto de pago adjuntada."
            binding.tvEstadoCapturaPago.setTextColor(Color.parseColor("#047857"))
            limpiarErrorGeneral()
        }
    }

    private val crearArchivoPdfLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { destinoUri: Uri? ->
        val contenedor = vistaBoletaActual
        if (destinoUri != null && contenedor != null) {
            val bmp = renderizarVistaComoBitmap(contenedor)
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, 1).create()
            val page = doc.startPage(pageInfo)
            page.canvas.drawBitmap(bmp, 0f, 0f, null)
            doc.finishPage(page)

            val ok = escribirEnUri(destinoUri) { out -> doc.writeTo(out) }
            doc.close()
            tvEstadoExportActual?.text = if (ok) {
                "PDF guardado en la ubicación seleccionada."
            } else {
                "No se pudo guardar el PDF."
            }
        }
    }

    private val crearArchivoJpgLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { destinoUri: Uri? ->
        val contenedor = vistaBoletaActual
        if (destinoUri != null && contenedor != null) {
            val bmp = renderizarVistaComoBitmap(contenedor)
            val ok = escribirEnUri(destinoUri) { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            tvEstadoExportActual?.text = if (ok) {
                "JPG guardado en la ubicación seleccionada."
            } else {
                "No se pudo guardar el JPG."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEncomiendaRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = ChocanoDbHelper(this)

        inicializarFechaPorDefecto()
        configurarSpinners()
        configurarBloqueEfectivoInline()
        configurarMetodoPago()
        configurarAutocompletadoDocumentos()
        configurarAcciones()
        refrescarListaBultos()
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }

    private fun configurarAutocompletadoDocumentos() {
        binding.etRemitenteDoc.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val doc = s?.toString()?.trim().orEmpty()
                jobRemitente?.cancel()
                if (doc.length == 8) {
                    jobRemitente = uiScope.launch {
                        autocompletarCamposCliente(
                            documento = doc,
                            etNombre = binding.etRemitenteNombre,
                            etTelefono = binding.etRemitenteTel,
                            esRemitente = true
                        )
                    }
                }
            }
        })

        binding.etDestinatarioDoc.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val doc = s?.toString()?.trim().orEmpty()
                jobDestinatario?.cancel()
                if (doc.length == 8) {
                    jobDestinatario = uiScope.launch {
                        autocompletarCamposCliente(
                            documento = doc,
                            etNombre = binding.etDestinatarioNombre,
                            etTelefono = binding.etDestinatarioTel,
                            esRemitente = false
                        )
                    }
                }
            }
        })
    }

    private suspend fun autocompletarCamposCliente(
        documento: String,
        etNombre: EditText,
        etTelefono: EditText,
        esRemitente: Boolean
    ) {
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

        if (binding.etRemitenteDoc.text?.toString()?.trim() != documento && esRemitente) return
        if (binding.etDestinatarioDoc.text?.toString()?.trim() != documento && !esRemitente) return

        val nombreActual = etNombre.text?.toString()?.trim().orEmpty()
        val anteriorAutoNombre = if (esRemitente) ultimoNombreAutoRemitente else ultimoNombreAutoDestinatario
        val puedePonerNombre = nombreActual.isEmpty() || nombreActual.equals(anteriorAutoNombre, ignoreCase = true)

        if (puedePonerNombre && nombreResuelto.isNotBlank()) {
            etNombre.setText(nombreResuelto)
            etNombre.error = null
            if (esRemitente) {
                ultimoNombreAutoRemitente = nombreResuelto
            } else {
                ultimoNombreAutoDestinatario = nombreResuelto
            }
        }

        val telActual = etTelefono.text?.toString()?.trim().orEmpty()
        val anteriorAutoTel = if (esRemitente) ultimoTelAutoRemitente else ultimoTelAutoDestinatario
        val puedePonerTel = telActual.isEmpty() || telActual == anteriorAutoTel

        if (puedePonerTel && telefonoResuelto.isNotBlank()) {
            etTelefono.setText(telefonoResuelto)
            etTelefono.error = null
            if (esRemitente) {
                ultimoTelAutoRemitente = telefonoResuelto
            } else {
                ultimoTelAutoDestinatario = telefonoResuelto
            }
        }
    }

    private fun mostrarErrorGeneral(mensaje: String) {
        binding.tvErrorFormulario.visibility = View.VISIBLE
        binding.tvErrorFormulario.text = mensaje
    }

    private fun limpiarErrorGeneral() {
        binding.tvErrorFormulario.visibility = View.GONE
        binding.tvErrorFormulario.text = ""
    }

    private fun inicializarFechaPorDefecto() {
        val hoy = Calendar.getInstance()
        fechaTrasladoIso = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(hoy.time)
        fechaTrasladoLegible = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(hoy.time)
        binding.etFechaTraslado.setText(fechaTrasladoLegible)
    }

    private fun configurarSpinners() {
        val adapterCiudades = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            ciudadesEncomienda
        )
        binding.spOrigenEncomienda.adapter = adapterCiudades
        binding.spDestinoEncomienda.adapter = adapterCiudades
        binding.spOrigenEncomienda.setSelection(0) // LIMA
        binding.spDestinoEncomienda.setSelection(2) // TOCACHE

        val tipos = EncomiendaTipoProducto.entries
        val etiquetasTipos = tipos.map {
            "${it.etiqueta} (Base S/ ${String.format(Locale.getDefault(), "%.2f", it.tarifaBase)})"
        }
        val adapterTipos = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            etiquetasTipos
        )
        binding.spTipoProducto.adapter = adapterTipos

        binding.spTipoProducto.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val seleccionado = tipos[position]
                binding.tvDetalleTipoProducto.text = seleccionado.detalleMedida
                binding.layoutMedidasExtra.visibility =
                    if (seleccionado == EncomiendaTipoProducto.OTRA_MEDIDA) View.VISIBLE else View.GONE
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun configurarBloqueEfectivoInline() {
        val padH = (32 * resources.displayMetrics.density).toInt()
        val padTop = (6 * resources.displayMetrics.density).toInt()

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padTop, 0, padTop)
            visibility = View.GONE
        }

        val etMonto = EditText(this).apply {
            hint = "Paga con (S/)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val tvVuelto = TextView(this).apply {
            text = "Vuelto: S/ 0.00"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#047857"))
            setPadding(0, (4 * resources.displayMetrics.density).toInt(), 0, 0)
        }

        etMonto.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                actualizarVueltoInline()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        contenedor.addView(etMonto)
        contenedor.addView(tvVuelto)

        val idxEfectivo = binding.rgMetodoPago.indexOfChild(binding.rbPagoEfectivo)
        if (idxEfectivo >= 0) {
            binding.rgMetodoPago.addView(contenedor, idxEfectivo + 1)
        } else {
            binding.rgMetodoPago.addView(contenedor)
        }

        layoutEfectivoInline = contenedor
        etMontoRecibidoInline = etMonto
        tvVueltoInline = tvVuelto
    }

    private fun actualizarVueltoInline() {
        val total = bultosAgregados.sumOf { it.subtotal }
        val recibido = etMontoRecibidoInline?.text?.toString()?.trim()?.toDoubleOrNull() ?: 0.0
        val vuelto = (recibido - total).coerceAtLeast(0.0)
        tvVueltoInline?.text = String.format(Locale.getDefault(), "Vuelto: S/ %.2f", vuelto)
    }

    private fun configurarMetodoPago() {
        actualizarVisibilidadPago(binding.rgMetodoPago.checkedRadioButtonId)
        binding.rgMetodoPago.setOnCheckedChangeListener { _, checkedId ->
            actualizarVisibilidadPago(checkedId)
            limpiarErrorGeneral()
        }
    }

    private fun actualizarVisibilidadPago(checkedId: Int) {
        when (checkedId) {
            R.id.rbPagoEfectivo -> {
                layoutEfectivoInline?.visibility = View.VISIBLE
                actualizarVueltoInline()
                binding.tvEstadoNfc.visibility = View.GONE
                binding.layoutCapturaPago.visibility = View.GONE
            }
            R.id.rbPagoBilletera -> {
                layoutEfectivoInline?.visibility = View.GONE
                binding.tvEstadoNfc.visibility = View.GONE
                binding.layoutCapturaPago.visibility = View.VISIBLE
            }
            R.id.rbPagoTarjetaNfc -> {
                layoutEfectivoInline?.visibility = View.GONE
                binding.tvEstadoNfc.visibility = View.VISIBLE
                binding.tvEstadoNfc.text = "POS NFC listo: acerque la tarjeta y adjunte captura/voucher."
                binding.layoutCapturaPago.visibility = View.VISIBLE
            }
        }
    }

    private fun configurarAcciones() {
        binding.btnVolverEncomienda.setOnClickListener { finish() }

        binding.etFechaTraslado.setOnClickListener {
            val cal = Calendar.getInstance()
            val dialog = DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    val elegido = Calendar.getInstance().apply {
                        set(year, month, dayOfMonth)
                    }
                    fechaTrasladoIso = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(elegido.time)
                    fechaTrasladoLegible = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(elegido.time)
                    binding.etFechaTraslado.setText(fechaTrasladoLegible)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            dialog.datePicker.minDate = System.currentTimeMillis() - 1000
            dialog.show()
        }

        binding.btnAgregarBulto.setOnClickListener {
            agregarBultoActual()
        }

        binding.btnAdjuntarCapturaPago.setOnClickListener {
            seleccionarCapturaPagoLauncher.launch("image/*")
        }

        binding.btnConfirmarPagoEncomienda.setOnClickListener {
            confirmarPagoYGenerarBoleta()
        }
    }

    private fun agregarBultoActual() {
        limpiarErrorGeneral()
        val tipo = EncomiendaTipoProducto.entries[binding.spTipoProducto.selectedItemPosition]
        val cantidadTexto = binding.etCantidadBulto.text?.toString()?.trim().orEmpty()
        val cantidad = cantidadTexto.toIntOrNull()

        if (cantidadTexto.isEmpty() || cantidad == null || cantidad < 1) {
            binding.etCantidadBulto.error = "Ingrese cantidad mínima de 1"
            binding.etCantidadBulto.requestFocus()
            return
        }
        binding.etCantidadBulto.error = null

        val pesoTexto = binding.etPesoKg.text?.toString()?.trim().orEmpty()
        val pesoKg = if (pesoTexto.isEmpty()) 0.0 else (pesoTexto.toDoubleOrNull() ?: -1.0)
        if (pesoTexto.isNotEmpty() && pesoKg <= 0.0) {
            binding.etPesoKg.error = "Peso mayor a 0"
            binding.etPesoKg.requestFocus()
            return
        }
        binding.etPesoKg.error = null

        val largoTexto = binding.etLargoCm.text?.toString()?.trim().orEmpty()
        val anchoTexto = binding.etAnchoCm.text?.toString()?.trim().orEmpty()
        val altoTexto = binding.etAltoCm.text?.toString()?.trim().orEmpty()

        val largoCm = if (largoTexto.isEmpty()) 0.0 else (largoTexto.toDoubleOrNull() ?: -1.0)
        val anchoCm = if (anchoTexto.isEmpty()) 0.0 else (anchoTexto.toDoubleOrNull() ?: -1.0)
        val altoCm = if (altoTexto.isEmpty()) 0.0 else (altoTexto.toDoubleOrNull() ?: -1.0)

        if (tipo == EncomiendaTipoProducto.OTRA_MEDIDA) {
            if (largoCm <= 0.0 || anchoCm <= 0.0 || altoCm <= 0.0) {
                binding.etLargoCm.error = "Requerido"
                binding.etAnchoCm.error = "Requerido"
                binding.etAltoCm.error = "Requerido"
                mostrarErrorGeneral("Para 'Otra Medida' ingresa largo, ancho y alto mayores a 0 cm.")
                return
            }
        } else if ((largoTexto.isNotEmpty() && largoCm <= 0.0) ||
            (anchoTexto.isNotEmpty() && anchoCm <= 0.0) ||
            (altoTexto.isNotEmpty() && altoCm <= 0.0)
        ) {
            mostrarErrorGeneral("Las medidas ingresadas deben ser mayores a 0 cm.")
            return
        }

        val descripcion = binding.etDescripcionBulto.text?.toString()?.trim().orEmpty()
        val subtotal = ChocanoRules.calcularTarifaBulto(
            tipo = tipo,
            cantidad = cantidad,
            largoCm = largoCm,
            anchoCm = anchoCm,
            altoCm = altoCm,
            pesoKg = pesoKg
        )

        bultosAgregados.add(
            EncomiendaBulto(
                tipoProducto = tipo,
                cantidad = cantidad,
                largoCm = largoCm,
                anchoCm = anchoCm,
                altoCm = altoCm,
                pesoKg = pesoKg,
                descripcion = if (descripcion.isBlank()) tipo.etiqueta else descripcion,
                subtotal = subtotal
            )
        )

        binding.etCantidadBulto.text?.clear()
        binding.etPesoKg.text?.clear()
        binding.etLargoCm.text?.clear()
        binding.etAnchoCm.text?.clear()
        binding.etAltoCm.text?.clear()
        binding.etDescripcionBulto.text?.clear()

        refrescarListaBultos()
    }

    private fun refrescarListaBultos() {
        binding.contenedorBultos.removeAllViews()

        if (bultosAgregados.isEmpty()) {
            val tvVacio = TextView(this).apply {
                text = "Aún no has agregado bultos."
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
                setPadding(8, 8, 8, 8)
            }
            binding.contenedorBultos.addView(tvVacio)
            binding.tvTotalEncomienda.text = "S/ 0.00"
            actualizarVueltoInline()
            return
        }

        bultosAgregados.forEachIndexed { index, b ->
            val fila = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(6, 4, 6, 4)
            }

            val dim = if (b.largoCm > 0 || b.anchoCm > 0 || b.altoCm > 0) {
                " (${b.largoCm.toInt()}x${b.anchoCm.toInt()}x${b.altoCm.toInt()} cm)"
            } else {
                ""
            }
            val peso = if (b.pesoKg > 0) " • ${b.pesoKg} kg" else ""

            val tvItem = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "${index + 1}. ${b.cantidad}x ${b.tipoProducto.etiqueta}$dim$peso — ${b.descripcion} (S/ ${
                    String.format(Locale.getDefault(), "%.2f", b.subtotal)
                })"
                textSize = 12f
                setTextColor(Color.parseColor("#1F2937"))
            }

            val btnMenos = Button(this).apply {
                text = "-"
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#B91C1C"))
                minimumWidth = 0
                minWidth = 0
                minimumHeight = 0
                minHeight = 0
                val sizePx = (36 * resources.displayMetrics.density).toInt()
                layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                    marginStart = (8 * resources.displayMetrics.density).toInt()
                }
                setPadding(0, 0, 0, 0)
                setOnClickListener {
                    if (index in bultosAgregados.indices) {
                        bultosAgregados.removeAt(index)
                        refrescarListaBultos()
                    }
                }
            }

            fila.addView(tvItem)
            fila.addView(btnMenos)
            binding.contenedorBultos.addView(fila)
        }

        val total = bultosAgregados.sumOf { it.subtotal }
        binding.tvTotalEncomienda.text = String.format(Locale.getDefault(), "S/ %.2f", total)
        actualizarVueltoInline()
    }

    private fun esDocumentoRealValido(doc: String): Boolean {
        if (!doc.matches(Regex("^\\d{8}$|^\\d{11}$"))) return false
        if (doc.all { it == doc[0] }) return false
        if (doc == "12345678" || doc == "87654321" || doc == "12345678901") return false
        if (doc.length == 11) {
            val prefijo = doc.take(2)
            if (prefijo !in setOf("10", "15", "17", "20")) return false
        }
        return true
    }

    private fun esTelefonoValidoSiExiste(tel: String): Boolean {
        if (tel.isBlank()) return true
        return tel.matches(Regex("^[9]\\d{8}$")) && !tel.all { it == tel[0] }
    }

    private fun confirmarPagoYGenerarBoleta() {
        limpiarErrorGeneral()
        val origen = binding.spOrigenEncomienda.selectedItem.toString()
        val destino = binding.spDestinoEncomienda.selectedItem.toString()

        val errorRuta = ChocanoRules.mensajeErrorRutaEncomienda(origen, destino)
        if (errorRuta != null) {
            mostrarErrorGeneral(errorRuta)
            return
        }

        if (bultosAgregados.isEmpty()) {
            mostrarErrorGeneral("Agrega al menos un bulto con cantidad mínima de 1.")
            return
        }

        val remNombre = binding.etRemitenteNombre.text?.toString()?.trim().orEmpty()
        val remDoc = binding.etRemitenteDoc.text?.toString()?.trim().orEmpty()
        val remTel = binding.etRemitenteTel.text?.toString()?.trim().orEmpty()
        val destNombre = binding.etDestinatarioNombre.text?.toString()?.trim().orEmpty()
        val destDoc = binding.etDestinatarioDoc.text?.toString()?.trim().orEmpty()
        val destTel = binding.etDestinatarioTel.text?.toString()?.trim().orEmpty()

        if (remNombre.length < 3) {
            binding.etRemitenteNombre.error = "Ingrese nombre o razón social válido"
            binding.etRemitenteNombre.requestFocus()
            return
        }
        binding.etRemitenteNombre.error = null

        if (!esDocumentoRealValido(remDoc)) {
            binding.etRemitenteDoc.error = "Ingrese un DNI (8 dígitos) o RUC (11 dígitos) válido"
            binding.etRemitenteDoc.requestFocus()
            return
        }
        binding.etRemitenteDoc.error = null

        if (!esTelefonoValidoSiExiste(remTel)) {
            binding.etRemitenteTel.error = "Celular inválido (9 dígitos, inicia con 9)"
            binding.etRemitenteTel.requestFocus()
            return
        }
        binding.etRemitenteTel.error = null

        if (destNombre.length < 3) {
            binding.etDestinatarioNombre.error = "Ingrese nombre o razón social válido"
            binding.etDestinatarioNombre.requestFocus()
            return
        }
        binding.etDestinatarioNombre.error = null

        if (!esDocumentoRealValido(destDoc)) {
            binding.etDestinatarioDoc.error = "Ingrese un DNI (8 dígitos) o RUC (11 dígitos) válido"
            binding.etDestinatarioDoc.requestFocus()
            return
        }
        binding.etDestinatarioDoc.error = null

        if (!esTelefonoValidoSiExiste(destTel)) {
            binding.etDestinatarioTel.error = "Celular inválido (9 dígitos, inicia con 9)"
            binding.etDestinatarioTel.requestFocus()
            return
        }
        binding.etDestinatarioTel.error = null

        val checkedPago = binding.rgMetodoPago.checkedRadioButtonId
        val metodoPago = when (checkedPago) {
            R.id.rbPagoBilletera -> "BILLETERA DIGITAL"
            R.id.rbPagoTarjetaNfc -> "TARJETA NFC"
            else -> "EFECTIVO"
        }

        if (checkedPago != R.id.rbPagoEfectivo && uriCapturaPago == null) {
            mostrarErrorGeneral("Debe adjuntar una imagen de captura o comprobante para $metodoPago.")
            return
        }

        val total = bultosAgregados.sumOf { it.subtotal }
        var montoRecibido = total
        var vuelto = 0.0

        if (checkedPago == R.id.rbPagoEfectivo) {
            val textoRecibido = etMontoRecibidoInline?.text?.toString()?.trim().orEmpty()
            if (textoRecibido.isNotEmpty()) {
                val recibido = textoRecibido.toDoubleOrNull()
                if (recibido == null || recibido < total) {
                    etMontoRecibidoInline?.error = "Debe ser mayor o igual a S/ ${
                        String.format(Locale.getDefault(), "%.2f", total)
                    }"
                    etMontoRecibidoInline?.requestFocus()
                    mostrarErrorGeneral("El monto recibido en efectivo no cubre el total.")
                    return
                }
                etMontoRecibidoInline?.error = null
                montoRecibido = recibido
                vuelto = (recibido - total).coerceAtLeast(0.0)
            }
        }

        val registrada = dbHelper.registrarEncomienda(
            origen = origen,
            destino = destino,
            fechaTraslado = fechaTrasladoLegible,
            remitenteNombre = remNombre,
            remitenteDoc = remDoc,
            remitenteTelefono = remTel,
            destinatarioNombre = destNombre,
            destinatarioDoc = destDoc,
            destinatarioTelefono = destTel,
            tipoEntrega = "ENTREGA EN AGENCIA",
            serieDoc = "",
            numeroDoc = "",
            metodoPago = metodoPago,
            bultos = bultosAgregados.toList(),
            momentoCobro = MomentoCobro.ORIGEN,
            estadoPago = EstadoPago.PAGADO
        )

        if (registrada == null) {
            mostrarErrorGeneral("No se pudo guardar la encomienda. Revise los datos.")
            return
        }

        dbHelper.registrarPago(
            referenciaId = registrada.id,
            tipoOperacion = "ENCOMIENDA",
            metodoPago = MetodoPagoMulticanal.desdeTexto(metodoPago),
            momentoCobro = MomentoCobro.ORIGEN,
            estadoPago = EstadoPago.PAGADO,
            montoTotal = total,
            montoRecibido = montoRecibido,
            vuelto = vuelto
        )

        mostrarBoletaConAcciones(registrada, montoRecibido, vuelto)
    }

    private fun mostrarBoletaConAcciones(
        record: EncomiendaRecord,
        montoRecibido: Double = record.total,
        vuelto: Double = 0.0
    ) {
        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(40, 32, 40, 24)
            setBackgroundColor(Color.WHITE)
        }

        val tvCabecera = TextView(this).apply {
            text = "TURISMO CHOCANO\nGUÍA / BOLETA DE ENCOMIENDA"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E3A8A"))
            gravity = Gravity.CENTER
        }

        val tvIdentificador = TextView(this).apply {
            text = "ORDEN N° ${record.numeroOrden}  •  CÓDIGO ${record.codigoRastreo}"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 10)
        }

        val contenidoQr = buildString {
            append("ORDEN:${record.numeroOrden}|")
            append("COD:${record.codigoRastreo}|")
            append("RUTA:${record.origen}-${record.destino}|")
            append("REM:${record.remitenteNombre} (${record.remitenteDoc})|")
            append("DEST:${record.destinatarioNombre} (${record.destinatarioDoc})|")
            append("PAGO:${record.metodoPago}|")
            append("TOTAL:S/${String.format(Locale.getDefault(), "%.2f", record.total)}|")
            append("ESTADO:${record.estado.etiqueta}")
        }

        val ivQr = ImageView(this).apply {
            val size = (170 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
            setImageBitmap(generarMatrixQrBitmap(contenidoQr, size))
        }

        val bultosResumen = record.bultos.joinToString("\n") {
            "• ${it.cantidad}x ${it.tipoProducto.etiqueta} (${it.descripcion}): S/ ${
                String.format(Locale.getDefault(), "%.2f", it.subtotal)
            }"
        }

        val detalleEfectivo = if (record.metodoPago == "EFECTIVO" && montoRecibido > 0.0) {
            "\nRecibido: S/ ${String.format(Locale.getDefault(), "%.2f", montoRecibido)}  |  Vuelto: S/ ${
                String.format(Locale.getDefault(), "%.2f", vuelto)
            }"
        } else {
            ""
        }

        val tvDetalle = TextView(this).apply {
            text = """
                ----------------------------------------
                RUTA: ${record.origen}  →  ${record.destino}
                Emisión: ${record.fechaEmision}
                Traslado: ${record.fechaTraslado}
                Estado: ${record.estado.etiqueta}
                Entrega: ${record.tipoEntrega}
                Pago: ${record.metodoPago}$detalleEfectivo
                ----------------------------------------
                REMITENTE: ${record.remitenteNombre}
                Doc: ${record.remitenteDoc}${if (record.remitenteTelefono.isNotBlank()) "  |  Tel: ${record.remitenteTelefono}" else ""}

                DESTINATARIO: ${record.destinatarioNombre}
                Doc: ${record.destinatarioDoc}${if (record.destinatarioTelefono.isNotBlank()) "  |  Tel: ${record.destinatarioTelefono}" else ""}
                ----------------------------------------
                BULTOS:
                $bultosResumen
                ----------------------------------------
                TOTAL: S/ ${String.format(Locale.getDefault(), "%.2f", record.total)}
            """.trimIndent()
            textSize = 12f
            setTextColor(Color.parseColor("#1F2937"))
            setPadding(0, 12, 0, 10)
        }

        layout.addView(tvCabecera)
        layout.addView(tvIdentificador)
        layout.addView(ivQr)
        layout.addView(tvDetalle)

        val filaAcciones = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 14, 0, 6)
        }

        val tvEstadoExport = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#047857"))
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 0)
        }

        vistaBoletaActual = layout
        tvEstadoExportActual = tvEstadoExport

        val btnImprimir = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = "Imprimir"
            textSize = 12f
            setOnClickListener { imprimirBoleta(layout, record.numeroOrden) }
        }

        val btnPdf = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
            }
            text = "PDF"
            textSize = 12f
            setOnClickListener {
                crearArchivoPdfLauncher.launch("Boleta_Encomienda_${record.numeroOrden}.pdf")
            }
        }

        val btnJpg = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
            }
            text = "JPG"
            textSize = 12f
            setOnClickListener {
                crearArchivoJpgLauncher.launch("Boleta_Encomienda_${record.numeroOrden}.jpg")
            }
        }

        filaAcciones.addView(btnImprimir)
        filaAcciones.addView(btnPdf)
        filaAcciones.addView(btnJpg)
        layout.addView(filaAcciones)
        layout.addView(tvEstadoExport)

        scroll.addView(layout)

        AlertDialog.Builder(this)
            .setView(scroll)
            .setCancelable(false)
            .setPositiveButton("Ir al Inicio") { _, _ ->
                startActivity(Intent(this, HomeActivity::class.java))
                finishAffinity()
            }
            .show()
    }

    private fun renderizarVistaComoBitmap(vista: View): Bitmap {
        val w = if (vista.width > 0) vista.width else (600 * resources.displayMetrics.density).toInt()
        val h = if (vista.height > 0) vista.height else (820 * resources.displayMetrics.density).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        vista.draw(canvas)
        return bmp
    }

    private fun escribirEnUri(uri: Uri, escribir: (OutputStream) -> Unit): Boolean {
        return try {
            contentResolver.openOutputStream(uri)?.use(escribir) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun imprimirBoleta(vista: View, numeroOrden: String) {
        val bmp = renderizarVistaComoBitmap(vista)
        val printHelper = PrintHelper(this).apply {
            scaleMode = PrintHelper.SCALE_MODE_FIT
        }
        printHelper.printBitmap("Boleta_Encomienda_$numeroOrden", bmp)
    }

    private fun generarMatrixQrBitmap(texto: String, sizePx: Int): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 2
        )
        val bitMatrix = QRCodeWriter().encode(
            texto,
            BarcodeFormat.QR_CODE,
            sizePx,
            sizePx,
            hints
        )
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }
}