package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.linalg.Racional
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 22A (T1): el núcleo simbólico. La forma canónica es única; la ida y vuelta al lenguaje de la calculadora conserva el valor; ninguna regla se
 * aplica sin su hipótesis; la comprobación por evaluación (racionales exactos o doubles a 8 ulp de la escala) detecta una simplificación falsa.
 */
class NucleoSimbolicoTest {
    private fun e(t: String): Expr = (Simbolico.leer(t) as Analizado.Ok).valor

    private fun valor(texto: String, x: Double, y: Double = 0.7): Double {
        val c = Contexto()
        return (CompiladorReal.compilar(texto, listOf("x", "y"), c) as Analizado.Ok).valor.evaluar(doubleArrayOf(x, y))
    }

    @Test
    fun `la forma canonica es unica - el orden y la agrupacion no cambian el arbol`() {
        assertEquals(e("4x + 2y"), e("x + 2*y + 3*x"))
        assertEquals(e("2y + 4x"), e("x + 2*y + 3*x"))
        assertEquals(e("x^2*y"), e("x*y*x"))
        assertEquals(e("x^3"), e("x*x^2"))
        assertEquals(Expr.CERO, e("(x + 1) - (1 + x)"))
        assertEquals(e("x/2"), e("2/4*x"))
        assertEquals(e("1/2*x"), e("0.5x"))
        assertEquals(Expr.Num(Racional.de(8)), e("2^3"))
        assertEquals(Expr.Num(Racional(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(8))), e("2^-3"))
        assertEquals(e("exp(x)"), e("e^x"))
        assertEquals(e("sqrt(x)"), e("x^(1/2)"))
        assertEquals(Expr.Num(Racional.de(3)), e("sqrt(9)"))
        assertEquals(e("sin(x)^2 + 1"), e("1 + sin(x)*sin(x)"))
        // permutaciones al azar de una suma de 12 términos dan el mismo árbol
        val terminos = listOf("3x^2", "-y", "sin(x)", "2", "x*y", "-5x", "y^3", "ln(x)", "x/7", "-1/3", "cos(y)*x", "x^4")
        val rng = Rng(22)
        val base = e(terminos.joinToString(" + "))
        repeat(20) {
            val p = terminos.toMutableList()
            for (i in p.indices.reversed()) { val j = rng.siguienteInt(i + 1); val t = p[i]; p[i] = p[j]; p[j] = t }
            assertEquals(base, e(p.joinToString(" + ")))
        }
    }

    @Test
    fun `sin hipotesis no se cancela lo que cambia el dominio`() {
        // x/x no es 1 en x = 0: solo con el supuesto x ≠ 0
        assertNotEquals(Expr.UNO, e("x/x"))
        assertEquals(Expr.UNO, Simbolico.simplificar(e("x/x"), Supuestos(noNulos = setOf("x"))).expr)
        // pero x²·x³ = x⁵ y x⁻¹·x⁻² = x⁻³ siempre
        assertEquals(e("x^5"), e("x^2*x^3"))
        assertEquals(e("1/x^3"), e("x^-1*x^-2"))
        // (x^(1/2))^2 = x solo con x ≥ 0 (x > 0 aquí)
        assertNotEquals(e("x"), e("sqrt(x)^2"))
        assertEquals(e("x"), Simbolico.simplificar(e("sqrt(x)^2"), Supuestos(positivos = setOf("x"))).expr)
    }

    @Test
    fun `sqrt de x cuadrado - abs de x con x real y x con x positiva, y cada regla con y sin su hipotesis`() {
        val r = Simbolico.simplificar(e("sqrt(x^2)"), Supuestos())
        assertEquals(e("abs(x)"), r.expr)
        assertTrue(r.pasos.isNotEmpty())
        val p = Simbolico.simplificar(e("sqrt(x^2)"), Supuestos(positivos = setOf("x")))
        assertEquals(e("x"), p.expr)
        assertTrue(p.pasos.any { "x > 0" in it.condicion.orEmpty() })
        // e^(ln x) = x con x > 0; sin el supuesto se queda
        assertEquals(e("exp(ln(x))"), Simbolico.simplificar(e("exp(ln(x))"), Supuestos()).expr)
        assertEquals(e("x"), Simbolico.simplificar(e("exp(ln(x))"), Supuestos(positivos = setOf("x"))).expr)
        // ln(e^x) = x con x real: siempre en los reales
        assertEquals(e("x"), Simbolico.simplificar(e("ln(exp(x))"), Supuestos()).expr)
        // |x| = x con x > 0
        assertEquals(e("abs(x)"), Simbolico.simplificar(e("abs(x)"), Supuestos()).expr)
        assertEquals(e("x"), Simbolico.simplificar(e("abs(x)"), Supuestos(positivos = setOf("x"))).expr)
        // (x²)^(1/2·3)… (xᵃ)ᵇ = x^(ab) con x > 0
        assertEquals(e("(x^2)^(1/3)"), Simbolico.simplificar(e("(x^2)^(1/3)"), Supuestos()).expr)
        assertEquals(e("x^(2/3)"), Simbolico.simplificar(e("(x^2)^(1/3)"), Supuestos(positivos = setOf("x"))).expr)
        // cada paso dice su regla y, si la tiene, su condición
        for (paso in p.pasos) assertTrue(paso.regla.isNotEmpty())
        // ninguna regla de la tabla se aplica sin su hipótesis: se recorren todas
        for (regla in Reglas.TODAS) {
            val sin = regla.ejemplo?.let { (t, _) -> Simbolico.simplificar(e(t), Supuestos()) } ?: continue
            if (regla.hipotesis != null) assertTrue(sin.pasos.none { it.regla == regla.nombre }, "${regla.nombre} se aplicó sin «${regla.hipotesis}»")
            val con = Simbolico.simplificar(e(regla.ejemplo.first), regla.supuestosEjemplo)
            assertEquals(e(regla.ejemplo.second), con.expr, regla.nombre)
        }
    }

