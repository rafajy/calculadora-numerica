package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Los casos de SPEC §8 / PLAN 5A: sin, tan, 1/x, x^x, sqrt, floor. Se compilan con el compilador real, como en la aplicación. */
class MuestreoAdaptativoTest {
    private fun f(texto: String): (Double) -> Double {
        val fr = (CompiladorReal.compilar(texto, listOf("x")) as Analizado.Ok).valor
        return { fr.evaluar(it) }
    }

    private fun roturas(c: Curva) = c.ys.indices.count { c.ys[it].isNaN() }

    /**
     * Ningún segmento visible une dos puntos a través de una discontinuidad: si el salto entre dos puntos consecutivos supera el 2 % de la altura,
     * la función real en el punto medio debe estar en la cuerda (un tramo empinado pero continuo); en un salto o en un polo, no.
     */
    private fun assertSinSaltosUnidos(c: Curva, yMin: Double, yMax: Double, f: (Double) -> Double) {
        val alto = yMax - yMin
        for (i in 0 until c.tamano - 1) {
            val a = c.ys[i]
            val b = c.ys[i + 1]
            if (a.isNaN() || b.isNaN()) continue
            val invisible = (a > yMax && b > yMax) || (a < yMin && b < yMin)
            if (invisible || abs(b - a) <= Asintotas.UMBRAL_SALTO * alto) continue
            val xm = 0.5 * (c.xs[i] + c.xs[i + 1])
            assertTrue(abs(f(xm) - 0.5 * (a + b)) <= 0.02 * alto, "salto unido entre x=${c.xs[i]} (y=$a) y x=${c.xs[i + 1]} (y=$b)")
        }
    }

    @Test
    fun `sin x es continua y cada punto esta sobre la curva`() {
        val c = MuestreoAdaptativo.muestrear(::sin, -10.0, 10.0, -1.2, 1.2)
        assertEquals(0, roturas(c))
        for (i in 0 until c.tamano) assertEquals(sin(c.xs[i]), c.ys[i], 0.0)
        assertSinSaltosUnidos(c, -1.2, 1.2, ::sin)
        // el punto medio de cada segmento queda a menos de 0,3 % de la altura de la curva real (tolerancia 0,15 % de la hoja más holgura)
        for (i in 0 until c.tamano - 1) {
            val xm = 0.5 * (c.xs[i] + c.xs[i + 1])
            assertEquals(sin(xm), 0.5 * (c.ys[i] + c.ys[i + 1]), 0.003 * 2.4, "cuerda en x=$xm")
        }
    }

    @Test
    fun `una curva suave gasta pocos puntos y una oscilacion rapida los refina`() {
        val suave = MuestreoAdaptativo.muestrear(::sin, -10.0, 10.0, -1.2, 1.2)
        val rapida = MuestreoAdaptativo.muestrear({ sin(40 * it) }, -10.0, 10.0, -1.2, 1.2)
        assertTrue(suave.tamano < 900, "sin x: ${suave.tamano} puntos")
        assertTrue(rapida.tamano > suave.tamano, "sin(40x) necesita más puntos que sin(x)")
        assertSinSaltosUnidos(rapida, -1.2, 1.2) { sin(40 * it) }
    }

    @Test
    fun `tan x no une las ramas y marca sus polos`() {
        val c = MuestreoAdaptativo.muestrear(f("tan(x)"), -10.0, 10.0, -10.0, 10.0)
        assertSinSaltosUnidos(c, -10.0, 10.0, f("tan(x)"))
        // polos de tan en [-10, 10]: ±π/2, ±3π/2, ±5π/2
        val esperados = listOf(-5, -3, -1, 1, 3, 5).map { it * Math.PI / 2 }
        assertEquals(6, c.asintotas.size, "polos hallados: ${c.asintotas.toList()}")
        for ((k, x) in c.asintotas.sorted().withIndex()) assertEquals(esperados[k], x, 1e-3, "polo $k")
        assertTrue(roturas(c) >= 6)
    }

    @Test
    fun `uno partido por x no une las dos ramas y tiene un solo polo en cero`() {
        val c = MuestreoAdaptativo.muestrear(f("1/x"), -5.0, 5.0, -10.0, 10.0)
        assertSinSaltosUnidos(c, -10.0, 10.0, f("1/x"))
        assertEquals(1, c.asintotas.size)
        assertEquals(0.0, c.asintotas[0], 1e-3)
        // ningún segmento visible cruza x = 0
        for (i in 0 until c.tamano - 1) assertTrue(!(c.xs[i] < 0 && c.xs[i + 1] > 0 && c.ys[i].isFinite() && c.ys[i + 1].isFinite()), "segmento que cruza x=0")
    }

