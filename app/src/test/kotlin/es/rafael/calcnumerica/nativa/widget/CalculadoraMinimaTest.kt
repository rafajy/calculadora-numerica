package es.rafael.calcnumerica.nativa.widget

import es.rafael.calcnumerica.nativa.dominio.Modulo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fase 30G (usabilidad, decisión 20): la calculadora mínima del widget de la pantalla de inicio: teclas, «=», seguir desde el resultado, borrar,
 * errores dichos en palabras y el límite de lo que se escribe. Las cuentas las hace el motor de la app (el mismo AST de `:core/expr`).
 */
class CalculadoraMinimaTest {
    private fun teclear(vararg t: TeclaMini, desde: EstadoMini = EstadoMini()) = t.fold(desde) { e, k -> CalculadoraMinima.pulsar(e, k) }

    @Test
    fun sumaConComaDecimalYPrioridadDeOperaciones() {
        val e = teclear(TeclaMini.D1, TeclaMini.D2, TeclaMini.COMA, TeclaMini.D5, TeclaMini.MAS, TeclaMini.D2, TeclaMini.POR, TeclaMini.D3, TeclaMini.IGUAL)
        assertEquals("12,5+2×3", e.expresion)
        assertEquals("18,5", e.resultado)
        assertEquals(18.5, e.valor!!, 0.0)
    }

    @Test
    fun trasElResultadoUnNumeroEmpiezaDeNuevoYUnOperadorSigue() {
        val r = teclear(TeclaMini.D1, TeclaMini.ENTRE, TeclaMini.D4, TeclaMini.IGUAL)
        assertEquals("0,25", r.resultado)
        // un operador sigue desde el resultado
        val sigue = teclear(TeclaMini.POR, TeclaMini.D2, TeclaMini.IGUAL, desde = r)
        assertEquals("0,5", sigue.resultado)
        // una cifra empieza otra cuenta
        val nueva = teclear(TeclaMini.D7, desde = r)
        assertEquals("7", nueva.expresion)
        assertNull(nueva.resultado)
    }

    @Test
    fun borrarYLimpiar() {
        val e = teclear(TeclaMini.D9, TeclaMini.D8, TeclaMini.BORRAR)
        assertEquals("9", e.expresion)
        assertEquals(EstadoMini(), teclear(TeclaMini.LIMPIAR, desde = e))
        // borrar con nada escrito no falla
        assertEquals(EstadoMini(), teclear(TeclaMini.BORRAR))
    }

    @Test
    fun losErroresSeDicenEnPalabrasSinNaN() {
        val cero = teclear(TeclaMini.D1, TeclaMini.ENTRE, TeclaMini.D0, TeclaMini.IGUAL)
        assertTrue(cero.error)
        assertNull(cero.valor)
        val incompleta = teclear(TeclaMini.D3, TeclaMini.MAS, TeclaMini.IGUAL)
        assertTrue(incompleta.error)
        // tras un error, una cifra empieza de nuevo
        assertEquals("5", teclear(TeclaMini.D5, desde = cero).expresion)
    }

    @Test
    fun loEscritoTieneUnLimiteYDosOperadoresSeguidosSeSustituyen() {
        var e = EstadoMini()
        repeat(CalculadoraMinima.MAXIMO + 10) { e = CalculadoraMinima.pulsar(e, TeclaMini.D7) }
        assertEquals(CalculadoraMinima.MAXIMO, e.expresion.length)
        assertEquals("2−", teclear(TeclaMini.D2, TeclaMini.MAS, TeclaMini.MENOS).expresion)
        // un menos al principio es el signo
        assertEquals("−3", teclear(TeclaMini.MENOS, TeclaMini.D3).expresion)
    }

    @Test
    fun losFavoritosDelWidgetSonLosTresPrimerosSinLaCalculadora() {
        assertEquals(listOf(Modulo.RAICES, Modulo.INTEGRALES, Modulo.EDO), FavoritosWidget.elegir(listOf(Modulo.CALCULADORA, Modulo.RAICES, Modulo.INTEGRALES, Modulo.EDO, Modulo.MATRICES)))
        assertEquals(emptyList<Modulo>(), FavoritosWidget.elegir(emptyList()))
    }
}
