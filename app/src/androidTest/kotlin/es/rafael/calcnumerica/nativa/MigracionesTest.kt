package es.rafael.calcnumerica.nativa

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.nativa.datos.AlmacenRoom
import es.rafael.calcnumerica.nativa.datos.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * R11 de PLAN.md: cada versión nueva del esquema lleva su migración y su prueba. El esquema de cada versión se exporta a
 * `app/schemas/` (Room lo genera al compilar) y aquí se usa para crear la base de datos TAL COMO ESTABA en esa versión,
 * meterle datos y comprobar que la versión actual los lee. Con la versión 1 no hay migraciones todavía: se comprueba
 * que el esquema exportado es el que Room espera y que sus datos se leen. Al subir de versión: añadir aquí la prueba
 * de la migración N → N+1.
 */
@RunWith(AndroidJUnit4::class)
class MigracionesTest {
    private val nombre = "prueba-migracion.db"

    @get:Rule
    val ayudante = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun laVersion1SeCreaDesdeSuEsquemaExportadoYMigraALaVersion2ConSusDatos() = runBlocking {
        ayudante.createDatabase(nombre, 1).apply {
            execSQL("INSERT INTO variables (proyectoId, nombre, tipo, fuente, valorJson, orden) VALUES (1, 'a', 'VIVA', '3+4', NULL, 0)")
            execSQL("INSERT INTO funciones (proyectoId, nombre, parametros, cuerpo, orden) VALUES (1, 'f', 'x,y', 'x*y', 0)")
            execSQL("INSERT INTO recientes (proyectoId, id, valorJson, expresion, fijado, orden) VALUES (1, 4, '{\"v\":1,\"t\":\"E\",\"x\":\"4014000000000000\"}', '2.5*2', 1, 0)")
            close()
        }
        // 1 → 2: se comprueba contra el esquema exportado 2.json (tablas y columnas exactas)
        val migrada = ayudante.runMigrationsAndValidate(nombre, 2, true, *AppDatabase.MIGRACIONES)
        migrada.query("SELECT id, nombre, modoAngulo FROM proyectos").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals(1L, c.getLong(0))
            assertEquals("Proyecto 1", c.getString(1))
            assertEquals("RADIANES", c.getString(2))
        }
        migrada.query("SELECT valor FROM ajustes WHERE clave = 'proyecto_activo'").use { c ->
            c.moveToFirst()
            assertEquals("1", c.getString(0))
        }
        migrada.close()
        // y la base de datos real de la app lee lo de antes como el proyecto 1
        val db = AppDatabase.constructor(ApplicationProvider.getApplicationContext(), nombre).build()
        try {
            val almacen = AlmacenRoom(db)
            assertEquals(listOf(1L), almacen.proyectos().map { it.id })
            assertEquals(1L, almacen.proyectoActivo())
            assertEquals(
                listOf<DefinicionGuardada>(DefinicionGuardada.VariableViva("a", "3+4"), DefinicionGuardada.Funcion("f", listOf("x", "y"), "x*y")),
                almacen.cargarDefiniciones(1L),
            )
            assertEquals(listOf(4L), almacen.cargarRecientes(1L).map { it.id })
            assertTrue(almacen.cargarRecientes(1L).single().fijado)
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        }
    }

    @Test
    fun laVersion2SeCreaDesdeSuEsquemaExportado() {
        ayudante.createDatabase(nombre, 2).close()
        ayudante.runMigrationsAndValidate(nombre, 2, true).close()
        ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
    }
}