    @Test
    fun `ida y vuelta - texto, arbol, texto de la calculadora con el mismo valor`() {
        val casos = listOf(
            "x^2 - 3x + 2", "(x + 1)/(x - 2)", "2*sin(x)^2 + cos(3x)", "exp(-x^2/2)/sqrt(2pi)", "x^(1/3) + y^(-2)", "ln(x)*log(x, 2) + abs(x - y)",
            "-x", "1 - x - y", "atan2(y, x) + hypot(x, y)", "x/(y*(x + 1))", "(x - 1)^3 - 2(x - 1)^2", "5!", "200*10%", "root(x, 3) - cbrt(x)",
            "sinh(x)/cosh(x) - tanh(x)", "x^y", "e^(x*y)", "1/(1/x + 1/y)",
        )
        for (t in casos) {
            val ex = e(t)
            val texto = Simbolico.aTexto(ex)
            // se vuelve a leer igual
            assertEquals(ex, e(texto), "$t → $texto")
            for (x in doubleArrayOf(0.37, 1.9, 3.3)) {
                val a = valor(t, x)
                val b = valor(texto, x)
                if (a.isNaN()) assertTrue(b.isNaN(), "$t en $x: $b") else assertTrue(abs(a - b) <= 1e-13 * max(1.0, abs(a)), "$t → $texto en $x: $a frente a $b")
            }
        }
        // lo que no es simbólico se dice
        for (t in listOf("[1, 2]", "x < 2", "3{m}", "2 ± 0.1", "x[1]")) assertIs<Analizado.Error>(Simbolico.leer(t), t)
        // el orden de escritura: de mayor a menor grado y el número al final
        assertEquals("x^2 - 3*x + 2", Simbolico.aTexto(e("2 - 3x + x^2")))
        assertEquals("-x - y + 1", Simbolico.aTexto(e("1 - x - y")))
        assertEquals("x*y/(2*z)", Simbolico.aTexto(e("x*y/(2z)")))
        // y la escala: coeficientes de 1e-8 y 1e8 son racionales exactos
        assertEquals(e("x/100000000"), e("1e-8*x"))
        assertEquals("100000000*x", Simbolico.aTexto(e("1e8x")))
    }

    @Test
    fun `equivalencia por evaluacion - exacta con racionales y en doubles con trascendentes, y detecta lo falso`() {
        val real = Supuestos()
        val positiva = Supuestos(positivos = setOf("x", "y"))
        assertTrue(Equivalencia.comprobar(e("(x^2 - 1)/(x - 1)"), e("x + 1"), real).equivalentes)
        assertTrue(Equivalencia.comprobar(e("(x + 1)^2"), e("x^2 + 2x + 1"), real).let { it.equivalentes && it.exacta })
        assertTrue(Equivalencia.comprobar(e("sin(x)^2 + cos(x)^2"), Expr.UNO, real).equivalentes)
        // lo falso: √(x²) no es x con x real, ln(xy) no es ln x + ln y con x, y reales
        val falso = Equivalencia.comprobar(e("sqrt(x^2)"), e("x"), real)
        assertTrue(!falso.equivalentes)
        assertNotNull(falso.contraejemplo)
        assertTrue(falso.contraejemplo.getValue("x") < 0)
        assertTrue(!Equivalencia.comprobar(e("ln(x*y)"), e("ln(x) + ln(y)"), real).equivalentes)
        assertTrue(Equivalencia.comprobar(e("ln(x*y)"), e("ln(x) + ln(y)"), positiva).equivalentes)
        // una diferencia de 1e-6 se ve aunque los dos lados sean grandes
        assertTrue(!Equivalencia.comprobar(e("exp(x) + 1e-6"), e("exp(x)"), real).equivalentes)
        // 50 puntos con semilla: el mismo resultado dos veces
        val a = Equivalencia.comprobar(e("sqrt(x^2)"), e("x"), real)
        assertEquals(falso.contraejemplo, a.contraejemplo)
        assertNull(Equivalencia.comprobar(e("x"), e("x"), real).contraejemplo)
    }

    @Test
    fun `sustituir y expandir`() {
        assertEquals(e("(y + 1)^2 + 3"), Simbolico.sustituir(e("x^2 + 3"), "x", e("y + 1")))
        assertEquals(e("y^2 + 2y + 4"), Simbolico.expandir(Simbolico.sustituir(e("x^2 + 3"), "x", e("y + 1"))))
        assertEquals(e("x^3 + 3x^2 + 3x + 1"), Simbolico.expandir(e("(x + 1)^3")))
        assertEquals(e("x^2 - y^2"), Simbolico.expandir(e("(x - y)(x + y)")))
        assertEquals(e("a*c + a*d + b*c + b*d"), Simbolico.expandir(e("(a + b)(c + d)")))
        // expandir no toca lo de dentro de una función
        assertEquals(e("sin((x + 1)^2)"), Simbolico.expandir(e("sin((x + 1)^2)")))
        assertTrue(Equivalencia.comprobar(e("(2x - 3)^5"), Simbolico.expandir(e("(2x - 3)^5")), Supuestos()).let { it.equivalentes && it.exacta })
    }
}
