package es.rafael.calcnumerica.nativa.ui.retardos

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.ode.EsquemaEde
import es.rafael.calcnumerica.core.ode.OrdenesEde
import es.rafael.calcnumerica.core.ode.SimulacionEde
import es.rafael.calcnumerica.core.ode.SolucionRetardo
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
import kotlin.math.exp
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** Fase 25F: «Retardos y EDE» con los ejemplos del plan y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class RetardosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun RetardosViewModel.resolver(bloque: EntradaRetardo.() -> EntradaRetardo = { this }): SalidaRetardo {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaRetardo.Nada }.salida }
    }

    @Test
    fun `los ejemplos del plan`() = runBlocking<Unit> {
        val vm = RetardosViewModel(SesionCalculo())
        for (ej in EjemploRetardo.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaRetardo.Terminada>(vm.resolver(), ej.name)
            val v: ConSalidas = assertIs<Resultado.Exito<ConSalidas>>(t.resultado, "${ej.name}: ${t.resultado}").valor
            assertNotNull(t.dibujos, ej.name)
            when (ej) {
                EjemploRetardo.DECAIMIENTO -> assertEquals(-1.0 / 6, (v as SolucionRetardo).valor(3.0)[0], 1e-9)
                EjemploRetardo.ORNSTEIN -> { v as SimulacionEde; val f = v.finales.map { it[0] }; val m = f.average(); assertEquals(0.5, f.sumOf { (it - m) * (it - m) } / (f.size - 1), 0.06) }
                EjemploRetardo.BROWNIANO -> assertEquals(exp(0.5), (v as SimulacionEde).media.last()[0], 0.03)
                EjemploRetardo.ORDENES -> { v as OrdenesEde; assertEquals(0.5, v.ordenFuerte[EsquemaEde.EULER_MARUYAMA]!!, 0.2); assertEquals(1.0, v.ordenFuerte[EsquemaEde.MILSTEIN]!!, 0.2) }
                EjemploRetardo.MACKEY_GLASS, EjemploRetardo.HUTCHINSON -> Unit
            }
        }
    }

    @Test
    fun `dos estados con retardo y errores de entrada`() = runBlocking<Unit> {
        val vm = RetardosViewModel(SesionCalculo())
        // x′ = y, y′ = −x(t − 0,5): con historia (0; 1) en [0; 0,5] x′ = y, y′ = 0 → x = t
        val t = assertIs<SalidaRetardo.Terminada>(vm.resolver { copy(estados = "x; y", deriva = "y; -x_1", historia = "0; 1", retardos = "0.5", t1 = "1") })
        assertEquals(0.4, ((t.resultado as Resultado.Exito).valor as SolucionRetardo).valor(0.4)[0], 1e-10)
        assertEquals(CampoRetardo.ESTADOS, assertIs<SalidaRetardo.ErrorEntrada>(vm.resolver { copy(estados = "x_1") }).campo)
        assertEquals(CampoRetardo.DERIVA, assertIs<SalidaRetardo.ErrorEntrada>(vm.resolver { copy(estados = "x; y", deriva = "y") }).campo)
        assertEquals(CampoRetardo.RETARDOS, assertIs<SalidaRetardo.ErrorEntrada>(vm.resolver { copy(deriva = "y; -x_1", retardos = "-1") }).campo)
        assertEquals(CampoRetardo.T1, assertIs<SalidaRetardo.ErrorEntrada>(vm.resolver { copy(retardos = "1", t1 = "-2") }).campo)
    }
}
