package mx.uasnack.app.ui.seguimiento

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

data class PasoSeguimiento(
    val titulo: String,
    val descripcion: String,
    val hora: String? = null,
    val completado: Boolean,
    val actual: Boolean = false
)

@Composable
fun PantallaSeguimiento(
    estadoActual: String,
    detalleEstado: String,
    pasos: List<PasoSeguimiento>,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Seguimiento de pedido",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = estadoActual,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = detalleEstado,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Text(
            text = "Línea de tiempo",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        if (pasos.isEmpty()) {
            Text(
                text = "Aún no hay actualizaciones de seguimiento disponibles.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                pasos.forEachIndexed { index, paso ->
                    val esUltimo = index == pasos.lastIndex
                    val colorPunto = when {
                        paso.actual -> MaterialTheme.colorScheme.primary
                        paso.completado -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    val colorLinea = if (paso.completado) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(28.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .background(color = colorPunto, shape = CircleShape)
                            )
                            if (!esUltimo) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(48.dp)
                                        .background(colorLinea)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = if (esUltimo) 0.dp else 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = paso.titulo,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (paso.actual || paso.completado) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                paso.hora?.takeIf { it.isNotBlank() }?.let { horaTexto ->
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = horaTexto,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = paso.descripcion,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PantallaSeguimientoPreview() {
    val pasosEjemplo = listOf(
        PasoSeguimiento(
            titulo = "Pedido confirmado",
            descripcion = "Recibimos tu pedido y se asignó a preparación.",
            hora = "10:15",
            completado = true,
            actual = false
        ),
        PasoSeguimiento(
            titulo = "En preparación",
            descripcion = "Tu pedido se está preparando para la franja seleccionada.",
            hora = "10:22",
            completado = false,
            actual = true
        ),
        PasoSeguimiento(
            titulo = "Listo para entrega o retiro",
            descripcion = "Te avisaremos cuando esté listo.",
            hora = null,
            completado = false,
            actual = false
        )
    )

    PantallaSeguimiento(
        estadoActual = "En preparación",
        detalleEstado = "Franja activa: 10:30 - 11:00",
        pasos = pasosEjemplo
    )
}