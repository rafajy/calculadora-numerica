package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.bio.CurvaFI
import es.rafael.calcnumerica.core.bio.Neuronas
import es.rafael.calcnumerica.core.bio.SimulacionNeurona
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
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

/** Fase 26H: el módulo «Neuronas»: los ejemplos, la validación por la interfaz y los errores en su campo. */
@OptIn(ExperimentalCoroutinesApi::class)
class NeuronasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun NeuronasViewModel.resolver(bloque: EntradaNeuronas.() -> EntradaNeuronas = { this }): SalidaNeu {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(180_000) { estado.first { !it.enCurso && it.salida != SalidaNeu.Nada }.salida }
    }

    private fun valor(s: SalidaNeu): ConSalidas {
        val t = assertIs<SalidaNeu.Terminada>(s)
        return assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor
    }

    @Test
    fun `todos los ejemplos se calculan con sus graficas`() = runBlocking<Unit> {
        val vm = NeuronasViewModel(SesionCalculo())
        for (ej in EjemploNeu.entries) {
            vm.ejemplo(ej)
            val s = vm.resolver()
            valor(s)
            assertNotNull(assertIs<SalidaNeu.Terminada>(s).presentacion?.primera, ej.name)
        }
    }

    @Test
    fun `tren de potenciales y el Hopf de FitzHugh-Nagumo por la interfaz`() = runBlocking<Unit> {
        val vm = NeuronasViewModel(SesionCalculo())
        val s = valor(vm.resolver()) as SimulacionNeurona
        assertTrue(s.disparos.size >= 5)
        vm.ejemplo(EjemploNeu.FHN_HOPF)
        val c = valor(vm.resolver()) as CurvaFI
        assertEquals(Neuronas.hopfFhnCerrado(), c.hopf!!, 1e-9)
    }

    @Test
    fun `errores de entrada en su campo`() = runBlocking<Unit> {
        val vm = NeuronasViewModel(SesionCalculo())
        fun campo(s: SalidaNeu) = assertIs<SalidaNeu.ErrorEntrada>(s, s.toString()).campo
        val base = EntradaNeuronas()
        assertEquals(CampoNeu.CORRIENTE, campo(vm.resolver { base.copy(corriente = "1e5") }))
        assertEquals(CampoNeu.T_FINAL, campo(vm.resolver { base.copy(tFinal = "0") }))
        val barrido = base.copy(modo = ModoNeurona.BARRIDO)
        assertEquals(CampoNeu.I_MAX, campo(vm.resolver { barrido.copy(iMin = "5", iMax = "1") }))
        assertEquals(CampoNeu.PUNTOS, campo(vm.resolver { barrido.copy(puntos = "1") }))
        assertEquals(CampoNeu.CORRIENTE, campo(vm.resolver { base.copy(operacion = MetodoId.BIO_NEURONA_FHN, corriente = "500") }))
    }
}
