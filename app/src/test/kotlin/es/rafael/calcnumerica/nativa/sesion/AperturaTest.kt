package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.quad.Integral
import es.rafael.calcnumerica.core.signal.Espectro
import es.rafael.calcnumerica.nativa.ui.edo.EdoViewModel
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.edo.SalidaEdo
import es.rafael.calcnumerica.nativa.ui.fourier.FourierViewModel
import es.rafael.calcnumerica.nativa.ui.fourier.FuenteSenal
import es.rafael.calcnumerica.nativa.ui.fourier.SalidaFourier
import es.rafael.calcnumerica.nativa.ui.graficos.GraficosViewModel
import es.rafael.calcnumerica.nativa.ui.graficos.ModoGrafico
import es.rafael.calcnumerica.nativa.ui.integrales.IntegralesViewModel
import es.rafael.calcnumerica.nativa.ui.integrales.SalidaInteg
import es.rafael.calcnumerica.nativa.ui.interpolacion.EntradaInterp
import es.rafael.calcnumerica.nativa.ui.interpolacion.InterpolacionViewModel
import es.rafael.calcnumerica.nativa.ui.interpolacion.SalidaInterp
import es.rafael.calcnumerica.nativa.ui.raices.RaicesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 28G: «Abrir en…». La función interpolada (también el spline, como `piecewise` de sus tramos) llega a Integrales, Raíces y Gráficos con
 * los mismos valores que el interpolante y el intervalo de los datos; la solución de una EDO llega a Fourier como señal uniforme.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AperturaTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun InterpolacionViewModel.resolver(e: EntradaInterp): SalidaInterp.Terminada {
        cambiar(e)
        calcular()
        return assertIs(withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaInterp.Nada }.salida })
    }

    @Test
    fun `el spline va a Integrales como piecewise con los mismos valores`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val ip = InterpolacionViewModel(sesion)
        val s = ip.resolver(EntradaInterp(metodo = MetodoId.INTERP_SPLINE, puntos = "0, 0\n1, 1\n2, 0\n3, 2\n4.5, -1"))
        val p = assertNotNull(s.presentacion)
        val ap = assertNotNull(p.apertura)
        assertTrue(ap.expresion.startsWith("piecewise("), ap.expresion)
        assertEquals("0.0", ap.a)
        assertEquals("4.5", ap.b)
        // el piecewise da lo mismo que la función tabulada del spline (a redondeo)
        val f = (CompiladorReal.compilar(ap.expresion, listOf("x"), sesion.interprete.contexto) as Analizado.Ok).valor
        val tab = assertNotNull(p.funcionSpline)
        for (k in 0..90) {
            val x = 4.5 * k / 90
            assertEquals(tab.evaluar(x)!!, f.evaluar(doubleArrayOf(x)), 1e-13, "x = $x")
        }
        // a Integrales: la función y el intervalo, sin crear ninguna variable
        val antes = sesion.interprete.contexto.exportarDefiniciones().map { it.nombre }.toSet()
        sesion.pedirApertura(DestinoApertura.INTEGRALES, ap)
        val ig = IntegralesViewModel(sesion)
        assertTrue(ig.recibirApertura())
        assertEquals(ap.expresion, ig.estado.value.entrada.funcion)
        assertEquals("4.5", ig.estado.value.entrada.b)
        ig.calcular()
        val r = assertIs<SalidaInteg.Terminada>(withTimeout(60_000) { ig.estado.first { !it.enCurso && it.salida != SalidaInteg.Nada }.salida })
        val integral = (assertIs<Resultado.Exito<*>>(r.resultado).valor as Integral).valor
        // ∫ del spline por sus tramos (Simpson es exacto en cúbicas: tramo a tramo)
        var exacta = 0.0
        val xs = doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.5)
        for (i in 0 until 4) {
            val a = xs[i]
            val b = xs[i + 1]
            exacta += (b - a) / 6 * (tab.evaluar(a)!! + 4 * tab.evaluar((a + b) / 2)!! + tab.evaluar(b)!!)
        }
        assertEquals(exacta, integral, 1e-12)
        assertEquals(antes, sesion.interprete.contexto.exportarDefiniciones().map { it.nombre }.toSet())
        // se recoge una sola vez
        assertNull(sesion.tomarApertura(DestinoApertura.INTEGRALES))
        assertTrue(!ig.recibirApertura())
    }

    @Test
    fun `un polinomio va a Raices y a Graficos con su intervalo`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val ip = InterpolacionViewModel(sesion)
        val ap = assertNotNull(ip.resolver(EntradaInterp(metodo = MetodoId.INTERP_NEWTON, puntos = "-1, -2\n0, 1\n2, 3")).presentacion?.apertura)
        assertTrue("piecewise" !in ap.expresion)
        sesion.pedirApertura(DestinoApertura.RAICES, ap)
        val rz = RaicesViewModel(sesion)
        assertTrue(rz.recibirApertura())
        assertEquals("-1.0", rz.estado.value.entrada.a)
        assertEquals("2.0", rz.estado.value.entrada.b)
        sesion.pedirApertura(DestinoApertura.GRAFICOS, ap)
        val gr = GraficosViewModel(sesion)
        assertTrue(gr.recibirApertura())
        assertEquals(ModoGrafico.CARTESIANAS, gr.estado.value.entrada.modo)
        assertEquals(listOf(ap.expresion), gr.estado.value.entrada.curvas)
        assertEquals("-1.0", gr.estado.value.entrada.xDesde)
    }

    @Test
    fun `la solucion de una EDO va a Fourier y da su frecuencia`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val edo = EdoViewModel(sesion)
        // y″ = −(2π·5)²·y: 5 Hz; RK4 de paso fijo (instantes equiespaciados) y RK45 (remuestreada)
        for ((metodo, paso) in listOf(MetodoId.EDO_RK4 to "0.001", MetodoId.EDO_RK45 to "")) {
            edo.cambiar(EntradaEdo(metodo = metodo, ecuaciones = "y'' = -(2*pi*5)^2*y", iniciales = "1, 0", t0 = "0", t1 = "2", paso = paso.ifEmpty { EntradaEdo().paso }))
            edo.calcular()
            val t = assertIs<SalidaEdo.Terminada>(withTimeout(60_000) { edo.estado.first { !it.enCurso && it.salida != SalidaEdo.Nada }.salida })
            val sol = assertIs<Resultado.Exito<*>>(t.resultado, t.resultado.toString()).valor as SolucionEdo
            val senal = assertNotNull(senalDeSolucion(sol))
            assertTrue(senal.valores.size in 8..4096)
            if (metodo == MetodoId.EDO_RK4) assertEquals(1000.0, senal.fs, 1e-6) // 2000 pasos de 0,001: se remuestrea a 4096 si no caben, aquí caben
            sesion.pedirApertura(DestinoApertura.FOURIER, senal)
            val fo = FourierViewModel(sesion)
            assertTrue(fo.recibirApertura())
            assertEquals(FuenteSenal.DATOS, fo.estado.value.entrada.fuente)
            fo.calcular()
            val sf = withTimeout(60_000) { fo.estado.first { !it.enCurso && it.salida != SalidaFourier.Nada }.salida }
            val f = assertIs<SalidaFourier.Terminada>(sf, (sf as? SalidaFourier.ErrorEntrada)?.let { "${it.campo} ${it.motivo}" })
            val esp = assertIs<Espectro>(assertIs<Resultado.Exito<*>>(f.resultado, f.resultado.toString()).valor)
            assertTrue(abs(esp.frecuenciaDominante - 5.0) < 0.01, "$metodo: ${esp.frecuenciaDominante} Hz")
        }
    }
}
