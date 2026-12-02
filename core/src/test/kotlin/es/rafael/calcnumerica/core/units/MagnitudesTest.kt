package es.rafael.calcnumerica.core.units

import es.rafael.calcnumerica.core.common.Dimension
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.expr.ModoAngulo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Magnitudes con unidad y constantes físicas en el lenguaje (fase 17H). */
class MagnitudesTest {
    private fun interprete(modo: ModoAngulo = ModoAngulo.RADIANES) = Interprete(Contexto().also { it.modoAngulo = modo })

    private fun valor(texto: String, i: Interprete = interprete()): Valor =
        when (val r = i.ejecutar(texto)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> throw AssertionError("«$texto»: ${r.error.mensaje}")
        }

    private fun magnitud(texto: String, i: Interprete = interprete()) = assertIs<Valor.Magnitud>(valor(texto, i), texto)

    private fun error(texto: String, i: Interprete = interprete()): String =
        assertIs<Resultado.Fallo>(i.ejecutar(texto), texto).error.mensaje

    private fun cerca(esperado: Double, obtenido: Double, rel: Double = 1e-14, que: String = "") =
        assertTrue(abs(obtenido - esperado) <= rel * maxOf(abs(esperado), 1e-300), "$que: esperado $esperado, obtenido $obtenido")

    @Test
    fun `conversiones de referencia`() {
        val v = magnitud("3{km/h} → {m/s}")
        cerca(3 * 1000.0 / 3600, v.enSuUnidad, que = "km/h")
        assertEquals("m/s", v.unidad!!.texto)
        cerca(3.6, magnitud("1{kWh} → {MJ}").enSuUnidad)
        cerca(10.0, magnitud("5{mA}*2{kohm} → {V}").enSuUnidad)
        cerca(1024.0, magnitud("1{GiB} → {MiB}").enSuUnidad)
        cerca(200.0, magnitud("100{km/h}*2{h} → {km}").enSuUnidad)
        cerca(101325.0, magnitud("1{atm} → {Pa}").enSuUnidad)
        cerca(1.0, magnitud("1{N*m} → {J}").enSuUnidad)
        cerca(9.81, magnitud("9.81{kg*m/s^2} → {N}").enSuUnidad)
        cerca(1.0, magnitud("8{bit} → {B}").enSuUnidad)
        cerca(1609.344, magnitud("1{mi} → {m}").enSuUnidad)
        cerca(77.0, magnitud("25{°C} → {°F}").enSuUnidad)
        cerca(-40.0, magnitud("-40{°F} → {°C}").enSuUnidad, que = "−40 °F = −40 °C")
        // «en» y «->» valen como la flecha
        cerca(3 * 1000.0 / 3600, magnitud("3{km/h} en {m/s}").enSuUnidad)
        cerca(3 * 1000.0 / 3600, magnitud("3{km/h} -> {m/s}").enSuUnidad)
        // la sintaxis de unidades: producto con · o espacio, potencias con ^, cifra pegada o superíndice, paréntesis
        for (u in listOf("m/s^2", "m/s2", "m·s^-2", "m s^-2", "m/s²")) assertEquals(Dimension.ACELERACION, magnitud("1{$u}").dimension, u)
        assertEquals(magnitud("1{J/kg/K}").dimension, magnitud("1{J/(kg*K)}").dimension)
        // con las teclas del teclado propio (÷, × y el − del exponente)
        cerca(3 * 1000.0 / 3600, magnitud("3{km÷h} → {m÷s}").enSuUnidad)
        assertEquals(Dimension.FUERZA, magnitud("1{kg×m×s^−2}").dimension)
        // escala
        for (s in listOf(1e-8, 1e8)) cerca(s * 1000.0 / 3600, magnitud("$s{km/h} → {m/s}").enSuUnidad)
    }

    @Test
    fun `aritmetica con dimensiones`() {
        val p = magnitud("2{m}*3{s}")
        cerca(6.0, p.valor)
        assertEquals("m·s", p.unidad!!.texto)
        val s = magnitud("1{km}+500{m}")
        cerca(1.5, s.enSuUnidad)
        assertEquals("km", s.unidad!!.texto)
        val k = magnitud("2{kW}*3{h}")
        cerca(6.0, k.enSuUnidad)
        assertEquals("kW·h", k.unidad!!.texto)
        // auditoría 2026-11-29 (BUG-006): en unidades SI coherentes se simplifica (m/s·s es m; kg·m/s² es N)
        val d = magnitud("_c*2{s}")
        cerca(599584916.0, d.enSuUnidad)
        assertEquals("m", d.unidad!!.texto)
        assertEquals("N", magnitud("9.81{m/s^2}*2{kg}").unidad!!.texto)
        assertEquals("m", magnitud("6{m^2}/2{m}").unidad!!.texto)
        cerca(6 * 3.6e6, k.valor)
        // un cociente sin dimensiones es un número
        cerca(1500.0, (valor("3{km}/2{m}") as Valor.Escalar).valor)
        // potencias y raíces
        assertEquals(Dimension.SUPERFICIE, magnitud("(2{m})^2").dimension)
        cerca(3.0, magnitud("sqrt(9{m^2})").valor)
        assertEquals(Dimension.LONGITUD, magnitud("sqrt(9{m^2})").dimension)
        cerca(5.0, magnitud("abs(-5{m})").valor)
        cerca(5.0, magnitud("hypot(3{m}, 4{m})").valor)
        // una unidad sola es 1 de esa unidad; un escalar por una magnitud conserva su unidad
        cerca(5.0, magnitud("5*{m}").valor)
        assertEquals("km/h", magnitud("3{km/h}*2").unidad!!.texto)
        // errores
        assertTrue("dimensiones" in error("3{m}+2{s}"), error("3{m}+2{s}"))
        assertTrue("unidades" in error("3{m}+2"), error("3{m}+2"))
        assertTrue("incompatibles" in error("3{m} → {s}"), error("3{m} → {s}"))
        assertTrue("sin(" in error("sin(2{m})") || "sin" in error("sin(2{m})"))
        assertTrue("xyz" in error("3{xyz}"), error("3{xyz}"))
        error("sqrt(2{m})")
        error("2^(3{m})")
        error("3 → {m}")
        error("[1, 2]{m}")
    }

