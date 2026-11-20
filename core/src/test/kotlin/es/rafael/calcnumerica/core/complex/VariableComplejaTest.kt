package es.rafael.calcnumerica.core.complex

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Rejilla
import es.rafael.calcnumerica.core.testutil.CasosDeEscala
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 25C (PM06): variable compleja. Validación del fichero: residuo de 1/(z² + 1) en i = −i/2; ∮ en |z| = 2 de dz/(z² + 1) = 0;
 * z⁵ + 3z + 1 tiene un cero en |z| < 1; ∫ dx/(1 + x²) = π por residuos y por la 4C; convergencia exponencial del trapecio en círculos. Más: el
 * orden de un polo, ceros múltiples, el rectángulo y el contorno paramétrico, el coloreado y la imagen de una rejilla.
 */
class VariableComplejaTest {
    private fun <V : ConSalidas> exito(r: Resultado<V>) = assertIs<Resultado.Exito<V>>(r, r.toString())

    /** a/b complejo. */
    private fun div(ar: Double, ai: Double, br: Double, bi: Double): DoubleArray? {
        val d = br * br + bi * bi
        if (d == 0.0) return null
        return doubleArrayOf((ar * br + ai * bi) / d, (ai * br - ar * bi) / d)
    }

    /** 1/(z² + 1). */
    private val f1 = FuncionDeZ { x, y -> div(1.0, 0.0, x * x - y * y + 1, 2 * x * y) }

    /** z⁵ + 3z + 1. */
    private val p5 = FuncionDeZ { x, y ->
        var re = 1.0; var im = 0.0
        repeat(5) { val t = re * x - im * y; im = re * y + im * x; re = t }
        doubleArrayOf(re + 3 * x + 1, im + 3 * y)
    }

    @Test
    fun `residuo de 1 entre z al cuadrado mas 1 en i y su orden`() {
        val r = exito(VariableCompleja.residuo(f1, 0.0, 1.0))
        assertEquals(MetodoId.COMPLEJA_RESIDUO, r.metodo)
        assertEquals(0.0, r.valor.re, 1e-12)
        assertEquals(-0.5, r.valor.im, 1e-12)
        assertEquals(1, r.valor.orden)
        // polo doble: 1/(z − 1)² tiene residuo 0 y orden 2; e^z/z³ en 0: residuo 1/2, orden 3
        val doble = FuncionDeZ { x, y -> div(1.0, 0.0, (x - 1) * (x - 1) - y * y, 2 * (x - 1) * y) }
        val rd = exito(VariableCompleja.residuo(doble, 1.0, 0.0)).valor
        assertEquals(2, rd.orden); assertEquals(0.0, hypot(rd.re, rd.im), 1e-12)
        val ez3 = FuncionDeZ { x, y ->
            val er = exp(x) * cos(y); val ei = exp(x) * sin(y)
            val z3r = x * x * x - 3 * x * y * y; val z3i = 3 * x * x * y - y * y * y
            div(er, ei, z3r, z3i)
        }
        val r3 = exito(VariableCompleja.residuo(ez3, 0.0, 0.0)).valor
        assertEquals(3, r3.orden); assertEquals(0.5, r3.re, 1e-12); assertEquals(0.0, r3.im, 1e-12)
        // un punto regular: residuo 0 y orden 0 (no es un polo)
        val reg = exito(VariableCompleja.residuo(f1, 3.0, 0.0)).valor
        assertEquals(0, reg.orden)
    }

    @Test
    fun `integral de contorno nula en el circulo de radio 2 y 2 pi i alrededor de un polo`() {
        val r = exito(VariableCompleja.integral(f1, ContornoComplejo.Circulo(0.0, 0.0, 2.0)))
        assertEquals(MetodoId.COMPLEJA_CONTORNO, r.metodo)
        assertEquals(0.0, r.valor.re, 1e-12); assertEquals(0.0, r.valor.im, 1e-12)
        // alrededor de i solo: 2πi·(−i/2) = π
        val s = exito(VariableCompleja.integral(f1, ContornoComplejo.Circulo(0.0, 1.0, 1.0))).valor
        assertEquals(PI, s.re, 1e-11); assertEquals(0.0, s.im, 1e-11)
        // el mismo con un rectángulo que encierra solo a i, y con un contorno paramétrico (elipse)
        val q = exito(VariableCompleja.integral(f1, ContornoComplejo.Rectangulo(-1.0, 1.0, 0.5, 2.0))).valor
        assertEquals(PI, q.re, 1e-10); assertEquals(0.0, q.im, 1e-10)
        val elipse = ContornoComplejo.Parametrico({ t -> doubleArrayOf(0.5 * cos(t), 1 + 0.3 * sin(t)) }, 0.0, 2 * PI)
        val e = exito(VariableCompleja.integral(f1, elipse)).valor
        assertEquals(PI, e.re, 1e-10); assertEquals(0.0, e.im, 1e-10)
        // una función que no está definida en el contorno: error tipado
        assertIs<ErrorNumerico.FuncionNoDefinida>(assertIs<Resultado.Fallo>(VariableCompleja.integral(f1, ContornoComplejo.Circulo(0.0, 0.0, 1.0))).error)
    }

