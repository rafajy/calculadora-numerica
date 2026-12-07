package es.rafael.calcnumerica.core.special

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatear
import java.lang.Math
import es.rafael.calcnumerica.core.testutil.ReferenciasEspeciales
import es.rafael.calcnumerica.core.testutil.assertCercano
import java.math.BigInteger
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Funciones especiales (fase 19D) frente a mpmath (`tools/referencia/especiales.py`, 60 dígitos): error relativo ≤ 1e-14, salvo cerca de los ceros de
 * las de Bessel (absoluto frente a la envolvente √(J² + Y²)) y en B(a, b) con a + b > 171, donde la tolerancia crece con la condición κ.
 */
class FuncionesEspecialesTest {
    private val tol = 1e-14

    /** Cada fila: argumentos…, valor, escala (0 = relativo; > 0 = absoluto frente a la escala). */
    private fun contrastar(nombre: String, filas: List<DoubleArray>, aridad: Int, f: (DoubleArray) -> Double) {
        var peor = 0.0
        for (fila in filas) {
            val args = fila.copyOfRange(0, aridad)
            val esperado = fila[aridad]
            val escala = fila[aridad + 1]
            val real = f(args)
            val donde = "$nombre(${args.joinToString()})"
            assertCercano(esperado, real, tolRel = tol, tolAbs = 2e-15 * escala, mensaje = donde)
            if (esperado != 0.0 && escala == 0.0) peor = max(peor, abs(real - esperado) / abs(esperado))
        }
        println("$nombre: ${filas.size} puntos, error relativo máximo ${"%.2e".formatear(peor)}")
    }

    @Test
    fun `gamma lgamma y beta frente a mpmath`() {
        contrastar("gamma", ReferenciasEspeciales.GAMMA, 1) { Gamma.gamma(it[0]) }
        contrastar("lgamma", ReferenciasEspeciales.LGAMMA, 1) { Gamma.lgamma(it[0]) }
        contrastar("beta", ReferenciasEspeciales.BETA, 2) { Gamma.beta(it[0], it[1]) }
        // a + b > 171: la condición κ = |a(ψ(a) − ψ(a+b))| + |b(ψ(b) − ψ(a+b))| es la que es; se exige 1e-14·máx(1, κ/16)
        for (fila in ReferenciasEspeciales.BETA_GRANDES) {
            val kappa = fila[3]
            assertCercano(fila[2], Gamma.beta(fila[0], fila[1]), tolRel = tol * max(1.0, kappa / 16), mensaje = "beta(${fila[0]}, ${fila[1]}), κ = $kappa")
        }
    }

    @Test
    fun `gamma de los enteros es el factorial exacto y lgamma su logaritmo`() {
        var f = BigInteger.ONE
        for (n in 1..171) {
            if (n > 1) f = f.multiply(BigInteger.valueOf((n - 1).toLong()))
            assertEquals(f.toDouble(), Gamma.gamma(n.toDouble()), "Γ($n) = ${n - 1}!") // toDouble redondea correctamente
            assertCercano(ln(f.toDouble()), Gamma.lgamma(n.toDouble()), tolRel = tol, tolAbs = 1e-300, mensaje = "lgamma($n)")
        }
        assertEquals(Double.POSITIVE_INFINITY, Gamma.gamma(172.0), "Γ(172) se desborda")
        assertEquals(Double.POSITIVE_INFINITY, Gamma.gamma(171.7))
        assertEquals(0.0, Gamma.lgamma(1.0))
        assertEquals(0.0, Gamma.lgamma(2.0))
    }

    @Test
    fun `identidades de gamma y beta`() {
        assertCercano(sqrt(PI), Gamma.gamma(0.5), tolRel = 2e-16)
        assertCercano(-2 * sqrt(PI), Gamma.gamma(-0.5), tolRel = 1e-15)
        assertCercano(PI, Gamma.beta(0.5, 0.5), tolRel = 4e-16)
        val azar = Random(19_041L)
        repeat(400) {
            val x = 0.05 + azar.nextDouble() * 60
            assertCercano(x * Gamma.gamma(x), Gamma.gamma(x + 1), tolRel = 2e-14, mensaje = "Γ(x+1) = xΓ(x), x = $x")
            // reflexión: Γ(x)Γ(1−x) = π/sin(πx)
            val y = azar.nextDouble() * 0.98 + 0.01
            assertCercano(PI / Math.sin(PI * y), Gamma.gamma(y) * Gamma.gamma(1 - y), tolRel = 2e-14, mensaje = "reflexión, x = $y")
            val a = 0.1 + azar.nextDouble() * 20
            val b = 0.1 + azar.nextDouble() * 20
            assertEquals(Gamma.beta(a, b), Gamma.beta(b, a), "simetría de beta")
            assertCercano(Gamma.gamma(a) * Gamma.gamma(b) / Gamma.gamma(a + b), Gamma.beta(a, b), tolRel = 2e-14)
        }
        // lgamma es ln|Γ|, también con Γ negativa
        assertCercano(ln(abs(Gamma.gamma(-2.5))), Gamma.lgamma(-2.5), tolRel = tol)
        // el polo de 1/Γ: B(a, b) = 0 si a + b es un entero ≤ 0 (y a, b no)
        assertEquals(0.0, Gamma.beta(-0.5, -0.5))
    }

