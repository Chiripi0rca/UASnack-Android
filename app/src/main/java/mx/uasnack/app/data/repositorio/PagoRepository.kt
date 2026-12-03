package mx.uasnack.app.data.repositorio

import mx.uasnack.app.data.red.ErrorApi
import mx.uasnack.app.data.red.ApiService
import mx.uasnack.app.data.red.dto.aDominio
import mx.uasnack.app.domain.modelo.MetodoPago
import mx.uasnack.app.domain.modelo.PaginaPagos

// Única puerta de la app para los pagos del alumno (Sprint 04).
//   pagos() → #186 y #72: historial paginado de 20 en 20
//   metodos(), agregarMetodo(), eliminarMetodo() → #190 y #191
// Siempre van a la red, sin caché. Los errores regresan como Result.failure con su ErrorApi.
class PagoRepository(
    private val api: ApiService
) {

    // GET /pagos?pagina=N. Del más nuevo al más viejo; con el total se sabe si hay más páginas.
    suspend fun pagos(pagina: Int = 1): Result<PaginaPagos> = intentar {
        val respuesta = api.obtenerPagos(pagina = pagina)
        PaginaPagos(
            pagos = respuesta.datos.map { it.aDominio() },
            total = respuesta.meta.total
        )
    }

    // GET /pagos/metodos
    suspend fun metodos(): Result<List<MetodoPago>> = intentar {
        api.obtenerMetodosPago()
            .datos
            .map { it.aDominio() }
    }

    // POST /pagos/metodos
    // Regresa el client_secret para presentar Stripe PaymentSheet.
    suspend fun agregarMetodo(): Result<String> = intentar {
        api.agregarMetodoPago()
            .datos
            .clientSecret
    }

    // DELETE /pagos/metodos/{id}
    suspend fun eliminarMetodo(id: String): Result<Unit> = intentar {
        api.eliminarMetodoPago(id)
    }

    // Conserva los errores originales del servidor dentro de Result.failure.
    private suspend fun <T> intentar(
        bloque: suspend () -> T
    ): Result<T> = try {
        Result.success(bloque())
    } catch (e: ErrorApi) {
        Result.failure(e)
    }
}
