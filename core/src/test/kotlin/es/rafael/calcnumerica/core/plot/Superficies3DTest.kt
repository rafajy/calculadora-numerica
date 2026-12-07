package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.multi.CalculoVectorial
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 27G (PH07): superficies paramétricas, de revolución, implícitas (marching tetrahedra) y campos con flechas. Referencias: el toro con
 * área 4π²Rr y volumen 2π²Rr² (también por el área y el flujo de la 25B); la esfera implícita con sus vértices sobre F = 0 y volumen 4π/3;
 * misma escena y cámara, mismo fotograma.
 */
class Superficies3DTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private val R = 2.0
    private val r = 0.5
    private val toro = { u: Double, v: Double -> doubleArrayOf((R + r * cos(v)) * cos(u), (R + r * cos(v)) * sin(u), r * sin(v)) }

    @Test
    fun `toro area y volumen`() {
        val m = assertIs<Resultado.Exito<Malla3D>>(Superficies3D.parametrica(toro, 0.0, 2 * PI, 0.0, 2 * PI, 200, 200, ctx))
        assertEquals(MetodoId.GRAF3D_PARAMETRICA, m.metodo)
        val area = 4 * PI * PI * R * r
        val vol = 2 * PI * PI * R * r * r
        assertEquals(area, m.valor.area(), 1e-3 * area)
        assertEquals(vol, m.valor.volumen(), 1e-3 * vol)
        // con la 25B: ∬|r_u × r_v| y el flujo de F = (x, y, z)/3 (teorema de Gauss)
        val a25 = (CalculoVectorial.area(toro, 0.0, 2 * PI, 0.0, 2 * PI, ctx = ctx) as Resultado.Exito).valor.valor
        assertEquals(area, a25, 1e-9 * area)
        val f25 = (CalculoVectorial.flujo(CampoVectorial { p -> DoubleArray(3) { p[it] / 3 } }, toro, 0.0, 2 * PI, 0.0, 2 * PI, ctx = ctx) as Resultado.Exito).valor.valor
        assertEquals(vol, abs(f25), 1e-9 * vol)
        // la malla converge con orden 2
        val e1 = abs((Superficies3D.parametrica(toro, 0.0, 2 * PI, 0.0, 2 * PI, 40, 40, ctx) as Resultado.Exito).valor.area() - area)
        val e2 = abs((Superficies3D.parametrica(toro, 0.0, 2 * PI, 0.0, 2 * PI, 80, 80, ctx) as Resultado.Exito).valor.area() - area)
        assertTrue(e1 / e2 in 3.5..4.5, "${e1 / e2}")
    }

    @Test
    fun `mobius y revolucion`() {
        val mobius = { u: Double, v: Double -> doubleArrayOf((1 + v / 2 * cos(u / 2)) * cos(u), (1 + v / 2 * cos(u / 2)) * sin(u), v / 2 * sin(u / 2)) }
        val mb = (Superficies3D.parametrica(mobius, 0.0, 2 * PI, -1.0, 1.0, 120, 20, ctx) as Resultado.Exito).valor
        assertEquals(2 * 120 * 20, mb.numTriangulos) // 2·nu·nv
        // la banda de Möbius (no orientable) tiene área ≈ 4,8 (integral numérica de |r_u × r_v|)
        val a25 = (CalculoVectorial.area(mobius, 0.0, 2 * PI, -1.0, 1.0, ctx = ctx) as Resultado.Exito).valor.valor
        assertEquals(a25, mb.area(), 2e-3 * a25)
        // esfera como revolución de √(1 − x²): área 4π, volumen 4π/3
        val esf = assertIs<Resultado.Exito<Malla3D>>(Superficies3D.revolucion({ x -> sqrt(maxOf(0.0, 1 - x * x)) }, -1.0, 1.0, 200, ctx))
        assertEquals(MetodoId.GRAF3D_REVOLUCION, esf.metodo)
        assertEquals(4 * PI, esf.valor.area(), 2e-3 * 4 * PI)
        assertEquals(4 * PI / 3, esf.valor.volumen(), 2e-3 * 4 * PI / 3)
    }

    @Test
    fun `esfera implicita por marching tetrahedra`() {
        val n = 32
        val f = FuncionMultivariable { p -> p[0] * p[0] + p[1] * p[1] + p[2] * p[2] - 1 }
        val m = assertIs<Resultado.Exito<Malla3D>>(Superficies3D.implicita(f, doubleArrayOf(-1.3, -1.3, -1.3), doubleArrayOf(1.3, 1.3, 1.3), n, ctx))
        assertEquals(MetodoId.GRAF3D_IMPLICITA, m.metodo)
        val h = 2.6 / n
        // cada vértice cumple |F| ≤ tolerancia de la celda (interpolación lineal de una cuadrática en una arista de hasta h√3)
        for (k in 0 until m.valor.numVertices) assertTrue(abs(f.evaluar(m.valor.vertice(k))) <= h * h, "vértice $k")
        assertEquals(4 * PI / 3, m.valor.volumen(), 2e-2 * 4 * PI / 3) // orientación coherente: el volumen cuadra
        assertEquals(4 * PI, m.valor.area(), 3e-2 * 4 * PI)
        // un polo (1/x − y) no produce una pared falsa en x = 0
        val polo = Superficies3D.implicita(FuncionMultivariable { p -> 1 / p[0] - p[1] }, doubleArrayOf(-1.0, -1.0, -1.0), doubleArrayOf(1.0, 1.0, 1.0), 15, ctx) as Resultado.Exito // sin nodo en x = 0
        for (k in 0 until polo.valor.numVertices) assertTrue(abs(polo.valor.vertice(k)[0]) > 0.05, "vértice en el polo")
        assertTrue(polo.avisos.isNotEmpty())
        assertIs<Resultado.Fallo>(Superficies3D.implicita(FuncionMultivariable { p -> p[0] * p[0] + 1 }, doubleArrayOf(-1.0, -1.0, -1.0), doubleArrayOf(1.0, 1.0, 1.0), 8, ctx))
    }

    @Test
    fun `campo con flechas`() {
        val c = assertIs<Resultado.Exito<Flechas3D>>(Superficies3D.campo({ p -> doubleArrayOf(-p[1], p[0], 0.5) }, doubleArrayOf(-1.0, -1.0, -1.0), doubleArrayOf(1.0, 1.0, 1.0), 5, ctx))
        assertEquals(MetodoId.GRAF3D_CAMPO, c.metodo)
        assertEquals(125, c.valor.numFlechas)
        assertEquals(sqrt(2.0 + 0.25), c.valor.moduloMax, 1e-14)
        val f = c.valor.fotograma(Camara.Inicial)
        assertEquals(125 * 5, f.colores.size) // tallo y cuatro trazos de la punta
        assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(Superficies3D.campo({ it }, doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 1.0), 5, ctx)).error)
    }

    @Test
    fun `misma escena mismo fotograma y escena para el pdf`() {
        val m = (Superficies3D.parametrica(toro, 0.0, 2 * PI, 0.0, 2 * PI, 30, 30, ctx) as Resultado.Exito).valor
        val cam = Camara(0.7, 0.5, 1.2)
        val a = m.fotograma(cam); val b = m.fotograma(cam)
        assertTrue(a.vertices.contentEquals(b.vertices) && a.colores.contentEquals(b.colores))
        assertEquals(m.numTriangulos * 12, a.vertices.size)
        val escena = Superficies3D.comoEscena(a, null, { "%.1f".formatear(it) })
        val tri = escena.primitivas.filterIsInstance<Triangulos>().single()
        assertEquals(m.numTriangulos * 2, tri.indices.size / 3) // cada triángulo y su compañero degenerado
        assertTrue(escena.primitivas.any { it is Texto })
    }
}
