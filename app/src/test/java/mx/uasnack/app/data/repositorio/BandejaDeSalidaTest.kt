package mx.uasnack.app.data.repositorio

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import mx.uasnack.app.data.local.bandeja.PedidoPendienteDao
import mx.uasnack.app.data.local.bandeja.PedidoPendienteEntity
import mx.uasnack.app.data.red.ErrorApi
import mx.uasnack.app.data.red.ModuloRed
import mx.uasnack.app.data.red.dto.CrearPedidoRequest
import mx.uasnack.app.data.red.dto.FranjaPedidoRequest
import mx.uasnack.app.data.red.dto.LineaPedidoRequest
import mx.uasnack.app.domain.modelo.EnvioDeBandeja
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ServerSocket

// Bandeja de salida (#184): un pedido hecho sin señal no se pierde y se manda después con SU clave.
class BandejaDeSalidaTest {

    private lateinit var servidor: MockWebServer
    private lateinit var bandeja: BandejaFalsa
    private var envioProgramado = 0
    private var reloj = 1_000_000L

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        bandeja = BandejaFalsa()
    }

    @After
    fun terminar() {
        servidor.shutdown()
    }

    // Repositorio que apunta a un puerto donde no escucha nadie: así se ve "sin señal"
    private fun repositorioSinSenal(): PedidoRepository {
        val puertoLibre = ServerSocket(0).use { it.localPort }
        return repositorio("http://127.0.0.1:$puertoLibre/api/v1/")
    }

    private fun repositorioConSenal() = repositorio(servidor.url("/api/v1/").toString())

    private fun repositorio(url: String) = PedidoRepository(
        api = ModuloRed.crearApiService(tokenActual = { "1|abc" }, alVencerSesion = {}, urlBase = url),
        bandeja = bandeja,
        programarEnvio = { envioProgramado++ },
        ahora = { reloj }
    )

    @Test
    fun `sin senal el pedido se guarda en la bandeja y se programa el envio`() = runBlocking {
        val resultado = repositorioSinSenal().crear(PEDIDO, idempotencyKey = "clave-1")

        assertEquals(ErrorApi.EN_BANDEJA, (resultado.exceptionOrNull() as ErrorApi).codigo)
        val guardado = bandeja.filas.value.getValue("clave-1")
        assertEquals(PedidoPendienteEntity.PENDIENTE, guardado.estado)
        assertEquals(3, guardado.idTienda)
        assertEquals(PEDIDO, ModuloRed.json.decodeFromString(CrearPedidoRequest.serializer(), guardado.cuerpo))
        assertEquals(1, envioProgramado)
    }

    @Test
    fun `al volver la senal se manda con la misma clave y queda listo para pagar`() = runBlocking {
        repositorioSinSenal().crear(PEDIDO, idempotencyKey = "clave-1")
        servidor.enqueue(MockResponse().setResponseCode(201).setBody(PEDIDO_CREADO))

        val repositorio = repositorioConSenal()
        assertTrue(repositorio.enviarPendientes())

        // La MISMA clave: si el primer intento sí había llegado, el servidor regresa ese pedido
        assertEquals("clave-1", servidor.takeRequest().getHeader("Idempotency-Key"))
        val envio = repositorio.observarEnvio("clave-1").first() as EnvioDeBandeja.Enviado
        assertEquals("TA-2451", envio.pedido.codigoPedido)
        assertEquals("pi_1_secret", envio.pedido.clientSecret)
    }

    @Test
    fun `si sigue sin senal pide reintentar y el pedido sigue pendiente`() = runBlocking {
        val repositorio = repositorioSinSenal()
        repositorio.crear(PEDIDO, idempotencyKey = "clave-1")

        assertFalse(repositorio.enviarPendientes())
        assertEquals(EnvioDeBandeja.Pendiente, repositorio.observarEnvio("clave-1").first())
    }

    @Test
    fun `si el servidor lo rechaza no se reintenta y se guarda su mensaje`() = runBlocking {
        repositorioSinSenal().crear(PEDIDO, idempotencyKey = "clave-1")
        servidor.enqueue(
            MockResponse().setResponseCode(409)
                .setBody("""{"error":{"codigo":"FRANJA_LLENA","mensaje":"Esa franja ya se llenó."}}""")
        )

        val repositorio = repositorioConSenal()
        assertTrue(repositorio.enviarPendientes())
        assertEquals(EnvioDeBandeja.Rechazado("Esa franja ya se llenó."), repositorio.observarEnvio("clave-1").first())
    }

    @Test
    fun `si el servidor falla se reintenta despues`() = runBlocking {
        repositorioSinSenal().crear(PEDIDO, idempotencyKey = "clave-1")
        servidor.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":{"codigo":"X","mensaje":"Caído"}}"""))

        assertFalse(repositorioConSenal().enviarPendientes())
        assertEquals(PedidoPendienteEntity.PENDIENTE, bandeja.filas.value.getValue("clave-1").estado)
    }

    @Test
    fun `con senal el pedido se crea directo y sale de la bandeja`() = runBlocking {
        val repositorio = repositorioSinSenal()
        repositorio.crear(PEDIDO, idempotencyKey = "clave-1")
        servidor.enqueue(MockResponse().setResponseCode(201).setBody(PEDIDO_CREADO))

        // El alumno toca "Reintentar ahora" y ya hay señal
        assertTrue(repositorioConSenal().crear(PEDIDO, idempotencyKey = "clave-1").isSuccess)
        assertNull(bandeja.filas.value["clave-1"])
    }

    @Test
    fun `los pedidos de hace mas de un dia se borran sin mandarse`() = runBlocking {
        repositorioSinSenal().crear(PEDIDO, idempotencyKey = "clave-1")
        reloj += 25 * 60 * 60 * 1000L

        assertTrue(repositorioConSenal().enviarPendientes())
        assertEquals(0, servidor.requestCount)
        assertNull(bandeja.filas.value["clave-1"])
    }

    @Test
    fun `sin bandeja el error sin senal llega tal cual`() = runBlocking {
        val puertoLibre = ServerSocket(0).use { it.localPort }
        val api = ModuloRed.crearApiService(tokenActual = { null }, alVencerSesion = {}, urlBase = "http://127.0.0.1:$puertoLibre/api/v1/")

        val resultado = PedidoRepository(api).crear(PEDIDO, idempotencyKey = "clave-1")

        assertEquals(ErrorApi.SIN_CONEXION, (resultado.exceptionOrNull() as ErrorApi).codigo)
    }

    // La tabla de Room, en memoria
    private class BandejaFalsa : PedidoPendienteDao {
        val filas = MutableStateFlow<Map<String, PedidoPendienteEntity>>(emptyMap())

        override suspend fun guardar(pedido: PedidoPendienteEntity) {
            if (pedido.clave !in filas.value) filas.value = filas.value + (pedido.clave to pedido)
        }

        override suspend fun pendientes() =
            filas.value.values.filter { it.estado == PedidoPendienteEntity.PENDIENTE }.sortedBy { it.creadoEn }

        override fun observar(clave: String): Flow<PedidoPendienteEntity?> = filas.map { it[clave] }

        override suspend fun marcarEnviado(clave: String, respuesta: String) = cambiar(clave) {
            it.copy(estado = PedidoPendienteEntity.ENVIADO, respuesta = respuesta)
        }

        override suspend fun marcarRechazado(clave: String, error: String) = cambiar(clave) {
            it.copy(estado = PedidoPendienteEntity.RECHAZADO, error = error)
        }

        override suspend fun borrar(clave: String) {
            filas.value = filas.value - clave
        }

        override suspend fun borrarAnterioresA(antesDe: Long) {
            filas.value = filas.value.filterValues { it.creadoEn >= antesDe }
        }

        private fun cambiar(clave: String, cambio: (PedidoPendienteEntity) -> PedidoPendienteEntity) {
            filas.value[clave]?.let { filas.value = filas.value + (clave to cambio(it)) }
        }
    }

    private companion object {
        val PEDIDO = CrearPedidoRequest(
            idTienda = 3,
            modoRetiro = "franja",
            franja = FranjaPedidoRequest(fecha = "2026-11-09", inicio = "11:30"),
            lineas = listOf(LineaPedidoRequest(idProducto = 7, cantidad = 2))
        )

        const val PEDIDO_CREADO = """
            {"datos":{"codigo_pedido":"TA-2451","estado":"pendiente_pago","total":"85.00",
             "franja_inicio":"11:30","franja_fin":"11:40",
             "pago":{"client_secret":"pi_1_secret","stripe_account":"acct_1"}}}
        """
    }
}