    @Test
    fun `erf erfc y erfinv frente a mpmath`() {
        contrastar("erf", ReferenciasEspeciales.ERF, 1) { FuncionError.erf(it[0]) }
        contrastar("erfc", ReferenciasEspeciales.ERFC, 1) { FuncionError.erfc(it[0]) }
        contrastar("erfinv", ReferenciasEspeciales.ERFINV, 1) { FuncionError.erfinv(it[0]) }
    }

    @Test
    fun `identidades de erf`() {
        val azar = Random(19_042L)
        repeat(2000) {
            val x = (azar.nextDouble() - 0.5) * 12
            assertCercano(1.0, FuncionError.erf(x) + FuncionError.erfc(x), tolRel = 0.0, tolAbs = 4.5e-16, mensaje = "erf + erfc = 1, x = $x")
            assertEquals(-FuncionError.erf(x), FuncionError.erf(-x), "erf es impar")
            assertCercano(2.0, FuncionError.erfc(x) + FuncionError.erfc(-x), tolRel = 0.0, tolAbs = 9e-16)
            val y = (azar.nextDouble() - 0.5) * 1.999
            assertCercano(y, FuncionError.erf(FuncionError.erfinv(y)), tolRel = 1e-15, tolAbs = 1e-300, mensaje = "erf(erfinv(y)) = y, y = $y")
        }
        // erfc sin cancelación en la cola: erfc(26) ≈ 5,7e-296 con todas sus cifras, y nunca negativa
        assertTrue(FuncionError.erfc(26.0) > 0.0)
        assertEquals(0.0, FuncionError.erfc(30.0), "erfc(30) ≈ 2,6e-393: por debajo del menor double")
        assertEquals(2.0, FuncionError.erfc(-30.0))
        assertEquals(0.0, FuncionError.erfinv(0.0))
        assertEquals(1e-300 * sqrt(PI) / 2, FuncionError.erfinv(1e-300), 1e-315)
    }

    @Test
    fun `bessel frente a mpmath`() {
        contrastar("besselj", ReferenciasEspeciales.BESSEL_J, 2) { Bessel.j(it[0], it[1]) }
        contrastar("bessely", ReferenciasEspeciales.BESSEL_Y, 2) { Bessel.y(it[0], it[1]) }
        contrastar("besseli", ReferenciasEspeciales.BESSEL_I, 2) { Bessel.i(it[0], it[1]) }
        contrastar("besselk", ReferenciasEspeciales.BESSEL_K, 2) { Bessel.k(it[0], it[1]) }
    }

    @Test
    fun `identidades de bessel`() {
        val azar = Random(19_043L)
        repeat(300) {
            val n = azar.nextInt(12)
            val x = 0.05 + azar.nextDouble() * 60
            val signo = if (n % 2 == 0) 1.0 else -1.0
            // simetrías: J₋ₙ = (−1)ⁿJₙ, Jₙ(−x) = (−1)ⁿJₙ(x), I₋ₙ = Iₙ, K₋ₙ = Kₙ
            assertEquals(signo * Bessel.j(n.toDouble(), x), Bessel.j(-n.toDouble(), x))
            assertEquals(signo * Bessel.j(n.toDouble(), x), Bessel.j(n.toDouble(), -x))
            assertEquals(signo * Bessel.y(n.toDouble(), x), Bessel.y(-n.toDouble(), x))
            assertEquals(Bessel.i(n.toDouble(), x), Bessel.i(-n.toDouble(), x))
            assertEquals(signo * Bessel.i(n.toDouble(), x), Bessel.i(n.toDouble(), -x))
            assertEquals(Bessel.k(n.toDouble(), x), Bessel.k(-n.toDouble(), x))
            // wronskianos: J_{n+1}Y_n − J_nY_{n+1} = 2/(πx);  I_nK_{n+1} + I_{n+1}K_n = 1/x
            val m = n.toDouble()
            val w = Bessel.j(m + 1, x) * Bessel.y(m, x) - Bessel.j(m, x) * Bessel.y(m + 1, x)
            assertCercano(2 / (PI * x), w, tolRel = 1e-12, mensaje = "wronskiano J, Y con n = $n, x = $x")
            if (x < 600) {
                val wi = Bessel.i(m, x) * Bessel.k(m + 1, x) + Bessel.i(m + 1, x) * Bessel.k(m, x)
                assertCercano(1 / x, wi, tolRel = 1e-13, mensaje = "wronskiano I, K con n = $n, x = $x")
            }
            // recurrencia: J_{n−1} + J_{n+1} = (2n/x)·J_n (absoluto: puede ser un cero)
            if (n >= 1) assertCercano(2 * m / x * Bessel.j(m, x), Bessel.j(m - 1, x) + Bessel.j(m + 1, x), tolRel = 1e-13, tolAbs = 1e-15)
        }
        assertEquals(1.0, Bessel.j(0.0, 0.0))
        assertEquals(0.0, Bessel.j(3.0, 0.0))
        assertEquals(1.0, Bessel.i(0.0, 0.0))
        assertEquals(0.0, Bessel.i(2.0, 0.0))
    }

