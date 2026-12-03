package mx.uasnack.app.ui.pagos

import mx.uasnack.app.domain.modelo.Pago
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

// Cómo se presenta cada renglón del Historial de pagos (#72)
class FormatoHistorialTest {

    private fun pago(estado: String, tienda: String? = "Cafetería de la FIC") = Pago(
        id = 1,
        codigoPedido = "TA-2451",
        tienda = tienda,
        monto = "85.00",
        estado = estado,
        creadoEn = "2026-11-09T11:21:00-06:00"
    )

    @Test
    fun `un cobro sale con signo menos y un reembolso con signo mas`() {
        assertTrue(importeConSigno(pago("pagado")).startsWith("−"))
        assertTrue(importeConSigno(pago("pagado")).contains("85.00"))
        assertTrue(importeConSigno(pago("reembolsado")).startsWith("+"))
    }

    @Test
    fun `un cobro que fallo no lleva signo`() {
        val importe = importeConSigno(pago("fallido"))
        assertTrue(importe.first().isLetterOrDigit() || importe.first() == '$')
        assertEquals(TipoPago.FALLIDO, tipoDePago("fallido"))
        assertEquals("No se cobró", etiquetaDePago(TipoPago.FALLIDO))
    }

    @Test
    fun `el concepto lleva tienda y folio`() {
        assertEquals("Cafetería de la FIC · TA-2451", conceptoDePago(pago("pagado")))
        assertEquals("TA-2451", conceptoDePago(pago("pagado", tienda = null)))
    }

    @Test
    fun `la fecha se muestra en la hora del telefono`() {
        assertEquals("9 nov 2026, 11:21", formatearFechaPago("2026-11-09T11:21:00-06:00", ZoneId.of("-06:00")))
    }

    @Test
    fun `una fecha que no se entiende se muestra tal cual`() {
        assertEquals("ayer", formatearFechaPago("ayer"))
    }
}
