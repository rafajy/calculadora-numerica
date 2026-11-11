package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.DefinicionGuardada
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.notebook.TipoCelda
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

    // ---------- cuaderno (fase 13A) ----------

    private val celdas = listOf(CeldaGuardada(TipoCelda.NOTA, "título"), CeldaGuardada(TipoCelda.EXPRESION, "c = a * 2"), CeldaGuardada(TipoCelda.EXPRESION, "a + c"))

    @Test
    fun `duplicar, exportar e importar llevan el cuaderno y borrar lo borra`() = runBlocking<Unit> {
        val p1 = repo.listar().single()
        almacen.guardarDefiniciones(p1.id, listOf(a))
        almacen.guardarCuaderno(p1.id, celdas)
        val copia = repo.duplicar(p1.id)
        assertEquals(celdas, almacen.cargarCuaderno(copia.id))
        val importado = repo.importarComoNuevo(repo.exportar(p1.id))
        assertEquals(celdas, almacen.cargarCuaderno(importado.id))
        assertTrue(repo.borrar(copia.id))
        assertTrue(almacen.cargarCuaderno(copia.id).isEmpty())
        assertEquals(celdas, almacen.cargarCuaderno(p1.id))
    }

    @Test
    fun `fusionar anade las celdas al final con las referencias renombradas`() = runBlocking<Unit> {
        val p1 = repo.listar().single()
        val p2 = repo.crear("Otro")
        almacen.guardarDefiniciones(p1.id, listOf(a))
        almacen.guardarCuaderno(p1.id, listOf(CeldaGuardada(TipoCelda.EXPRESION, "a")))
        // el otro proyecto también tiene «a»: al fusionarlo pasa a ser «a_2», y sus celdas la siguen usando
        almacen.guardarDefiniciones(p2.id, listOf(DefinicionGuardada.VariableFija("a", Valor.Escalar(7.0))))
        almacen.guardarCuaderno(p2.id, celdas)
        val r = repo.fusionar(p1.id, repo.exportar(p2.id))
        assertEquals(mapOf("a" to "a_2"), r.renombradas)
        assertEquals(
            listOf("a", "título", "c = a_2 * 2", "a_2 + c"),
            almacen.cargarCuaderno(p1.id).map { it.texto },
        )
    }

    @Test
    fun `fusionar no deja pasar de 250 celdas`() = runBlocking<Unit> {
        val p1 = repo.listar().single()
        val p2 = repo.crear("Otro")
        almacen.guardarCuaderno(p1.id, List(240) { CeldaGuardada(TipoCelda.EXPRESION, "$it") })
        almacen.guardarCuaderno(p2.id, List(11) { CeldaGuardada(TipoCelda.EXPRESION, "$it") })
        val e = assertThrows(ImportacionInvalida::class.java) { runBlocking { repo.fusionar(p1.id, repo.exportar(p2.id)) } }
        assertTrue(e.message!!, "250" in e.message!!)
        assertEquals(240, almacen.cargarCuaderno(p1.id).size)
    }
}
