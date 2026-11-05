package es.rafael.calcnumerica.nativa.datos

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * La base de datos de la app (Room). El esquema de cada versión se exporta a `app/schemas/` y se comprueba con
 * `MigrationTestHelper` en las pruebas en dispositivo: cada versión nueva lleva su migración y su prueba (R11).
 */
@Database(
    entities = [VariableEntidad::class, FuncionEntidad::class, RecienteEntidad::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun variables(): VariablesDao
    abstract fun funciones(): FuncionesDao
    abstract fun recientes(): RecientesDao

    companion object {
        const val NOMBRE = "calculadora.db"

        fun abrir(contexto: Context): AppDatabase = Room.databaseBuilder(contexto.applicationContext, AppDatabase::class.java, NOMBRE).build()
    }
}
