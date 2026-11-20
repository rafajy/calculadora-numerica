package es.rafael.calcnumerica.nativa.ui.quenumero

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.numtheory.ReconocimientoNumero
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
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fase 25D: «¿Qué número es?» con los ejemplos del plan, sobre Ans y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class QueNumeroViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun QueNumeroViewModel.esperar(): SalidaQueNumero = withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaQueNumero.Nada }.salida }

    private suspend fun QueNumeroViewModel.reconocer(e: EntradaQueNumero): ReconocimientoNumero {
        cambiar(e); calcular()
        val t = assertIs<SalidaQueNumero.Terminada>(esperar())
        return assertIs<Resultado.Exito<*>>(t.resultado).valor as ReconocimientoNumero
    }

    @Test
    fun `los ejemplos del plan`() = runBlocking<Unit> {
        val vm = QueNumeroViewModel(SesionCalculo())
        val esperados = mapOf(EjemploQueNumero.ZETA2 to "π²/6", EjemploQueNumero.PI4 to "π/4", EjemploQueNumero.RAIZ2PI to "√(2π)", EjemploQueNumero.RAIZ2 to "√2", EjemploQueNumero.REDONDEADO to "π/4")
        for ((ej, texto) in esperados) assertEquals(texto, vm.reconocer(ej.entrada).candidatos.first().texto, ej.name)
        assertTrue(vm.reconocer(EjemploQueNumero.NADA.entrada).candidatos.isEmpty())
    }

    @Test
    fun `sobre Ans`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        sesion.interprete.ejecutar("pi^2/6")
        val vm = QueNumeroViewModel(sesion)
        vm.desdeAns()
        val t = assertIs<SalidaQueNumero.Terminada>(vm.esperar())
        assertEquals("π²/6", ((t.resultado as Resultado.Exito).valor as ReconocimientoNumero).candidatos.first().texto)
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = QueNumeroViewModel(SesionCalculo())
        vm.cambiar(EntradaQueNumero(""))
        vm.calcular()
        val e = assertIs<SalidaQueNumero.ErrorEntrada>(vm.estado.value.salida)
        assertEquals(CampoQueNumero.NUMERO, e.campo); assertEquals(Motivo.Falta, e.motivo)
        vm.cambiar(EntradaQueNumero("1", "30")); vm.calcular()
        assertEquals(CampoQueNumero.CIFRAS, assertIs<SalidaQueNumero.ErrorEntrada>(vm.estado.value.salida).campo)
    }
}
