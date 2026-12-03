package mx.uasnack.app.data.local.bandeja

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// Bandeja de salida (#184): un pedido que el alumno confirmó sin señal.
//
// Se guarda con SU clave de idempotencia. EnviarBandejaWorker lo reenvía con esa misma clave cuando
// vuelve la conexión: si el primer intento sí había llegado al servidor, el servidor regresa el MISMO
// pedido (200) en lugar de crear otro, así que nunca hay pedido ni cobro doble (HU-11).
//
// A diferencia del catálogo, esto NO es caché: si se borra, se pierde el pedido del alumno.
@Entity(tableName = "pedidos_pendientes")
data class PedidoPendienteEntity(
    // La Idempotency-Key con la que se intentó crear
    @PrimaryKey val clave: String,
    val idTienda: Int,
    // El cuerpo de POST /pedidos (CrearPedidoRequest) en JSON, tal cual se mandó
    val cuerpo: String,
    // Cuándo se guardó, en milisegundos. Los viejos se borran (ver PedidoRepository).
    val creadoEn: Long,
    // pendiente → todavía no llega al servidor; enviado → ya se creó; rechazado → el servidor no lo aceptó
    val estado: String = PENDIENTE,
    // Con "enviado": la respuesta de POST /pedidos (PedidoCreadoDto) en JSON, para abrir el pago
    val respuesta: String? = null,
    // Con "rechazado": el mensaje del servidor (sin existencias, franja llena…)
    val error: String? = null
) {
    companion object {
        const val PENDIENTE = "pendiente"
        const val ENVIADO = "enviado"
        const val RECHAZADO = "rechazado"
    }
}

@Dao
interface PedidoPendienteDao {

    // IGNORE: si el alumno vuelve a tocar "Confirmar" sin señal, la misma clave no se duplica
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun guardar(pedido: PedidoPendienteEntity)

    // Los que el Worker tiene que mandar, del más viejo al más nuevo
    @Query("SELECT * FROM pedidos_pendientes WHERE estado = 'pendiente' ORDER BY creadoEn")
    suspend fun pendientes(): List<PedidoPendienteEntity>

    // Para que Confirmación y pago se entere cuando el Worker lo mandó
    @Query("SELECT * FROM pedidos_pendientes WHERE clave = :clave")
    fun observar(clave: String): Flow<PedidoPendienteEntity?>

    @Query("UPDATE pedidos_pendientes SET estado = 'enviado', respuesta = :respuesta WHERE clave = :clave")
    suspend fun marcarEnviado(clave: String, respuesta: String)

    @Query("UPDATE pedidos_pendientes SET estado = 'rechazado', error = :error WHERE clave = :clave")
    suspend fun marcarRechazado(clave: String, error: String)

    @Query("DELETE FROM pedidos_pendientes WHERE clave = :clave")
    suspend fun borrar(clave: String)

    @Query("DELETE FROM pedidos_pendientes WHERE creadoEn < :antesDe")
    suspend fun borrarAnterioresA(antesDe: Long)
}
