package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProyectoRepositorioTest {
    private val almacen = AlmacenEnMemoria()
    private val repo = ProyectoRepositorio(almacen)

    private val a = DefinicionGuardada.VariableFija("a", Valor.Escalar(100.0))
    private val b = DefinicionGuardada.VariableViva("b", "a+1")

    @Test
    fun `siempre hay un proyecto inicial y los nombres son unicos`() = runBlocking<Unit> {
        assertEquals(listOf("Proyecto 1"), repo.listar().map { it.nombre })
        val p2 = repo.crear("Física")
        val p3 = repo.crear("física") // sin distinguir mayúsculas
        val p4 = repo.crear("  Física  ")
        assertEquals(listOf("Física", "física (2)", "Física (3)"), listOf(p2, p3, p4).map { it.nombre })
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.crear("   ") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.crear("x".repeat(NombresProyecto.MAX + 1)) } }
    }

    @Test
    fun `los proyectos estan aislados`() = runBlocking<Unit> {
        val p1 = repo.listar().single()
        val p2 = repo.crear("Otro")
        almacen.guardarDefiniciones(p1.id, listOf(a, b))
        almacen.guardarRecientes(p1.id, listOf(Reciente(1, Valor.Escalar(1.0), "1", false)))
        assertTrue(almacen.cargarDefiniciones(p2.id).isEmpty())
        assertTrue(almacen.cargarRecientes(p2.id).isEmpty())
        almacen.guardarDefiniciones(p2.id, listOf(DefinicionGuardada.VariableFija("z", Valor.Escalar(9.0))))
        assertEquals(listOf("a", "b"), almacen.cargarDefiniciones(p1.id).map { it.nombre })
    }

    @Test
    fun `duplicar copia variables, recientes y unidad de angulo con otro nombre`() = runBlocking<Unit> {
        val p1 = repo.crear("Base", ModoAngulo.GRADOS)
        almacen.guardarDefiniciones(p1.id, listOf(a, b))
        almacen.guardarRecientes(p1.id, listOf(Reciente(1, Valor.Escalar(1.0), "1", true)))
        val copia = repo.duplicar(p1.id)
        assertEquals("Base (copia)", copia.nombre)
        assertEquals(ModoAngulo.GRADOS, copia.modoAngulo)
        assertEquals(listOf(a, b), almacen.cargarDefiniciones(copia.id))
        assertEquals(1, almacen.cargarRecientes(copia.id).size)
        // son independientes
        almacen.guardarDefiniciones(copia.id, emptyList())
        assertEquals(2, almacen.cargarDefiniciones(p1.id).size)
        assertEquals("Base (copia) (2)", repo.duplicar(p1.id).nombre)
    }

    @Test
    fun `renombrar rechaza vacios y repetidos y borrar no permite quitar el ultimo`() = runBlocking<Unit> {
        val p1 = repo.listar().single()
        assertFalse("no se puede borrar el único proyecto", repo.borrar(p1.id))
        val p2 = repo.crear("Dos")
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.renombrar(p2.id, "proyecto 1") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.renombrar(p2.id, "") } }
        repo.renombrar(p2.id, "Dos bis")
        repo.renombrar(p2.id, "dos BIS") // el propio nombre, con otras mayúsculas, vale
        assertEquals("dos BIS", repo.listar().first { it.id == p2.id }.nombre)
        almacen.guardarDefiniciones(p2.id, listOf(a))
        assertTrue(repo.borrar(p2.id))
        assertEquals(listOf(p1.id), repo.listar().map { it.id })
        assertTrue("lo suyo se borra con él", almacen.cargarDefiniciones(p2.id).isEmpty())
    }

    @Test
    fun `exportar e importar como proyecto nuevo`() = runBlocking<Unit> {
        val p1 = repo.listar().single()
        almacen.guardarDefiniciones(p1.id, listOf(a, b, DefinicionGuardada.Funcion("f", listOf("x"), "x*a")))
        val json = repo.exportar(p1.id)
        val nuevo = repo.importarComoNuevo(json)
        assertEquals("Proyecto 1 (2)", nuevo.nombre)
        assertEquals(almacen.cargarDefiniciones(p1.id), almacen.cargarDefiniciones(nuevo.id))
        // un archivo inválido no cambia nada
        val antes = repo.listar().size
        assertThrows(ImportacionInvalida::class.java) { runBlocking { repo.importarComoNuevo("{}") } }
        assertEquals(antes, repo.listar().size)
    }

    @Test
    fun `fusionar renombra lo que choca y no sobrescribe`() = runBlocking<Unit> {
        val p1 = repo.listar().single()
        val origen = repo.crear("Origen")
        almacen.guardarDefiniciones(origen.id, listOf(a, b, DefinicionGuardada.VariableFija("solo", Valor.Escalar(1.0))))
        almacen.guardarDefiniciones(p1.id, listOf(DefinicionGuardada.VariableFija("a", Valor.Escalar(5.0))))
        val r = repo.fusionar(p1.id, repo.exportar(origen.id))
        assertEquals(mapOf("a" to "a_2"), r.renombradas)
        val resultado = almacen.cargarDefiniciones(p1.id)
        assertEquals(listOf("a", "a_2", "b", "solo"), resultado.map { it.nombre })
        assertEquals("la existente no se toca", DefinicionGuardada.VariableFija("a", Valor.Escalar(5.0)), resultado[0])
        assertEquals("la referencia sigue a su «a»", DefinicionGuardada.VariableViva("b", "a_2+1"), resultado[2])
        assertThrows(ImportacionInvalida::class.java) { runBlocking { repo.fusionar(p1.id, "no json") } }
        assertEquals(4, almacen.cargarDefiniciones(p1.id).size)
    }
}
