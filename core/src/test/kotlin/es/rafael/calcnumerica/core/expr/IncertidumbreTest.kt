package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fase 19G: valores con incertidumbre típica (`9.81±0.02`), propagados a primer orden con derivadas siguiendo las dependencias
 * (JCGM 100:2008, la «GUM», §5.1.2: u²(y) = Σ (∂f/∂xᵢ)² u²(xᵢ) con entradas independientes).
 */
class IncertidumbreTest {
    private fun valor(texto: String, i: Interprete = Interprete()): Valor {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r.valor
    }

    private fun incierto(texto: String, i: Interprete = Interprete()): Valor.Incierto = assertIs<Valor.Incierto>(valor(texto, i), texto)

    private fun error(texto: String, i: Interprete = Interprete()): String {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error.mensaje
    }

    private fun cerca(esperado: Double, real: Double, rel: Double = 1e-12, que: String = "") =
        assertTrue(abs(esperado - real) <= rel * maxOf(abs(esperado), 1e-300), "$que: esperado $esperado, real $real")

    @Test
    fun `el literal con mas-menos es un valor con una entrada y se puede escribir con mas barra menos`() {
        val x = incierto("9.81±0.02")
        assertEquals(9.81, x.valorSI)
        assertEquals(0.02, x.incertidumbre)
        assertEquals(1, x.fuentes.size)
        assertEquals(9.81, x.fuentes[0].valor)
        assertEquals(0.02, x.fuentes[0].incertidumbre)
        val y = incierto("9.81 +/- 0.02")
        assertEquals(0.02, y.incertidumbre)
        // con las teclas de la app: + ÷ −
        assertEquals(0.02, incierto("9.81+÷−0.02").incertidumbre)
        // la incertidumbre puede ser una expresión; el ± es lo último (2·3 ± 0,1 es 6 ± 0,1)
        val z = incierto("2*3 ± 0.1/2")
        assertEquals(6.0, z.valorSI)
        assertEquals(0.05, z.incertidumbre)
        // una incertidumbre nula es una magnitud exacta
        assertEquals(0.0, incierto("5±0").incertidumbre)
        // «1+-2» sigue siendo 1 + (−2) (fase 1A)
        assertEquals(-1.0, (valor("1+-2") as Valor.Escalar).valor)
    }

    @Test
    fun `las dependencias se siguen - x menos x es exacto y x por x es x al cuadrado`() {
        val i = Interprete()
        valor("x = 2±0.1", i)
        // x se guarda como valor fijo (si no, cada uso sería una entrada nueva)
        assertNull(i.contexto.fuenteDe("x"))
        val resta = incierto("x - x", i)
        assertEquals(0.0, resta.valorSI)
        assertEquals(0.0, resta.incertidumbre)
        val cociente = incierto("x/x", i)
        assertEquals(1.0, cociente.valorSI)
        assertEquals(0.0, cociente.incertidumbre)
        cerca(0.4, incierto("x*x", i).incertidumbre)
        assertEquals(incierto("x*x", i).incertidumbre, incierto("x^2", i).incertidumbre)
        cerca(0.2, incierto("x + x", i).incertidumbre)
        // dos literales son entradas distintas e independientes: √2 · 0,1
        cerca(0.1 * sqrt(2.0), incierto("(2±0.1) - (2±0.1)").incertidumbre)
        // una variable viva que usa x arrastra su dependencia: y − x² = 0 exacto
        valor("y = x^2 + 1", i)
        assertEquals(0.0, incierto("y - x^2", i).incertidumbre)
        // y Ans también
        valor("x^3", i)
        assertEquals(0.0, incierto("Ans - x^3", i).incertidumbre)
        // el mismo literal dentro de una función es la misma entrada en todo el cálculo: f(1) + f(2) = 3·c
        valor("f(t) = t*(2±0.1)", i)
        cerca(0.3, incierto("f(1) + f(2)", i).incertidumbre)
        // una función de usuario propaga sola
        valor("g(t) = t^2 + 1", i)
        cerca(0.4, incierto("g(x)", i).incertidumbre)
    }

