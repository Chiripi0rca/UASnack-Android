package mx.uasnack.app.data.repositorio

import kotlinx.coroutines.runBlocking
import mx.uasnack.app.data.red.ErrorApi
import mx.uasnack.app.data.red.ModuloRed
import mx.uasnack.app.domain.modelo.EstadoPedido
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Prueba SeguimientoRepository.cancelar() (#97) con una API falsa (MockWebServer).
class CancelarPedidoTest {

    private lateinit var servidor: MockWebServer
    private lateinit var repositorio: SeguimientoRepository

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        repositorio = SeguimientoRepository(
            ModuloRed.crearApiService(
                tokenActual = { "1|abc" },
                alVencerSesion = {},
                urlBase = servidor.url("/api/v1/").toString()
            )
        )
    }

    @After
    fun terminar() {
        servidor.shutdown()
    }

    @Test
    fun `cancelar regresa el pedido cancelado con su reembolso`() = runBlocking {
        servidor.enqueue(MockResponse().setBody(CANCELADO))

        val pedido = repositorio.cancelar("TA-2451").getOrThrow()

        val peticion = servidor.takeRequest()
        assertEquals("POST", peticion.method)
        assertEquals("/api/v1/pedidos/TA-2451/cancelar", peticion.path)
        assertEquals(EstadoPedido.CANCELADO_POR_USUARIO, pedido.estado)
        assertFalse(pedido.puedeCancelar)
        assertTrue(pedido.reembolsado)
    }

    @Test
    fun `si la tienda ya lo acepto llega el 409 con su mensaje`() = runBlocking {
        servidor.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"error":{"codigo":"NO_CANCELABLE","mensaje":"La tienda ya tomó tu pedido; ya no se puede cancelar."}}"""
            )
        )

        val error = repositorio.cancelar("TA-2451").exceptionOrNull() as ErrorApi
        assertEquals("NO_CANCELABLE", error.codigo)
        assertEquals("La tienda ya tomó tu pedido; ya no se puede cancelar.", error.message)
    }

    private companion object {
        const val CANCELADO = """
            {"datos":{"codigo_pedido":"TA-2451","estado":"CANCELADO_POR_USUARIO","total":"85.00",
             "modo_retiro":"franja","fecha":"2026-11-23","franja_inicio":"11:00","franja_fin":"11:10",
             "tienda":{"id":1,"nombre":"Cafetería Central"},"lineas":[],
             "linea_de_tiempo":{"creado_en":"2026-11-23T10:30:00-07:00","cancelado_en":"2026-11-23T10:35:00-07:00"},
             "puede_cancelar":false,"reembolsado":true}}
        """
    }
}
