package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.bio.EpidemiaEstocastica
import es.rafael.calcnumerica.core.bio.SimulacionEpidemia
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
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

/** Fase 24F: el módulo «Epidemias»: los ejemplos, el cambio de modelo, μ, la versión estocástica y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class EpidemiasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun EpidemiasViewModel.resolver(bloque: EntradaEpidemia.() -> EntradaEpidemia = { this }): SalidaEpi {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaEpi.Nada }.salida }
    }

    private fun valor(s: SalidaEpi): ConSalidas {
        val t = assertIs<SalidaEpi.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan`() = runBlocking<Unit> {
        val vm = EpidemiasViewModel(SesionCalculo())
        for (ej in EjemploEpi.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaEpi.Terminada>(s).presentacion, ej.name)
        }
    }

    @Test
    fun `SIR por omision, cambio de modelo con mu y la version estocastica`() = runBlocking<Unit> {
        val vm = EpidemiasViewModel(SesionCalculo())
        val s = valor(vm.resolver()) as SimulacionEpidemia
        assertEquals(3.0, s.r0!!, 1e-15)
        assertEquals(1000.0 / 3, s.pico!!.estado[0], 1e-6)
        vm.vital(true)
        assertTrue("mu = 0.02" in vm.estado.value.entrada.parametros)
        vm.modelo(TipoModeloEpi.SEIR)
        assertEquals(TipoModeloEpi.SEIR.iniciales, vm.estado.value.entrada.iniciales)
        assertTrue("mu = 0.02" in vm.estado.value.entrada.parametros)
        val seir = valor(vm.resolver()) as SimulacionEpidemia
        assertEquals(0.5 * 0.2 / ((0.2 + 0.02) * (0.1 + 0.02)), seir.r0!!, 1e-12)
        vm.vital(false)
        assertTrue("mu" !in vm.estado.value.entrada.parametros)
        vm.ejemplo(EjemploEpi.BROTE_MENOR)
        val e = valor(vm.resolver()) as EpidemiaEstocastica
        assertTrue(e.fraccionSinBrote in 0.3..0.7, "sin brote ${e.fraccionSinBrote}")
        vm.ejemplo(EjemploEpi.BARRIDO)
        val b = valor(vm.resolver { copy(puntos = "3") }) as Sensibilidad
        assertEquals(3, b.puntos.size)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = EpidemiasViewModel(SesionCalculo())
        fun campo(s: SalidaEpi) = assertIs<SalidaEpi.ErrorEntrada>(s, s.toString()).campo
        val base = EntradaEpidemia()
        assertEquals(CampoEpi.PARAMETROS, campo(vm.resolver { base.copy(parametros = "beta = 0.3") }))
        assertEquals(CampoEpi.PARAMETROS, campo(vm.resolver { base.copy(parametros = "beta = -0.3, gamma = 0.1") }))
        assertEquals(CampoEpi.INICIALES, campo(vm.resolver { base.copy(iniciales = "999, 1") }))
        assertEquals(CampoEpi.INICIALES, campo(vm.resolver { base.copy(iniciales = "990, 1, 0") }))
        assertEquals(CampoEpi.INTERVENCIONES, campo(vm.resolver { base.copy(intervenciones = "30, 20, 0.5") }))
        assertEquals(CampoEpi.INTERVENCIONES, campo(vm.resolver { base.copy(intervenciones = "30, 60") }))
        assertEquals(CampoEpi.N, campo(vm.resolver { base.copy(operacion = MetodoId.REAC_GILLESPIE, n = "1000.5", iniciales = "999.5, 1, 0") }))
        assertEquals(CampoEpi.REALIZACIONES, campo(vm.resolver { base.copy(operacion = MetodoId.REAC_GILLESPIE, realizaciones = "0") }))
        assertEquals(CampoEpi.PARAMETRO_BARRIDO, campo(vm.resolver { base.copy(operacion = MetodoId.BIO_EPIDEMIA_BARRIDO, parametroBarrido = "zeta") }))
        assertEquals(CampoEpi.REACCIONES, campo(vm.resolver { base.copy(tipo = TipoModeloEpi.ESCRITO, reacciones = "") }))
        // una reacción mal escrita: fallo del cálculo con su línea
        val t = assertIs<SalidaEpi.Terminada>(vm.resolver { base.copy(tipo = TipoModeloEpi.ESCRITO, reacciones = "S + I -> 2 I\nI -> R : g*I", parametros = "g = 0.1") })
        assertTrue(assertIs<Resultado.Fallo>(t.resultado).error.mensaje.contains("línea 1"))
    }
}
