package mx.uasnack.app.ui.pedido

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Texto de "Cuándo recoger" en Pedido confirmado (#196)
class PedidoConfirmadoTest {

    @Test
    fun `con franja dice entre que horas pasar`() {
        assertEquals("Entre 11:30 y 11:40", textoDeRetiro("11:30", "11:40"))
    }

    @Test
    fun `en voy saliendo no hay hora fija`() {
        assertTrue(textoDeRetiro(null, null).startsWith("Voy saliendo"))
    }
}
