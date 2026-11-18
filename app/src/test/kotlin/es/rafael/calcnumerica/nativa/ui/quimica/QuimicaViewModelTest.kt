package es.rafael.calcnumerica.nativa.ui.quimica

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.Formularios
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

/** «Estequiometría» (fase 21I): los ejemplos del plan, el balance, las cantidades, los errores con su posición, guardar, la fórmula con índices y el formulario. */
@OptIn(ExperimentalCoroutinesApi::class)
class QuimicaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun calcular(e: EntradaQuimica) = InterpreteQuimica.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))

    @Test
    fun `ajuste del permanganato con su balance y la masa del agua`() {
        val a = assertIs<SalidaQuimica.Ajuste>(calcular(EntradaQuimica().ejemplo()))
        assertEquals("2 KMnO4 + 16 HCl → 2 KCl + 2 MnCl2 + 8 H2O + 5 Cl2", a.r.texto())
        assertTrue(a.balance.all { it.second == it.third }, "${a.balance}")
        assertEquals(listOf(2.0, 16.0, 2.0, 2.0, 8.0, 5.0), (InterpreteQuimica.comoValor(a) as Valor.Vector).aArray().toList())
        val m = assertIs<SalidaQuimica.Masa>(calcular(EntradaQuimica(operacion = OperacionQuimica.MASA_MOLAR).ejemplo()))
        assertEquals(18.015, m.f.masaMolar, 1e-9)
        assertEquals(100.0, m.composicion.sumOf { it.porcentaje }, 1e-9)
        // la carga entra en el balance
        val ion = assertIs<SalidaQuimica.Ajuste>(calcular(EntradaQuimica(reaccion = "Fe+3 + e- -> Fe+2")))
        assertEquals(Triple("carga", 2L, 2L), ion.balance.last())
    }

    @Test
    fun `cantidades - el limitante, en gramos y en moles, y la tabla guardable`() {
        val c = assertIs<SalidaQuimica.Cantidades>(calcular(EntradaQuimica(operacion = OperacionQuimica.CANTIDADES)))
        assertEquals(1, c.e.limitante)
        assertEquals(2.4, c.e.filas[2].molesFinales, 1e-12)
        val t = assertIs<Valor.Tabla>(InterpreteQuimica.comoValor(c))
        assertEquals(4, t.numFilas)
        val moles = assertIs<SalidaQuimica.Cantidades>(calcular(EntradaQuimica(operacion = OperacionQuimica.CANTIDADES, cantidades = "1 mol; 10 mol", rendimiento = "80")))
        assertEquals(0, moles.e.limitante)
        assertEquals(2.4, moles.e.filas[2].molesFinales, 1e-12)
        assertEquals(listOf(1.0, 2.0), InterpreteQuimica.leerCantidades("1,0 g; 2 g", 2, Contexto()).map { (it as es.rafael.calcnumerica.core.chem.Cantidad.Gramos).g })
    }

    @Test
    fun `errores - posicion en la formula, sin ajuste unico y cantidades que no cuadran`() {
        val f = assertIs<SalidaQuimica.ErrorEntrada>(calcular(EntradaQuimica(operacion = OperacionQuimica.MASA_MOLAR, formula = "H2Xx")))
        assertEquals(CampoQuimica.FORMULA, f.campo)
        assertTrue((f.motivo as Motivo.Texto).mensaje.startsWith("carácter 3"), "${f.motivo}")
        val dos = assertIs<SalidaQuimica.ErrorEntrada>(calcular(EntradaQuimica(reaccion = "H2 + O2 -> H2O2 + H2O")))
        assertTrue("2 reacciones independientes" in (dos.motivo as Motivo.Texto).mensaje)
        assertEquals(CampoQuimica.REACCION, assertIs<SalidaQuimica.ErrorEntrada>(calcular(EntradaQuimica(reaccion = "H2 -> O2"))).campo)
        assertEquals(CampoQuimica.CANTIDADES, assertIs<SalidaQuimica.ErrorEntrada>(calcular(EntradaQuimica(operacion = OperacionQuimica.CANTIDADES, cantidades = "1 g"))).campo)
        assertEquals(CampoQuimica.RENDIMIENTO, assertIs<SalidaQuimica.ErrorEntrada>(calcular(EntradaQuimica(operacion = OperacionQuimica.CANTIDADES, rendimiento = "120"))).campo)
        assertEquals(Motivo.Falta, assertIs<SalidaQuimica.ErrorEntrada>(calcular(EntradaQuimica(reaccion = " "))).motivo)
    }

    @Test
    fun `la formula con indices - las cifras de subindice y la carga arriba, sin caracteres indice`() {
        val t = quimica("2 Fe2O3 + SO4-2")
        assertEquals("2 Fe2O3 + SO42−", t.text)
        // tres tramos con estilo: el 2 de Fe2, el 3 de O3 y el 4 de SO4 (subíndices) y la carga 2− (superíndice)
        assertEquals(4, t.spanStyles.size)
        assertEquals("CuSO4·5H2O", quimica("CuSO4·5H2O").text)
        assertEquals(2, quimica("CuSO4·5H2O").spanStyles.size) // el 4 y el 2 (el 5 del hidrato no)
    }

    @Test
    fun `el ViewModel calcula el ejemplo y el formulario guarda sus campos`() = runBlocking {
        val vm = QuimicaViewModel(SesionCalculo())
        vm.ejemplo()
        vm.calcular()
        val s = assertIs<SalidaQuimica.Ajuste>(withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaQuimica.Nada }.salida })
        assertEquals(6, s.r.coeficientes.size)
        assertEquals("coeficientes", vm.nombreSugerido())
        val e = EntradaQuimica(OperacionQuimica.CANTIDADES, "a", "b", "c", "d")
        assertEquals(e, Formularios.ESTEQUIOMETRIA.restaurar(Formularios.ESTEQUIOMETRIA.guardar(e)))
    }
}
