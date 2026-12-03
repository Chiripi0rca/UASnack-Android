package mx.uasnack.app.data.repositorio

import kotlinx.coroutines.runBlocking
import mx.uasnack.app.data.red.ModuloRed
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

// Prueba PagoRepository.pagos() (#186 y #72) con una API falsa (MockWebServer).
class PagoRepositoryTest {

    private lateinit var servidor: MockWebServer
    private lateinit var repositorio: PagoRepository

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        repositorio = PagoRepository(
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
    fun `una pagina del historial llega con la tienda y el total`() = runBlocking {
        servidor.enqueue(MockResponse().setBody(PAGOS))

        val pagina = repositorio.pagos(pagina = 2).getOrThrow()

        assertEquals("/api/v1/pagos?pagina=2", servidor.takeRequest().path)
        assertEquals(21, pagina.total)
        assertEquals(listOf(12, 9), pagina.pagos.map { it.id })
        assertEquals("Cafetería de la FIC", pagina.pagos[0].tienda)
        assertEquals("TA-2451", pagina.pagos[0].codigoPedido)
        // El monto llega como número o como texto y siempre queda como texto
        assertEquals("85.00", pagina.pagos[0].monto)
        assertEquals("40", pagina.pagos[1].monto)
        assertEquals("reembolsado", pagina.pagos[1].estado)
    }

    @Test
    fun `un error del servidor regresa failure`() = runBlocking {
        servidor.enqueue(
            MockResponse().setResponseCode(500)
                .setBody("""{"error":{"codigo":"ERROR","mensaje":"Algo falló."}}""")
        )

        assertEquals("Algo falló.", repositorio.pagos().exceptionOrNull()?.message)
    }

    private companion object {
        const val PAGOS = """
            {"datos":[
              {"id":12,"codigo_pedido":"TA-2451","tienda":"Cafetería de la FIC","monto":"85.00",
               "estado":"pagado","creado_en":"2026-11-09T11:21:00-06:00"},
              {"id":9,"codigo_pedido":"TA-2440","tienda":"Cafetería de la FIC","monto":40,
               "estado":"reembolsado","creado_en":"2026-11-08T09:05:00-06:00"}
            ],"meta":{"total":21}}
        """
    }
}
