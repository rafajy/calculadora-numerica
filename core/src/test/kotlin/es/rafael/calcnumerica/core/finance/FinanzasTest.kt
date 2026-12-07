package es.rafael.calcnumerica.core.finance

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Fase 21F: matemática financiera. Referencias del plan: 100 000 € a 30 años al 3 % nominal con cuotas mensuales dan 421,60 € de cuota;
 * (−100, 110) tiene TIR del 10 %; (−100, 230, −132), del 10 % y del 20 %; la duración de un bono cupón cero es su vencimiento; un bono a la par
 * rinde su cupón.
 */
class FinanzasTest {
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun bd(t: String) = BigDecimal(t)

    // ---------- capitalización y tipos ----------

    @Test
    fun `simple, compuesta y continua`() {
        assertEquals(1150.0, Capitalizacion.montante(1000.0, 0.05, 3.0, Regimen.SIMPLE), 1e-9)
        assertEquals(1157.625, Capitalizacion.montante(1000.0, 0.05, 3.0, Regimen.COMPUESTA), 1e-9)
        assertEquals(1000 * exp(0.15), Capitalizacion.montante(1000.0, 0.05, 3.0, Regimen.CONTINUA), 1e-9)
        // escala: lineal en el capital
        for (s in doubleArrayOf(1e-8, 1e8)) assertEquals(1157.625 * s, Capitalizacion.montante(1000.0 * s, 0.05, 3.0, Regimen.COMPUESTA), 1e-12 * 1157.625 * s)
    }

    @Test
    fun `TIN, TAE y su ida y vuelta`() {
        // 3 % nominal mensual: TAE = 1,0025¹² − 1 = 3,0415957...%
        assertEquals(0.030415956913506, Capitalizacion.taeDeTin(0.03, 12), 1e-14)
        assertEquals(0.03, Capitalizacion.tinDeTae(Capitalizacion.taeDeTin(0.03, 12), 12), 1e-15)
        assertEquals(0.03, Capitalizacion.taeDeTin(0.03, 1), 0.0)
        assertEquals(Math.expm1(0.03), Capitalizacion.taeContinua(0.03), 0.0)
        // un tipo diminuto no pierde cifras (expm1/log1p)
        assertEquals(1e-12, Capitalizacion.taeDeTin(1e-12, 12), 1e-24)
        assertFailsWith<IllegalArgumentException> { Capitalizacion.taeDeTin(-13.0, 12) }
    }

    @Test
    fun `rentas pospagables y prepagables`() {
        val va = 7.721734929184818 // (1 − 1,05⁻¹⁰)/0,05
        assertEquals(va, Rentas.valorActual(1.0, 0.05, 10, prepagable = false), 1e-13)
        assertEquals(va * 1.05, Rentas.valorActual(1.0, 0.05, 10, prepagable = true), 1e-13)
        assertEquals(va * Math.pow(1.05, 10.0), Rentas.valorFinal(1.0, 0.05, 10, prepagable = false), 1e-12)
        // tipo 0: n cuotas
        assertEquals(10.0, Rentas.valorActual(1.0, 0.0, 10, prepagable = false), 0.0)
        for (s in doubleArrayOf(1e-8, 1e8)) assertEquals(va * s, Rentas.valorActual(s, 0.05, 10, false), 1e-13 * s)
    }

    // ---------- amortización ----------

    @Test
    fun `frances - 100000 a 30 anos al 3 por ciento mensual es 421,60 y el cuadro suma exactamente el capital`() {
        val i = 0.03 / 12
        assertEquals(421.6040, Amortizacion.cuota(100_000.0, i, 360), 1e-4)
        val c = Amortizacion.cuadro(100_000.0, i, 360, SistemaAmortizacion.FRANCES)
        assertEquals(360, c.filas.size)
        assertEquals(bd("421.60"), c.filas.first().cuota)
        assertEquals(bd("250.00"), c.filas.first().interes) // 100 000 · 0,0025
        assertEquals(0, bd("100000.00").compareTo(c.totalAmortizado))
        assertEquals(0, BigDecimal.ZERO.compareTo(c.filas.last().pendiente))
        // cada fila cuadra: cuota = interés + amortización, y el pendiente baja en lo amortizado
        var pendiente = bd("100000.00")
        for (f in c.filas) {
            assertEquals(0, f.cuota.compareTo(f.interes + f.amortizacion), "fila ${f.periodo}")
            pendiente -= f.amortizacion
            assertEquals(0, pendiente.compareTo(f.pendiente), "fila ${f.periodo}")
            assertTrue(f.cuota.scale() <= 2 && f.interes.scale() <= 2)
        }
        // la última cuota se ajusta: recoge los 0,4 céntimos que se redondearon en cada una de las 359 anteriores, con sus intereses
        val ajuste = c.filas.last().cuota - bd("421.60")
        assertTrue(ajuste > BigDecimal.ZERO && ajuste < bd("3.00"), "ajuste $ajuste")
        assertEquals(0, (c.totalCuotas - c.totalIntereses).compareTo(bd("100000.00")))
    }

