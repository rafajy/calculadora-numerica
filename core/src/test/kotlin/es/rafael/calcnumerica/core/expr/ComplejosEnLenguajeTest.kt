package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.testutil.ReferenciasComplejas
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import es.rafael.calcnumerica.core.testutil.componenteCorrecta
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.PI
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Parte real e imaginaria de un número (real o complejo). */
internal fun Valor.partes(): Pair<Double, Double> = when (this) {
    is Valor.Escalar -> valor to 0.0
    is Valor.Complejo -> re to im
    else -> throw AssertionError("no es un número: $this")
}

private fun Interprete.z(texto: String) = valor(texto).partes()

private fun assertZ(re: Double, im: Double, z: Pair<Double, Double>, ulps: Int, mensaje: String) {
    assertTrue(componenteCorrecta(re, z.first, ulps), "$mensaje: parte real esperada $re, obtenida ${z.first}")
    assertTrue(componenteCorrecta(im, z.second, ulps), "$mensaje: parte imaginaria esperada $im, obtenida ${z.second}")
}

class ComplejosEnLenguajeTest {
    private val i = Interprete()

    @Test
    fun `la unidad imaginaria y los literales complejos`() {
        assertEquals(Valor.Complejo(0.0, 1.0, Exacto.CERO, Exacto.UNO), i.valor("i"))
        assertEquals(0.0 to 1.0, i.z("i"))
        assertEquals(3.0 to 4.0, i.z("3+4i"))
        assertEquals(0.0 to 2.0, i.z("2i"))
        assertEquals(0.0 to -1.0, i.z("-i"))
        assertEquals(1.0 to 1.0, i.z("1+i"))
        assertEquals(-3.0 to 0.5, i.z("-3+0.5i"))
    }

    @Test
    fun `modulo, argumento, conjugado, parte real e imaginaria`() {
        assertEquals(5.0, i.escalar("abs(3+4i)"))
        assertEquals(PI / 4, i.escalar("arg(1+i)"))
        assertEquals(Exacto.MultiploDePi(1, 4), assertIs<Valor.Escalar>(i.valor("arg(1+i)")).exacto, "arg(1+i) = π/4 exacto")
        assertEquals(3.0, i.escalar("re(3+4i)"))
        assertEquals(4.0, i.escalar("im(3+4i)"))
        assertEquals(3.0 to -4.0, i.z("conj(3+4i)"))
        assertEquals(5.0, i.escalar("re(5)"))
        assertEquals(0.0, i.escalar("im(5)"))
        assertEquals(5.0, i.escalar("conj(5)"))
        assertEquals(PI, i.escalar("arg(-1)"))
        assertEquals(PI / 2, i.escalar("arg(i)"))
    }

    @Test
    fun `i por i es el real -1 exacto y las potencias de i dan los cuatro valores`() {
        assertEquals(Valor.Escalar(-1.0, Exacto.Racional(-1, 1)), i.valor("i*i"))
        assertEquals(Valor.Escalar(-1.0, Exacto.Racional(-1, 1)), i.valor("i^2"))
        assertEquals(0.0 to -1.0, i.z("i^3"))
        assertEquals(Valor.Escalar(1.0, Exacto.UNO), i.valor("i^4"))
        assertEquals(0.0 to -1.0, i.z("i^-1"))
        assertEquals(0.0 to 2.0, i.z("(1+i)^2"), "(1+i)² = 2i")
        assertEquals(Exacto.CERO, assertIs<Valor.Complejo>(i.valor("(1+i)^2")).exactoRe, "1·1 − 1·1 = 0 exacto")
        assertEquals(Exacto.Racional(2, 1), assertIs<Valor.Complejo>(i.valor("(1+i)^2")).exactoIm)
    }

    @Test
    fun `aritmetica compleja`() {
        assertEquals(5.0 to 5.0, i.z("(1+2i)*(3-i)"))
        assertEquals(0.0 to 1.0, i.z("(1+i)/(1-i)"))
        assertEquals(0.0 to -1.0, i.z("1/i"))
        assertEquals(2.0 to 2.0, i.z("2*(1+i)"))
        assertEquals(1.0 to 0.5, i.z("(2+i)/2"))
        assertEquals(0.0 to 2.0, i.z("i+i"))
        assertEquals(Valor.Escalar(0.0, Exacto.CERO), i.valor("(1+i)-(1+i)"), "una resta que da 0 vuelve a ser real")
        assertEquals(5.0, i.escalar("(1+2i)*(1-2i)"), "el producto por el conjugado es real")
    }

