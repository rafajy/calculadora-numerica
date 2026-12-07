package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fase 19E: funciones de vectores y datos en la calculadora (`dot cross norm angle proj linspace cumsum diff trapz`). */
class VectoresEnLenguajeTest {
    private fun valor(texto: String, i: Interprete = Interprete()): Valor {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r.valor
    }

    private fun numero(texto: String, i: Interprete = Interprete()): Double = (valor(texto, i) as Valor.Escalar).valor
    private fun vector(texto: String, i: Interprete = Interprete()): DoubleArray = assertIs<Valor.Vector>(valor(texto, i), texto).aArray()

    private fun error(texto: String): String {
        val r = Interprete().ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    private fun lit(v: DoubleArray) = v.joinToString(", ", "[", "]") { "(" + it.toString().replace("E", "e") + ")" }

    private fun cerca(esperado: Double, real: Double, tolRel: Double, que: String) =
        assertTrue(abs(real - esperado) <= tolRel * abs(esperado), "$que: $real frente a $esperado")

    @Test
    fun `los ejemplos basicos`() {
        assertEquals(32.0, numero("dot([1, 2, 3], [4, 5, 6])"))
        assertContentEquals(doubleArrayOf(0.0, 0.0, 1.0), vector("cross([1, 0, 0], [0, 1, 0])"))
        assertContentEquals(doubleArrayOf(-3.0, 6.0, -3.0), vector("cross([1, 2, 3], [4, 5, 6])"))
        assertEquals(5.0, numero("norm([3, 4])"))
        assertEquals(7.0, numero("norm([3, -4], 1)"))
        assertEquals(4.0, numero("norm([3, -4], inf)"))
        assertEquals(5.0, numero("norm([3, -4], 2)"))
        assertEquals(PI / 2, numero("angle([1, 0], [0, 1])"))
        cerca(PI / 4, numero("angle([1, 1], [1, 0])"), 2.3e-16, "45°")
        assertEquals(PI, numero("angle([1, 2], [-2, -4])"))
        assertEquals(0.0, numero("angle([1, 2], [3, 6])"))
        assertContentEquals(doubleArrayOf(2.0, 0.0), vector("proj([2, 3], [5, 0])"))
        assertContentEquals(doubleArrayOf(0.0, 0.25, 0.5, 0.75, 1.0), vector("linspace(0, 1, 5)"))
        assertContentEquals(doubleArrayOf(1.0, 3.0, 6.0), vector("cumsum([1, 2, 3])"))
        assertContentEquals(doubleArrayOf(3.0, 5.0), vector("diff([1, 4, 9])"))
        assertEquals(4.0, numero("trapz([1, 2, 3])"))
        assertEquals(4.5, numero("trapz([0, 1, 3], [0, 1, 3])"), "∫₀³ x dx")
        // una matriz fila o columna vale como vector; con variables y Ans
        assertEquals(14.0, numero("dot([1; 2; 3], [1, 2, 3])"))
        val i = Interprete()
        valor("u = [1, 2, 2]", i)
        assertEquals(3.0, numero("norm(u)", i))
        assertEquals(9.0, numero("dot(u, u)", i))
        assertContentEquals(doubleArrayOf(1.0, 3.0, 5.0), vector("cumsum(u)", i))
        assertContentEquals(doubleArrayOf(2.0, 2.0), vector("diff(Ans)", i))
    }

    @Test
    fun `el angulo sigue el modo y es exacto en los casos notables`() {
        val i = Interprete()
        i.contexto.modoAngulo = ModoAngulo.GRADOS
        assertEquals(90.0, numero("angle([1, 0, 0], [0, 0, 5])", i))
        assertEquals(180.0, numero("angle([1, 1], [-1, -1])", i))
        assertEquals(0.0, numero("angle([2, 0], [7, 0])", i))
        cerca(45.0, numero("angle([1, 1], [0, 1])", i), 4e-16, "45° en grados")
        cerca(60.0, numero("angle([1, 0], [1, sqrt(3)])", i), 4e-16, "60° en grados")
        // sin(angle) en grados se entiende con el mismo modo
        assertEquals(1.0, numero("sin(angle([1, 0], [0, 1]))", i))
        // ángulos muy pequeños: sin la pérdida de acos(u·v/(|u||v|)), que daría 0
        cerca(1e-10, numero("angle([1, 0], [1, 1e-10])"), 1e-15, "ángulo diminuto")
        cerca(PI - 1e-10, numero("angle([1, 0], [-1, 1e-10])"), 1e-15, "casi opuestos")
    }

    @Test
    fun `identidades con vectores aleatorios en tres escalas`() {
        val azar = Random(19_050L)
        for (escala in doubleArrayOf(1.0, 1e-8, 1e8)) repeat(200) {
            val u = DoubleArray(3) { (azar.nextDouble() - 0.5) * escala }
            val v = DoubleArray(3) { (azar.nextDouble() - 0.5) * escala }
            val i = Interprete()
            valor("u = ${lit(u)}; v = ${lit(v)}", i)
            val w = vector("cross(u, v)", i)
            val nu = numero("norm(u)", i)
            val nv = numero("norm(v)", i)
            val nw = numero("norm(cross(u, v))", i)
            val d = numero("dot(u, v)", i)
            // u × v ⟂ u y ⟂ v
            assertTrue(abs(numero("dot(cross(u, v), u)", i)) <= 4e-16 * nw * nu, "u×v·u con escala $escala")
            assertTrue(abs(numero("dot(cross(u, v), v)", i)) <= 4e-16 * nw * nv, "u×v·v con escala $escala")
            // Lagrange: |u × v|² + (u·v)² = |u|²|v|²
            cerca(nu * nu * nv * nv, nw * nw + d * d, 1e-15, "Lagrange con escala $escala")
            assertEquals(nw, sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]), 4e-16 * nw)
            // ángulo: θ(u, v) + θ(u, −v) = π; |u||v|cos θ = u·v y |u||v|sin θ = |u × v|
            cerca(PI, numero("angle(u, v) + angle(u, -v)", i), 4e-16, "suplementarios")
            val t = numero("angle(u, v)", i)
            assertTrue(abs(nu * nv * kotlin.math.cos(t) - d) <= 1e-15 * nu * nv, "coseno con escala $escala")
            assertTrue(abs(nu * nv * kotlin.math.sin(t) - nw) <= 1e-15 * nu * nv, "seno con escala $escala")
            // proyección: u − proj(u, v) ⟂ v y proj es paralela a v
            assertTrue(abs(numero("dot(u - proj(u, v), v)", i)) <= 1e-15 * nu * nv, "residuo de la proyección con escala $escala")
            assertTrue(numero("norm(cross(proj(u, v), v))", i) <= 1e-15 * nu * nv, "proyección paralela con escala $escala")
            // las normas: ‖v‖∞ ≤ ‖v‖₂ ≤ ‖v‖₁
            assertTrue(numero("norm(v, inf)", i) <= nv && nv <= numero("norm(v, 1)", i))
        }
    }

    @Test
    fun `norm y dot sin desbordar ni perder cifras`() {
        cerca(1e200 * sqrt(2.0), numero("norm([1e200, 1e200])"), 2.3e-16, "componentes de 1e200")
        cerca(5e-200, numero("norm([3e-200, 4e-200])"), 2.3e-16, "componentes de 1e-200")
        cerca(sqrt(2.0) * 1e308, numero("norm([1e308, 1e308])"), 2.3e-16, "cerca del máximo")
        assertEquals(5e-320, numero("norm([3e-320, 4e-320])"), 1e-323)
        assertEquals(0.0, numero("norm([0, 0, 0])"))
        assertTrue("rango" in error("norm([1e308, 1e308], 1)"))
        // producto escalar compensado: sin la cancelación de una suma ingenua
        assertEquals(1.0, numero("dot([1e16, 1, -1e16], [1, 1, 1])"))
        assertEquals(2.0, numero("dot([1e300, 1, -1e300], [1, 2, 1])"))
        assertEquals(1e-16, numero("dot([1, 1e-16, -1], [1, 1, 1])"))
    }

    @Test
    fun `linspace con los extremos exactos`() {
        for ((a, b, n) in listOf(Triple(0.1, 0.7, 7), Triple(-3.3, 1e-9, 11), Triple(1e8, 1e8 + 1, 3), Triple(2.0, -5.5, 4), Triple(1e-300, 3e-300, 100))) {
            fun t(v: Double) = "(" + v.toString().replace("E", "e") + ")"
            val x = vector("linspace(${t(a)}, ${t(b)}, $n)")
            assertEquals(n, x.size)
            assertEquals(a, x.first(), "primer extremo")
            assertEquals(b, x.last(), "último extremo")
            val h = (b - a) / (n - 1)
            for (k in x.indices) assertTrue(abs(x[k] - (a + k * h)) <= 2 * Math.ulp(maxOf(abs(a), abs(b))), "x[$k] = ${x[k]}")
            for (k in 1 until x.size) assertTrue(if (b > a) x[k] > x[k - 1] else x[k] < x[k - 1], "monótona en $k")
        }
        // simétrica: el centro es 0 exacto y los extremos no desbordan
        assertContentEquals(doubleArrayOf(-1.0, -0.5, 0.0, 0.5, 1.0), vector("linspace(-1, 1, 5)"))
        assertContentEquals(doubleArrayOf(-1e308, 0.0, 1e308), vector("linspace(-1e308, 1e308, 3)"))
        assertContentEquals(doubleArrayOf(2.0, 2.0, 2.0), vector("linspace(2, 2, 3)"))
        assertEquals(2, vector("linspace(0, 1, 2)").size)
    }

    @Test
    fun `cumsum trapz y diff con suma compensada`() {
        assertEquals(1.0, vector("cumsum(" + lit(DoubleArray(10) { 0.1 }) + ")").last(), "diez veces 0,1")
        val i = Interprete()
        valor("x = linspace(0, 1, 10001)", i)
        // trapz es exacta en rectas (también con abscisas irregulares)
        cerca(3.5, numero("trapz(x, 3x + linspace(2, 2, 10001))", i), 4.5e-16, "recta en [0, 1]")
        assertEquals(2.0, numero("trapz(x, linspace(2, 2, 10001))", i), 4.5e-16, "10⁴ tramos constantes sin deriva")
        val xs = doubleArrayOf(-2.0, -1.7, -0.3, 0.0, 0.4, 1.9, 2.0, 3.25)
        val ys = DoubleArray(xs.size) { -1.5 * xs[it] + 0.25 }
        cerca(-1.5 * (3.25 * 3.25 - 4) / 2 + 0.25 * 5.25, numero("trapz(${lit(xs)}, ${lit(ys)})"), 4.5e-16, "recta con abscisas irregulares")
        // con paso 1: la de los extremos a medias
        assertEquals(0.5 * (1 + 4) + 2 + 3, numero("trapz([1, 2, 3, 4])"))
        // una función: error O(h²) = (b − a)h²/12·máx|f″|
        val s = DoubleArray(201) { Math.sin(PI * it / 200) }
        val integral = numero("trapz(linspace(0, pi, 201), ${lit(s)})")
        assertTrue(abs(integral - 2.0) in 1e-6..(PI * (PI / 200) * (PI / 200) / 12), "∫₀^π sin con 200 tramos: $integral")
        // diff y cumsum son inversas: diff(cumsum(v)) = v[2:]
        assertContentEquals(doubleArrayOf(2.0, 3.0, 4.0), vector("diff(cumsum([1, 2, 3, 4]))"))
        // escala 1e-8 y 1e8
        for (e in doubleArrayOf(1e-8, 1e8)) {
            val k = e.toString().replace("E", "e")
            cerca(4.5 * e, numero("trapz([0, 1, 3], [0, 1, 3] * $k)"), 4.5e-16, "trapz con escala $k")
            cerca(4.5 * e * e, numero("trapz([0, 1, 3] * $k, [0, 1, 3] * $k)"), 4.5e-16, "trapz con x e y escalados $k")
            val d = vector("diff([1, 4, 9] * $k)")
            cerca(3 * e, d[0], 4.5e-16, "diff con escala $k")
            cerca(5 * e, d[1], 4.5e-16, "diff con escala $k")
        }
    }

    @Test
    fun `errores claros de tamano y de tipo`() {
        val casos = mapOf(
            "dot([1, 2], [1, 2, 3])" to "longitud", "cross([1, 2], [3, 4])" to "3 componentes", "norm([1, 2], 3)" to "1, 2 o inf",
            "angle([0, 0], [1, 1])" to "nulo", "proj([1, 2], [0, 0])" to "nulo", "diff([1])" to "al menos 2", "trapz([5])" to "al menos 2",
            "trapz([1, 2], [1, 2, 3])" to "longitud", "dot(2, 3)" to "vector", "norm([[1, 2], [3, 4]])" to "matnorm",
            "linspace(0, 1, 1)" to "al menos 2", "linspace(0, 1, 2.5)" to "entero", "linspace(0, 1, 1e7)" to "1000000",
            "linspace(0, [1, 2], 3)" to "número", "cumsum(3)" to "vector", "angle([1, 2], [1, 2, 3])" to "longitud",
            "dot([1, 2i], [1, 1])" to "complej",
        )
        for ((texto, clave) in casos) {
            val m = error(texto)
            assertTrue(clave in m, "«$texto»: «$m» debería decir «$clave»")
        }
        // un proyecto con una variable «inf» la usa como número (y el 2.º argumento de norm sigue siendo la p)
        val i = Interprete()
        valor("inf = 1", i)
        assertEquals(7.0, numero("norm([3, -4], inf)", i))
    }

    @Test
    fun `no son funciones reales de variable real`() {
        for (f in listOf("dot(x, x)", "norm(x)", "linspace(0, x, 3)", "trapz(x)")) {
            assertIs<Analizado.Error>(CompiladorReal.compilar(f, listOf("x")), f)
        }
        for (n in listOf("dot", "cross", "norm", "angle", "proj", "linspace", "cumsum", "diff", "trapz")) {
            assertTrue(n in Funciones.AMPLIACIONES, n)
            assertTrue(n in Analiticidad.DE_MATRICES, n)
        }
    }
}
