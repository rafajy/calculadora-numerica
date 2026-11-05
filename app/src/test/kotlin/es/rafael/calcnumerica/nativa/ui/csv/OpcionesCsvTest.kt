package es.rafael.calcnumerica.nativa.ui.csv

import es.rafael.calcnumerica.core.csv.OpcionesCsv
import org.junit.Assert.assertEquals
import org.junit.Test

class OpcionesCsvTest {
    @Test
    fun `elegir un separador igual al decimal cambia el decimal, y al reves el separador`() {
        val base = OpcionesCsv(';', ',', true)
        assertEquals("separador coma ⇒ decimal punto", OpcionesCsv(',', '.', true), base.conSeparador(','))
        assertEquals(OpcionesCsv('\t', ',', true), base.conSeparador('\t'))
        assertEquals(OpcionesCsv(';', '.', true), base.conDecimal('.'))
        assertEquals(OpcionesCsv(';', ',', true), OpcionesCsv(',', '.', true).conDecimal(',').copy(separador = ';'))
        assertEquals("decimal coma ⇒ el separador pasa a «;»", OpcionesCsv(';', ',', true), OpcionesCsv(',', '.', true).conDecimal(','))
    }

    @Test
    fun `nunca se construyen opciones invalidas`() {
        for (s in OpcionesCsv.SEPARADORES) for (d in listOf(',', '.')) {
            val o = OpcionesCsv(';', ',', false).conSeparador(s).conDecimal(d)
            assertEquals(false, o.separador == o.decimal)
        }
    }
}