    @Test
    fun `raices cuadradas`() {
        assertEquals(0.0 to 2.0, i.z("sqrt(-4)"))
        assertEquals(0.0 to 1.0, i.z("sqrt(-1)"))
        assertEquals(Valor.Escalar(-4.0, Exacto.Racional(-4, 1)), i.valor("sqrt(-4)^2"), "(2i)² = −4 exacto")
        assertEquals(2.0 to 1.0, i.z("sqrt(3+4i)"))
        assertZ(0.7071067811865476, 0.7071067811865476, i.z("sqrt(i)"), 1, "√i")
    }

    @Test
    fun `exponencial y la identidad de Euler exacta`() {
        assertEquals(Valor.Escalar(-1.0, Exacto.Racional(-1, 1)), i.valor("e^(i*pi)"), "e^(iπ) = −1 EXACTO, no −1+1,2e-16i")
        assertEquals(Valor.Escalar(-1.0, Exacto.Racional(-1, 1)), i.valor("exp(i*pi)"))
        assertEquals(0.0 to 1.0, i.z("e^(i*pi/2)"))
        assertEquals(0.5 to 0.8660254037844386, i.z("e^(i*pi/3)"))
        assertEquals(Math.exp(1.0) * -1.0, i.escalar("e^(1+i*pi)"), "e^(1+iπ) = −e, real exacto")
        assertZ(0.5403023058681398, 0.8414709848078965, i.z("exp(i)"), 1, "e^i (1 rad, sin etiqueta exacta)")
        assertEquals(1.0, i.escalar("e^0"))
        assertEquals(1.0 to 0.0, i.z("exp(0)"))
    }

    @Test
    fun `logaritmos de negativos y complejos`() {
        val ln = assertIs<Valor.Complejo>(i.valor("ln(-1)"))
        assertEquals(0.0 to PI, ln.re to ln.im)
        assertEquals(Exacto.PI, ln.exactoIm, "ln(−1) = iπ exacto")
        assertEquals(Exacto.CERO, ln.exactoRe)
        assertZ(2.0, 1.3643763538418414, i.z("log(-100)"), 2, "log(−100)")
        assertZ(0.1392609706362244, -0.6311808726237906, i.z("log(8,-2)"), 8, "log₋₂(8)")
        assertEquals(Valor.Escalar(0.0, Exacto.CERO), i.valor("ln(1)"))
        assertEquals(1.0, i.escalar("ln(e)"))
        assertZ(0.0, PI / 2, i.z("ln(i)"), 1, "ln i")
    }

    @Test
    fun `potencias complejas, raices principales y raices reales de negativos`() {
        assertZ(1.0, 1.7320508075688772, i.z("(-8)^(1/3)"), 4, "(−8)^(1/3), rama principal")
        assertZ(1.5384778027279442, 1.2779225526272695, i.z("2^(1+i)"), 8, "2^(1+i)")
        assertZ(0.2739572538301211, 0.5837007587586146, i.z("(1+i)^(1+i)"), 8, "(1+i)^(1+i)")
        assertZ(0.2078795763507619, 0.0, i.z("i^i"), 4, "i^i es real")
        assertEquals(0.0 to 1.0, i.z("(-1)^0.5"))
        assertEquals(0.0 to 0.0, i.z("0^(1+i)"))
        assertEquals(1.0, i.escalar("0^0"))
        assertEquals(0.0 to 2.0, i.z("root(-4,2)"))
        assertEquals(-2.0, i.escalar("root(-8,3)"), "la raíz cúbica real de un negativo sigue siendo real")
        assertEquals(64.0, i.escalar("root(-8,0.5)"), "(−8)^(1/0,5) = (−8)² = 64")
        assertZ(1.4142135623730951, 1.4142135623730951, i.z("root(-16,4)"), 4, "raíz cuarta principal de −16")
    }

