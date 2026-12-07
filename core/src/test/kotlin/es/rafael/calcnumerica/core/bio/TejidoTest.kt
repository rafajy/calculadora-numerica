package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.grid.Rejilla
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 24H (B15): morfogénesis y tejidos sobre las rejillas de la 24G. Validación del fichero: semilla fija, misma evolución; ninguna celda en dos
 * estados; balance de nacimientos y muertes. Más: la compacidad de formas conocidas, el crecimiento compacto sin muerte, la inhibición por
 * contacto, la clasificación por adhesión diferencial (el índice de mezcla baja) y los errores.
 */
class TejidoTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error

    @Test
    fun `compacidad, perimetro, mezcla y grupos de formas conocidas`() {
        // un cuadrado de 10×10: A = 100, P = 40, compacidad 4πA/P² = π/4
        val r = Rejilla(20, 20, 3)
        for (i in 5 until 15) for (j in 5 until 15) r[i, j] = 1
        val m = Tejido.medidas(r)
        assertEquals(100, m.area)
        assertEquals(40, m.perimetro)
        assertEquals(PI / 4, m.compacidad, 1e-15)
        assertEquals(0.0, m.mezcla!!, 0.0)
        assertEquals(listOf(100), m.grupos)
        // tablero de ajedrez de dos tipos: toda pareja vecina es heterotípica
        val t = Rejilla(4, 4, 3)
        for (i in 0 until 4) for (j in 0 until 4) t[i, j] = 1 + (i + j) % 2
        assertEquals(1.0, Tejido.medidas(t).mezcla!!, 0.0)
        // dos grupos separados
        val g = Rejilla(5, 5, 3).also { it[0, 0] = 1; it[0, 1] = 1; it[4, 4] = 2 }
        assertEquals(listOf(2, 1), Tejido.medidas(g).grupos)
    }

    private val base = ParametrosTejido(filas = 40, columnas = 40, barridos = 60, radioInicial = 4.0, semilla = 11)

    @Test
    fun `misma semilla, misma evolucion, estados validos y balance exacto de nacimientos y muertes`() {
        val p = base.copy(division = doubleArrayOf(0.3, 0.2), muerte = doubleArrayOf(0.05, 0.05), migracion = 0.2, fraccionB = 0.5)
        val r = exito(Tejido.simular(p))
        assertEquals(MetodoId.BIO_TEJIDO, r.metodo)
        val a = r.valor
        val b = exito(Tejido.simular(p)).valor
        for (k in a.evolucion.fotogramas.indices) assertContentEquals(a.evolucion.fotogramas[k], b.evolucion.fotogramas[k])
        for (f in a.evolucion.fotogramas) assertTrue(f.all { it.toInt() in 0..2 })
        val n0 = a.area[0]
        for (k in a.area.indices) assertEquals(n0 + a.nacimientos[k] - a.muertes[k], a.area[k], "barrido $k")
        assertTrue(a.nacimientos.last() > 0 && a.muertes.last() > 0)
        // los recuentos de la evolución cuadran con el área
        for (k in a.area.indices) assertEquals(a.area[k], a.evolucion.recuentos[k][1] + a.evolucion.recuentos[k][2])
        // otra semilla, otra evolución
        val c = exito(Tejido.simular(p.copy(semilla = 12))).valor
        assertTrue(!a.evolucion.fotogramas.last().contentEquals(c.evolucion.fotogramas.last()))
    }

    @Test
    fun `sin muerte el grupo crece compacto y la division se frena por contacto`() {
        val p = base.copy(division = doubleArrayOf(0.5, 0.0), muerte = doubleArrayOf(0.0, 0.0), migracion = 0.0, fraccionB = 0.0, barridos = 30)
        val s = exito(Tejido.simular(p)).valor
        assertTrue(s.area.last() > 4 * s.area[0], "crece: ${s.area[0]} → ${s.area.last()}")
        assertEquals(0, s.muertes.last())
        // un grupo conexo y compacto: con el perímetro de aristas, un disco digital ideal da π²/16 ≈ 0,62 y el borde rugoso de Eden lo baja a
        // ~0,1–0,2; las mismas células dispersas al azar darían 4πA/(4A)² ≈ π/(4A) (unas 0,006 aquí): el grupo es más de 10 veces más compacto
        assertEquals(1, s.grupos.size)
        val dispersas = PI / (4.0 * s.area.last())
        assertTrue(s.compacidad.last() > 10 * dispersas, "compacidad ${s.compacidad.last()} frente a $dispersas")
        // y no tiene huecos: casi todo lo que hay dentro del radio de giro está ocupado
        val f = s.evolucion.fotogramas.last()
        val celdas = f.indices.filter { f[it].toInt() != 0 }
        val ci = celdas.map { it / 40 }.average()
        val cj = celdas.map { it % 40 }.average()
        val rg = kotlin.math.sqrt(celdas.sumOf { val di = it / 40 - ci; val dj = it % 40 - cj; di * di + dj * dj } / celdas.size)
        val dentroRg = f.indices.filter { val di = it / 40 - ci; val dj = it % 40 - cj; di * di + dj * dj <= rg * rg }
        assertTrue(dentroRg.count { f[it].toInt() != 0 }.toDouble() / dentroRg.size > 0.95)
        // inhibición por contacto: el número de nacimientos de un barrido no pasa de las celdas del borde
        val dentro = Tejido.medidas(Rejilla(40, 40, 3).also { r -> for (i in 0 until 40) for (j in 0 until 40) r[i, j] = 1 })
        assertEquals(1600, dentro.area)
        val lleno = exito(Tejido.simular(p.copy(radioInicial = 100.0, barridos = 5))).valor
        assertEquals(0, lleno.nacimientos.last()) // la rejilla llena no tiene sitio para dividirse
    }

    @Test
    fun `adhesion diferencial - el indice de mezcla baja`() {
        val p = base.copy(
            division = doubleArrayOf(0.0, 0.0), muerte = doubleArrayOf(0.0, 0.0), migracion = 1.0, fraccionB = 0.5, radioInicial = 14.0, barridos = 120,
            jAA = 1.0, jBB = 1.0, jAB = 4.0, jMedio = 3.0, temperatura = 1.0,
        )
        val s = exito(Tejido.simular(p)).valor
        val m0 = s.mezcla!!.first()
        val m1 = s.mezcla.last()
        assertTrue(m0 > 0.4, "al principio mezclados: $m0")
        assertTrue(m1 < 0.7 * m0, "se separan: $m0 → $m1")
        // sin preferencia (J iguales) la mezcla no baja
        val neutro = exito(Tejido.simular(p.copy(jAB = 1.0, jMedio = 1.0))).valor
        assertTrue(neutro.mezcla!!.last() > 0.8 * neutro.mezcla.first())
        // el área no cambia (sin división ni muerte)
        assertEquals(s.area.first(), s.area.last())
    }

    @Test
    fun `errores`() {
        assertIs<ErrorNumerico.ParametroInvalido>(error(Tejido.simular(base.copy(division = doubleArrayOf(0.6, 0.0), muerte = doubleArrayOf(0.5, 0.0)))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Tejido.simular(base.copy(migracion = -0.1))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Tejido.simular(base.copy(temperatura = 0.0))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Tejido.simular(base.copy(fraccionB = 1.5))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Tejido.simular(base.copy(radioInicial = 0.1))))
        assertIs<ErrorNumerico.ParametroInvalido>(error(Tejido.simular(base.copy(filas = 1000, columnas = 1000))))
    }
}

class GraficosTejidoTest {
    @Test
    fun `las escenas del tejido`() {
        val s = (Tejido.simular(ParametrosTejido(filas = 20, columnas = 20, barridos = 5, fraccionB = 0.5)) as Resultado.Exito).valor
        assertEquals(3, es.rafael.calcnumerica.core.plot.GraficosBio.crecimientoTejido(s).primitivas.size)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosBio.formaTejido(s).primitivas.size)
        assertTrue(es.rafael.calcnumerica.core.plot.GraficosBio.gruposTejido(s)!!.primitivas.isNotEmpty())
    }
}
