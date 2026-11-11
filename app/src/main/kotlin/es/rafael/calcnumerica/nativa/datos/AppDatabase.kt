package es.rafael.calcnumerica.nativa.datos

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * La base de datos de la app (Room). El esquema de cada versión se exporta a `app/schemas/` y se comprueba con
 * `MigrationTestHelper` en las pruebas en dispositivo: cada versión nueva lleva su migración y su prueba (R11).
 *
 * - **v1** (fase 2B): variables, funciones y recientes, todas con `proyectoId` (siempre 1).
 * - **v2** (fase 2C): proyectos y ajustes. La migración crea «Proyecto 1» (id 1: lo que ya había) y lo deja activo.
 * - **v3** (fase 13A): las celdas del cuaderno de cada proyecto (tabla nueva, vacía al migrar).
 */
@Database(
    entities = [VariableEntidad::class, FuncionEntidad::class, RecienteEntidad::class, ProyectoEntidad::class, AjusteEntidad::class, CeldaCuadernoEntidad::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun variables(): VariablesDao
    abstract fun funciones(): FuncionesDao
    abstract fun recientes(): RecientesDao
    abstract fun proyectos(): ProyectosDao
    abstract fun ajustes(): AjustesDao
    abstract fun cuaderno(): CuadernoDao

    companion object {
        const val NOMBRE = "calculadora.db"
        const val NOMBRE_PROYECTO_INICIAL = "Proyecto 1"

        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `proyectos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nombre` TEXT NOT NULL, `modoAngulo` TEXT NOT NULL, `creado` INTEGER NOT NULL, `modificado` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `ajustes` (`clave` TEXT NOT NULL, `valor` TEXT NOT NULL, PRIMARY KEY(`clave`))")
                crearProyectoInicial(db)
            }
        }

        val MIGRACION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `cuaderno` (`proyectoId` INTEGER NOT NULL, `orden` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `texto` TEXT NOT NULL, PRIMARY KEY(`proyectoId`, `orden`))")
            }
        }

        val MIGRACIONES: Array<Migration> = arrayOf(MIGRACION_1_2, MIGRACION_2_3)

        /** El proyecto 1 («Proyecto 1», radianes) y su marca de activo: lo que ya hay tras migrar y lo que hay en una instalación nueva. */
        internal fun crearProyectoInicial(db: SupportSQLiteDatabase) {
            val ahora = System.currentTimeMillis()
            db.execSQL("INSERT INTO proyectos (id, nombre, modoAngulo, creado, modificado) VALUES ($PROYECTO_PREDETERMINADO, '$NOMBRE_PROYECTO_INICIAL', 'RADIANES', $ahora, $ahora)")
            db.execSQL("INSERT OR REPLACE INTO ajustes (clave, valor) VALUES ('${ClaveAjuste.PROYECTO_ACTIVO}', '$PROYECTO_PREDETERMINADO')")
        }

        /** Instalación nueva: crea el proyecto inicial. (Al migrar lo crea la migración.) */
        val AL_CREAR = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = crearProyectoInicial(db)
        }

        fun constructor(contexto: Context, nombre: String = NOMBRE): RoomDatabase.Builder<AppDatabase> =
            Room.databaseBuilder(contexto.applicationContext, AppDatabase::class.java, nombre)
                .addMigrations(*MIGRACIONES)
                .addCallback(AL_CREAR)

        fun abrir(contexto: Context): AppDatabase = constructor(contexto).build()
    }
}
