package es.rafael.calcnumerica.core.special

import es.rafael.calcnumerica.core.formato.formatear
import java.lang.Math
import es.rafael.calcnumerica.core.testutil.ReferenciasEspeciales28
import es.rafael.calcnumerica.core.testutil.assertCercano
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Funciones especiales de la fase 28A frente a mpmath (`tools/referencia/especiales28.py`, 60 dígitos): error relativo ≤ 1e-14, salvo cerca de los
 * ceros (absoluto frente a la escala que da el script: la envolvente de Airy y de Ci, o el tamaño de los términos que se cancelan en Ei y ψ). Los
 * polinomios ortogonales, frente a su fórmula explícita en racionales EXACTOS, con la tolerancia de una recurrencia de n pasos: 4(n + 1)ε.
 */
class FuncionesEspeciales28Test {
    private val tol = 1e-14

    private fun contrastar(nombre: String, filas: List<DoubleArray>, aridad: Int, tolRel: Double = tol, f: (DoubleArray) -> Double) {
        var peor = 0.0
        for (fila in filas) {
            val args = fila.copyOfRange(0, aridad)
            val esperado = fila[aridad]
            val escala = fila[aridad + 1]
            val real = f(args)
            val t = if (tolRel.isNaN()) 4 * (args[0] + 1) * 2.2e-16 else tolRel
            assertCercano(esperado, real, tolRel = t, tolAbs = t / 5 * escala, mensaje = "$nombre(${args.joinToString()})")
            if (esperado != 0.0 && escala == 0.0) peor = max(peor, abs(real - esperado) / abs(esperado))
        }
        println("$nombre: ${filas.size} puntos, error relativo máximo ${"%.2e".formatear(peor)}")
    }

    @Test
    fun `fresnel frente a mpmath`() {
        contrastar("fresnelc", ReferenciasEspeciales28.FRESNEL_C, 1) { Fresnel.c(it[0]) }
        contrastar("fresnels", ReferenciasEspeciales28.FRESNEL_S, 1) { Fresnel.s(it[0]) }
        assertEquals(0.5, Fresnel.c(Double.POSITIVE_INFINITY))
        assertEquals(-0.5, Fresnel.s(Double.NEGATIVE_INFINITY))
        assertEquals(0.0, Fresnel.c(0.0))
    }

    @Test
    fun `airy frente a mpmath`() {
        contrastar("airyai", ReferenciasEspeciales28.AIRY_AI, 1) { Airy.ai(it[0]) }
        contrastar("airybi", ReferenciasEspeciales28.AIRY_BI, 1) { Airy.bi(it[0]) }
        // Ai decae por debajo del menor double y Bi se desborda: 0 y ∞, nunca NaN
        assertEquals(0.0, Airy.ai(200.0))
        assertEquals(Double.POSITIVE_INFINITY, Airy.bi(200.0))
        // continuidad en los cambios de método (x = −10, −5, 1 y 10): entre dos doubles vecinos solo cambia lo que dicta la derivada (|Ai′(−10)| ≈ 1)
        for (x in doubleArrayOf(-10.0, -5.0, 1.0, 10.0)) {
            for (f in listOf(Airy::ai, Airy::bi)) {
                val a = f(Math.nextDown(x))
                val b = f(x)
                assertTrue(abs(a - b) <= 1e-14 * max(abs(a), 1.0), "salto en $x: $a frente a $b")
            }
        }
    }

