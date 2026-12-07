package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * R6 del plan: «evaluar y compilar pueden divergir». Se generan 10⁴ expresiones aleatorias (semilla fija), se
 * evalúan con el EVALUADOR COMPLETO sin etiquetas exactas (`Ajustes(exactos=false)`: IEEE puro) y con
 * [CompiladorReal], en radianes y en grados, y han de coincidir en ≤ 4 ulp. Si el evaluador no da un número
 * real (error o complejo) el compilado ha de dar NaN.
 */
class DiferencialCompiladorTest {
    private val unarias = listOf(
        "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh", "asinh", "acosh", "atanh", "deg", "rad", "exp", "ln", "log",
        "log2", "sqrt", "cbrt", "abs", "sign", "floor", "ceil", "trunc", "round", "fact", "re", "im", "conj", "arg",
    )
    private val binarias = listOf("atan2", "hypot", "root", "pow", "mod", "rem", "log", "nCr", "nPr", "max", "min")
    private val numeros = listOf("0", "1", "2", "3", "5", "0.5", "1.5", "0.1", "10", "0.25", "7", "100", "1e-3")

    /** Funciones/operadores que el evaluador extiende al plano complejo: un real final puede pasar por ℂ (`sqrt(-4)^2`). */
    private val conPasoPorComplejos = Regex("sqrt|ln|log|asin|acos|acosh|atanh|root|pow|cbrt|\\^|arg")

    private fun hoja(azar: Random): String = when (azar.nextInt(6)) {
        0 -> "x"
        1 -> "y"
        2 -> if (azar.nextBoolean()) "pi" else "e"
        else -> numeros[azar.nextInt(numeros.size)]
    }

    private fun generar(azar: Random, profundidad: Int): String {
        if (profundidad == 0 || azar.nextInt(5) == 0) return hoja(azar)
        return when (azar.nextInt(12)) {
            0, 1, 2 -> "(${generar(azar, profundidad - 1)}${"+-*/"[azar.nextInt(4)]}${generar(azar, profundidad - 1)})"
            3 -> "(${generar(azar, profundidad - 1)}^${generar(azar, profundidad - 1)})"
            4 -> "(-${generar(azar, profundidad - 1)})"
            5 -> "(${generar(azar, profundidad - 1)}%)"
            6 -> "(${generar(azar, profundidad - 1)}!)"
            7 -> "(e^${generar(azar, profundidad - 1)})"
            8, 9 -> "${unarias[azar.nextInt(unarias.size)]}(${generar(azar, profundidad - 1)})"
            else -> "${binarias[azar.nextInt(binarias.size)]}(${generar(azar, profundidad - 1)},${generar(azar, profundidad - 1)})"
        }
    }

    @Test
    fun `10000 expresiones aleatorias coinciden entre evaluar y compilar`() {
        val azar = Random(20_261_105L)
        var comparadas = 0
        var ambosNaN = 0
        var perdidosPorComplejos = 0
        repeat(10_000) { n ->
            val texto = generar(azar, 4)
            val modo = if (n % 2 == 0) ModoAngulo.RADIANES else ModoAngulo.GRADOS
            val nodo = (Parser.parsear(texto) as Parseo.Ok).sentencias.single().let { (it as SentenciaExpresion).nodo }
            val compilada = (CompiladorReal.compilar(texto, listOf("x", "y"), Contexto(), modo) as Analizado.Ok).valor
            repeat(3) {
                val x = puntoAleatorio(azar)
                val y = puntoAleatorio(azar)
                val contexto = Contexto().also {
                    it.definirConstante("x", Valor.Escalar(x))
                    it.definirConstante("y", Valor.Escalar(y))
                }
                val evaluado: Valor? = try {
                    Evaluador(contexto, ContextoLimitado(Limites.Predeterminados), Ajustes(modo, exactos = false)).evaluar(nodo)
                } catch (e: ErrorEvaluacion) {
                    null
                }
                val c = compilada.evaluar(doubleArrayOf(x, y))
                val mensaje = "«$texto» con x=$x, y=$y, $modo"
                if (evaluado is Valor.Escalar) {
                    if (c.isNaN()) {
                        assertTrue(conPasoPorComplejos.containsMatchIn(texto), "$mensaje: el evaluador da ${evaluado.valor} y el compilado NaN")
                        perdidosPorComplejos++
                    } else {
                        assertEnUlps(evaluado.valor, c, 4, mensaje)
                        comparadas++
                    }
                } else {
                    assertTrue(c.isNaN(), "$mensaje: el evaluador no da un real ($evaluado) y el compilado da $c")
                    ambosNaN++
                }
            }
        }
        // la prueba tiene que ser significativa: una parte sustancial de los casos compara números de verdad
        assertTrue(comparadas >= 4000, "pocos casos comparados: $comparadas (ambos NaN $ambosNaN, complejos $perdidosPorComplejos)")
        assertTrue(perdidosPorComplejos < comparadas / 10, "demasiados reales que pasan por ℂ: $perdidosPorComplejos")
    }

    private fun puntoAleatorio(azar: Random): Double = when (azar.nextInt(6)) {
        0 -> (azar.nextInt(21) - 10).toDouble()
        1 -> azar.nextInt(200) / 4.0 - 25.0
        else -> azar.nextDouble() * 6.0 - 3.0
    }
}
