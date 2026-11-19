package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 22B (M02): simplificación algebraica. Referencias analíticas: (x² − 1)/(x − 1) → x + 1 SOLO con x ≠ 1; √(x²) → |x| (real) y → x (x > 0);
 * x⁴ − 1 = (x − 1)(x + 1)(x² + 1); (x + 1)³ desarrollado y factorizado; el MCD de polinomios con coeficientes enormes, exacto.
 */
class SimplificacionTest {
    private fun e(t: String): Expr = (Simbolico.leer(t) as Analizado.Ok).valor
    private fun p(vararg c: Long) = Polinomio(c.map { Racional.de(it) })
    private fun simplificar(t: String, s: Supuestos = Supuestos(), formato: Formato = Formato.DESARROLLADO, modo: ModoAngulo = ModoAngulo.RADIANES) =
        assertIs<Resultado.Exito<ResultadoSimplificacion>>(Simplificador.simplificar(e(t), s, formato, modo)).valor

    @Test
    fun `polinomios - division con resto, MCD de Euclides y derivada, exactos`() {
        val a = p(-1, 0, 1) // x² − 1
        val b = p(-1, 1) // x − 1
        val (q, r) = a.dividir(b)
        assertEquals(p(1, 1), q)
        assertTrue(r.esCero)
        assertEquals(p(-1, 1), Polinomio.mcd(a, p(1, -2, 1))) // mcd(x² − 1, (x − 1)²) = x − 1 (mónico)
        assertEquals(p(0, 2), a.derivada())
        // coeficientes enormes: (x − 10^30)·(x + 7) y (x − 10^30)·(x − 3)
        val g = BigInteger.TEN.pow(30)
        val raiz = Polinomio(listOf(Racional(g.negate(), BigInteger.ONE), Racional.UNO))
        val m = Polinomio.mcd(raiz * p(7, 1), raiz * p(-3, 1))
        assertEquals(raiz, m)
        // fracciones: 1/3 x + 1/2 dividido por 2/3: exacto
        val h = Polinomio(listOf(Racional.leer("1/2")!!, Racional.leer("1/3")!!))
        assertEquals(Polinomio(listOf(Racional.leer("3/4")!!, Racional.leer("1/2")!!)), h.dividir(Polinomio(listOf(Racional.leer("2/3")!!))).first)
    }

    @Test
    fun `factorizacion sobre Q - libre de cuadrados y raices racionales`() {
        val f = Factorizar.factorizar(p(-1, 0, 0, 0, 1)) // x⁴ − 1
        assertEquals(setOf(p(-1, 1), p(1, 1), p(1, 0, 1)), f.factores.map { it.first }.toSet())
        assertTrue(f.factores.all { it.second == 1 })
        val cubo = Factorizar.factorizar(p(1, 3, 3, 1)) // (x + 1)³
        assertEquals(listOf(p(1, 1) to 3), cubo.factores)
        // 6x² − x − 2 = (2x + 1)(3x − 2): raíces −1/2 y 2/3 con contenido 6
        val r = Factorizar.factorizar(p(-2, -1, 6))
        assertEquals(Racional.de(6), r.contenido)
        assertEquals(setOf(Polinomio(listOf(Racional.leer("1/2")!!, Racional.UNO)), Polinomio(listOf(Racional.leer("-2/3")!!, Racional.UNO))), r.factores.map { it.first }.toSet())
        // x² − 2 es irreducible sobre ℚ
        assertEquals(listOf(p(-2, 0, 1) to 1), Factorizar.factorizar(p(-2, 0, 1)).factores)
        // el producto de los factores es el polinomio
        for (poli in listOf(p(-1, 0, 0, 0, 1), p(12, -16, -3, 4, 1), p(0, 0, 5, -5))) {
            val fz = Factorizar.factorizar(poli)
            val prod = fz.factores.fold(Polinomio(listOf(fz.contenido))) { acc, (g, k) -> var a = acc; repeat(k) { a = a * g }; a }
            assertEquals(poli, prod, "$poli")
        }
    }

    @Test
    fun `fraccion racional - x cuadrado menos 1 entre x menos 1 es x mas 1 solo con x distinto de 1`() {
        val r = simplificar("(x^2 - 1)/(x - 1)")
        assertEquals(e("x + 1"), r.resultado)
        assertTrue(r.condiciones.any { it == "x ≠ 1" }, "${r.condiciones}")
        assertTrue(r.comprobacion.equivalentes && r.comprobacion.exacta)
        assertTrue(r.operacionesDespues < r.operacionesAntes)
        // con varios factores: (x² − 4)/(x² + x − 6) = (x + 2)/(x + 3), con x ≠ 2
        val s = simplificar("(x^2 - 4)/(x^2 + x - 6)")
        assertEquals(e("(x + 2)/(x + 3)"), s.resultado)
        assertTrue("x ≠ 2" in s.condiciones)
        // denominador común: 1/x + 1/(x + 1) = (2x + 1)/(x(x + 1)) en desarrollado: (2x + 1)/(x^2 + x)
        assertEquals(e("(2x + 1)/(x^2 + x)"), simplificar("1/x + 1/(x + 1)").resultado)
        assertEquals(e("(2x + 1)/(x*(x + 1))"), simplificar("1/x + 1/(x + 1)", formato = Formato.FACTORIZADO).resultado)
        // nada que cancelar: sin condiciones
        assertTrue(simplificar("(x + 1)/(x + 2)").condiciones.isEmpty())
    }

