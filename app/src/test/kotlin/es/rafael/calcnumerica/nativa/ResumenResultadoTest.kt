package es.rafael.calcnumerica.nativa

import es.rafael.calcnumerica.core.csv.OpcionesCsv
import es.rafael.calcnumerica.nativa.informes.BloqueInforme
import es.rafael.calcnumerica.nativa.informes.ResumenResultado
import es.rafael.calcnumerica.nativa.informes.TablaResumen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rft 3 (2026-12-05): los módulos que dibujan su resultado a mano (Enteros, Coma flotante, Finanzas…) dan las mismas acciones que los demás.
 * Copiar (LaTeX y Markdown), el informe PDF y el CSV salen de un [ResumenResultado].
 */
class ResumenResultadoTest {
    private val r = ResumenResultado(
        titulo = "Enteros",
        datos = listOf("n" to "360"),
        lineas = listOf("Factores" to "2^3 · 3^2 · 5", "Divisores" to "24"),
        tablas = listOf(TablaResumen("Pasos", listOf("k", "número", "factor"), listOf(listOf(1, "360", 2.0), listOf(2, "180", 2.0)))),
    )

    @Test
    fun `Markdown con los datos, cada linea y la tabla`() {
        val md = r.markdown()
        assertTrue(md, "**Factores**: 2^3 · 3^2 · 5" in md)
        assertTrue(md, "**n**: 360" in md)
        assertTrue(md, "| k | número | factor |" in md)
        assertTrue(md, "| 1 | 360 | 2 |" in md)
    }

    @Test
    fun `LaTeX escapa los caracteres especiales y conserva los valores`() {
        val tex = ResumenResultado("x", lineas = listOf("Tasa %" to "5 % & 10_000")).latex()
        assertTrue(tex, "\\text{Tasa \\%}" in tex)
        assertTrue(tex, "5 \\% \\& 10\\_000" in tex)
        assertTrue(r.latex(), "\\begin{array}{ll}" in r.latex())
    }

    @Test
    fun `el informe lleva datos, resultado y tablas en orden`() {
        val m = r.modelo({ id, _ -> "t$id" }, "05/12/2026")
        assertEquals("Enteros", m.titulo)
        val tipos = m.bloques.map { it::class.simpleName }
        assertEquals(listOf("Seccion", "Datos", "Seccion", "Datos", "Tabla"), tipos)
        assertEquals(listOf("Factores" to "2^3 · 3^2 · 5", "Divisores" to "24"), (m.bloques[3] as BloqueInforme.Datos).filas)
        assertEquals(listOf("1", "360", "2"), (m.bloques[4] as BloqueInforme.Tabla).filas[0])
    }

    @Test
    fun `el CSV de una tabla con texto y numeros`() {
        val csv = r.tablas[0].csv(OpcionesCsv(), false)
        assertEquals("k;número;factor\r\n1;360;2\r\n2;180;2\r\n", csv)
    }
}