    @Test
    fun `ejemplo con dos entradas - potencia en una resistencia, con la contribucion de cada una`() {
        // P = V²/R con V = 5,000 ± 0,010 y R = 10,00 ± 0,05: u(P)/P = √((2·0,002)² + 0,005²)
        val i = Interprete()
        valor("V = 5±0.01; R = 10±0.05", i)
        val p = incierto("P = V^2/R", i)
        cerca(2.5, p.valorSI)
        cerca(2.5 * sqrt(0.004 * 0.004 + 0.005 * 0.005), p.incertidumbre)
        val c = p.contribuciones()
        assertEquals(listOf("R", "V"), c.map { it.fuente.etiqueta }, "ordenadas de mayor a menor")
        cerca(0.0125, abs(c[0].valor))
        cerca(0.01, abs(c[1].valor))
        cerca(p.incertidumbre * p.incertidumbre, c.sumOf { it.valor * it.valor })
        // el signo: P crece con V y decrece con R
        assertTrue(c.first { it.fuente.etiqueta == "R" }.valor < 0)
    }

    @Test
    fun `JCGM 101 ejemplo 9-2 - modelo aditivo con cuatro entradas normales`() {
        // Y = X₁ + X₂ + X₃ + X₄, Xᵢ ~ N(0, 1): u(y) = 2 y Monte Carlo coincide (es lineal)
        val y = incierto("mc((0±1) + (0±1) + (0±1) + (0±1))")
        assertEquals(0.0, y.valorSI)
        cerca(2.0, y.incertidumbre)
        val mc = y.monteCarlo!!
        assertEquals(100_000, mc.muestras)
        assertEquals(100_000, mc.validas)
        assertTrue(abs(mc.desviacion - 2) < 0.03, "σ de Monte Carlo ${mc.desviacion}")
        assertTrue(abs(mc.media) < 0.03, "${mc.media}")
        // el intervalo del 95 %: ±1,96·2
        assertTrue(abs(mc.superior - 3.92) < 0.08 && abs(mc.inferior + 3.92) < 0.08, "[${mc.inferior}, ${mc.superior}]")
        assertTrue(!mc.apartaLineal)
    }

    @Test
    fun `derivadas de las funciones del lenguaje frente a diferencias centradas`() {
        val i = Interprete()
        valor("z = 1.3±0.001", i)
        val funciones = listOf(
            "sin(z)", "cos(z)", "tan(z)", "asin(z/3)", "acos(z/3)", "atan(z)", "sinh(z)", "cosh(z)", "tanh(z)", "asinh(z)", "acosh(z)",
            "atanh(z/3)", "exp(z)", "e^z", "ln(z)", "log(z)", "log2(z)", "log(z, 3)", "log(5, z)", "sqrt(z)", "cbrt(z)", "root(z, 3)",
            "root(5, z)", "abs(z)", "abs(-z)", "z^3", "3^z", "z^z", "pow(z, 2.5)", "pow(2.5, z)", "hypot(z, 1)", "atan2(z, 1)", "atan2(1, z)",
            "deg(z)", "rad(z)", "gamma(z)", "erf(z)", "lgamma(z)", "mod(z, 0.7)", "rem(z, 0.7)", "max(z, 1)", "min(z, 1)", "-z", "z%",
            "1/z", "2 - z", "z/(1 + z)", "sum(z^k, k, 1, 3)",
        )
        for (modo in listOf(ModoAngulo.RADIANES, ModoAngulo.GRADOS)) {
            i.contexto.modoAngulo = modo
            for (f in funciones) {
                val r = incierto(f, i)
                val h = 1e-5
                val mas = (valor(f.replace("z", "(1.3+$h)"), i) as Valor.Escalar).valor
                val menos = (valor(f.replace("z", "(1.3-$h)"), i) as Valor.Escalar).valor
                val derivada = (mas - menos) / (2 * h)
                cerca(abs(derivada) * 0.001, r.incertidumbre, 1e-6, "$f en $modo")
            }
        }
    }

    @Test
    fun `las funciones redondeadas tienen derivada nula y las de enteros se rechazan`() {
        val i = Interprete()
        valor("x = 2.4±0.1", i)
        for (f in listOf("floor(x)", "ceil(x)", "round(x)", "trunc(x)", "sign(x)")) assertEquals(0.0, incierto(f, i).incertidumbre, f)
        assertTrue("incertidumbre" in error("fact(x)", i))
        assertTrue("incertidumbre" in error("nCr(x, 2)", i))
    }

