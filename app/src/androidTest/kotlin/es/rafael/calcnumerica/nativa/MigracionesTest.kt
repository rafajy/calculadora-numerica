package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.datos.FilaProgreso
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.nativa.datos.AlmacenRoom
import es.rafael.calcnumerica.nativa.datos.CeldaGuardada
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
 * de la migración N → N+1 (de la 1 → 2 a la 4 → 5) y una más que va de la PRIMERA versión a la última de una vez (lo que le pasa a quien
 * actualiza desde la fase 2B).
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

    @Test
    fun laVersion2MigraALaVersion3ConSusDatosYUnCuadernoVacio() = runBlocking {
        ayudante.createDatabase(nombre, 2).apply {
            execSQL("INSERT INTO proyectos (id, nombre, modoAngulo, creado, modificado) VALUES (1, 'Proyecto 1', 'GRADOS', 0, 0)")
            execSQL("INSERT INTO ajustes (clave, valor) VALUES ('proyecto_activo', '1')")
            execSQL("INSERT INTO variables (proyectoId, nombre, tipo, fuente, valorJson, orden) VALUES (1, 'a', 'VIVA', '3+4', NULL, 0)")
            close()
        }
        // 2 → 3: contra el esquema exportado 3.json (la tabla del cuaderno)
        ayudante.runMigrationsAndValidate(nombre, 3, true, *AppDatabase.MIGRACIONES).close()
        val db = AppDatabase.constructor(ApplicationProvider.getApplicationContext(), nombre).build()
        try {
            val almacen = AlmacenRoom(db)
            assertEquals(listOf<DefinicionGuardada>(DefinicionGuardada.VariableViva("a", "3+4")), almacen.cargarDefiniciones(1L))
            assertTrue(almacen.cargarCuaderno(1L).isEmpty())
            val celdas = listOf(CeldaGuardada(TipoCelda.NOTA, "título ñ"), CeldaGuardada(TipoCelda.EXPRESION, "b = a*2"))
            almacen.guardarCuaderno(1L, celdas)
            assertEquals(celdas, almacen.cargarCuaderno(1L))
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        }
    }

    @Test
    fun laVersion3MigraALaVersion4ConSusDatosYSinProgresoDePracticas() = runBlocking {
        ayudante.createDatabase(nombre, 3).apply {
            execSQL("INSERT INTO proyectos (id, nombre, modoAngulo, creado, modificado) VALUES (1, 'Proyecto 1', 'RADIANES', 0, 0)")
            execSQL("INSERT INTO ajustes (clave, valor) VALUES ('proyecto_activo', '1')")
            execSQL("INSERT INTO cuaderno (proyectoId, orden, tipo, texto) VALUES (1, 0, 'NOTA', 'hola')")
            close()
        }
        // 3 → 4: contra el esquema exportado 4.json (la tabla del progreso de las prácticas)
        ayudante.runMigrationsAndValidate(nombre, 4, true, *AppDatabase.MIGRACIONES).close()
        val db = AppDatabase.constructor(ApplicationProvider.getApplicationContext(), nombre).build()
        try {
            val almacen = AlmacenRoom(db)
            assertEquals(listOf(CeldaGuardada(TipoCelda.NOTA, "hola")), almacen.cargarCuaderno(1L))
            assertTrue(almacen.cargarProgreso(1L, "v1|1").isEmpty())
            val fila = FilaProgreso(0, 1, "1,5", correcta = true, intentos = 2, momento = 7)
            almacen.guardarProgreso(1L, "v1|1", fila)
            almacen.guardarProgreso(1L, "v1|1", FilaProgreso(0, -1, pistas = 2))
            assertEquals(listOf(FilaProgreso(0, -1, pistas = 2), fila), almacen.cargarProgreso(1L, "v1|1"))
            assertEquals(setOf("v1|1"), almacen.progresoDelProyecto(1L).keys)
            // borrar el proyecto borra su progreso
            almacen.borrarProyecto(1L)
            assertTrue(almacen.cargarProgreso(1L, "v1|1").isEmpty())
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        }
    }

    @Test
    fun laVersion4MigraALaVersion5YLosProyectosQueYaHabiaQuedanEnAvanzado() = runBlocking {
        ayudante.createDatabase(nombre, 4).apply {
            execSQL("INSERT INTO proyectos (id, nombre, modoAngulo, creado, modificado) VALUES (1, 'Proyecto 1', 'RADIANES', 0, 0)")
            execSQL("INSERT INTO proyectos (id, nombre, modoAngulo, creado, modificado) VALUES (2, 'Física', 'GRADOS', 0, 0)")
            execSQL("INSERT INTO ajustes (clave, valor) VALUES ('proyecto_activo', '2')")
            execSQL("INSERT INTO variables (proyectoId, nombre, tipo, fuente, valorJson, orden) VALUES (2, 'a', 'VIVA', '3+4', NULL, 0)")
            close()
        }
        // 4 → 5: contra el esquema exportado 5.json (la columna del nivel de uso)
        ayudante.runMigrationsAndValidate(nombre, 5, true, *AppDatabase.MIGRACIONES).close()
        val db = AppDatabase.constructor(ApplicationProvider.getApplicationContext(), nombre).build()
        try {
            val almacen = AlmacenRoom(db)
            // lo que ya había se ve entero, como estaba: nivel Avanzado
            assertEquals(listOf(Nivel.AVANZADO, Nivel.AVANZADO), almacen.proyectos().map { it.nivel })
            assertEquals(ModoAngulo.GRADOS, almacen.proyectos().first { it.id == 2L }.modoAngulo)
            assertEquals(2L, almacen.proyectoActivo())
            assertEquals(listOf<DefinicionGuardada>(DefinicionGuardada.VariableViva("a", "3+4")), almacen.cargarDefiniciones(2L))
            almacen.guardarNivel(2L, Nivel.SIMPLE)
            assertEquals(Nivel.SIMPLE, almacen.proyectos().first { it.id == 2L }.nivel)
            assertEquals(Nivel.INTERMEDIO, almacen.crearProyecto("Nuevo", ModoAngulo.RADIANES, Nivel.INTERMEDIO).let { p -> almacen.proyectos().first { it.id == p.id }.nivel })
            // y los ajustes de la app, en la misma tabla que el proyecto activo
            almacen.guardarAjustes(AjustesApp(tema = Tema.OSCURO).aClaves())
            assertEquals(Tema.OSCURO, AjustesApp.desde(almacen.leerAjustes()).tema)
            assertEquals(2L, almacen.proyectoActivo())
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        }
    }

    @Test
    fun unaInstalacionNuevaEmpiezaConElProyectoInicialEnNivelSimple() = runBlocking {
        ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        val db = AppDatabase.constructor(ApplicationProvider.getApplicationContext(), nombre).build()
        try {
            val almacen = AlmacenRoom(db)
            assertEquals(listOf(Nivel.SIMPLE), almacen.proyectos().map { it.nivel })
            almacen.guardarNivel(1L, Nivel.AVANZADO)
            almacen.guardarAjustes(AjustesApp(escala = 1.3f).aClaves())
            almacen.borrarTodo()
            assertEquals(listOf(Nivel.SIMPLE), almacen.proyectos().map { it.nivel })
            assertEquals(AjustesApp(), AjustesApp.desde(almacen.leerAjustes()))
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        }
    }

    @Test
    fun laPrimeraVersionMigraDeUnaVezALaUltimaSinPerderNada() = runBlocking {
        ayudante.createDatabase(nombre, 1).apply {
            execSQL("INSERT INTO variables (proyectoId, nombre, tipo, fuente, valorJson, orden) VALUES (1, 'a', 'VIVA', '3+4', NULL, 0)")
            execSQL("INSERT INTO variables (proyectoId, nombre, tipo, fuente, valorJson, orden) VALUES (1, 'k', 'FIJA', NULL, '{\"v\":1,\"t\":\"E\",\"x\":\"3fd3333333333334\"}', 1)")
            execSQL("INSERT INTO funciones (proyectoId, nombre, parametros, cuerpo, orden) VALUES (1, 'f', 'x', 'x^2+1', 0)")
            execSQL("INSERT INTO recientes (proyectoId, id, valorJson, expresion, fijado, orden) VALUES (1, 4, '{\"v\":1,\"t\":\"E\",\"x\":\"4014000000000000\"}', '2.5*2', 1, 0)")
            close()
        }
        // 1 → 2 → 3 → 4 → 5 seguidas, contra el esquema exportado de la última (5.json)
        ayudante.runMigrationsAndValidate(nombre, 5, true, *AppDatabase.MIGRACIONES).close()
        val db = AppDatabase.constructor(ApplicationProvider.getApplicationContext(), nombre).build()
        try {
            val almacen = AlmacenRoom(db)
            val proyecto = almacen.proyectos().single()
            assertEquals(1L, proyecto.id)
            assertEquals(Nivel.AVANZADO, proyecto.nivel)
            assertEquals(ModoAngulo.RADIANES, proyecto.modoAngulo)
            assertEquals(1L, almacen.proyectoActivo())
            val definiciones = almacen.cargarDefiniciones(1L)
            assertEquals(listOf("a", "k", "f"), definiciones.map { it.nombre })
            // 0.1 + 0.2 guardado en la v1 conserva sus 64 bits
            val k = definiciones[1] as DefinicionGuardada.VariableFija
            assertEquals(0.30000000000000004, (k.valor as es.rafael.calcnumerica.core.common.Valor.Escalar).valor, 0.0)
            assertTrue(almacen.cargarRecientes(1L).single().fijado)
            assertTrue(almacen.cargarCuaderno(1L).isEmpty())
            assertTrue(almacen.progresoDelProyecto(1L).isEmpty())
            assertEquals(AjustesApp(), AjustesApp.desde(almacen.leerAjustes()))
            // y la app la usa con normalidad
            val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo(almacen = almacen, esperaCarga = true).also { it.cargar() }
            assertEquals(10.0, (sesion.interprete.ejecutar("f(3)") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor.let { (it as es.rafael.calcnumerica.core.common.Valor.Escalar).valor }, 0.0)
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(nombre)
        }
    }
}
