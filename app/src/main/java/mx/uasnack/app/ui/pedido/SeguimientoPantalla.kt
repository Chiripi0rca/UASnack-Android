package mx.uasnack.app.ui.pedido

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mx.uasnack.app.domain.modelo.EstadoPedido
import mx.uasnack.app.domain.modelo.PedidoSeguimiento
import mx.uasnack.app.ui.componentes.formatearPrecio
import mx.uasnack.app.ui.tema.EstiloDatos

// Pantalla 11 · Seguimiento (#81, HU-12). Tarjeta de estado con su color (Anexo B.3), el tiempo de
// retiro y la línea de tiempo. Se actualiza sola por el canal pedido.{codigo}; al volver a la
// pantalla (onResume) también se recarga, por si se perdió un aviso.
// #97: el botón "Cancelar pedido" va debajo, solo mientras la tienda no lo acepta.
@Composable
fun SeguimientoPantalla(
    viewModel: SeguimientoViewModel = viewModel(factory = SeguimientoViewModel.Fabrica)
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()

    // CA-03: al volver a la app (o a esta pantalla) se pide el estado real
    LifecycleResumeEffect(Unit) {
        viewModel.recargar()
        onPauseOrDispose { }
    }

    val pedido = estado.pedido
    when {
        pedido != null -> ContenidoSeguimiento(
            pedido = pedido,
            estado = estado,
            alReintentar = viewModel::recargar,
            // #97: cancelar mientras la tienda no lo acepta
            accionesExtra = {
                AccionCancelar(
                    pedido = pedido,
                    estado = estado,
                    alPedir = viewModel::pedirCancelacion,
                    alConfirmar = viewModel::cancelar,
                    alDescartar = viewModel::descartarCancelacion
                )
            }
        )
        estado.cargando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        else -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(estado.error ?: "No pudimos cargar tu pedido.", textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = viewModel::recargar) { Text("Reintentar") }
        }
    }
}

@Composable
private fun ContenidoSeguimiento(
    pedido: PedidoSeguimiento,
    estado: SeguimientoUiState,
    alReintentar: () -> Unit,
    accionesExtra: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(pedido.tienda, style = MaterialTheme.typography.titleMedium)
                Text(
                    pedido.codigoPedido,
                    style = EstiloDatos.copy(fontSize = 24.sp, lineHeight = 32.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IndicadorEnVivo(enVivo = estado.enVivo || pedido.estado.terminado)
        }

        TarjetaEstado(pedido)

        if (estado.error != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "No se pudo actualizar: ${estado.error}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = alReintentar) { Text("Reintentar") }
            }
        }

        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                pasosDe(pedido).forEach { paso -> PasoLinea(paso) }
            }
        }

        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                pedido.lineas.forEach { linea ->
                    Row {
                        Text("${linea.cantidad}×", style = EstiloDatos, modifier = Modifier.padding(end = 8.dp))
                        Text(linea.producto, modifier = Modifier.weight(1f))
                        Text(precio(linea.subtotal), style = EstiloDatos)
                    }
                }
                HorizontalDivider()
                Row {
                    Text("Total", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(precio(pedido.total), style = EstiloDatos)
                }
            }
        }

        accionesExtra()
    }
}

// La tarjeta grande: el color dice el estado de un vistazo (B.3). LISTO es la única con primario lleno.
@Composable
private fun TarjetaEstado(pedido: PedidoSeguimiento) {
    val (fondo, texto) = coloresDe(pedido.estado, MaterialTheme.colorScheme)
    val (titulo, mensaje) = textoDeEstado(pedido)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            // TalkBack anuncia el cambio de estado sin que el alumno toque nada
            .semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = fondo, contentColor = texto)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(titulo, style = MaterialTheme.typography.headlineSmall)
            Text(mensaje, style = MaterialTheme.typography.bodyLarge)
            textoDeTiempo(pedido)?.let { Text(it, style = EstiloDatos) }
        }
    }
}

@Composable
private fun PasoLinea(paso: PasoSeguimiento) {
    val esquema = MaterialTheme.colorScheme
    val color = when {
        paso.fallido -> esquema.error
        paso.hecho -> esquema.primary
        else -> esquema.outlineVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).background(color, CircleShape))
        Text(
            paso.titulo,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            color = if (paso.hecho) esquema.onSurface else esquema.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge
        )
        paso.hora?.let { Text(it, style = EstiloDatos, color = esquema.onSurfaceVariant) }
    }
}

@Composable
private fun IndicadorEnVivo(enVivo: Boolean) {
    val esquema = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(if (enVivo) esquema.primary else esquema.outline, CircleShape))
        Text(
            if (enVivo) "En vivo" else "Sin conexión en vivo",
            style = MaterialTheme.typography.labelMedium,
            color = esquema.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

// #97 (HU-16): "Cancelar pedido" solo si el servidor dice que todavía se puede (puede_cancelar).
// Antes de cancelar se confirma: es una acción que no se deshace.
@Composable
private fun AccionCancelar(
    pedido: PedidoSeguimiento,
    estado: SeguimientoUiState,
    alPedir: () -> Unit,
    alConfirmar: () -> Unit,
    alDescartar: () -> Unit
) {
    estado.errorAlCancelar?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    if (!pedido.puedeCancelar) return

    OutlinedButton(
        onClick = alPedir,
        enabled = !estado.cancelando,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
    ) {
        Text(if (estado.cancelando) "Cancelando…" else "Cancelar pedido")
    }
    Text(
        "Puedes cancelar sin penalización hasta que la tienda acepte tu pedido.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (estado.confirmandoCancelacion) {
        AlertDialog(
            onDismissRequest = { if (!estado.cancelando) alDescartar() },
            title = { Text("¿Cancelar tu pedido?") },
            text = { Text("Te devolvemos ${precio(pedido.total)} a la misma tarjeta. No tiene penalización.") },
            confirmButton = {
                TextButton(onClick = alConfirmar, enabled = !estado.cancelando) {
                    Text(if (estado.cancelando) "Cancelando…" else "Sí, cancelar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = alDescartar, enabled = !estado.cancelando) { Text("No, conservarlo") }
            }
        )
    }
}

// Colores por estado (Anexo B.3), los mismos del panel
internal fun coloresDe(estado: EstadoPedido, esquema: ColorScheme): Pair<Color, Color> = when (estado) {
    EstadoPedido.ACEPTADO -> esquema.secondaryContainer to esquema.onSecondaryContainer
    EstadoPedido.EN_PREPARACION -> esquema.tertiaryContainer to esquema.onTertiaryContainer
    EstadoPedido.LISTO -> esquema.primary to esquema.onPrimary
    EstadoPedido.ENTREGADO -> esquema.primaryContainer to esquema.onPrimaryContainer
    EstadoPedido.RECHAZADO, EstadoPedido.NO_RECOGIDO -> esquema.errorContainer to esquema.onErrorContainer
    EstadoPedido.CANCELADO_POR_USUARIO, EstadoPedido.CANCELADO_SIN_PAGO ->
        esquema.surfaceContainer to esquema.onSurfaceVariant
    else -> esquema.surfaceContainer to esquema.onSurface
}

private fun precio(texto: String) = texto.toBigDecimalOrNull()?.let { formatearPrecio(it) } ?: texto
