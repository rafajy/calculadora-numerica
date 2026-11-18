package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 21H: álgebra lineal exacta. Referencias del plan: la inversa exacta de Hilbert 4; el núcleo de [[1,2,3],[4,5,6],[7,8,9]] es ⟨(1, −2, 1)⟩;
 * x + y = 1, x + y = 2 es incompatible; con la matriz de Läuchli (ε = 1e-8), Gram–Schmidt clásico pierde la ortogonalidad (‖QᵀQ − I‖ ≈ 0,5) y el
 * modificado no (≈ 1e-8) (Björck, 1967).
 */
class AlgebraExactaTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun r(t: String) = Racional.leer(t)!!
    private fun m(vararg filas: String): MatrizRacional = MatrizRacional.leer(filas.joinToString(";"))!!

    @Test
    fun `racionales - siempre reducidos, con el signo en el numerador, y leidos del texto`() {
        assertEquals("1/4", r("0.25").toString())
        assertEquals("1/4", r("0,25").toString())
        assertEquals("-3/4", r("6/-8").toString())
        assertEquals("1/10", r("0.1").toString()) // del texto, no del double 0.1000000000000000055…
        assertEquals("1/1000", r("1e-3").toString())
        assertEquals("355/113", r("355÷113").toString())
        assertNull(Racional.leer("sqrt(2)"))
        assertEquals(r("5/6"), r("1/2") + r("1/3"))
        assertEquals(r("1/6"), r("1/2") * r("1/3"))
        assertEquals(r("3/2"), r("1/2") / r("1/3"))
        assertEquals(Racional.CERO, r("2/4") - r("1/2"))
        assertTrue(r("1/3") < r("1/2"))
        assertFailsWith<ArithmeticException> { r("1") / Racional.CERO }
        // de un double: su valor decimal más corto (el que se ve), exacto
        assertEquals("1/10", Racional.deDouble(0.1).toString())
        assertEquals("-5/2", Racional.deDouble(-2.5).toString())
    }

    @Test
    fun `la inversa exacta de Hilbert 4`() {
        val h = MatrizRacional(4, 4) { i, j -> Racional(BigInteger.ONE, BigInteger.valueOf((i + j + 1).toLong())) }
        val inv = GaussJordanExacto.inversa(h, ctx)!!
        val esperada = listOf(
            listOf(16, -120, 240, -140), listOf(-120, 1200, -2700, 1680), listOf(240, -2700, 6480, -4200), listOf(-140, 1680, -4200, 2800),
        )
        for (i in 0..3) for (j in 0..3) assertEquals(Racional.de(esperada[i][j].toLong()), inv[i, j], "($i, $j)")
        assertEquals(MatrizRacional.identidad(4), h * inv)
        // y una singular no tiene
        assertNull(GaussJordanExacto.inversa(m("1,2", "2,4"), ctx))
    }

    @Test
    fun `A por su inversa es la identidad exacta en 50 matrices enteras aleatorias`() {
        val rng = Rng(2111)
        var invertibles = 0
        repeat(50) {
            val n = 2 + rng.siguienteInt(5)
            val a = MatrizRacional(n, n) { _, _ -> Racional.de(rng.siguienteEntre(-9, 9)) }
            val inv = GaussJordanExacto.inversa(a, ctx) ?: return@repeat
            invertibles++
            assertEquals(MatrizRacional.identidad(n), a * inv)
            assertEquals(MatrizRacional.identidad(n), inv * a)
        }
        assertTrue(invertibles >= 45, "$invertibles invertibles")
    }

    @Test
    fun `forma escalonada reducida con cada operacion anotada y el numero de pasos acotado`() {
        val a = m("0,2,4", "1,1,1", "2,4,6")
        val red = GaussJordanExacto.reducir(a, ctx)
        assertEquals(m("1,0,-1", "0,1,2", "0,0,0"), red.escalonada)
        assertEquals(listOf(0, 1), red.pivotes)
        assertEquals(2, red.rango)
        // el primer paso intercambia F1 y F2 (en F1 hay un 0)
        assertEquals(OperacionElemental.Intercambio(0, 1), red.pasos.first().operacion)
        assertTrue(red.pasos.any { it.operacion is OperacionElemental.Combinar })
        // cada paso aplicado a la matriz anterior da la siguiente
        var actual = a
        for (p in red.pasos) {
            actual = p.operacion.aplicar(actual)
            assertEquals(p.matriz, actual)
        }
        // cota: por cada pivote, un intercambio, un escalado y m − 1 combinaciones
        val rng = Rng(7)
        repeat(20) {
            val f = 1 + rng.siguienteInt(6)
            val c = 1 + rng.siguienteInt(6)
            val b = MatrizRacional(f, c) { _, _ -> Racional.de(rng.siguienteEntre(-5, 5)) }
            val rr = GaussJordanExacto.reducir(b, ctx)
            assertTrue(rr.pasos.size <= rr.rango * (f + 1), "${rr.pasos.size} pasos con rango ${rr.rango} y $f filas")
        }
    }

    @Test
    fun `nucleo, imagen y rango - el nucleo de 1 a 9 es (1, -2, 1)`() {
        val a = m("1,2,3", "4,5,6", "7,8,9")
        val e = GaussJordanExacto.espacios(a, ctx)
        assertEquals(2, e.rango)
        assertEquals(listOf(listOf(r("1"), r("-2"), r("1"))), e.nucleo)
        // la imagen: las columnas pivote de A
        assertEquals(listOf(listOf(r("1"), r("4"), r("7")), listOf(r("2"), r("5"), r("8"))), e.imagen)
        for (v in e.nucleo) assertTrue((a * MatrizRacional.columna(v)).esCero())
    }

    @Test
    fun `sistemas - determinado, indeterminado con k parametros e incompatible, sin tolerancias`() {
        val det = GaussJordanExacto.resolver(m("2,1,-1", "-3,-1,2", "-2,1,2"), listOf(r("8"), r("-11"), r("-3")), ctx)
        assertEquals(TipoSistema.COMPATIBLE_DETERMINADO, det.tipo)
        assertEquals(listOf(r("2"), r("3"), r("-1")), det.particular)
        val ind = GaussJordanExacto.resolver(m("1,1,1", "2,2,2"), listOf(r("3"), r("6")), ctx)
        assertEquals(TipoSistema.COMPATIBLE_INDETERMINADO, ind.tipo)
        assertEquals(2, ind.parametros.size)
        assertEquals(listOf(1, 2), ind.libres)
        // cualquier combinación de la solución general es solución
        val x = (0..2).map { k -> ind.particular!![k] + r("5") * ind.parametros[0][k] - r("2/3") * ind.parametros[1][k] }
        assertTrue((m("1,1,1", "2,2,2") * MatrizRacional.columna(x) - MatrizRacional.columna(listOf(r("3"), r("6")))).esCero())
        val inc = GaussJordanExacto.resolver(m("1,1", "1,1"), listOf(r("1"), r("2")), ctx)
        assertEquals(TipoSistema.INCOMPATIBLE, inc.tipo)
        assertNull(inc.particular)
        // escala: 1e-8 y 1e8 en el texto son exactos
        val e = GaussJordanExacto.resolver(m("1e-8,0", "0,1e8"), listOf(r("1e-8"), r("1e8")), ctx)
        assertEquals(listOf(r("1"), r("1")), e.particular)
    }

    @Test
    fun `un coeficiente demasiado grande es un error tipado, no un bloqueo`() {
        // 10^1500 en una celda: más cifras de las permitidas
        val enorme = MatrizRacional(2, 2) { i, j -> if (i == j) Racional(BigInteger.TEN.pow(Racional.MAX_DIGITOS + 10), BigInteger.ONE) else Racional.UNO }
        val e = assertFailsWith<InterrupcionCalculo> { GaussJordanExacto.reducir(enorme * enorme, ctx) }
        assertIs<ErrorNumerico.MemoriaInsuficiente>(e.error)
    }

    @Test
    fun `Gram-Schmidt clasico frente a modificado con la matriz de Lauchli`() {
        val eps = 1e-8
        val l = Valor.Matriz(4, 3, doubleArrayOf(1.0, 1.0, 1.0, eps, 0.0, 0.0, 0.0, eps, 0.0, 0.0, 0.0, eps))
        val clasico = GramSchmidtLab.ortogonalizar(l, modificado = false)
        val modificado = GramSchmidtLab.ortogonalizar(l, modificado = true)
        assertEquals(0.5, clasico.perdida, 0.05)
        assertTrue(modificado.perdida < 1e-7, "${modificado.perdida}")
        // con una matriz bien condicionada los dos dan Q ortogonal
        val buena = Valor.Matriz(3, 3, doubleArrayOf(2.0, 1.0, 0.0, 1.0, 3.0, 1.0, 0.0, 1.0, 4.0))
        assertTrue(GramSchmidtLab.ortogonalizar(buena, false).perdida < 1e-14)
    }
}