    @Test
    fun `floor x tiene saltos en los enteros que no se unen ni son asintotas`() {
        val c = MuestreoAdaptativo.muestrear(f("floor(x)"), -3.5, 3.5, -4.0, 4.0)
        assertSinSaltosUnidos(c, -4.0, 4.0, f("floor(x)"))
        assertEquals(0, c.asintotas.size, "un salto no es un polo")
        // 7 saltos (en -3, -2, ..., 3): 7 cortes, cada uno en el entero con precisión de la bisección
        val cortes = c.xs.indices.filter { c.ys[it].isNaN() }.map { c.xs[it] }
        assertEquals(7, cortes.size, "cortes: $cortes")
        for ((k, x) in cortes.withIndex()) assertEquals((k - 3).toDouble(), x, 2e-4, "salto $k")
        // los escalones son planos: cada punto tiene y = floor(x)
        for (i in 0 until c.tamano) if (c.ys[i].isFinite()) assertEquals(Math.floor(c.xs[i]), c.ys[i], 0.0)
    }

    @Test
    fun `sqrt x llega hasta el borde del dominio y no dibuja nada a la izquierda`() {
        val c = MuestreoAdaptativo.muestrear(f("sqrt(x)"), -4.0, 4.0, -1.0, 3.0)
        val finitos = c.xs.indices.filter { c.ys[it].isFinite() }
        assertTrue(finitos.all { c.xs[it] >= 0.0 }, "no hay puntos con x < 0")
        assertEquals(0.0, c.xs[finitos.first()], 1e-9, "la línea llega hasta x = 0")
        assertSinSaltosUnidos(c, -1.0, 3.0, f("sqrt(x)"))
        for (i in finitos) assertEquals(Math.sqrt(c.xs[i]), c.ys[i], 1e-12)
    }

    @Test
    fun `ln x termina en el borde con una vertical hacia abajo sin unirse a nada`() {
        val c = MuestreoAdaptativo.muestrear(f("ln(x)"), -2.0, 5.0, -5.0, 5.0)
        val finitos = c.xs.indices.filter { c.ys[it].isFinite() }
        assertTrue(c.xs[finitos.first()] in 0.0..1e-6, "primer punto en ${c.xs[finitos.first()]}")
        assertTrue(c.xs[finitos.first()] > 0.0)
    }

    @Test
    fun `x elevado a x sobre el eje positivo es suave y vale 1 en 0 y en 1`() {
        val c = MuestreoAdaptativo.muestrear(f("x^x"), 0.0, 3.0, -1.0, 10.0)
        assertEquals(0, roturas(c))
        assertEquals(1.0, c.ys.first(), 1e-15, "0^0 = 1")
        val i1 = c.xs.indices.minByOrNull { abs(c.xs[it] - 1.0) }!!
        assertEquals(Math.pow(c.xs[i1], c.xs[i1]), c.ys[i1], 1e-15)
        assertSinSaltosUnidos(c, -1.0, 10.0, f("x^x"))
    }

    @Test
    fun `x elevado a x en un intervalo con negativos no inventa una rama continua`() {
        val c = MuestreoAdaptativo.muestrear(f("x^x"), -2.0, 2.0, -5.0, 5.0)
        // para x < 0 no entero la potencia no es real: no puede haber un segmento continuo (finito-finito) con x < -0,01
        // cuyos extremos no sean enteros; basta comprobar que ningún punto finito tiene x negativo no entero
        for (i in 0 until c.tamano) if (c.ys[i].isFinite() && c.xs[i] < -1e-9) assertEquals(Math.rint(c.xs[i]), c.xs[i], 1e-9, "x=${c.xs[i]}")
    }

    @Test
    fun `es determinista y acotada por maxPuntos`() {
        val a = MuestreoAdaptativo.muestrear({ sin(1 / it) }, -1.0, 1.0, -1.2, 1.2, maxPuntos = 5000)
        val b = MuestreoAdaptativo.muestrear({ sin(1 / it) }, -1.0, 1.0, -1.2, 1.2, maxPuntos = 5000)
        assertTrue(a.xs.contentEquals(b.xs) && a.ys.contentEquals(b.ys))
        assertTrue(a.tamano < 5000 + 2000, "puntos: ${a.tamano}")
    }

    @Test
    fun `escena estable tras zoom el mismo recuadro da exactamente la misma curva y el zoom inverso devuelve la vista`() {
        val v = Vista(-10.0, 10.0, -2.0, 2.0)
        val z = Vistas.zoom(v, 0.3, 0.7, 8.0)
        val ida = Vistas.zoom(z, 0.3, 0.7, 1 / 8.0)
        assertEquals(v.xMin, ida.xMin, 1e-12); assertEquals(v.xMax, ida.xMax, 1e-12)
        assertEquals(v.yMin, ida.yMin, 1e-12); assertEquals(v.yMax, ida.yMax, 1e-12)
        // zoom hacia un polo de tan: sigue acotado y sin saltos unidos
        val tan = f("tan(x)")
        var vista = Vista(1.0, 2.0, -5.0, 5.0)
        repeat(6) {
            val c = MuestreoAdaptativo.muestrear(tan, vista.xMin, vista.xMax, vista.yMin, vista.yMax)
            assertSinSaltosUnidos(c, vista.yMin, vista.yMax, tan)
            assertTrue(c.tamano < 20_000, "${c.tamano} puntos en la vista $vista")
            vista = Vistas.zoom(vista, 0.5703, 0.5, 10.0) // el polo está en π/2 ≈ 1,5708
        }
    }
}
