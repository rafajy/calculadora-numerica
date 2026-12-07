package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Resultado
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Prueba de propiedades con un ORÁCULO INDEPENDIENTE: se generan árboles aleatorios, se calculan en
 * Kotlin directamente y se escriben como texto con paréntesis mínimos según SU PROPIA tabla de
 * precedencias. Si el analizador interpretara mal una precedencia o una asociatividad, el texto
 * se evaluaría a otro valor y la prueba fallaría. Semilla fija: reproducible en JVM y en ART.
 */
class PropiedadesExpresionTest {
    private sealed interface N {
        val valor: Double
    }

    private class Num(override val valor: Double) : N
    private class Neg(val x: N) : N {
        override val valor = -x.valor
    }

    private class Bin(val op: Char, val l: N, val r: N) : N {
        override val valor: Double = when (op) {
            '+' -> l.valor + r.valor
            '-' -> l.valor - r.valor
            '*' -> l.valor * r.valor
            '/' -> l.valor / r.valor
            else -> Math.pow(l.valor, r.valor)
        }
    }

    /** Un nodo es válido si él y todos sus descendientes son finitos (el evaluador rechaza cada 1/0 intermedio). */
    private fun finito(n: N): Boolean = n.valor.isFinite() && when (n) {
        is Num -> true
        is Neg -> finito(n.x)
        is Bin -> finito(n.l) && finito(n.r)
    }

    private fun precedencia(n: N): Int = when (n) {
        is Num -> 5
        is Neg -> 3
        is Bin -> when (n.op) {
            '+', '-' -> 1
            '*', '/' -> 2
            else -> 4
        }
    }

    /** Escribe [n] con los paréntesis imprescindibles dentro de un contexto de precedencia [minima]. */
    private fun texto(n: N, minima: Int): String {
        val s = when (n) {
            is Num -> n.valor.toLong().toString()
            is Neg -> "-" + texto(n.x, 3)
            is Bin -> when (n.op) {
                // asociativos por la izquierda: el hijo derecho de igual precedencia lleva paréntesis
                '+', '-', '*', '/' -> texto(n.l, precedencia(n)) + n.op + texto(n.r, precedencia(n) + 1)
                // asociativo por la derecha: el hijo izquierdo de igual precedencia lleva paréntesis;
                // el exponente admite signo sin paréntesis (2^-1) y otra potencia (2^3^2)
                else -> texto(n.l, 5) + "^" + texto(n.r, 3)
            }
        }
        return if (precedencia(n) < minima) "($s)" else s
    }

    private fun generar(azar: Random, profundidad: Int): N {
        if (profundidad == 0 || azar.nextInt(4) == 0) return Num((1 + azar.nextInt(9)).toDouble())
        return when (azar.nextInt(7)) {
            0 -> Neg(generar(azar, profundidad - 1))
            1, 2 -> Bin(if (azar.nextBoolean()) '+' else '-', generar(azar, profundidad - 1), generar(azar, profundidad - 1))
            3, 4 -> Bin('*', generar(azar, profundidad - 1), generar(azar, profundidad - 1))
            5 -> Bin('/', generar(azar, profundidad - 1), generar(azar, profundidad - 1))
            // exponente pequeño y entero para mantener todo finito y real
            else -> Bin('^', generar(azar, profundidad - 1), Num(azar.nextInt(4).toDouble()))
        }
    }

    @Test
    fun `2000 expresiones aleatorias coinciden bit a bit con el oraculo`() {
        val azar = Random(20_261_105L)
        val interprete = Interprete()
        var comprobadas = 0
        var intentos = 0
        while (comprobadas < 2000 && intentos < 20_000) {
            intentos++
            val arbol = generar(azar, 5)
            if (!finito(arbol)) continue // división por cero o desbordamiento: la otra prueba comprueba que falla
            // El evaluador muestra -0 como 0 (una calculadora no debe presentar «-0»).
            val esperado = arbol.valor.let { if (it == 0.0) 0.0 else it }
            val texto = texto(arbol, 0)
            assertEquals(esperado, interprete.escalar(texto), "«$texto»")
            comprobadas++
        }
        assertEquals(2000, comprobadas, "no se pudieron generar suficientes casos válidos")
    }

    @Test
    fun `las expresiones con division por cero u overflow fallan con error y nunca devuelven infinito ni NaN`() {
        val azar = Random(7L)
        val interprete = Interprete()
        var fallos = 0
        repeat(5000) {
            val arbol = generar(azar, 5)
            if (!finito(arbol)) {
                val r = interprete.ejecutar(texto(arbol, 0))
                assertTrue(r is Resultado.Fallo, "«${texto(arbol, 0)}» debería fallar pero dio $r")
                fallos++
            }
        }
        assertTrue(fallos > 20, "la prueba debería haber encontrado casos con división por cero (fallos=$fallos)")
    }
}
