package es.rafael.calcnumerica.nativa.escritorio

import androidx.compose.ui.input.key.Key
import java.awt.Rectangle
import java.io.File
import java.nio.file.Files
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Los atajos de teclado de la versión de ordenador (qué tecla hace qué), los pasos de la escala con Ctrl + / Ctrl − / Ctrl 0 y la ventana que
 * recuerda su tamaño y su sitio entre una vez y la siguiente.
 */
class AtajosTecladoTest {
    private fun de(tecla: Key, ctrl: Boolean = false, alt: Boolean = false, shift: Boolean = false) = AtajosTeclado.de(tecla, ctrl, alt, shift)

    @Test
    fun `Intro calcula y Ctrl+Intro calcula siempre`() {
        assertEquals(Atajo.CALCULAR_INTRO, de(Key.Enter))
        assertEquals(Atajo.CALCULAR_INTRO, de(Key.NumPadEnter))
        assertEquals(Atajo.CALCULAR, de(Key.Enter, ctrl = true))
        assertEquals(Atajo.CALCULAR, de(Key.NumPadEnter, ctrl = true))
    }

    @Test
    fun `Mayúsculas+Intro y Alt+Intro no son atajos`() {
        assertNull(de(Key.Enter, shift = true))
        assertNull(de(Key.Enter, alt = true))
    }

    @Test
    fun `Escape vuelve atrás y F11 pone la pantalla completa`() {
        assertEquals(Atajo.ATRAS, de(Key.Escape))
        assertEquals(Atajo.PANTALLA_COMPLETA, de(Key.F11))
    }

    @Test
    fun `Ctrl más, menos y cero cambian la escala, en teclado español, inglés y numérico`() {
        for (t in listOf(Key.Plus, Key.Equals, Key.NumPadAdd)) assertEquals(Atajo.AMPLIAR, de(t, ctrl = true), "$t")
        for (t in listOf(Key.Minus, Key.NumPadSubtract)) assertEquals(Atajo.REDUCIR, de(t, ctrl = true), "$t")
        for (t in listOf(Key.Zero, Key.NumPad0)) assertEquals(Atajo.TAMANO_NORMAL, de(t, ctrl = true), "$t")
        // sin Ctrl son letras que se escriben en los campos
        for (t in listOf(Key.Plus, Key.Minus, Key.Zero, Key.Equals)) assertNull(de(t), "$t")
    }

    @Test
    fun `una letra no es un atajo`() {
        assertNull(de(Key.A))
        assertNull(de(Key.A, ctrl = true))
    }

    @Test
    fun `la escala sube y baja por los pasos de Ajustes sin salirse`() {
        // los pasos de Ajustes: 0,85 · 1 · 1,15 · 1,3
        assertEquals(1.15f, AtajosTeclado.escala(1f, Atajo.AMPLIAR))
        assertEquals(1.3f, AtajosTeclado.escala(1.3f, Atajo.AMPLIAR))
        assertEquals(0.85f, AtajosTeclado.escala(1f, Atajo.REDUCIR))
        assertEquals(0.85f, AtajosTeclado.escala(0.85f, Atajo.REDUCIR))
        assertEquals(1f, AtajosTeclado.escala(1.3f, Atajo.TAMANO_NORMAL))
    }

    private val pantalla = listOf(Rectangle(0, 0, 1920, 1080))

    private fun temporal() = Files.createTempDirectory("ventana").toFile().resolve("ventana.properties")

    @Test
    fun `la ventana recuerda tamaño, sitio y si estaba maximizada`() {
        val f = temporal()
        val e = EstadoVentana(x = 100, y = 50, ancho = 700, alto = 950, maximizada = true)
        e.guardar(f)
        assertEquals(e, EstadoVentana.leer(f, pantalla))
    }

    @Test
    fun `sin archivo, o con uno roto, la ventana abre como siempre`() {
        assertEquals(EstadoVentana.POR_OMISION, EstadoVentana.leer(File("/no/existe/ventana.properties"), pantalla))
        val roto = temporal().apply { writeText("ancho=mucho\nalto=\u0000") }
        assertEquals(EstadoVentana.POR_OMISION, EstadoVentana.leer(roto, pantalla))
    }

    @Test
    fun `fuera de las pantallas de ahora (un monitor que ya no está) se olvida el sitio pero no el tamaño`() {
        val f = temporal()
        EstadoVentana(x = 3000, y = 200, ancho = 600, alto = 800, maximizada = false).guardar(f)
        assertEquals(EstadoVentana(x = null, y = null, ancho = 600, alto = 800, maximizada = false), EstadoVentana.leer(f, pantalla))
    }

    @Test
    fun `un tamaño absurdo se lleva a lo razonable`() {
        val f = temporal()
        EstadoVentana(x = 0, y = 0, ancho = 10, alto = 99999, maximizada = false).guardar(f)
        val e = EstadoVentana.leer(f, pantalla)
        assertEquals(EstadoVentana.ANCHO_MINIMO, e.ancho)
        assertEquals(1080, e.alto)
    }
}
