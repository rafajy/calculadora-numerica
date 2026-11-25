package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.EvolucionSchrodinger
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

/** Fase 26J: el módulo «Schrödinger en el tiempo»: los ejemplos, el túnel por la interfaz y los errores en su campo. */
@OptIn(ExperimentalCoroutinesApi::class)
class SchrodingerTiempoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun SchrodingerTiempoViewModel.resolver(bloque: EntradaSchrodingerTiempo.() -> EntradaSchrodingerTiempo = { this }): SalidaSchT {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(180_000) { estado.first { !it.enCurso && it.salida != SalidaSchT.Nada }.salida }
    }

    private fun valor(s: SalidaSchT): ConSalidas {
        val t = assertIs<SalidaSchT.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan con sus graficas`() = runBlocking<Unit> {
        val vm = SchrodingerTiempoViewModel(SesionCalculo())
        for (ej in EjemploSchT.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaSchT.Terminada>(s).presentacion, ej.name)
        }
    }

    @Test
    fun `el efecto tunel por la interfaz`() = runBlocking<Unit> {
        val vm = SchrodingerTiempoViewModel(SesionCalculo())
        val e = valor(vm.resolver()) as EvolucionSchrodinger
        // E = 0,72 < V₀ = 1: atraviesa algo menos de la mitad (≈ 0,54 con la referencia de mpmath y la malla fina; aquí la malla es la de la APK)
        assertTrue(e.transmitida in 0.45..0.62, "${e.transmitida}")
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = SchrodingerTiempoViewModel(SesionCalculo())
        fun campo(s: SalidaSchT) = assertIs<SalidaSchT.ErrorEntrada>(s, s.toString()).campo
        val base = EntradaSchrodingerTiempo()
        assertEquals(CampoSchT.POTENCIAL, campo(vm.resolver { base.copy(potencial = "x +") }))
        assertEquals(CampoSchT.B, campo(vm.resolver { base.copy(b = "-200") }))
        assertEquals(CampoSchT.N, campo(vm.resolver { base.copy(n = "10") }))
        assertEquals(CampoSchT.X0, campo(vm.resolver { base.copy(x0 = "-99") }))
        assertEquals(CampoSchT.SIGMA0, campo(vm.resolver { base.copy(sigma0 = "0.1") }))
        assertEquals(CampoSchT.DT, campo(vm.resolver { base.copy(dt = "1e-6") }))
        assertEquals(CampoSchT.MASA, campo(vm.resolver { base.copy(masa = "0") }))
    }
}
