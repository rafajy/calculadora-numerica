package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SPEC §5: derivación de datos (CSV) por ajuste polinómico local. */
class DerivadaDatosTest {
    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    private fun derivar(x: DoubleArray, y: DoubleArray, orden: Int = 1, grado: Int = 2, ventana: Int = 5): Resultado<Valor.Tabla> =
        DerivadaDatos.derivar(x, y, orden, grado, ventana, ctx())

    private fun Resultado<Valor.Tabla>.tabla(): Valor.Tabla = assertIs<Resultado.Exito<Valor.Tabla>>(this, toString()).valor

    private fun malla(n: Int, a: Double, b: Double) = DoubleArray(n) { a + (b - a) * it / (n - 1) }

    @Test
    fun `un polinomio del grado del ajuste se deriva exacto en todos los puntos, bordes incluidos`() {
        val x = malla(21, -1.0, 2.0)
        val y = DoubleArray(21) { x[it] * x[it] * x[it] - 2 * x[it] }
        val t = derivar(x, y, 1, 3, 5).tabla()
        for (i in x.indices) assertEquals(3 * x[i] * x[i] - 2, t[i, 1], 1e-9, "x=${x[i]}")
        val t2 = derivar(x, y, 2, 3, 7).tabla()
        for (i in x.indices) assertEquals(6 * x[i], t2[i, 1], 1e-8, "x=${x[i]}")
    }

    @Test
    fun `la columna de abscisas se conserva y la tabla tiene cabeceras`() {
        val x = malla(11, 0.0, 1.0)
        val t = derivar(x, DoubleArray(11) { 2 * x[it] }).tabla()
        assertEquals(listOf("x", "f′(x)"), t.columnas)
        assertEquals(11, t.numFilas)
        for (i in x.indices) assertEquals(x[i], t[i, 0])
        assertEquals(listOf("x", "f″(x)"), derivar(x, DoubleArray(11) { x[it] * x[it] }, 2, 2, 5).tabla().columnas)
        assertEquals(listOf("x", "f‴(x)"), derivar(x, DoubleArray(11) { x[it] * x[it] * x[it] }, 3, 3, 7).tabla().columnas)
    }

    @Test
    fun `datos de seno sin ruido dan el coseno con error pequeno`() {
        val x = malla(51, 0.0, 5.0)
        val t = derivar(x, DoubleArray(51) { sin(x[it]) }, 1, 4, 7).tabla()
        // en los 3 puntos de cada borde la ventana es unilateral y el ajuste pierde alrededor de un orden de magnitud
        for (i in x.indices) assertEquals(cos(x[i]), t[i, 1], if (i < 3 || i > 47) 3e-4 else 5e-5, "x=${x[i]}")
    }

    @Test
    fun `con ruido el ajuste local es mucho mejor que la diferencia finita de dos puntos`() {
        val azar = Random(7)
        val x = malla(101, 0.0, 10.0)
        val y = DoubleArray(101) { sin(x[it]) + 0.01 * (2 * azar.nextDouble() - 1) }
        val t = derivar(x, y, 1, 3, 15).tabla()
        var errorAjuste = 0.0
        var errorDiferencia = 0.0
        for (i in 7 until 94) {
            errorAjuste += abs(t[i, 1] - cos(x[i]))
            errorDiferencia += abs((y[i + 1] - y[i - 1]) / (x[i + 1] - x[i - 1]) - cos(x[i]))
        }
        assertTrue(errorAjuste < errorDiferencia / 3, "ajuste $errorAjuste frente a diferencia finita $errorDiferencia")
        assertTrue(errorAjuste / 87 < 0.02, "error medio ${errorAjuste / 87}")
    }

    @Test
    fun `admite abscisas no equiespaciadas`() {
        val azar = Random(3)
        val x = DoubleArray(30) { it * 0.2 + 0.05 * azar.nextDouble() }
        val y = DoubleArray(30) { 4 * x[it] * x[it] - x[it] }
        val t = derivar(x, y, 1, 2, 5).tabla()
        for (i in x.indices) assertEquals(8 * x[i] - 1, t[i, 1], 1e-9)
    }

