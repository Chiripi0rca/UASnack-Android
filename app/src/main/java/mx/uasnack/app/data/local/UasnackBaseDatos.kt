package mx.uasnack.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import mx.uasnack.app.data.local.bandeja.PedidoPendienteDao
import mx.uasnack.app.data.local.bandeja.PedidoPendienteEntity
import mx.uasnack.app.data.local.catalogo.CatalogoDao
import mx.uasnack.app.data.local.catalogo.ProductoEntity
import mx.uasnack.app.data.local.catalogo.TiendaEntity

// Base de datos local de la app (Room). Se crea una sola vez en UasnackApp.
//
// Cada entidad nueva se agrega a la lista de "entities" y sube "version" en 1.
//
// Versión 2 (#184): entra la bandeja de salida (pedidos_pendientes). Eso NO es caché: si se borra,
// se pierde el pedido que el alumno hizo sin señal. Por eso cada cambio de versión desde aquí lleva su
// Migration escrita a mano. fallbackToDestructiveMigration queda solo como red de seguridad para una
// versión sin migración (borraría todo, así que no debe pasar).
@Database(
    entities = [TiendaEntity::class, ProductoEntity::class, PedidoPendienteEntity::class],
    version = 2,
    exportSchema = false
)
abstract class UasnackBaseDatos : RoomDatabase() {

    abstract fun catalogoDao(): CatalogoDao

    abstract fun pedidoPendienteDao(): PedidoPendienteDao

    companion object {
        // 1 → 2: crea la tabla de la bandeja y deja intacta la caché del catálogo
        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pedidos_pendientes` (" +
                        "`clave` TEXT NOT NULL, `idTienda` INTEGER NOT NULL, `cuerpo` TEXT NOT NULL, " +
                        "`creadoEn` INTEGER NOT NULL, `estado` TEXT NOT NULL, `respuesta` TEXT, " +
                        "`error` TEXT, PRIMARY KEY(`clave`))"
                )
            }
        }

        fun crear(contexto: Context): UasnackBaseDatos =
            Room.databaseBuilder(contexto, UasnackBaseDatos::class.java, "uasnack.db")
                .addMigrations(MIGRACION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
