package es.rafael.calcnumerica.nativa.ui.edp

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.pde.EsquemaCalor
import es.rafael.calcnumerica.core.pde.SolucionEvolucion
import es.rafael.calcnumerica.core.pde.SolucionPoisson
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo EDP (fase 17G). */
@OptIn(ExperimentalCoroutinesApi::class)
class EdpViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun fallo(e: EntradaEdp) = InterpreteEdp.planear(e, Contexto()).second!!

    @Test
    fun `cada campo con error se senala y lo que no se usa no se lee`() {
        assertEquals(CampoEdp.COEFICIENTE, fallo(EntradaEdp(coeficiente = "-1")).campo)
        assertEquals(CampoEdp.B, fallo(EntradaEdp(a = "1", b = "0")).campo)
        assertEquals(CampoEdp.INICIAL, fallo(EntradaEdp(inicial = "sin(")).campo)
        assertEquals(CampoEdp.FUENTE, fallo(EntradaEdp(fuente = "y")).campo) // la fuente es f(x, t)
        assertEquals(CampoEdp.VALOR_IZQ, fallo(EntradaEdp(valorIzq = "x")).campo) // en 1D, las condiciones son funciones de t
        assertEquals(CampoEdp.NX, fallo(EntradaEdp(nx = "1")).campo)
        assertEquals(CampoEdp.NT, fallo(EntradaEdp(nt = "2.5")).campo)
        assertEquals(CampoEdp.D, fallo(EntradaEdp(tipo = TipoEdp.POISSON, c = "1", d = "0")).campo)
        assertEquals(CampoEdp.VALOR_ARRIBA, fallo(EntradaEdp(tipo = TipoEdp.POISSON, valorArriba = "y")).campo) // arriba es función de x
        // Poisson no lee t, nt ni la condición inicial; el calor no lee la velocidad
        assertNull(InterpreteEdp.planear(EntradaEdp(tipo = TipoEdp.POISSON, t = "basura", nt = "", inicial = "("), Contexto()).second)
        assertNull(InterpreteEdp.planear(EntradaEdp(velocidad = "("), Contexto()).second)
    }

    private suspend fun calcular(vm: EdpViewModel): SalidaEdp.Terminada {
        vm.calcular()
        return assertIs(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaEdp.Nada }.salida })
    }

    @Test
    fun `los ejemplos de los tres problemas se calculan`() = runBlocking {
        val vm = EdpViewModel(SesionCalculo())
        for (tipo in TipoEdp.entries) {
            vm.cambiar(EntradaEdp(tipo = tipo))
            vm.ejemplo()
            val t = calcular(vm)
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "$tipo: ${t.resultado}")
            when (tipo) {
                TipoEdp.CALOR -> {
                    val s = r.valor as SolucionEvolucion
                    val mitad = s.x.size / 2
                    assertEquals(sin(PI * s.x[mitad]) * exp(-PI * PI * s.tFinal), s.final[mitad], 1e-3)
                }
                TipoEdp.ONDA -> assertTrue((r.valor as SolucionEvolucion).perfiles.size > 2)
                TipoEdp.POISSON -> assertTrue((r.valor as SolucionPoisson).u.isNotEmpty())
            }
        }
    }

    @Test
    fun `el esquema del calor se elige y la fuente usa x y t`() = runBlocking {
        val vm = EdpViewModel(SesionCalculo())
        vm.cambiar(
            EntradaEdp(
                esquema = EsquemaCalor.IMPLICITO, inicial = "1", fuente = "x^2 - 2*t", t = "0.5", nx = "10", nt = "50",
                tipoIzq = TipoFrontera.DIRICHLET, valorIzq = "1", tipoDer = TipoFrontera.NEUMANN, valorDer = "2*t",
            ),
        )
        val t = calcular(vm)
        val s = (t.resultado as Resultado.Exito).valor as SolucionEvolucion
        for (i in s.x.indices) assertTrue(abs(s.final[i] - (s.x[i] * s.x[i] * 0.5 + 1)) < 1e-12)
        assertEquals(es.rafael.calcnumerica.core.common.MetodoId.EDP_CALOR_IMPLICITO, t.resultado.metodo)
    }
}
