package es.rafael.calcnumerica.core.approx

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorComplejo
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.FuncionCompleja
import es.rafael.calcnumerica.core.expr.FuncionReal
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Aproximación de funciones (fase 17E): Taylor por la fórmula de Cauchy, Chebyshev adaptativo y Padé por SVD. */
class AproximacionTest {
    private fun complejo(f: String): FuncionCompleja = (CompiladorComplejo.compilar(f, listOf("x")) as Analizado.Ok).valor
    private fun real(f: String): (Double) -> Double = (CompiladorReal.compilar(f, listOf("x")) as Analizado.Ok<FuncionReal>).valor.let { fr -> { x -> fr.evaluar(doubleArrayOf(x)) } }

    private fun taylor(f: String, c: Double, n: Int) = assertIs<Resultado.Exito<AproxTaylor>>(Taylor.coeficientes(complejo(f), c, n), f).valor

    @Test
    fun `taylor de exp, sin, 1 entre 1 menos x y ln en un punto`() {
        var fact = 1.0
        val e = taylor("exp(x)", 0.0, 15)
        for (k in 0..15) {
            if (k > 0) fact *= k
            assertEquals(1 / fact, e.coeficientes[k], 1e-12 / fact, "exp, a$k")
        }
        // sin: pares nulos, impares ±1/k!. Con la tolerancia de exp (1e-12/k!): el círculo elegido depende del último bit de sin y cos (en la
        // JVM son intrínsecas de la máquina; en la web, fdlibm) y con él el error de a₃ va de 1e-16 a 5e-14. Lo que no puede cambiar: el
        // error real queda dentro del que declara el método
        val s = taylor("sin(x)", 0.0, 7)
        assertEquals(1.0, s.coeficientes[1], 1e-12)
        assertEquals(-1.0 / 6, s.coeficientes[3], 1e-12 / 6)
        assertEquals(0.0, s.coeficientes[2], 1e-12 / 2)
        for ((k, exacto) in listOf(1 to 1.0, 2 to 0.0, 3 to -1.0 / 6)) {
            assertTrue(abs(s.coeficientes[k] - exacto) <= s.errores[k], "sin, a$k: error ${abs(s.coeficientes[k] - exacto)} > declarado ${s.errores[k]}")
        }
        // 1/(1 − x): radio de convergencia 1 (el círculo de Cauchy debe quedar dentro); todos los coeficientes valen 1
        val g = taylor("1/(1-x)", 0.0, 20)
        for (k in 0..20) assertEquals(1.0, g.coeficientes[k], 1e-10, "1/(1−x), a$k")
        // ln(x) alrededor de 2: a₀ = ln 2, aₖ = (−1)^(k+1)/(k·2ᵏ)
        val l = taylor("ln(x)", 2.0, 6)
        assertEquals(ln(2.0), l.coeficientes[0], 1e-14)
        for (k in 1..6) assertEquals((if (k % 2 == 1) 1.0 else -1.0) / (k * Math.pow(2.0, k.toDouble())), l.coeficientes[k], 1e-12, "ln, a$k")
        // ln(1 + x) en 0: el círculo no puede cruzar el corte de rama de x < −1 (a₀ = 0, a₁ = 1, a₂ = −½)
        val l1 = taylor("ln(1+x)", 0.0, 3)
        assertEquals(0.0, l1.coeficientes[0], 1e-15); assertEquals(1.0, l1.coeficientes[1], 1e-13); assertEquals(-0.5, l1.coeficientes[2], 1e-13)
        assertTrue(l1.radio < 1.0)
        // el polinomio se evalúa en (x − c)
        assertEquals(exp(0.3), e.evaluar(0.3), 1e-13)
    }

    @Test
    fun `taylor rechaza lo no analitico`() {
        val r = assertIs<Resultado.Fallo>(Taylor.desdeExpresion("abs(x)", "x", es.rafael.calcnumerica.core.expr.Contexto(), 0.0, 3))
        assertTrue("abs" in r.error.mensaje)
        assertIs<Resultado.Exito<AproxTaylor>>(Taylor.desdeExpresion("cos(x)", "x", es.rafael.calcnumerica.core.expr.Contexto(), 0.0, 3))
    }

