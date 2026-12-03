
package mx.uasnack.app.ui.pedido

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.uasnack.app.data.red.ErrorApi
import mx.uasnack.app.data.red.aErrorApi
import mx.uasnack.app.data.red.dto.CrearPedidoRequest
import mx.uasnack.app.data.red.dto.FranjaPedidoRequest
import mx.uasnack.app.data.red.dto.LineaPedidoRequest
import mx.uasnack.app.data.repositorio.CarritoRepository
import mx.uasnack.app.data.repositorio.CatalogoRepository
import mx.uasnack.app.data.repositorio.PedidoRepository
import mx.uasnack.app.domain.modelo.Carrito
import mx.uasnack.app.domain.modelo.EnvioDeBandeja
import mx.uasnack.app.domain.modelo.PedidoCreado
import mx.uasnack.app.ui.navegacion.Rutas
import mx.uasnack.app.uasnackApp
import com.stripe.android.paymentsheet.PaymentSheetResult
import java.util.UUID
import kotlinx.coroutines.flow.receiveAsFlow

data class CobroUiState(
    val carrito: Carrito = Carrito(),
    val cargandoCarrito: Boolean = true,
    val procesando: Boolean = false,
    val pedidoCreado: PedidoCreado? = null,
    val modoRetiro: String = "",
    val franja: String? = null,
    val error: String? = null,
    val pagoCompletado: Boolean = false,
    // #184: sin señal, el pedido quedó en la bandeja de salida y se enviará solo
    val enBandeja: Boolean = false
)

// Eventos de una sola ejecución. No deben guardarse en el StateFlow.
sealed interface EventoCobro {
    data class AbrirPaymentSheet(
        val pedido: PedidoCreado
    ) : EventoCobro

    // Lo que muestra Pedido confirmado (#196)
    data class IrAPedidoConfirmado(
        val codigoPedido: String,
        val hora: String?,
        val fin: String? = null,
        val tienda: String? = null,
        val total: String? = null
    ) : EventoCobro
}

