package com.example.turismochocanoapp.data.local

enum class MetodoPagoMulticanal(val etiqueta: String) {
    EFECTIVO("EFECTIVO"),
    TARJETA("TARJETA"),
    YAPE("YAPE"),
    TRANSFERENCIA("TRANSFERENCIA");

    companion object {
        fun desdeTexto(valor: String?): MetodoPagoMulticanal {
            val limpio = valor?.trim()?.uppercase().orEmpty()
            return when {
                limpio.contains("TARJETA") -> TARJETA
                limpio.contains("YAPE") -> YAPE
                limpio.contains("TRANSF") || limpio.contains("BILLETERA") -> TRANSFERENCIA
                else -> EFECTIVO
            }
        }
    }
}

enum class MomentoCobro(val etiqueta: String) {
    ORIGEN("ORIGEN"),
    DESTINO("DESTINO");

    companion object {
        fun desdeTexto(valor: String?): MomentoCobro {
            return if (valor?.trim()?.uppercase() == "DESTINO") DESTINO else ORIGEN
        }
    }
}

enum class EstadoPago(val etiqueta: String) {
    PAGADO("PAGADO"),
    PENDIENTE("PENDIENTE");

    companion object {
        fun desdeTexto(valor: String?): EstadoPago {
            return if (valor?.trim()?.uppercase() == "PENDIENTE") PENDIENTE else PAGADO
        }
    }
}

data class PagoRecord(
    val id: String,
    val referenciaId: String,
    val tipoOperacion: String,
    val metodoPago: MetodoPagoMulticanal,
    val momentoCobro: MomentoCobro,
    val estadoPago: EstadoPago,
    val montoTotal: Double,
    val montoRecibido: Double = montoTotal,
    val vuelto: Double = 0.0,
    val codigoOperacion: String = "",
    val fechaRegistro: String = ""
)