    @Test
    fun `los polos y los desbordamientos son errores, no infinitos`() {
        for (t in listOf("ln(0)", "log(0)", "log2(0)", "0^-1", "0^(-i)", "0^(-1+i)", "1/(0*i)", "atanh(1)", "atanh(-1)", "log(8,1)", "log(8,0)")) {
            assertIs<ErrorNumerico.EvaluacionFallida>(i.error(t), t)
        }
        for (t in listOf("exp(1000)", "exp(710+i)", "e^1000", "sinh(1000)", "cosh(1000)", "sin(1000i)", "(1e200+1e200i)^3")) {
            val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error(t), t)
            assertTrue("rango" in e.mensaje, "$t → ${e.mensaje}")
        }
    }

    @Test
    fun `las funciones solo reales rechazan los complejos con un mensaje claro`() {
        for (t in listOf("floor(i)", "ceil(1+i)", "round(i)", "trunc(i)", "sign(i)", "max(i,1)", "min(1,i)", "hypot(i,1)", "atan2(i,1)",
            "atan2(1,i)", "mod(i,2)", "rem(2,i)", "fact(i)", "nCr(i,1)", "nPr(2,i)", "deg(i)", "rad(i)")) {
            val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error(t), t)
            assertTrue("reales" in e.mensaje, "$t → ${e.mensaje}")
        }
        assertTrue("reales" in assertIs<ErrorNumerico.EvaluacionFallida>(i.error("i!")).mensaje)
        assertTrue("reales" in assertIs<ErrorNumerico.EvaluacionFallida>(i.error("i%")).mensaje)
    }

    @Test
    fun `vectores y matrices complejos no estan disponibles`() {
        for (t in listOf("i+[1,2]", "[1,2]*i", "[i,1]", "[[1,i],[2,3]]", "[1,2][i]", "[[1,2],[3,4]]^i")) {
            val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error(t), t)
            assertTrue("complej" in e.mensaje, "$t → ${e.mensaje}")
        }
    }

    @Test
    fun `un complejo se guarda en variables y funciones`() {
        i.valor("z=3+4i; f(w)=w*w+1")
        assertEquals(5.0, i.escalar("abs(z)"))
        assertEquals(-7.0 to 24.0, i.z("z^2"))
        assertEquals(0.0, i.escalar("f(i)"), "i²+1 = 0 exacto")
        assertEquals(-6.0 to 24.0, i.z("f(z)"))
    }

    @Test
    fun `memoizar no mezcla un real con un complejo del mismo valor`() {
        i.valor("g(x)=x+0")
        assertEquals(2.0, i.escalar("g(2)"))
        assertEquals(0.0 to 2.0, i.z("g(2i)"))
    }
}

/**
 * Las 1627 filas de mpmath pasadas por el EVALUADOR (no solo por la biblioteca): los argumentos reales de la
 * columna im = +0 prueban las extensiones al plano complejo del lenguaje (`asin(3)`, `ln(-3)`, `sqrt(-3)`,
 * `acosh(0.5)`…, con el lado superior del corte); los complejos se escriben `(re)+(im)*i`.
 */
@RunWith(Parameterized::class)
class ComplejosEnLenguajeReferenciaTest(private val nombre: String) {
    private fun literal(x: Double) = "(${if (x == 0.0) "0" else x.toString()})"

    @Test
    fun `coincide con mpmath desde el lenguaje`() {
        val interprete = Interprete()
        val filas = ReferenciasComplejas.funciones().filter { it.funcion == nombre }
        var comprobadas = 0
        val fallos = filas.mapNotNull { f ->
            val reNegativoCero = f.re == 0.0 && 1.0 / f.re < 0
            val imCeroConSigno = f.im == 0.0 && 1.0 / f.im < 0
            // el lenguaje no tiene ceros con signo: un -0 se normaliza a 0 (se prueban solo +0)
            if (reNegativoCero || imCeroConSigno) return@mapNotNull null
            val texto = if (f.im == 0.0) "$nombre(${literal(f.re)})" else "$nombre(${literal(f.re)}+${literal(f.im)}*i)"
            comprobadas++
            val r = interprete.ejecutar(texto)
            if (r !is Resultado.Exito<*>) return@mapNotNull "$texto → ${(r as Resultado.Fallo).error.mensaje}"
            val (re, im) = (r.valor as Valor).partes()
            val malRe = !componenteCorrecta(f.reEsperado, re, 8, sueloAbsolutoLn = nombre == "ln")
            val malIm = !componenteCorrecta(f.imEsperado, im, 8)
            if (malRe || malIm) "$texto: esperado (${f.reEsperado}, ${f.imEsperado}) obtenido ($re, $im)" else null
        }
        assertTrue(comprobadas >= 70, "$nombre: pocas filas comprobadas ($comprobadas)")
        assertTrue(fallos.isEmpty(), "$nombre falla en ${fallos.size}/$comprobadas:\n" + fallos.take(10).joinToString("\n"))
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<Array<Any>> = listOf("sqrt", "exp", "ln", "sin", "cos", "tan", "sinh", "cosh", "tanh", "asin", "acos", "atan", "asinh", "acosh", "atanh")
            .map { arrayOf<Any>(it) }
    }
}
