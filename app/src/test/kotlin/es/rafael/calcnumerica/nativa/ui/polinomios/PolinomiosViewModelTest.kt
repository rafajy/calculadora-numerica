package es.rafael.calcnumerica.nativa.ui.polinomios

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.poly.OperacionPolinomio
import es.rafael.calcnumerica.core.poly.Polinomio
import es.rafael.calcnumerica.nativa.dominio.FormatoActual
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Módulo Polinomios (fase 17B): lectura del formulario, cálculo y fórmula legible. */
@OptIn(ExperimentalCoroutinesApi::class)
class PolinomiosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() {
        Dispatchers.resetMain()
        FormatoActual.formato = FormatoNumeros()
    }

    private val interprete = Interprete()
    private fun planear(e: EntradaPolinomios) = InterpretePoli.planear(e, interprete)

    @Test
    fun `los coeficientes se escriben con o sin corchetes, con expresiones o como variable`() {
        val esperado = doubleArrayOf(1.0, -3.0, 2.0)
        for (texto in listOf("1, -3, 2", "[1, -3, 2]", "1 -3 2", "1; -3; 2", "2/2, -6/2, sqrt(4)")) {
            val plan = assertNotNull(planear(EntradaPolinomios(p = texto)).first, texto)
            assertContentEquals(esperado, plan.p.descendentes(), texto)
        }
        interprete.ejecutar("w = [1, 0, -4]")
        assertContentEquals(doubleArrayOf(1.0, 0.0, -4.0), planear(EntradaPolinomios(p = "w")).first!!.p.descendentes())
    }

    @Test
    fun `cada campo con error se senala por su nombre`() {
        assertEquals(CampoPoli.P, planear(EntradaPolinomios(p = "")).second!!.campo)
        assertEquals(Motivo.Falta, planear(EntradaPolinomios(p = "")).second!!.motivo)
        assertEquals(CampoPoli.P, planear(EntradaPolinomios(p = "1, x")).second!!.campo)
        assertEquals(CampoPoli.P, planear(EntradaPolinomios(p = "[[1,2],[3,4]]")).second!!.campo)
        assertEquals(CampoPoli.Q, planear(EntradaPolinomios(OperacionPolinomio.SUMA, p = "1, 2", q = "")).second!!.campo)
        assertEquals(CampoPoli.X, planear(EntradaPolinomios(OperacionPolinomio.EVALUAR, p = "1, 2", x = "")).second!!.campo)
        assertEquals(CampoPoli.X, planear(EntradaPolinomios(OperacionPolinomio.EVALUAR, p = "1, 2", x = "1, foo")).second!!.campo)
        // q y x solo se leen si la operación los usa
        assertNull(planear(EntradaPolinomios(OperacionPolinomio.RAICES, p = "1, 2", q = "basura", x = "basura")).second)
        assertContentEquals(doubleArrayOf(0.0, 1.0, 2.5), planear(EntradaPolinomios(OperacionPolinomio.EVALUAR, p = "1", x = "0, 1, 5/2")).first!!.x)
    }

    @Test
    fun `la formula se escribe con exponentes y signos`() {
        assertEquals("x³ − 6x² + 11x − 6", FormulaPolinomio.texto(Polinomio.deDescendentes(doubleArrayOf(1.0, -6.0, 11.0, -6.0))))
        assertEquals("−x² + 0,5", FormulaPolinomio.texto(Polinomio.deDescendentes(doubleArrayOf(-1.0, 0.0, 0.5))))
        assertEquals("2x", FormulaPolinomio.texto(Polinomio.deDescendentes(doubleArrayOf(2.0, 0.0))))
        assertEquals("0", FormulaPolinomio.texto(Polinomio.CERO))
        assertEquals("x¹² + 1", FormulaPolinomio.texto(Polinomio.de(DoubleArray(13) { if (it == 0 || it == 12) 1.0 else 0.0 })))
    }

    @Test
    fun `calcula las raices con sus graficas y el ejemplo de cada operacion`() = runBlocking {
        val vm = PolinomiosViewModel(SesionCalculo())
        vm.ejemplo()
        assertEquals("1, -6, 11, -6", vm.estado.value.entrada.p)
        vm.calcular()
        val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaPolinomios.Nada }.salida }
        val t = assertIs<SalidaPolinomios.Terminada>(s)
        val r = assertIs<Resultado.Exito<*>>(t.resultado)
        val raices = assertIs<Valor.Vector>(r.valor.salidas()[0].valor)
        assertEquals(2.0, raices[1], 1e-13)
        assertEquals(2, t.graficos.size)
        for (op in OperacionPolinomio.entries) {
            vm.cambiar(EntradaPolinomios(operacion = op))
            vm.ejemplo()
            assertNull(InterpretePoli.planear(vm.estado.value.entrada, Interprete()).second, "ejemplo de $op")
        }
    }
}