    @Test
    fun `chebyshev adaptativo hasta la precision de maquina`() {
        val e = assertIs<Resultado.Exito<AproxChebyshev>>(Chebyshev.interpolante(real("exp(x)"), -1.0, 1.0, null)).valor
        assertTrue(e.grado in 12..20, "grado de exp en [−1, 1]: ${e.grado}")
        // el error de Chebyshev es relativo al máximo de |f| en el intervalo (e), no a cada valor
        for (x in listOf(-1.0, -0.3, 0.0, 0.77, 1.0)) assertEquals(exp(x), e.evaluar(x), 3e-15 * exp(1.0))
        // Runge: converge (geométricamente) con más grado
        val r = assertIs<Resultado.Exito<AproxChebyshev>>(Chebyshev.interpolante(real("1/(1+25*x^2)"), -1.0, 1.0, null)).valor
        assertTrue(r.grado in 100..300, "grado de Runge: ${r.grado}")
        assertEquals(1 / (1 + 25 * 0.31 * 0.31), r.evaluar(0.31), 1e-14)
        // en otro intervalo
        val s = assertIs<Resultado.Exito<AproxChebyshev>>(Chebyshev.interpolante(real("sqrt(x)"), 1.0, 4.0, null)).valor
        assertEquals(sqrt(2.5), s.evaluar(2.5), 1e-14)
        // |x| no es suave: con tolerancia de máquina no converge (es un fallo, no un resultado); con grado fijo da su error medido
        assertIs<Resultado.Fallo>(Chebyshev.interpolante(real("abs(x)"), -1.0, 1.0, null))
        val a = assertIs<Resultado.Exito<AproxChebyshev>>(Chebyshev.interpolante(real("abs(x)"), -1.0, 1.0, 40)).valor
        assertEquals(40, a.grado)
        val err = (0..2000).maxOf { k -> val x = -1 + 2.0 * k / 2000; abs(abs(x) - a.evaluar(x)) }
        assertTrue(err < 0.05 && err > 1e-4, "error de |x| con grado 40: $err")
    }

    @Test
    fun `pade de exp, de ln y de una racional`() {
        // [2/2] de exp: (1 + x/2 + x²/12)/(1 − x/2 + x²/12), con polos 3 ± i√3
        val c = DoubleArray(5) { k -> 1.0 / (1..k).fold(1.0) { a, j -> a * j } }
        val p = assertIs<Resultado.Exito<AproxPade>>(Pade.aproximante(c, 2, 2)).valor
        assertEquals(1.0, p.numerador[0], 1e-14); assertEquals(0.5, p.numerador[1], 1e-14); assertEquals(1.0 / 12, p.numerador[2], 1e-14)
        assertEquals(1.0, p.denominador[0], 0.0); assertEquals(-0.5, p.denominador[1], 1e-14); assertEquals(1.0 / 12, p.denominador[2], 1e-14)
        assertTrue(p.polosRe.all { abs(it - 3.0) < 1e-12 } && p.polosIm.map { abs(it) }.all { abs(it - sqrt(3.0)) < 1e-12 }, "polos")
        assertEquals(exp(0.5), p.evaluar(0.5), 1e-3)
        // [1/1] de ln(1 + x) = x/(1 + x/2)
        val l = assertIs<Resultado.Exito<AproxPade>>(Pade.aproximante(doubleArrayOf(0.0, 1.0, -0.5), 1, 1)).valor
        assertEquals(0.0, l.numerador[0], 1e-15); assertEquals(1.0, l.numerador[1], 1e-14); assertEquals(0.5, l.denominador[1], 1e-14)
        // 1/(1 − x) con [0/1] es exacta (y un [2/2] degenerado se reduce sin dividir por cero)
        val g = assertIs<Resultado.Exito<AproxPade>>(Pade.aproximante(DoubleArray(5) { 1.0 }, 2, 2)).valor
        assertEquals(1.0 / (1 - 0.3), g.evaluar(0.3), 1e-13)
        assertTrue(g.gradoDenominador <= 1, "el [2/2] de 1/(1−x) se reduce a [0/1]: ${g.gradoNumerador}/${g.gradoDenominador}")
    }

    @Test
    fun `error maximo y expresiones guardables`() {
        val t = taylor("exp(x)", 0.0, 4)
        val err = ErrorAproximacion.maximo(real("exp(x)"), { t.evaluar(it) }, -1.0, 1.0)
        assertTrue(abs(err.error - (exp(1.0) - (1 + 1 + 0.5 + 1.0 / 6 + 1.0 / 24))) < 1e-12, "el mayor error de Taylor de grado 4 en [−1, 1] está en x = 1: ${err.error}")
        // la expresión de Taylor reproduce sus valores
        val expr = t.expresion("x")
        val fe = real(expr)
        assertEquals(t.evaluar(0.7), fe(0.7), 1e-15)
        val ch = (Chebyshev.interpolante(real("exp(x)"), 0.0, 2.0, null) as Resultado.Exito).valor
        val fc = real(ch.expresion("x")!!)
        assertEquals(ch.evaluar(1.3), fc(1.3), 1e-13)
        assertTrue(fc(3.0).isNaN(), "fuera de [a, b] la fórmula de Chebyshev no está definida")
    }
}
