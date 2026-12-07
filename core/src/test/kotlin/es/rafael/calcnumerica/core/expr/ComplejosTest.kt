package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.testutil.ReferenciasComplejas
import es.rafael.calcnumerica.core.testutil.assertEnUlps
import es.rafael.calcnumerica.core.testutil.componenteCorrecta
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun cx(re: Double, im: Double) = Cx(re, im)

/** Compara con `==` de IEEE (0.0 == -0.0); el signo del cero se comprueba aparte donde importa. */
private fun assertCx(esperadoRe: Double, esperadoIm: Double, z: Cx, mensaje: String = "") {
    assertTrue(esperadoRe == z.re, "parte real $mensaje: esperado $esperadoRe, obtenido ${z.re}")
    assertTrue(esperadoIm == z.im, "parte imaginaria $mensaje: esperado $esperadoIm, obtenido ${z.im}")
}

class AritmeticaComplejaTest {
    @Test
    fun `suma resta y producto`() {
        assertCx(4.0, 1.0, FuncionesComplejas.sumar(cx(1.0, 2.0), cx(3.0, -1.0)))
        assertCx(-2.0, 3.0, FuncionesComplejas.restar(cx(1.0, 2.0), cx(3.0, -1.0)))
        assertCx(5.0, 5.0, FuncionesComplejas.multiplicar(cx(1.0, 2.0), cx(3.0, -1.0)))
        assertCx(-1.0, 0.0, FuncionesComplejas.multiplicar(cx(0.0, 1.0), cx(0.0, 1.0)), "i·i")
    }

    @Test
    fun `division de Smith, sin desbordar con magnitudes enormes`() {
        assertCx(0.0, 1.0, FuncionesComplejas.dividir(cx(1.0, 1.0), cx(1.0, -1.0)), "(1+i)/(1−i) = i")
        assertCx(0.0, -1.0, FuncionesComplejas.dividir(cx(1.0, 0.0), cx(0.0, 1.0)), "1/i = −i")
        assertCx(1.0, 0.0, FuncionesComplejas.dividir(cx(1e200, 1e200), cx(1e200, 1e200)), "los productos a·c desbordarían con la fórmula ingenua")
        assertCx(1.0, 0.0, FuncionesComplejas.dividir(cx(1e-200, 1e-200), cx(1e-200, 1e-200)), "ni quedarse en 0 por underflow")
        val q = FuncionesComplejas.dividir(cx(1.0, 0.0), cx(1e300, 1e300))
        assertEnUlps(5e-301, q.re, 1)
        assertEnUlps(-5e-301, q.im, 1)
    }

    @Test
    fun `modulo y argumento`() {
        assertEquals(5.0, FuncionesComplejas.abs(cx(3.0, 4.0)))
        assertEnUlps(Math.sqrt(2.0) * 1e200, FuncionesComplejas.abs(cx(1e200, 1e200)), 1)
        assertEquals(PI / 2, FuncionesComplejas.arg(cx(0.0, 1.0)))
        assertEquals(PI, FuncionesComplejas.arg(cx(-1.0, 0.0)))
        assertEquals(-PI, FuncionesComplejas.arg(cx(-1.0, -0.0)), "el cero con signo elige el lado del corte")
    }

    @Test
    fun `raiz cuadrada exacta cuando lo es`() {
        assertCx(0.0, 2.0, FuncionesComplejas.sqrt(cx(-4.0, 0.0)), "√−4")
        assertCx(0.0, -2.0, FuncionesComplejas.sqrt(cx(-4.0, -0.0)), "√(−4 − 0i)")
        assertCx(2.0, 1.0, FuncionesComplejas.sqrt(cx(3.0, 4.0)), "√(3+4i) = 2+i")
        assertCx(2.0, -1.0, FuncionesComplejas.sqrt(cx(3.0, -4.0)))
        assertCx(0.0, 0.0, FuncionesComplejas.sqrt(cx(0.0, 0.0)))
        assertEnUlps(1.0e150, FuncionesComplejas.sqrt(cx(1e300, 0.0)).re, 1, "sin desbordar al escalar")
    }

    @Test
    fun `exponencial conserva el signo del cero imaginario y no inventa partes`() {
        assertCx(1.0, 0.0, FuncionesComplejas.exp(cx(0.0, 0.0)))
        assertEquals(true, 1.0 / FuncionesComplejas.exp(cx(1.0, 0.0)).im > 0, "e^(1+0i) tiene parte imaginaria +0")
        assertEquals(true, 1.0 / FuncionesComplejas.exp(cx(1.0, -0.0)).im < 0, "e^(1−0i) tiene parte imaginaria −0")
        val z = FuncionesComplejas.exp(cx(0.0, PI))
        assertEquals(-1.0, z.re)
        assertEquals(1.2246467991473532e-16, z.im, "e^(iπ) con π en IEEE no es exactamente −1: el valor exacto lo da la etiqueta")
    }

    @Test
    fun `exponencial de partes grandes devuelve el IEEE crudo (el evaluador lo convierte en error)`() {
        assertTrue(FuncionesComplejas.exp(cx(1000.0, 0.0)).re.isInfinite())
        val finito = FuncionesComplejas.exp(cx(709.0, 1.0))
        assertTrue(finito.re.isFinite() && finito.im.isFinite())
    }

