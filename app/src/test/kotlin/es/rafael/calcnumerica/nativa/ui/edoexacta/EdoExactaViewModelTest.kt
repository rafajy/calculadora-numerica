package es.rafael.calcnumerica.nativa.ui.edoexacta

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 27C: «EDO exactas» con los ejemplos, guardar la solución como función y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class EdoExactaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun EdoExactaViewModel.resolver(bloque: EntradaEdoExacta.() -> EntradaEdoExacta = { this }): SalidaEdoExacta {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaEdoExacta.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val vm = EdoExactaViewModel(SesionCalculo())
        for (ej in EjemploEdoExacta.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaEdoExacta.Terminada>(vm.resolver(), ej.name)
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "${ej.name}: ${t.resultado}")
            assertTrue(r.comprobacion!!.superada, ej.name)
            assertNotNull(t.grafica, ej.name)
        }
    }

    @Test
    fun `guardar la solucion como funcion`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = EdoExactaViewModel(sesion)
        vm.ejemplo(EjemploEdoExacta.AMORTIGUADO)
        vm.resolver()
        var error: Any? = "sin llamar"
        vm.guardarComoFuncion("u") { error = it }
        withTimeout(10_000) { while (error == "sin llamar") delay(10) }
        assertEquals(null, error)
        val v = (sesion.interprete.ejecutar("u(1)") as Resultado.Exito).valor as Valor.Escalar
        assertEquals(exp(-1.0) * sin(2.0), v.valor, 1e-14)
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = EdoExactaViewModel(SesionCalculo())
        assertEquals(CampoEdoExacta.ECUACION, assertIs<SalidaEdoExacta.ErrorEntrada>(vm.resolver { copy(ecuacion = "") }).campo)
        assertEquals(CampoEdoExacta.INCOGNITA, assertIs<SalidaEdoExacta.ErrorEntrada>(vm.resolver { copy(ecuacion = "y' = y", incognita = "t") }).campo)
        assertEquals(CampoEdoExacta.VALORES, assertIs<SalidaEdoExacta.ErrorEntrada>(vm.resolver { copy(incognita = "y", t0 = "0", valores = "") }).campo)
        assertEquals(CampoEdoExacta.T0, assertIs<SalidaEdoExacta.ErrorEntrada>(vm.resolver { copy(t0 = "", valores = "1") }).campo)
        // no lineal: fallo del motor, no de la entrada
        assertIs<Resultado.Fallo>(assertIs<SalidaEdoExacta.Terminada>(vm.resolver { copy(ecuacion = "y' = y^2", t0 = "", valores = "") }).resultado)
    }
}