    @Test
    fun `zeta frente a mpmath e identidades`() {
        contrastar("zeta", ReferenciasEspeciales.ZETA, 1) { Zeta.zeta(it[0]) }
        assertCercano(PI * PI / 6, Zeta.zeta(2.0), tolRel = 4e-16)
        assertCercano(Math.pow(PI, 4.0) / 90, Zeta.zeta(4.0), tolRel = 4e-16)
        assertEquals(-0.5, Zeta.zeta(0.0))
        assertCercano(-1.0 / 12, Zeta.zeta(-1.0), tolRel = 4e-16)
        for (k in 1..60) assertEquals(0.0, Zeta.zeta(-2.0 * k), "ceros triviales")
        assertEquals(1.0, Zeta.zeta(80.0))
        assertEquals(1.0, Zeta.zeta(1e300))
        // cerca del polo: ζ(1 + ε) ≈ 1/ε + γ
        val s = 1 + 1e-12
        val d = s - 1 // exacto (Sterbenz): no es 1e-12
        assertCercano(1 / d + 0.5772156649015329, Zeta.zeta(s), tolRel = 1e-11)
    }

    @Test
    fun `lambertw frente a mpmath e identidades`() {
        contrastar("lambertw", ReferenciasEspeciales.LAMBERT_W0, 1) { LambertW.w(it[0], 0) }
        contrastar("lambertw rama −1", ReferenciasEspeciales.LAMBERT_WM1, 1) { LambertW.w(it[0], -1) }
        val azar = Random(19_044L)
        repeat(1000) {
            // positivos de 1e-20 a 1e20, o negativos de −1/e (sin llegar) a −1e-20
            val x = if (azar.nextBoolean()) Math.pow(10.0, azar.nextDouble() * 40 - 20) else -0.36787944117144 * Math.pow(10.0, -azar.nextDouble() * 20)
            val w = LambertW.w(x, 0)
            // w·eʷ amplifica el redondeo de w por (1 + |w|): la tolerancia lo tiene en cuenta
            assertCercano(x, w * exp(w), tolRel = 1e-15 * (1 + abs(w)), mensaje = "W(x)·e^W(x) = x, x = $x")
            if (x < 0) {
                val wm = LambertW.w(x, -1)
                assertTrue(wm <= -1.0)
                assertCercano(x, wm * exp(wm), tolRel = 1e-15 * (1 + abs(wm)), mensaje = "rama −1, x = $x")
            }
        }
        assertEquals(0.0, LambertW.w(0.0, 0))
        assertEquals(1.0, LambertW.w(Math.E, 0), 2.3e-16)
        // el double más cercano a −1/e queda 1,2e-17 por debajo: se toma como el punto de ramificación (W = −1), no como un error
        assertEquals(-1.0, LambertW.w(-Math.exp(-1.0), 0))
        assertEquals(-1.0, LambertW.w(-Math.exp(-1.0), -1))
        assertTrue(LambertW.w(Double.MAX_VALUE, 0).let { it > 703 && it < 704 })
    }

    @Test
    fun `integrales elipticas frente a mpmath e identidades`() {
        contrastar("ellipk", ReferenciasEspeciales.ELLIP_K, 1) { Elipticas.k(it[0]) }
        contrastar("ellipe", ReferenciasEspeciales.ELLIP_E, 1) { Elipticas.e(it[0]) }
        assertEquals(PI / 2, Elipticas.k(0.0))
        assertEquals(PI / 2, Elipticas.e(0.0))
        assertEquals(1.0, Elipticas.e(1.0))
        // relación de Legendre: E(m)K(1−m) + E(1−m)K(m) − K(m)K(1−m) = π/2
        for (m in listOf(0.01, 0.3, 0.5, 0.77, 0.999)) {
            val l = Elipticas.e(m) * Elipticas.k(1 - m) + Elipticas.e(1 - m) * Elipticas.k(m) - Elipticas.k(m) * Elipticas.k(1 - m)
            assertCercano(PI / 2, l, tolRel = 1e-14, mensaje = "Legendre, m = $m")
        }
    }