    @Test
    fun `ei expint sinint y cosint frente a mpmath`() {
        contrastar("ei", ReferenciasEspeciales28.EI, 1) { IntegralesExponenciales.ei(it[0]) }
        contrastar("expint", ReferenciasEspeciales28.E1, 1) { IntegralesExponenciales.e1(it[0]) }
        contrastar("sinint", ReferenciasEspeciales28.SI, 1) { IntegralesExponenciales.si(it[0]) }
        contrastar("cosint", ReferenciasEspeciales28.CI, 1) { IntegralesExponenciales.ci(it[0]) }
        // Ei(−x) = −E₁(x); Si es impar; los límites
        for (x in doubleArrayOf(0.3, 1.0, 7.5, 60.0)) assertEquals(-IntegralesExponenciales.e1(x), IntegralesExponenciales.ei(-x))
        assertEquals(-IntegralesExponenciales.si(3.7), IntegralesExponenciales.si(-3.7))
        assertEquals(PI / 2, IntegralesExponenciales.si(Double.POSITIVE_INFINITY))
        assertTrue(IntegralesExponenciales.ei(0.0).isNaN() && IntegralesExponenciales.e1(-1.0).isNaN() && IntegralesExponenciales.ci(0.0).isNaN())
        assertEquals(Double.POSITIVE_INFINITY, IntegralesExponenciales.ei(800.0))
    }

    @Test
    fun `digamma frente a mpmath y sus identidades`() {
        contrastar("digamma", ReferenciasEspeciales28.DIGAMMA, 1) { Digamma.psi(it[0]) }
        assertCercano(-0.5772156649015329, Digamma.psi(1.0), tolRel = 1e-15)
        // ψ(x + 1) = ψ(x) + 1/x lejos de la raíz
        for (x in doubleArrayOf(0.3, 2.7, 13.1, -3.4)) assertCercano(Digamma.psi(x) + 1 / x, Digamma.psi(x + 1), tolRel = 1e-14, tolAbs = 1e-15)
        for (x in doubleArrayOf(0.0, -1.0, -7.0)) assertTrue(Digamma.psi(x).isNaN(), "polo en $x")
    }

    @Test
    fun `polinomios ortogonales frente a la formula exacta`() {
        val familias = mapOf(
            FamiliaOrtogonal.LEGENDRE to ReferenciasEspeciales28.LEGENDRE, FamiliaOrtogonal.CHEBYSHEV_T to ReferenciasEspeciales28.CHEBYSHEV_T,
            FamiliaOrtogonal.CHEBYSHEV_U to ReferenciasEspeciales28.CHEBYSHEV_U, FamiliaOrtogonal.HERMITE to ReferenciasEspeciales28.HERMITE,
            FamiliaOrtogonal.LAGUERRE to ReferenciasEspeciales28.LAGUERRE,
        )
        for ((familia, filas) in familias) contrastar(familia.nombre, filas, 2, Double.NaN) { Ortogonales.valor(familia, it[0].toInt(), it[1]) }
        // los de grado bajo, exactos
        assertEquals(0.5 * (3 * 0.25 - 1), Ortogonales.valor(FamiliaOrtogonal.LEGENDRE, 2, 0.5))
        assertEquals(4 * 0.125 - 3 * 0.5, Ortogonales.valor(FamiliaOrtogonal.CHEBYSHEV_T, 3, 0.5))
        assertEquals(1.0, Ortogonales.valor(FamiliaOrtogonal.CHEBYSHEV_T, 1000, 1.0))
        assertEquals(Double.POSITIVE_INFINITY, Ortogonales.valor(FamiliaOrtogonal.HERMITE, 10_000, 50.0)) // se desborda: ∞, no NaN
    }

    @Test
    fun `registro de especiales`() {
        for (n in listOf("fresnelc", "fresnels", "airyai", "airybi", "ei", "expint", "sinint", "cosint", "digamma", "legendre", "chebyshevt", "chebyshevu", "hermite", "laguerre")) {
            assertTrue(n in Especiales.NOMBRES, n)
        }
        assertCercano(Fresnel.c(1.0), Especiales.evaluar("fresnelc", doubleArrayOf(1.0)), tolRel = 0.0)
        assertTrue(Especiales.evaluar("legendre", doubleArrayOf(2.5, 0.3)).isNaN())
        assertTrue("entero" in Especiales.motivo("legendre", doubleArrayOf(2.5, 0.3))!!)
        assertTrue("polo" in Especiales.motivo("digamma", doubleArrayOf(-2.0, 0.0).copyOf(1))!!)
        assertTrue("x > 0" in Especiales.motivo("expint", doubleArrayOf(-1.0))!!)
    }
}
