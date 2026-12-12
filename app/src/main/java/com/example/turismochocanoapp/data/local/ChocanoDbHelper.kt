package com.example.turismochocanoapp.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ReporteOperacionesResumen(
    val fechaInicio: String,
    val fechaFin: String,
    val origen: String,
    val destino: String,
    val cantidadBoletos: Int,
    val totalBoletos: Double,
    val cantidadEncomiendas: Int,
    val totalEncomiendas: Double,
    val boletos: List<TicketRecord>,
    val encomiendas: List<EncomiendaRecord>
) {
    val totalGeneral: Double
        get() = totalBoletos + totalEncomiendas
}

class ChocanoDbHelper(private val appContext: Context) :
    SQLiteOpenHelper(appContext.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE viajes (
                id TEXT PRIMARY KEY,
                origen TEXT NOT NULL,
                destino TEXT NOT NULL,
                servicio TEXT NOT NULL,
                terminal TEXT NOT NULL,
                hora_salida TEXT NOT NULL,
                precio_piso1 REAL NOT NULL,
                precio_piso2 REAL NOT NULL,
                total_asientos INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE asientos_ocupados (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                viaje_id TEXT NOT NULL,
                fecha_viaje TEXT NOT NULL,
                asiento INTEGER NOT NULL,
                tipo_operacion TEXT NOT NULL,
                UNIQUE(viaje_id, fecha_viaje, asiento)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE boletos (
                id TEXT PRIMARY KEY,
                viaje_id TEXT NOT NULL,
                origen TEXT NOT NULL,
                destino TEXT NOT NULL,
                fecha_viaje TEXT NOT NULL,
                hora_salida TEXT NOT NULL,
                asiento INTEGER NOT NULL,
                piso INTEGER NOT NULL,
                precio REAL NOT NULL,
                tipo_operacion TEXT NOT NULL,
                dni_pasajero TEXT NOT NULL,
                nombre_pasajero TEXT NOT NULL,
                telefono_pasajero TEXT NOT NULL,
                fecha_registro TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                fecha_actualizacion TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        crearTablasEncomiendas(db)
        crearTablaPagos(db)
        crearTablaClientes(db)
        crearTablaCierresCaja(db)
        insertarViajesIniciales(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        when {
            oldVersion < 2 -> {
                crearTablasEncomiendas(db)
                asegurarColumnasSync(db)
                crearTablaPagos(db)
                crearTablaClientes(db)
                crearTablaCierresCaja(db)
            }
            oldVersion < 3 -> {
                asegurarColumnasSync(db)
                crearTablaPagos(db)
                crearTablaClientes(db)
                crearTablaCierresCaja(db)
            }
            oldVersion < 4 -> {
                asegurarColumnasSync(db)
                crearTablaPagos(db)
                crearTablaClientes(db)
                crearTablaCierresCaja(db)
            }
            oldVersion < 5 -> {
                asegurarColumnasSync(db)
                crearTablaPagos(db)
                crearTablaClientes(db)
                crearTablaCierresCaja(db)
            }
            oldVersion < 6 -> {
                asegurarColumnasSync(db)
                crearTablaPagos(db)
                crearTablaClientes(db)
                crearTablaCierresCaja(db)
            }
            else -> {
                db.execSQL("DROP TABLE IF EXISTS cierres_caja")
                db.execSQL("DROP TABLE IF EXISTS clientes")
                db.execSQL("DROP TABLE IF EXISTS pagos")
                db.execSQL("DROP TABLE IF EXISTS encomienda_bultos")
                db.execSQL("DROP TABLE IF EXISTS encomiendas")
                db.execSQL("DROP TABLE IF EXISTS boletos")
                db.execSQL("DROP TABLE IF EXISTS asientos_ocupados")
                db.execSQL("DROP TABLE IF EXISTS viajes")
                onCreate(db)
            }
        }
    }

    private fun asegurarColumnasSync(db: SQLiteDatabase) {
        if (!existeColumna(db, "encomiendas", "sincronizado")) {
            db.execSQL("ALTER TABLE encomiendas ADD COLUMN sincronizado INTEGER NOT NULL DEFAULT 1")
        }
        if (!existeColumna(db, "encomiendas", "fecha_actualizacion")) {
            db.execSQL("ALTER TABLE encomiendas ADD COLUMN fecha_actualizacion TEXT NOT NULL DEFAULT ''")
        }
        if (!existeColumna(db, "encomiendas", "estado_pago")) {
            db.execSQL("ALTER TABLE encomiendas ADD COLUMN estado_pago TEXT NOT NULL DEFAULT 'PAGADO'")
        }
        if (!existeColumna(db, "encomiendas", "momento_cobro")) {
            db.execSQL("ALTER TABLE encomiendas ADD COLUMN momento_cobro TEXT NOT NULL DEFAULT 'ORIGEN'")
        }
        if (!existeColumna(db, "boletos", "sincronizado")) {
            db.execSQL("ALTER TABLE boletos ADD COLUMN sincronizado INTEGER NOT NULL DEFAULT 1")
        }
        if (!existeColumna(db, "boletos", "fecha_actualizacion")) {
            db.execSQL("ALTER TABLE boletos ADD COLUMN fecha_actualizacion TEXT NOT NULL DEFAULT ''")
        }
    }

    private fun existeColumna(db: SQLiteDatabase, tabla: String, columna: String): Boolean {
        db.rawQuery("PRAGMA table_info($tabla)", null).use { cursor ->
            val idxNombre = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (idxNombre >= 0 && cursor.getString(idxNombre).equals(columna, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    private fun crearTablasEncomiendas(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS encomiendas (
                id TEXT PRIMARY KEY,
                numero_orden TEXT NOT NULL UNIQUE,
                codigo_rastreo TEXT NOT NULL UNIQUE,
                origen TEXT NOT NULL,
                destino TEXT NOT NULL,
                fecha_emision TEXT NOT NULL,
                fecha_traslado TEXT NOT NULL,
                remitente_nombre TEXT NOT NULL,
                remitente_doc TEXT NOT NULL,
                remitente_telefono TEXT NOT NULL,
                destinatario_nombre TEXT NOT NULL,
                destinatario_doc TEXT NOT NULL,
                destinatario_telefono TEXT NOT NULL,
                tipo_entrega TEXT NOT NULL,
                serie_doc TEXT NOT NULL,
                numero_doc TEXT NOT NULL,
                metodo_pago TEXT NOT NULL,
                estado TEXT NOT NULL,
                total REAL NOT NULL,
                estado_pago TEXT NOT NULL DEFAULT 'PAGADO',
                momento_cobro TEXT NOT NULL DEFAULT 'ORIGEN',
                sincronizado INTEGER NOT NULL DEFAULT 0,
                fecha_actualizacion TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS encomienda_bultos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                encomienda_id TEXT NOT NULL,
                tipo_producto TEXT NOT NULL,
                cantidad INTEGER NOT NULL,
                largo_cm REAL NOT NULL,
                ancho_cm REAL NOT NULL,
                alto_cm REAL NOT NULL,
                peso_kg REAL NOT NULL,
                descripcion TEXT NOT NULL,
                subtotal REAL NOT NULL,
                FOREIGN KEY(encomienda_id) REFERENCES encomiendas(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }

    private fun crearTablaPagos(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS pagos (
                id TEXT PRIMARY KEY,
                referencia_id TEXT NOT NULL,
                tipo_operacion TEXT NOT NULL,
                metodo_pago TEXT NOT NULL,
                momento_cobro TEXT NOT NULL,
                estado_pago TEXT NOT NULL,
                monto_total REAL NOT NULL,
                monto_recibido REAL NOT NULL,
                vuelto REAL NOT NULL,
                codigo_operacion TEXT NOT NULL,
                fecha_registro TEXT NOT NULL,
                sincronizado INTEGER NOT NULL DEFAULT 0,
                fecha_actualizacion TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    private fun crearTablaClientes(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS clientes (
                documento TEXT PRIMARY KEY,
                tipo_documento TEXT NOT NULL,
                nombre TEXT NOT NULL,
                telefono TEXT NOT NULL DEFAULT '',
                origen_dato TEXT NOT NULL DEFAULT 'CACHE',
                sincronizado INTEGER NOT NULL DEFAULT 0,
                fecha_actualizacion TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    private fun crearTablaCierresCaja(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cierres_caja (
                id TEXT PRIMARY KEY,
                fecha_operacion TEXT NOT NULL,
                fecha_cierre TEXT NOT NULL,
                usuario_nombre TEXT NOT NULL,
                total_efectivo REAL NOT NULL DEFAULT 0.0,
                total_yape REAL NOT NULL DEFAULT 0.0,
                total_tarjeta REAL NOT NULL DEFAULT 0.0,
                total_transferencia REAL NOT NULL DEFAULT 0.0,
                total_general REAL NOT NULL DEFAULT 0.0,
                efectivo_contado REAL NOT NULL DEFAULT 0.0,
                diferencia_efectivo REAL NOT NULL DEFAULT 0.0,
                observaciones TEXT NOT NULL DEFAULT '',
                sincronizado INTEGER NOT NULL DEFAULT 0,
                fecha_actualizacion TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    private fun insertarViajesIniciales(db: SQLiteDatabase) {
        val rutasBase = listOf(
            TripSchedule("TC-01", "TERMINAL LIMA", "TOCACHE", "BUS CAMA", "LIMA", "5:30 PM", 100.0, 90.0),
            TripSchedule("TC-02", "TERMINAL LIMA", "UCHIZA", "BUS CAMA", "LIMA", "6:00 PM", 100.0, 90.0),
            TripSchedule("TC-03", "TERMINAL LIMA", "TINGO MARIA", "BUS CAMA", "LIMA", "7:30 PM", 90.0, 80.0),
            TripSchedule("TC-04", "TERMINAL LIMA", "PUCALLPA", "BUS CAMA VIP", "LIMA", "4:30 PM", 120.0, 100.0),
            TripSchedule("TC-05", "TERMINAL LIMA", "HUANUCO", "BUS CAMA", "LIMA", "8:30 PM", 85.0, 75.0),
            TripSchedule("TC-06", "TOCACHE", "TERMINAL LIMA", "BUS CAMA", "TOCACHE", "5:00 PM", 100.0, 90.0),
            TripSchedule("TC-07", "UCHIZA", "TERMINAL LIMA", "BUS CAMA", "UCHIZA", "5:30 PM", 100.0, 90.0),
            TripSchedule("TC-08", "TINGO MARIA", "TERMINAL LIMA", "BUS CAMA", "TINGO MARIA", "7:00 PM", 90.0, 80.0),
            TripSchedule("TC-09", "PUCALLPA", "TERMINAL LIMA", "BUS CAMA VIP", "PUCALLPA", "4:00 PM", 120.0, 100.0)
        )

        rutasBase.forEach { viaje ->
            val values = ContentValues().apply {
                put("id", viaje.id)
                put("origen", viaje.origen)
                put("destino", viaje.destino)
                put("servicio", viaje.servicio)
                put("terminal", viaje.terminal)
                put("hora_salida", viaje.horaSalida)
                put("precio_piso1", viaje.precioPiso1)
                put("precio_piso2", viaje.precioPiso2)
                put("total_asientos", viaje.totalAsientos)
            }
            db.insert("viajes", null, values)
        }
    }

    fun buscarViajes(origen: String, destino: String): List<TripSchedule> {
        val lista = mutableListOf<TripSchedule>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM viajes WHERE origen = ? AND destino = ?",
            arrayOf(origen, destino)
        )
        cursor.use {
            while (it.moveToNext()) {
                lista.add(
                    TripSchedule(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        origen = it.getString(it.getColumnIndexOrThrow("origen")),
                        destino = it.getString(it.getColumnIndexOrThrow("destino")),
                        servicio = it.getString(it.getColumnIndexOrThrow("servicio")),
                        terminal = it.getString(it.getColumnIndexOrThrow("terminal")),
                        horaSalida = it.getString(it.getColumnIndexOrThrow("hora_salida")),
                        precioPiso1 = it.getDouble(it.getColumnIndexOrThrow("precio_piso1")),
                        precioPiso2 = it.getDouble(it.getColumnIndexOrThrow("precio_piso2")),
                        totalAsientos = it.getInt(it.getColumnIndexOrThrow("total_asientos"))
                    )
                )
            }
        }
        return lista
    }

    fun obtenerAsientosOcupados(viajeId: String, fechaViaje: String): Set<Int> {
        val ocupados = mutableSetOf<Int>()
        val db = readableDatabase
        val viajeLimpio = viajeId.trim()
        val fechaLimpia = normalizarFechaIso(fechaViaje)

        db.rawQuery(
            "SELECT asiento FROM asientos_ocupados WHERE viaje_id = ? AND fecha_viaje = ?",
            arrayOf(viajeLimpio, fechaLimpia)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                ocupados.add(cursor.getInt(0))
            }
        }

        db.rawQuery(
            "SELECT asiento FROM boletos WHERE viaje_id = ? AND fecha_viaje = ?",
            arrayOf(viajeLimpio, fechaLimpia)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                ocupados.add(cursor.getInt(0))
            }
        }

        return ocupados
    }

    fun contarAsientosLibres(viajeId: String, fechaViaje: String, totalAsientos: Int = 60): Int {
        val ocupados = obtenerAsientosOcupados(viajeId, fechaViaje).size
        return (totalAsientos - ocupados).coerceAtLeast(0)
    }

    fun registrarOperacionAsientos(
        viaje: TripSchedule,
        fechaViaje: String,
        asientosSeleccionados: List<BusSeat>,
        tipoOperacion: String,
        dni: String,
        nombre: String,
        telefono: String,
        metodoPago: MetodoPagoMulticanal = MetodoPagoMulticanal.EFECTIVO,
        montoRecibido: Double? = null,
        vuelto: Double = 0.0,
        codigoOperacion: String = ""
    ): Boolean {
        val fechaViajeIso = normalizarFechaIso(fechaViaje)
        if (asientosSeleccionados.isEmpty() || fechaViajeIso.isBlank()) return false

        val db = writableDatabase
        val fechaRegistroHoy = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val timestampActual = ahoraIso()
        val boletosCreados = mutableListOf<TicketRecord>()

        db.beginTransaction()
        try {
            val ocupadosActuales = obtenerAsientosOcupados(viaje.id, fechaViajeIso)
            if (asientosSeleccionados.any { ocupadosActuales.contains(it.numero) }) {
                return false
            }

            asientosSeleccionados.forEach { seat ->
                val ocupadoValues = ContentValues().apply {
                    put("viaje_id", viaje.id.trim())
                    put("fecha_viaje", fechaViajeIso)
                    put("asiento", seat.numero)
                    put("tipo_operacion", tipoOperacion)
                }
                val rowOcupado = db.insertWithOnConflict(
                    "asientos_ocupados",
                    null,
                    ocupadoValues,
                    SQLiteDatabase.CONFLICT_IGNORE
                )
                if (rowOcupado == -1L) {
                    throw IllegalStateException("Asiento ${seat.numero} ya ocupado")
                }

                val boletoId = "TC-${UUID.randomUUID().toString().take(8).uppercase(Locale.getDefault())}"
                val boletoValues = ContentValues().apply {
                    put("id", boletoId)
                    put("viaje_id", viaje.id.trim())
                    put("origen", viaje.origen)
                    put("destino", viaje.destino)
                    put("fecha_viaje", fechaViajeIso)
                    put("hora_salida", viaje.horaSalida)
                    put("asiento", seat.numero)
                    put("piso", seat.piso)
                    put("precio", seat.precio)
                    put("tipo_operacion", tipoOperacion)
                    put("dni_pasajero", dni)
                    put("nombre_pasajero", nombre.uppercase(Locale.getDefault()))
                    put("telefono_pasajero", telefono)
                    put("fecha_registro", fechaRegistroHoy)
                    put("sincronizado", 0)
                    put("fecha_actualizacion", timestampActual)
                }
                db.insertOrThrow("boletos", null, boletoValues)

                boletosCreados.add(
                    TicketRecord(
                        id = boletoId,
                        viajeId = viaje.id.trim(),
                        origen = viaje.origen,
                        destino = viaje.destino,
                        fechaViaje = fechaViajeIso,
                        horaSalida = viaje.horaSalida,
                        asiento = seat.numero,
                        piso = seat.piso,
                        precio = seat.precio,
                        tipoOperacion = tipoOperacion,
                        dniPasajero = dni,
                        nombrePasajero = nombre.uppercase(Locale.getDefault()),
                        telefonoPasajero = telefono,
                        fechaRegistro = fechaRegistroHoy
                    )
                )
            }

            db.setTransactionSuccessful()
        } catch (_: Exception) {
            return false
        } finally {
            db.endTransaction()
        }

        if (tipoOperacion.equals("VENTA", ignoreCase = true) && boletosCreados.isNotEmpty()) {
            val totalBoletos = boletosCreados.sumOf { it.precio }
            val recibidoFinal = montoRecibido ?: totalBoletos
            val vueltoFinal = if (metodoPago == MetodoPagoMulticanal.EFECTIVO) {
                (recibidoFinal - totalBoletos).coerceAtLeast(0.0)
            } else {
                0.0
            }
            registrarPago(
                referenciaId = boletosCreados.first().id,
                tipoOperacion = "BOLETO",
                metodoPago = metodoPago,
                momentoCobro = MomentoCobro.ORIGEN,
                estadoPago = EstadoPago.PAGADO,
                montoTotal = totalBoletos,
                montoRecibido = recibidoFinal,
                vuelto = vueltoFinal,
                codigoOperacion = codigoOperacion
            )
        }

        if (dni.isNotBlank() && nombre.isNotBlank()) {
            guardarClienteCache(
                documento = dni,
                nombre = nombre,
                telefono = telefono,
                origenDato = "HISTORIAL"
            )
        }

        boletosCreados.forEach { ticket ->
            sincronizarBoletoFirestore(ticket, timestampActual)
        }
        return true
    }

    fun obtenerBoletosVendidosHoy(fechaIso: String? = null): List<TicketRecord> {
        val fecha = fechaIso?.let { normalizarFechaIso(it) }
            ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val lista = mutableListOf<TicketRecord>()
        readableDatabase.rawQuery(
            """
            SELECT * FROM boletos
            WHERE fecha_registro = ?
            ORDER BY rowid DESC
            """.trimIndent(),
            arrayOf(fecha)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lista.add(mapearBoleto(cursor))
            }
        }
        return lista
    }

    fun consultarReporteVentasYEncomiendas(
        fechaInicio: String,
        fechaFin: String,
        origenFiltro: String = "TODOS",
        destinoFiltro: String = "TODOS"
    ): ReporteOperacionesResumen {
        val inicio = normalizarFechaIso(fechaInicio)
        val fin = normalizarFechaIso(fechaFin)
        val origenNorm = origenFiltro.trim().uppercase(Locale.getDefault())
        val destinoNorm = destinoFiltro.trim().uppercase(Locale.getDefault())

        val db = readableDatabase
        val boletosFiltrados = mutableListOf<TicketRecord>()

        db.rawQuery(
            """
            SELECT * FROM boletos
            ORDER BY fecha_viaje DESC, rowid DESC
            """.trimIndent(),
            emptyArray()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val ticket = mapearBoleto(cursor)
                val fechaViajeTicket = normalizarFechaIso(ticket.fechaViaje)
                val okFecha = fechaViajeTicket >= inicio && fechaViajeTicket <= fin
                val okOrigen = origenNorm == "TODOS" || ticket.origen.trim().equals(origenNorm, ignoreCase = true)
                val okDestino = destinoNorm == "TODOS" || ticket.destino.trim().equals(destinoNorm, ignoreCase = true)
                if (okFecha && okOrigen && okDestino) {
                    boletosFiltrados.add(ticket)
                }
            }
        }

        val encomiendasFiltradas = mutableListOf<EncomiendaRecord>()
        db.rawQuery(
            """
            SELECT * FROM encomiendas
            ORDER BY fecha_emision DESC
            """.trimIndent(),
            emptyArray()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(cursor.getColumnIndexOrThrow("id"))
                val enc = mapearEncomienda(cursor, obtenerBultosEncomienda(db, id))
                val fechaRefEnc = if (enc.fechaTraslado.isNotBlank()) {
                    normalizarFechaIso(enc.fechaTraslado)
                } else {
                    normalizarFechaIso(enc.fechaEmision.take(10))
                }
                val okFecha = fechaRefEnc >= inicio && fechaRefEnc <= fin
                val okOrigen = origenNorm == "TODOS" || enc.origen.trim().equals(origenNorm, ignoreCase = true)
                val okDestino = destinoNorm == "TODOS" || enc.destino.trim().equals(destinoNorm, ignoreCase = true)
                if (okFecha && okOrigen && okDestino) {
                    encomiendasFiltradas.add(enc)
                }
            }
        }

        return ReporteOperacionesResumen(
            fechaInicio = inicio,
            fechaFin = fin,
            origen = origenNorm,
            destino = destinoNorm,
            cantidadBoletos = boletosFiltrados.size,
            totalBoletos = boletosFiltrados.sumOf { it.precio },
            cantidadEncomiendas = encomiendasFiltradas.size,
            totalEncomiendas = encomiendasFiltradas.sumOf { it.total },
            boletos = boletosFiltrados,
            encomiendas = encomiendasFiltradas
        )
    }

    private fun normalizarFechaIso(fecha: String): String {
        val limpia = fecha.trim().take(10)
        if (limpia.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
            return limpia
        }
        if (limpia.matches(Regex("^\\d{2}/\\d{2}/\\d{4}$"))) {
            val partes = limpia.split("/")
            return "${partes[2]}-${partes[1]}-${partes[0]}"
        }
        return limpia
    }

    fun registrarEncomienda(
        origen: String,
        destino: String,
        fechaTraslado: String,
        remitenteNombre: String,
        remitenteDoc: String,
        remitenteTelefono: String,
        destinatarioNombre: String,
        destinatarioDoc: String,
        destinatarioTelefono: String,
        tipoEntrega: String,
        serieDoc: String,
        numeroDoc: String,
        metodoPago: String,
        bultos: List<EncomiendaBulto>,
        momentoCobro: MomentoCobro = MomentoCobro.ORIGEN,
        estadoPago: EstadoPago = EstadoPago.PAGADO
    ): EncomiendaRecord? {
        val origenNorm = ChocanoRules.normalizarCiudadEncomienda(origen)
        val destinoNorm = ChocanoRules.normalizarCiudadEncomienda(destino)
        if (!ChocanoRules.esRutaEncomiendaValida(origenNorm, destinoNorm) || bultos.isEmpty()) {
            return null
        }

        val db = writableDatabase
        val ahora = Date()
        val fechaEmision = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(ahora)
        val fechaTrasladoIso = normalizarFechaIso(fechaTraslado)
        val timestampActual = ahoraIso()
        val encomiendaId = "ENC-${UUID.randomUUID().toString().take(8).uppercase(Locale.getDefault())}"
        val numeroOrden = generarNumeroOrdenUnico(db)
        val codigoRastreo = generarCodigoRastreoUnico(db)
        val totalCalculado = bultos.sumOf { it.subtotal }

        val record = EncomiendaRecord(
            id = encomiendaId,
            numeroOrden = numeroOrden,
            codigoRastreo = codigoRastreo,
            origen = origenNorm,
            destino = destinoNorm,
            fechaEmision = fechaEmision,
            fechaTraslado = fechaTrasladoIso,
            remitenteNombre = remitenteNombre.trim().uppercase(Locale.getDefault()),
            remitenteDoc = remitenteDoc.trim(),
            remitenteTelefono = remitenteTelefono.trim(),
            destinatarioNombre = destinatarioNombre.trim().uppercase(Locale.getDefault()),
            destinatarioDoc = destinatarioDoc.trim(),
            destinatarioTelefono = destinatarioTelefono.trim(),
            tipoEntrega = tipoEntrega.trim().uppercase(Locale.getDefault()),
            serieDoc = serieDoc.trim().uppercase(Locale.getDefault()),
            numeroDoc = numeroDoc.trim(),
            metodoPago = metodoPago.trim().uppercase(Locale.getDefault()),
            estado = EncomiendaEstado.REGISTRADA,
            total = totalCalculado,
            bultos = bultos.map { it.copy(encomiendaId = encomiendaId) }
        )

        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("id", record.id)
                put("numero_orden", record.numeroOrden)
                put("codigo_rastreo", record.codigoRastreo)
                put("origen", record.origen)
                put("destino", record.destino)
                put("fecha_emision", record.fechaEmision)
                put("fecha_traslado", record.fechaTraslado)
                put("remitente_nombre", record.remitenteNombre)
                put("remitente_doc", record.remitenteDoc)
                put("remitente_telefono", record.remitenteTelefono)
                put("destinatario_nombre", record.destinatarioNombre)
                put("destinatario_doc", record.destinatarioDoc)
                put("destinatario_telefono", record.destinatarioTelefono)
                put("tipo_entrega", record.tipoEntrega)
                put("serie_doc", record.serieDoc)
                put("numero_doc", record.numeroDoc)
                put("metodo_pago", record.metodoPago)
                put("estado", record.estado.etiqueta)
                put("total", record.total)
                put("estado_pago", estadoPago.etiqueta)
                put("momento_cobro", momentoCobro.etiqueta)
                put("sincronizado", 0)
                put("fecha_actualizacion", timestampActual)
            }
            db.insertOrThrow("encomiendas", null, values)

            record.bultos.forEach { bulto ->
                val bultoValues = ContentValues().apply {
                    put("encomienda_id", record.id)
                    put("tipo_producto", bulto.tipoProducto.name)
                    put("cantidad", bulto.cantidad)
                    put("largo_cm", bulto.largoCm)
                    put("ancho_cm", bulto.anchoCm)
                    put("alto_cm", bulto.altoCm)
                    put("peso_kg", bulto.pesoKg)
                    put("descripcion", bulto.descripcion)
                    put("subtotal", bulto.subtotal)
                }
                db.insertOrThrow("encomienda_bultos", null, bultoValues)
            }

            db.setTransactionSuccessful()
        } catch (_: Exception) {
            return null
        } finally {
            db.endTransaction()
        }

        if (record.remitenteDoc.isNotBlank() && record.remitenteNombre.isNotBlank()) {
            guardarClienteCache(
                documento = record.remitenteDoc,
                nombre = record.remitenteNombre,
                telefono = record.remitenteTelefono,
                origenDato = "HISTORIAL"
            )
        }
        if (record.destinatarioDoc.isNotBlank() && record.destinatarioNombre.isNotBlank()) {
            guardarClienteCache(
                documento = record.destinatarioDoc,
                nombre = record.destinatarioNombre,
                telefono = record.destinatarioTelefono,
                origenDato = "HISTORIAL"
            )
        }

        sincronizarEncomiendaFirestore(record, timestampActual, estadoPago, momentoCobro)
        return record
    }

    fun buscarClientePorDocumento(documento: String): ClienteRecord? {
        val docLimpio = documento.trim()
        if (docLimpio.length != 8 && docLimpio.length != 11) return null

        val db = readableDatabase

        db.rawQuery(
            "SELECT documento, tipo_documento, nombre, telefono, origen_dato FROM clientes WHERE documento = ? LIMIT 1",
            arrayOf(docLimpio)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val tel = cursor.getString(3).orEmpty()
                val nombre = cursor.getString(2).orEmpty()
                if (tel.isNotBlank()) {
                    return ClienteRecord(
                        documento = cursor.getString(0),
                        tipoDocumento = cursor.getString(1),
                        nombre = nombre,
                        telefono = tel,
                        origenDato = cursor.getString(4).orEmpty().ifBlank { "CACHE" }
                    )
                }
                val telHistorial = buscarTelefonoEnHistorial(db, docLimpio)
                return ClienteRecord(
                    documento = cursor.getString(0),
                    tipoDocumento = cursor.getString(1),
                    nombre = nombre,
                    telefono = telHistorial,
                    origenDato = cursor.getString(4).orEmpty().ifBlank { "CACHE" }
                )
            }
        }

        db.rawQuery(
            """
            SELECT nombre_pasajero, telefono_pasajero
            FROM boletos
            WHERE dni_pasajero = ? AND TRIM(nombre_pasajero) != ''
            ORDER BY rowid DESC LIMIT 1
            """.trimIndent(),
            arrayOf(docLimpio)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return ClienteRecord(
                    documento = docLimpio,
                    tipoDocumento = if (docLimpio.length == 11) "RUC" else "DNI",
                    nombre = cursor.getString(0).trim().uppercase(Locale.getDefault()),
                    telefono = cursor.getString(1).orEmpty().trim(),
                    origenDato = "HISTORIAL"
                )
            }
        }

        db.rawQuery(
            """
            SELECT remitente_nombre, remitente_telefono
            FROM encomiendas
            WHERE remitente_doc = ? AND TRIM(remitente_nombre) != ''
            ORDER BY rowid DESC LIMIT 1
            """.trimIndent(),
            arrayOf(docLimpio)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return ClienteRecord(
                    documento = docLimpio,
                    tipoDocumento = if (docLimpio.length == 11) "RUC" else "DNI",
                    nombre = cursor.getString(0).trim().uppercase(Locale.getDefault()),
                    telefono = cursor.getString(1).orEmpty().trim(),
                    origenDato = "HISTORIAL"
                )
            }
        }

        db.rawQuery(
            """
            SELECT destinatario_nombre, destinatario_telefono
            FROM encomiendas
            WHERE destinatario_doc = ? AND TRIM(destinatario_nombre) != ''
            ORDER BY rowid DESC LIMIT 1
            """.trimIndent(),
            arrayOf(docLimpio)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return ClienteRecord(
                    documento = docLimpio,
                    tipoDocumento = if (docLimpio.length == 11) "RUC" else "DNI",
                    nombre = cursor.getString(0).trim().uppercase(Locale.getDefault()),
                    telefono = cursor.getString(1).orEmpty().trim(),
                    origenDato = "HISTORIAL"
                )
            }
        }

        return null
    }

    private fun buscarTelefonoEnHistorial(db: SQLiteDatabase, doc: String): String {
        db.rawQuery(
            "SELECT telefono_pasajero FROM boletos WHERE dni_pasajero = ? AND TRIM(telefono_pasajero) != '' ORDER BY rowid DESC LIMIT 1",
            arrayOf(doc)
        ).use { if (it.moveToFirst()) return it.getString(0).trim() }

        db.rawQuery(
            "SELECT remitente_telefono FROM encomiendas WHERE remitente_doc = ? AND TRIM(remitente_telefono) != '' ORDER BY rowid DESC LIMIT 1",
            arrayOf(doc)
        ).use { if (it.moveToFirst()) return it.getString(0).trim() }

        db.rawQuery(
            "SELECT destinatario_telefono FROM encomiendas WHERE destinatario_doc = ? AND TRIM(destinatario_telefono) != '' ORDER BY rowid DESC LIMIT 1",
            arrayOf(doc)
        ).use { if (it.moveToFirst()) return it.getString(0).trim() }

        return ""
    }

    fun guardarClienteCache(
        documento: String,
        nombre: String,
        telefono: String = "",
        origenDato: String = "CACHE"
    ): ClienteRecord? {
        val docLimpio = documento.trim()
        val nombreLimpio = nombre.trim().uppercase(Locale.getDefault())
        if ((docLimpio.length != 8 && docLimpio.length != 11) || nombreLimpio.isBlank()) {
            return null
        }

        val tipoDoc = if (docLimpio.length == 11) "RUC" else "DNI"
        val db = writableDatabase
        val timestampActual = ahoraIso()

        var telFinal = telefono.trim()
        if (telFinal.isBlank()) {
            db.rawQuery("SELECT telefono FROM clientes WHERE documento = ? LIMIT 1", arrayOf(docLimpio)).use {
                if (it.moveToFirst()) telFinal = it.getString(0).orEmpty().trim()
            }
        }

        val cliente = ClienteRecord(
            documento = docLimpio,
            tipoDocumento = tipoDoc,
            nombre = nombreLimpio,
            telefono = telFinal,
            origenDato = origenDato
        )

        val values = ContentValues().apply {
            put("documento", cliente.documento)
            put("tipo_documento", cliente.tipoDocumento)
            put("nombre", cliente.nombre)
            put("telefono", cliente.telefono)
            put("origen_dato", cliente.origenDato)
            put("sincronizado", 0)
            put("fecha_actualizacion", timestampActual)
        }
        db.insertWithOnConflict("clientes", null, values, SQLiteDatabase.CONFLICT_REPLACE)

        sincronizarClienteFirestore(cliente, timestampActual)
        return cliente
    }

    fun registrarPago(
        referenciaId: String,
        tipoOperacion: String,
        metodoPago: MetodoPagoMulticanal,
        momentoCobro: MomentoCobro,
        estadoPago: EstadoPago,
        montoTotal: Double,
        montoRecibido: Double = montoTotal,
        vuelto: Double = 0.0,
        codigoOperacion: String = ""
    ): PagoRecord {
        val db = writableDatabase
        val fechaRegistro = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val timestampActual = ahoraIso()
        val pago = PagoRecord(
            id = "PAG-${UUID.randomUUID().toString().take(8).uppercase(Locale.getDefault())}",
            referenciaId = referenciaId,
            tipoOperacion = tipoOperacion.trim().uppercase(Locale.getDefault()),
            metodoPago = metodoPago,
            momentoCobro = momentoCobro,
            estadoPago = estadoPago,
            montoTotal = montoTotal,
            montoRecibido = montoRecibido,
            vuelto = vuelto.coerceAtLeast(0.0),
            codigoOperacion = codigoOperacion.trim().uppercase(Locale.getDefault()),
            fechaRegistro = fechaRegistro
        )

        val values = ContentValues().apply {
            put("id", pago.id)
            put("referencia_id", pago.referenciaId)
            put("tipo_operacion", pago.tipoOperacion)
            put("metodo_pago", pago.metodoPago.etiqueta)
            put("momento_cobro", pago.momentoCobro.etiqueta)
            put("estado_pago", pago.estadoPago.etiqueta)
            put("monto_total", pago.montoTotal)
            put("monto_recibido", pago.montoRecibido)
            put("vuelto", pago.vuelto)
            put("codigo_operacion", pago.codigoOperacion)
            put("fecha_registro", pago.fechaRegistro)
            put("sincronizado", 0)
            put("fecha_actualizacion", timestampActual)
        }
        db.insertWithOnConflict("pagos", null, values, SQLiteDatabase.CONFLICT_REPLACE)

        if (pago.tipoOperacion == "ENCOMIENDA") {
            val encValues = ContentValues().apply {
                put("metodo_pago", pago.metodoPago.etiqueta)
                put("estado_pago", pago.estadoPago.etiqueta)
                put("momento_cobro", pago.momentoCobro.etiqueta)
                put("sincronizado", 0)
                put("fecha_actualizacion", timestampActual)
            }
            db.update("encomiendas", encValues, "id = ?", arrayOf(pago.referenciaId))
            buscarEncomiendaPorId(pago.referenciaId)?.let { enc ->
                sincronizarEncomiendaFirestore(enc, timestampActual, pago.estadoPago, pago.momentoCobro)
            }
        }

        sincronizarPagoFirestore(pago, timestampActual)
        return pago
    }

    fun obtenerEstadoPagoEncomienda(encomiendaId: String): EstadoPago {
        val db = readableDatabase
        db.rawQuery("SELECT estado_pago FROM encomiendas WHERE id = ? LIMIT 1", arrayOf(encomiendaId)).use {
            if (it.moveToFirst()) {
                return EstadoPago.desdeTexto(it.getString(0))
            }
        }
        return EstadoPago.PAGADO
    }

    fun obtenerMomentoCobroEncomienda(encomiendaId: String): MomentoCobro {
        val db = readableDatabase
        db.rawQuery("SELECT momento_cobro FROM encomiendas WHERE id = ? LIMIT 1", arrayOf(encomiendaId)).use {
            if (it.moveToFirst()) {
                return MomentoCobro.desdeTexto(it.getString(0))
            }
        }
        return MomentoCobro.ORIGEN
    }

    fun obtenerPagosPorReferencia(referenciaId: String): List<PagoRecord> {
        val lista = mutableListOf<PagoRecord>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT * FROM pagos WHERE referencia_id = ? ORDER BY fecha_registro DESC",
            arrayOf(referenciaId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lista.add(mapearPago(cursor))
            }
        }
        return lista
    }

    fun obtenerResumenCajaDia(
        fechaOperacion: String,
        usuarioNombre: String = ""
    ): CierreCajaRecord {
        val db = readableDatabase
        var totalEfectivo = 0.0
        var totalYape = 0.0
        var totalTarjeta = 0.0
        var totalTransferencia = 0.0

        val patronFecha = "${fechaOperacion.trim()}%"
        db.rawQuery(
            """
            SELECT metodo_pago, estado_pago, monto_total
            FROM pagos
            WHERE fecha_registro LIKE ?
            """.trimIndent(),
            arrayOf(patronFecha)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val estado = EstadoPago.desdeTexto(cursor.getString(1))
                if (estado != EstadoPago.PAGADO) continue

                val monto = cursor.getDouble(2)
                val metodoNormalizado = cursor.getString(0).orEmpty().trim().uppercase(Locale.getDefault())
                when {
                    metodoNormalizado.contains("YAPE") ||
                            metodoNormalizado.contains("BILLETERA") ||
                            metodoNormalizado.contains("PLIN") -> {
                        totalYape += monto
                    }
                    metodoNormalizado.contains("TARJETA") ||
                            metodoNormalizado.contains("NFC") -> {
                        totalTarjeta += monto
                    }
                    metodoNormalizado.contains("TRANSF") -> {
                        totalTransferencia += monto
                    }
                    else -> {
                        totalEfectivo += monto
                    }
                }
            }
        }

        val totalPagosRegistrados = totalEfectivo + totalYape + totalTarjeta + totalTransferencia
        if (totalPagosRegistrados == 0.0) {
            db.rawQuery(
                "SELECT precio FROM boletos WHERE fecha_registro = ?",
                arrayOf(fechaOperacion.trim())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    totalEfectivo += cursor.getDouble(0)
                }
            }

            db.rawQuery(
                "SELECT total FROM encomiendas WHERE fecha_emision LIKE ? AND estado_pago = 'PAGADO'",
                arrayOf(patronFecha)
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    totalEfectivo += cursor.getDouble(0)
                }
            }
        }

        val totalGeneral = totalEfectivo + totalYape + totalTarjeta + totalTransferencia
        val ahora = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        return CierreCajaRecord(
            id = "CIERRE-${UUID.randomUUID().toString().take(8).uppercase(Locale.getDefault())}",
            fechaOperacion = fechaOperacion.trim(),
            fechaCierre = ahora,
            usuarioNombre = usuarioNombre.trim().ifBlank { "VENDEDORA" },
            totalEfectivo = totalEfectivo,
            totalYape = totalYape,
            totalTarjeta = totalTarjeta,
            totalTransferencia = totalTransferencia,
            totalGeneral = totalGeneral,
            efectivoContado = totalEfectivo,
            diferenciaEfectivo = 0.0,
            observaciones = ""
        )
    }

    fun guardarCierreCaja(
        fechaOperacion: String,
        usuarioNombre: String,
        efectivoContado: Double,
        observaciones: String = ""
    ): CierreCajaRecord {
        val base = obtenerResumenCajaDia(fechaOperacion, usuarioNombre)
        val diferencia = efectivoContado - base.totalEfectivo
        val timestampActual = ahoraIso()
        val cierre = base.copy(
            fechaCierre = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()),
            efectivoContado = efectivoContado,
            diferenciaEfectivo = diferencia,
            observaciones = observaciones.trim()
        )

        val values = ContentValues().apply {
            put("id", cierre.id)
            put("fecha_operacion", cierre.fechaOperacion)
            put("fecha_cierre", cierre.fechaCierre)
            put("usuario_nombre", cierre.usuarioNombre)
            put("total_efectivo", cierre.totalEfectivo)
            put("total_yape", cierre.totalYape)
            put("total_tarjeta", cierre.totalTarjeta)
            put("total_transferencia", cierre.totalTransferencia)
            put("total_general", cierre.totalGeneral)
            put("efectivo_contado", cierre.efectivoContado)
            put("diferencia_efectivo", cierre.diferenciaEfectivo)
            put("observaciones", cierre.observaciones)
            put("sincronizado", 0)
            put("fecha_actualizacion", timestampActual)
        }
        writableDatabase.insertWithOnConflict("cierres_caja", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        sincronizarCierreCajaFirestore(cierre, timestampActual)
        return cierre
    }

    fun obtenerCierresCaja(): List<CierreCajaRecord> {
        val lista = mutableListOf<CierreCajaRecord>()
        readableDatabase.rawQuery(
            "SELECT * FROM cierres_caja ORDER BY fecha_cierre DESC",
            emptyArray()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lista.add(
                    CierreCajaRecord(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        fechaOperacion = cursor.getString(cursor.getColumnIndexOrThrow("fecha_operacion")),
                        fechaCierre = cursor.getString(cursor.getColumnIndexOrThrow("fecha_cierre")),
                        usuarioNombre = cursor.getString(cursor.getColumnIndexOrThrow("usuario_nombre")),
                        totalEfectivo = cursor.getDouble(cursor.getColumnIndexOrThrow("total_efectivo")),
                        totalYape = cursor.getDouble(cursor.getColumnIndexOrThrow("total_yape")),
                        totalTarjeta = cursor.getDouble(cursor.getColumnIndexOrThrow("total_tarjeta")),
                        totalTransferencia = cursor.getDouble(cursor.getColumnIndexOrThrow("total_transferencia")),
                        totalGeneral = cursor.getDouble(cursor.getColumnIndexOrThrow("total_general")),
                        efectivoContado = cursor.getDouble(cursor.getColumnIndexOrThrow("efectivo_contado")),
                        diferenciaEfectivo = cursor.getDouble(cursor.getColumnIndexOrThrow("diferencia_efectivo")),
                        observaciones = cursor.getString(cursor.getColumnIndexOrThrow("observaciones")).orEmpty()
                    )
                )
            }
        }
        return lista
    }

    fun buscarEncomiendas(criterio: String): List<EncomiendaRecord> {
        val limpio = criterio.trim()
        val db = readableDatabase
        val cursor = if (limpio.isBlank()) {
            db.rawQuery("SELECT * FROM encomiendas ORDER BY fecha_emision DESC", emptyArray())
        } else {
            val patron = "%$limpio%"
            db.rawQuery(
                """
                SELECT * FROM encomiendas
                WHERE codigo_rastreo LIKE ? COLLATE NOCASE
                   OR numero_orden LIKE ? COLLATE NOCASE
                   OR remitente_doc LIKE ?
                   OR destinatario_doc LIKE ?
                   OR remitente_nombre LIKE ? COLLATE NOCASE
                   OR destinatario_nombre LIKE ? COLLATE NOCASE
                ORDER BY fecha_emision DESC
                """.trimIndent(),
                arrayOf(patron, patron, patron, patron, patron, patron)
            )
        }

        val lista = mutableListOf<EncomiendaRecord>()
        cursor.use {
            while (it.moveToNext()) {
                val id = it.getString(it.getColumnIndexOrThrow("id"))
                lista.add(mapearEncomienda(it, obtenerBultosEncomienda(db, id)))
            }
        }
        return lista
    }

    fun actualizarEstadoEncomienda(encomiendaId: String, nuevoEstado: EncomiendaEstado): Boolean {
        val db = writableDatabase
        val timestampActual = ahoraIso()
        val values = ContentValues().apply {
            put("estado", nuevoEstado.etiqueta)
            put("sincronizado", 0)
            put("fecha_actualizacion", timestampActual)
        }
        val filas = db.update("encomiendas", values, "id = ?", arrayOf(encomiendaId))
        if (filas <= 0) return false

        val actualizada = buscarEncomiendaPorId(encomiendaId)
        if (actualizada != null) {
            sincronizarEncomiendaFirestore(
                record = actualizada,
                fechaActualizacion = timestampActual,
                estadoPago = obtenerEstadoPagoEncomienda(encomiendaId),
                momentoCobro = obtenerMomentoCobroEncomienda(encomiendaId)
            )
        }
        return true
    }

    fun contarPendientesSincronizacion(): Int {
        val db = readableDatabase
        var pendientes = 0
        db.rawQuery("SELECT COUNT(*) FROM encomiendas WHERE sincronizado = 0", null).use {
            if (it.moveToFirst()) pendientes += it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM boletos WHERE sincronizado = 0", null).use {
            if (it.moveToFirst()) pendientes += it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM pagos WHERE sincronizado = 0", null).use {
            if (it.moveToFirst()) pendientes += it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM clientes WHERE sincronizado = 0", null).use {
            if (it.moveToFirst()) pendientes += it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM cierres_caja WHERE sincronizado = 0", null).use {
            if (it.moveToFirst()) pendientes += it.getInt(0)
        }
        return pendientes
    }

    fun sincronizarPendientes() {
        if (!NetworkMonitor.hayConexionInternet(appContext)) return

        val db = readableDatabase
        val encomiendasPendientes = mutableListOf<Triple<EncomiendaRecord, String, Pair<EstadoPago, MomentoCobro>>>()
        db.rawQuery("SELECT * FROM encomiendas WHERE sincronizado = 0", null).use { cursor ->
            val idxActualizacion = cursor.getColumnIndex("fecha_actualizacion")
            val idxEstadoPago = cursor.getColumnIndex("estado_pago")
            val idxMomento = cursor.getColumnIndex("momento_cobro")
            while (cursor.moveToNext()) {
                val id = cursor.getString(cursor.getColumnIndexOrThrow("id"))
                val fechaAct = if (idxActualizacion >= 0) cursor.getString(idxActualizacion).orEmpty() else ""
                val estPago = EstadoPago.desdeTexto(if (idxEstadoPago >= 0) cursor.getString(idxEstadoPago) else "PAGADO")
                val momCobro = MomentoCobro.desdeTexto(if (idxMomento >= 0) cursor.getString(idxMomento) else "ORIGEN")
                encomiendasPendientes.add(
                    Triple(
                        mapearEncomienda(cursor, obtenerBultosEncomienda(db, id)),
                        fechaAct,
                        estPago to momCobro
                    )
                )
            }
        }

        encomiendasPendientes.forEach { (record, fechaAct, estMom) ->
            sincronizarEncomiendaFirestore(record, fechaAct, estMom.first, estMom.second)
        }

        val boletosPendientes = mutableListOf<Pair<TicketRecord, String>>()
        db.rawQuery("SELECT * FROM boletos WHERE sincronizado = 0", null).use { cursor ->
            val idxActualizacion = cursor.getColumnIndex("fecha_actualizacion")
            while (cursor.moveToNext()) {
                val fechaAct = if (idxActualizacion >= 0) cursor.getString(idxActualizacion).orEmpty() else ""
                boletosPendientes.add(mapearBoleto(cursor) to fechaAct)
            }
        }

        boletosPendientes.forEach { (ticket, fechaAct) ->
            sincronizarBoletoFirestore(ticket, fechaAct)
        }

        val pagosPendientes = mutableListOf<Pair<PagoRecord, String>>()
        db.rawQuery("SELECT * FROM pagos WHERE sincronizado = 0", null).use { cursor ->
            val idxActualizacion = cursor.getColumnIndex("fecha_actualizacion")
            while (cursor.moveToNext()) {
                val fechaAct = if (idxActualizacion >= 0) cursor.getString(idxActualizacion).orEmpty() else ""
                pagosPendientes.add(mapearPago(cursor) to fechaAct)
            }
        }

        pagosPendientes.forEach { (pago, fechaAct) ->
            sincronizarPagoFirestore(pago, fechaAct)
        }

        val clientesPendientes = mutableListOf<Pair<ClienteRecord, String>>()
        db.rawQuery("SELECT * FROM clientes WHERE sincronizado = 0", null).use { cursor ->
            val idxActualizacion = cursor.getColumnIndex("fecha_actualizacion")
            while (cursor.moveToNext()) {
                val fechaAct = if (idxActualizacion >= 0) cursor.getString(idxActualizacion).orEmpty() else ""
                clientesPendientes.add(
                    ClienteRecord(
                        documento = cursor.getString(cursor.getColumnIndexOrThrow("documento")),
                        tipoDocumento = cursor.getString(cursor.getColumnIndexOrThrow("tipo_documento")),
                        nombre = cursor.getString(cursor.getColumnIndexOrThrow("nombre")),
                        telefono = cursor.getString(cursor.getColumnIndexOrThrow("telefono")),
                        origenDato = cursor.getString(cursor.getColumnIndexOrThrow("origen_dato"))
                    ) to fechaAct
                )
            }
        }

        clientesPendientes.forEach { (cliente, fechaAct) ->
            sincronizarClienteFirestore(cliente, fechaAct)
        }

        val cierresPendientes = mutableListOf<Pair<CierreCajaRecord, String>>()
        db.rawQuery("SELECT * FROM cierres_caja WHERE sincronizado = 0", null).use { cursor ->
            val idxActualizacion = cursor.getColumnIndex("fecha_actualizacion")
            while (cursor.moveToNext()) {
                val fechaAct = if (idxActualizacion >= 0) cursor.getString(idxActualizacion).orEmpty() else ""
                cierresPendientes.add(
                    CierreCajaRecord(
                        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                        fechaOperacion = cursor.getString(cursor.getColumnIndexOrThrow("fecha_operacion")),
                        fechaCierre = cursor.getString(cursor.getColumnIndexOrThrow("fecha_cierre")),
                        usuarioNombre = cursor.getString(cursor.getColumnIndexOrThrow("usuario_nombre")),
                        totalEfectivo = cursor.getDouble(cursor.getColumnIndexOrThrow("total_efectivo")),
                        totalYape = cursor.getDouble(cursor.getColumnIndexOrThrow("total_yape")),
                        totalTarjeta = cursor.getDouble(cursor.getColumnIndexOrThrow("total_tarjeta")),
                        totalTransferencia = cursor.getDouble(cursor.getColumnIndexOrThrow("total_transferencia")),
                        totalGeneral = cursor.getDouble(cursor.getColumnIndexOrThrow("total_general")),
                        efectivoContado = cursor.getDouble(cursor.getColumnIndexOrThrow("efectivo_contado")),
                        diferenciaEfectivo = cursor.getDouble(cursor.getColumnIndexOrThrow("diferencia_efectivo")),
                        observaciones = cursor.getString(cursor.getColumnIndexOrThrow("observaciones")).orEmpty()
                    ) to fechaAct
                )
            }
        }

        cierresPendientes.forEach { (cierre, fechaAct) ->
            sincronizarCierreCajaFirestore(cierre, fechaAct)
        }
    }

    private fun marcarSincronizado(tabla: String, id: String, columnaPk: String = "id") {
        try {
            val values = ContentValues().apply {
                put("sincronizado", 1)
            }
            writableDatabase.update(tabla, values, "$columnaPk = ?", arrayOf(id))
        } catch (_: Exception) {
        }
    }

    fun contarEncomiendasHoy(): Int {
        val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT COUNT(*) FROM encomiendas WHERE fecha_emision LIKE ?",
            arrayOf("$hoy%")
        )
        cursor.use {
            return if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    private fun buscarEncomiendaPorId(encomiendaId: String): EncomiendaRecord? {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM encomiendas WHERE id = ? LIMIT 1", arrayOf(encomiendaId))
        cursor.use {
            if (!it.moveToFirst()) return null
            return mapearEncomienda(it, obtenerBultosEncomienda(db, encomiendaId))
        }
    }

    private fun obtenerBultosEncomienda(db: SQLiteDatabase, encomiendaId: String): List<EncomiendaBulto> {
        val bultos = mutableListOf<EncomiendaBulto>()
        val cursor = db.rawQuery(
            "SELECT * FROM encomienda_bultos WHERE encomienda_id = ? ORDER BY id ASC",
            arrayOf(encomiendaId)
        )
        cursor.use {
            while (it.moveToNext()) {
                val nombreTipo = it.getString(it.getColumnIndexOrThrow("tipo_producto"))
                val tipo = EncomiendaTipoProducto.entries.firstOrNull { t -> t.name == nombreTipo }
                    ?: EncomiendaTipoProducto.SOBRE
                bultos.add(
                    EncomiendaBulto(
                        id = it.getLong(it.getColumnIndexOrThrow("id")),
                        encomiendaId = encomiendaId,
                        tipoProducto = tipo,
                        cantidad = it.getInt(it.getColumnIndexOrThrow("cantidad")),
                        largoCm = it.getDouble(it.getColumnIndexOrThrow("largo_cm")),
                        anchoCm = it.getDouble(it.getColumnIndexOrThrow("ancho_cm")),
                        altoCm = it.getDouble(it.getColumnIndexOrThrow("alto_cm")),
                        pesoKg = it.getDouble(it.getColumnIndexOrThrow("peso_kg")),
                        descripcion = it.getString(it.getColumnIndexOrThrow("descripcion")),
                        subtotal = it.getDouble(it.getColumnIndexOrThrow("subtotal"))
                    )
                )
            }
        }
        return bultos
    }

    private fun mapearPago(cursor: android.database.Cursor): PagoRecord {
        return PagoRecord(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            referenciaId = cursor.getString(cursor.getColumnIndexOrThrow("referencia_id")),
            tipoOperacion = cursor.getString(cursor.getColumnIndexOrThrow("tipo_operacion")),
            metodoPago = MetodoPagoMulticanal.desdeTexto(cursor.getString(cursor.getColumnIndexOrThrow("metodo_pago"))),
            momentoCobro = MomentoCobro.desdeTexto(cursor.getString(cursor.getColumnIndexOrThrow("momento_cobro"))),
            estadoPago = EstadoPago.desdeTexto(cursor.getString(cursor.getColumnIndexOrThrow("estado_pago"))),
            montoTotal = cursor.getDouble(cursor.getColumnIndexOrThrow("monto_total")),
            montoRecibido = cursor.getDouble(cursor.getColumnIndexOrThrow("monto_recibido")),
            vuelto = cursor.getDouble(cursor.getColumnIndexOrThrow("vuelto")),
            codigoOperacion = cursor.getString(cursor.getColumnIndexOrThrow("codigo_operacion")),
            fechaRegistro = cursor.getString(cursor.getColumnIndexOrThrow("fecha_registro"))
        )
    }

    private fun mapearEncomienda(
        cursor: android.database.Cursor,
        bultos: List<EncomiendaBulto>
    ): EncomiendaRecord {
        return EncomiendaRecord(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            numeroOrden = cursor.getString(cursor.getColumnIndexOrThrow("numero_orden")),
            codigoRastreo = cursor.getString(cursor.getColumnIndexOrThrow("codigo_rastreo")),
            origen = cursor.getString(cursor.getColumnIndexOrThrow("origen")),
            destino = cursor.getString(cursor.getColumnIndexOrThrow("destino")),
            fechaEmision = cursor.getString(cursor.getColumnIndexOrThrow("fecha_emision")),
            fechaTraslado = cursor.getString(cursor.getColumnIndexOrThrow("fecha_traslado")),
            remitenteNombre = cursor.getString(cursor.getColumnIndexOrThrow("remitente_nombre")),
            remitenteDoc = cursor.getString(cursor.getColumnIndexOrThrow("remitente_doc")),
            remitenteTelefono = cursor.getString(cursor.getColumnIndexOrThrow("remitente_telefono")),
            destinatarioNombre = cursor.getString(cursor.getColumnIndexOrThrow("destinatario_nombre")),
            destinatarioDoc = cursor.getString(cursor.getColumnIndexOrThrow("destinatario_doc")),
            destinatarioTelefono = cursor.getString(cursor.getColumnIndexOrThrow("destinatario_telefono")),
            tipoEntrega = cursor.getString(cursor.getColumnIndexOrThrow("tipo_entrega")),
            serieDoc = cursor.getString(cursor.getColumnIndexOrThrow("serie_doc")),
            numeroDoc = cursor.getString(cursor.getColumnIndexOrThrow("numero_doc")),
            metodoPago = cursor.getString(cursor.getColumnIndexOrThrow("metodo_pago")),
            estado = EncomiendaEstado.desdeTexto(cursor.getString(cursor.getColumnIndexOrThrow("estado"))),
            total = cursor.getDouble(cursor.getColumnIndexOrThrow("total")),
            bultos = bultos
        )
    }

    private fun mapearBoleto(cursor: android.database.Cursor): TicketRecord {
        return TicketRecord(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            viajeId = cursor.getString(cursor.getColumnIndexOrThrow("viaje_id")),
            origen = cursor.getString(cursor.getColumnIndexOrThrow("origen")),
            destino = cursor.getString(cursor.getColumnIndexOrThrow("destino")),
            fechaViaje = cursor.getString(cursor.getColumnIndexOrThrow("fecha_viaje")),
            horaSalida = cursor.getString(cursor.getColumnIndexOrThrow("hora_salida")),
            asiento = cursor.getInt(cursor.getColumnIndexOrThrow("asiento")),
            piso = cursor.getInt(cursor.getColumnIndexOrThrow("piso")),
            precio = cursor.getDouble(cursor.getColumnIndexOrThrow("precio")),
            tipoOperacion = cursor.getString(cursor.getColumnIndexOrThrow("tipo_operacion")),
            dniPasajero = cursor.getString(cursor.getColumnIndexOrThrow("dni_pasajero")),
            nombrePasajero = cursor.getString(cursor.getColumnIndexOrThrow("nombre_pasajero")),
            telefonoPasajero = cursor.getString(cursor.getColumnIndexOrThrow("telefono_pasajero")),
            fechaRegistro = cursor.getString(cursor.getColumnIndexOrThrow("fecha_registro"))
        )
    }

    private fun generarNumeroOrdenUnico(db: SQLiteDatabase): String {
        while (true) {
            val numero = (10000000..99999999).random().toString()
            db.rawQuery("SELECT 1 FROM encomiendas WHERE numero_orden = ? LIMIT 1", arrayOf(numero)).use {
                if (!it.moveToFirst()) return numero
            }
        }
    }

    private fun generarCodigoRastreoUnico(db: SQLiteDatabase): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        while (true) {
            val codigo = buildString(4) {
                repeat(4) { append(chars.random()) }
            }
            db.rawQuery("SELECT 1 FROM encomiendas WHERE codigo_rastreo = ? LIMIT 1", arrayOf(codigo)).use {
                if (!it.moveToFirst()) return codigo
            }
        }
    }

    private fun sincronizarCierreCajaFirestore(cierre: CierreCajaRecord, fechaActualizacion: String) {
        if (!NetworkMonitor.hayConexionInternet(appContext)) return
        try {
            val data = hashMapOf(
                "id" to cierre.id,
                "fechaOperacion" to cierre.fechaOperacion,
                "fechaCierre" to cierre.fechaCierre,
                "usuarioNombre" to cierre.usuarioNombre,
                "totalEfectivo" to cierre.totalEfectivo,
                "totalYape" to cierre.totalYape,
                "totalTarjeta" to cierre.totalTarjeta,
                "totalTransferencia" to cierre.totalTransferencia,
                "totalGeneral" to cierre.totalGeneral,
                "efectivoContado" to cierre.efectivoContado,
                "diferenciaEfectivo" to cierre.diferenciaEfectivo,
                "observaciones" to cierre.observaciones,
                "fechaActualizacion" to fechaActualizacion
            )
            firestore.collection("cierres_caja")
                .document(cierre.id)
                .set(data)
                .addOnSuccessListener {
                    marcarSincronizado("cierres_caja", cierre.id)
                }
        } catch (_: Exception) {
        }
    }

    private fun sincronizarClienteFirestore(cliente: ClienteRecord, fechaActualizacion: String) {
        if (!NetworkMonitor.hayConexionInternet(appContext)) return
        try {
            val data = hashMapOf(
                "documento" to cliente.documento,
                "tipoDocumento" to cliente.tipoDocumento,
                "nombre" to cliente.nombre,
                "telefono" to cliente.telefono,
                "origenDato" to cliente.origenDato,
                "fechaActualizacion" to fechaActualizacion
            )
            firestore.collection("clientes")
                .document(cliente.documento)
                .set(data)
                .addOnSuccessListener {
                    marcarSincronizado("clientes", cliente.documento, "documento")
                }
        } catch (_: Exception) {
        }
    }

    private fun sincronizarEncomiendaFirestore(
        record: EncomiendaRecord,
        fechaActualizacion: String,
        estadoPago: EstadoPago = EstadoPago.PAGADO,
        momentoCobro: MomentoCobro = MomentoCobro.ORIGEN
    ) {
        if (!NetworkMonitor.hayConexionInternet(appContext)) return
        try {
            val bultosMap = record.bultos.map { b ->
                hashMapOf(
                    "tipoProducto" to b.tipoProducto.etiqueta,
                    "cantidad" to b.cantidad,
                    "largoCm" to b.largoCm,
                    "anchoCm" to b.anchoCm,
                    "altoCm" to b.altoCm,
                    "pesoKg" to b.pesoKg,
                    "descripcion" to b.descripcion,
                    "subtotal" to b.subtotal
                )
            }

            val data = hashMapOf(
                "id" to record.id,
                "numeroOrden" to record.numeroOrden,
                "codigoRastreo" to record.codigoRastreo,
                "origen" to record.origen,
                "destino" to record.destino,
                "fechaEmision" to record.fechaEmision,
                "fechaTraslado" to record.fechaTraslado,
                "remitenteNombre" to record.remitenteNombre,
                "remitenteDoc" to record.remitenteDoc,
                "remitenteTelefono" to record.remitenteTelefono,
                "destinatarioNombre" to record.destinatarioNombre,
                "destinatarioDoc" to record.destinatarioDoc,
                "destinatarioTelefono" to record.destinatarioTelefono,
                "tipoEntrega" to record.tipoEntrega,
                "serieDoc" to record.serieDoc,
                "numeroDoc" to record.numeroDoc,
                "metodoPago" to record.metodoPago,
                "estadoPago" to estadoPago.etiqueta,
                "momentoCobro" to momentoCobro.etiqueta,
                "estado" to record.estado.etiqueta,
                "total" to record.total,
                "fechaActualizacion" to fechaActualizacion,
                "bultos" to bultosMap
            )

            firestore.collection("encomiendas")
                .document(record.id)
                .set(data)
                .addOnSuccessListener {
                    marcarSincronizado("encomiendas", record.id)
                }
        } catch (_: Exception) {
        }
    }

    private fun sincronizarPagoFirestore(pago: PagoRecord, fechaActualizacion: String) {
        if (!NetworkMonitor.hayConexionInternet(appContext)) return
        try {
            val data = hashMapOf(
                "id" to pago.id,
                "referenciaId" to pago.referenciaId,
                "tipoOperacion" to pago.tipoOperacion,
                "metodoPago" to pago.metodoPago.etiqueta,
                "momentoCobro" to pago.momentoCobro.etiqueta,
                "estadoPago" to pago.estadoPago.etiqueta,
                "montoTotal" to pago.montoTotal,
                "montoRecibido" to pago.montoRecibido,
                "vuelto" to pago.vuelto,
                "codigoOperacion" to pago.codigoOperacion,
                "fechaRegistro" to pago.fechaRegistro,
                "fechaActualizacion" to fechaActualizacion
            )

            firestore.collection("pagos")
                .document(pago.id)
                .set(data)
                .addOnSuccessListener {
                    marcarSincronizado("pagos", pago.id)
                }
        } catch (_: Exception) {
        }
    }

    fun contarOperacionesHoy(tipoOperacion: String): Int {
        val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT COUNT(*) FROM boletos WHERE fecha_registro = ? AND tipo_operacion = ?",
            arrayOf(hoy, tipoOperacion)
        )
        cursor.use {
            return if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    private fun sincronizarBoletoFirestore(ticket: TicketRecord, fechaActualizacion: String) {
        if (!NetworkMonitor.hayConexionInternet(appContext)) return
        try {
            val data = hashMapOf(
                "id" to ticket.id,
                "viajeId" to ticket.viajeId,
                "origen" to ticket.origen,
                "destino" to ticket.destino,
                "fechaViaje" to ticket.fechaViaje,
                "horaSalida" to ticket.horaSalida,
                "asiento" to ticket.asiento,
                "piso" to ticket.piso,
                "precio" to ticket.precio,
                "tipoOperacion" to ticket.tipoOperacion,
                "dniPasajero" to ticket.dniPasajero,
                "nombrePasajero" to ticket.nombrePasajero,
                "telefonoPasajero" to ticket.telefonoPasajero,
                "fechaRegistro" to ticket.fechaRegistro,
                "fechaActualizacion" to fechaActualizacion
            )
            firestore.collection("boletos")
                .document(ticket.id)
                .set(data)
                .addOnSuccessListener {
                    marcarSincronizado("boletos", ticket.id)
                }
        } catch (_: Exception) {
        }
    }

    private fun ahoraIso(): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.getDefault()).format(Date())
    }

    companion object {
        private const val DATABASE_NAME = "turismo_chocano.db"
        private const val DATABASE_VERSION = 6
    }
}