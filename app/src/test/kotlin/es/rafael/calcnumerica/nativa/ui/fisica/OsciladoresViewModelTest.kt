package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.ModosNormales
import es.rafael.calcnumerica.core.physics.RespuestaFrecuencia
import es.rafael.calcnumerica.core.physics.RespuestaOsciladores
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
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fase 23E: el módulo «Osciladores acoplados» con sus tres operaciones, la entrada por matrices y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class OsciladoresViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun OsciladoresViewModel.resolver(bloque: EntradaOsciladores.() -> EntradaOsciladores = { this }): SalidaOsc {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaOsc.Nada }.salida }
    }

    private fun valor(s: SalidaOsc): ConSalidas {
        val t = assertIs<SalidaOsc.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `por omision las dos masas del fichero y por matrices lo mismo`() = runBlocking<Unit> {
        val vm = OsciladoresViewModel(SesionCalculo())
        val s = vm.resolver()
        val m = valor(s) as ModosNormales
        assertEquals(1.0, m.omegas[0], 1e-14)
        assertEquals(sqrt(3.0), m.omegas[1], 1e-14)
        assertNotNull(assertIs<SalidaOsc.Terminada>(s).presentacion?.escena)
        val pm = valor(vm.resolver { copy(tipo = TipoSistemaOsc.MATRICES) }) as ModosNormales
        assertEquals(sqrt(3.0), pm.omegas[1], 1e-14)
    }

    @Test
    fun `todos los ejemplos se calculan con su operacion`() = runBlocking<Unit> {
        val vm = OsciladoresViewModel(SesionCalculo())
        for (ej in EjemploOsc.entries) {
            vm.ejemplo(ej)
            val v = valor(vm.resolver())
            when (ej.entrada.operacion) {
                MetodoId.FIS_RESPUESTA_OSCILADORES -> assertIs<RespuestaOsciladores>(v, ej.name)
                MetodoId.FIS_RESPUESTA_FRECUENCIA -> assertTrue((v as RespuestaFrecuencia).picos.size == 2, ej.name)
                else -> assertIs<ModosNormales>(v, ej.name)
            }
        }
        // pulsaciones: sin amortiguamiento, Verlet y energía casi constante
        vm.ejemplo(EjemploOsc.PULSACIONES)
        val r = valor(vm.resolver()) as RespuestaOsciladores
        assertEquals(MetodoId.EDO_VERLET, r.integrador)
        assertTrue(r.energia.maxOf { Math.abs(it - r.energia[0]) } < 1e-3 * r.energia[0])
    }

    @Test
    fun `los errores de entrada senalan su campo`() = runBlocking<Unit> {
        val vm = OsciladoresViewModel(SesionCalculo())
        assertEquals(CampoOsc.RESORTES, assertIs<SalidaOsc.ErrorEntrada>(vm.resolver { copy(resortes = "1, 1") }).campo)
        assertEquals(CampoOsc.MASAS, assertIs<SalidaOsc.ErrorEntrada>(vm.resolver { copy(resortes = "1, 1, 1", masas = "1, -1") }).campo)
        assertEquals(CampoOsc.Q0, assertIs<SalidaOsc.ErrorEntrada>(vm.resolver { copy(masas = "1, 1", operacion = MetodoId.FIS_RESPUESTA_OSCILADORES, q0 = "1") }).campo)
        assertEquals(CampoOsc.FUERZAS, assertIs<SalidaOsc.ErrorEntrada>(vm.resolver { copy(q0 = "1, 0", fuerzas = "cos(t)") }).campo)
        assertEquals(CampoOsc.K, assertIs<SalidaOsc.ErrorEntrada>(vm.resolver { copy(fuerzas = "", tipo = TipoSistemaOsc.MATRICES, matrizK = "1, 2, 3") }).campo)
    }
}
