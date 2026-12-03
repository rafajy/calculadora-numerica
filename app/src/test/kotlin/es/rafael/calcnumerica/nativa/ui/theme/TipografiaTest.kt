package es.rafael.calcnumerica.nativa.ui.theme

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30A (usabilidad): la app usa Inter (OFL 1.1, recortada a sus caracteres) en todos los textos, con una escala de pesos clara, y las cifras
 * destacadas (la principal de un resultado, la de la calculadora) en Inter con cifras tabulares, que no bailan al cambiar.
 */
class TipografiaTest {
    @Test
    fun `todos los estilos de la escala usan Inter`() {
        val estilos = with(Tipografia) {
            listOf(displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall, titleLarge, titleMedium, titleSmall,
                bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall)
        }
        for (e in estilos) assertEquals(FamiliaInter, e.fontFamily)
    }

    @Test
    fun `los titulos pesan mas que el cuerpo`() {
        val peso = { e: androidx.compose.ui.text.TextStyle -> e.fontWeight?.weight ?: 400 }
        assertTrue(peso(Tipografia.titleLarge) > peso(Tipografia.bodyLarge))
        assertTrue(peso(Tipografia.titleMedium) > peso(Tipografia.bodyMedium))
        assertTrue(peso(Tipografia.labelLarge) > peso(Tipografia.bodyMedium))
    }

    @Test
    fun `la cifra destacada es Inter con cifras tabulares`() {
        assertEquals(FamiliaInter, EstiloCifra.fontFamily)
        assertTrue("tnum" in (EstiloCifra.fontFeatureSettings ?: ""), "cifras tabulares")
    }

    @Test
    fun `las fuentes y su licencia van en la app`() {
        for (peso in listOf("regular", "medium", "semibold", "bold")) {
            val f = File("src/main/res/font/inter_$peso.otf")
            assertTrue(f.exists() && f.length() in 50_000L..400_000L, "inter_$peso.otf, recortada (${f.length()} bytes)")
        }
        val licencia = File("src/main/assets/licencias/Inter-OFL.txt")
        assertTrue(licencia.exists() && "SIL OPEN FONT LICENSE" in licencia.readText().uppercase(), "licencia OFL de Inter")
    }
}
