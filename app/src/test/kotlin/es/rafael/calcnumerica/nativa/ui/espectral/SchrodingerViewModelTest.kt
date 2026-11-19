package es.rafael.calcnumerica.nativa.ui.espectral

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.physics.EstadosSchrodinger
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

/** Fase 23C: el módulo «Schrödinger 1D» con su biblioteca de potenciales, la gráfica (ψ o |ψ|²) y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class SchrodingerViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun SchrodingerViewModel.resolver(bloque: EntradaSchrodinger.() -> EntradaSchrodinger = { this }): SalidaSchrodinger {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaSchrodinger.Nada }.salida }
    }

    private fun estados(s: SalidaSchrodinger): EstadosSchrodinger {
        val t = assertIs<SalidaSchrodinger.Terminada>(s)
        val e = assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString())
        assertEquals(MetodoId.SCHRODINGER_1D, e.metodo)
        return e.valor as EstadosSchrodinger
    }

    @Test
    fun `por omision el oscilador da n mas un medio y la grafica con psi o con su cuadrado`() = runBlocking<Unit> {
        val vm = SchrodingerViewModel(SesionCalculo())
        val r = estados(vm.resolver())
        for (n in 0..4) assertEquals(n + 0.5, r.energias[n], 2e-4 * (n + 0.5))
        assertNotNull(escenaSchrodinger(r, false))
        assertNotNull(escenaSchrodinger(r, true))
    }

    @Test
    fun `la biblioteca de potenciales - todos se calculan y el electron en 1 nm da 0,376 eV`() = runBlocking<Unit> {
        val vm = SchrodingerViewModel(SesionCalculo())
        for (p in PotencialSchrodinger.entries) {
            vm.potencial(p)
            val r = estados(vm.resolver())
            assertTrue(r.energias.tamano >= 1, p.name)
        }
        vm.potencial(PotencialSchrodinger.ELECTRON_1NM)
        assertEquals(0.376, estados(vm.resolver()).energias[0], 1e-3)
    }

    @Test
    fun `los errores de entrada senalan su campo`() = runBlocking<Unit> {
        val vm = SchrodingerViewModel(SesionCalculo())
        assertEquals(CampoSchrodinger.V, assertIs<SalidaSchrodinger.ErrorEntrada>(vm.resolver { copy(v = "x^") }).campo)
        assertEquals(CampoSchrodinger.MASA, assertIs<SalidaSchrodinger.ErrorEntrada>(vm.resolver { copy(v = "x^2/2", masa = "-1") }).campo)
        assertEquals(CampoSchrodinger.K, assertIs<SalidaSchrodinger.ErrorEntrada>(vm.resolver { copy(masa = "1", k = "0") }).campo)
    }
}