    @Test
    fun `con unidades - el pendulo y las conversiones`() {
        val i = Interprete()
        valor("L = (1.000±0.002){m}; T = (2.006±0.004){s}", i)
        val g = incierto("g = 4*pi^2*L/T^2", i)
        val m = assertIs<Valor.Magnitud>(g.central)
        assertEquals(es.rafael.calcnumerica.core.common.Dimension(m = 1, s = -2), m.dimension)
        val g0 = 4 * PI * PI / (2.006 * 2.006)
        cerca(g0, g.valorSI)
        cerca(g0 * sqrt(0.002 * 0.002 + (2 * 0.004 / 2.006) * (2 * 0.004 / 2.006)), g.incertidumbre)
        // la incertidumbre de una magnitud está en SI: (100 ± 2) km/h = (27,78 ± 0,56) m/s
        val v = incierto("(100±2){km/h} → {m/s}")
        cerca(100 / 3.6, v.valorSI)
        cerca(2 / 3.6, v.incertidumbre)
        // con la unidad pegada al valor: la incertidumbre (sin unidad) está en la misma unidad
        val a = incierto("9.81{m/s^2} ± 0.02")
        cerca(0.02, a.incertidumbre)
        // o con su propia unidad, de la misma dimensión: (100 km/h) ± 0,5 m/s
        cerca(0.5, incierto("100{km/h} ± 0.5{m/s}").incertidumbre)
        // una temperatura (con el cero desplazado) solo se convierte: 25 ± 0,5 °C = 77 ± 0,9 °F
        val t = incierto("(25±0.5){°C} → {°F}")
        cerca(298.15, t.valorSI)
        cerca(0.5, t.incertidumbre)
        // la unidad solo en la incertidumbre no tiene sentido
        assertTrue("(9.81±0.02){" in error("9.81 ± 0.02{m/s^2}"))
        // dimensiones distintas
        assertTrue("dimensi" in error("9.81{m/s^2} ± 0.02{s}"))
    }

    @Test
    fun `Monte Carlo coincide en lo lineal y avisa cuando la aproximacion lineal no vale`() {
        val i = Interprete()
        valor("x = 2±0.01; y = 3±0.02", i)
        val lineal = incierto("mc(3*x + 2*y)", i)
        val mc = lineal.monteCarlo!!
        assertTrue(abs(mc.desviacion / lineal.incertidumbre - 1) < 0.02, "${mc.desviacion} frente a ${lineal.incertidumbre}")
        assertTrue(!mc.apartaLineal)
        // reproducible: la misma semilla interna
        assertEquals(mc, incierto("mc(3*x + 2*y)", i).monteCarlo)
        // casi lineal (u pequeña frente a x): x²
        assertTrue(!incierto("mc(x^2)", i).monteCarlo!!.apartaLineal)
        // 1/x con x = 0,1 ± 0,05: la aproximación lineal (u = 5) no vale
        valor("z = 0.1±0.05", i)
        val inv = incierto("mc(1/z)", i)
        cerca(5.0, inv.incertidumbre)
        assertTrue(inv.monteCarlo!!.apartaLineal)
        // (w − 1)² en w = 1: u lineal 0, pero no es exacto
        valor("w = 1±0.1", i)
        val cuad = incierto("mc((w - 1)^2)", i)
        assertEquals(0.0, cuad.incertidumbre)
        assertTrue(cuad.monteCarlo!!.apartaLineal)
        assertTrue(cuad.monteCarlo.desviacion > 0.005)
        // muestras fuera del dominio: √q con q = 0,01 ± 0,02
        valor("q = 0.01±0.02", i)
        val raiz = incierto("mc(sqrt(q))", i)
        assertTrue(raiz.monteCarlo!!.validas < raiz.monteCarlo.muestras)
        assertTrue(raiz.monteCarlo.apartaLineal)
        // el número de muestras
        assertEquals(2000, incierto("mc(x^2, 2000)", i).monteCarlo!!.muestras)
        assertTrue("muestras" in error("mc(x^2, 10)", i))
        // sin incertidumbre no hay nada que comprobar; mc no se anida
        assertTrue("incertidumbre" in error("mc(2 + 3)"))
        assertTrue("anidar" in error("mc(mc(x), 2000)", i))
        // un literal dentro de mc y una variable viva: también se muestrean
        valor("r = x^2", i)
        assertTrue(!incierto("mc(r + (1±0.1))", i).monteCarlo!!.apartaLineal)
    }

    @Test
    fun `Monte Carlo con unidades y con una funcion de usuario`() {
        val i = Interprete()
        valor("L = (1.000±0.002){m}; T = (2.006±0.004){s}; f(a, b) = 4*pi^2*a/b^2", i)
        val g = incierto("mc(f(L, T))", i)
        assertIs<Valor.Magnitud>(g.central)
        val mc = g.monteCarlo!!
        assertTrue(abs(mc.media / g.valorSI - 1) < 1e-3)
        assertTrue(abs(mc.desviacion / g.incertidumbre - 1) < 0.02)
        assertTrue(!mc.apartaLineal)
    }

