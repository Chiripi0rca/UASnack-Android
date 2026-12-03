package mx.uasnack.app.data.repositorio

import mx.uasnack.app.data.red.ApiService
import mx.uasnack.app.data.red.ErrorApi
import mx.uasnack.app.data.red.dto.CrearPedidoRequest
import mx.uasnack.app.data.red.dto.FranjaDto
import mx.uasnack.app.domain.modelo.Estimado
import mx.uasnack.app.domain.modelo.Franja
import mx.uasnack.app.domain.modelo.FranjasDelDia
import mx.uasnack.app.domain.modelo.PedidoCreado
import mx.uasnack.app.data.red.dto.aDominio
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import mx.uasnack.app.data.local.bandeja.PedidoPendienteDao
import mx.uasnack.app.data.local.bandeja.PedidoPendienteEntity
import mx.uasnack.app.data.red.ModuloRed
import mx.uasnack.app.data.red.dto.PedidoCreadoDto
import mx.uasnack.app.domain.modelo.EnvioDeBandeja

// Única puerta de la app para lo que pasa al pedir (Sprint 03).
// Cada función la completa su tarea:
//   franjas() → #173 (Daniel) ✓
//   espera()  → #175 (Josef) ✓
//   crear()   → #195 (Josef) ✓, con la bandeja de salida de #184
//
// franjas() y espera() van SIEMPRE a la red, sin caché: la disponibilidad cambia minuto a minuto y no sirve
// mostrar la de hace rato. Los errores (sin red, 404...) regresan como Result.failure con su ErrorApi,
// igual que en CatalogoRepository.
//
// minutos = minutos de cocina del carrito (tiempo de preparación × cantidad de cada producto).
//
// Bandeja de salida (#184): si crear() falla por falta de señal, el pedido se guarda en Room con su
// clave y programarEnvio() despierta a EnviarBandejaWorker, que llama a enviarPendientes() cuando hay
// red. bandeja = null (las pruebas de franjas) apaga la bandeja: el error sin señal se regresa tal cual.
class PedidoRepository(
    private val api: ApiService,
    private val bandeja: PedidoPendienteDao? = null,
    private val programarEnvio: () -> Unit = {},
    private val ahora: () -> Long = System::currentTimeMillis
) {

    // #173: GET /tiendas/{id}/franjas. Las próximas franjas de la tienda (máximo 8); las llenas para
    // este pedido llegan con disponible = false y se muestran deshabilitadas, nunca se ocultan.
    // Del "meta" se toma si el pedido cabe hoy y cuánto cabe como máximo (aviso de pedido grande).
    suspend fun franjas(idTienda: Int, minutos: Int): Result<FranjasDelDia> = intentar {
        val respuesta = api.obtenerFranjas(idTienda, minutos)
        FranjasDelDia(
            franjas = respuesta.datos.map { it.aDominio() },
            cabeHoy = respuesta.meta.cabeHoy,
            minutosMaximosHoy = respuesta.meta.minutosMaximosHoy
        )
    }

    // #175: GET /tiendas/{id}/espera
    suspend fun espera(idTienda: Int, minutos: Int): Result<Estimado> = intentar {
        api.obtenerEspera(idTienda, minutos).datos.let { dto ->
            Estimado(
                min = dto.min,
                max = dto.max,
                saturada = dto.saturada,
                pedidosEnCocina = dto.pedidosEnCocina,
                voySaliendoDisponible = dto.voySaliendoDisponible
            )
        }
    }

    // POST /pedidos (#195). Con éxito, si ese pedido estaba en la bandeja, sale de ella.
    // Sin señal (#184): lo guarda en la bandeja y regresa failure con ErrorApi.EN_BANDEJA. La pantalla
    // se queda escuchando observarEnvio(clave) para abrir el pago cuando el Worker lo mande.
    suspend fun crear(
        pedido: CrearPedidoRequest,
        idempotencyKey: String
    ): Result<PedidoCreado> {
        val resultado = intentar {
            api.crearPedido(body = pedido, idempotencyKey = idempotencyKey).datos.aDominio()
        }

        val error = resultado.exceptionOrNull() as? ErrorApi
        val bandeja = bandeja ?: return resultado

        if (resultado.isSuccess) {
            bandeja.borrar(idempotencyKey)
            return resultado
        }

        if (error?.codigo != ErrorApi.SIN_CONEXION) return resultado

        bandeja.guardar(
            PedidoPendienteEntity(
                clave = idempotencyKey,
                idTienda = pedido.idTienda,
                cuerpo = ModuloRed.json.encodeToString(CrearPedidoRequest.serializer(), pedido),
                creadoEn = ahora()
            )
        )
        programarEnvio()

        return Result.failure(
            ErrorApi(
                status = 0,
                codigo = ErrorApi.EN_BANDEJA,
                mensaje = ErrorApi.MENSAJE_EN_BANDEJA,
                causa = error
            )
        )
    }

    // #184: lo llama EnviarBandejaWorker cuando hay red. Manda cada pedido pendiente con SU clave.
    // Regresa true si ya no queda nada por intentar, o false si hay que reintentar más tarde
    // (sigue sin señal, el servidor falló o la sesión venció).
    suspend fun enviarPendientes(): Boolean {
        val bandeja = bandeja ?: return true

        // Los de hace más de un día ya no sirven: Stripe olvida la clave a las 24 h y el servidor
        // cancela a los 15 minutos un pedido sin pagar.
        bandeja.borrarAnterioresA(ahora() - VIGENCIA_EN_BANDEJA_MS)

        for (pendiente in bandeja.pendientes()) {
            val cuerpo = ModuloRed.json.decodeFromString(CrearPedidoRequest.serializer(), pendiente.cuerpo)
            try {
                val creado = api.crearPedido(body = cuerpo, idempotencyKey = pendiente.clave).datos
                bandeja.marcarEnviado(
                    pendiente.clave,
                    ModuloRed.json.encodeToString(PedidoCreadoDto.serializer(), creado)
                )
            } catch (e: ErrorApi) {
                if (sePuedeReintentar(e)) return false
                // Un "no" del servidor (sin existencias, franja llena, 422…): reintentar no lo arregla
                bandeja.marcarRechazado(pendiente.clave, e.mensaje)
            }
        }
        return true
    }

    // #184: cómo va el pedido de esa clave en la bandeja; null si no está (o ya se olvidó)
    fun observarEnvio(clave: String): Flow<EnvioDeBandeja?> =
        bandeja?.observar(clave)?.map { pendiente ->
            when (pendiente?.estado) {
                null -> null
                PedidoPendienteEntity.ENVIADO -> pendiente.respuesta
                    ?.let { ModuloRed.json.decodeFromString(PedidoCreadoDto.serializer(), it).aDominio() }
                    ?.let { EnvioDeBandeja.Enviado(it) }
                    ?: EnvioDeBandeja.Pendiente
                PedidoPendienteEntity.RECHAZADO -> EnvioDeBandeja.Rechazado(
                    pendiente.error ?: ErrorApi.MENSAJE_DESCONOCIDO
                )
                else -> EnvioDeBandeja.Pendiente
            }
        } ?: flowOf(null)

    // #184: la pantalla ya usó el resultado; el pedido sale de la bandeja
    suspend fun olvidarEnvio(clave: String) {
        bandeja?.borrar(clave)
    }

    // Sin respuesta, servidor caído, demasiadas peticiones o sesión vencida: vale la pena reintentar
    private fun sePuedeReintentar(error: ErrorApi): Boolean =
        error.status == 0 || error.status >= 500 || error.status == 429 || error.status == 401

    // Convierte el resultado en Result: los ErrorApi (sin red, 401, 404, 422...) regresan como failure
    // con su código y mensaje del servidor.
    private suspend fun <T> intentar(bloque: suspend () -> T): Result<T> = try {
        Result.success(bloque())
    } catch (e: ErrorApi) {
        Result.failure(e)
    }

    private companion object {
        const val VIGENCIA_EN_BANDEJA_MS = 24 * 60 * 60 * 1000L
    }


}

private fun FranjaDto.aDominio() = Franja(
    fecha = fecha,
    inicio = inicio,
    fin = fin,
    minutosRestantes = minutosRestantes,
    disponible = disponible,
    descuento = descuento
)
