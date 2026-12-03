package es.rafael.calcnumerica.nativa.dominio

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Fase 30E (usabilidad, resultados y gráficas): las pestañas del carrusel llevan un título corto que cabe en una línea (el completo, con su leyenda,
 * va encima de la gráfica), para que no se corten ni se apilen.
 */
class Fase30ETest {
    @Test
    fun `la pestana de una grafica lleva su titulo corto`() {
        // la leyenda entre paréntesis o tras los dos puntos se queda para el título completo
        assertEquals("La función y las iteraciones", TituloGrafica.corto("La función y las iteraciones (la línea verde es la raíz)"))
        assertEquals("Residuo |f(x)| por iteración", TituloGrafica.corto("Residuo |f(x)| por iteración (escala logarítmica)"))
        assertEquals("Error según h", TituloGrafica.corto("Error según h (escala log-log): azul = truncamiento, rojo = redondeo, verde = total"))
        assertEquals("Q–Q", TituloGrafica.corto("Q–Q: los datos frente a los cuantiles teóricos (la recta es y = x)"))
        // uno corto queda igual (aunque tenga paréntesis dentro de una fórmula)
        assertEquals("Residuos", TituloGrafica.corto("Residuos"))
        assertEquals("f(x) y su tangente", TituloGrafica.corto("f(x) y su tangente"))
        // uno largo sin leyenda se corta en una palabra, con «…»
        val largo = TituloGrafica.corto("Curvas de nivel de f con la trayectoria de las iteraciones (inicio en verde, final en rojo)")
        assertTrue(largo.length <= TituloGrafica.MAX + 1 && largo.endsWith("…") && largo.startsWith("Curvas de nivel"), largo)
        // ¿hace falta decir el completo aparte? solo si el corto no lo dice todo
        assertTrue(TituloGrafica.recortado("Residuo |f(x)| por iteración (escala logarítmica)"))
        assertTrue(!TituloGrafica.recortado("Residuos"))
    }
}
