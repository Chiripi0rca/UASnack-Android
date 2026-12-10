package mx.uasnack.app.data.repositorio

import mx.uasnack.app.data.red.ApiService
import mx.uasnack.app.data.red.ErrorApi
import mx.uasnack.app.data.red.dto.SeguimientoDto
import mx.uasnack.app.domain.modelo.EstadoPedido
import mx.uasnack.app.domain.modelo.LineaDeTiempo
import mx.uasnack.app.domain.modelo.LineaSeguimiento
import mx.uasnack.app.domain.modelo.PedidoSeguimiento

// #81 (HU-12): el pedido que el alumno sigue en vivo.
//   seguimiento() → GET /pedidos/{codigo} (#79 del backend). Siempre va a la red: lo que importa es
//                   el estado de AHORA. Se llama al abrir la pantalla, con cada aviso del canal
//                   pedido.{codigo} y al reconectar, así nunca se queda con un estado viejo (CA-03).
//   cancelar()    → POST /pedidos/{codigo}/cancelar (#97, HU-16). Sin penalización y con reembolso,
//                   solo antes de que la tienda acepte; después el servidor responde 409 NO_CANCELABLE.
// Los errores (sin red, 404…) regresan como Result.failure con su ErrorApi.
class SeguimientoRepository(private val api: ApiService) {

    suspend fun seguimiento(codigo: String): Result<PedidoSeguimiento> = intentar {
        api.obtenerPedido(codigo).datos.aDominio()
    }

    suspend fun cancelar(codigo: String): Result<PedidoSeguimiento> = intentar {
        api.cancelarPedido(codigo).datos.aDominio()
    }

    private suspend fun <T> intentar(bloque: suspend () -> T): Result<T> = try {
        Result.success(bloque())
    } catch (e: ErrorApi) {
        Result.failure(e)
    }
}

internal fun SeguimientoDto.aDominio() = PedidoSeguimiento(
    codigoPedido = codigoPedido,
    estado = EstadoPedido.desde(estado),
    total = total,
    voySaliendo = modoRetiro == "voy_saliendo",
    fecha = fecha,
    franjaInicio = franjaInicio,
    franjaFin = franjaFin,
    tiempoEstimadoMin = tiempoEstimadoMin,
    tienda = tienda.nombre,
    lineas = lineas.map { LineaSeguimiento(it.producto ?: "Producto", it.cantidad, it.subtotal) },
    lineaDeTiempo = LineaDeTiempo(
        creadoEn = lineaDeTiempo.creadoEn,
        aceptadoEn = lineaDeTiempo.aceptadoEn,
        listoEn = lineaDeTiempo.listoEn,
        entregadoEn = lineaDeTiempo.entregadoEn,
        canceladoEn = lineaDeTiempo.canceladoEn
    ),
    motivoRechazo = motivoRechazo,
    puedeCancelar = puedeCancelar,
    reembolsado = reembolsado
)
