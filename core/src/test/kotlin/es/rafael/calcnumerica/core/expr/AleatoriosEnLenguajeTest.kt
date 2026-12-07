package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Fase 19F: rand, randn, randi y seed en la calculadora (reproducibles con seed) y su rechazo en gráficas y métodos. */
class AleatoriosEnLenguajeTest {
    private fun valor(texto: String, i: Interprete = Interprete()): Valor {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r.valor
    }

    private fun numero(texto: String, i: Interprete = Interprete()): Double = (valor(texto, i) as Valor.Escalar).valor

    private fun error(texto: String, i: Interprete = Interprete()): String {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    @Test
    fun `seed fija la secuencia y es la del generador SplitMix64`() {
        val i = Interprete()
        assertEquals(7.0, numero("seed(7)", i))
        val a = numero("rand()", i)
        val b = numero("rand()", i)
        assertNotEquals(a, b)
        val r = Rng(7)
        assertEquals(r.siguienteDouble(), a)
        assertEquals(r.siguienteDouble(), b)
        // otra vez la misma semilla, los mismos números (también en otra sesión)
        val j = Interprete()
        numero("seed(7)", j)
        assertEquals(a, numero("rand()", j))
        assertEquals(b, numero("rand()", j))
        // varias sentencias en una línea
        assertEquals(a, numero("seed(7); rand()"))
        // randn y randi también
        val n1 = numero("seed(3); randn()")
        assertEquals(Rng(3).siguienteNormal(), n1)
        assertEquals(numero("seed(3); randi(1, 6)"), numero("seed(3); randi(1, 6)"))
    }

    @Test
    fun `los valores tienen la distribucion y el tipo pedidos`() {
        val i = Interprete()
        numero("seed(19)", i)
        val v = assertIs<Valor.Vector>(valor("rand(1000)", i))
        assertEquals(1000, v.tamano)
        assertTrue(v.aArray().all { it >= 0 && it < 1 })
        assertEquals(0.5, v.aArray().average(), 0.03)
        val normales = (1..2000).map { numero("randn(10, 2)", i) }
        assertEquals(10.0, normales.average(), 0.15)
        val m = normales.average()
        assertEquals(2.0, sqrt(normales.sumOf { (it - m) * (it - m) } / 1999), 0.1)
        val dados = (1..3000).map { numero("randi(1, 6)", i) }
        assertTrue(dados.all { it == floor(it) && it in 1.0..6.0 })
        assertEquals((1..6).map { it.toDouble() }.toSet(), dados.toSet())
        assertEquals(3.5, dados.average(), 0.1)
        assertEquals(-2.0, numero("randi(-2, -2)", i))
        assertEquals(5.0, numero("randn(5, 0)", i))
        // se combinan con lo demás: la media de 10⁴ uniformes, una suma de dados, un vector desplazado
        assertEquals(0.5, numero("mean(rand(10000))", i), 0.02)
        val suma = numero("sum(randi(1, 6), k, 1, 100)", i)
        assertTrue(suma in 100.0..600.0 && suma == floor(suma))
        assertIs<Valor.Vector>(valor("2*rand(3) - [1, 1, 1]", i))
    }

    @Test
    fun `cada llamada es un sorteo nuevo, tambien dentro de una funcion`() {
        val i = Interprete()
        numero("seed(1)", i)
        assertNotEquals(0.0, numero("rand() - rand()", i))
        valor("f(t) = t + rand()", i)
        // la misma llamada f(1) dos veces en una sentencia: dos sorteos (no se memoriza)
        assertNotEquals(0.0, numero("f(1) - f(1)", i))
        valor("g(t) = t^2", i)
        assertEquals(0.0, numero("g(3) - g(3)", i))
    }

    @Test
    fun `una variable guarda el numero sorteado y no vuelve a sortear`() {
        val i = Interprete()
        numero("seed(5)", i)
        val x = numero("x = rand()", i)
        assertEquals(x, numero("x", i))
        assertEquals(0.0, numero("x - x", i))
        assertEquals(2 * x, numero("2x", i))
        // también si el sorteo es indirecto (una función que usa rand) o es seed
        valor("f(t) = t + rand()", i)
        val y = numero("y = f(0)", i)
        assertEquals(y, numero("y", i))
        numero("s = seed(11)", i)
        val tras = numero("rand()", i)
        numero("s", i) // usar s no vuelve a fijar la semilla
        assertNotEquals(tras, numero("rand()", i))
        // una variable sin azar sigue viva
        numero("a = 2", i)
        numero("b = a + 1", i)
        numero("a = 5", i)
        assertEquals(6.0, numero("b", i))
    }

    @Test
    fun `errores claros en espanol`() {
        val casos = mapOf(
            "rand(0)" to "entero", "rand(2.5)" to "entero", "rand(2000000)" to "1000000", "rand([1, 2])" to "número",
            "randn(1)" to "randn(μ, σ)", "randn(0, -1)" to "σ", "randi(3, 1)" to "a ≤ b", "randi(1.5, 3)" to "entero",
            "randi(1, 1e17)" to "2⁵³", "seed(0.5)" to "entero", "seed(i)" to "número", "rand(1, 2)" to "argumento",
        )
        for ((texto, clave) in casos) {
            val m = error(texto)
            assertTrue(clave in m, "«$texto»: «$m» debería decir «$clave»")
        }
        // los nombres quedan reservados
        assertTrue("reservado" in error("rand = 3"), error("rand = 3"))
        assertTrue("paréntesis" in error("rand"), error("rand"))
    }

    @Test
    fun `no valen en graficas, en metodos ni en solve, integral o deriv`() {
        val contexto = Contexto()
        for (texto in listOf("x + rand()", "randn(0, x)", "randi(1, 6) * x", "seed(1) + x")) {
            val r = CompiladorReal.compilar(texto, listOf("x"), contexto)
            val e = assertIs<Analizado.Error>(r, texto)
            assertTrue("aleatori" in e.error.mensaje, e.error.mensaje)
        }
        // a través de una función del usuario
        val i = Interprete()
        valor("f(t) = t + rand()", i)
        val r = CompiladorReal.compilar("f(x)^2", listOf("x"), i.contexto)
        assertTrue("aleatori" in (r as Analizado.Error).error.mensaje)
        // los métodos de la calculadora (cada evaluación daría otro valor)
        for (texto in listOf("integral(rand()*x, x, 0, 1)", "solve(x - rand(), x, 0, 1)", "deriv(f(x), x, 1)")) {
            assertTrue("aleatori" in error(texto, i), error(texto, i))
        }
        // sum sí (sumar sorteos es legítimo)
        assertTrue(numero("seed(2); sum(rand(), k, 1, 10)", i) in 0.0..10.0)
        // no son analíticas (no valen para el paso complejo)
        val informe = (Analiticidad.analizar("rand() + x", listOf("x")) as Analizado.Ok).valor
        assertTrue("rand" in informe.noAnaliticas)
    }

    @Test
    fun `sin seed cada sesion empieza con otra semilla`() {
        val vistos = (1..5).map { numero("rand()") }.toSet()
        assertTrue(vistos.size == 5, vistos.toString())
        // y con seed vuelve a ser reproducible
        val v1 = (valor("seed(123); rand(5)") as Valor.Vector).aArray()
        val v2 = (valor("seed(123); rand(5)") as Valor.Vector).aArray()
        assertTrue(v1.contentEquals(v2))
        assertTrue(abs(v1[0] - Rng(123).siguienteDouble()) == 0.0)
    }
}
