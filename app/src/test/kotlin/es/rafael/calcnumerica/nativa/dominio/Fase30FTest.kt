package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Relleno
import es.rafael.calcnumerica.core.plot.TipoEscala
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

/**
 * Fase 30F (usabilidad, explicar los métodos): «Cómo funciona» de cada método, con un dibujo cuando hay uno fiel a lo que hace el método (el
 * mismo para una familia), y «Paso a paso» en todos los iterativos con plantilla: cada paso en palabras y una gráfica de cómo avanza el método
 * con el paso señalado.
 */
class Fase30FTest {
    @Test
    fun cadaFamiliaDeMetodosTieneSuDibujo() {
        // raíces: el de su familia (el mismo que la Raíces de la 30A)
        assertEquals(DibujoMetodo.RAIZ_TANGENTE, ComoFunciona.dibujo(MetodoId.NEWTON))
        assertEquals(DibujoMetodo.RAIZ_ENCIERRO, ComoFunciona.dibujo(MetodoId.BISECCION))
        // (comparar varios métodos o medir la sensibilidad de la raíz no es una forma de buscarla: no llevan dibujo de familia)
        val sinFamilia = setOf(MetodoId.COMPARACION_RAICES, MetodoId.SENSIBILIDAD_RAIZ)
        for (m in MetodoId.entries.filter { it.area == Area.ROOTS && it !in sinFamilia }) assertTrue("$m sin dibujo", ComoFunciona.dibujo(m) != null)
        // integrales: rectángulos, trapecios, trozos que se afinan o puntos al azar, según el método
        assertEquals(DibujoMetodo.RECTANGULOS, ComoFunciona.dibujo(MetodoId.INTEG_RECT_IZQUIERDO))
        assertEquals(DibujoMetodo.TRAPECIOS, ComoFunciona.dibujo(MetodoId.INTEG_TRAPECIO))
        assertEquals(DibujoMetodo.ADAPTATIVO, ComoFunciona.dibujo(MetodoId.INTEG_GK_ADAPTATIVO))
        assertEquals(DibujoMetodo.MONTE_CARLO, ComoFunciona.dibujo(MetodoId.INTEG_MONTE_CARLO))
        assertEquals(DibujoMetodo.MONTE_CARLO, ComoFunciona.dibujo(MetodoId.MULTI_MONTE_CARLO))
        // sistemas: el corte de dos rectas; los iterativos, con su zigzag
        assertEquals(DibujoMetodo.SISTEMA_DIRECTO, ComoFunciona.dibujo(MetodoId.SISTEMAS_LU))
        assertNull("factorizar no es resolver un sistema", ComoFunciona.dibujo(MetodoId.MATRICES_LU))
        assertEquals(DibujoMetodo.SISTEMA_ITERATIVO, ComoFunciona.dibujo(MetodoId.SISTEMAS_GAUSS_SEIDEL))
        assertEquals(DibujoMetodo.SISTEMA_ITERATIVO, ComoFunciona.dibujo(MetodoId.SPARSE_GMRES))
        assertEquals(DibujoMetodo.NO_LINEAL, ComoFunciona.dibujo(MetodoId.NOLINEAL_NEWTON))
        assertEquals(DibujoMetodo.MINIMO_DESCENSO, ComoFunciona.dibujo(MetodoId.OPT_GRADIENTE))
        assertEquals(DibujoMetodo.MINIMO_ENCIERRO, ComoFunciona.dibujo(MetodoId.OPT_SECCION_AUREA))
        assertEquals(DibujoMetodo.DERIVADA, ComoFunciona.dibujo(MetodoId.DERIV_DIFERENCIAS))
        assertEquals(DibujoMetodo.INTERPOLACION, ComoFunciona.dibujo(MetodoId.INTERP_SPLINE))
        assertEquals(DibujoMetodo.AJUSTE, ComoFunciona.dibujo(MetodoId.AJUSTE_POLINOMICO))
        assertEquals(DibujoMetodo.APROXIMACION, ComoFunciona.dibujo(MetodoId.APROX_TAYLOR))
        assertEquals(DibujoMetodo.EDO_PASOS, ComoFunciona.dibujo(MetodoId.EDO_RK4))
        assertEquals(DibujoMetodo.DISPARO, ComoFunciona.dibujo(MetodoId.BVP_DISPARO))
        assertEquals(DibujoMetodo.SERIE, ComoFunciona.dibujo(MetodoId.SERIES_AITKEN))
        assertEquals(DibujoMetodo.TELARANA, ComoFunciona.dibujo(MetodoId.ITERACION_ORBITA))
        assertEquals(DibujoMetodo.CALOR, ComoFunciona.dibujo(MetodoId.EDP_CALOR_CRANK_NICOLSON))
        // sin un dibujo fiel, solo el texto (la idea y la fórmula de la ficha): mejor nada que un dibujo que engañe
        assertNull(ComoFunciona.dibujo(MetodoId.MATRICES_SUMA))
        assertNull(ComoFunciona.dibujo(MetodoId.GRAFO_DIJKSTRA))
        // y llega a buena parte del catálogo
        val conDibujo = MetodoId.entries.count { ComoFunciona.dibujo(it) != null }
        assertTrue("solo $conDibujo métodos con dibujo", conDibujo >= 100)
    }

