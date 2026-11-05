package es.rafael.calcnumerica.core.common

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ValorTest {
    @Test
    fun `escalar finito y no finito`() {
        assertTrue(Valor.Escalar(1.5).esFinito())
        assertFalse(Valor.Escalar(Double.NaN).esFinito())
        assertFalse(Valor.Escalar(Double.POSITIVE_INFINITY).esFinito())
        assertTrue(Valor.Escalar(Double.NaN).tieneNaN())
        assertFalse(Valor.Escalar(Double.POSITIVE_INFINITY).tieneNaN())
    }

    @Test
    fun `complejo detecta NaN en cualquier parte`() {
        assertTrue(Valor.Complejo(1.0, 2.0).esFinito())
        assertTrue(Valor.Complejo(1.0, Double.NaN).tieneNaN())
        assertFalse(Valor.Complejo(Double.NEGATIVE_INFINITY, 0.0).esFinito())
    }

    @Test
    fun `vector copia defensivamente su entrada y su salida`() {
        val original = doubleArrayOf(1.0, 2.0, 3.0)
        val v = Valor.Vector(original)
        original[0] = 99.0
        assertEquals(1.0, v[0])
        v.aArray()[1] = 99.0
        assertEquals(2.0, v[1])
        assertEquals(3, v.tamano)
    }

    @Test
    fun `vector igualdad por contenido`() {
        assertEquals(Valor.Vector(doubleArrayOf(1.0, 2.0)), Valor.Vector(doubleArrayOf(1.0, 2.0)))
        assertEquals(Valor.Vector(doubleArrayOf(1.0, 2.0)).hashCode(), Valor.Vector(doubleArrayOf(1.0, 2.0)).hashCode())
        assertNotEquals(Valor.Vector(doubleArrayOf(1.0, 2.0)), Valor.Vector(doubleArrayOf(1.0, 3.0)))
    }

    @Test
    fun `vector detecta valores no finitos`() {
        assertFalse(Valor.Vector(doubleArrayOf(1.0, Double.NaN)).esFinito())
        assertTrue(Valor.Vector(doubleArrayOf(1.0, Double.NaN)).tieneNaN())
        assertFalse(Valor.Vector(doubleArrayOf(1.0, Double.POSITIVE_INFINITY)).esFinito())
        assertFalse(Valor.Vector(doubleArrayOf(1.0, Double.POSITIVE_INFINITY)).tieneNaN())
    }

    @Test
    fun `vector complejo exige partes de igual longitud`() {
        assertFailsWith<IllegalArgumentException> { Valor.VectorComplejo(doubleArrayOf(1.0), doubleArrayOf(1.0, 2.0)) }
        val v = Valor.VectorComplejo(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, -1.0))
        assertEquals(2, v.tamano)
        assertEquals(-1.0, v.im(1))
    }

    @Test
    fun `matriz guarda por filas`() {
        val m = Valor.Matriz(2, 3, doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0))
        assertEquals(1.0, m[0, 0])
        assertEquals(3.0, m[0, 2])
        assertEquals(4.0, m[1, 0])
        assertEquals(6.0, m[1, 2])
    }

    @Test
    fun `matriz valida dimensiones`() {
        assertFailsWith<IllegalArgumentException> { Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0)) }
        assertFailsWith<IllegalArgumentException> { Valor.Matriz(0, 2, doubleArrayOf()) }
        assertFailsWith<IndexOutOfBoundsException> { Valor.Matriz(1, 1, doubleArrayOf(1.0))[1, 0] }
        assertFailsWith<IndexOutOfBoundsException> { Valor.Matriz(1, 1, doubleArrayOf(1.0))[0, 1] }
    }

    @Test
    fun `matriz igualdad por contenido y copia defensiva`() {
        val datos = doubleArrayOf(1.0, 2.0, 3.0, 4.0)
        val a = Valor.Matriz(2, 2, datos)
        datos[0] = 7.0
        assertEquals(1.0, a[0, 0])
        assertEquals(a, Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0)))
        assertNotEquals(a, Valor.Matriz(1, 4, doubleArrayOf(1.0, 2.0, 3.0, 4.0)))
    }

    @Test
    fun `tabla valida el ancho de cada fila`() {
        assertFailsWith<IllegalArgumentException> {
            Valor.Tabla(listOf("t", "y"), listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0)))
        }
        val t = Valor.Tabla(listOf("t", "y"), listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 2.0)))
        assertEquals(2, t.numFilas)
        assertEquals(2.0, t[1, 1])
        assertTrue(t.esFinito())
    }

    @Test
    fun `funcion tabulada exige abscisas estrictamente crecientes y finitas`() {
        assertFailsWith<IllegalArgumentException> { Valor.FuncionTabulada(doubleArrayOf(0.0, 0.0), doubleArrayOf(1.0, 2.0)) }
        assertFailsWith<IllegalArgumentException> { Valor.FuncionTabulada(doubleArrayOf(1.0, 0.0), doubleArrayOf(1.0, 2.0)) }
        assertFailsWith<IllegalArgumentException> { Valor.FuncionTabulada(doubleArrayOf(0.0), doubleArrayOf(1.0)) }
        assertFailsWith<IllegalArgumentException> { Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0)) }
        assertFailsWith<IllegalArgumentException> { Valor.FuncionTabulada(doubleArrayOf(0.0, Double.NaN), doubleArrayOf(1.0, 2.0)) }
        val f = Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 3.0), doubleArrayOf(0.0, 2.0, 3.0))
        assertEquals(0.0, f.dominioInicio)
        assertEquals(3.0, f.dominioFin)
        assertContentEquals(doubleArrayOf(0.0, 1.0, 3.0), f.xs())
    }

    @Test
    fun `todo valor es su propia salida principal`() {
        val v = Valor.Escalar(2.0)
        val s = v.salidas()
        assertEquals(1, s.size)
        assertEquals(v, s[0].valor)
    }

    @Test
    fun `una funcion definida es un valor finito que se muestra con su definicion`() {
        val f = Valor.FuncionDefinida("g", listOf("x", "y"), "x*y + 1")
        assertTrue(f.esFinito())
        assertFalse(f.tieneNaN())
        assertEquals("g(x, y) = x*y + 1", f.descripcion)
        assertEquals(f, Valor.FuncionDefinida("g", listOf("x", "y"), "x*y + 1"))
        assertFailsWith<IllegalArgumentException> { Valor.FuncionDefinida("g", listOf("x", "x"), "x") }
    }
}
