package es.rafael.calcnumerica.nativa.datos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import es.rafael.calcnumerica.core.expr.ModoAngulo

class CopiaRecuperacionTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private var ahora = 1_700_000_000_000L
    private fun copias(limite: Int = 3) = CopiaRecuperacion(carpeta.newFolder("c${System.nanoTime()}"), limite) { ahora }

    private fun json(nombre: String) = ExportImportJson.codificar(ProyectoExportado(nombre, ModoAngulo.RADIANES, emptyList()))

    @Test
    fun `se conservan las 3 ultimas, de la mas nueva a la mas antigua`() {
        val c = copias()
        for (k in 1..5) {
            ahora += 1000
            c.guardar(json("P$k"))
        }
        val lista = c.listar()
        assertEquals(listOf("P5", "P4", "P3"), lista.map { it.proyecto })
        assertEquals(3, lista.size)
        assertTrue(lista[0].instante > lista[1].instante)
    }

    @Test
    fun `dos copias en el mismo milisegundo no se pisan`() {
        val c = copias()
        c.guardar(json("A"))
        c.guardar(json("B"))
        c.guardar(json("C"))
        assertEquals(listOf("C", "B", "A"), c.listar().map { it.proyecto })
    }

    @Test
    fun `leer devuelve el JSON guardado y una copia ilegible se lista sin tumbar`() {
        val c = copias()
        val archivo = c.guardar(json("Mi proyecto"))
        assertEquals("Mi proyecto", ExportImportJson.decodificar(c.leer(c.listar().single())).nombre)
        archivo.writeText("basura")
        assertEquals("?", c.listar().single().proyecto)
    }

    @Test
    fun `no queda ningun temporal y los archivos ajenos no se tocan`() {
        val dir = carpeta.newFolder("mixta")
        java.io.File(dir, "otra-cosa.txt").writeText("x")
        val c = CopiaRecuperacion(dir, 2) { ahora }
        repeat(4) {
            ahora += 5
            c.guardar(json("P$it"))
        }
        assertEquals(setOf("otra-cosa.txt") + c.listar().map { it.archivo.name }.toSet(), dir.list()!!.toSet())
        assertFalse(dir.list()!!.any { it.endsWith(".tmp") })
        assertEquals(2, c.listar().size)
    }

    @Test
    fun `con limite 1 solo queda la ultima`() {
        val c = copias(1)
        c.guardar(json("A"))
        ahora += 1
        c.guardar(json("B"))
        assertEquals(listOf("B"), c.listar().map { it.proyecto })
    }
}
