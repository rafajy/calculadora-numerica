package es.rafael.calcnumerica.nativa.ui.combinatoria

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.opt.Asignacion
import es.rafael.calcnumerica.core.opt.PlanTransporte
import es.rafael.calcnumerica.core.opt.ResultadoGlobal
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.optimizacion.EjemploOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.OptimizacionViewModel
import es.rafael.calcnumerica.nativa.ui.optimizacion.SalidaOptimizacion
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

/** Fase 27F: «Asignación y transporte» con sus ejemplos y errores, y los métodos globales dentro de Optimización. */
@OptIn(ExperimentalCoroutinesApi::class)
class CombinatoriaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun CombinatoriaViewModel.resolver(bloque: EntradaCombinatoria.() -> EntradaCombinatoria = { this }): SalidaCombinatoria {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaCombinatoria.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val vm = CombinatoriaViewModel(SesionCalculo())
        for (ej in EjemploCombinatoria.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaCombinatoria.Terminada>(vm.resolver(), ej.name)
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "${ej.name}: ${t.resultado}")
            assertTrue(r.comprobacion!!.superada, ej.name)
            when (ej) {
                EjemploCombinatoria.HUNGARO -> assertEquals(140.0, (r.valor as Asignacion).coste)
                EjemploCombinatoria.TRANSPORTE -> assertEquals(1020.0, (r.valor as PlanTransporte).coste, 1e-9)
                else -> {}
            }
        }
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = CombinatoriaViewModel(SesionCalculo())
        assertEquals(CampoCombinatoria.MATRIZ, assertIs<SalidaCombinatoria.ErrorEntrada>(vm.resolver { copy(matriz = "") }).campo)
        assertEquals(CampoCombinatoria.MATRIZ, assertIs<SalidaCombinatoria.ErrorEntrada>(vm.resolver { copy(matriz = "1 2\n3") }).campo)
        vm.ejemplo(EjemploCombinatoria.TRANSPORTE)
        assertEquals(CampoCombinatoria.VECTOR2, assertIs<SalidaCombinatoria.ErrorEntrada>(vm.resolver { copy(vector2 = "1, 2") }).campo)
        vm.ejemplo(EjemploCombinatoria.QP)
        assertEquals(CampoCombinatoria.DESIGUALDADES, assertIs<SalidaCombinatoria.ErrorEntrada>(vm.resolver { copy(desigualdades = "1 1") }).campo)
        assertEquals(CampoCombinatoria.MATRIZ, assertIs<SalidaCombinatoria.ErrorEntrada>(vm.resolver { copy(matriz = "1 2 3\n4 5 6") }).campo)
        // demanda mayor que la oferta: fallo del motor
        vm.ejemplo(EjemploCombinatoria.TRANSPORTE)
        assertIs<Resultado.Fallo>(assertIs<SalidaCombinatoria.Terminada>(vm.resolver { copy(vector1 = "1, 1, 1") }).resultado)
    }

    @Test
    fun `rastrigin con evolucion diferencial en Optimizacion`() = runBlocking<Unit> {
        val vm = OptimizacionViewModel(SesionCalculo())
        vm.cambiar(EjemploOptimizacion.RASTRIGIN.entrada)
        vm.calcular()
        val t = assertIs<SalidaOptimizacion.Terminada>(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida is SalidaOptimizacion.Terminada }.salida })
        val r = assertIs<Resultado.Exito<*>>(t.resultado, "${t.resultado}")
        val g = r.valor as ResultadoGlobal
        assertTrue(g.f < 1e-10, "${g.f}")
        assertTrue(r.avisos.any { "no se garantiza" in it.mensaje })
        assertNotNull(t.escena)
    }
}
