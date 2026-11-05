package es.rafael.calcnumerica.nativa

import androidx.room.Room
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
    fun laVersion1SeCreaDesdeSuEsquemaExportadoYSusDatosSeLeen() = runBlocking {
        ayudante.createDatabase(nombre, 1).apply {
            execSQL("INSERT INTO variables (proyectoId, nombre, tipo, fuente, valorJson, orden) VALUES (1, 'a', 'VIVA', '3+4', NULL, 0)")
            execSQL("INSERT INTO funciones (proyectoId, nombre, parametros, cuerpo, orden) VALUES (1, 'f', 'x,y', 'x*y', 0)")
            close()
        }
        // se abre con la versión actual de la base de datos (sin migraciones: sigue siendo la 1)
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, nombre).build()
        try {
            ayudante.runMigrationsAndValidate(nombre, 1, true)
            assertEquals(
                listOf<DefinicionGuardada>(DefinicionGuardada.VariableViva("a", "3+4"), DefinicionGuardada.Funcion("f", listOf("x", "y"), "x*y")),
                AlmacenRoom(db).cargarDefiniciones(),
            )
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        }
    }
}
