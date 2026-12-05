package es.rafael.calcnumerica.nativa.ui.comaflotante

import es.rafael.calcnumerica.core.common.ClaseDouble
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo «Coma flotante» (fase 21D): las cuatro demostraciones del plan, los errores de cada campo, guardar y el formulario. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComaFlotanteViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun calcular(e: EntradaComaFlotante) = InterpreteComaFlotante.calcular(e, Contexto(), ContextoLimitado(Limites.Predeterminados))
    private fun error(e: EntradaComaFlotante) = assertIs<SalidaComaFlotante.ErrorEntrada>(calcular(e))
    private val base = EntradaComaFlotante()

    @Test
    fun `demo 0,1 + 0,2 - es 0x3FD3333333333334 y esta a un ulp de 0,3`() {
        val s = assertIs<SalidaComaFlotante.Numero>(calcular(base.conDemo(DemoComaFlotante.DECIMAL)))
        assertEquals(0.30000000000000004, s.x.x)
        assertEquals("0x3FD3333333333334", s.x.hexadecimal)
        assertEquals("0x3FD3333333333333", s.y!!.hexadecimal)
        assertEquals(-1L, s.distanciaUlps) // 0,3 es el double anterior
        assertEquals(0.30000000000000004, (InterpreteComaFlotante.comoValor(s) as Valor.Escalar).valor)
        // los bits se escriben también en hexadecimal: 0.1
        val h = assertIs<SalidaComaFlotante.Numero>(calcular(base.copy(x = "0x3FB999999999999A", y = "")))
        assertEquals(0.1, h.x.x)
        assertNull(h.y)
        assertEquals("0.1000000000000000055511151231257827021181583404541015625", h.x.decimalExacto)
        // y el infinito, que como expresión no se puede escribir
        assertEquals(ClaseDouble.INFINITO, assertIs<SalidaComaFlotante.Numero>(calcular(base.copy(x = "0x7FF0000000000000", y = ""))).x.clase)
    }

    @Test
    fun `demo subnormales - 2 a la -1022 entre 3 es subnormal`() {
        val s = assertIs<SalidaComaFlotante.Numero>(calcular(base.conDemo(DemoComaFlotante.SUBNORMALES)))
        assertEquals(ClaseDouble.SUBNORMAL, s.x.clase)
        assertEquals(ClaseDouble.NORMAL, s.y!!.clase)
        assertEquals(-1022, s.x.exponente)
        assertEquals(Double.MIN_VALUE, es.rafael.calcnumerica.core.common.ComaFlotante.ulp(s.x.x))
    }

    @Test
    fun `demo cancelacion - 1 - cos x pierde todo y 2 sin cuadrado no`() {
        val s = assertIs<SalidaComaFlotante.Formulas>(calcular(base.conDemo(DemoComaFlotante.CANCELACION)))
        assertEquals(0.0, s.enPunto.f1) // 1 − cos(1e-8) = 0
        assertEquals(1.0, s.enPunto.error1)
        assertEquals(5e-17, s.enPunto.f2, 1e-32)
        assertTrue(s.enPunto.error2 < 1e-15)
        assertEquals(2.0, assertNotNull(s.kappa), 1e-6) // el problema está bien condicionado: la culpa es de la fórmula
        assertEquals(81, s.barrido.size)
        assertNotNull(s.grafica)
        assertEquals(listOf("x", "f1", "f2", "ref", "error1", "error2"), assertIs<Valor.Tabla>(InterpreteComaFlotante.comoValor(s)).columnas)
        // escala lineal
        val l = assertIs<SalidaComaFlotante.Formulas>(calcular(base.conDemo(DemoComaFlotante.CANCELACION).copy(logaritmica = false, desde = "0", hasta = "1", puntos = "11")))
        assertEquals(0.0, l.barrido.first().x)
    }

    @Test
    fun `demo suma de un millon de 0,1`() {
        val s = assertIs<SalidaComaFlotante.Suma>(calcular(base.conDemo(DemoComaFlotante.SUMA)))
        assertEquals(100000.00000133288, s.sumas.ingenua)
        assertEquals(100000.0, s.sumas.neumaier)
        assertEquals(100000.0, s.sumas.exactaRedondeada)
        val v = assertIs<Valor.Vector>(InterpreteComaFlotante.comoValor(s))
        assertEquals(listOf(100000.00000133288, 100000.0, 100000.0, 100000.0), v.aArray().toList())
        // un término en k: la serie alternada de ln 2
        val a = assertIs<SalidaComaFlotante.Suma>(calcular(base.copy(operacion = OperacionComaFlotante.SUMA, termino = "(-1)^(k+1)/k", n = "1000")))
        assertEquals(Math.log(2.0), a.sumas.neumaier, 1e-3)
    }

    @Test
    fun `cada campo con error se senala`() {
        assertEquals(Motivo.Falta, error(base.copy(x = " ")).motivo)
        assertEquals(CampoComaFlotante.X, error(base.copy(x = "0x3FB9")).campo)
        assertEquals(CampoComaFlotante.X, error(base.copy(x = "sqrt(-1)")).campo)
        assertEquals(CampoComaFlotante.Y, error(base.copy(y = "q")).campo)
        val f = base.conDemo(DemoComaFlotante.CANCELACION)
        assertEquals(CampoComaFlotante.F2, error(f.copy(f2 = "2*sin(x/2")).campo)
        assertEquals(CampoComaFlotante.DESDE, error(f.copy(desde = "0")).campo) // logarítmica
        assertEquals(CampoComaFlotante.HASTA, error(f.copy(hasta = "1e-11")).campo)
        assertEquals(CampoComaFlotante.PUNTOS, error(f.copy(puntos = "1")).campo)
        val s = base.conDemo(DemoComaFlotante.SUMA)
        assertEquals(CampoComaFlotante.N, error(s.copy(n = "2.5")).campo)
        assertEquals(CampoComaFlotante.N, error(s.copy(n = "1e8")).campo)
        assertEquals(CampoComaFlotante.TERMINO, error(s.copy(termino = "1/(k - q)")).campo)
    }

    @Test
    fun `un termino que no es finito interrumpe la suma con su k`() {
        // 1/0 en una función compilada no es un número: se detiene en k = 3, sin dar una suma
        val e = kotlin.test.assertFailsWith<es.rafael.calcnumerica.core.common.InterrupcionCalculo> {
            calcular(base.copy(operacion = OperacionComaFlotante.SUMA, termino = "1/(k - 3)", n = "10"))
        }
        kotlin.test.assertContains(e.error.mensaje, "término 3")
    }

    @Test
    fun `el ViewModel corre una demo y guarda en una variable`() = runBlocking {
        val sesion = SesionCalculo()
        val vm = ComaFlotanteViewModel(sesion)
        // las demostraciones son ya los ejemplos del armazón común: por omisión solo rellenan (Ajustes: «Rellena y calcula»)
        vm.ejemplo(DemoComaFlotante.DECIMAL)
        assertIs<SalidaComaFlotante.Nada>(vm.estado.value.salida)
        vm.calcular()
        val s = assertIs<SalidaComaFlotante.Numero>(withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaComaFlotante.Nada }.salida })
        assertEquals(-1L, s.distanciaUlps)
        assertEquals("x", vm.nombreSugerido())
        assertEquals(OperacionComaFlotante.NUMERO, vm.estado.value.entrada.operacion)
    }

    @Test
    fun `al menos cinco ejemplos, cada uno con su etiqueta, y todos se calculan`() {
        assertTrue(DemoComaFlotante.entries.size >= 5)
        assertEquals(DemoComaFlotante.entries.size, DemoComaFlotante.entries.map { it.etiqueta }.toSet().size)
        for (d in DemoComaFlotante.entries) {
            val s = calcular(base.conDemo(d))
            assertTrue(s is SalidaComaFlotante.Numero || s is SalidaComaFlotante.Formulas || s is SalidaComaFlotante.Suma, "$d: $s")
        }
    }

    @Test
    fun `epsilon - 1 + 2^-53 se redondea a 1 (a 0 ulps) y 1 + 2^-52 es el siguiente double`() {
        val s = assertIs<SalidaComaFlotante.Numero>(calcular(base.conDemo(DemoComaFlotante.EPSILON)))
        assertEquals(1.0, s.x.x)
        assertEquals(0L, s.distanciaUlps)
        val siguiente = assertIs<SalidaComaFlotante.Numero>(calcular(base.conDemo(DemoComaFlotante.EPSILON).copy(x = "1 + 2^-52")))
        assertEquals(1L, kotlin.math.abs(assertNotNull(siguiente.distanciaUlps)))
    }

    @Test
    fun `Basilea - la suma de 1 entre k al cuadrado hasta un millon, compensada, da pi^2 entre 6 menos la cola`() {
        val s = assertIs<SalidaComaFlotante.Suma>(calcular(base.conDemo(DemoComaFlotante.BASILEA)))
        // cola de Euler-Maclaurin: Σ_{k>N} 1/k² = 1/N − 1/(2N²) + 1/(6N³) − …
        val n = 1e6
        val esperado = Math.PI * Math.PI / 6 - (1 / n - 1 / (2 * n * n) + 1 / (6 * n * n * n))
        assertEquals(esperado, s.sumas.neumaier, 1e-15)
        assertTrue(s.sumas.error(s.sumas.ingenua) > s.sumas.error(s.sumas.neumaier))
    }

    @Test
    fun `el formulario guarda y restaura todos sus campos`() {
        val e = EntradaComaFlotante(OperacionComaFlotante.FORMULAS, "a", "b", "c", "d", "e", "f", "g", "h", "i", false, "j", "k")
        assertEquals(e, Formularios.COMA_FLOTANTE.restaurar(Formularios.COMA_FLOTANTE.guardar(e)))
    }
}
