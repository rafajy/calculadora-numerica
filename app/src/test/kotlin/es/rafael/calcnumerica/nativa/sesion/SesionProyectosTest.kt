package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.datos.CopiaRecuperacion
import es.rafael.calcnumerica.nativa.datos.ImportacionInvalida
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertIs

class SesionProyectosTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private var ahora = 1_700_000_000_000L

    private fun sesion(almacen: AlmacenEnMemoria = AlmacenEnMemoria(), conCopias: Boolean = false) =
        SesionCalculo(Interprete(), almacen, esperaCarga = true, copias = if (conCopias) CopiaRecuperacion(carpeta.newFolder("rec${System.nanoTime()}"), 3) { ahora } else null)
            .also { runBlocking { it.cargar() } }

    private fun SesionCalculo.numero(texto: String): Double =
        ((assertIs<Resultado.Exito<Valor>>(interprete.ejecutar(texto), texto)).valor as Valor.Escalar).valor

    @Test
    fun `cada proyecto tiene sus variables y funciones aislados`() = runBlocking<Unit> {
        val s = sesion()
        s.definir("a=1; f(x)=x+a")
        s.ejecutarYRegistrar("2+2")
        val p1 = s.proyectoActivo.value
        val p2 = s.crearProyecto("Segundo") // se abre
        assertEquals("Segundo", s.proyectoActivo.value.nombre)
        assertTrue("el segundo empieza vacío", s.definiciones.value.variables.isEmpty() && s.definiciones.value.funciones.isEmpty())
        assertNull("Ans y e1… no pasan de un proyecto a otro", s.interprete.contexto.ans)
        assertEquals(0, s.interprete.contexto.numeroResultados)
        s.definir("b=2; g(x)=x*b")
        s.cambiarProyecto(p1.id)
        assertEquals(listOf("a"), s.definiciones.value.variables.map { it.nombre })
        assertEquals(listOf("f"), s.definiciones.value.funciones.map { it.nombre })
        assertEquals(3.0, s.numero("f(2)"), 0.0)
        s.cambiarProyecto(p2.id)
        assertEquals(listOf("b"), s.definiciones.value.variables.map { it.nombre })
        assertEquals(6.0, s.numero("g(3)"), 0.0)
    }

    private suspend fun SesionCalculo.ejecutarYRegistrar(texto: String) {
        interprete.ejecutar(texto)
        sincronizar()
    }

    @Test
    fun `los recientes son de cada proyecto`() = runBlocking<Unit> {
        val s = sesion()
        s.registrarReciente(Valor.Escalar(1.0), "uno")
        val p2 = s.crearProyecto("Otro")
        assertTrue(s.recientes.value.isEmpty())
        s.registrarReciente(Valor.Escalar(2.0), "dos")
        s.cambiarProyecto(s.proyectos.value.first { it.id != p2.id }.id)
        assertEquals(listOf("uno"), s.recientes.value.map { it.expresion })
    }

    @Test
    fun `la unidad de angulo se guarda con cada proyecto`() = runBlocking<Unit> {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen)
        val p1 = s.proyectoActivo.value
        s.cambiarModoAngulo(ModoAngulo.GRADOS)
        assertEquals(0.5, s.numero("sin(30)"), 0.0)
        val p2 = s.crearProyecto("Radianes")
        assertEquals(ModoAngulo.RADIANES, s.interprete.contexto.modoAngulo)
        assertEquals(ModoAngulo.RADIANES, s.proyectoActivo.value.modoAngulo)
        s.cambiarProyecto(p1.id)
        assertEquals(ModoAngulo.GRADOS, s.interprete.contexto.modoAngulo)
        assertEquals(0.5, s.numero("sin(30)"), 0.0)
        // y sobrevive a cerrar y abrir
        val reabierta = sesion(almacen)
        assertEquals("se vuelve al último proyecto abierto", p1.id, reabierta.proyectoActivo.value.id)
        assertEquals(ModoAngulo.GRADOS, reabierta.interprete.contexto.modoAngulo)
        assertEquals(ModoAngulo.RADIANES, reabierta.proyectos.value.first { it.id == p2.id }.modoAngulo)
    }

    @Test
    fun `lo guardado de cada proyecto vuelve al reabrir y se recuerda el abierto`() = runBlocking<Unit> {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen)
        s.definir("a=7")
        val p2 = s.crearProyecto("Dos")
        s.definir("a=8")
        val reabierta = sesion(almacen)
        assertEquals(p2.id, reabierta.proyectoActivo.value.id)
        assertEquals(8.0, reabierta.numero("a"), 0.0)
        reabierta.cambiarProyecto(s.proyectos.value.first { it.id != p2.id }.id)
        assertEquals(7.0, reabierta.numero("a"), 0.0)
    }

    @Test
    fun `borrar el proyecto abierto abre otro y el unico no se borra`() = runBlocking<Unit> {
        val s = sesion()
        val p1 = s.proyectoActivo.value
        assertFalse(s.borrarProyecto(p1.id))
        val p2 = s.crearProyecto("Dos")
        s.definir("z=1")
        assertTrue(s.borrarProyecto(p2.id))
        assertEquals(p1.id, s.proyectoActivo.value.id)
        assertEquals(listOf(p1.id), s.proyectos.value.map { it.id })
        assertTrue(s.definiciones.value.variables.isEmpty())
    }

    @Test
    fun `exportar e importar un proyecto como nuevo`() = runBlocking<Unit> {
        val s = sesion()
        s.definir("a=3; b=a*2; f(x)=x+b")
        val json = s.exportarProyecto(s.proyectoActivo.value.id)
        val nuevo = s.importarComoNuevo(json, activar = true)
        assertEquals("Proyecto 1 (2)", nuevo.nombre)
        assertEquals(nuevo.id, s.proyectoActivo.value.id)
        assertEquals(10.0, s.numero("f(4)"), 0.0)
        assertThrows(ImportacionInvalida::class.java) { runBlocking { s.importarComoNuevo("basura") } }
        assertEquals(2, s.proyectos.value.size)
    }

    @Test
    fun `fusionar en el proyecto abierto no sobrescribe y conserva el significado`() = runBlocking<Unit> {
        val s = sesion()
        s.definir("a=10")
        val origen = s.crearProyecto("Origen", activar = false)
        s.cambiarProyecto(origen.id)
        s.definir("a=3; b=a+1; f(x)=x*a")
        val json = s.exportarProyecto(origen.id)
        s.cambiarProyecto(s.proyectos.value.first { it.id != origen.id }.id)
        val r = s.fusionarEnActivo(json)
        assertEquals("solo choca «a»; f y b no existían", mapOf("a" to "a_2"), r.renombradas)
        assertEquals(10.0, s.numero("a"), 0.0)
        assertEquals(3.0, s.numero("a_2"), 0.0)
        assertEquals(4.0, s.numero("b"), 0.0)
        assertEquals(6.0, s.numero("f(2)"), 0.0)
        assertThrows(ImportacionInvalida::class.java) { runBlocking { s.fusionarEnActivo("{}") } }
    }

    @Test
    fun `la copia de recuperacion se hace antes de un calculo largo y rota de 3 en 3`() = runBlocking<Unit> {
        val s = sesion(conCopias = true)
        s.definir("a=5")
        for (k in 1..5) {
            ahora += 1000
            s.definir("v$k=$k")
            s.hacerCopiaDeRecuperacion()
        }
        val copias = s.listarCopias()
        assertEquals(3, copias.size)
        assertTrue(copias[0].instante > copias[1].instante)
        // la más nueva tiene todo; restaurarla crea un proyecto nuevo con ello
        val p = s.restaurarCopia(copias[0])
        assertEquals(p.id, s.proyectoActivo.value.id)
        assertEquals(5.0, s.numero("a"), 0.0)
        assertEquals(5.0, s.numero("v5"), 0.0)
        assertTrue(p.nombre.startsWith("Proyecto 1"))
    }

    @Test
    fun `sin carpeta de copias no pasa nada`() = runBlocking<Unit> {
        val s = sesion(conCopias = false)
        s.hacerCopiaDeRecuperacion()
        assertTrue(s.listarCopias().isEmpty())
    }

    @Test
    fun `nombres de proyecto invalidos o repetidos se rechazan con su motivo`() = runBlocking<Unit> {
        val s = sesion()
        val e = assertThrows(IllegalArgumentException::class.java) { runBlocking { s.crearProyecto("  ") } }
        assertTrue("vacío" in e.message!!)
        val p2 = s.crearProyecto("Dos")
        val e2 = assertThrows(IllegalArgumentException::class.java) { runBlocking { s.renombrarProyecto(p2.id, "proyecto 1") } }
        assertTrue("ya hay" in e2.message!!)
        s.renombrarProyecto(p2.id, "Tres")
        assertEquals("Tres", s.proyectos.value.first { it.id == p2.id }.nombre)
        assertEquals("Tres", s.proyectoActivo.value.nombre)
    }
}
