package mx.uasnack.app.data.local.bandeja

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import mx.uasnack.app.UasnackApp
import java.util.concurrent.TimeUnit

// Bandeja de salida (#184): manda los pedidos que el alumno confirmó sin señal.
//
// WorkManager solo lo corre cuando HAY red (NetworkType.CONNECTED) y lo vuelve a intentar si regresa
// retry(), aunque la app se haya cerrado o el teléfono se reinicie. Lo que se manda y cómo se decide
// qué hacer con cada respuesta vive en PedidoRepository.enviarPendientes().
class EnviarBandejaWorker(
    contexto: Context,
    parametros: WorkerParameters
) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val repositorio = (applicationContext as UasnackApp).pedidoRepository
        return if (repositorio.enviarPendientes()) Result.success() else Result.retry()
    }

    companion object {
        private const val NOMBRE = "bandeja-de-salida"

        // Lo llama PedidoRepository al guardar un pedido en la bandeja.
        // APPEND_OR_REPLACE: si ya hay un envío corriendo, este va después y recoge el pedido nuevo.
        fun programar(contexto: Context) {
            val trabajo = OneTimeWorkRequestBuilder<EnviarBandejaWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(contexto)
                .enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.APPEND_OR_REPLACE, trabajo)
        }
    }
}
