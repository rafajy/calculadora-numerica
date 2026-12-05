package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz
import es.rafael.calcnumerica.nativa.widget.FondosWidget
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Test

/** Lote 6 de las propuestas de A: el sitio del globo del recorrido (A-034) y los fondos del widget por estilo (A-035). */
class PropuestasALote6Test {
    @Test
    fun `A-034 el globo mide como mucho el sitio que queda en su lado, sin tapar el objetivo`() {
        // objetivo arriba (la barra, de 40 a 140): el globo va debajo, desde 140 + 14 hasta 2000 − 16
        assertEquals(2000f - 16f - 154f, Recorrido.altoDisponible(Recorrido.Lado.ABAJO, 40f, 140f, 2000f, margen = 16f, separacion = 14f))
        // objetivo abajo (de 1700 a 1800): encima, desde 16 hasta 1700 − 14
        assertEquals(1700f - 14f - 16f, Recorrido.altoDisponible(Recorrido.Lado.ARRIBA, 1700f, 1800f, 2000f, margen = 16f, separacion = 14f))
        // sin objetivo: toda la pantalla menos los márgenes
        assertEquals(2000f - 32f, Recorrido.altoDisponible(Recorrido.Lado.CENTRO, null, null, 2000f, margen = 16f, separacion = 14f))
        // nunca negativo (un objetivo que ocupa casi toda la pantalla)
        assertEquals(0f, Recorrido.altoDisponible(Recorrido.Lado.ABAJO, 0f, 1990f, 2000f, margen = 16f, separacion = 14f))
    }

    @Test
    fun `A-035 el widget usa los fondos de Atlas solo con el estilo Atlas`() {
        val actual = FondosWidget.de(EstiloInterfaz.ACTUAL)
        assertEquals(R.drawable.widget_fondo, actual.fondo)
        assertEquals(R.drawable.widget_tecla, actual.tecla)
        assertEquals(R.drawable.widget_operador, actual.operador)
        assertEquals(R.drawable.widget_igual, actual.igual)
        assertEquals(R.drawable.widget_favorito, actual.favorito)
        val atlas = FondosWidget.de(EstiloInterfaz.ATLAS)
        assertEquals(R.drawable.widget_fondo_atlas, atlas.fondo)
        assertNotEquals(actual.tecla, atlas.tecla)
        assertNotEquals(actual.igual, atlas.igual)
    }
}