    @Test
    fun `lo que se muestra sale exacto, sin el redondeo del paso a SI`() {
        assertEquals(77.0, magnitud("25{°C} → {°F}").enSuUnidad)
        assertEquals(-40.0, magnitud("-40{°F} → {°C}").enSuUnidad)
        assertEquals(6.0, magnitud("3{km/h}*2").enSuUnidad)
        assertEquals(1.5, magnitud("1{km}+500{m}").enSuUnidad)
        assertEquals(0.1, magnitud("100{m} → {km}").enSuUnidad)
        assertEquals(1.0, magnitud("1{mi} → {ft}").enSuUnidad / 5280)
    }

    @Test
    fun `temperaturas absolutas y diferencias`() {
        assertTrue("°C" in error("25{°C}*2"), error("25{°C}*2"))
        error("25{°C}+3{°C}")
        // a kelvin se puede operar
        cerca(596.3, magnitud("(25{°C} → {K})*2").valor, 1e-14)
        cerca(10.0, magnitud("18{Δ°F} → {Δ°C}").enSuUnidad)
        // una temperatura no se convierte en una diferencia
        error("25{°C} → {Δ°C}")
    }

    @Test
    fun `angulos segun el modo`() {
        cerca(0.5, (valor("sin(30{°})") as Valor.Escalar).valor, 1e-15)
        cerca(0.5, (valor("sin(30{°})", interprete(ModoAngulo.GRADOS)) as Valor.Escalar).valor, 1e-15)
        cerca(180 / PI, magnitud("1{rad} → {°}").enSuUnidad)
        cerca(PI, magnitud("180{°} → {rad}").enSuUnidad)
        // un número suelto en grados es un ángulo en grados
        cerca(PI / 2, magnitud("90 → {rad}", interprete(ModoAngulo.GRADOS)).enSuUnidad)
    }

    @Test
    fun `constantes codata 2022`() {
        val c = magnitud("_c")
        assertEquals(299792458.0, c.valor)
        assertEquals(Dimension.VELOCIDAD, c.dimension)
        cerca(6.62607015e-34 * 5e14 / 1.602176634e-19, magnitud("_h*500{THz} → {eV}").enSuUnidad, 1e-15)
        cerca(1.380649e-23 * 300, magnitud("_kB*300{K}").valor)
        cerca(8.314462618, magnitud("_NA*_kB → {J/(mol*K)}").enSuUnidad, 1e-9)
        cerca(8.314462618, magnitud("_R").valor, 1e-9)
        cerca(1.054571817e-34, magnitud("_hbar").valor, 1e-9)
        cerca(9.1093837139e-31, magnitud("_me").valor)
        cerca(6.67430e-11, magnitud("_G").valor)
        cerca(1 / 137.035999177, (valor("_alpha") as Valor.Escalar).valor, 1e-9)
        // ε₀·μ₀·c² = 1 (a la precisión de los valores medidos)
        cerca(1.0, (valor("_eps0*_mu0*_c^2") as Valor.Escalar).valor, 1e-9)
        assertEquals(18, ConstantesFisicas.TODAS.size)
        // son nombres reservados
        assertTrue("reservad" in error("_c = 3"), error("_c = 3"))
    }

    @Test
    fun `variables, sesion y funciones compiladas`() {
        val i = interprete()
        valor("v = 3{km/h}", i)
        cerca(3 * 1000.0 / 3600, magnitud("v → {m/s}", i).enSuUnidad)
        // «en» sigue sirviendo como nombre de variable
        valor("en = 2", i)
        cerca(6.0, (valor("3en", i) as Valor.Escalar).valor)
        // las unidades entre llaves no entran en los métodos y gráficas; las constantes sí, con su valor SI
        assertIs<Analizado.Error>(CompiladorReal.compilar("x{m}", listOf("x"), i.contexto))
        val f = assertIs<Analizado.Ok<es.rafael.calcnumerica.core.expr.FuncionReal>>(CompiladorReal.compilar("_c*x", listOf("x"), i.contexto)).valor
        assertEquals(2 * 299792458.0, f.evaluar(doubleArrayOf(2.0)))
        assertIs<Analizado.Error>(CompiladorReal.compilar("v*x", listOf("x"), i.contexto))
    }
}