    @Test
    fun `logaritmo en los cortes y en los puntos especiales`() {
        assertCx(0.0, PI, FuncionesComplejas.ln(cx(-1.0, 0.0)))
        assertCx(0.0, -PI, FuncionesComplejas.ln(cx(-1.0, -0.0)))
        assertCx(0.0, PI / 2, FuncionesComplejas.ln(cx(0.0, 1.0)))
        assertCx(0.0, 0.0, FuncionesComplejas.ln(cx(1.0, 0.0)))
        assertEnUlps(-690.7755278982137, FuncionesComplejas.ln(cx(1e-300, 0.0)).re, 1)
        assertEnUlps(690.7755278982137, FuncionesComplejas.ln(cx(1e300, 0.0)).re, 1)
    }

    @Test
    fun `potencias enteras por multiplicacion son exactas`() {
        assertCx(0.0, 2.0, FuncionesComplejas.pow(cx(1.0, 1.0), cx(2.0, 0.0)), "(1+i)^2 = 2i")
        assertCx(-1.0, 0.0, FuncionesComplejas.pow(cx(0.0, 1.0), cx(2.0, 0.0)), "i^2 = −1")
        assertCx(0.0, -1.0, FuncionesComplejas.pow(cx(0.0, 1.0), cx(3.0, 0.0)), "i^3 = −i")
        assertCx(1.0, 0.0, FuncionesComplejas.pow(cx(0.0, 1.0), cx(4.0, 0.0)), "i^4 = 1")
        assertCx(0.0, -1.0, FuncionesComplejas.pow(cx(0.0, 1.0), cx(-1.0, 0.0)), "i^−1 = −i")
        assertCx(1.0, 0.0, FuncionesComplejas.pow(cx(5.0, 7.0), cx(0.0, 0.0)), "z^0 = 1")
        assertCx(0.0, 0.0, FuncionesComplejas.pow(cx(0.0, 0.0), cx(3.0, 0.0)))
    }

    @Test
    fun `i elevado a i es real`() {
        val z = FuncionesComplejas.pow(cx(0.0, 1.0), cx(0.0, 1.0))
        assertEnUlps(0.2078795763507619, z.re, 4)
        assertEquals(0.0, z.im)
    }
}

/** Las 1513 filas de complejas.csv, agrupadas por función, comparadas componente a componente con mpmath. */
@RunWith(Parameterized::class)
class FuncionesComplejasReferenciaTest(private val nombre: String) {
    @Test
    fun `coincide con mpmath en todos los puntos (cortes de rama incluidos)`() {
        val funcion = TABLA.getValue(nombre)
        val filas = ReferenciasComplejas.funciones().filter { it.funcion == nombre }
        assertTrue(filas.size >= 90, "pocas referencias para $nombre: ${filas.size}")
        val fallos = filas.mapNotNull { f ->
            val w = funcion(Cx(f.re, f.im))
            val ulps = ULPS.getOrDefault(nombre, 8)
            val malRe = !componenteCorrecta(f.reEsperado, w.re, ulps, sueloAbsolutoLn = nombre == "ln")
            val malIm = !componenteCorrecta(f.imEsperado, w.im, ulps)
            if (malRe || malIm) "$f: esperado (${f.reEsperado}, ${f.imEsperado}) obtenido (${w.re}, ${w.im})" else null
        }
        assertTrue(fallos.isEmpty(), "$nombre falla en ${fallos.size}/${filas.size} puntos:\n" + fallos.take(12).joinToString("\n"))
    }

    companion object {
        private val TABLA: Map<String, (Cx) -> Cx> = mapOf(
            "sqrt" to FuncionesComplejas::sqrt, "exp" to FuncionesComplejas::exp, "ln" to FuncionesComplejas::ln,
            "sin" to FuncionesComplejas::sin, "cos" to FuncionesComplejas::cos, "tan" to FuncionesComplejas::tan,
            "sinh" to FuncionesComplejas::sinh, "cosh" to FuncionesComplejas::cosh, "tanh" to FuncionesComplejas::tanh,
            "asin" to FuncionesComplejas::asin, "acos" to FuncionesComplejas::acos, "atan" to FuncionesComplejas::atan,
            "asinh" to FuncionesComplejas::asinh, "acosh" to FuncionesComplejas::acosh, "atanh" to FuncionesComplejas::atanh,
        )

        /** Tolerancia por función (ulps de cada componente); 8 salvo donde se justifique. */
        private val ULPS: Map<String, Int> = emptyMap()

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun casos(): List<Array<Any>> = TABLA.keys.sorted().map { arrayOf<Any>(it) }
    }
}

class PotenciasComplejasReferenciaTest {
    @Test
    fun `z elevado a w coincide con mpmath (modulo relativo 1e-14, rama principal)`() {
        val filas = ReferenciasComplejas.potencias()
        assertTrue(filas.size >= 100)
        val fallos = filas.mapNotNull { f ->
            val r = FuncionesComplejas.pow(Cx(f.re, f.im), Cx(f.wRe, f.wIm))
            val modulo = Math.hypot(f.reEsperado, f.imEsperado)
            val error = Math.hypot(r.re - f.reEsperado, r.im - f.imEsperado)
            if (error > 1e-14 * modulo) "(${f.re},${f.im})^(${f.wRe},${f.wIm}): esperado (${f.reEsperado}, ${f.imEsperado}) obtenido (${r.re}, ${r.im})" else null
        }
        assertTrue(fallos.isEmpty(), "falla en ${fallos.size}/${filas.size}:\n" + fallos.take(12).joinToString("\n"))
    }
}
