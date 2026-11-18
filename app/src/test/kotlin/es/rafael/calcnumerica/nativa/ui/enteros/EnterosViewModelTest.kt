package es.rafael.calcnumerica.nativa.ui.enteros

import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.numtheory.MetodoFactor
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
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Módulo «Números enteros» (fase 21C): las cuatro operaciones, los errores de cada campo, guardar y el formulario. */
@OptIn(ExperimentalCoroutinesApi::class)
class EnterosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val DOS = BigInteger.valueOf(2)
    private val ctx get() = ContextoLimitado(Limites.Predeterminados)
    private fun calcular(e: EntradaEnteros) = InterpreteEnteros.calcular(e, Contexto(), ctx)
    private fun error(e: EntradaEnteros) = assertIs<SalidaEnteros.ErrorEntrada>(calcular(e))

    @Test
    fun `factorizar - 600851475143 por defecto y 2 a la 67 menos 1 paso a paso`() {
        val f = assertIs<SalidaEnteros.Factores>(calcular(EntradaEnteros()))
        assertEquals(listOf(71L, 839L, 1471L, 6857L), f.factorizacion.factores.map { it.primo.toLong() })
        // 71, 839 y 1471 por división; queda 6857 < 1471², que Miller–Rabin declara primo
        assertEquals(listOf(MetodoFactor.DIVISION, MetodoFactor.DIVISION, MetodoFactor.DIVISION, MetodoFactor.PRIMO), f.factorizacion.pasos.map { it.metodo })
        val m67 = assertIs<SalidaEnteros.Factores>(calcular(EntradaEnteros(n = "2^67 - 1")))
        assertEquals(listOf(BigInteger("193707721"), BigInteger("761838257287")), m67.factorizacion.factores.map { it.primo })
        assertEquals(MetodoFactor.RHO, m67.factorizacion.pasos[0].metodo)
        // como variable: la matriz [primo, exponente]
        val v = assertIs<Valor.Matriz>(InterpreteEnteros.comoValor(f))
        assertEquals(listOf(71.0, 1.0, 839.0, 1.0, 1471.0, 1.0, 6857.0, 1.0), (0 until 8).map { v[it / 2, it % 2] })
        // un negativo lleva [−1, 1]; un primo de 127 bits no cabe en un double: no se ofrece guardar
        val neg = assertIs<SalidaEnteros.Factores>(calcular(EntradaEnteros(n = "-12")))
        assertEquals(listOf(-1.0, 1.0, 2.0, 2.0, 3.0, 1.0), assertIs<Valor.Matriz>(InterpreteEnteros.comoValor(neg)).let { m -> (0 until 6).map { m[it / 2, it % 2] } })
        assertNull(InterpreteEnteros.comoValor(calcular(EntradaEnteros(n = "2^127 - 1"))))
    }

    @Test
    fun `cada campo con error se senala con su motivo`() {
        assertEquals(Motivo.Falta, error(EntradaEnteros(n = " ")).motivo)
        val e = error(EntradaEnteros(n = "12 + x"))
        assertEquals(CampoEnteros.N, e.campo)
        assertTrue((e.motivo as Motivo.Texto).mensaje.startsWith("carácter 6"), e.motivo.toString())
        assertEquals(CampoEnteros.N, error(EntradaEnteros(n = "0")).campo)
        assertEquals(CampoEnteros.B, error(EntradaEnteros(operacion = OperacionEnteros.EUCLIDES, a = "0", b = "0")).campo)
        assertEquals(CampoEnteros.TERMINOS, error(EntradaEnteros(operacion = OperacionEnteros.FRACCION, terminos = "0")).campo)
        assertEquals(CampoEnteros.X, error(EntradaEnteros(operacion = OperacionEnteros.FRACCION, x = "q + 1")).campo)
        assertEquals(CampoEnteros.DE_BASE, error(EntradaEnteros(operacion = OperacionEnteros.BASES, deBase = "37")).campo)
        assertEquals(CampoEnteros.NUMERO, error(EntradaEnteros(operacion = OperacionEnteros.BASES, numero = "102", deBase = "2")).campo)
    }

    @Test
    fun `Euclides fila a fila y Bezout`() {
        val s = assertIs<SalidaEnteros.Euclides>(calcular(EntradaEnteros(operacion = OperacionEnteros.EUCLIDES, a = "240", b = "46")))
        assertEquals(DOS, s.mcd)
        assertEquals(5, s.filas.size)
        assertEquals(DOS, BigInteger.valueOf(240) * s.s + BigInteger.valueOf(46) * s.t)
        assertEquals(listOf(2.0, -9.0, 47.0), assertIs<Valor.Vector>(InterpreteEnteros.comoValor(s)).aArray().toList())
        // con b = 0 no hay divisiones: mcd(a, 0) = |a|
        val c = assertIs<SalidaEnteros.Euclides>(calcular(EntradaEnteros(operacion = OperacionEnteros.EUCLIDES, a = "-12", b = "0")))
        assertEquals(BigInteger.valueOf(12), c.mcd)
        assertEquals(BigInteger.valueOf(12), BigInteger.valueOf(-12) * c.s)
    }

    @Test
    fun `fraccion continua - exacta con una fraccion o un decimal y del double con pi`() {
        val r = assertIs<SalidaEnteros.FraccionContinua>(calcular(EntradaEnteros(operacion = OperacionEnteros.FRACCION, x = "415/93")))
        assertEquals(listOf(4L, 2L, 6L, 7L), r.convergentes.map { it.termino.toLong() })
        assertTrue(r.completa)
        assertTrue(!r.desdeDouble)
        // con la división del teclado ABC es la misma fracción exacta: 355÷113 = [3; 7, 16]
        val abc = assertIs<SalidaEnteros.FraccionContinua>(calcular(EntradaEnteros(operacion = OperacionEnteros.FRACCION, x = "355÷113")))
        assertEquals(listOf(3L, 7L, 16L), abc.convergentes.map { it.termino.toLong() })
        assertTrue(abc.completa && !abc.desdeDouble)
        val d = assertIs<SalidaEnteros.FraccionContinua>(calcular(EntradaEnteros(operacion = OperacionEnteros.FRACCION, x = "0.1")))
        assertEquals(listOf(0L, 10L), d.convergentes.map { it.termino.toLong() })
        val pi = assertIs<SalidaEnteros.FraccionContinua>(calcular(EntradaEnteros(operacion = OperacionEnteros.FRACCION, x = "pi", terminos = "5")))
        assertTrue(pi.desdeDouble)
        assertTrue(!pi.completa)
        assertEquals(listOf("3/1", "22/7", "333/106", "355/113", "103993/33102"), pi.convergentes.map { "${it.p}/${it.q}" })
        val t = assertIs<Valor.Tabla>(InterpreteEnteros.comoValor(pi))
        assertEquals(listOf("k", "a", "p", "q"), t.columnas)
    }

    @Test
    fun `bases - 255 en binario, ff en hexadecimal y el entero exacto al guardar`() {
        val b = assertIs<SalidaEnteros.EnBases>(calcular(EntradaEnteros(operacion = OperacionEnteros.BASES, numero = "255", deBase = "10", aBase = "2")))
        assertEquals("11111111", b.texto)
        assertEquals(listOf(2 to "11111111", 8 to "377", 10 to "255", 16 to "ff"), b.otras)
        val h = assertIs<SalidaEnteros.EnBases>(calcular(EntradaEnteros(operacion = OperacionEnteros.BASES, numero = "7fff ffff ffff ffff", deBase = "16", aBase = "10")))
        assertEquals("9223372036854775807", h.texto)
        val v = assertIs<Valor.Escalar>(InterpreteEnteros.comoValor(h))
        assertEquals(Exacto.Racional(Long.MAX_VALUE, 1), v.exacto)
        assertNull(InterpreteEnteros.comoValor(calcular(EntradaEnteros(operacion = OperacionEnteros.BASES, numero = "1" + "0".repeat(70), deBase = "2", aBase = "10"))))
    }

    @Test
    fun `la factorizacion se puede cancelar`() {
        var n = 0
        val cancelado = ContextoLimitado(Limites.Predeterminados, cancelado = { ++n > 3 })
        assertFailsWith<InterrupcionCalculo> { InterpreteEnteros.calcular(EntradaEnteros(n = "2^128 + 1"), Contexto(), cancelado) }
    }

    @Test
    fun `el ViewModel calcula, pone el ejemplo y guarda en una variable`() = runBlocking {
        val sesion = SesionCalculo()
        val vm = EnterosViewModel(sesion)
        vm.ejemplo()
        assertEquals("2^67 - 1", vm.estado.value.entrada.n)
        vm.calcular()
        val s = assertIs<SalidaEnteros.Factores>(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida != SalidaEnteros.Nada }.salida })
        assertEquals(2, s.factorizacion.factores.size)
        assertEquals("F", vm.nombreSugerido())
        vm.cambiar(vm.estado.value.entrada.copy(operacion = OperacionEnteros.BASES))
        vm.ejemplo()
        vm.calcular()
        val b = assertIs<SalidaEnteros.EnBases>(withTimeout(60_000) { vm.estado.first { !it.enCurso && it.salida is SalidaEnteros.EnBases }.salida })
        var error: Any? = "sin llamar"
        vm.guardarComoVariable("n255", InterpreteEnteros.comoValor(b)!!, { error = it })
        withTimeout(10_000) { while (error == "sin llamar") kotlinx.coroutines.delay(10) }
        assertNull(error)
        assertEquals(255.0, (sesion.interprete.ejecutar("n255") as es.rafael.calcnumerica.core.common.Resultado.Exito).valor.let { (it as Valor.Escalar).valor })
    }

    @Test
    fun `el formulario guarda y restaura todos sus campos`() {
        val e = EntradaEnteros(OperacionEnteros.BASES, "2^61-1", "12", "18", "sqrt(2)", "7", "ff", "16", "36")
        assertEquals(e, Formularios.ENTEROS.restaurar(Formularios.ENTEROS.guardar(e)))
    }
}