    @Test
    fun `convergencia exponencial del trapecio en circulos`() {
        // ∮ e^z/z dz en |z| = 1 = 2πi; el error del trapecio de N puntos decae como 1/N! (≈ e^(−N log N))
        val g = FuncionDeZ { x, y -> div(exp(x) * cos(y), exp(x) * sin(y), x, y) }
        val errores = listOf(4, 8, 16).map { n ->
            val v = VariableCompleja.trapecioCirculo(g, 0.0, 0.0, 1.0, n)!!
            hypot(v[0], v[1] - 2 * PI)
        }
        assertTrue(errores[1] < 1e-3 * errores[0], "$errores")
        assertTrue(errores[2] < 1e-12, "$errores")
    }

    @Test
    fun `ceros y polos por el principio del argumento`() {
        // Rouché: z⁵ + 3z + 1 tiene exactamente un cero en |z| < 1 (|3z| > |z⁵ + 1| en |z| = 1)
        val r = exito(VariableCompleja.cerosYPolos(p5, ContornoComplejo.Circulo(0.0, 0.0, 1.0)))
        assertEquals(MetodoId.COMPLEJA_CEROS_POLOS, r.metodo)
        assertEquals(1, r.valor.balance)
        val z = r.valor.puntos.single()
        assertEquals(1, z.orden)
        assertEquals(0.0, z.im, 1e-12)
        assertEquals(-0.3319890295845093, z.re, 1e-12)
        assertTrue(r.comprobacion!!.superada)
        // en |z| < 2 están los cinco
        assertEquals(5, exito(VariableCompleja.cerosYPolos(p5, ContornoComplejo.Circulo(0.0, 0.0, 2.0))).valor.balance)
        // (z − 0,5)² / (z² + 1) en |z| < 2: un cero doble y dos polos simples, N − P = 0
        val q = FuncionDeZ { x, y ->
            val ar = (x - 0.5) * (x - 0.5) - y * y; val ai = 2 * (x - 0.5) * y
            div(ar, ai, x * x - y * y + 1, 2 * x * y)
        }
        val cp = exito(VariableCompleja.cerosYPolos(q, ContornoComplejo.Circulo(0.0, 0.0, 2.0))).valor
        assertEquals(0, cp.balance)
        val cero = cp.puntos.single { it.orden > 0 }
        assertEquals(2, cero.orden); assertEquals(0.5, cero.re, 1e-6); assertEquals(0.0, cero.im, 1e-6)
        val polos = cp.puntos.filter { it.orden < 0 }.sortedBy { it.im }
        assertEquals(2, polos.size)
        assertEquals(-1.0, polos[0].im, 1e-10); assertEquals(1.0, polos[1].im, 1e-10)
        assertTrue(polos.all { it.orden == -1 })
    }

    @Test
    fun `integral real por residuos coincide con la de la 4C`() {
        val r = exito(VariableCompleja.integralReal(f1))
        assertEquals(MetodoId.COMPLEJA_INTEGRAL_REAL, r.metodo)
        assertEquals(PI, r.valor.re, 1e-12)
        assertTrue(r.comprobacion!!.superada, r.comprobacion.toString())
        // 1/(1 + x⁴) = π/√2
        val c4 = FuncionDeZ { x, y ->
            val z2r = x * x - y * y; val z2i = 2 * x * y
            div(1.0, 0.0, z2r * z2r - z2i * z2i + 1, 2 * z2r * z2i)
        }
        assertEquals(PI / sqrt(2.0), exito(VariableCompleja.integralReal(c4)).valor.re, 1e-12)
        // 1/(1 + x²) no decae lo bastante si se multiplica por x: no converge
        val noDecae = FuncionDeZ { x, y -> f1.evaluar(x, y)?.let { doubleArrayOf(it[0] * x - it[1] * y, it[0] * y + it[1] * x) } }
        assertIs<Resultado.Fallo>(VariableCompleja.integralReal(noDecae))
    }

    @Test
    fun `coloreado de dominio e imagen de una rejilla`() {
        val c = VariableCompleja.coloreado(f1, -2.0, 2.0, -2.0, 2.0, 41)
        val rejilla = c.primitivas.filterIsInstance<Rejilla>().single()
        assertEquals(41 * 41, rejilla.colores.size)
        // cerca del polo z = i, el color es casi blanco (|f| grande); en z = 0, f = 1 (argumento 0: rojo)
        val i0 = 20 * 41 + 20
        val rojo = (rejilla.colores[i0] shr 16) and 0xFF
        val verde = (rejilla.colores[i0] shr 8) and 0xFF
        assertTrue(rojo > verde, "f(0) = 1 tiene argumento 0: tono rojo")
        val m = VariableCompleja.imagenRejilla(FuncionDeZ { x, y -> doubleArrayOf(x * x - y * y, 2 * x * y) }, 0.0, 1.0, 0.0, 1.0, 4)
        val lineas = m.primitivas.filterIsInstance<Polilinea>()
        assertEquals(10, lineas.size) // 5 líneas de x constante y 5 de y constante
        // la imagen de y = 0 por z² está sobre el eje real
        assertTrue(lineas.any { l -> l.ys.all { abs(it) < 1e-15 } && l.xs.maxOrNull()!! > 0.99 })
    }

    @Test
    fun `escala - residuo de s entre z menos s`() {
        CasosDeEscala.paraCadaEscala { s ->
            val g = FuncionDeZ { x, y -> div(s, 0.0, x - s, y) }
            val r = exito(VariableCompleja.residuo(g, s, 0.0)).valor
            assertEquals(s, r.re, 1e-12 * s); assertEquals(1, r.orden)
            assertEquals(2 * PI * s, exito(VariableCompleja.integral(g, ContornoComplejo.Circulo(s, 0.0, 0.5 * s))).valor.im, 1e-11 * s)
        }
    }
}