    @Test
    fun `aleman y americano`() {
        val a = Amortizacion.cuadro(10_000.0, 0.01, 3, SistemaAmortizacion.ALEMAN)
        // 10 000 / 3 = 3333,33 y la última 3333,34
        assertEquals(listOf(bd("3333.33"), bd("3333.33"), bd("3333.34")), a.filas.map { it.amortizacion })
        assertEquals(listOf(bd("100.00"), bd("66.67"), bd("33.33")), a.filas.map { it.interes })
        assertEquals(0, BigDecimal.ZERO.compareTo(a.filas.last().pendiente))
        val m = Amortizacion.cuadro(10_000.0, 0.01, 3, SistemaAmortizacion.AMERICANO)
        assertEquals(listOf(bd("100.00"), bd("100.00"), bd("10100.00")), m.filas.map { it.cuota })
        assertEquals(0, bd("10000.00").compareTo(m.totalAmortizado))
        // tipo 0 en el francés: cuota = C/n
        val cero = Amortizacion.cuadro(1000.0, 0.0, 3, SistemaAmortizacion.FRANCES)
        assertEquals(bd("333.33"), cero.filas.first().cuota)
        assertEquals(0, bd("1000.00").compareTo(cero.totalAmortizado))
    }

    @Test
    fun `escala - sin redondeo el cuadro suma el capital con 1e-8 y con 1e8`() {
        for (s in doubleArrayOf(1e-8, 1.0, 1e8)) {
            val c = Amortizacion.cuadro(100_000.0 * s, 0.0025, 360, SistemaAmortizacion.FRANCES, decimales = null)
            assertEquals(0, BigDecimal.ZERO.compareTo(c.filas.last().pendiente), "escala $s")
            assertEquals(0, BigDecimal.valueOf(100_000.0 * s).compareTo(c.totalAmortizado), "escala $s")
            assertEquals(421.6040 * s, c.filas.first().cuota.toDouble(), 1e-4 * s)
        }
        // con céntimos, 1e8 también
        val grande = Amortizacion.cuadro(1e8, 0.0025, 360, SistemaAmortizacion.FRANCES)
        assertEquals(0, bd("100000000.00").compareTo(grande.totalAmortizado))
        // un capital de menos de un céntimo no tiene cuadro en céntimos: lo dice
        val e = assertFailsWith<IllegalArgumentException> { Amortizacion.cuadro(1e-8, 0.0025, 360, SistemaAmortizacion.FRANCES) }
        assertTrue("céntimo" in e.message!!)
    }

    // ---------- VAN y TIR ----------

    @Test
    fun `TIR del 10 por ciento y del 10 y 20 con su cota de Descartes`() {
        val una = VanTir.tir(doubleArrayOf(-100.0, 110.0), ctx)
        assertEquals(1, una.cotaDescartes)
        assertEquals(1, una.tirs.size)
        assertEquals(0.1, una.tirs[0], 1e-12)
        val dos = VanTir.tir(doubleArrayOf(-100.0, 230.0, -132.0), ctx)
        assertEquals(2, dos.cotaDescartes)
        assertEquals(2, dos.tirs.size)
        assertEquals(0.1, dos.tirs[0], 1e-10)
        assertEquals(0.2, dos.tirs[1], 1e-10)
        for (t in una.tirs + dos.tirs) assertTrue(abs(VanTir.van(doubleArrayOf(-100.0, 230.0, -132.0), t)) < 1e-9 * 462 || t == una.tirs[0])
        for ((r, v) in dos.tirs.zip(dos.vanEnTir)) assertTrue(abs(v) < 1e-9 * 462, "VAN en $r = $v")
        assertEquals(10.0, VanTir.van(doubleArrayOf(-100.0, 110.0), 0.0), 1e-13)
    }

