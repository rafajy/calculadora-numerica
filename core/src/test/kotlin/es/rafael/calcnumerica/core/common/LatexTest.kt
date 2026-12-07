package es.rafael.calcnumerica.core.common

import java.lang.Math
import es.rafael.calcnumerica.core.expr.LatexExpresion
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Fase 25I (PH06): copiar como LaTeX y Markdown. Validación del fichero: `[[1,2],[3,4]]` → `\begin{pmatrix}1 & 2\\ 3 & 4\end{pmatrix}`; escapes;
 * ida y vuelta con todas las cifras. Más: fracciones exactas, notación científica, complejos, tablas, Markdown y expresiones.
 */
class LatexTest {
    @Test
    fun `matriz, vector y complejo`() {
        assertEquals("\\begin{pmatrix}1 & 2\\\\ 3 & 4\\end{pmatrix}", Latex.valor(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0))))
        assertEquals("\\begin{pmatrix}1 & 0{,}5 & -3\\end{pmatrix}", Latex.valor(Valor.Vector(doubleArrayOf(1.0, 0.5, -3.0))))
        assertEquals("2 - 3i", Latex.valor(Valor.Complejo(2.0, -3.0)))
        assertEquals("i", Latex.valor(Valor.Complejo(0.0, 1.0)))
        assertEquals("\\begin{pmatrix}1 + 2i & -i\\end{pmatrix}", Latex.valor(Valor.VectorComplejo(doubleArrayOf(1.0, 0.0), doubleArrayOf(2.0, -1.0))))
    }

    @Test
    fun `numeros, fracciones y potencias`() {
        assertEquals("\\frac{1}{3}", Latex.valor(Valor.Escalar(1.0 / 3, Exacto.Racional(1, 3))))
        assertEquals("-\\frac{2}{7}", Latex.valor(Valor.Escalar(-2.0 / 7, Exacto.Racional(-2, 7))))
        assertEquals("\\frac{\\pi}{6}", Latex.valor(Valor.Escalar(PI / 6, Exacto.MultiploDePi(1, 6))))
        assertEquals("-\\frac{3\\pi}{4}", Latex.valor(Valor.Escalar(-3 * PI / 4, Exacto.MultiploDePi(-3, 4))))
        assertEquals("2\\pi", Latex.valor(Valor.Escalar(2 * PI, Exacto.MultiploDePi(2, 1))))
        assertEquals("1{,}5 \\times 10^{-8}", Latex.numero(1.5e-8))
        assertEquals("-2{,}5 \\times 10^{20}", Latex.numero(-2.5e20))
        assertEquals("0{,}1", Latex.numero(0.1))
        assertEquals("42", Latex.numero(42.0))
        assertEquals("0{,}3333333333", Latex.numero(1.0 / 3, todasLasCifras = false))
        assertEquals("0.1", Latex.numero(0.1, comaDecimal = false))
        assertEquals("\\infty", Latex.numero(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `ida y vuelta con todas las cifras`() {
        val rng = Rng(25)
        repeat(2000) {
            val x = (rng.siguienteDouble() - 0.5) * Math.pow(10.0, rng.siguienteDouble() * 40 - 20)
            val t = Latex.numero(x)
            assertEquals(x, Latex.leerNumero(t)!!, 0.0, "$x → $t")
            assertEquals(x, Markdown.leerNumero(Markdown.numero(x))!!, 0.0)
        }
        assertEquals(Double.MIN_VALUE, Latex.leerNumero(Latex.numero(Double.MIN_VALUE)))
        assertEquals(Double.MAX_VALUE, Latex.leerNumero(Latex.numero(Double.MAX_VALUE)))
    }

    @Test
    fun `escapes y tablas`() {
        assertEquals("a\\_b \\& 50\\% \\$ \\# \\{x\\} \\textasciitilde{} \\textasciicircum{} \\textbackslash{}", Latex.escapar("a_b & 50% $ # {x} ~ ^ \\"))
        val t = Valor.Tabla(listOf("x_i", "f(x) & más"), listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.5, 2.25)))
        assertEquals(
            "\\begin{tabular}{rr}\nx\\_i & f(x) \\& más \\\\\n\\hline\n0 & 1 \\\\\n0{,}5 & 2{,}25 \\\\\n\\end{tabular}",
            Latex.valor(t),
        )
        assertEquals("| x_i | f(x) & más |\n|---|---|\n| 0 | 1 |\n| 0,5 | 2,25 |", Markdown.valor(t))
        assertEquals("| a \\| b |\n|---|\n| 1 |", Markdown.valor(Valor.Tabla(listOf("a | b"), listOf(doubleArrayOf(1.0)))))
        assertEquals("| 1 | 2 |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |", Markdown.valor(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0))))
        assertEquals("0,1", Markdown.valor(Valor.Escalar(0.1)))
        assertEquals("1,5e-8", Markdown.numero(1.5e-8))
    }

    @Test
    fun `expresiones`() {
        assertEquals("\\sin(x)^{2} + \\frac{\\sqrt{x}}{2}", LatexExpresion.deTexto("sin(x)^2 + sqrt(x)/2"))
        assertEquals("2x + 3 \\cdot y", LatexExpresion.deTexto("2x + 3*y"))
        assertEquals("e^{-x^{2}}", LatexExpresion.deTexto("exp(-x^2)"))
        assertEquals("\\left|x - 1\\right| + \\log_{2}(8) + \\sqrt[3]{x}", LatexExpresion.deTexto("abs(x - 1) + log(8, 2) + root(x, 3)"))
        assertEquals("(a + b)^{2} - \\pi", LatexExpresion.deTexto("(a + b)^2 - pi"))
        assertEquals("-(x + 1) \\cdot 0{,}5", LatexExpresion.deTexto("-(x + 1)*0.5"))
        assertEquals("n! + \\binom{n}{k}", LatexExpresion.deTexto("n! + nCr(n, k)"))
        assertEquals("\\begin{pmatrix}1 & 2\\\\ 3 & 4\\end{pmatrix}", LatexExpresion.deTexto("[[1,2],[3,4]]"))
        assertEquals(null, LatexExpresion.deTexto("2 +"))
    }
}
