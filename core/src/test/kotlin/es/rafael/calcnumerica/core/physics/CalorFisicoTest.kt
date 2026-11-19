package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Fase 24B (F13): transferencia de calor física. Validación del fichero: barra aislada sin fuente (energía total constante) y el límite del
 * enfriamiento newtoniano. Más: los estacionarios con temperaturas fijas, con convección y con fuente uniforme (fórmulas cerradas; la malla los da
 * exactos), la radiación estacionaria (con T_L hallada por bisección independiente), el modo senoidal que decae como e^(−απ²t/L²), el balance de
 * energía, los errores tipados y la escala de L y de t.
 */
class CalorFisicoTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())
    private fun error(r: Resultado<*>): ErrorNumerico = assertIs<Resultado.Fallo>(r, r.toString()).error
    private val aislada = FronteraTermica(TipoFronteraTermica.AISLADO)
    private fun fija(t: Double) = FronteraTermica(TipoFronteraTermica.TEMPERATURA, valor = t)

    @Test
    fun `barra aislada sin fuente - la energia total es constante y la temperatura tiende a la media`() {
        val l = 0.5
        val p = ProblemaCalorFisico(l, k = 50.0, rho = 7850.0, c = 490.0, inicial = { 20 + 80 * (if (it < 0.2) 1.0 else 0.0) + 10 * sin(PI * it / l) }, izquierda = aislada, derecha = aislada, tFinal = 5e5)
        for (cn in listOf(true, false)) {
            val r = exito(CalorFisico.resolver(p, 100, 500, crankNicolson = cn))
            assertEquals(MetodoId.FIS_CALOR_CONDUCCION, r.metodo)
            val s = r.valor
            for (e in s.energia) assertEquals(0.0, e, 1e-9 * s.escalaEnergia)
            assertTrue(s.residuoBalance < 1e-12, "residuo ${s.residuoBalance}")
            // a t grande, uniforme (con el implícito; Crank–Nicolson con r ≈ 520 apenas amortigua los modos altos del salto inicial)
            if (!cn) {
                val media = s.final.average()
                for (t in s.final) assertEquals(media, t, 1e-6)
            }
            assertTrue(abs(s.flujoIzquierda.last()) == 0.0 && abs(s.flujoDerecha.last()) == 0.0)
        }
    }

    @Test
    fun `estacionario con temperaturas fijas - perfil lineal y flujo k por diferencia entre L`() {
        val k = 237.0
        val l = 0.3
        val p = ProblemaCalorFisico(l, k, rho = 2700.0, c = 897.0, inicial = { 20.0 }, izquierda = fija(100.0), derecha = fija(0.0), tFinal = 3e4)
        val s = exito(CalorFisico.resolver(p, 30, 300, crankNicolson = false)).valor
        for (i in s.x.indices) assertEquals(100 * (1 - s.x[i] / l), s.final[i], 1e-8)
        for (q in s.flujoFinal) assertEquals(k * 100 / l, q, 1e-6)
        // en estacionario entra por la izquierda lo que sale por la derecha
        assertEquals(k * 100 / l, s.flujoIzquierda.last(), 1e-5)
        assertEquals(-k * 100 / l, s.flujoDerecha.last(), 1e-5)
    }

    @Test
    fun `estacionario con conveccion y con fuente uniforme`() {
        // T(0) = 80, convección h = 25 hacia T∞ = 20: T(x) = T0 − (T0 − T∞)·(h·x/k)/(1 + h·L/k)
        val k = 1.5
        val l = 0.2
        val h = 25.0
        val p = ProblemaCalorFisico(l, k, 1000.0, 1000.0, { 50.0 }, fija(80.0), FronteraTermica(TipoFronteraTermica.CONVECCION, h = h, tInf = 20.0), tFinal = 2e6)
        val s = exito(CalorFisico.resolver(p, 40, 400, crankNicolson = false)).valor
        for (i in s.x.indices) assertEquals(80 - 60 * (h * s.x[i] / k) / (1 + h * l / k), s.final[i], 1e-8)
        // fuente uniforme q con T = 0 en los dos extremos: T(x) = q·x(L − x)/(2k), máximo qL²/(8k)
        val q = 5e4
        val f = ProblemaCalorFisico(l, k, 1000.0, 1000.0, { 0.0 }, fija(0.0), fija(0.0), fuente = { _, _ -> q }, tFinal = 2e6)
        val sf = exito(CalorFisico.resolver(f, 40, 400, crankNicolson = false)).valor
        for (i in sf.x.indices) assertEquals(q * sf.x[i] * (l - sf.x[i]) / (2 * k), sf.final[i], 1e-7)
        assertTrue(sf.residuoBalance < 1e-12)
    }

    @Test
    fun `enfriamiento newtoniano con Biot pequeno - la media cae como exp menos 2 h t entre rho c L`() {
        val k = 400.0
        val l = 0.01
        val rho = 8900.0
        val c = 385.0
        val h = 10.0 // Bi = hL/(2k) = 1,25e-4
        val conv = FronteraTermica(TipoFronteraTermica.CONVECCION, h = h, tInf = 0.0)
        val tau = rho * c * l / (2 * h)
        val p = ProblemaCalorFisico(l, k, rho, c, { 100.0 }, conv, conv, tFinal = 2 * tau)
        val s = exito(CalorFisico.resolver(p, 20, 2000)).valor
        for (j in s.tiempos.indices) {
            val media = s.medias[j]
            assertEquals(100 * exp(-s.tiempos[j] / tau), media, 100 * 1e-3)
        }
        assertTrue(s.residuoBalance < 1e-12)
        // la energía que se pierde es la que sale por convección
        assertEquals(s.calorEntrado.last(), s.energia.last(), 1e-9 * s.escalaEnergia)
    }

    @Test
    fun `radiacion estacionaria - k por T0 menos TL entre L igual a eps sigma por TL4 menos Tinf4`() {
        val k = 1.0
        val l = 0.1
        val eps = 0.8
        val t0 = 500.0
        val tInf = 300.0
        val sigma = CalorFisico.SIGMA
        // T_L por bisección (independiente del motor)
        var a = tInf
        var b = t0
        repeat(200) {
            val m = 0.5 * (a + b)
            if (k * (t0 - m) / l - eps * sigma * (m * m * m * m - tInf * tInf * tInf * tInf) > 0) a = m else b = m
        }
        val tl = 0.5 * (a + b)
        val rad = FronteraTermica(TipoFronteraTermica.RADIACION, tInf = tInf, emisividad = eps)
        val p = ProblemaCalorFisico(l, k, 100.0, 100.0, { 400.0 }, fija(t0), rad, tFinal = 2000.0, kelvin = true)
        val r = exito(CalorFisico.resolver(p, 20, 400, crankNicolson = false))
        assertEquals(tl, r.valor.final.last(), 1e-8)
        assertTrue(r.valor.residuoBalance < 1e-12)
        // lo mismo en grados Celsius
        val pc = ProblemaCalorFisico(l, k, 100.0, 100.0, { 400.0 - 273.15 }, fija(t0 - 273.15), rad.copy(tInf = tInf - 273.15), tFinal = 2000.0, kelvin = false)
        assertEquals(tl - 273.15, exito(CalorFisico.resolver(pc, 20, 400, crankNicolson = false)).valor.final.last(), 1e-8)
        // convección + radiación: el flujo que sale es la suma de los dos
        val ambas = FronteraTermica(TipoFronteraTermica.CONVECCION_RADIACION, h = 5.0, tInf = tInf, emisividad = eps)
        val s = exito(CalorFisico.resolver(p.copy(derecha = ambas), 20, 400, crankNicolson = false)).valor
        val t = s.final.last()
        assertEquals(k * (t0 - t) / l, 5.0 * (t - tInf) + eps * sigma * (t * t * t * t - tInf * tInf * tInf * tInf), 1e-6)
    }

    @Test
    fun `modo senoidal - decae como exp de menos alfa pi cuadrado t entre L cuadrado, con L y t escalados`() {
        CasosDeEscala.paraCadaEscala { s ->
            val l = 1.0 * s
            val k = 2.0
            val rho = 1.0
            val c = 1.0
            val alfa = k / (rho * c)
            val tf = l * l / (alfa * PI * PI)
            val p = ProblemaCalorFisico(l, k, rho, c, { sin(PI * it / l) }, fija(0.0), fija(0.0), tFinal = tf)
            val sol = exito(CalorFisico.resolver(p, 200, 400)).valor
            assertEquals(exp(-1.0), sol.final[100], 2e-5)
            assertNotNull(sol.errorEstimadoAbs)
        }
    }

    @Test
    fun `flujo impuesto - la energia sube a ritmo q por t`() {
        val q = 1000.0
        val p = ProblemaCalorFisico(0.1, 10.0, 1000.0, 500.0, { 20.0 }, FronteraTermica(TipoFronteraTermica.FLUJO, valor = q), aislada, tFinal = 100.0)
        val s = exito(CalorFisico.resolver(p, 50, 200)).valor
        for (j in s.tiempos.indices) assertEquals(q * s.tiempos[j], s.energia[j], 1e-9 * q * 100)
        assertEquals(q, s.flujoIzquierda.last(), 1e-9)
    }

    @Test
    fun `errores tipados`() {
        val ok = ProblemaCalorFisico(1.0, 1.0, 1.0, 1.0, { 0.0 }, aislada, aislada, tFinal = 1.0)
        assertIs<ErrorNumerico.ParametroInvalido>(error(CalorFisico.resolver(ok.copy(k = 0.0), 10, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(CalorFisico.resolver(ok.copy(rho = -1.0), 10, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(CalorFisico.resolver(ok.copy(c = 0.0), 10, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(CalorFisico.resolver(ok.copy(l = 0.0), 10, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(CalorFisico.resolver(ok.copy(tFinal = 0.0), 10, 10)))
        val rad = FronteraTermica(TipoFronteraTermica.RADIACION, tInf = 20.0, emisividad = 1.2)
        assertTrue("emisividad" in error(CalorFisico.resolver(ok.copy(derecha = rad), 10, 10)).mensaje)
        val frio = FronteraTermica(TipoFronteraTermica.RADIACION, tInf = -300.0, emisividad = 0.5)
        assertTrue("cero absoluto" in error(CalorFisico.resolver(ok.copy(derecha = frio), 10, 10)).mensaje)
        assertTrue("cero absoluto" in error(CalorFisico.resolver(ok.copy(inicial = { -10.0 }, kelvin = true, derecha = rad.copy(emisividad = 0.5, tInf = 300.0)), 10, 10)).mensaje)
        assertIs<ErrorNumerico.ParametroInvalido>(error(CalorFisico.resolver(ok.copy(derecha = FronteraTermica(TipoFronteraTermica.CONVECCION, h = -1.0)), 10, 10)))
        assertIs<ErrorNumerico.ParametroInvalido>(error(CalorFisico.resolver(ok, 1, 10)))
        assertIs<ErrorNumerico.FuncionNoDefinida>(error(CalorFisico.resolver(ok.copy(inicial = { Double.NaN }), 10, 10)))
    }

    @Test
    fun `los materiales de ejemplo tienen difusividades conocidas`() {
        val cobre = CalorFisico.MATERIALES.first { it.nombre == "cobre" }
        assertEquals(1.16e-4, cobre.k / (cobre.rho * cobre.c), 0.02e-4)
        assertTrue(CalorFisico.MATERIALES.size >= 5)
        assertTrue(CalorFisico.MATERIALES.all { it.k > 0 && it.rho > 0 && it.c > 0 })
        assertEquals(5.670374419e-8, CalorFisico.SIGMA, 0.0)
        // la escala del balance: al menos máx(|ΔE|, |Q|) y la energía térmica Σ ρc·w·|T| (aquí ρc·L·20 = 1e6)
        val s = exito(CalorFisico.resolver(ProblemaCalorFisico(0.1, 10.0, 1000.0, 500.0, { 20.0 }, FronteraTermica(TipoFronteraTermica.FLUJO, valor = 10.0), aislada, tFinal = 10.0), 10, 10)).valor
        assertTrue(s.escalaEnergia >= max(s.energia.maxOf { abs(it) }, s.calorEntrado.maxOf { abs(it) }))
        assertTrue(s.escalaEnergia >= 1e6)
    }
}

class GraficosCalorTest {
    @Test
    fun `las escenas del calor fisico`() {
        val p = ProblemaCalorFisico(0.1, 10.0, 1000.0, 500.0, { 20.0 }, FronteraTermica(TipoFronteraTermica.FLUJO, valor = 1000.0), FronteraTermica(TipoFronteraTermica.AISLADO), tFinal = 100.0)
        val s = (CalorFisico.resolver(p, 20, 50) as Resultado.Exito).valor
        val v = es.rafael.calcnumerica.core.plot.GraficosCalor.ventana(s)
        assertTrue(v.first < 20 && v.second > s.final.max())
        assertEquals(1, es.rafael.calcnumerica.core.plot.GraficosCalor.perfil(s, 0, v).primitivas.size)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosCalor.perfil(s, 5, v).primitivas.size)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosCalor.energia(s)!!.primitivas.size)
        assertEquals(3, es.rafael.calcnumerica.core.plot.GraficosCalor.flujos(s)!!.primitivas.size)
        assertEquals(2, es.rafael.calcnumerica.core.plot.GraficosCalor.flujoFinal(s).primitivas.size)
    }
}
