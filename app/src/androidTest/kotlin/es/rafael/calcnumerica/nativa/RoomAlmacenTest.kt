package es.rafael.calcnumerica.nativa

import android.content.Context
import androidx.room.Room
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
        db = Room.databaseBuilder(contexto, AppDatabase::class.java, nombre).build()
    }

    @After
    fun cerrar() {
        db.close()
        contexto.deleteDatabase(nombre)
    }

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
        almacen.guardarDefiniciones(definiciones)
        val leidas = almacen.cargarDefiniciones()
        assertEquals(definiciones, leidas)
        val v = (leidas[1] as DefinicionGuardada.VariableFija).valor as Valor.Vector
        assertEquals(bits(-0.0), bits(v[0]))
        assertEquals(bits(Double.MIN_VALUE), bits(v[1]))
    }

    @Test
    fun guardarReemplazaTodoYBorrarTodoVacia() = runBlocking {
        val almacen = AlmacenRoom(db)
        almacen.guardarDefiniciones(listOf(DefinicionGuardada.VariableViva("a", "1"), DefinicionGuardada.VariableViva("b", "2")))
        almacen.guardarDefiniciones(listOf(DefinicionGuardada.VariableViva("c", "3")))
        assertEquals(listOf("c"), almacen.cargarDefiniciones().map { it.nombre })
        almacen.guardarRecientes(listOf(Reciente(1, Valor.Escalar(1.0), "1", false)))
        almacen.borrarTodo()
        assertTrue(almacen.cargarDefiniciones().isEmpty())
        assertTrue(almacen.cargarRecientes().isEmpty())
    }

    @Test
    fun losRecientesVuelvenEnSuOrdenConSusFijados() = runBlocking {
        val almacen = AlmacenRoom(db)
        val recientes = listOf(
            Reciente(9, Valor.Escalar(0.1 + 0.2), "0.1+0.2", false),
            Reciente(7, Valor.Matriz(1, 2, doubleArrayOf(1.0, 2.0)), "[1,2]", true),
            Reciente(3, Valor.Complejo(0.0, 2.0, Exacto.CERO, Exacto.Racional(2, 1)), null, false),
        )
        almacen.guardarRecientes(recientes)
        assertEquals(recientes, almacen.cargarRecientes())
    }

    @Test
    fun unDatoIlegibleSeOmiteSinTumbarLaCarga() = runBlocking {
        val almacen = AlmacenRoom(db)
        almacen.guardarDefiniciones(listOf(DefinicionGuardada.VariableFija("ok", Valor.Escalar(7.0))))
        db.variables().insertar(
            listOf(
                VariableEntidad(PROYECTO_PREDETERMINADO, "mala", TipoVariable.FIJA, null, "esto no es json", 5),
                VariableEntidad(PROYECTO_PREDETERMINADO, "futura", TipoVariable.FIJA, null, """{"v":99,"t":"E","x":"3ff0000000000000"}""", 6),
                VariableEntidad(PROYECTO_PREDETERMINADO, "rara", "OTRO", null, null, 7),
            ),
        )
        assertEquals(listOf("ok"), almacen.cargarDefiniciones().map { it.nombre })
    }

    @Test
    fun lasVariablesSobrevivenACerrarYReabrirLaBaseDeDatos() = runBlocking {
        val s = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        assertEquals(null, s.definir("a=3; b=a^2+1; f(x)=x*b"))
        s.guardarComoVariable("t", (s.interprete.ejecutar("0.1+0.2") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor)
        db.close() // «cerrar la app»
        db = Room.databaseBuilder(contexto, AppDatabase::class.java, nombre).build()
        val reabierta = SesionCalculo(Interprete(), AlmacenRoom(db), esperaCarga = true).also { it.cargar() }
        assertEquals(10.0, (reabierta.interprete.valorDe("b") as Valor.Escalar).valor, 0.0)
        assertEquals(30.0, ((reabierta.interprete.ejecutar("f(3)") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
        assertEquals(0.30000000000000004, (reabierta.interprete.valorDe("t") as Valor.Escalar).valor, 0.0)
        Unit
    }
}
