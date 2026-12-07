package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.deriv.PasoComplejo
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 22C (M01): derivación simbólica. Referencias del fichero: d/dx sin(x²) = 2x·cos(x²); d/dx xˣ = xˣ(ln x + 1) con x > 0; derivar y evaluar
 * frente al paso complejo (4A) en 200 expresiones al azar; órdenes sucesivos, parciales, grados, especiales y lo que no se deriva se dice.
 */
class DerivacionTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun e(t: String): Expr = (Simbolico.leer(t) as Analizado.Ok).valor
    private fun d(t: String, x: String = "x", orden: Int = 1, s: Supuestos = Supuestos(), modo: ModoAngulo = ModoAngulo.RADIANES, contexto: Contexto? = null) =
        assertIs<Resultado.Exito<DerivadaSimbolica>>(Derivar.calcular(t, x, orden, s, modo, contexto, ctx), (Derivar.calcular(t, x, orden, s, modo, contexto, ctx) as? Resultado.Fallo)?.error?.mensaje).valor

    private fun valor(texto: String, vars: List<String>, punto: DoubleArray, modo: ModoAngulo = ModoAngulo.RADIANES): Double {
        val c = Contexto().also { it.modoAngulo = modo }
        return (CompiladorReal.compilar(texto, vars, c) as Analizado.Ok).valor.evaluar(punto)
    }

    @Test
    fun `las referencias del fichero - sin de x cuadrado y x elevado a x`() {
        assertEquals(e("2x*cos(x^2)"), d("sin(x^2)").resultado)
        assertEquals(e("x^x*(ln(x) + 1)"), d("x^x", s = Supuestos(positivos = setOf("x"))).resultado)
        // sin el supuesto, también (la cancelación x·x⁻¹ amplía el dominio, y xˣ ya exige x > 0), con su condición
        assertEquals(e("x^x*(ln(x) + 1)"), d("x^x").resultado)
        assertEquals(e("3x^2 - 2"), d("x^3 - 2x - 5").resultado)
        assertEquals(e("cos(x)/sin(x)"), d("ln(sin(x))").resultado)
        assertEquals(e("exp(x) + x*exp(x)"), d("x*exp(x)").resultado)
        assertEquals(e("-1/x^2"), d("1/x").resultado)
        assertEquals(e("1/(2*sqrt(x))"), d("sqrt(x)").resultado)
    }

    /** Una expresión analítica al azar en x (sin cortes de rama en el punto: los ln y √ van sobre 1 + u² o 2 + u²). */
    private fun aleatoria(rng: Rng, profundidad: Int): String {
        if (profundidad == 0 || rng.siguienteInt(4) == 0) return if (rng.siguienteInt(3) == 0) "${1 + rng.siguienteInt(5)}" else "x"
        val a = aleatoria(rng, profundidad - 1)
        return when (rng.siguienteInt(11)) {
            0 -> "sin($a)"
            1 -> "cos($a)"
            2 -> "exp($a/3)"
            3 -> "ln(1 + ($a)^2)"
            4 -> "sqrt(2 + ($a)^2)"
            5 -> "atan($a)"
            6 -> "($a)^${2 + rng.siguienteInt(2)}"
            7 -> "($a) + (${aleatoria(rng, profundidad - 1)})"
            8 -> "($a) - (${aleatoria(rng, profundidad - 1)})"
            9 -> "($a)*(${aleatoria(rng, profundidad - 1)})"
            else -> "($a)/(2 + (${aleatoria(rng, profundidad - 1)})^2)"
        }
    }

    @Test
    fun `200 expresiones al azar - la derivada evaluada coincide con el paso complejo`() {
        val rng = Rng(220)
        val c = Contexto()
        var comprobadas = 0
        repeat(200) {
            val f = aleatoria(rng, 4)
            val r = d(f)
            val texto = Simbolico.aTexto(r.resultado)
            for (k in 0 until 3) {
                val x = 0.3 + 1.7 * rng.siguienteDouble()
                val pc = (PasoComplejo.derivar(f, listOf("x"), doubleArrayOf(x), 0, c, ctx) as Resultado.Exito).valor.valor
                val sim = valor(texto, listOf("x"), doubleArrayOf(x))
                assertTrue(abs(sim - pc) <= 1e-12 * max(1.0, abs(pc)), "f = $f, f′ = $texto en x = $x: $sim frente a $pc")
                comprobadas++
            }
        }
        assertEquals(600, comprobadas)
    }

    @Test
    fun `ordenes sucesivos, parciales y la escala`() {
        assertEquals(e("120"), d("x^5", orden = 5).resultado)
        assertEquals(Expr.CERO, d("x^5", orden = 6).resultado)
        assertEquals(e("-sin(x)"), d("sin(x)", orden = 2).resultado)
        assertEquals(e("sin(x)"), d("sin(x)", orden = 4).resultado)
        assertEquals(e("2x*y + y*cos(x*y)"), d("x^2*y + sin(x*y)", "x").resultado)
        assertEquals(e("x^2 + x*cos(x*y)"), d("x^2*y + sin(x*y)", "y").resultado)
        assertEquals(e("2e8*x"), d("1e8*x^2").resultado)
        assertEquals(e("2e-8*x"), d("1e-8*x^2").resultado)
        // una constante respecto de x
        assertEquals(Expr.CERO, d("y^2 + pi", "x").resultado)
    }

    @Test
    fun `grados, no analiticas con su condicion y especiales frente a diferencias`() {
        // en grados, d sin(x)/dx = (π/180)·cos x
        val g = d("sin(x)", modo = ModoAngulo.GRADOS)
        assertEquals(PI / 180 * kotlin.math.cos(30 * PI / 180), valor(Simbolico.aTexto(g.resultado), listOf("x"), doubleArrayOf(30.0), ModoAngulo.GRADOS), 1e-15)
        // fase 28A: Fresnel y Si no dependen de la unidad de ángulo; su derivada en grados sigue siendo cos(πx²/2) y sin(x)/x en radianes
        assertEquals(kotlin.math.cos(PI * 0.36 / 2), valor(Simbolico.aTexto(d("fresnelc(x)", modo = ModoAngulo.GRADOS).resultado), listOf("x"), doubleArrayOf(0.6), ModoAngulo.GRADOS), 1e-15)
        assertEquals(kotlin.math.sin(0.6) / 0.6, valor(Simbolico.aTexto(d("sinint(x)", modo = ModoAngulo.GRADOS).resultado), listOf("x"), doubleArrayOf(0.6), ModoAngulo.GRADOS), 1e-15)
        // |x|: sign(x) con x ≠ 0; floor: 0 fuera de los enteros
        val a = d("abs(x)")
        assertEquals(e("sign(x)"), a.resultado)
        assertTrue(a.condiciones.any { "x ≠ 0" in it })
        val fl = d("floor(x)")
        assertEquals(Expr.CERO, fl.resultado)
        assertTrue(fl.condiciones.isNotEmpty())
        // especiales con derivada cerrada, comprobadas con diferencias centradas de Richardson
        for ((f, x) in listOf("erf(x)" to 0.4, "erfc(2x)" to 0.3, "lambertw(x)" to 1.2, "besselj(0, x)" to 2.1, "besselj(2, x^2)" to 1.1, "besseli(1, x)" to 0.7,
            "besselk(0, x)" to 1.3, "bessely(1, x)" to 2.2, "ellipk(x)" to 0.4, "ellipe(x)" to 0.3, "erfinv(x/2)" to 0.6, "atan2(x^2, x + 1)" to 0.8, "hypot(x, 2)" to 1.5,
            "root(x, 3)" to 2.0, "cbrt(x)" to 1.7, "log(x)" to 3.0, "log2(x)" to 3.0, "log(x, 5)" to 2.0, "tanh(x)" to 0.4, "acosh(x)" to 1.5, "asin(x)" to 0.2,
            // fase 28A
            "fresnelc(x)" to 0.7, "fresnels(2x)" to 0.4, "ei(x)" to 1.3, "ei(-x)" to 0.6, "expint(x)" to 0.8, "sinint(x^2)" to 0.9, "cosint(x)" to 1.7,
            "legendre(5, x)" to 0.3, "chebyshevt(4, x)" to 0.6, "chebyshevu(3, x)" to 0.2, "hermite(4, x)" to 1.1, "laguerre(3, x)" to 2.5, "legendre(0, x^2)" to 0.4)) {
            val r = d(f)
            val texto = Simbolico.aTexto(r.resultado)
            val h = 1e-4
            fun v(t: Double) = valor(f, listOf("x"), doubleArrayOf(t))
            val d1 = (v(x + h) - v(x - h)) / (2 * h)
            val d2 = (v(x + h / 2) - v(x - h / 2)) / h
            val rich = (4 * d2 - d1) / 3
            assertEquals(rich, valor(texto, listOf("x"), doubleArrayOf(x)), 1e-8 * max(1.0, abs(rich)), "$f → $texto")
        }
        // lo que no tiene derivada simbólica aquí, se dice
        for (f in listOf("zeta(x)", "gamma(x)", "max(x, 1)", "beta(x, 2)", "mod(x, 2) + nCr(x, 2)", "airyai(x)", "digamma(x)", "hermite(x, 2)")) {
            val r = Derivar.calcular(f, "x", 1, Supuestos(), ModoAngulo.RADIANES, null, ctx)
            assertIs<Resultado.Fallo>(r, f)
            assertTrue("derivada simbólica" in r.error.mensaje, r.error.mensaje)
        }
    }

    @Test
    fun `sum termino a termino y las funciones del usuario expandidas`() {
        val s = d("sum(x^k/fact(k), k, 0, 6)")
        val x = 0.9
        val esperado = (0..5).sumOf { k -> Math.pow(x, k.toDouble()) / (1..k).fold(1.0) { a, b -> a * b } }
        assertEquals(esperado, valor(Simbolico.aTexto(s.resultado), listOf("x"), doubleArrayOf(x)), 1e-14)
        // una función del usuario se sustituye por su definición
        val c = Contexto()
        Interprete(c).ejecutar("f(t) = t^3 + sin(t)")
        assertEquals(e("6x^5 + 2x*cos(x^2)"), d("f(x^2)", contexto = c).resultado)
        // y una variable de la sesión es un símbolo (no se sustituye su valor)
        Interprete(c).ejecutar("a = 3")
        assertEquals(e("2a*x"), d("a*x^2", contexto = c).resultado)
    }
}
