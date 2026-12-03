package mx.uasnack.app.domain.modelo

// ESQUELETO (Sprint 04). Pedidos y pagos tal como los usa la interfaz, sin anotaciones de red.
// Los llenan PedidoRepository.crear() y PagoRepository.

// Lo que regresa crear el pedido. Pedido confirmado (#196) usa el folio, el total y la hora.
data class PedidoCreado(
    val codigoPedido: String,
    val estado: String,
    val total: String,
    // "11:30" y "11:40"; null en "voy saliendo"
    val franjaInicio: String?,
    val franjaFin: String?,
    // Para PaymentSheet: confirma el cobro en la cuenta de la tienda
    val clientSecret: String,
    val stripeAccount: String
)

// Un renglón del historial de pagos (#72)
data class Pago(
    val id: Int,
    val codigoPedido: String,
    val tienda: String?,
    // "85.00", siempre positivo: el signo lo pone la pantalla según el estado
    val monto: String,
    // "pagado", "reembolsado" o "fallido"
    val estado: String,
    // ISO 8601, como lo manda el servidor
    val creadoEn: String
)

// Una página del historial: los pagos y cuántos hay en total, para saber si falta cargar más
data class PaginaPagos(
    val pagos: List<Pago>,
    val total: Int
)

// Una tarjeta guardada. La tarjeta completa solo la conoce Stripe.
data class MetodoPago(
    val id: String,
    val marca: String,
    val ultimos4: String,
    val vence: String
)

// Cómo va un pedido de la bandeja de salida (#184), visto por Confirmación y pago
sealed interface EnvioDeBandeja {
    // Sin señal todavía: se mandará solo cuando vuelva la conexión
    data object Pendiente : EnvioDeBandeja

    // Ya llegó al servidor: con esto se abre el pago
    data class Enviado(val pedido: PedidoCreado) : EnvioDeBandeja

    // El servidor no lo aceptó (sin existencias, franja llena…): mensaje para mostrar tal cual
    data class Rechazado(val mensaje: String) : EnvioDeBandeja
}
