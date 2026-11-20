package es.rafael.calcnumerica.core.chaos

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Rejilla
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25G (PM10): caos en sistemas continuos y fractales. Validación del fichero: Lorenz (10, 28, 8/3) con λ₁ ≈ 0,906 y Σλ = −41/3; Hénon
 * (1,4; 0,3) con λ₁ ≈ 0,419; c = −1 está en Mandelbrot y c = 1 escapa; cada raíz de z³ − 1 atrae su entorno. Más: la sección de Poincaré, un
 * sistema no caótico, Julia y los errores.
 */
class CaosTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    private val lorenz = { _: Double, y: DoubleArray -> doubleArrayOf(10 * (y[1] - y[0]), y[0] * (28 - y[2]) - y[1], y[0] * y[1] - 8.0 / 3 * y[2]) }

    @Test
    fun `espectro de Lyapunov de Lorenz`() {
        val r = exito(Caos.lyapunov(lorenz, doubleArrayOf(1.0, 1.0, 1.0), paso = 0.01, transitorio = 50.0, tiempo = 1000.0))
        assertEquals(MetodoId.CAOS_LYAPUNOV_EDO, r.metodo)
        val l = r.valor.exponentes
        assertEquals(0.906, l[0], 0.04)
        assertEquals(0.0, l[1], 0.02)
        assertEquals(-41.0 / 3, l.sum(), 1e-3)
        assertTrue(r.valor.caotico)
        assertTrue(r.valor.dimensionKaplanYorke in 2.03..2.09, "${r.valor.dimensionKaplanYorke}")
        // un oscilador amortiguado no es caótico: los dos exponentes son negativos
        val amortiguado = { _: Double, y: DoubleArray -> doubleArrayOf(y[1], -y[0] - 0.5 * y[1]) }
        val a = exito(Caos.lyapunov(amortiguado, doubleArrayOf(1.0, 0.0), 0.01, 0.0, 100.0)).valor
        assertTrue(a.exponentes.all { it < 0 } && !a.caotico)
        assertEquals(-0.5, a.exponentes.sum(), 1e-6)
    }

    @Test
    fun `seccion de Poincare`() {
        // un oscilador armónico: x′ = y, y′ = −x; la sección y = 0 hacia arriba (y creciente) está en x = −r
        val armonico = { _: Double, y: DoubleArray -> doubleArrayOf(y[1], -y[0]) }
        val s = exito(Caos.poincare(armonico, doubleArrayOf(2.0, 0.0), plano = 1, valor = 0.0, paso = 0.01, tiempo = 50.0))
        assertEquals(MetodoId.CAOS_POINCARE, s.metodo)
        assertTrue(s.valor.puntos.size >= 7)
        for (p in s.valor.puntos) { assertEquals(-2.0, p[0], 1e-8); assertEquals(0.0, p[1], 1e-12) }
        // los tiempos entre cortes son el periodo 2π
        val t = s.valor.tiempos
        for (k in 1 until t.size) assertEquals(2 * PI, t[k] - t[k - 1], 1e-8)
    }

    @Test
    fun `mapa de Henon`() {
        val r = exito(Caos.henon(1.4, 0.3, iteraciones = 200_000))
        assertEquals(MetodoId.CAOS_HENON, r.metodo)
        assertEquals(0.419, r.valor.exponentes[0], 0.005)
        assertEquals(ln(0.3), r.valor.exponentes.sum(), 1e-9)
        assertTrue(r.valor.xs.size >= 10_000)
        assertTrue(r.valor.xs.all { abs(it) < 1.5 })
    }

    @Test
    fun `Mandelbrot y Julia`() {
        assertEquals(Fractales.MAX_DEFECTO, Fractales.escapeMandelbrot(-1.0, 0.0, Fractales.MAX_DEFECTO)) // no escapa
        assertEquals(3, Fractales.escapeMandelbrot(1.0, 0.0, 100)) // 0, 1, 2, 5: |5| > 2 en la tercera iteración
        assertEquals(Fractales.MAX_DEFECTO, Fractales.escapeMandelbrot(-0.1, 0.1, Fractales.MAX_DEFECTO)) // dentro del cardioide principal
        val img = exito(Fractales.mandelbrot(-2.0, 1.0, -1.5, 1.5, 60, 60, 200))
        assertEquals(MetodoId.FRACTAL_MANDELBROT, img.metodo)
        val rej = img.valor.escena.primitivas.filterIsInstance<Rejilla>().single()
        assertEquals(3600, rej.colores.size)
        // la fracción de puntos dentro del conjunto en esa ventana ronda el área 1,506/9 ≈ 0,167
        assertEquals(1.506 / 9, img.valor.fraccionDentro, 0.03)
        // Julia de c = 0: el disco unidad
        val j = exito(Fractales.julia(0.0, 0.0, -1.5, 1.5, -1.5, 1.5, 61, 61, 100)).valor
        assertEquals(PI / 9, j.fraccionDentro, 0.03)
    }

    @Test
    fun `cuencas de Newton de z cubo menos 1`() {
        val r = exito(Fractales.newton(listOf(-1.0, 0.0, 0.0, 1.0), -2.0, 2.0, -2.0, 2.0, 81, 81))
        assertEquals(MetodoId.FRACTAL_NEWTON, r.metodo)
        assertEquals(3, r.valor.raices.size)
        // cada raíz atrae los puntos de su entorno
        for ((k, raiz) in r.valor.raices.withIndex()) {
            for (a in 0 until 8) {
                val x = raiz[0] + 0.2 * cos(PI * a / 4); val y = raiz[1] + 0.2 * sin(PI * a / 4)
                val destino = Fractales.cuenca(listOf(-1.0, 0.0, 0.0, 1.0), x, y, r.valor.raices)
                assertEquals(k, destino, "desde ($x, $y)")
            }
        }
        // las tres raíces son las cúbicas de la unidad
        assertTrue(r.valor.raices.all { abs(hypot(it[0], it[1]) - 1) < 1e-12 })
        // las cuencas de las dos raíces conjugadas son simétricas (la rejilla también lo es) y las tres cubren casi todo
        val f = r.valor.fracciones
        val conj = r.valor.raices.indices.filter { abs(r.valor.raices[it][1]) > 0.1 }
        assertEquals(f[conj[0]], f[conj[1]], 1e-12)
        assertTrue(f.sum() > 0.99, "${f.toList()}")
    }

    @Test
    fun `errores`() {
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Caos.lyapunov(lorenz, doubleArrayOf(1.0, 1.0, 1.0), 0.0, 0.0, 10.0)).error)
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Fractales.newton(listOf(1.0), -1.0, 1.0, -1.0, 1.0, 10, 10)).error)
        // una órbita que escapa en Hénon: fallo tipado
        assertIs<Resultado.Fallo>(Caos.henon(3.0, 0.3, 1000))
    }
}
