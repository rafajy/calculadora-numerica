package es.rafael.calcnumerica.nativa.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.nativa.datos.Paleta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fase 29E: el contraste de las paletas (AA: 4,5 para el texto) y de las series de las gráficas (3 para los gráficos), en claro y en oscuro. */
class ContrasteTest {
    private fun c(x: Color) = x.toArgb()

    @Test
    fun laRazonDeContrasteEsLaDeWcag() {
        assertEquals(21.0, Contraste.razon(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 1e-9)
        assertEquals(1.0, Contraste.razon(0xFF777777.toInt(), 0xFF777777.toInt()), 1e-12)
        // #767676 sobre blanco es el gris más claro que pasa AA (4,54)
        assertEquals(4.54, Contraste.razon(0xFF767676.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test
    fun cadaPaletaPasaAAEnClaroYEnOscuro() {
        val mal = mutableListOf<String>()
        for (p in Paleta.entries.filter { it != Paleta.SISTEMA }) for (oscuro in listOf(false, true)) {
            val e = esquemaDe(p, oscuro)
            val pares = listOf(
                "primario" to (e.onPrimary to e.primary), "contenedor primario" to (e.onPrimaryContainer to e.primaryContainer),
                "secundario" to (e.onSecondaryContainer to e.secondaryContainer), "terciario" to (e.onTertiaryContainer to e.tertiaryContainer),
                "superficie" to (e.onSurface to e.surface), "variante sobre superficie" to (e.onSurfaceVariant to e.surface),
                "variante sobre contenedor alto" to (e.onSurfaceVariant to e.surfaceContainerHigh), "error" to (e.onErrorContainer to e.errorContainer),
                "error sobre superficie" to (e.error to e.surface), "primario sobre superficie" to (e.primary to e.surface),
            )
            for ((nombre, par) in pares) {
                val r = Contraste.razon(c(par.first), c(par.second))
                if (r < 4.5) mal += "$p ${if (oscuro) "oscuro" else "claro"}, $nombre: ${"%.2f".format(r)}"
            }
            val app = if (oscuro) ColoresAppOscuro else ColoresAppClaro
            for ((nombre, par) in listOf("éxito" to (app.enContenedorExito to app.contenedorExito), "aviso" to (app.enContenedorAviso to app.contenedorAviso))) {
                val r = Contraste.razon(c(par.first), c(par.second))
                if (r < 4.5) mal += "$p ${if (oscuro) "oscuro" else "claro"}, $nombre: ${"%.2f".format(r)}"
            }
        }
        assertTrue(mal.joinToString("\n"), mal.isEmpty())
    }

    @Test
    fun lasSeriesDeLasGraficasSeVenSobreElFondoDeCadaPaleta() {
        for (p in Paleta.entries.filter { it != Paleta.SISTEMA }) for (oscuro in listOf(false, true)) {
            val fondo = c(esquemaDe(p, oscuro).surfaceContainerLowest)
            for (serie in Graficos2D.COLORES) {
                val ajustada = Contraste.ajustar(serie, fondo)
                assertTrue("$p $oscuro ${Integer.toHexString(serie)}", Contraste.razon(ajustada, fondo) >= 3.0)
                // si ya se veía, no se toca
                if (Contraste.razon(serie, fondo) >= 3.0) assertEquals(serie, ajustada)
            }
        }
        // en oscuro las series son otras (más claras) pero distintas entre sí
        val fondo = c(esquemaDe(Paleta.AZUL_PIZARRA, true).surfaceContainerLowest)
        assertEquals(Graficos2D.COLORES.size, Graficos2D.COLORES.map { Contraste.ajustar(it, fondo) }.distinct().size)
    }
}
