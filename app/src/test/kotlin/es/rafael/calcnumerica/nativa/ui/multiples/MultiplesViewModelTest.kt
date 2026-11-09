package es.rafael.calcnumerica.nativa.ui.multiples

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.multi.Coordenadas
import es.rafael.calcnumerica.core.multi.ResultadoMultiple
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

@OptIn(ExperimentalCoroutinesApi::class)
class MultiplesViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun MultiplesViewModel.resolver(entrada: EntradaMultiple): SalidaMultiple {
        cambiar(entrada)
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaMultiple.Nada }.salida }
    }

    private fun valor(s: SalidaMultiple): Double {
        val t = assertIs<SalidaMultiple.Terminada>(s)
        return (assertIs<Resultado.Exito<ConSalidas>>(t.resultado, t.resultado.toString()).valor as ResultadoMultiple).valor
    }

    @Test
    fun `los cinco ejemplos dan las referencias del plan`() = runBlocking<Unit> {
        val vm = MultiplesViewModel(SesionCalculo())
        val esperados = mapOf(
            EjemploMultiple.XY to 0.25, EjemploMultiple.DISCO to Math.PI, EjemploMultiple.PIRAMIDE to 1.0 / 6,
            EjemploMultiple.CILINDRO to 2 * Math.PI, EjemploMultiple.BOLA to 4 * Math.PI / 3,
        )
        for ((ej, esperado) in esperados) {
            vm.ejemplo(ej)
            val s = vm.resolver(vm.estado.value.entrada)
            assertEquals(esperado, valor(s), 1e-9 * esperado, "$ej")
            assertNotNull(assertIs<SalidaMultiple.Terminada>(s).resultado.traza)
        }
    }

    @Test
    fun `el integrando puede usar x y z y las variables del sistema`() = runBlocking<Unit> {
        val vm = MultiplesViewModel(SesionCalculo())
        vm.ejemplo(EjemploMultiple.DISCO)
        // x² + y² y r² sobre el disco: π/2 las dos
        assertEquals(Math.PI / 2, valor(vm.resolver(vm.estado.value.entrada.copy(integrando = "x^2 + y^2"))), 1e-10)
        assertEquals(Math.PI / 2, valor(vm.resolver(vm.estado.value.entrada.copy(integrando = "r^2"))), 1e-10)
        // en esféricas, z² sobre la bola = 4π/15
        vm.ejemplo(EjemploMultiple.BOLA)
        assertEquals(4 * Math.PI / 15, valor(vm.resolver(vm.estado.value.entrada.copy(integrando = "z^2"))), 1e-9)
    }

    @Test
    fun `cambiar de dimension vuelve a cartesianas si el sistema no la admite y los errores apuntan al campo`() = runBlocking<Unit> {
        val vm = MultiplesViewModel(SesionCalculo())
        vm.ejemplo(EjemploMultiple.BOLA)
        vm.cambiar(vm.estado.value.entrada.copy(dimension = 2))
        assertEquals(Coordenadas.CARTESIANAS, vm.estado.value.entrada.coordenadas)
        vm.ejemplo(EjemploMultiple.PIRAMIDE)
        val e = vm.estado.value.entrada
        assertEquals(CampoMultiple.Integrando, assertIs<SalidaMultiple.ErrorEntrada>(vm.resolver(e.copy(integrando = "w"))).campo)
        // el límite de x no puede depender de y (la interior)
        assertEquals(CampoMultiple.LimiteDe(0, true), assertIs<SalidaMultiple.ErrorEntrada>(vm.resolver(e.copy(limites = listOf("0" to "y", "0" to "x", "0" to "y")))).campo)
        assertEquals(CampoMultiple.LimiteDe(2, false), assertIs<SalidaMultiple.ErrorEntrada>(vm.resolver(e.copy(limites = listOf("0" to "1", "0" to "x", "" to "y")))).campo)
        assertEquals(CampoMultiple.Tolerancia, assertIs<SalidaMultiple.ErrorEntrada>(vm.resolver(e.copy(tolRel = "2"))).campo)
    }
}
