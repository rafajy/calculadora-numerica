package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Test
import kotlin.test.assertEquals

/** Fase 25I: lo que copian los botones LaTeX y Markdown de la tarjeta de resultado. */
class CopiaResultadoTest {
    private class Dos(private val s: List<Salida>) : ConSalidas { override fun salidas() = s }

    @Test
    fun `una salida y varias`() {
        val m = Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0))
        assertEquals("\\begin{pmatrix}1 & 2\\\\ 3 & 4\\end{pmatrix}", CopiaResultado.latex(m))
        val d = Dos(listOf(Salida("raíz", Valor.Escalar(1.5)), Salida("f(raíz)", Valor.Escalar(-2.0e-17))))
        assertEquals("% raíz\n1{,}5\n\n% f(raíz)\n-2 \\times 10^{-17}", CopiaResultado.latex(d))
        assertEquals("**raíz**: 1,5\n\n**f(raíz)**: -2e-17", CopiaResultado.markdown(d))
        val t = Dos(listOf(Salida("x", Valor.Escalar(0.1)), Salida("tabla", Valor.Tabla(listOf("a"), listOf(doubleArrayOf(1.0))))))
        assertEquals("**x**: 0,1\n\n**tabla**\n\n| a |\n|---|\n| 1 |", CopiaResultado.markdown(t))
    }
}
