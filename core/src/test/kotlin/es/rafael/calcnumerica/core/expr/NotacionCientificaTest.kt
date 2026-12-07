package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertEquals

/** La tecla «e» del teclado propio y su «−» (U+2212): `1e−1` es 0,1, igual que `1e-1`. */
class NotacionCientificaTest {
    private val i = Interprete()

    @Test
    fun `el signo menos del teclado vale en el exponente`() {
        assertEquals(0.1, i.escalar("1e−1"))
        assertEquals(0.1, i.escalar("1e-1"))
        assertEquals(2.5e-3, i.escalar("2.5e−3"))
        assertEquals(1e-3, i.escalar("1E–3"), "también el guion largo")
        assertEquals(1000.0, i.escalar("1e+3"))
        assertEquals(Exacto.Racional(1, 10), assertIsEscalar(i.valor("1e−1")).exacto, "y su valor exacto es 1/10")
    }

    @Test
    fun `sin cifras la e es la constante de Euler y el menos es una resta`() {
        assertEquals(Math.E - 1.0, i.escalar("e−1"), 0.0)
        assertEquals(2 * Math.E - 1.0, i.escalar("2e−(1)"), 0.0)
        val nuevo = Interprete()
        nuevo.escalar("e")
        assertEquals(Math.E, nuevo.escalar("e1"), "e1 es el primer resultado de la sesión")
    }

    private fun assertIsEscalar(v: Valor) = v as Valor.Escalar
}