    @Test
    fun losDibujosSonFielesALoQueHaceElMetodo() {
        for (d in DibujoMetodo.entries) {
            val e = ComoFunciona.escena(d)
            assertTrue("$d vacío", e.primitivas.size >= 2)
            val v = e.vista()
            assertTrue("$d con datos no finitos: $v", listOf(v.xMin, v.xMax, v.yMin, v.yMax).all { it.isFinite() } && v.xMax > v.xMin && v.yMax > v.yMin)
        }
        // el zigzag de un método iterativo acaba en el corte de las dos rectas
        val zigzag = ComoFunciona.escena(DibujoMetodo.SISTEMA_ITERATIVO).primitivas.filterIsInstance<Polilinea>().last()
        val (xs, ys) = ComoFunciona.SOLUCION_SISTEMA
        assertTrue(abs(zigzag.xs.last() - xs) < 0.05 && abs(zigzag.ys.last() - ys) < 0.05)
        // el descenso va bajando
        val bajada = ComoFunciona.escena(DibujoMetodo.MINIMO_DESCENSO).primitivas.filterIsInstance<Puntos>().first()
        assertTrue((1 until bajada.ys.size).all { bajada.ys[it] < bajada.ys[it - 1] })
        // las integrales rellenan el área (rectángulos o trapecios)
        assertTrue(ComoFunciona.escena(DibujoMetodo.TRAPECIOS).primitivas.any { it is Relleno })
        assertTrue(ComoFunciona.escena(DibujoMetodo.RECTANGULOS).primitivas.any { it is Relleno })
        // Euler sale del valor inicial
        val euler = ComoFunciona.escena(DibujoMetodo.EDO_PASOS).primitivas.filterIsInstance<Polilinea>().last()
        assertEquals(1.0, euler.ys.first(), 1e-12)
    }

    @Test
    fun elPasoAPasoDibujaComoAvanzaElMetodo() {
        // la columna que dice cuánto falta: la norma del residuo, la diferencia o el error
        fun traza(vararg columnas: String) = Traza(columnas.toList(), List(4) { k -> DoubleArray(columnas.size) { j -> if (j == 0) k.toDouble() else 10.0.pow(1 - 2 * k) / (1 + j) } })
        assertEquals(1, PasoAPaso(traza("iteración", "‖r‖∞", "‖Δx‖∞", "error hacia atrás η"), null).columnaProgreso)
        assertEquals(2, PasoAPaso(traza("n", "I(n)", "diferencia", "orden"), null).columnaProgreso)
        assertEquals(3, PasoAPaso(traza("a", "b", "integral", "error"), null).columnaProgreso)
        assertEquals(3, PasoAPaso(traza("k", "x", "f(x)", "|Δx|"), null).columnaProgreso)
        // sin ninguna así, el valor que va calculando (la primera columna tras el número de paso)
        assertEquals(1, PasoAPaso(traza("k", "x", "f(x)", "a", "f(a)", "b", "f(b)"), null).columnaProgreso)

        // positiva y bajando órdenes de magnitud: en escala logarítmica, con el paso señalado
        val p = PasoAPaso(traza("iteración", "‖r‖∞"), "El residuo es {‖r‖∞}.")
        assertTrue(p.logaritmica)
        val e = p.escena(2)
        assertEquals(TipoEscala.LOGARITMICA, e.ejeY.escala)
        assertEquals(3.0, e.primitivas.filterIsInstance<LineaVertical>().single().x, 0.0)
        val marca = e.primitivas.filterIsInstance<Puntos>().last()
        assertEquals(3.0, marca.xs.single(), 0.0)
        assertEquals(1e-3 / 2, marca.ys.single(), 1e-15)
        // con ceros, negativos o NaN, en escala lineal y sin esos puntos rotos
        // la x de bisección (2,1; 2,09…) no baja órdenes de magnitud: lineal
        assertFalse(PasoAPaso(Traza(listOf("k", "x"), List(5) { doubleArrayOf(it.toDouble(), 2.0 + 0.1 / (it + 1)) }), null).logaritmica)
        val conCero = Traza(listOf("n", "diferencia"), listOf(doubleArrayOf(1.0, Double.NaN), doubleArrayOf(2.0, -0.5), doubleArrayOf(3.0, 0.0)))
        val q = PasoAPaso(conCero, null)
        assertFalse(q.logaritmica)
        assertEquals(TipoEscala.LINEAL, q.escena(0).ejeY.escala)
        assertTrue(q.escena(0).vista().yMin.isFinite())
    }
}
