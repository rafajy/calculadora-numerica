package es.rafael.calcnumerica.nativa.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * La Ayuda (SPEC §2, PLAN 15A «ejemplos de Ayuda ejecutables»): cada ejemplo se calcula con el intérprete de la calculadora, en un proyecto vacío, y
 * debe verse EXACTAMENTE lo que la Ayuda dice (y el mismo exacto debajo, si lo anuncia). Los esperados de `ayuda.json` se escribieron a mano con la
 * matemática, no copiando la salida del motor.
 */
class AyudaTest {
    private val secciones by lazy { Ayuda.leer(File("src/main/res/raw/ayuda.json").readText(Charsets.UTF_8)) }

    @Test
    fun cadaEjemploDaLoQueLaAyudaDice() {
        val fallos = secciones.flatMap { s -> s.ejemplos.map { s.id to it } }.mapNotNull { (id, e) ->
            val (texto, exacto) = Ayuda.calcular(e)
            if (texto == e.esperado && (e.exacto == null || exacto == e.exacto)) null
            else "[$id] «${e.entrada}»: se ve «$texto»${exacto?.let { " (exacto $it)" }.orEmpty()}, la Ayuda dice «${e.esperado}»${e.exacto?.let { " (exacto $it)" }.orEmpty()}"
        }
        assertTrue("ejemplos que no coinciden (${fallos.size}):\n" + fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test
    fun laAyudaEstaCompletaYTieneEjemplos() {
        assertEquals(secciones.size, secciones.map { it.id }.toSet().size)
        assertTrue(secciones.all { it.titulo.isNotBlank() && it.parrafos.isNotEmpty() && it.parrafos.all(String::isNotBlank) })
        assertTrue(secciones.sumOf { it.ejemplos.size } >= 30)
        // lo que pide SPEC §2/§3: lenguaje, exactos, ángulos, variables, complejos, matrices, proyectos y niveles
        assertTrue(secciones.map { it.id }.containsAll(listOf("operadores", "funciones", "exactos", "angulos", "variables", "complejos", "matrices", "proyectos", "niveles")))
    }

    @Test
    fun lasFuncionesEspecialesTienenSuSeccion() {
        // fase 19D: una sección que nombra las 14, con ejemplos comprobados (cadaEjemploDaLoQueLaAyudaDice)
        val s = secciones.first { it.id == "especiales" }
        val texto = s.parrafos.joinToString(" ")
        for (f in FuncionesLenguaje.de(GrupoFuncion.ESPECIALES)) assertTrue("la sección no nombra «${f.nombre}»", f.nombre in texto)
        assertTrue(s.ejemplos.size >= 6)
    }

    @Test
    fun lasFuncionesDeVectoresEstanEnLaSeccionDeVectoresYMatrices() {
        // fase 19E: la sección «Vectores y matrices» nombra las 9 y tiene ejemplos comprobados de ellas
        val s = secciones.first { it.id == "matrices" }
        val texto = s.parrafos.joinToString(" ")
        val nombres = FuncionesLenguaje.de(GrupoFuncion.VECTORES).map { it.nombre }
        for (n in nombres) assertTrue("la sección no nombra «$n»", n in texto)
        assertTrue(s.ejemplos.count { e -> nombres.any { e.entrada.startsWith("$it(") } } >= 4)
    }

    @Test
    fun losNumerosAleatoriosTienenSuSeccionConEjemplosReproducibles() {
        // fase 19F: la sección nombra las 4 funciones y Monte Carlo; sus ejemplos fijan la semilla (se comprueban con todos los demás)
        val s = secciones.first { it.id == "aleatorios" }
        val texto = s.parrafos.joinToString(" ")
        for (f in FuncionesLenguaje.de(GrupoFuncion.ALEATORIOS)) assertTrue("la sección no nombra «${f.nombre}»", f.nombre in texto)
        assertTrue("Monte Carlo" in texto && "Halton" in texto)
        assertTrue(s.ejemplos.size >= 4 && s.ejemplos.all { it.entrada.startsWith("seed(") })
    }

    @Test
    fun lasIncertidumbresTienenSuSeccionConEjemplos() {
        // fase 19G: ±, las dependencias, las unidades y Monte Carlo (mc y el botón); los ejemplos se comprueban con todos los demás
        val s = secciones.first { it.id == "incertidumbres" }
        val texto = s.parrafos.joinToString(" ")
        for (t in listOf("±", "+/-", "GUM", "x − x", "mc(expr)", "Comprobar con Monte Carlo", "10 %", "{m/s^2}")) assertTrue("la sección no dice «$t»", t in texto)
        assertTrue(s.ejemplos.size >= 4 && s.ejemplos.count { "±" in it.entrada } >= 4)
        assertTrue(s.ejemplos.any { it.entrada.contains("mc(") })
    }

    @Test
    fun lasIteracionesTienenSuSeccion() {
        // fase 19H: el módulo, la telaraña, la estabilidad, Lyapunov y la bifurcación; los ejemplos componen g en la calculadora
        val s = secciones.first { it.id == "iteraciones" }
        val texto = s.parrafos.joinToString(" ")
        for (t in listOf("Iteraciones", "telaraña", "|g′| < 1", "Lyapunov", "ln 2", "1 + √6", "Bifurcación")) assertTrue("la sección no dice «$t»", t in texto)
        assertTrue(s.ejemplos.size >= 2 && s.ejemplos.any { "g(g(" in it.entrada })
    }

    @Test
    fun laTransformadaDeLaplaceTieneSuSeccion() {
        // fase 19L: el módulo, los dos métodos de la inversa, sus límites (σ, el salto) y las funciones de la calculadora
        val s = secciones.first { it.id == "laplace" }
        val texto = s.parrafos.joinToString(" ")
        for (t in listOf("Transformada de Laplace", "Talbot", "Stehfest", "Desplazamiento σ", "e^(−s)/s", "salto")) assertTrue("la sección no dice «$t»", t in texto)
        assertTrue(s.ejemplos.size >= 2 && s.ejemplos.all { "ilaplace(" in it.entrada })
        val metodos = secciones.first { it.id == "metodos" }
        assertTrue(metodos.parrafos.any { "laplace(f, t, s)" in it && "ilaplace(F, s, t)" in it })
    }

    @Test
    fun elAjusteDeDatosTieneSuSeccion() {
        // fase 19M: los cuatro ajustes, las funciones base y la base que sobra
        val texto = secciones.first { it.id == "ajuste" }.parrafos.joinToString(" ")
        for (t in listOf("Ajuste con funciones base", "Levenberg-Marquardt", "robusta", "valores iniciales", "sobra", "número de condición", "Guardar como función")) assertTrue("la sección no dice «$t»", t in texto)
    }

    @Test
    fun lasFuncionesDeLaCalculadoraEstanTodasNombradas() {
        val texto = secciones.first { it.id == "funciones" }.parrafos.joinToString(" ")
        val spec = (
            "abs acos acosh arg asin asinh atan atan2 atanh cbrt ceil cond conj cos cosh det deg exp fact floor hypot im ln log log2 matnorm max min " +
                "mod nCr nPr pow rad rank re rem root round sign sin sinh sqrt tan tanh trace trunc"
            ).split(' ')
        val faltan = spec.filter { f -> !Regex("(^|[^A-Za-z0-9])${Regex.escape(f)}([^A-Za-z0-9]|$)").containsMatchIn(texto) }
        assertTrue("funciones de SPEC §3 que la Ayuda no nombra: $faltan", faltan.isEmpty())
    }

    @Test
    fun unEjemploQueNoCoincideSeDetecta() {
        val (texto, _) = Ayuda.calcular(EjemploAyuda("2^3^2", "64"))
        assertEquals("512", texto)
        assertTrue(Ayuda.calcular(EjemploAyuda("1/0 +", "x")).first.startsWith("error: "))
    }
}
