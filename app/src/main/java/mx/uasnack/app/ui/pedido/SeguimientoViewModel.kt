package mx.uasnack.app.ui.pedido

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.uasnack.app.data.repositorio.SeguimientoRepository
import mx.uasnack.app.data.tiemporeal.AvisoEnVivo
import mx.uasnack.app.data.tiemporeal.TiempoReal
import mx.uasnack.app.domain.modelo.PedidoSeguimiento
import mx.uasnack.app.uasnackApp
import mx.uasnack.app.ui.navegacion.Rutas

data class SeguimientoUiState(
    val cargando: Boolean = true,
    val pedido: PedidoSeguimiento? = null,
    // Error al cargar. Si ya había pedido en pantalla se sigue mostrando y solo se avisa.
    val error: String? = null,
    // true mientras el WebSocket está conectado: los cambios llegan solos
    val enVivo: Boolean = false,
    // #97: el diálogo "¿Cancelar tu pedido?" está abierto
    val confirmandoCancelacion: Boolean = false,
    val cancelando: Boolean = false,
    // #97: por qué no se pudo cancelar (por ejemplo, la tienda lo aceptó justo antes)
    val errorAlCancelar: String? = null
)

// Pantalla 11 · Seguimiento (#81, HU-12).
// - Al abrir: GET /pedidos/{codigo}.
// - En vivo: escucha el canal pedido.{codigo}; con cada aviso vuelve a pedir el pedido (CA-01).
// - Al reconectar (o al volver a la pantalla) también lo vuelve a pedir: así muestra el estado
//   correcto aunque se haya perdido un aviso sin señal (CA-03).
// - #97 (HU-16): "Cancelar pedido" mientras la tienda no lo acepta; pide confirmación primero.
class SeguimientoViewModel(
    estadoGuardado: SavedStateHandle,
    private val repositorio: SeguimientoRepository,
    private val tiempoReal: TiempoReal
) : ViewModel() {

    val codigo: String = checkNotNull(estadoGuardado[Rutas.ARG_CODIGO_PEDIDO])

    private val _estado = MutableStateFlow(SeguimientoUiState())
    val estado: StateFlow<SeguimientoUiState> = _estado.asStateFlow()

    private var carga: Job? = null

    init {
        recargar()
        viewModelScope.launch {
            tiempoReal.pedido(codigo).collect { aviso ->
                when (aviso) {
                    is AvisoEnVivo.EstadoCambiado -> recargar()
                    AvisoEnVivo.Conectado -> {
                        _estado.update { it.copy(enVivo = true) }
                        recargar()
                    }
                    AvisoEnVivo.Desconectado -> _estado.update { it.copy(enVivo = false) }
                }
            }
        }
    }

    // Pide el pedido otra vez. Si ya hay una carga en curso, la nueva la reemplaza (gana la última).
    fun recargar() {
        carga?.cancel()
        carga = viewModelScope.launch {
            _estado.update { it.copy(cargando = it.pedido == null) }
            repositorio.seguimiento(codigo)
                .onSuccess { pedido -> _estado.update { it.copy(cargando = false, pedido = pedido, error = null) } }
                .onFailure { e -> _estado.update { it.copy(cargando = false, error = e.message) } }
        }
    }

    // #97: abre y cierra el diálogo de confirmación
    fun pedirCancelacion() = _estado.update { it.copy(confirmandoCancelacion = true, errorAlCancelar = null) }

    fun descartarCancelacion() = _estado.update { it.copy(confirmandoCancelacion = false) }

    // #97: cancela de verdad. El servidor devuelve el pedido ya cancelado; si la tienda lo aceptó
    // justo antes, responde 409 y se recarga para mostrar el estado real.
    fun cancelar() {
        if (_estado.value.cancelando) return
        carga?.cancel()
        _estado.update { it.copy(cancelando = true, errorAlCancelar = null) }
        viewModelScope.launch {
            repositorio.cancelar(codigo)
                .onSuccess { pedido ->
                    _estado.update { it.copy(cancelando = false, confirmandoCancelacion = false, pedido = pedido) }
                }
                .onFailure { e ->
                    _estado.update {
                        it.copy(cancelando = false, confirmandoCancelacion = false, errorAlCancelar = e.message)
                    }
                    recargar()
                }
        }
    }

    companion object {
        val Fabrica = viewModelFactory {
            initializer {
                val app = uasnackApp()
                SeguimientoViewModel(
                    estadoGuardado = createSavedStateHandle(),
                    repositorio = app.seguimientoRepository,
                    tiempoReal = app.tiempoReal
                )
            }
        }
    }
}
