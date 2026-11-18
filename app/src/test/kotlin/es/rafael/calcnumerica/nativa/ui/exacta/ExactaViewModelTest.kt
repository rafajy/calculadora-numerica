package es.rafael.calcnumerica.nativa.ui.exacta

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.linalg.OperacionElemental
import es.rafael.calcnumerica.core.linalg.Racional
import es.rafael.calcnumerica.core.linalg.TipoSistema
import es.rafael.calcnumerica.nativa.informes.BloqueInforme
import es.rafael.calcnumerica.nativa.informes.InformeExacta
import es.rafael.calcnumerica.nativa.informes.TextosInforme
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
import java.math.BigInteger
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** «Álgebra exacta» (fase 21H): los ejemplos del plan, la notación de los pasos, una matriz guardada, los límites, el PDF y el formulario. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExactaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun calcular(e: EntradaExacta, c: Contexto = Contexto()) = InterpreteExacta.calcular(e, c, ContextoLimitado(Limites.Predeterminados))
    private fun ejemplo(op: OperacionExacta) = calcular(EntradaExacta(operacion = op).ejemplo())

    @Test
    fun `los ejemplos del plan`() {
        val inv = assertIs<SalidaExacta.Inversa>(ejemplo(OperacionExacta.INVERSA))
        assertEquals(Racional.de(6480), inv.inversa!![2, 2])
        val esp = assertIs<SalidaExacta.EspaciosA>(ejemplo(OperacionExacta.ESPACIOS))
        assertEquals(listOf(listOf(Racional.de(1), Racional.de(-2), Racional.de(1))), esp.e.nucleo)
        val sis = assertIs<SalidaExacta.Sistema>(ejemplo(OperacionExacta.SISTEMA))
        assertEquals(TipoSistema.INCOMPATIBLE, sis.s.tipo)
        assertNull(InterpreteExacta.comoValor(sis))
        val gs = assertIs<SalidaExacta.GramSchmidt>(ejemplo(OperacionExacta.GRAM_SCHMIDT))
        assertEquals(0.5, gs.clasico.perdida, 0.05)
        assertTrue(gs.modificado.perdida < 1e-7)
        // el sistema por defecto: (2, 3, −1)
        val det = assertIs<SalidaExacta.Sistema>(calcular(EntradaExacta(operacion = OperacionExacta.SISTEMA)))
        assertEquals(listOf(2.0, 3.0, -1.0), (InterpreteExacta.comoValor(det) as Valor.Vector).aArray().toList())
    }

    @Test
    fun `la notacion de los pasos y de los numeros`() {
        assertEquals("F1 ↔ F2", InterpreteExacta.texto(OperacionElemental.Intercambio(0, 1)))
        assertEquals("F1 ← (1/2)·F1", InterpreteExacta.texto(OperacionElemental.Escalar(0, Racional.leer("1/2")!!)))
        assertEquals("F3 ← F3 − (2/3)·F1", InterpreteExacta.texto(OperacionElemental.Combinar(2, 0, Racional.leer("2/3")!!)))
        assertEquals("F3 ← F3 + 2·F1", InterpreteExacta.texto(OperacionElemental.Combinar(2, 0, Racional.de(-2))))
        assertEquals("−3/4", InterpreteExacta.numero(Racional.leer("-3/4")!!))
        val largo = InterpreteExacta.numero(Racional(BigInteger.TEN.pow(60), BigInteger.ONE))
        assertTrue(largo.contains("…") && largo.length < 30, largo)
    }

    @Test
    fun `una matriz guardada de Matrices se usa por su nombre, y los errores de cada campo`() {
        val c = Contexto()
        Interprete(c).ejecutar("M = [[1, 0.5], [0.25, 2]]")
        val r = assertIs<SalidaExacta.Escalonada>(calcular(EntradaExacta(a = "M"), c))
        assertEquals(2, r.r.rango)
        assertEquals(Racional.leer("1/2"), r.r.original[0, 1]) // 0.5 del double, leído como el decimal que se ve
        assertEquals(CampoExacta.A, assertIs<SalidaExacta.ErrorEntrada>(calcular(EntradaExacta(a = "N"), c)).campo)
        assertEquals(Motivo.Falta, assertIs<SalidaExacta.ErrorEntrada>(calcular(EntradaExacta(a = ""))).motivo)
        assertEquals(CampoExacta.A, assertIs<SalidaExacta.ErrorEntrada>(calcular(EntradaExacta(a = "1, 2\n3"))).campo)
        assertEquals(CampoExacta.A, assertIs<SalidaExacta.ErrorEntrada>(calcular(EntradaExacta(a = "1, sqrt(2)"))).campo)
        assertEquals(CampoExacta.B, assertIs<SalidaExacta.ErrorEntrada>(calcular(EntradaExacta(operacion = OperacionExacta.SISTEMA, b = "1; 2"))).campo)
        // 9×9 con pasos no; sin pasos sí
        val nueve = (1..9).joinToString("\n") { i -> (1..9).joinToString(", ") { j -> if (i == j) "2" else "1" } }
        assertEquals(CampoExacta.A, assertIs<SalidaExacta.ErrorEntrada>(calcular(EntradaExacta(a = nueve))).campo)
        assertEquals(9, assertIs<SalidaExacta.Escalonada>(calcular(EntradaExacta(a = nueve, pasos = false))).r.rango)
    }

    @Test
    fun `el PDF tiene la matriz de partida y una por paso`() {
        val r = assertIs<SalidaExacta.Escalonada>(ejemplo(OperacionExacta.ESCALONADA)).r
        val pdf = InformeExacta.modelo(r, listOf("Rango: 2"), TextosInforme { id, a -> "$id ${a.joinToString()}" }, "17/11/2026")
        assertEquals(r.pasos.size + 1, pdf.bloques.count { it is BloqueInforme.Tabla })
    }

    @Test
    fun `el ViewModel empieza en el ultimo paso y se navega, y el formulario guarda sus campos`() = runBlocking {
        val vm = ExactaViewModel(SesionCalculo())
        vm.ejemplo()
        vm.calcular()
        val fin = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaExacta.Escalonada } }
        val n = (fin.salida as SalidaExacta.Escalonada).r.pasos.size
        assertEquals(n, fin.paso)
        vm.irAPaso(0)
        assertEquals(0, vm.estado.value.paso)
        vm.irAPaso(-5)
        assertEquals(0, vm.estado.value.paso)
        vm.irAPaso(n + 10)
        assertEquals(n, vm.estado.value.paso)
        val e = EntradaExacta(OperacionExacta.GRAM_SCHMIDT, "a", "b", false)
        assertEquals(e, Formularios.ALGEBRA_EXACTA.restaurar(Formularios.ALGEBRA_EXACTA.guardar(e)))
    }
}