class CobroViewModel(
    private val estadoGuardado: SavedStateHandle,
    private val carritoRepository: CarritoRepository,
    private val pedidoRepository: PedidoRepository,
    private val catalogoRepository: CatalogoRepository
) : ViewModel() {

    private val idTienda: Int =
        checkNotNull(estadoGuardado[Rutas.ARG_ID_TIENDA])

    private val modoRetiro: String =
        checkNotNull(estadoGuardado[Rutas.ARG_MODO_RETIRO])

    private val franja: String? =
        estadoGuardado.get<String>(Rutas.ARG_FRANJA)
            ?.takeIf { it.isNotBlank() }

    // Si Android recrea el proceso, se recupera el pedido pendiente de pago.
    private val pedidoRestaurado = recuperarPedido()

    private val _uiState = MutableStateFlow(
        CobroUiState(
            cargandoCarrito = pedidoRestaurado == null,
            pedidoCreado = pedidoRestaurado,
            modoRetiro = modoRetiro,
            franja = franja
        )
    )

    val uiState: StateFlow<CobroUiState> = _uiState.asStateFlow()

    private val _eventos = Channel<EventoCobro>(Channel.BUFFERED)
    val eventos = _eventos.receiveAsFlow()

    // La clave queda guardada mientras se esté intentando crear EL MISMO pedido.
    private var llaveIdempotenciaActual: String?
        get() = estadoGuardado[CLAVE_IDEMPOTENCIA]
        set(value) {
            estadoGuardado[CLAVE_IDEMPOTENCIA] = value
        }

    // #184: escucha a la bandeja mientras esta pantalla espera un pedido hecho sin señal
    private var escuchaBandeja: Job? = null

    init {
        // Si Android recreó la pantalla con un pedido aún en la bandeja, se sigue esperando
        if (pedidoRestaurado == null) llaveIdempotenciaActual?.let { escucharBandeja(it) }

        // El carrito es la fuente de datos local para construir la petición.
        viewModelScope.launch {
            carritoRepository.carrito().collect { carrito ->
                _uiState.update { actual ->
                    if (actual.pedidoCreado == null) {
                        actual.copy(
                            carrito = carrito,
                            cargandoCarrito = false
                        )
                    } else {
                        actual
                    }
                }
            }
        }
    }

    fun confirmarCobro() {
        val actual = _uiState.value

        if (actual.procesando || actual.pagoCompletado) return

        // Si ya existe el pedido, NO volver a llamar a POST /pedidos.
        // Solo se vuelve a presentar el mismo PaymentIntent.
        actual.pedidoCreado?.let { pedido ->
            abrirPaymentSheet(pedido)
            return
        }

        if (actual.cargandoCarrito || actual.carrito.vacio) {
            _uiState.update {
                it.copy(error = "Tu carrito está vacío.")
            }
            return
        }

        if (actual.carrito.idTienda != idTienda) {
            _uiState.update {
                it.copy(error = "El carrito ya no corresponde a esta tienda.")
            }
            return
        }

        if (modoRetiro == "franja" && franja == null) {
            _uiState.update {
                it.copy(error = "Selecciona una franja de retiro.")
            }
            return
        }

        if (modoRetiro != "franja" && modoRetiro != "voy_saliendo") {
            _uiState.update {
                it.copy(error = "El modo de retiro no es válido.")
            }
            return
        }

        val solicitud = CrearPedidoRequest(
            idTienda = idTienda,
            modoRetiro = modoRetiro,
            franja = if (modoRetiro == "franja") franjaDelPedido(franja) else null,
            lineas = actual.carrito.lineas.map { linea ->
                LineaPedidoRequest(
                    idProducto = linea.idProducto,
                    cantidad = linea.cantidad,
                    extras = linea.extras.map { it.id },
                    quitables = linea.quitables.map { it.id }
                )
            }
        )

        // Una clave por solicitud. Si falla la red se conserva para el reintento.
        val clave = llaveIdempotenciaActual
            ?: UUID.randomUUID().toString().also {
                llaveIdempotenciaActual = it
            }

        _uiState.update {
            it.copy(procesando = true, error = null)
        }

        viewModelScope.launch {
            val resultado = pedidoRepository.crear(
                pedido = solicitud,
                idempotencyKey = clave
            )

            if (resultado.isSuccess) {
                pedidoListo(resultado.getOrThrow())
            } else {
                val error = resultado.exceptionOrNull()?.aErrorApi()

                if (error?.codigo == ErrorApi.EN_BANDEJA) {
                    // #184: sin señal. El pedido quedó guardado; cuando el Worker lo mande,
                    // escucharBandeja abre el pago solo.
                    _uiState.update {
                        it.copy(procesando = false, enBandeja = true, error = error.mensaje)
                    }
                    escucharBandeja(clave)
                } else {
                    _uiState.update {
                        it.copy(
                            procesando = false,
                            error = error?.mensaje ?: "No se pudo crear el pedido."
                        )
                    }
                }
                // No borramos llaveIdempotenciaActual.
                // El siguiente intento utilizará la misma clave.
            }
        }
    }

    // El servidor ya creó el pedido (directo o desde la bandeja): se guarda y se abre el pago
    private suspend fun pedidoListo(pedido: PedidoCreado) {
        if (_uiState.value.pedidoCreado != null) return

        guardarPedido(pedido)
        escuchaBandeja?.cancel()

        _uiState.update {
            it.copy(
                procesando = false,
                pedidoCreado = pedido,
                enBandeja = false,
                error = null
            )
        }

        // El pedido ya existe en el servidor. No se debe volver a crear
        // aunque el pago se cancele o falle.
        runCatching {
            carritoRepository.vaciar()
        }

        _eventos.send(EventoCobro.AbrirPaymentSheet(pedido))
    }

    // #184: espera a que EnviarBandejaWorker mande el pedido de esa clave
    private fun escucharBandeja(clave: String) {
        escuchaBandeja?.cancel()
        escuchaBandeja = viewModelScope.launch {
            pedidoRepository.observarEnvio(clave).collect { envio ->
                when (envio) {
                    is EnvioDeBandeja.Enviado -> {
                        pedidoListo(envio.pedido)
                        pedidoRepository.olvidarEnvio(clave)
                    }

                    is EnvioDeBandeja.Rechazado -> {
                        // El servidor dijo que no: el siguiente intento es un pedido nuevo, con otra clave
                        llaveIdempotenciaActual = null
                        _uiState.update { it.copy(enBandeja = false, error = envio.mensaje) }
                        pedidoRepository.olvidarEnvio(clave)
                        escuchaBandeja?.cancel()
                    }

                    EnvioDeBandeja.Pendiente, null -> Unit
                }
            }
        }
    }

    private fun abrirPaymentSheet(pedido: PedidoCreado) {
        _uiState.update { it.copy(error = null) }

        viewModelScope.launch {
            _eventos.send(EventoCobro.AbrirPaymentSheet(pedido))
        }
    }

    fun errorConfiguracionStripe() {
        _uiState.update {
            it.copy(
                error = "No se pudo iniciar el servicio de pago. Verifica la configuración de Stripe."
            )
        }
    }


    fun procesarResultado(resultado: PaymentSheetResult) {
        when (resultado) {

            is PaymentSheetResult.Completed -> {
                val pedido = _uiState.value.pedidoCreado ?: return

                _uiState.update {
                    it.copy(
                        pagoCompletado = true,
                        error = null
                    )
                }

                viewModelScope.launch {
                    _eventos.send(
                        EventoCobro.IrAPedidoConfirmado(
                            codigoPedido = pedido.codigoPedido,
                            hora = pedido.franjaInicio,
                            fin = pedido.franjaFin,
                            tienda = nombreDeLaTienda(),
                            total = pedido.total
                        )
                    )
                }
            }

            is PaymentSheetResult.Canceled -> {
                _uiState.update {
                    it.copy(
                        error = "Cancelaste el pago. Puedes intentarlo nuevamente."
                    )
                }
            }

            is PaymentSheetResult.Failed -> {
                _uiState.update {
                    it.copy(
                        error = resultado.error.localizedMessage
                            ?: "No se pudo completar el pago. Inténtalo nuevamente."
                    )
                }
            }
        }
    }


    // Elección de retiro manda la franja como "2026-11-09 11:30"; el backend la pide separada
    private fun franjaDelPedido(franja: String?): FranjaPedidoRequest? {
        val (fecha, inicio) = franja?.trim()?.split(" ")?.takeIf { it.size == 2 } ?: return null
        return FranjaPedidoRequest(fecha = fecha, inicio = inicio)
    }

    // Nombre de la tienda para Pedido confirmado (#196). Sale de la caché de tiendas (Room), que ya
    // se llenó al abrir Tiendas; si no está, la pantalla simplemente no lo muestra.
    private suspend fun nombreDeLaTienda(): String? =
        runCatching {
            catalogoRepository.tiendas().first().firstOrNull { it.id == idTienda }?.nombre
        }.getOrNull()

    private fun guardarPedido(pedido: PedidoCreado) {
        estadoGuardado[CODIGO_PEDIDO] = pedido.codigoPedido
        estadoGuardado[ESTADO_PEDIDO] = pedido.estado
        estadoGuardado[TOTAL_PEDIDO] = pedido.total
        estadoGuardado[INICIO_FRANJA] = pedido.franjaInicio
        estadoGuardado[FIN_FRANJA] = pedido.franjaFin
        estadoGuardado[CLIENT_SECRET] = pedido.clientSecret
        estadoGuardado[STRIPE_ACCOUNT] = pedido.stripeAccount
    }

    private fun recuperarPedido(): PedidoCreado? {
        val codigo = estadoGuardado.get<String>(CODIGO_PEDIDO) ?: return null
        val estado = estadoGuardado.get<String>(ESTADO_PEDIDO) ?: return null
        val total = estadoGuardado.get<String>(TOTAL_PEDIDO) ?: return null
        val clientSecret = estadoGuardado.get<String>(CLIENT_SECRET) ?: return null
        val stripeAccount = estadoGuardado.get<String>(STRIPE_ACCOUNT) ?: return null

        return PedidoCreado(
            codigoPedido = codigo,
            estado = estado,
            total = total,
            franjaInicio = estadoGuardado.get<String>(INICIO_FRANJA),
            franjaFin = estadoGuardado.get<String>(FIN_FRANJA),
            clientSecret = clientSecret,
            stripeAccount = stripeAccount
        )
    }

    companion object {
        private const val CLAVE_IDEMPOTENCIA = "cobro.claveIdempotencia"
        private const val CODIGO_PEDIDO = "cobro.codigoPedido"
        private const val ESTADO_PEDIDO = "cobro.estadoPedido"
        private const val TOTAL_PEDIDO = "cobro.totalPedido"
        private const val INICIO_FRANJA = "cobro.inicioFranja"
        private const val FIN_FRANJA = "cobro.finFranja"
        private const val CLIENT_SECRET = "cobro.clientSecret"
        private const val STRIPE_ACCOUNT = "cobro.stripeAccount"

        val Fabrica = viewModelFactory {
            initializer {
                val app = uasnackApp()

                CobroViewModel(
                    estadoGuardado = createSavedStateHandle(),
                    carritoRepository = app.carritoRepository,
                    pedidoRepository = app.pedidoRepository,
                    catalogoRepository = app.catalogoRepository
                )
            }
        }
    }
}
