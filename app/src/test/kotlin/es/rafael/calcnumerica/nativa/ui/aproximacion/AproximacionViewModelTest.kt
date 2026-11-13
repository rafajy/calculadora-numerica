package es.rafael.calcnumerica.nativa.ui.aproximacion

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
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
import kotlin.math.exp
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo Aproximación (fase 17E). */
@OptIn(ExperimentalCoroutinesApi::class)
class AproximacionViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun fallo(e: EntradaAprox) = InterpreteAprox.planear(e, Contexto()).second!!

    @Test
    fun `cada campo con error se senala`() {
        assertEquals(CampoAprox.FUNCION, fallo(EntradaAprox(funcion = "")).campo)
        assertEquals(CampoAprox.FUNCION, fallo(EntradaAprox(funcion = "x+")).campo)
        assertEquals(CampoAprox.B, fallo(EntradaAprox(funcion = "x", a = "1", b = "0")).campo)
        assertEquals(CampoAprox.GRADO, fallo(EntradaAprox(funcion = "x", grado = "100")).campo)
        assertEquals(CampoAprox.M, fallo(EntradaAprox(MetodoAprox.PADE, funcion = "x", m = "2.5")).campo)
        // Chebyshev sin grado es adaptativo; el centro no se lee
        assertNull(InterpreteAprox.planear(EntradaAprox(MetodoAprox.CHEBYSHEV, funcion = "x", grado = "", centro = "basura"), Contexto()).second)
    }

    @Test
    fun `los ejemplos se calculan y se pueden guardar como funcion`() = runBlocking {
        val sesion = SesionCalculo()
        val vm = AproximacionViewModel(sesion)
        for (m in MetodoAprox.entries) {
            vm.cambiar(EntradaAprox(metodo = m))
            vm.ejemplo()
            vm.calcular()
            val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaAprox.Nada }.salida }
            val t = assertIs<SalidaAprox.Terminada>(s, "$m")
            assertIs<Resultado.Exito<*>>(t.resultado, "$m: ${t.resultado}")
            val p = assertNotNull(t.presentacion, "$m")
            assertTrue(p.errorMaximo!! >= 0 && t.graficos.size == 2, "$m")
        }
        // el Padé de exp guardado como función se llama en la calculadora
        vm.cambiar(EntradaAprox(MetodoAprox.PADE))
        vm.ejemplo()
        vm.calcular()
        withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaAprox.Terminada } }
        var error: Any? = "sin llamar"
        vm.guardarComoFuncion("r") { error = it }
        withTimeout(10_000) { while (error == "sin llamar") kotlinx.coroutines.delay(10) }
        assertNull(error)
        val v = (sesion.interprete.ejecutar("r(0.5)") as Resultado.Exito).valor as Valor.Escalar
        assertEquals((1 + 0.25 + 0.25 / 12) / (1 - 0.25 + 0.25 / 12), v.valor, 1e-12)
        assertTrue(kotlin.math.abs(v.valor - exp(0.5)) < 1e-3)
    }
}
