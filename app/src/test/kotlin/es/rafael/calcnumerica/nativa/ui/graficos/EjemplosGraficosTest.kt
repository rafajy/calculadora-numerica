package es.rafael.calcnumerica.nativa.ui.graficos

import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Hallado en el móvil tras los lotes 5 y 6: Gráficos 2D no tenía el estilo de los demás módulos ni su lista de ejemplos (solo un botón
 * «Ejemplo» que rellenaba uno por modo). Ahora usa el armazón común con [EjemploGrafico]: cada ejemplo pone su modo y sus datos y se dibuja.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EjemplosGraficosTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun vm() = GraficosViewModel(SesionCalculo(), UnconfinedTestDispatcher(), retardoMs = 0L).also { it.fijarTamano(720, 480) }

    @Test
    fun `cada ejemplo pone su modo y se dibuja sin error`() {
        for (ej in EjemploGrafico.entries) {
            val v = vm()
            v.ejemplo(ej)
            assertEquals(ej.modo, v.estado.value.entrada.modo, "$ej")
            v.graficar()
            val s = v.estado.value
            assertNull(s.error, "$ej: ${s.error}")
            assertTrue(s.hayGrafico && s.primitivas.isNotEmpty(), "$ej no dibuja nada")
        }
    }

    @Test
    fun `hay ejemplos de todos los modos y al menos tres de cartesianas para el nivel Simple`() {
        for (m in ModoGrafico.entries) assertTrue(EjemploGrafico.entries.any { it.modo == m }, "sin ejemplo de $m")
        assertTrue(EjemploGrafico.entries.count { it.modo == ModoGrafico.CARTESIANAS } >= 3)
        assertEquals(EjemploGrafico.entries.size, EjemploGrafico.entries.map { it.etiqueta }.toSet().size)
    }

    @Test
    fun `un ejemplo sin parametros no arrastra los deslizadores del anterior`() {
        val v = vm()
        v.ejemplo(EjemploGrafico.ONDAS)
        assertEquals("a, b", v.estado.value.entrada.deslizar)
        v.ejemplo(EjemploGrafico.CUBICA)
        assertEquals("", v.estado.value.entrada.deslizar)
        assertEquals(listOf("x^3 - 3*x"), v.estado.value.entrada.curvas)
    }

    @Test
    fun `el dibujo cambia con cada Graficar y no al mover un deslizador ni al acercar`() {
        val v = vm()
        assertNull(v.estado.value.dibujo)
        v.ejemplo(EjemploGrafico.ONDAS)
        v.graficar()
        val primero = assertNotNull(v.estado.value.dibujo)
        v.cambiarParametro("a", 2.0)
        v.zoom(0.5)
        assertSame(primero, v.estado.value.dibujo)
        v.graficar()
        assertNotSame(primero, v.estado.value.dibujo)
        // una expresión mal escrita: sin dibujo (el formulario queda abierto con el error)
        v.cambiar(v.estado.value.entrada.copy(curvas = listOf("sin(")))
        v.graficar()
        assertNull(v.estado.value.dibujo)
    }
}
