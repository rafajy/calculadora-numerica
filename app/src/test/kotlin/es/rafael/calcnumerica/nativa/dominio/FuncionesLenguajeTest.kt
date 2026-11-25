package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.expr.funcionesAmpliadas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El catálogo de funciones del lenguaje (fase 16A): están las 46 de SPEC §3 y cada ejemplo da lo que dice, con el formato de la pantalla. */
class FuncionesLenguajeTest {
    private val spec = (
        "abs acos acosh arg asin asinh atan atan2 atanh cbrt ceil cond conj cos cosh det deg exp fact floor hypot im ln log log2 matnorm max min " +
            "mod nCr nPr pow rad rank re rem root round sign sin sinh sqrt tan tanh trace trunc"
        ).split(' ')

    @Test
    fun estanLasDeSpecUnaVezYLasConstantes() {
        val nombres = FuncionesLenguaje.TODAS.map { it.nombre }
        assertEquals(nombres.size, nombres.toSet().size)
        val fisica = FuncionesLenguaje.de(GrupoFuncion.FISICA).map { it.nombre }.toSet() // fase 17H: constantes y unidades
        assertEquals(spec.toSet(), nombres.toSet() - setOf("pi", "e", "i") - funcionesAmpliadas - fisica - FuncionesLenguaje.OPERADORES)
        // las 18 constantes de CODATA del núcleo, todas
        assertEquals(es.rafael.calcnumerica.core.units.ConstantesFisicas.TODAS.map { it.nombre }.toSet(), fisica - setOf("{}", "→"))
        // y todas las ampliadas de la fase 17 (polinomios…) también están, con su descripción y su ejemplo
        assertEquals(funcionesAmpliadas, nombres.toSet() intersect funcionesAmpliadas)
        assertEquals(46, spec.size)
    }

    @Test
    fun cadaEjemploDaSuResultado() {
        val fallos = FuncionesLenguaje.TODAS.mapNotNull { f ->
            val (texto, _) = Ayuda.calcular(EjemploAyuda(f.ejemplo, f.resultado))
            if (texto == f.resultado) null else "${f.nombre}: «${f.ejemplo}» da «$texto», el catálogo dice «${f.resultado}»"
        }
        assertTrue("ejemplos que no coinciden:\n" + fallos.joinToString("\n"), fallos.isEmpty())
    }

    @Test
    fun losMetodosNumericosTienenSuGrupo() {
        // fase 19A: solve, integral y deriv, en «Todas f(x)» → «Métodos numéricos»
        // fase 19L: laplace e ilaplace
        assertEquals(listOf("solve", "integral", "deriv", "laplace", "ilaplace"), FuncionesLenguaje.de(GrupoFuncion.METODOS).map { it.nombre })
    }

    @Test
    fun lasFuncionesEspecialesTienenSuGrupo() {
        // fase 19D: las 14 (y 14 más de la 28A), en «Todas f(x)» → «Funciones especiales», con un ejemplo comprobado de cada una (cadaEjemploDaSuResultado)
        assertEquals(
            listOf(
                "gamma", "lgamma", "beta", "erf", "erfc", "erfinv", "besselj", "bessely", "besseli", "besselk", "zeta", "lambertw", "ellipk", "ellipe",
                // fase 28A
                "fresnelc", "fresnels", "airyai", "airybi", "ei", "expint", "sinint", "cosint", "digamma", "legendre", "chebyshevt", "chebyshevu",
                "hermite", "laguerre",
            ),
            FuncionesLenguaje.de(GrupoFuncion.ESPECIALES).map { it.nombre },
        )
    }

    @Test
    fun lasFuncionesDeVectoresTienenSuGrupo() {
        // fase 19E: las 9, en «Todas f(x)» → «Vectores y datos», con un ejemplo comprobado de cada una (cadaEjemploDaSuResultado)
        assertEquals(
            listOf("dot", "cross", "norm", "angle", "proj", "linspace", "cumsum", "diff", "trapz", "range", "map", "filter"),
            FuncionesLenguaje.de(GrupoFuncion.VECTORES).map { it.nombre },
        )
    }

    @Test
    fun mcTieneSuGrupoDeIncertidumbres() {
        // fase 19G: «Todas f(x)» → «Incertidumbres»; su ejemplo se comprueba como los demás (Monte Carlo con semilla interna fija)
        assertEquals(listOf("mc"), FuncionesLenguaje.de(GrupoFuncion.INCERTIDUMBRE).map { it.nombre })
    }

    @Test
    fun lasFuncionesAleatoriasTienenSuGrupo() {
        // fase 19F: las 4, en «Todas f(x)» → «Números aleatorios»; sus ejemplos fijan la semilla, así que se comprueban como los demás
        assertEquals(listOf("rand", "randn", "randi", "seed"), FuncionesLenguaje.de(GrupoFuncion.ALEATORIOS).map { it.nombre })
        for (f in FuncionesLenguaje.de(GrupoFuncion.ALEATORIOS).filter { it.nombre != "seed" }) assertTrue(f.ejemplo, f.ejemplo.startsWith("seed("))
    }

    @Test
    fun cadaGrupoTieneFuncionesYLasFuncionesSeInsertanConParentesis() {
        for (g in GrupoFuncion.entries) assertTrue("$g vacío", FuncionesLenguaje.de(g).isNotEmpty())
        for (f in FuncionesLenguaje.TODAS.filter { it.grupo != GrupoFuncion.CONSTANTES && it.grupo != GrupoFuncion.FISICA && it.nombre !in FuncionesLenguaje.OPERADORES }) {
            assertEquals("${f.nombre}(", f.insertar)
        }
    }

    @Test
    fun laLogicaTieneSuGrupoConLosOperadoresEntreEspacios() {
        // fase 21A
        assertEquals(
            listOf("if", "piecewise", "heaviside", "ind", "isclose", "<", "<=", ">", ">=", "==", "!=", "and", "or", "not"),
            FuncionesLenguaje.de(GrupoFuncion.LOGICA).map { it.nombre },
        )
        assertEquals(" < ", FuncionesLenguaje.TODAS.single { it.nombre == "<" }.insertar)
        assertEquals("not ", FuncionesLenguaje.TODAS.single { it.nombre == "not" }.insertar)
    }
}
