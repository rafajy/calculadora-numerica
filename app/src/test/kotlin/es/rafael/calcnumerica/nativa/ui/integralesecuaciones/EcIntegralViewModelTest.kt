package es.rafael.calcnumerica.nativa.ui.integralesecuaciones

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
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 27D: «Ecuaciones integrales» con los ejemplos, u(x) guardada como función y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class EcIntegralViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun EcIntegralViewModel.resolver(bloque: EntradaEcIntegral.() -> EntradaEcIntegral = { this }): SalidaEcIntegral {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaEcIntegral.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val vm = EcIntegralViewModel(SesionCalculo())
        for (ej in EjemploEcIntegral.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaEcIntegral.Terminada>(vm.resolver(), ej.name)
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "${ej.name}: ${t.resultado}")
            assertTrue(r.comprobacion!!.superada, ej.name)
            if (ej.entrada.operacion != OperacionEcIntegral.VALORES) assertNotNull(t.grafica, ej.name)
        }
    }

    @Test
    fun `u guardada como funcion de la calculadora`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = EcIntegralViewModel(sesion)
        vm.ejemplo(EjemploEcIntegral.EXPONENCIAL)
        val t = assertIs<SalidaEcIntegral.Terminada>(vm.resolver())
        val u = (t.resultado as Resultado.Exito).valor.salidas().first { it.valor is Valor.FuncionTabulada }.valor
        var error: Any? = "sin llamar"
        vm.guardarComoVariable("u", u) { error = it }
        withTimeout(10_000) { while (error == "sin llamar") delay(10) }
        assertEquals(null, error)
        val v = (sesion.interprete.ejecutar("u(0.5)") as Resultado.Exito).valor as Valor.Escalar
        assertEquals(exp(0.5), v.valor, 1e-9)
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = EcIntegralViewModel(SesionCalculo())
        assertEquals(CampoEcIntegral.F, assertIs<SalidaEcIntegral.ErrorEntrada>(vm.resolver { copy(f = "") }).campo)
        assertEquals(CampoEcIntegral.NUCLEO, assertIs<SalidaEcIntegral.ErrorEntrada>(vm.resolver { copy(f = "x", nucleo = " ") }).campo)
        assertEquals(CampoEcIntegral.B, assertIs<SalidaEcIntegral.ErrorEntrada>(vm.resolver { copy(nucleo = "x*t", b = "-1") }).campo)
        assertEquals(CampoEcIntegral.CUANTOS, assertIs<SalidaEcIntegral.ErrorEntrada>(vm.resolver { copy(operacion = OperacionEcIntegral.VALORES, b = "1", cuantos = "0") }).campo)
        // λ = 3, valor característico de x·t: fallo del motor
        assertIs<Resultado.Fallo>(assertIs<SalidaEcIntegral.Terminada>(vm.resolver { copy(operacion = OperacionEcIntegral.FREDHOLM, lambda = "3") }).resultado)
    }
}
