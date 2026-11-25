package es.rafael.calcnumerica.nativa.ui.algebrapoli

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
import kotlin.test.assertTrue

/** Fase 27A: «Álgebra de polinomios» con los ejemplos del plan y los errores de entrada. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlgebraPoliViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun AlgebraPoliViewModel.resolver(bloque: EntradaAlgebraPoli.() -> EntradaAlgebraPoli = { this }): SalidaAlgebraPoli {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(30_000) { estado.first { !it.enCurso && it.salida != SalidaAlgebraPoli.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val vm = AlgebraPoliViewModel(SesionCalculo())
        val esperado = mapOf(
            EjemploAlgebraPoli.CUARTICA to "(x - 1)*(x + 1)*(x^2 + 1)",
            EjemploAlgebraPoli.DOS_CUADRATICOS to "(x^2 + 1)*(x^2 + 2)",
            EjemploAlgebraPoli.MCD to "x - 1",
        )
        for (ej in EjemploAlgebraPoli.entries) {
            vm.ejemplo(ej)
            val t = assertIs<SalidaAlgebraPoli.Terminada>(vm.resolver(), ej.name)
            val r = assertIs<Resultado.Exito<*>>(t.resultado, "${ej.name}: ${t.resultado}")
            r.comprobacion?.let { assertTrue(it.superada, ej.name) }
            assertTrue(t.texto.isNotEmpty(), ej.name)
            esperado[ej]?.let { e -> assertTrue(t.texto.any { it == e }, "${ej.name}: ${t.texto}") }
        }
        // las raíces de (x² − 2)(x² + x + 1): √2, −√2 y dos complejas
        vm.ejemplo(EjemploAlgebraPoli.RAICES)
        val t = assertIs<SalidaAlgebraPoli.Terminada>(vm.resolver())
        assertTrue(t.texto.containsAll(listOf("√2", "−√2")), "${t.texto}")
        assertEquals(4, t.texto.size)
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = AlgebraPoliViewModel(SesionCalculo())
        assertEquals(CampoAlgebraPoli.EXPRESION, assertIs<SalidaAlgebraPoli.ErrorEntrada>(vm.resolver { copy(expresion = "sin(x)") }).campo)
        assertEquals(CampoAlgebraPoli.EXPRESION, assertIs<SalidaAlgebraPoli.ErrorEntrada>(vm.resolver { copy(expresion = "1/(x - 1)") }).campo) // un cociente fuera de fracciones
        assertEquals(CampoAlgebraPoli.VARIABLE, assertIs<SalidaAlgebraPoli.ErrorEntrada>(vm.resolver { copy(expresion = "x^2", variable = "") }).campo)
        assertEquals(CampoAlgebraPoli.SEGUNDA, assertIs<SalidaAlgebraPoli.ErrorEntrada>(vm.resolver { copy(operacion = OperacionAlgebraPoli.MCD, variable = "x", segunda = "1/x") }).campo)
    }
}
