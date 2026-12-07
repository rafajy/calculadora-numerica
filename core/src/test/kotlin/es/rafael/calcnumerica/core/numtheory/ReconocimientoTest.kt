package es.rafael.calcnumerica.core.numtheory

import java.lang.Math
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25D (PM08): reconocimiento de constantes. Validación del fichero: 1,6449340668482264 → π²/6; 0,7853981633974483 → π/4;
 * 2,5066282746310002 → √(2π); 1,4142135623730951 → √2; 1000 números aleatorios con semilla → «ninguna forma sencilla», sin falsos positivos.
 * Más: racionales, ln q, e, una relación de PSLQ con dos constantes, el signo, la escala y que nunca se presenta como demostración.
 */
class ReconocimientoTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    private fun mejor(x: Double): Candidato {
        val r = exito(Reconocimiento.reconocer(x))
        assertEquals(MetodoId.RECONOCER_CONSTANTE, r.metodo)
        assertTrue(r.valor.candidatos.isNotEmpty(), "sin candidatos para $x")
        return r.valor.candidatos.first()
    }

    @Test
    fun `los cuatro del fichero`() {
        assertEquals("π²/6", mejor(1.6449340668482264).texto)
        assertEquals("π/4", mejor(0.7853981633974483).texto)
        assertEquals("√(2π)", mejor(2.5066282746310002).texto)
        assertEquals("√2", mejor(1.4142135623730951).texto)
        // cada uno explica casi todas las cifras de un double con muy poca complejidad
        val c = mejor(1.6449340668482264)
        assertTrue(c.cifras >= 15.0, "${c.cifras}")
        assertTrue(c.complejidad <= 3.0, "${c.complejidad}")
        assertTrue(c.residuo <= 4e-16, "${c.residuo}")
    }

    @Test
    fun `otras formas sencillas`() {
        assertEquals("355/113", mejor(355.0 / 113).texto)
        assertEquals("−3/7", mejor(-3.0 / 7).texto)
        assertEquals("ln 2", mejor(ln(2.0)).texto)
        assertEquals("ln(3/2)", mejor(ln(1.5)).texto)
        assertEquals("3e", mejor(3 * E).texto)
        assertEquals("2√3/3", mejor(2 / sqrt(3.0)).texto)
        assertEquals("√(5/2)", mejor(sqrt(2.5)).texto)
        assertEquals("π³", mejor(PI * PI * PI).texto)
        assertEquals("1/π", mejor(1 / PI).texto)
        // una relación entera: x = (1 + √5)/2 (φ) y x = 1 + π/2 (PSLQ con 1 y π)
        assertEquals("(1 + √5)/2", mejor((1 + sqrt(5.0)) / 2).texto)
        assertEquals("1 + π/2", mejor(1 + PI / 2).texto)
        assertEquals("0", mejor(0.0).texto)
        assertEquals("7", mejor(7.0).texto)
    }

    @Test
    fun `mil numeros aleatorios sin falsos positivos`() {
        val rng = Rng(20251119L)
        var falsos = 0
        val ejemplos = ArrayList<String>()
        repeat(1000) {
            val x = (rng.siguienteDouble() - 0.5) * 10.0.pow(rng.siguienteDouble() * 6 - 3)
            val r = exito(Reconocimiento.reconocer(x))
            if (r.valor.candidatos.isNotEmpty()) { falsos++; if (ejemplos.size < 5) ejemplos.add("$x → ${r.valor.candidatos.first().texto}") }
            else assertTrue(r.avisos.any { "ninguna forma sencilla" in it.mensaje })
        }
        assertEquals(0, falsos, "falsos positivos: $ejemplos")
    }

    @Test
    fun `nunca es una demostracion y lo dice`() {
        val r = exito(Reconocimiento.reconocer(1.4142135623730951))
        assertTrue(r.avisos.any { "conjetura" in it.mensaje })
        // con pocas cifras (un número redondeado) la forma no explica tantas: con 0,785398 pide más cifras
        val corto = exito(Reconocimiento.reconocer(0.785398, cifras = 6.0))
        assertTrue(corto.valor.candidatos.none { it.cifras > 7 })
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Reconocimiento.reconocer(Double.NaN)).error)
    }

    @Test
    fun `escala - pi por potencias de 10`() {
        assertEquals("1000π", mejor(1000 * PI).texto)
        assertEquals("π/1000", mejor(PI / 1000).texto)
    }

    private fun Double.pow(e: Double) = Math.pow(this, e)
}