    @Test
    fun `fuera del dominio y en los polos es NaN con su motivo, nunca un numero`() {
        val casos = listOf(
            Triple("gamma", doubleArrayOf(-2.0), "polo"),
            Triple("gamma", doubleArrayOf(0.0), "polo"),
            Triple("lgamma", doubleArrayOf(-3.0), "polo"),
            Triple("beta", doubleArrayOf(-1.0, 2.5), "polo"),
            Triple("erfinv", doubleArrayOf(1.0), "∞"),
            Triple("erfinv", doubleArrayOf(-1.5), "[−1, 1]"),
            Triple("besselj", doubleArrayOf(0.5, 1.0), "entero"),
            Triple("besselj", doubleArrayOf(20000.0, 1.0), "10000"),
            Triple("bessely", doubleArrayOf(0.0, 0.0), "0"),
            Triple("bessely", doubleArrayOf(1.0, -2.0), "x > 0"),
            Triple("besselk", doubleArrayOf(0.0, 0.0), "0"),
            Triple("besselk", doubleArrayOf(2.0, -1.0), "x > 0"),
            Triple("zeta", doubleArrayOf(1.0), "polo"),
            Triple("lambertw", doubleArrayOf(-1.0), "−1/e"),
            Triple("lambertw", doubleArrayOf(0.5, -1.0), "rama −1"),
            Triple("lambertw", doubleArrayOf(0.0, -1.0), "−∞"),
            Triple("lambertw", doubleArrayOf(1.0, 2.0), "0 o −1"),
            Triple("ellipk", doubleArrayOf(1.0), "∞"),
            Triple("ellipk", doubleArrayOf(2.0), "m < 1"),
            Triple("ellipe", doubleArrayOf(1.5), "m ≤ 1"),
        )
        for ((nombre, args, clave) in casos) {
            val v = Especiales.evaluar(nombre, args)
            assertTrue(v.isNaN(), "$nombre(${args.joinToString()}) debería ser NaN, dio $v")
            val motivo = assertNotNull(Especiales.motivo(nombre, args), "$nombre(${args.joinToString()}) sin motivo")
            assertTrue(clave in motivo, "«$motivo» debería contener «$clave»")
        }
        // dentro del dominio no hay motivo
        assertEquals(null, Especiales.motivo("gamma", doubleArrayOf(2.5)))
        assertTrue(Especiales.evaluar("gamma", doubleArrayOf(Double.NaN)).isNaN())
    }

    @Test
    fun `argumentos de 1e-8 y de 1e8`() {
        // escala: las funciones se evalúan bien con argumentos diminutos y enormes (Γ(x) ≈ 1/x − γ, J₀ ≈ √(2/πx)·cos(x − π/4)…)
        assertCercano(1e8 - 0.5772156649015329 + 1e-8 * 0.9890559953279725, Gamma.gamma(1e-8), tolRel = 1e-15)
        assertCercano(2 / sqrt(PI) * 1e-8, FuncionError.erf(1e-8), tolRel = 1e-15)
        assertCercano(1e-8 - 1e-16, LambertW.w(1e-8, 0), tolRel = 1e-15)
        assertCercano(1e8 * (ln(1e8) - 1) - 0.5 * ln(1e8) + 0.5 * ln(2 * PI) + 1 / 12e8, Gamma.lgamma(1e8), tolRel = 1e-15)
        val j = Bessel.j(0.0, 1e8)
        assertTrue(abs(j) <= sqrt(2 / (PI * 1e8)) * 1.0001)
        assertCercano(sqrt(2 / (PI * 1e8)) * Math.cos(1e8 - PI / 4), j, tolRel = 0.0, tolAbs = 1e-12)
    }

    @Test
    fun `seno de pi x exacto en los enteros`() {
        for (k in -20..20) assertEquals(0.0, abs(Especiales.sinPi(k.toDouble())))
        assertEquals(1.0, Especiales.sinPi(0.5))
        assertEquals(-1.0, Especiales.sinPi(-0.5))
        assertEquals(1.0, Especiales.sinPi(2.5))
        assertCercano(PI * 1e-10, Especiales.sinPi(3 + 1e-10).let { -it }, tolRel = 1e-5)
        assertEquals(0.0, Especiales.sinPi(1e17))
    }
}
