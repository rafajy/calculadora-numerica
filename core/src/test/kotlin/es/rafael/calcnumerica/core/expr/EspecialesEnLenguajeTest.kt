package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.special.Especiales
import es.rafael.calcnumerica.core.testutil.ReferenciasEspeciales
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Fase 19D: las funciones especiales en la calculadora, en las funciones compiladas (gráficos y métodos) y sus errores en español. */
class EspecialesEnLenguajeTest {
    private fun valor(texto: String, i: Interprete = Interprete()): Double {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return (r.valor as Valor.Escalar).valor
    }

    private fun error(texto: String): String {
        val r = Interprete().ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    private fun cerca(esperado: Double, real: Double, tolRel: Double, que: String) =
        assertTrue(abs(real - esperado) <= tolRel * abs(esperado), "$que: $real frente a $esperado")

    @Test
    fun `las referencias del plan en la calculadora`() {
        cerca(sqrt(PI), valor("gamma(1/2)"), 2e-16, "Γ(½) = √π")
        assertEquals(24.0, valor("gamma(5)"))
        assertEquals(120.0, valor("gamma(6)"), "Γ(n + 1) = n!")
        cerca(PI * PI / 6, valor("zeta(2)"), 4e-16, "ζ(2) = π²/6")
        assertEquals(1.0, valor("erf(2) + erfc(2)"), 2.3e-16)
        cerca(1.0, valor("lambertw(e)"), 2.3e-16, "W(e) = 1")
        cerca(2.404825557695773, valor("solve(besselj(0, x), x, 2, 3)"), 1e-15, "primer cero de J₀")
        cerca(sqrt(PI) / 2 * valor("erf(1)"), valor("integral(exp(-x^2), x, 0, 1)"), 1e-14, "∫₀¹ e^(−x²) = (√π/2)·erf(1)")
        cerca(2 / sqrt(PI), valor("deriv(erf(x), x, 0)"), 1e-9, "erf′(0) = 2/√π")
        cerca(PI / 2, valor("ellipk(0)"), 1e-16, "K(0) = π/2")
        cerca(PI, valor("beta(0.5, 0.5)"), 4e-16, "B(½, ½) = π")
        cerca(-1.0, valor("lambertw(-exp(-1))"), 1e-16, "W(−1/e) = −1")
        // las mismas referencias de mpmath, ahora por el evaluador
        for (fila in ReferenciasEspeciales.BESSEL_J.filter { it[3] == 0.0 }.take(20)) {
            cerca(fila[2], valor("besselj(${fila[0]}, ${fila[1]})"), 1e-14, "besselj(${fila[0]}, ${fila[1]})")
        }
    }

    private val ORTOGONALES = setOf("legendre", "chebyshevt", "chebyshevu", "hermite", "laguerre")

    @Test
    fun `fase 28A en la calculadora`() {
        cerca(valor("integral(cos(pi*t^2/2), t, 0, 1.3)"), valor("fresnelc(1.3)"), 1e-13, "C(x) = ∫₀ˣ cos(πt²/2)")
        cerca(valor("integral(sin(t)/t, t, 1e-300, 4)"), valor("sinint(4)"), 1e-13, "Si(x) = ∫₀ˣ sin t/t")
        cerca(kotlin.math.exp(2.0) / 2, valor("deriv(ei(x), x, 2)"), 1e-9, "Ei′(x) = eˣ/x")
        cerca(0.3550280538878172, valor("airyai(0)"), 1e-16, "Ai(0)")
        cerca(-2.338107410459767, valor("solve(airyai(x), x, -3, -2)"), 1e-15, "primer cero de Ai")
        cerca(-0.5772156649015329, valor("digamma(1)"), 1e-15, "ψ(1) = −γ")
        cerca(valor("-ei(-2)"), valor("expint(2)"), 1e-15, "E₁(x) = −Ei(−x)")
        assertEquals(-0.125, valor("legendre(2, 0.5)"))
        assertEquals(40.0, valor("hermite(3, 2)"), "H₃(x) = 8x³ − 12x")
        assertEquals(-1.0, valor("chebyshevt(3, 0.5)"), 1e-15)
        assertEquals(1.0 - 3 + 1.5 - 1.0 / 6, valor("laguerre(3, 1)"), 1e-15)
        // las referencias de mpmath, también por el evaluador
        for (fila in es.rafael.calcnumerica.core.testutil.ReferenciasEspeciales28.AIRY_BI.filter { it[2] == 0.0 }) {
            cerca(fila[1], valor("airybi(${fila[0]})"), 1e-14, "airybi(${fila[0]})")
        }
        val casos = mapOf(
            "expint(-1)" to "x > 0", "expint(0)" to "polo", "digamma(-3)" to "polo", "legendre(1.5, 2)" to "entero", "ei(0)" to "polo",
            "cosint(-2)" to "x > 0", "hermite(-1, 2)" to "entero", "chebyshevu(20000, 0.5)" to "como mucho", "ei(800)" to "rango",
        )
        for ((texto, clave) in casos) {
            val m = error(texto)
            assertTrue(clave in m, "«$texto»: «$m» debería decir «$clave»")
        }
    }

    @Test
    fun `polos y dominios con un error claro`() {
        val casos = mapOf(
            "gamma(-2)" to "polo", "gamma(0)" to "polo", "zeta(1)" to "polo", "lambertw(-1)" to "−1/e", "lambertw(1, -1)" to "rama −1",
            "lambertw(1, 3)" to "0 o −1", "erfinv(1)" to "∞", "erfinv(2)" to "[−1, 1]", "besselj(0.5, 1)" to "entero", "bessely(0, 0)" to "polo",
            "besselk(1, -1)" to "x > 0", "ellipk(1)" to "polo", "ellipe(2)" to "m ≤ 1", "beta(-1, 3)" to "polo",
            "gamma(200)" to "rango", "besseli(0, 1000)" to "rango",
        )
        for ((texto, clave) in casos) {
            val m = error(texto)
            assertTrue(clave in m, "«$texto»: «$m» debería decir «$clave»")
        }
        // solo reales: con un complejo, el mismo mensaje que las demás funciones reales
        assertTrue("reales" in error("gamma(2i)"), error("gamma(2i)"))
        assertTrue("argumento" in error("besselj(1)"), error("besselj(1)"))
    }

    @Test
    fun `evaluar y compilar dan lo mismo, y NaN donde el evaluador falla`() {
        val azar = Random(19_045L)
        val contexto = Contexto()
        var comparadas = 0
        for (nombre in Especiales.NOMBRES) {
            val (min, _) = Especiales.ARIDAD.getValue(nombre)
            fun texto(a: String, b: String) = when (min) {
                1 -> "$nombre($a)"
                else -> when {
                    nombre.startsWith("bessel") -> "$nombre(round($b), $a)"
                    nombre in ORTOGONALES -> "$nombre(round(abs($b)), $a)" // fase 28A: el grado primero
                    else -> "$nombre($a, $b)"
                }
            }
            val fuente = texto("x", "y")
            val compilada = (CompiladorReal.compilar(fuente, listOf("x", "y"), contexto) as Analizado.Ok).valor
            repeat(300) {
                val x = when (azar.nextInt(4)) {
                    0 -> (azar.nextDouble() - 0.5) * 6
                    1 -> (azar.nextDouble() - 0.5) * 60
                    2 -> azar.nextInt(11) - 5.0
                    else -> Math.pow(10.0, azar.nextDouble() * 10 - 5)
                }
                val y = if (nombre == "lambertw") listOf(0.0, -1.0)[azar.nextInt(2)] else (azar.nextDouble() - 0.3) * 12
                val c = compilada.evaluar(doubleArrayOf(x, y))
                fun literal(v: Double) = "(" + v.toString().replace("E", "e") + ")"
                val r = Interprete().ejecutar(texto(literal(x), literal(y)))
                if (r is Resultado.Exito<*> && r.valor is Valor.Escalar) {
                    val e = r.valor.valor
                    assertTrue(e == c || abs(e - c) <= 4 * Math.ulp(e), "$fuente en x = $x, y = $y: evaluador $e, compilada $c")
                    comparadas++
                } else {
                    assertTrue(c.isNaN(), "$fuente en x = $x, y = $y: el evaluador falla (${(r as? Resultado.Fallo)?.error?.mensaje}) y la compilada da $c")
                }
            }
        }
        assertTrue(comparadas > 2000, "solo se compararon $comparadas")
        // dentro de otras funciones, de funciones de usuario y en grados (no son ángulos: no cambian)
        val i = Interprete()
        i.ejecutar("f(t) = besselj(2, gamma(t)) + erf(t)/zeta(t + 2)")
        val f = (CompiladorReal.compilarFuncion("f", i.contexto) as Analizado.Ok).valor
        assertEquals(valor("f(1.7)", i), f.evaluar(1.7))
        i.contexto.modoAngulo = ModoAngulo.GRADOS
        assertEquals(valor("gamma(2.5)", i), valor("gamma(2.5)"))
    }

    @Test
    fun `una variable guardada con un nombre que ahora es una funcion especial no se pierde`() {
        // un proyecto anterior a la 19D podía tener «gamma = 0.5772» o «beta = 2»: al abrirlo no se descarta (se omitiría sin avisar)
        val i = Interprete()
        val omitidas = i.restaurar(
            listOf(
                DefinicionGuardada.VariableFija("gamma", Valor.Escalar(0.5772)),
                DefinicionGuardada.VariableFija("beta", Valor.Escalar(2.0)),
            ),
        )
        assertEquals(emptyList(), omitidas)
        assertEquals(1.1544, valor("2*gamma", i), 1e-15)
        assertEquals(4.0, valor("beta^2", i))
        // la función sigue disponible con paréntesis
        assertEquals(24.0, valor("gamma(5)", i))
        // los nombres de SPEC (sin, pi…) nunca fueron libres: un archivo con ellos está manipulado y se omiten
        assertEquals(listOf("sin"), Interprete().restaurar(listOf(DefinicionGuardada.VariableFija("sin", Valor.Escalar(1.0)))))
        // pero un nombre nuevo sí está reservado
        val r = i.ejecutar("zeta = 3")
        assertIs<Resultado.Fallo>(r)
        assertTrue("reservado" in r.error.mensaje, r.error.mensaje)
    }

    @Test
    fun `en metodos y graficos cuentan como funciones reales no analiticas`() {
        // el paso complejo (4A) no las admite: no tienen extensión compleja en la app
        val informe = (Analiticidad.analizar("gamma(x) + besselj(0, x)", listOf("x")) as Analizado.Ok).valor
        assertTrue("gamma" in informe.noAnaliticas && "besselj" in informe.noAnaliticas, informe.noAnaliticas.toString())
        // una función con un polo: NaN en el polo, finita al lado
        val g = (CompiladorReal.compilar("gamma(x)", listOf("x"), Contexto()) as Analizado.Ok).valor
        assertTrue(g.evaluar(-2.0).isNaN())
        assertTrue(g.evaluar(-2.0 + 1e-9).isFinite())
        assertTrue(g.evaluar(172.0).isNaN(), "un desbordamiento es NaN en una función compilada")
    }
}