    @Test
    fun `sin TIR lo dice, y la TIR no cambia con la escala de los importes`() {
        val nada = VanTir.tir(doubleArrayOf(100.0, 50.0), ctx)
        assertEquals(0, nada.cotaDescartes)
        assertTrue(nada.tirs.isEmpty())
        // con cambio de signo pero la TIR fuera de (−99 %, 1000 %]: (−1, 20) tendría 1900 %
        assertTrue(VanTir.tir(doubleArrayOf(-1.0, 20.0), ctx).tirs.isEmpty())
        val flujos = doubleArrayOf(-1000.0, 300.0, 400.0, 500.0, 200.0)
        val base = VanTir.tir(flujos, ctx).tirs.single()
        for (s in doubleArrayOf(1e-8, 1e8)) {
            val t = VanTir.tir(DoubleArray(flujos.size) { flujos[it] * s }, ctx)
            assertEquals(base, t.tirs.single(), 1e-12, "escala $s")
            assertTrue(abs(t.vanEnTir.single()) < 1e-9 * 2400 * s)
        }
        // un proyecto de 360 periodos no desborda en r = −99 %
        val largo = DoubleArray(361) { if (it == 0) -100_000.0 else 421.6040 }
        assertEquals(0.0025, VanTir.tir(largo, ctx).tirs.single(), 1e-7)
    }

    // ---------- bonos ----------

    @Test
    fun `bonos - cupon cero, a la par y duraciones contra la derivada del precio`() {
        val cero = Bono(nominal = 1000.0, cupon = 0.0, anos = 7.0, frecuencia = 1)
        assertEquals(7.0, Bonos.duracionMacaulay(cero, 0.04), 1e-12)
        assertEquals(1000 / Math.pow(1.04, 7.0), Bonos.precio(cero, 0.04), 1e-9)
        val par = Bono(nominal = 100.0, cupon = 0.05, anos = 10.0, frecuencia = 2)
        assertEquals(100.0, Bonos.precio(par, 0.05), 1e-10)
        assertEquals(0.05, Bonos.rendimiento(par, 100.0, ctx), 1e-12)
        // libro: 3 años, cupón anual del 10 % al 10 %: D = 2,7355
        val b = Bono(100.0, 0.10, 3.0, 1)
        assertEquals(2.735537190082645, Bonos.duracionMacaulay(b, 0.10), 1e-12)
        // modificada = −P′/P y convexidad = P″/P, por diferencias centradas
        for (bono in listOf(b, par, Bono(1000.0, 0.03, 5.5, 2))) {
            val y = 0.04
            val h = 1e-4
            val p = Bonos.precio(bono, y)
            val d1 = (Bonos.precio(bono, y + 1e-6) - Bonos.precio(bono, y - 1e-6)) / 2e-6
            val d2 = (Bonos.precio(bono, y + h) - 2 * p + Bonos.precio(bono, y - h)) / (h * h)
            assertEquals(-d1 / p, Bonos.duracionModificada(bono, y), 1e-7)
            assertEquals(d2 / p, Bonos.convexidad(bono, y), 1e-4)
        }
        // escala del nominal: el rendimiento no cambia
        for (s in doubleArrayOf(1e-8, 1e8)) assertEquals(0.05, Bonos.rendimiento(Bono(100.0 * s, 0.05, 10.0, 2), 100.0 * s, ctx), 1e-12)
        assertFailsWith<IllegalArgumentException> { Bono(100.0, 0.05, 10.3, 2) } // 20,6 periodos
        // 360 periodos: el precio desborda en −99 %, y aun así el rendimiento se encuentra (o se dice que no lo hay)
        val largo = Bono(1000.0, 0.05, 30.0, 12)
        assertEquals(0.05, Bonos.rendimiento(largo, Bonos.precio(largo, 0.05), ctx), 1e-12)
        assertFailsWith<IllegalArgumentException> { Bonos.rendimiento(largo, 1e300, ctx) }
    }
}
