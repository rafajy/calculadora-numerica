package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 21C: las funciones de teoría de números en el lenguaje. Referencias del plan: 600851475143 = 71·839·1471·6857, 2⁶¹ − 1 es primo,
 * modinv(3, 11) = 4, crt → 23, φ(36) = 12, √2 = [1; 2, 2, 2…], rat(pi, 1000) = 355/113 y rat(0.1 + 0.2) = 3/10.
 */
class EnterosEnLenguajeTest {
    private fun exito(texto: String, i: Interprete = Interprete()): Resultado.Exito<Valor> {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r
    }

    private fun escalar(texto: String): Valor.Escalar = assertIs<Valor.Escalar>(exito(texto).valor)
    private fun valor(texto: String): Double = escalar(texto).valor
    private fun vector(texto: String): List<Double> = assertIs<Valor.Vector>(exito(texto).valor).aArray().toList()

    private fun error(texto: String): String {
        val r = Interprete().ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    private fun compilar(texto: String, vararg variables: String): FuncionReal =
        (CompiladorReal.compilar(texto, variables.toList(), Contexto()) as Analizado.Ok).valor

    @Test
    fun `mcd, mcm y Bezout`() {
        assertEquals(6.0, valor("gcd(12, 18)"))
        assertEquals(4.0, valor("gcd(8, 12, 20)"))
        assertEquals(36.0, valor("lcm(12, 18)"))
        assertEquals(60.0, valor("lcm(3, 4, 5)"))
        assertEquals(listOf(2.0, -9.0, 47.0), vector("egcd(240, 46)"))
        assertContains(error("lcm(9223372036854775807, 9223372036854775806)"), "supera 2⁶³ − 1")
    }

    @Test
    fun `primos - 2 a la 61 menos 1 es primo y se ve entero aunque pase de 2 a la 53`() {
        assertEquals(1.0, valor("isprime(2^61-1)"))
        assertEquals(0.0, valor("isprime(2^61+1)"))
        assertEquals(0.0, valor("isprime(1)"))
        assertEquals(1.0, valor("isprime(9223372036854775783)"))
        val p = escalar("nextprime(2^61)")
        assertEquals(Exacto.Racional(java.math.BigInteger.ONE.shiftLeft(61).nextProbablePrime().toLong(), 1), p.exacto)
        assertEquals(11.0, valor("nextprime(7)"))
        assertContains(error("nextprime(9223372036854775783)"), "no cabe")
    }

    @Test
    fun `los enteros deben ser exactos - 1e19 y 2,5 dan un error que lo explica`() {
        assertContains(error("isprime(1e19)"), "no es un entero exacto")
        assertContains(error("isprime(sqrt(1e40))"), "no es un entero exacto") // 1e20 calculado: un double sin etiqueta
        assertContains(error("isprime(2.0^60 + 0.5)"), "2305843009213693953/2 no lo es") // con etiqueta exacta: se sabe que no es entero
        assertContains(error("gcd(2.5, 1)"), "necesita números enteros")
        assertContains(error("gcd(1/3, 1)"), "1/3 no lo es")
        assertContains(error("isprime(i)"), "enteros (reales)")
        assertContains(error("isprime([1, 2])"), "no un vector")
        // un double entero menor que 2⁵³ vale aunque no lleve etiqueta
        assertEquals(1.0, valor("isprime(sqrt(49))"))
        assertEquals(1.0, valor("isprime(1e15 + 37)"))
    }

    @Test
    fun `factor, divisors y totient`() {
        val f = assertIs<Valor.Matriz>(exito("factor(600851475143)").valor)
        assertEquals(4, f.filas)
        assertEquals(listOf(71.0, 839.0, 1471.0, 6857.0), (0 until 4).map { f[it, 0] })
        assertEquals(listOf(1.0, 1.0, 1.0, 1.0), (0 until 4).map { f[it, 1] })
        val g = assertIs<Valor.Matriz>(exito("factor(-360)").valor)
        assertEquals(listOf(-1.0, 1.0, 2.0, 3.0, 3.0, 2.0, 5.0, 1.0), (0 until 8).map { g[it / 2, it % 2] })
        assertContains(error("factor(1)"), "producto vacío")
        assertContains(error("factor(0)"), "0 no tiene factorización")
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0, 6.0, 12.0), vector("divisors(12)"))
        assertEquals(12.0, valor("totient(36)"))
        assertContains(error("totient(0)"), "n ≥ 1")
        // la factorización se recompone en la calculadora: prod(F[:,1].^F[:,2])
        assertEquals(600851475143.0, valor("71*839*1471*6857"))
    }

    @Test
    fun `aritmetica modular y resto chino`() {
        assertEquals(4.0, valor("modinv(3, 11)"))
        assertContains(error("modinv(2, 4)"), "mcd(2, 4) = 2")
        assertEquals(24.0, valor("modpow(2, 10, 1000)"))
        assertEquals(4.0, valor("modpow(3, -1, 11)"))
        assertEquals(Exacto.Racional(16, 1), escalar("modpow(2, 2^62, 2^61-1)").exacto) // 2⁶¹ ≡ 1 (mod M61): 2^(2⁶² mod 61) = 2⁴
        assertContains(error("modpow(2, 3, 0)"), "módulo debe ser un entero positivo")
        assertEquals(23.0, valor("crt([2, 3, 2], [3, 5, 7])"))
        assertEquals(10.0, valor("crt([2, 4], [4, 6])"))
        val e = error("crt([1, 2], [4, 6])")
        assertContains(e, "no tiene solución")
        assertContains(e, "mcd = 2")
        assertContains(error("crt([1, 2, 3], [4, 5])"), "3 restos y 2 módulos")
    }

    @Test
    fun `fracciones continuas y rat`() {
        assertEquals(listOf(1.0, 2.0, 2.0, 2.0, 2.0), vector("cf(sqrt(2), 5)"))
        assertEquals(listOf(3.0, 7.0, 15.0, 1.0, 292.0), vector("cf(pi, 5)"))
        assertEquals(listOf(0.0, 10.0), vector("cf(0.1)"), "0.1 escrito es 1/10 exacto")
        assertEquals(listOf(4.0, 2.0, 6.0, 7.0), vector("cf(415/93)"))
        val r = escalar("rat(pi, 1000)")
        assertEquals(Exacto.Racional(355, 113), r.exacto)
        assertEquals(355.0 / 113.0, r.valor)
        val t = escalar("rat(0.1 + 0.2)")
        assertEquals(Exacto.Racional(3, 10), t.exacto)
        assertEquals(0.3, t.valor)
        // rat avisa si la fracción no reproduce x
        val aviso = exito("rat(pi, 1000)").avisos.joinToString { it.mensaje }
        assertContains(aviso, "355/113 es una aproximación")
        assertTrue(exito("rat(0.1 + 0.2)").avisos.isEmpty())
        assertContains(error("cf(pi, 0)"), "de 1 a 1000")
    }

    @Test
    fun `bits`() {
        assertEquals(8.0, valor("band(12, 10)"))
        assertEquals(14.0, valor("bor(12, 10)"))
        assertEquals(6.0, valor("bxor(12, 10)"))
        assertEquals(Exacto.Racional(1L shl 62, 1), escalar("shl(1, 62)").exacto)
        assertContains(error("shl(1, 63)"), "no cabe")
        assertEquals(-4.0, valor("shr(-8, 1)"))
        assertContains(error("shr(8, 64)"), "de 0 a 63")
    }

    @Test
    fun `compiladas para graficos y metodos - NaN fuera de los enteros`() {
        val primo = compilar("isprime(x)", "x")
        assertEquals(1.0, primo.evaluar(7.0))
        assertEquals(0.0, primo.evaluar(8.0))
        assertTrue(primo.evaluar(7.5).isNaN())
        assertEquals(2.0, compilar("gcd(x, 6)", "x").evaluar(4.0))
        assertEquals(355.0 / 113.0, compilar("rat(x, 1000)", "x").evaluar(Math.PI))
        assertEquals(12.0, compilar("totient(x)", "x").evaluar(36.0))
        assertTrue(compilar("modinv(x, 4)", "x").evaluar(2.0).isNaN())
        // las que devuelven vectores no son funciones reales
        assertIs<Analizado.Error>(CompiladorReal.compilar("factor(x)", listOf("x"), Contexto()))
    }

    @Test
    fun `con incertidumbre o unidades no tienen sentido`() {
        assertContains(error("gcd(12±1, 18)"), "solo tiene sentido con números enteros")
    }
}
