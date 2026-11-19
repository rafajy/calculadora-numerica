package es.rafael.calcnumerica.nativa.ui.componentes

import es.rafael.calcnumerica.core.common.AreaAsistente
import es.rafael.calcnumerica.core.common.Asistente
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.core.common.PreguntaAsistente
import es.rafael.calcnumerica.core.common.Respuesta
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.edo.EdoViewModel
import es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo
import es.rafael.calcnumerica.nativa.ui.integrales.EntradaInteg
import es.rafael.calcnumerica.nativa.ui.integrales.IntegralesViewModel
import es.rafael.calcnumerica.nativa.ui.optimizacion.OptimizacionViewModel
import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import es.rafael.calcnumerica.nativa.ui.raices.RaicesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Fase 21L: cada uno de los cuatro módulos da al asistente su problema escrito, y el sondeo y la recomendación son los del plan. */
@OptIn(ExperimentalCoroutinesApi::class)
class AsistenteModulosTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    private fun recomendado(p: ProblemaAsistente, nivel: Nivel): MetodoId {
        val s = checkNotNull(p.sondear) { p.sinSondeo ?: "sin sondeo" }(ctx)
        return Asistente.recomendar(p.area, p.delFormulario.associate { it.pregunta to it.respuesta } + s.respuestas(), nivel).metodo
    }

    @Test
    fun `raices - el intervalo da el cambio de signo y la derivada escrita cuenta`() {
        val vm = RaicesViewModel(SesionCalculo())
        vm.cambiar(EntradaRaices(funcion = "x^3 - 2x - 5", a = "2", b = "3"))
        assertEquals(MetodoId.BRENT, recomendado(vm.problemaAsistente(), Nivel.SIMPLE))
        vm.cambiar(EntradaRaices(funcion = "x^2", a = "-1", b = "2", derivada = "2x"))
        val p = vm.problemaAsistente()
        assertEquals(Respuesta.SI, p.delFormulario.single { it.pregunta == PreguntaAsistente.RZ_DERIVADA }.respuesta)
        assertEquals(MetodoId.NEWTON, recomendado(p, Nivel.SIMPLE))
        // sin función: sin sondeo, con su motivo
        vm.cambiar(EntradaRaices())
        assertNull(vm.problemaAsistente().sondear)
        assertNotNull(vm.problemaAsistente().sinSondeo)
    }

    @Test
    fun `integrales - 1 entre raiz de x con tanh-sinh en Avanzado, y un limite infinito`() {
        val vm = IntegralesViewModel(SesionCalculo())
        vm.cambiar(EntradaInteg(funcion = "1/sqrt(x)", a = "0", b = "1"))
        assertEquals(MetodoId.INTEG_TANH_SINH, recomendado(vm.problemaAsistente(), Nivel.AVANZADO))
        vm.cambiar(EntradaInteg(funcion = "exp(-x)", a = "0", b = "inf"))
        assertEquals(MetodoId.INTEG_INFINITOS, recomendado(vm.problemaAsistente(), Nivel.SIMPLE))
    }

    @Test
    fun `EDO - la rigida del ejemplo pide un implicito, y la de crecimiento RK45`() {
        val vm = EdoViewModel(SesionCalculo())
        vm.cambiar(EntradaEdo(ecuaciones = "y' = -1000*y + 3000 - 2000*exp(-t)", iniciales = "0", t0 = "0", t1 = "1"))
        assertEquals(MetodoId.EDO_BDF2_ADAPTATIVO, recomendado(vm.problemaAsistente(), Nivel.INTERMEDIO))
        vm.cambiar(EntradaEdo(ecuaciones = "y' = y", iniciales = "1", t0 = "0", t1 = "1"))
        assertEquals(MetodoId.EDO_RK45, recomendado(vm.problemaAsistente(), Nivel.INTERMEDIO))
        assertEquals(AreaAsistente.EDO, vm.problemaAsistente().area)
    }

    @Test
    fun `optimizacion - Rosenbrock (el formulario por omision) pide BFGS`() {
        val vm = OptimizacionViewModel(SesionCalculo())
        assertEquals(MetodoId.OPT_BFGS, recomendado(vm.problemaAsistente(), Nivel.INTERMEDIO))
        vm.cambiar(vm.estado.value.entrada.copy(restricciones = "x + y = 1"))
        assertEquals(MetodoId.OPT_SQP, recomendado(vm.problemaAsistente(), Nivel.AVANZADO))
    }
}
