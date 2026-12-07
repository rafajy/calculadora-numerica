package es.rafael.calcnumerica.nativa.datos

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * La base de datos en ordenador: las MISMAS tablas que en Android (versión 5), con el controlador SQLite incluido en la app (no hace falta
 * SQLite en el sistema). Una instalación de ordenador empieza siempre en la versión 5, así que no lleva las migraciones de Android.
 */
@Database(
    entities = [VariableEntidad::class, FuncionEntidad::class, RecienteEntidad::class, ProyectoEntidad::class, AjusteEntidad::class, CeldaCuadernoEntidad::class, ProgresoPracticaEntidad::class],
    version = 5,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun variables(): VariablesDao
    abstract fun funciones(): FuncionesDao
    abstract fun recientes(): RecientesDao
    abstract fun proyectos(): ProyectosDao
    abstract fun ajustes(): AjustesDao
    abstract fun cuaderno(): CuadernoDao
    abstract fun practicas(): PracticasDao

    companion object {
        const val NOMBRE = "calculadora.db"
        const val NOMBRE_PROYECTO_INICIAL = "Proyecto 1"

        /** Instalación nueva: el proyecto inicial («Proyecto 1», radianes, nivel Simple) y su marca de activo, como en Android. */
        private val AL_CREAR = object : Callback() {
            override fun onCreate(connection: SQLiteConnection) {
                val ahora = System.currentTimeMillis()
                connection.execSQL("INSERT INTO proyectos (id, nombre, modoAngulo, creado, modificado, nivel) VALUES ($PROYECTO_PREDETERMINADO, '$NOMBRE_PROYECTO_INICIAL', 'RADIANES', $ahora, $ahora, 'SIMPLE')")
                connection.execSQL("INSERT OR REPLACE INTO ajustes (clave, valor) VALUES ('${ClaveAjuste.PROYECTO_ACTIVO}', '$PROYECTO_PREDETERMINADO')")
            }
        }

        /** Abre (o crea) la base de datos en [archivo]. */
        fun abrir(archivo: File): AppDatabase =
            Room.databaseBuilder<AppDatabase>(name = archivo.absolutePath)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .addCallback(AL_CREAR)
                .build()
    }
}