    @Test
    fun `la comprobacion de Monte Carlo de la ultima sentencia, sin efectos`() {
        val i = Interprete()
        valor("x = 0.1±0.05", i)
        valor("y = 1/x", i)
        val r = i.monteCarlo("y = 1/x")
        val v = assertIs<Valor.Incierto>(assertIs<Resultado.Exito<Valor>>(r).valor)
        assertTrue(v.monteCarlo!!.apartaLineal)
        // no tocó ni Ans ni las definiciones
        assertNull(assertIs<Valor.Incierto>(i.contexto.ans).monteCarlo)
        assertIs<Resultado.Fallo>(i.monteCarlo("f(t) = t"))
        assertIs<Resultado.Fallo>(i.monteCarlo("2 + 3"))
    }

    @Test
    fun `escala 1e-8 y 1e8 - la incertidumbre relativa no cambia`() {
        for (s in listOf(1e-8, 1.0, 1e8)) {
            val i = Interprete()
            valor("x = ${s}±${s * 2e-3}", i)
            val r = incierto("x^2/(x + x)", i)
            cerca(s / 2, r.valorSI, 1e-14)
            cerca(1e-3 * s, r.incertidumbre, 1e-10, "escala $s")
            val mc = incierto("mc(x^3)", i).monteCarlo!!
            assertTrue(abs(mc.desviacion / (3 * s * s * s * 2e-3) - 1) < 0.02)
        }
    }

    @Test
    fun `las variables con incertidumbre se guardan y se restauran con sus dependencias`() {
        val i = Interprete()
        valor("x = 2±0.1; y = x^2", i)
        val definiciones = i.contexto.exportarDefiniciones()
        val j = Interprete()
        assertTrue(j.restaurar(definiciones).isEmpty())
        assertEquals(0.0, incierto("y - x^2", j).incertidumbre)
        assertEquals(0.0, incierto("x - x", j).incertidumbre)
        // la etiqueta de la entrada es el nombre de la variable, también al guardar un resultado con «Guardar en variable»
        assertEquals("x", incierto("x", j).fuentes.single().etiqueta)
        val k = Interprete()
        val v = incierto("3±0.2", k)
        assertNull(v.fuentes.single().etiqueta)
        assertNull(k.contexto.definirConstante("masa", v))
        assertEquals("masa", incierto("masa", k).fuentes.single().etiqueta)
    }

    @Test
    fun `errores claros`() {
        assertTrue("negativa" in error("1 ± -0.1"))
        assertTrue("ya tiene incertidumbre" in error("x = 1±0.1; x ± 0.2"))
        assertTrue("ya tiene incertidumbre" in error("(1±0.1)±0.2"))
        assertTrue("incertidumbre" in error("2 ± (1±0.1)"))
        assertTrue("incertidumbre" in error("[1±0.1, 2]"))
        assertTrue("infinita" in error("sqrt(0±0.1)"))
        assertTrue("real" in error("sqrt(-1±0.1)"))
        assertTrue("incertidumbre" in error("(1±0.1)!"))
        assertTrue("incertidumbre" in error("(2±0.1) + i"))
        // métodos y gráficas: con su valor central no tendrían en cuenta la incertidumbre
        assertTrue("incertidumbre" in error("solve(t*(1±0.1) - 1, t, 0, 2)"))
        val i = Interprete()
        valor("a = 2±0.1", i)
        assertTrue("incertidumbre" in error("integral(a*t, t, 0, 1)", i))
        val compilado = CompiladorReal.compilar("a*x", listOf("x"), i.contexto)
        assertTrue(compilado is Analizado.Error && "incertidumbre" in compilado.error.mensaje, "$compilado")
        assertTrue("incertidumbre" in (CompiladorReal.compilar("x ± 1", listOf("x"), i.contexto) as Analizado.Error).error.mensaje)
    }

    @Test
    fun `la incertidumbre de una suma de cosenos sigue la regla de la cadena en grados`() {
        val i = Interprete()
        i.contexto.modoAngulo = ModoAngulo.GRADOS
        val r = incierto("cos(60±1)", i)
        cerca(0.5, r.valorSI, 1e-15)
        cerca(sqrt(3.0) / 2 * PI / 180, r.incertidumbre)
        // con unidad de ángulo explícita: (60 ± 1)° en el modo radianes
        val j = Interprete()
        cerca(sqrt(3.0) / 2 * PI / 180, incierto("cos((60±1){°})", j).incertidumbre)
        cerca(cos(PI / 3), incierto("cos((60±1){°})", j).valorSI, 1e-15)
    }
}
