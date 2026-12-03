package mx.uasnack.app.ui.pagos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mx.uasnack.app.domain.modelo.Pago
import mx.uasnack.app.ui.componentes.formatearPrecio
import mx.uasnack.app.ui.tema.EstiloDatos
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Pantalla 14 · Historial de pagos (#72, HU-09).
// Que un cobro o un reembolso nunca sea un misterio: lista del más reciente al más antiguo, cada uno
// con ícono, concepto (tienda y folio), fecha e importe con signo y color.
// Desde aquí se llega a Métodos de pago (#191).
@Composable
fun HistorialPagosPantalla(
    alIrAMetodosPago: () -> Unit,
    viewModel: HistorialPagosViewModel = viewModel(factory = HistorialPagosViewModel.Fabrica)
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Pagos",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = alIrAMetodosPago) {
                Icon(Icons.Outlined.CreditCard, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Mis tarjetas", modifier = Modifier.padding(start = 6.dp))
            }
        }

        when {
            estado.cargando -> Centro { CircularProgressIndicator() }

            estado.error != null -> Centro {
                Text(
                    text = estado.error.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                TextButton(onClick = viewModel::recargar) { Text("Reintentar") }
            }

            estado.pagos.isEmpty() -> Centro {
                Text("Todavía no tienes pagos", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Aquí verás cada cobro y cada reembolso de tus pedidos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            else -> ListaDePagos(
                estado = estado,
                alLlegarAlFinal = viewModel::cargarMas
            )
        }
    }
}

@Composable
private fun ListaDePagos(
    estado: EstadoHistorialPagosUi,
    alLlegarAlFinal: () -> Unit
) {
    val lista = rememberLazyListState()

    // Faltan 3 renglones o menos para el final: se pide la siguiente página
    val cercaDelFinal by remember {
        derivedStateOf {
            val ultimoVisible = lista.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            ultimoVisible >= lista.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(cercaDelFinal, estado.pagos.size) {
        if (cercaDelFinal) alLlegarAlFinal()
    }

    LazyColumn(
        state = lista,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        items(estado.pagos, key = { it.id }) { pago ->
            RenglonPago(pago)
            HorizontalDivider()
        }

        when {
            estado.cargandoMas -> item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }

            estado.errorAlCargarMas != null -> item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = estado.errorAlCargarMas,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    TextButton(onClick = alLlegarAlFinal) { Text("Reintentar") }
                }
            }
        }
    }
}

@Composable
private fun RenglonPago(pago: Pago) {
    val tipo = tipoDePago(pago.estado)
    val (icono, colorIcono) = when (tipo) {
        TipoPago.COBRO -> Icons.Outlined.CreditCard to MaterialTheme.colorScheme.onSurface
        TipoPago.REEMBOLSO -> Icons.AutoMirrored.Outlined.Undo to MaterialTheme.colorScheme.primary
        TipoPago.FALLIDO -> Icons.Outlined.ErrorOutline to MaterialTheme.colorScheme.error
    }
    val colorImporte: Color = when (tipo) {
        TipoPago.COBRO -> MaterialTheme.colorScheme.onSurface
        TipoPago.REEMBOLSO -> MaterialTheme.colorScheme.primary
        TipoPago.FALLIDO -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icono, contentDescription = null, tint = colorIcono)

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = conceptoDePago(pago),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = listOfNotNull(etiquetaDePago(tipo), formatearFechaPago(pago.creadoEn))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text(
            text = importeConSigno(pago),
            style = EstiloDatos,
            color = colorImporte,
            // Un cobro que falló no se cobró: el importe sale tachado
            textDecoration = if (tipo == TipoPago.FALLIDO) TextDecoration.LineThrough else null
        )
    }
}

@Composable
private fun Centro(contenido: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        contenido()
    }
}

// --- Cómo se presenta cada pago. Funciones sueltas para poder probarlas sin Compose. ---

internal enum class TipoPago { COBRO, REEMBOLSO, FALLIDO }

internal fun tipoDePago(estado: String): TipoPago = when (estado) {
    "reembolsado" -> TipoPago.REEMBOLSO
    "fallido" -> TipoPago.FALLIDO
    else -> TipoPago.COBRO
}

// "Cafetería de la FIC · TA-2451"; sin tienda, solo el folio
internal fun conceptoDePago(pago: Pago): String =
    listOfNotNull(pago.tienda?.takeIf { it.isNotBlank() }, pago.codigoPedido).joinToString(" · ")

internal fun etiquetaDePago(tipo: TipoPago): String = when (tipo) {
    TipoPago.COBRO -> "Cobro"
    TipoPago.REEMBOLSO -> "Reembolso"
    TipoPago.FALLIDO -> "No se cobró"
}

// Cobro: "−$85.00" (sale dinero). Reembolso: "+$85.00" (regresa). Fallido: sin signo.
internal fun importeConSigno(pago: Pago): String {
    val monto = pago.monto.toBigDecimalOrNull()?.let { formatearPrecio(it) } ?: pago.monto
    return when (tipoDePago(pago.estado)) {
        TipoPago.COBRO -> "−$monto"
        TipoPago.REEMBOLSO -> "+$monto"
        TipoPago.FALLIDO -> monto
    }
}

private val FORMATO_FECHA: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("es-MX"))

// "2026-11-09T11:21:00-06:00" → "9 nov 2026, 11:21" en la hora del teléfono.
// Si llega en otro formato, se muestra tal cual en lugar de tronar.
internal fun formatearFechaPago(iso: String, zona: ZoneId = ZoneId.systemDefault()): String =
    runCatching {
        OffsetDateTime.parse(iso).atZoneSameInstant(zona).format(FORMATO_FECHA).replace(".", "")
    }.getOrDefault(iso)
