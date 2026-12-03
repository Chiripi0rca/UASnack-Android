package mx.uasnack.app.ui.pagos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.uasnack.app.data.red.aErrorApi
import mx.uasnack.app.data.repositorio.PagoRepository
import mx.uasnack.app.domain.modelo.Pago
import mx.uasnack.app.uasnackApp

// Lo que dibuja Historial de pagos (#72)
data class EstadoHistorialPagosUi(
    // Primera carga (pantalla completa)
    val cargando: Boolean = true,
    // Cargando la siguiente página (indicador al final de la lista)
    val cargandoMas: Boolean = false,
    val pagos: List<Pago> = emptyList(),
    // Cuántos pagos tiene el alumno en total (meta.total del servidor)
    val total: Int = 0,
    // Error de la primera carga: se muestra en lugar de la lista, con "Reintentar"
    val error: String? = null,
    // Error al cargar más: la lista se queda y abajo sale "Reintentar"
    val errorAlCargarMas: String? = null
) {
    val hayMas: Boolean get() = pagos.size < total
}

// Historial de pagos (#72): GET /pagos de 20 en 20 (#186). La siguiente página se pide cuando el
// alumno llega al final de la lista.
class HistorialPagosViewModel(
    private val pagoRepository: PagoRepository
) : ViewModel() {

    private val _estado = MutableStateFlow(EstadoHistorialPagosUi())
    val estado: StateFlow<EstadoHistorialPagosUi> = _estado.asStateFlow()

    // Última página que ya está en la lista
    private var pagina = 0

    init {
        recargar()
    }

    // Desde cero: al abrir la pantalla y al tocar "Reintentar" cuando falló la primera carga
    fun recargar() {
        pagina = 0
        _estado.update { EstadoHistorialPagosUi(cargando = true) }
        cargarPagina(1)
    }

    // La lista llegó al final: pide la siguiente página si hay más y no se está pidiendo ya
    fun cargarMas() {
        val actual = _estado.value
        if (actual.cargando || actual.cargandoMas || !actual.hayMas) return

        _estado.update { it.copy(cargandoMas = true, errorAlCargarMas = null) }
        cargarPagina(pagina + 1)
    }

    private fun cargarPagina(numero: Int) {
        viewModelScope.launch {
            pagoRepository.pagos(numero)
                .onSuccess { resultado ->
                    pagina = numero
                    _estado.update { actual ->
                        // distinctBy: si entró un pago nuevo entre páginas, uno se recorre y llegaría repetido
                        val pagos = (if (numero == 1) resultado.pagos else actual.pagos + resultado.pagos)
                            .distinctBy { it.id }
                        actual.copy(
                            cargando = false,
                            cargandoMas = false,
                            pagos = pagos,
                            // Si una página llega vacía, no hay más aunque el total diga otra cosa
                            total = if (resultado.pagos.isEmpty()) pagos.size else resultado.total,
                            error = null,
                            errorAlCargarMas = null
                        )
                    }
                }
                .onFailure { excepcion ->
                    val mensaje = excepcion.aErrorApi().mensaje
                    _estado.update { actual ->
                        if (numero == 1) {
                            actual.copy(cargando = false, error = mensaje)
                        } else {
                            actual.copy(cargandoMas = false, errorAlCargarMas = mensaje)
                        }
                    }
                }
        }
    }

    companion object {
        val Fabrica = viewModelFactory {
            initializer { HistorialPagosViewModel(uasnackApp().pagoRepository) }
        }
    }
}
