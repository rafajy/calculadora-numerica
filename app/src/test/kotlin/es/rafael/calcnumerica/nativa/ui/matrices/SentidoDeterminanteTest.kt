package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.common.Valor
import org.junit.Test
import kotlin.test.assertEquals

/**
 * «Qué significa» el determinante (pedido tras ver Determinante sin esa frase): invertible, casi singular o singular, comparando |det(A)| con la
 * cota de Hadamard Π‖aᵢ‖₂, de modo que vale igual con datos de 1e-8 que de 1e8.
 */
class SentidoDeterminanteTest {
    private fun m(n: Int, vararg v: Double) = Valor.Matriz(n, n, v)

    @Test
    fun `el ejemplo 3x3 es invertible`() {
        assertEquals(SentidoDeterminante.INVERTIBLE, SentidoDeterminante.de(-306.0, m(3, 6.0, 1.0, 1.0, 4.0, -2.0, 5.0, 2.0, 8.0, 7.0)))
    }

    @Test
    fun `un determinante cero es singular`() {
        assertEquals(SentidoDeterminante.SINGULAR, SentidoDeterminante.de(0.0, m(2, 1.0, 2.0, 2.0, 4.0)))
    }

    @Test
    fun `un determinante diminuto frente a las filas es casi singular`() {
        assertEquals(SentidoDeterminante.CASI_SINGULAR, SentidoDeterminante.de(1e-17, m(2, 1.0, 1.0, 1.0, 1.0 + 1e-17)))
    }

    @Test
    fun `la escala no cambia el veredicto`() {
        // la misma matriz por 1e-8 y por 1e8 (det escala con s²): sigue invertible
        for (s in listOf(1e-8, 1e8)) assertEquals(SentidoDeterminante.INVERTIBLE, SentidoDeterminante.de(-2.0 * s * s, m(2, 1.0 * s, 2.0 * s, 3.0 * s, 4.0 * s)))
    }

    @Test
    fun `una matriz mal condicionada pero invertible no se llama singular`() {
        // det = 1e-4 con filas de norma ≈ 1,4: cociente 5e-5, lejos del umbral
        assertEquals(SentidoDeterminante.INVERTIBLE, SentidoDeterminante.de(1e-4, m(2, 1.0, 1.0, 1.0, 1.0001)))
    }
}
