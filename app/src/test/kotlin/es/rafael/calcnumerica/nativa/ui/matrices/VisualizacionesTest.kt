package es.rafael.calcnumerica.nativa.ui.matrices

import androidx.compose.ui.graphics.Color
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VisualizacionesTest {
    @Test
    fun `una matriz pequena no se reduce`() {
        val m = Valor.Matriz(10, 8, DoubleArray(80) { it.toDouble() })
        val r = reducir(m)
        assertEquals(10, r.filas); assertEquals(8, r.columnas)
        assertTrue(!r.reducida)
        assertEquals(m[3, 4], r[3, 4])
    }

    @Test
    fun `una matriz de 500 por 500 se resume en bloques y conserva un pico aislado`() {
        val datos = DoubleArray(500 * 500)
        datos[250 * 500 + 333] = 7.0
        datos[10 * 500 + 10] = -9.0
        val r = reducir(Valor.Matriz(500, 500, datos))
        assertTrue(r.filas <= MAX_BLOQUES && r.columnas <= MAX_BLOQUES, "${r.filas}×${r.columnas}")
        assertTrue(r.reducida)
        // el 7 de la fila 250, columna 333 está en el bloque (250/5, 333/5) = (50, 66) y se ve (mayor |a| del bloque)
        assertEquals(7.0, r[250 / r.porBloqueFilas, 333 / r.porBloqueColumnas])
        assertEquals(-9.0, r[10 / r.porBloqueFilas, 10 / r.porBloqueColumnas])
        assertEquals(1, r.valores.count { it == 7.0 })
    }

    @Test
    fun `una matriz rectangular se reduce con la proporcion`() {
        val r = reducir(Valor.Matriz(400, 40, DoubleArray(16_000) { 1.0 }))
        assertTrue(r.filas <= MAX_BLOQUES)
        assertEquals(40 / r.porBloqueColumnas.coerceAtLeast(1) + if (40 % r.porBloqueColumnas != 0) 1 else 0, r.columnas)
    }

    @Test
    fun `el mapa de calor pinta cero de blanco, los positivos rojizos y los negativos azulados y mas fuerte cuanto mayor`() {
        assertEquals(Color.White, colorMapaCalor(0.0, 5.0, hayNegativos = true, hayPositivos = true))
        val rojo = colorMapaCalor(5.0, 5.0, true, true)
        val rojoSuave = colorMapaCalor(0.5, 5.0, true, true)
        val azul = colorMapaCalor(-5.0, 5.0, true, true)
        assertTrue(rojo.red > rojo.blue && rojo.red > rojo.green)
        assertTrue(azul.blue > azul.red)
        assertTrue(rojoSuave.green > rojo.green, "el valor pequeño está más cerca del blanco")
        assertEquals(Color.White, colorMapaCalor(3.0, 0.0, false, false), "una matriz nula es toda blanca")
        // ±v dan la misma intensidad (el rojo y el azul se distinguen por el color, no por lo fuerte)
        val mas = colorMapaCalor(2.0, 4.0, true, true)
        val menos = colorMapaCalor(-2.0, 4.0, true, true)
        assertTrue(Math.abs((1f - mas.green) - (1f - menos.red)) < 0.2f)
    }
}
