package es.rafael.calcnumerica.nativa.ui.caos

import es.rafael.calcnumerica.core.chaos.CuencasNewton
import es.rafael.calcnumerica.core.chaos.EspectroLyapunov
import es.rafael.calcnumerica.core.chaos.ImagenFractal
import es.rafael.calcnumerica.core.chaos.OrbitaHenon
import es.rafael.calcnumerica.core.chaos.SeccionPoincare
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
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
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 25G: «Caos y fractales» con los ejemplos y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class CaosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun CaosViewModel.resolver(bloque: EntradaCaos.() -> EntradaCaos = { this }): SalidaCaos {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaCaos.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val vm = CaosViewModel(SesionCalculo())
        for (ej in EjemploCaos.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaCaos.Terminada>(vm.resolver(), ej.name)
            val v: ConSalidas = assertIs<Resultado.Exito<ConSalidas>>(t.resultado, "${ej.name}: ${t.resultado}").valor
            assertNotNull(t.dibujos, ej.name)
            when (ej) {
                EjemploCaos.LORENZ -> { v as EspectroLyapunov; assertEquals(0.906, v.exponentes[0], 0.08); assertEquals(-41.0 / 3, v.exponentes.sum(), 1e-3); assertNotNull(t.dibujos.secundario) }
                EjemploCaos.ROSSLER -> assertTrue((v as EspectroLyapunov).caotico)
                EjemploCaos.SECCION -> assertTrue((v as SeccionPoincare).puntos.size > 20)
                EjemploCaos.HENON -> assertEquals(0.419, (v as OrbitaHenon).exponentes[0], 0.01)
                EjemploCaos.MANDELBROT, EjemploCaos.JULIA -> assertTrue((v as ImagenFractal).fraccionDentro in 0.01..0.5)
                EjemploCaos.NEWTON -> assertEquals(3, (v as CuencasNewton).raices.size)
            }
        }
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = CaosViewModel(SesionCalculo())
        assertEquals(CampoCaos.ECUACIONES, assertIs<SalidaCaos.ErrorEntrada>(vm.resolver { copy(ecuaciones = "y; x") }).campo)
        assertEquals(CampoCaos.INICIAL, assertIs<SalidaCaos.ErrorEntrada>(vm.resolver { copy(ecuaciones = EntradaCaos().ecuaciones, inicial = "1; 2") }).campo)
        assertEquals(CampoCaos.PLANO, assertIs<SalidaCaos.ErrorEntrada>(vm.resolver { copy(operacion = OperacionCaos.POINCARE, inicial = "1; 1; 1", plano = "w") }).campo)
        assertEquals(CampoCaos.VENTANA, assertIs<SalidaCaos.ErrorEntrada>(vm.resolver { copy(operacion = OperacionCaos.MANDELBROT, x1 = "-3") }).campo)
        assertEquals(CampoCaos.C, assertIs<SalidaCaos.ErrorEntrada>(vm.resolver { copy(operacion = OperacionCaos.JULIA, x1 = "1", c = "abc") }).campo)
        assertEquals(CampoCaos.POLINOMIO, assertIs<SalidaCaos.ErrorEntrada>(vm.resolver { copy(operacion = OperacionCaos.NEWTON, polinomio = "1") }).campo)
    }
}
