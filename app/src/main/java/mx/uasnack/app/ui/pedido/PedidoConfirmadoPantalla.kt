package mx.uasnack.app.ui.pedido

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.uasnack.app.ui.componentes.BotonPrincipal
import mx.uasnack.app.ui.componentes.formatearPrecio
import mx.uasnack.app.ui.tema.EstiloDatos

// Pantalla 10 · Pedido confirmado (#196).
// Propósito: dar certeza y el folio. Muestra confirmación visual, el folio en monoespaciada grande,
// la hora y la tienda de retiro, y una salida al inicio.
//
// Todo llega por la ruta desde Confirmación y pago (#195): la consulta del pedido
// (GET /pedidos/{codigo}) entra hasta el Sprint 5.
//   horaInicio / horaFin → "11:30" y "11:40"; null en "voy saliendo"
//   tienda               → nombre de la tienda, o null si no estaba en la caché
//   total                → "85.00" tal como lo calculó el servidor, o null
@Composable
fun PedidoConfirmadoPantalla(
    codigoPedido: String,
    horaInicio: String?,
    horaFin: String?,
    tienda: String?,
    total: String?,
    alIrAlInicio: () -> Unit
) {
    // El pedido ya está pagado: "atrás" no regresa al pago, lleva al inicio.
    BackHandler(onBack = alIrAlInicio)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(16.dp))

        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )

        Text(
            text = "¡Pedido confirmado!",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Ya pagaste. Muestra este folio cuando pases por tu pedido.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        // El folio: lo más importante de la pantalla, en monoespaciada grande.
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Tu folio",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = codigoPedido,
                    style = EstiloDatos.copy(fontSize = 40.sp, lineHeight = 48.sp),
                    color = MaterialTheme.colorScheme.primary,
                    // TalkBack lo lee letra por letra para que se entienda
                    modifier = Modifier.semantics {
                        contentDescription = "Folio ${codigoPedido.toList().joinToString(" ")}"
                    }
                )
            }
        }

        // Hora, tienda y total
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Dato(
                    titulo = "Cuándo recoger",
                    valor = textoDeRetiro(horaInicio, horaFin),
                    esDato = horaInicio != null
                )

                if (tienda != null) {
                    HorizontalDivider()
                    Dato(titulo = "Dónde", valor = tienda)
                }

                val totalTexto = total?.toBigDecimalOrNull()?.let { formatearPrecio(it) }
                if (totalTexto != null) {
                    HorizontalDivider()
                    Dato(titulo = "Total pagado", valor = totalTexto, esDato = true)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        BotonPrincipal(
            texto = "Volver al inicio",
            alPulsar = alIrAlInicio
        )
    }
}

@Composable
private fun Dato(titulo: String, valor: String, esDato: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = valor,
            style = if (esDato) EstiloDatos else MaterialTheme.typography.bodyLarge
        )
    }
}

// "Entre 11:30 y 11:40" con franja; en "voy saliendo" no hay hora fija.
internal fun textoDeRetiro(horaInicio: String?, horaFin: String?): String = when {
    horaInicio == null -> "Voy saliendo: queda en espera y entra a cocina cuando avises que vas saliendo"
    horaFin == null -> "A partir de las $horaInicio"
    else -> "Entre $horaInicio y $horaFin"
}
