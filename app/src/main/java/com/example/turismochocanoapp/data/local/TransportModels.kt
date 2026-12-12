package com.example.turismochocanoapp.data.local

data class TripSchedule(
    val id: String,
    val origen: String,
    val destino: String,
    val servicio: String,
    val terminal: String,
    val horaSalida: String,
    val precioPiso1: Double,
    val precioPiso2: Double,
    val totalAsientos: Int = 60
)

enum class SeatStatus {
    LIBRE,
    OCUPADO,
    ELEGIDO
}

data class BusSeat(
    val numero: Int,
    val piso: Int,
    val precio: Double,
    val estado: SeatStatus
)

data class TicketRecord(
    val id: String,
    val viajeId: String,
    val origen: String,
    val destino: String,
    val fechaViaje: String,
    val horaSalida: String,
    val asiento: Int,
    val piso: Int,
    val precio: Double,
    val tipoOperacion: String, // "VENTA" o "RESERVA"
    val dniPasajero: String,
    val nombrePasajero: String,
    val telefonoPasajero: String,
    val fechaRegistro: String
)

enum class EncomiendaTipoProducto(
    val etiqueta: String,
    val detalleMedida: String,
    val tarifaBase: Double
) {
    SOBRE("Sobre", "Documentos simples en sobre manila / A4", 12.0),
    CAJA_XXS("Caja Paquete XXS", "Peso máx. 250 gr • 15 x 10 x 10 cm", 15.0),
    CAJA_XS("Caja Paquete XS", "Peso máx. 500 gr • 15 x 20 x 12 cm", 20.0),
    CAJA_S("Caja Paquete S", "Peso máx. 2 kg • 20 x 30 x 12 cm", 28.0),
    CAJA_L("Caja Paquete L", "Peso máx. 10 kg • 30 x 23 x 20 cm", 45.0),
    OTRA_MEDIDA("Otra Medida", "Medidas y peso personalizados", 35.0)
}

enum class EncomiendaEstado(val etiqueta: String) {
    REGISTRADA("Registrada"),
    EN_TRANSITO("En tránsito"),
    EN_AGENCIA("En agencia"),
    ENTREGADA("Entregada");

    companion object {
        fun desdeTexto(valor: String?): EncomiendaEstado {
            return entries.firstOrNull {
                it.etiqueta.equals(valor?.trim(), ignoreCase = true) ||
                        it.name.equals(valor?.trim(), ignoreCase = true)
            } ?: REGISTRADA
        }
    }
}

data class EncomiendaBulto(
    val id: Long = 0L,
    val encomiendaId: String = "",
    val tipoProducto: EncomiendaTipoProducto = EncomiendaTipoProducto.SOBRE,
    val cantidad: Int = 1,
    val largoCm: Double = 0.0,
    val anchoCm: Double = 0.0,
    val altoCm: Double = 0.0,
    val pesoKg: Double = 0.0,
    val descripcion: String = "",
    val subtotal: Double = 0.0
)

data class EncomiendaRecord(
    val id: String,
    val numeroOrden: String,
    val codigoRastreo: String,
    val origen: String,
    val destino: String,
    val fechaEmision: String,
    val fechaTraslado: String,
    val remitenteNombre: String,
    val remitenteDoc: String,
    val remitenteTelefono: String,
    val destinatarioNombre: String,
    val destinatarioDoc: String,
    val destinatarioTelefono: String,
    val tipoEntrega: String,
    val serieDoc: String = "",
    val numeroDoc: String = "",
    val metodoPago: String,
    val estado: EncomiendaEstado = EncomiendaEstado.REGISTRADA,
    val total: Double = 0.0,
    val bultos: List<EncomiendaBulto> = emptyList()
)