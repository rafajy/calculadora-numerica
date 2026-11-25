package es.rafael.calcnumerica.nativa.ui.programas

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.EjecucionPrograma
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

/** Fase 27J: «Programas» con sus ejemplos, el guardado en el proyecto (y su uso en la calculadora) y los errores. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProgramasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun ProgramasViewModel.resolver(bloque: EntradaProgramas.() -> EntradaProgramas = { this }): SalidaProgramas {
        cambiar(estado.value.entrada.bloque())
        calcular()
        return withTimeout(60_000) { estado.first { !it.enCurso && it.salida != SalidaProgramas.Nada }.salida }
    }

    @Test
    fun `los ejemplos`() = runBlocking<Unit> {
        val sesion = SesionCalculo()
        val vm = ProgramasViewModel(sesion)
        vm.ejemplo(EjemploProgramas.BISECCION)
        val b = assertIs<SalidaProgramas.Terminada>(vm.resolver())
        assertEquals(2.0945514815423265, ((b.resultado as Resultado.Exito).valor as EjecucionPrograma).valor.let { (it as Valor.Escalar).valor }, 1e-9)
        vm.ejemplo(EjemploProgramas.FACTORIAL)
        val f = assertIs<SalidaProgramas.Terminada>(vm.resolver())
        assertEquals(3628800.0, (((f.resultado as Resultado.Exito).valor as EjecucionPrograma).valor as Valor.Escalar).valor, 0.0)
        vm.ejemplo(EjemploProgramas.ARMONICA)
        val a = assertIs<SalidaProgramas.Terminada>(vm.resolver())
        val ej = (a.resultado as Resultado.Exito).valor as EjecucionPrograma
        assertTrue(ej.traza.isNotEmpty())
        vm.ejemplo(EjemploProgramas.BUCLE)
        val c = assertIs<SalidaProgramas.Terminada>(vm.resolver())
        assertIs<ErrorNumerico.LimiteEvaluaciones>((c.resultado as Resultado.Fallo).error)
        // ejecutar los guardó en el proyecto: se usan en la calculadora
        assertEquals(4, sesion.programas.value.size)
        assertEquals(120.0, ((sesion.interprete.ejecutar("factorial(5)") as Resultado.Exito).valor as Valor.Escalar).valor, 0.0)
        // eliminar
        vm.eliminar(sesion.programas.value.first { "eterno" in it })
        withTimeout(10_000) { sesion.programas.first { it.size == 3 } }
        assertIs<Resultado.Fallo>(sesion.interprete.ejecutar("eterno(1)"))
    }

    @Test
    fun `errores de entrada`() = runBlocking<Unit> {
        val vm = ProgramasViewModel(SesionCalculo())
        assertEquals(CampoProgramas.FUENTE, assertIs<SalidaProgramas.ErrorEntrada>(vm.resolver { copy(fuente = "") }).campo)
        assertEquals(CampoProgramas.FUENTE, assertIs<SalidaProgramas.ErrorEntrada>(vm.resolver { copy(fuente = "programa p(x)\n devolver x") }).campo)
        assertEquals(CampoProgramas.ARGUMENTOS, assertIs<SalidaProgramas.ErrorEntrada>(vm.resolver { copy(fuente = "programa p(x)\n devolver x\nfin", argumentos = "a b") }).campo)
        // un nombre de la calculadora no se puede usar
        assertEquals(CampoProgramas.FUENTE, assertIs<SalidaProgramas.ErrorEntrada>(vm.resolver { copy(fuente = "programa sqrt(x)\n devolver x\nfin", argumentos = "1") }).campo)
    }
}