    @Test
    fun `raices, valor absoluto, logaritmos y potencias con sus supuestos`() {
        assertEquals(e("abs(x)"), simplificar("sqrt(x^2)").resultado)
        val pos = simplificar("sqrt(x^2)", Supuestos(positivos = setOf("x")))
        assertEquals(e("x"), pos.resultado)
        assertTrue(pos.condiciones.any { "x > 0" in it })
        // ln(x·y) = ln x + ln y solo con x, y > 0
        assertEquals(e("ln(x*y)"), simplificar("ln(x*y)").resultado)
        assertEquals(e("ln(x) + ln(y)"), simplificar("ln(x*y)", Supuestos(positivos = setOf("x", "y"))).resultado)
        // ln(x³) = 3 ln x con x > 0
        assertEquals(e("3*ln(x)"), simplificar("ln(x^3)", Supuestos(positivos = setOf("x"))).resultado)
        // e^(2 ln x) = x² con x > 0
        assertEquals(e("x^2"), simplificar("exp(2*ln(x))", Supuestos(positivos = setOf("x"))).resultado)
    }

    @Test
    fun `identidades trigonometricas seguras y angulos notables en radianes y en grados`() {
        assertEquals(Expr.UNO, simplificar("sin(x)^2 + cos(x)^2").resultado)
        assertEquals(e("3"), simplificar("3sin(2x)^2 + 3cos(2x)^2").resultado)
        assertEquals(e("-sin(x)"), simplificar("sin(-x)").resultado)
        assertEquals(e("cos(x)"), simplificar("cos(-x)").resultado)
        assertEquals(e("1/2"), simplificar("sin(pi/6)").resultado)
        assertEquals(e("sqrt(3)/2"), simplificar("cos(pi/6)").resultado)
        assertEquals(e("sqrt(2)/2"), simplificar("sin(pi/4)").resultado)
        assertEquals(Expr.CERO, simplificar("sin(pi)").resultado)
        assertEquals(e("-1"), simplificar("cos(pi)").resultado)
        assertEquals(e("1/2"), simplificar("sin(30)", modo = ModoAngulo.GRADOS).resultado)
        // sin(30) en radianes no es 1/2: se queda
        assertEquals(e("sin(30)"), simplificar("sin(30)").resultado)
        // y cada paso trigonométrico se comprueba por evaluación
        assertTrue(simplificar("2sin(x)^2 + 2cos(x)^2 + x").comprobacion.equivalentes)
    }

    @Test
    fun `desarrollar y factorizar a peticion, la escala y los errores`() {
        assertEquals(e("x^3 + 3x^2 + 3x + 1"), simplificar("(x + 1)^3").resultado)
        assertEquals(e("(x + 1)^3"), simplificar("x^3 + 3x^2 + 3x + 1", formato = Formato.FACTORIZADO).resultado)
        assertEquals(e("(x - 1)*(x + 1)*(x^2 + 1)"), simplificar("x^4 - 1", formato = Formato.FACTORIZADO).resultado)
        assertEquals(e("(2x + 1)*(3x - 2)"), simplificar("6x^2 - x - 2", formato = Formato.FACTORIZADO).resultado)
        // escala: coeficientes de 1e-8 y 1e8, exactos
        assertEquals(e("1e-8*x + 1e-8"), simplificar("1e-8*(x + 1)").resultado)
        assertEquals(e("1e8*(x + 1)^2"), simplificar("1e8*x^2 + 2e8*x + 1e8", formato = Formato.FACTORIZADO).resultado)
        // varias variables: se expande, y los factores idénticos se cancelan con su condición
        val v = simplificar("(x*y + y)/y")
        assertEquals(e("x + 1"), v.resultado)
        assertTrue("y ≠ 0" in v.condiciones)
        // lo que ya está simplificado no cambia, y no inventa condiciones
        val x = simplificar("x")
        assertEquals(e("x"), x.resultado)
        assertTrue(x.pasos.isEmpty() && x.condiciones.isEmpty())
        // un desarrollo enorme no se hace (se avisa) en lugar de bloquearse
        val grande = Simplificador.simplificar(e("(x + y + z + w + 1)^40"), Supuestos(), Formato.DESARROLLADO, ModoAngulo.RADIANES)
        assertIs<Resultado.Exito<ResultadoSimplificacion>>(grande)
        assertTrue(grande.avisos.isNotEmpty())
        assertNull(simplificar("x").comprobacion.contraejemplo)
    }
}
