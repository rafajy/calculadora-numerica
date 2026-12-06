package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.datos.Densidad
import es.rafael.calcnumerica.nativa.datos.EstiloInterfaz
import es.rafael.calcnumerica.nativa.datos.Paleta
import es.rafael.calcnumerica.nativa.datos.conEstilo
import es.rafael.calcnumerica.nativa.ui.theme.Contraste
import es.rafael.calcnumerica.nativa.ui.theme.espaciadoDe
import es.rafael.calcnumerica.nativa.ui.theme.coloresAppDe
import es.rafael.calcnumerica.nativa.ui.theme.esquemaDe
import es.rafael.calcnumerica.nativa.ui.theme.formasDe
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Propuestas de interfaz del agente A («Atlas», `respuestas/A/entrega/cambios_A.md`), lo que se comprueba sin dispositivo. Cada prueba lleva el
 * identificador de su ficha; lo que se ve en pantalla lo prueba `PropuestasAUiTest`.
 */
class PropuestasATest {
    private val xml = File("src/main/res/values/strings.xml").readText()

    private fun texto(nombre: String): String =
        Regex("""<string name="$nombre">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1) ?: error("falta $nombre")

    /** A-033: la ayuda de la Calculadora dice lo que hay en pantalla: el botón es «Calcular» (sin «=») y el historial hay que activarlo. */
    @Test
    fun `A-033 la ayuda de la calculadora describe los botones reales`() {
        val paso2 = texto("qh_calc_2")
        assertFalse(paso2, "«= Calcular»" in paso2)
        assertTrue(paso2, "«Calcular»" in paso2)
        val paso3 = texto("qh_calc_3")
        assertTrue(paso3, "Activa «Historial»" in paso3)
    }

    /** A-001: el estilo «Atlas» se añade; «Actual» sigue por omisión y las 6 paletas y la del sistema siguen ahí, con «Azul mineral» de más. */
    @Test
    fun `A-001 Atlas se anade sin quitar nada`() {
        assertEquals(EstiloInterfaz.ACTUAL, AjustesApp().estilo)
        assertEquals(Paleta.AZUL_PIZARRA, AjustesApp().paleta)
        val antes = listOf("AZUL_PIZARRA", "VERDE_PETROLEO", "TINTA_AMBAR", "GRANATE", "VIOLETA", "GRAFITO", "SISTEMA")
        assertTrue(Paleta.entries.map { it.name }.containsAll(antes + "AZUL_MINERAL"))
        for (e in EstiloInterfaz.entries) assertEquals(e, AjustesApp.desde(AjustesApp(estilo = e).aClaves()).estilo)
        assertEquals(Paleta.AZUL_MINERAL, AjustesApp.desde(AjustesApp(paleta = Paleta.AZUL_MINERAL).aClaves()).paleta)
        assertEquals(EstiloInterfaz.ACTUAL, AjustesApp.desde(mapOf(AjustesApp.ESTILO to "barroco")).estilo)
        assertTrue(AjustesApp.ESTILO in AjustesApp.CLAVES)
    }

    /** A-001: elegir Atlas trae su paleta solo si seguía la de por omisión; volver a Actual la devuelve. Una paleta elegida no se toca. */
    @Test
    fun `A-001 elegir el estilo no pisa una paleta elegida`() {
        assertEquals(Paleta.AZUL_MINERAL, AjustesApp().conEstilo(EstiloInterfaz.ATLAS).paleta)
        assertEquals(Paleta.AZUL_PIZARRA, AjustesApp().conEstilo(EstiloInterfaz.ATLAS).conEstilo(EstiloInterfaz.ACTUAL).paleta)
        assertEquals(Paleta.GRANATE, AjustesApp(paleta = Paleta.GRANATE).conEstilo(EstiloInterfaz.ATLAS).paleta)
        assertEquals(Paleta.GRANATE, AjustesApp(paleta = Paleta.GRANATE, estilo = EstiloInterfaz.ATLAS).conEstilo(EstiloInterfaz.ACTUAL).paleta)
        assertEquals(EstiloInterfaz.ATLAS, AjustesApp().conEstilo(EstiloInterfaz.ATLAS).estilo)
    }

    /** A-001: los colores de `tokens_A.yaml` y su contraste (texto sobre su fondo, al menos 4,5:1). */
    @Test
    fun `A-001 Azul mineral con los colores de los tokens`() {
        val claro = esquemaDe(Paleta.AZUL_MINERAL, false)
        val oscuro = esquemaDe(Paleta.AZUL_MINERAL, true)
        assertEquals(0xFF205B73.toInt(), claro.primary.toArgb())
        assertEquals(0xFFF1F5F7.toInt(), claro.background.toArgb())
        assertEquals(0xFF9DD3E7.toInt(), oscuro.primary.toArgb())
        assertEquals(0xFF101B22.toInt(), oscuro.background.toArgb())
        for (o in listOf(false, true)) {
            val a = coloresAppDe(Paleta.AZUL_MINERAL, o)
            for ((t, f) in listOf(a.enContenedorExito to a.contenedorExito, a.enContenedorAviso to a.contenedorAviso)) {
                assertTrue("$o: ${Contraste.razon(t.toArgb(), f.toArgb())}", Contraste.razon(t.toArgb(), f.toArgb()) >= 4.5)
            }
        }
        // las demás paletas conservan sus colores de éxito y aviso
        assertEquals(coloresAppDe(Paleta.AZUL_PIZARRA, false), coloresAppDe(Paleta.GRANATE, false))
    }

    /** A-001: Atlas, esquinas de 6 dp en el contenido; los diálogos (extraLarge) conservan su forma. Actual, las de Material como hasta ahora. */
    @Test
    fun `A-001 formas de Atlas`() {
        val atlas = formasDe(EstiloInterfaz.ATLAS)
        assertEquals(RoundedCornerShape(6.dp), atlas.small)
        assertEquals(RoundedCornerShape(6.dp), atlas.medium)
        assertEquals(RoundedCornerShape(6.dp), atlas.large)
        assertEquals(formasDe(EstiloInterfaz.ACTUAL).extraLarge, atlas.extraLarge)
        assertEquals(androidx.compose.material3.Shapes(), formasDe(EstiloInterfaz.ACTUAL))
    }

    /** A-002: la densidad sigue al estilo mientras no se elija (Atlas, Compacta; Actual, Normal) y, elegida, se guarda y se respeta. */
    @Test
    fun `A-002 densidad por omision segun el estilo y elegida`() {
        assertEquals(null, AjustesApp().densidad)
        assertEquals(Densidad.NORMAL, AjustesApp().densidadEfectiva)
        assertEquals(Densidad.COMPACTA, AjustesApp(estilo = EstiloInterfaz.ATLAS).densidadEfectiva)
        assertEquals(Densidad.NORMAL, AjustesApp(estilo = EstiloInterfaz.ATLAS, densidad = Densidad.NORMAL).densidadEfectiva)
        assertEquals(Densidad.COMPACTA, AjustesApp(densidad = Densidad.COMPACTA).densidadEfectiva)
        for (d in listOf(null, Densidad.NORMAL, Densidad.COMPACTA)) assertEquals(d, AjustesApp.desde(AjustesApp(densidad = d).aClaves()).densidad)
        assertEquals(null, AjustesApp.desde(mapOf(AjustesApp.DENSIDAD to "apretada")).densidad)
        assertTrue(AjustesApp.DENSIDAD in AjustesApp.CLAVES)
    }

    /** A-002: márgenes, huecos y rellenos (10/4/8 compacta, 14/8/10 normal de Atlas); Actual normal no cambia nada; Lectura fácil no se compacta. */
    @Test
    fun `A-002 espaciado de cada densidad`() {
        val compacta = espaciadoDe(EstiloInterfaz.ATLAS, Densidad.COMPACTA, lecturaFacil = false)
        assertEquals(listOf(10.dp, 4.dp, 8.dp), listOf(compacta.margen, compacta.hueco, compacta.relleno))
        val normal = espaciadoDe(EstiloInterfaz.ATLAS, Densidad.NORMAL, lecturaFacil = false)
        assertEquals(listOf(14.dp, 8.dp, 10.dp), listOf(normal.margen, normal.hueco, normal.relleno))
        val actual = espaciadoDe(EstiloInterfaz.ACTUAL, Densidad.NORMAL, lecturaFacil = false)
        assertEquals(listOf(null, null, null), listOf(actual.margen, actual.hueco, actual.relleno))
        assertEquals(compacta, espaciadoDe(EstiloInterfaz.ACTUAL, Densidad.COMPACTA, lecturaFacil = false))
        assertEquals(normal, espaciadoDe(EstiloInterfaz.ATLAS, Densidad.COMPACTA, lecturaFacil = true))
        assertEquals(actual, espaciadoDe(EstiloInterfaz.ACTUAL, Densidad.COMPACTA, lecturaFacil = true))
    }
}
