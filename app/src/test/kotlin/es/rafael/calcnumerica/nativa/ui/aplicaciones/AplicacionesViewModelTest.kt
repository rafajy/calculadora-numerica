package es.rafael.calcnumerica.nativa.ui.aplicaciones

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.TipoRiemann
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.Formularios
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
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
import kotlin.math.PI
import kotlin.math.pow
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** «Aplicaciones de la integral» (fase 21G): el ejemplo del plan de cada operación, la integral planteada, los errores, guardar y el formulario. */
@OptIn(ExperimentalCoroutinesApi::class)
class AplicacionesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun calcular(e: EntradaAplicacion) = InterpreteAplicaciones.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))
    private fun ejemplo(op: OperacionIntegral) = calcular(EntradaAplicacion(operacion = op).ejemplo())

    @Test
    fun `los ejemplos del plan`() {
        val area = assertIs<SalidaAplicacion.Valor>(ejemplo(OperacionIntegral.AREA))
        assertEquals(4.5, area.valor, 1e-12)
        assertEquals("A = ∫[-1; 2] |x^2 − (x + 2)| dx", area.planteamiento)
        val vol = assertIs<SalidaAplicacion.Valor>(ejemplo(OperacionIntegral.VOLUMEN))
        assertEquals(PI / 2, vol.valor, 1e-10)
        assertEquals("V = π ∫[0; 1] (sqrt(x))² dx", vol.planteamiento)
        assertNotNull(vol.solido)
        val lon = assertIs<SalidaAplicacion.Valor>(ejemplo(OperacionIntegral.LONGITUD))
        assertEquals(8.0 / 27 * (10.0.pow(1.5) - 1), lon.valor, 1e-8)
        val k = assertIs<SalidaAplicacion.Curvatura>(ejemplo(OperacionIntegral.CURVATURA))
        assertEquals(0.5, k.c.kappa, 1e-7)
        assertEquals(4, (InterpreteAplicaciones.comoValor(k) as Valor.Vector).aArray().size)
        val c = assertIs<SalidaAplicacion.Centroide>(ejemplo(OperacionIntegral.CENTROIDE))
        assertEquals(4 / (3 * PI), c.c.y, 1e-9)
        val r = assertIs<SalidaAplicacion.Riemann>(ejemplo(OperacionIntegral.RIEMANN))
        assertEquals(Math.E - 1, r.exacta, 1e-14)
        assertTrue(Math.abs(r.suma - r.exacta) < 2e-3)
        assertEquals(listOf(r.suma, r.exacta), (InterpreteAplicaciones.comoValor(r) as Valor.Vector).aArray().toList())
    }

    @Test
    fun `capas, polar, parametrica y una recta sin circulo`() {
        val capas = assertIs<SalidaAplicacion.Valor>(calcular(EntradaAplicacion(operacion = OperacionIntegral.VOLUMEN, f = "x^2", g = "", a = "0", b = "1", c = "0", metodo = MetodoVolumen.CAPAS)))
        assertEquals(PI / 2, capas.valor, 1e-12)
        val cardioide = assertIs<SalidaAplicacion.Valor>(calcular(EntradaAplicacion(operacion = OperacionIntegral.AREA, curva = TipoCurva.POLAR, r = "1 + cos(t)", a = "0", b = "2*pi")))
        assertEquals(1.5 * PI, cardioide.valor, 1e-10)
        val elipse = assertIs<SalidaAplicacion.Valor>(calcular(EntradaAplicacion(operacion = OperacionIntegral.AREA, curva = TipoCurva.PARAMETRICA, xt = "2*cos(t)", yt = "sin(t)", a = "0", b = "2*pi")))
        assertEquals(2 * PI, elipse.valor, 1e-10)
        val recta = assertIs<SalidaAplicacion.Curvatura>(calcular(EntradaAplicacion(operacion = OperacionIntegral.CURVATURA, curva = TipoCurva.CARTESIANA, f = "3x + 1", t0 = "2")))
        assertTrue(recta.c.radio.isInfinite())
        assertIs<Valor.Escalar>(InterpreteAplicaciones.comoValor(recta))
    }

    @Test
    fun `cada campo con error se senala`() {
        val base = EntradaAplicacion()
        assertEquals(Motivo.Falta, assertIs<SalidaAplicacion.ErrorEntrada>(calcular(base.copy(f = " "))).motivo)
        assertEquals(CampoAplicacion.G, assertIs<SalidaAplicacion.ErrorEntrada>(calcular(base.copy(g = "x +"))).campo)
        assertEquals(CampoAplicacion.B, assertIs<SalidaAplicacion.ErrorEntrada>(calcular(base.copy(b = "-2"))).campo)
        assertEquals(CampoAplicacion.A, assertIs<SalidaAplicacion.ErrorEntrada>(calcular(base.copy(a = "q"))).campo)
        val p = base.copy(operacion = OperacionIntegral.LONGITUD, curva = TipoCurva.PARAMETRICA, xt = "cos(x)")
        assertEquals(CampoAplicacion.XT, assertIs<SalidaAplicacion.ErrorEntrada>(calcular(p)).campo) // en una paramétrica la variable es t
        assertEquals(CampoAplicacion.C, assertIs<SalidaAplicacion.ErrorEntrada>(calcular(base.copy(operacion = OperacionIntegral.VOLUMEN, c = ""))).campo)
    }

    @Test
    fun `el deslizador rehace la suma y el formulario guarda todos sus campos`() = runBlocking {
        val vm = AplicacionesViewModel(SesionCalculo())
        vm.cambiar(EntradaAplicacion(operacion = OperacionIntegral.RIEMANN))
        vm.ejemplo()
        vm.calcular()
        val s10 = assertIs<SalidaAplicacion.Riemann>(withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaAplicacion.Riemann }.salida })
        assertEquals(10, s10.n)
        vm.cambiarN(40)
        val s40 = assertIs<SalidaAplicacion.Riemann>(withTimeout(30_000) { vm.estado.first { !it.enCurso && (it.salida as? SalidaAplicacion.Riemann)?.n == 40 }.salida })
        assertTrue(Math.abs(s40.suma - s40.exacta) < Math.abs(s10.suma - s10.exacta) / 10) // orden 2: 16 veces menos
        assertEquals("riemann", vm.nombreSugerido())
        val e = EntradaAplicacion(OperacionIntegral.CURVATURA, TipoCurva.POLAR, "a", "b", "c", "d", "e", "f", "g", MetodoVolumen.CAPAS, "h", "i", 37, TipoRiemann.TRAPECIOS)
        assertEquals(e, Formularios.APLICACIONES_INTEGRAL.restaurar(Formularios.APLICACIONES_INTEGRAL.guardar(e)))
    }
}
