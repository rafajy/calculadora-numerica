package es.rafael.calcnumerica.core.linalg

import java.lang.Math
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** `det`, `trace` y `A^-1` desde la calculadora (SPEC §3 y §9): las variables de tipo matriz funcionan igual que los literales. */
class MatricesEnLenguajeTest {
    private val i = Interprete()

    private fun valor(texto: String): Valor = (assertIs<Resultado.Exito<Valor>>(i.ejecutar(texto), texto)).valor
    private fun escalar(texto: String) = (valor(texto) as Valor.Escalar).valor
    private fun error(texto: String): ErrorNumerico = assertIs<Resultado.Fallo>(i.ejecutar(texto), texto).error

    @Test
    fun `det y trace de literales y de variables`() {
        assertEquals(-2.0, escalar("det([[1,2],[3,4]])"), 0.0)
        assertEquals(5.0, escalar("trace([[1,2],[3,4]])"), 0.0)
        valor("A=[[2,0,1],[1,3,2],[1,1,1]]")
        assertEquals(2.0 * (3 - 2) - 0.0 + 1.0 * (1 - 3), escalar("det(A)"), 0.0)
        assertEquals(6.0, escalar("trace(A)"), 0.0)
        assertEquals(12.0, escalar("2*det([[1,2],[3,4]])*-3"), 0.0)
    }

    @Test
    fun `det de un escalar es el propio escalar y de un no cuadrado es un error con su explicacion`() {
        assertEquals(5.0, escalar("det(5)"), 0.0)
        assertTrue("cuadrada" in error("det([[1,2,3],[4,5,6]])").mensaje)
        assertTrue("matriz" in error("det([1,2])").mensaje)
        assertTrue("cuadrada" in error("trace([[1,2,3],[4,5,6]])").mensaje)
    }

    @Test
    fun `la inversa por potencia negativa`() {
        val inv = valor("[[1,2],[3,4]]^-1") as Valor.Matriz
        assertEquals(-2.0, inv[0, 0], 1e-14); assertEquals(1.0, inv[0, 1], 1e-14)
        assertEquals(1.5, inv[1, 0], 1e-14); assertEquals(-0.5, inv[1, 1], 1e-14)
        valor("B=[[2,1],[1,1]]")
        val b2 = valor("B^-2") as Valor.Matriz // B⁻¹ = [[1,-1],[-1,2]]; B⁻² = [[2,-3],[-3,5]]
        assertEquals(2.0, b2[0, 0], 1e-13); assertEquals(-3.0, b2[0, 1], 1e-13); assertEquals(5.0, b2[1, 1], 1e-13)
        assertEquals(1.0, (valor("B^0") as Valor.Matriz)[0, 0], 0.0)
        // la inversa de la inversa es la original
        val ii = valor("(B^-1)^-1") as Valor.Matriz
        assertEquals(2.0, ii[0, 0], 1e-13)
        // y A * A^-1 = I
        val id = valor("B*B^-1") as Valor.Matriz
        assertEquals(1.0, id[0, 0], 1e-14); assertEquals(0.0, id[0, 1], 1e-14)
    }

    @Test
    fun `una singular no tiene inversa`() {
        assertTrue("inversa" in error("[[1,2],[2,4]]^-1").mensaje)
    }

    @Test
    fun `rank cond y matnorm desde la calculadora`() {
        assertEquals(2.0, escalar("rank([[1,2],[3,4]])"), 0.0)
        assertEquals(1.0, escalar("rank([[1,2],[2,4]])"), 0.0)
        assertEquals(3.0, escalar("rank([[1,2,3],[4,5,6],[7,8,10]])"), 0.0)
        assertEquals(1.0, escalar("rank(5)"), 0.0)
        assertEquals(14.933034373659268, escalar("cond([[1,2],[3,4]])"), 1e-12)
        assertEquals(21.0, escalar("cond([[1,2],[3,4]], 1)"), 1e-12)
        assertEquals(21.0, escalar("cond([[1,2],[3,4]], 0)"), 1e-12)
        assertEquals(Math.sqrt(30.0), escalar("matnorm([[1,2],[3,4]])"), 1e-14)
        assertEquals(6.0, escalar("matnorm([[1,2],[3,4]], 1)"), 0.0)
        assertEquals(5.464985704219043, escalar("matnorm([[1,2],[3,4]], 2)"), 1e-14)
        assertEquals(7.0, escalar("matnorm([[1,2],[3,4]], 0)"), 0.0)
        valor("H=[[1,1/2,1/3],[1/2,1/3,1/4],[1/3,1/4,1/5]]")
        assertEquals(524.0567775860624, escalar("cond(H)"), 1e-9) // κ₂ de Hilbert 3 = 524,0567775860…
        assertTrue("∞" in error("cond([[1,2],[2,4]])").mensaje)
        assertTrue("segundo argumento" in error("matnorm([[1,2],[3,4]], 3)").mensaje)
        assertTrue("matriz" in error("rank([1,2])").mensaje)
    }

    @Test
    fun `un determinante de una matriz con decimales sale por LU y se puede encadenar`() {
        assertEquals(9.0, escalar("det([[2.5,1],[1,4]])"), 1e-14)
        valor("H=[[1,1/2],[1/2,1/3]]")
        assertEquals(1.0 / 12.0, escalar("det(H)"), 1e-15)
        assertEquals(1.0 / 12.0 * 12, escalar("det(H)*12"), 1e-15)
    }
}
