package es.rafael.calcnumerica.nativa

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.nativa.datos.AlmacenRoom
import es.rafael.calcnumerica.nativa.datos.AppDatabase
import es.rafael.calcnumerica.nativa.datos.PROYECTO_PREDETERMINADO
import es.rafael.calcnumerica.nativa.datos.Reciente
import es.rafael.calcnumerica.nativa.datos.TipoVariable
import es.rafael.calcnumerica.nativa.datos.VariableEntidad
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Room de verdad (SQLite del dispositivo): lo guardado vuelve idéntico, también tras cerrar y abrir el archivo. */
@RunWith(AndroidJUnit4::class)
class RoomAlmacenTest {
    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private val nombre = "prueba-almacen.db"
    private lateinit var db: AppDatabase

    @Before
    fun abrir() {
        contexto.deleteDatabase(nombre)
        db = AppDatabase.constructor(contexto, nombre).build()
    }

    @After
    fun cerrar() {
        db.close()
        contexto.deleteDatabase(nombre)
    }

    private val P = PROYECTO_PREDETERMINADO

    private fun bits(x: Double) = java.lang.Double.doubleToRawLongBits(x)

    @Test
    fun lasDefinicionesVuelvenIdenticasDeSQLite() = runBlocking {
        val almacen = AlmacenRoom(db)
        val definiciones = listOf(
            DefinicionGuardada.VariableFija("t", Valor.Escalar(0.1 + 0.2, Exacto.Racional(3, 10))),
            DefinicionGuardada.VariableFija("v", Valor.Vector(doubleArrayOf(-0.0, Double.MIN_VALUE, 1e300))),
            DefinicionGuardada.VariableFija("m", Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0 + 1e-15))),
            DefinicionGuardada.VariableFija("tab", Valor.Tabla(listOf("t", "y"), listOf(doubleArrayOf(0.0, 1.0)))),
            DefinicionGuardada.VariableViva("b", "t^2+1"),
            DefinicionGuardada.Funcion("f", listOf("x", "y"), "x*y+b"),
            DefinicionGuardada.Funcion("k", emptyList(), "42"),
        )
        almacen.guardarDefiniciones(P, definiciones)
        val leidas = almacen.cargarDefiniciones(P)
        assertEquals(definiciones, leidas)
        val v = (leidas[1] as DefinicionGuardada.VariableFija).valor as Valor.Vector
        assertEquals(bits(-0.0), bits(v[0]))
        assertEquals(bits(Double.MIN_VALUE), bits(v[1]))
    }

    @Test
    fun guardarReemplazaTodoYBorrarTodoVacia() = runBlocking {
        val almacen = AlmacenRoom(db)
        almacen.guardarDefiniciones(P, listOf(DefinicionGuardada.VariableViva("a", "1"), DefinicionGuardada.VariableViva("b", "2")))
        almacen.guardarDefiniciones(P, listOf(DefinicionGuardada.VariableViva("c", "3")))
        assertEquals(listOf("c"), almacen.cargarDefiniciones(P).map { it.nombre })
        almacen.guardarRecientes(P, listOf(Reciente(1, Valor.Escalar(1.0), "1", false)))
        almacen.borrarTodo()
        val inicial = almacen.proyectos().single()
        assertEquals("Proyecto 1", inicial.nombre)
        assertEquals(inicial.id, almacen.proyectoActivo())
        assertTrue(almacen.cargarDefiniciones(inicial.id).isEmpty())
        assertTrue(almacen.cargarRecientes(inicial.id).isEmpty())
    }

    @Test
    fun losRecientesVuelvenEnSuOrdenConSusFijados() = runBlocking {
        val almacen = AlmacenRoom(db)
        val recientes = listOf(
            Reciente(9, Valor.Escalar(0.1 + 0.2), "0.1+0.2", false),
            Reciente(7, Valor.Matriz(1, 2, doubleArrayOf(1.0, 2.0)), "[1,2]", true),
            Reciente(3, Valor.Complejo(0.0, 2.0, Exacto.CERO, Exacto.Racional(2, 1)), null, false),
        )
        almacen.guardarRecientes(P, recientes)
        assertEquals(recientes, almacen.cargarRecientes(P))
    }

    @Test
    fun unDatoIlegibleSeOmiteSinTumbarLaCarga() = runBlocking {
        val almacen = AlmacenRoom(db)
        almacen.guardarDefiniciones(P, listOf(DefinicionGuardada.VariableFija("ok", Valor.Escalar(7.0))))
        db.variables().insertar(
            listOf(
                VariableEntidad(PROYECTO_PREDETERMINADO, "mala", TipoVariable.FIJA, null, "esto no es json", 5),
                VariableEntidad(PROYECTO_PREDETERMINADO, "futura", TipoVariable.FIJA, null, """{"v":99,"t":"E","x":"3ff0000000000000"}""", 6),
                VariableEntidad(PROYECTO_PREDETERMINADO, "rara", "OTRO", null, null, 7),
            ),
        )
        assertEquals(listOf("ok"), almacen.cargarDefiniciones(P).map { it.nombre })
    }

    @Test
    fun lasVariablesSobrevivenACerrarYReabrirLaBaseDeDatos() = runBlocking {
        val s = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        assertEquals(null, s.definir("a=3; b=a^2+1; f(x)=x*b"))
        s.guardarComoVariable("t", (s.interprete.ejecutar("0.1+0.2") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor)
        db.close() // «cerrar la app»
        db = AppDatabase.constructor(contexto, nombre).build()
        val reabierta = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        assertEquals(10.0, (reabierta.interprete.valorDe("b") as Valor.Escalar).valor, 0.0)
        assertEquals(30.0, ((reabierta.interprete.ejecutar("f(3)") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
        assertEquals(0.30000000000000004, (reabierta.interprete.valorDe("t") as Valor.Escalar).valor, 0.0)
        Unit
    }

    @Test
    fun unaInstalacionNuevaTieneElProyectoInicialActivo() = runBlocking {
        val almacen = AlmacenRoom(db)
        val p = almacen.proyectos().single()
        assertEquals(PROYECTO_PREDETERMINADO, p.id)
        assertEquals("Proyecto 1", p.nombre)
        assertEquals(PROYECTO_PREDETERMINADO, almacen.proyectoActivo())
    }

    @Test
    fun losProyectosEstanAisladosYSeBorranConTodoLoSuyo() = runBlocking {
        val almacen = AlmacenRoom(db)
        val dos = almacen.crearProyecto("Dos", es.rafael.calcnumerica.core.expr.ModoAngulo.GRADOS)
        almacen.guardarDefiniciones(P, listOf(DefinicionGuardada.VariableViva("a", "1"), DefinicionGuardada.Funcion("f", listOf("x"), "x")))
        almacen.guardarDefiniciones(dos.id, listOf(DefinicionGuardada.VariableViva("b", "2")))
        almacen.guardarRecientes(dos.id, listOf(Reciente(1, Valor.Escalar(7.0), "7", false)))
        assertEquals(listOf("a", "f"), almacen.cargarDefiniciones(P).map { it.nombre })
        assertEquals(listOf("b"), almacen.cargarDefiniciones(dos.id).map { it.nombre })
        assertTrue(almacen.cargarRecientes(P).isEmpty())
        assertEquals(es.rafael.calcnumerica.core.expr.ModoAngulo.GRADOS, almacen.proyectos().first { it.id == dos.id }.modoAngulo)
        almacen.guardarModoAngulo(dos.id, es.rafael.calcnumerica.core.expr.ModoAngulo.RADIANES)
        almacen.renombrarProyecto(dos.id, "Dos bis")
        assertEquals(listOf("Proyecto 1", "Dos bis"), almacen.proyectos().map { it.nombre })
        almacen.establecerProyectoActivo(dos.id)
        assertEquals(dos.id, almacen.proyectoActivo())
        almacen.borrarProyecto(dos.id)
        assertEquals(listOf(P), almacen.proyectos().map { it.id })
        assertTrue(almacen.cargarDefiniciones(dos.id).isEmpty())
        assertTrue(almacen.cargarRecientes(dos.id).isEmpty())
        assertEquals(listOf("a", "f"), almacen.cargarDefiniciones(P).map { it.nombre })
    }

    @Test
    fun laSesionRecuerdaElProyectoAbiertoAlReabrirLaBaseDeDatos() = runBlocking {
        val s = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        s.definir("a=1")
        val dos = s.crearProyecto("Dos")
        s.definir("b=2")
        db.close()
        db = AppDatabase.constructor(contexto, nombre).build()
        val reabierta = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        assertEquals(dos.id, reabierta.proyectoActivo.value.id)
        assertEquals(listOf("b"), reabierta.definiciones.value.variables.map { it.nombre })
        reabierta.cambiarProyecto(PROYECTO_PREDETERMINADO)
        assertEquals(listOf("a"), reabierta.definiciones.value.variables.map { it.nombre })
        Unit
    }

    /**
     * Fase 29B: lo que se guarda por proyecto en la tabla de ajustes (programas, recientes y favoritos del catálogo) vuelve al leerla; antes solo
     * volvían los ajustes de la app y los programas se perdían al cerrar la app.
     */
    @Test
    fun loGuardadoPorProyectoEnLosAjustesVuelveTrasCerrarYAbrir() = runBlocking {
        val s = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        s.registrarModulo(es.rafael.calcnumerica.nativa.dominio.Modulo.RAICES)
        s.alternarFavorito(es.rafael.calcnumerica.nativa.dominio.Modulo.EDO)
        assertTrue(s.guardarPrograma(es.rafael.calcnumerica.nativa.ui.programas.EjemploProgramas.FACTORIAL.entrada.fuente) == null)
        db.close()
        db = AppDatabase.constructor(contexto, nombre).build()
        val r = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        assertEquals(listOf(es.rafael.calcnumerica.nativa.dominio.Modulo.RAICES), r.modulosRecientes.value)
        assertEquals(listOf(es.rafael.calcnumerica.nativa.dominio.Modulo.EDO), r.favoritos.value)
        assertEquals(1, r.programas.value.size)
        Unit
    }
}