    @Test
    fun `con ventana igual a grado + 1 es la derivada del polinomio interpolante`() {
        val x = doubleArrayOf(0.0, 1.0, 3.0, 4.0)
        val y = doubleArrayOf(1.0, 2.0, 10.0, 17.0)
        val t = derivar(x, y, 1, 3, 4).tabla() // un único polinomio cúbico por los 4 puntos
        // p(x) = 1 + a x + b x² + c x³ con p(1)=2, p(3)=10, p(4)=17
        val a = DoubleArray(3)
        val m = arrayOf(doubleArrayOf(1.0, 1.0, 1.0), doubleArrayOf(3.0, 9.0, 27.0), doubleArrayOf(4.0, 16.0, 64.0))
        val rhs = doubleArrayOf(1.0, 9.0, 16.0)
        // resolución a mano por Cramer
        fun det(q: Array<DoubleArray>) = q[0][0] * (q[1][1] * q[2][2] - q[1][2] * q[2][1]) - q[0][1] * (q[1][0] * q[2][2] - q[1][2] * q[2][0]) + q[0][2] * (q[1][0] * q[2][1] - q[1][1] * q[2][0])
        val d = det(m)
        for (k in 0..2) {
            val mk = Array(3) { r -> DoubleArray(3) { c -> if (c == k) rhs[r] else m[r][c] } }
            a[k] = det(mk) / d
        }
        for (i in x.indices) assertEquals(a[0] + 2 * a[1] * x[i] + 3 * a[2] * x[i] * x[i], t[i, 1], 1e-10)
    }

    @Test
    fun `cumple el contrato comun con error estandar y comprobacion con otra ventana`() {
        val azar = Random(11)
        val x = malla(60, 0.0, 6.0)
        val y = DoubleArray(60) { sin(x[it]) + 0.02 * (2 * azar.nextDouble() - 1) }
        val e = assertIs<Resultado.Exito<Valor.Tabla>>(derivar(x, y, 1, 2, 9))
        assertEquals(MetodoId.DERIV_DATOS, e.metodo)
        assertNotNull(e.errorEstimado)
        assertTrue(e.errorEstimado.absoluto!! > 0.0)
        assertNotNull(e.comprobacion)
        assertTrue(e.evaluaciones > 0)
        // datos exactos: error estándar nulo y comprobación superada
        val exacto = assertIs<Resultado.Exito<Valor.Tabla>>(derivar(x, DoubleArray(60) { 2 * x[it] + 1 }, 1, 2, 5))
        assertTrue(exacto.comprobacion!!.superada)
    }

    @Test
    fun `valida los datos y los parametros`() {
        val x = malla(10, 0.0, 1.0)
        val y = DoubleArray(10) { it.toDouble() }
        fun invalido(r: Resultado<Valor.Tabla>, parte: String) {
            val e = assertIs<ErrorNumerico.ParametroInvalido>(assertIs<Resultado.Fallo>(r).error, parte)
            assertTrue(parte in (e.parametro + " " + e.motivo), "$parte: ${e.mensaje}")
        }
        invalido(derivar(x, y, 0, 2, 5), "orden")
        invalido(derivar(x, y, 5, 4, 7), "orden")
        invalido(derivar(x, y, 3, 2, 5), "grado") // orden > grado
        invalido(derivar(x, y, 1, 4, 4), "ventana") // ventana < grado + 1
        invalido(derivar(x, y, 1, 2, 12), "ventana") // más ventana que datos
        invalido(derivar(x, y, 1, 2, 4).let { if (it is Resultado.Exito) derivar(x, y, 1, 0, 4) else it }, "grado")
        invalido(derivar(x.copyOf(9), y.copyOf(9).also { }, 1, 2, 5).let { derivar(x, y.copyOf(9), 1, 2, 5) }, "datos")
        invalido(derivar(doubleArrayOf(0.0, 1.0, 1.0, 2.0, 3.0), DoubleArray(5), 1, 2, 5), "abscisas")
        invalido(derivar(doubleArrayOf(0.0, 2.0, 1.0, 3.0, 4.0), DoubleArray(5), 1, 2, 5), "abscisas")
        invalido(derivar(x, y.copyOf().also { it[3] = Double.NaN }, 1, 2, 5), "datos")
        invalido(derivar(x.copyOf().also { it[3] = Double.POSITIVE_INFINITY }, y, 1, 2, 5), "datos")
    }

    @Test
    fun `da lo mismo con y multiplicada por 1e-8 y por 1e8 y con x desplazada`() {
        val x = malla(30, 0.0, 3.0)
        val base = derivar(x, DoubleArray(30) { sin(x[it]) }, 1, 3, 7).tabla()
        for (k in listOf(1e-8, 1e8)) {
            val t = derivar(x, DoubleArray(30) { k * sin(x[it]) }, 1, 3, 7).tabla()
            for (i in x.indices) assertEquals(base[i, 1] * k, t[i, 1], abs(k) * 1e-10)
        }
        val xs = DoubleArray(30) { x[it] + 1e6 } // con abscisas lejos del origen
        val t = derivar(xs, DoubleArray(30) { 3 * (xs[it] - 1e6) }, 1, 2, 5).tabla()
        for (i in x.indices) assertEquals(3.0, t[i, 1], 1e-6)
    }
}
