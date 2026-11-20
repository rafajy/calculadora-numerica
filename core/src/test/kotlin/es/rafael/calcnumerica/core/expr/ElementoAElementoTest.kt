package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25A (PH02): operaciones elemento a elemento y rangos. Validación del fichero: sin([0, pi/2]) = [0, 1]; (1:5).^2 = [1, 4, 9, 16, 25];
 * 0:0.1:0.3 contiene 0,3 exacto; tamaños incompatibles dan un error que los nombra. Más: la difusión de escalares, las funciones de dos argumentos,
 * las matrices, map y filter, los rangos decrecientes y vacíos, y que el compilador real sigue siendo escalar.
 */
class ElementoAElementoTest {
    private fun valor(texto: String, i: Interprete = Interprete()): Valor {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r.valor
    }

    private fun vector(texto: String, i: Interprete = Interprete()): DoubleArray = assertIs<Valor.Vector>(valor(texto, i), texto).aArray()

    private fun error(texto: String): String {
        val r = Interprete().ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    @Test
    fun `los ejemplos del fichero`() {
        assertContentEquals(doubleArrayOf(0.0, 1.0), vector("sin([0, pi/2])"))
        assertContentEquals(doubleArrayOf(1.0, 4.0, 9.0, 16.0, 25.0), vector("(1:5).^2"))
        val r = vector("0:0.1:0.3")
        assertEquals(4, r.size)
        assertEquals(0.3, r[3], 0.0) // exacto: no 0,30000000000000004
        assertEquals(0.1, r[1], 0.0)
        assertEquals(0.2, r[2], 0.0)
        assertTrue("3" in error("[1, 2, 3] + [1, 2]") && "2" in error("[1, 2, 3] + [1, 2]"))
        val m = error("[1, 2, 3] .* [1, 2]")
        assertTrue("tamaños" in m && "3" in m && "2" in m, m)
    }

    @Test
    fun `difusion de escalares`() {
        assertContentEquals(doubleArrayOf(3.0, 4.0), vector("[1, 2] + 2"))
        assertContentEquals(doubleArrayOf(1.0, 0.0), vector("2 - [1, 2]"))
        assertContentEquals(doubleArrayOf(-1.0, 0.0), vector("[1, 2] - 2"))
        assertContentEquals(doubleArrayOf(2.0, 1.0), vector("2 / [1, 2]"))
        assertContentEquals(doubleArrayOf(0.5, 1.0), vector("[1, 2] / 2"))
        assertEquals(Valor.Matriz(2, 2, doubleArrayOf(11.0, 12.0, 13.0, 14.0)), valor("[[1,2],[3,4]] + 10"))
        assertContentEquals(doubleArrayOf(1.0, 4.0, 9.0), vector("[1, 2, 3] .* [1, 2, 3]"))
        assertContentEquals(doubleArrayOf(1.0, 1.0, 1.0), vector("[1, 2, 3] ./ [1, 2, 3]"))
        assertContentEquals(doubleArrayOf(2.0, 4.0, 8.0), vector("2 .^ [1, 2, 3]"))
        assertContentEquals(doubleArrayOf(1.0, 8.0), vector("[1, 2] .^ 3"))
        assertEquals(Valor.Matriz(2, 2, doubleArrayOf(1.0, 4.0, 9.0, 16.0)), valor("[[1,2],[3,4]] .* [[1,2],[3,4]]"))
        // el producto de matrices sigue siendo el de matrices, y A^2 la potencia de matriz
        assertEquals(Valor.Matriz(2, 2, doubleArrayOf(7.0, 10.0, 15.0, 22.0)), valor("[[1,2],[3,4]]^2"))
        assertEquals(Valor.Matriz(2, 2, doubleArrayOf(1.0, 4.0, 9.0, 16.0)), valor("[[1,2],[3,4]].^2"))
        // escalares: los operadores con punto son los de siempre
        assertEquals(Valor.Escalar(6.0), valor("2 .* 3").let { (it as Valor.Escalar).copy(exacto = null) })
    }

    @Test
    fun `funciones aplicadas a cada elemento`() {
        assertContentEquals(doubleArrayOf(1.0, 2.0, 3.0), vector("sqrt([1, 4, 9])"))
        // los elementos de un vector son doubles sin etiqueta exacta: cos(π/2) da 6,1e-17, como cos(1.5707963267948966)
        vector("cos([0, pi/2, pi])").zip(doubleArrayOf(1.0, 0.0, -1.0)).forEach { (r, e) -> assertEquals(e, r, 1e-16) }
        assertEquals(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0)), valor("abs([[-1, 2], [-3, 4]])"))
        assertContentEquals(doubleArrayOf(1.0, 2.0, 6.0), vector("fact([1, 2, 3])"))
        // dos argumentos: vector con escalar y vector con vector del mismo tamaño
        assertContentEquals(doubleArrayOf(1.0, 0.0, 2.0), vector("mod([4, 3, 5], 3)"))
        assertContentEquals(doubleArrayOf(5.0, 13.0), vector("hypot([3, 5], [4, 12])"))
        assertContentEquals(doubleArrayOf(PI / 4, PI / 4), vector("atan2([1, 2], [1, 2])"))
        // max/min y sum de un vector siguen siendo reducciones
        assertEquals(Valor.Escalar(3.0), valor("max([1, 3, 2])"))
        // un elemento que no es real: error claro
        assertTrue("complej" in error("sqrt([4, -1])"), error("sqrt([4, -1])"))
        assertTrue("2" in error("ln([1, 0])"), error("ln([1, 0])")) // dice qué elemento
        // con una función del usuario también: f(x) = x^2 + 1 da error (^ con un vector) y f(x) = x.^2 + 1 funciona
        val i = Interprete()
        valor("f(x) = x.^2 + 1", i)
        assertContentEquals(doubleArrayOf(2.0, 5.0), vector("f([1, 2])", i))
        assertTrue(".^" in error("[1, 2]^2"))
    }

    @Test
    fun `rangos`() {
        assertContentEquals(doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0), vector("1:5"))
        assertContentEquals(doubleArrayOf(5.0, 3.0, 1.0), vector("5:-2:1"))
        assertContentEquals(doubleArrayOf(0.0, 0.25, 0.5, 0.75, 1.0), vector("0:0.25:1"))
        // 1:n+1 es 1:(n+1): el rango tiene menos prioridad que la suma
        assertContentEquals(doubleArrayOf(1.0, 2.0, 3.0), vector("n = 2; 1:n+1"))
        // si el paso no llega exactamente al final, el último es el anterior
        assertContentEquals(doubleArrayOf(0.0, 0.4, 0.8), vector("0:0.4:1"))
        // la función equivalente
        assertContentEquals(vector("0:0.1:0.3"), vector("range(0, 0.3, 0.1)"))
        assertContentEquals(doubleArrayOf(1.0, 2.0, 3.0), vector("range(1, 3)"))
        // un rango por un número y operado
        assertEquals(385.0, (valor("dot(1:10, 1:10)") as Valor.Escalar).valor)
        assertTrue("paso" in error("1:0:5"))
        assertTrue("paso" in error("1:-1:5")) // el paso debe ir hacia el final
        assertTrue("como mucho" in error("1:1e9"))
        assertTrue("vector" in error("[1,2]:3") || "número" in error("[1,2]:3"))
    }

    @Test
    fun `map y filter`() {
        assertContentEquals(doubleArrayOf(1.0, 4.0, 9.0), vector("map(k^2, k, [1, 2, 3])"))
        assertContentEquals(doubleArrayOf(2.0, 4.0), vector("filter(mod(k, 2) == 0, k, 1:5)"))
        assertContentEquals(doubleArrayOf(3.0, 4.0, 5.0), vector("filter(k > 2, k, 1:5)"))
        // el índice es local: no pisa una variable
        val i = Interprete()
        valor("k = 10", i)
        assertContentEquals(doubleArrayOf(2.0, 3.0), vector("map(k + 1, k, [1, 2])", i))
        assertEquals(10.0, (valor("k", i) as Valor.Escalar).valor)
        // map que no da un número: error con el elemento
        assertTrue("número" in error("map([k, k], k, [1, 2])") || "escalar" in error("map([k, k], k, [1, 2])"))
        // filter que no deja nada: un vector vacío no existe; error claro
        assertTrue("ningún" in error("filter(k > 10, k, 1:5)"))
    }

    @Test
    fun `el compilador real sigue siendo escalar`() {
        val c = CompiladorReal.compilar("x .* 2 + x .^ 2", listOf("x"), Contexto())
        assertIs<Analizado.Ok<FuncionReal>>(c)
        assertEquals(15.0, c.valor.evaluar(3.0))
        assertTrue(sqrt(4.0) == 2.0)
    }
}
