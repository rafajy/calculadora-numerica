package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.FriccionTuberia
import es.rafael.calcnumerica.core.physics.RedTuberias
import es.rafael.calcnumerica.core.physics.RegimenFlujo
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

/** Fase 26N: el módulo «Tuberías»: los ejemplos, la red por la interfaz y los errores en su campo. */
@OptIn(ExperimentalCoroutinesApi::class)
class TuberiasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun TuberiasViewModel.resolver(bloque: EntradaTuberias.() -> EntradaTuberias = { this }): SalidaTub {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(120_000) { estado.first { !it.enCurso && it.salida != SalidaTub.Nada }.salida }
    }

    private fun valor(s: SalidaTub): ConSalidas {
        val t = assertIs<SalidaTub.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan con su grafica`() = runBlocking<Unit> {
        val vm = TuberiasViewModel(SesionCalculo())
        for (ej in EjemploTub.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaTub.Terminada>(s).grafica, ej.name)
        }
    }

    @Test
    fun `la tuberia y la red por la interfaz`() = runBlocking<Unit> {
        val vm = TuberiasViewModel(SesionCalculo())
        val t = valor(vm.resolver()) as FriccionTuberia
        assertEquals(RegimenFlujo.TURBULENTO, t.regimen)
        vm.ejemplo(EjemploTub.ACEITE)
        val l = valor(vm.resolver()) as FriccionTuberia
        assertEquals(64 / l.reynolds, l.friccion, 0.0)
        vm.ejemplo(EjemploTub.RED)
        val r = valor(vm.resolver()) as RedTuberias
        assertTrue(r.continuidad < 1e-11)
        assertEquals(5, r.alturas.size)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = TuberiasViewModel(SesionCalculo())
        fun campo(s: SalidaTub) = assertIs<SalidaTub.ErrorEntrada>(s, s.toString()).campo
        val base = EntradaTuberias()
        assertEquals(CampoTub.DIAMETRO, campo(vm.resolver { base.copy(diametro = "0") }))
        assertEquals(CampoTub.RUGOSIDAD, campo(vm.resolver { base.copy(rugosidad = "1") }))
        assertEquals(CampoTub.VISCOSIDAD, campo(vm.resolver { base.copy(viscosidad = "") }))
        val red = base.copy(operacion = MetodoId.FIS_RED_TUBERIAS)
        assertEquals(CampoTub.NUDOS, campo(vm.resolver { red.copy(nudos = "A, X, 3\nB, H, 2") }))
        assertEquals(CampoTub.NUDOS, campo(vm.resolver { red.copy(nudos = "A, H, 3\nA, H, 2") }))
        assertEquals(CampoTub.TRAMOS, campo(vm.resolver { red.copy(tramos = "A, Z, 1, 0.1, 0") }))
        assertEquals(CampoTub.TRAMOS, campo(vm.resolver { red.copy(tramos = "A, B, 1, 0.1") }))
    }
}
