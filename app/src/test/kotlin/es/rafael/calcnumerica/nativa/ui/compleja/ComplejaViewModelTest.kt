package es.rafael.calcnumerica.nativa.ui.compleja

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.complex.CerosYPolos
import es.rafael.calcnumerica.core.complex.IntegralCompleja
import es.rafael.calcnumerica.core.complex.ResiduoComplejo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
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
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 25C: el módulo «Variable compleja» con los ejemplos del plan y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComplejaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun ComplejaViewModel.resolver(bloque: EntradaCompleja.() -> EntradaCompleja = { this }): SalidaCompleja {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaCompleja.Nada }.salida }
    }

    private fun valor(s: SalidaCompleja): ConSalidas {
        val t = assertIs<SalidaCompleja.Terminada>(s, s.toString())
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `los ejemplos del plan`() = runBlocking<Unit> {
        val vm = ComplejaViewModel(SesionCalculo())
        for (ej in EjemploCompleja.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            val v = valor(s)
            assertNotNull(assertIs<SalidaCompleja.Terminada>(s).dibujos, ej.name)
            (assertIs<SalidaCompleja.Terminada>(s).resultado as Resultado.Exito).comprobacion?.let { assertTrue(it.superada, "${ej.name}: $it") }
            when (ej) {
                EjemploCompleja.RESIDUO_I -> { v as ResiduoComplejo; assertEquals(-0.5, v.im, 1e-12); assertEquals(1, v.orden) }
                EjemploCompleja.CONTORNO_CERO -> { v as IntegralCompleja; assertEquals(0.0, v.re, 1e-12); assertEquals(0.0, v.im, 1e-12) }
                EjemploCompleja.CONTORNO_POLO -> assertEquals(PI, (v as IntegralCompleja).re, 1e-11)
                EjemploCompleja.ROUCHE -> assertEquals(1, (v as CerosYPolos).balance)
                EjemploCompleja.CEROS_POLOS -> { v as CerosYPolos; assertEquals(2, v.ceros); assertEquals(2, v.polos) }
                EjemploCompleja.INTEGRAL_REAL -> assertEquals(PI / sqrt(2.0), (v as IntegralCompleja).re, 1e-11)
            }
        }
    }

    @Test
    fun `rectangulo y curva parametrica alrededor de i`() = runBlocking<Unit> {
        val vm = ComplejaViewModel(SesionCalculo())
        assertEquals(PI, (valor(vm.resolver { copy(tipo = TipoContorno.RECTANGULO) }) as IntegralCompleja).re, 1e-10)
        assertEquals(PI, (valor(vm.resolver { copy(tipo = TipoContorno.PARAMETRICO) }) as IntegralCompleja).re, 1e-10)
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = ComplejaViewModel(SesionCalculo())
        assertEquals(CampoCompleja.FUNCION, assertIs<SalidaCompleja.ErrorEntrada>(vm.resolver { copy(funcion = "") }).campo)
        assertEquals(CampoCompleja.FUNCION, assertIs<SalidaCompleja.ErrorEntrada>(vm.resolver { copy(funcion = "1/(w + 1)") }).campo)
        val r = assertIs<SalidaCompleja.ErrorEntrada>(vm.resolver { copy(funcion = "z", radio = "-1") })
        assertEquals(CampoCompleja.RADIO, r.campo)
        assertEquals(CampoCompleja.CENTRO, assertIs<SalidaCompleja.ErrorEntrada>(vm.resolver { copy(radio = "1", centro = "abc") }).campo)
        assertEquals(Motivo.Falta, assertIs<SalidaCompleja.ErrorEntrada>(vm.resolver { copy(centro = "i", vx1 = "") }).motivo)
        // un polo sobre el contorno: fallo tipado
        val s = vm.resolver { copy(funcion = "1/(z^2 + 1)", vx1 = "2", centro = "0", radio = "1") }
        assertIs<Resultado.Fallo>(assertIs<SalidaCompleja.Terminada>(s).resultado)
    }
}
