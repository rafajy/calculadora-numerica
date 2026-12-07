package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.plataforma.sincronizado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Valor

/**
 * Resultado de [Analiticidad.analizar]: [analitica] es `true` si la expresión es analítica (derivable en el
 * sentido complejo) salvo en los cortes de rama de las funciones de [conCortes]; [noAnaliticas] son las
 * funciones y operadores que la hacen no analítica (`abs`, `floor`, `max`, `!`…).
 */
class InformeAnaliticidad(val noAnaliticas: List<String>, val conCortes: List<String>) {
    val analitica: Boolean get() = noAnaliticas.isEmpty()
}

/**
 * Analiticidad ESTRUCTURAL de una expresión: ¿se puede usar el paso complejo `f'(x) ≈ Im f(x+ih)/h` (SPEC §5:
 * «solo si la expresión es analítica»)? Recorre el árbol (también el cuerpo de las funciones de usuario que
 * llama) y rechaza lo que no es holomorfo: `abs`, `sign`, redondeos, `mod`/`rem`, `max`/`min`, `hypot`, `atan2`,
 * `re`/`im`/`conj`/`arg` y la combinatoria (`!`, `fact`, `nCr`, `nPr`).
 *
 * Una función con corte de rama (`ln`, `sqrt`, `asin`, `x^y` con exponente no entero…) es analítica fuera de su
 * corte; se señala en [InformeAnaliticidad.conCortes] para que el módulo de derivadas avise si el punto está en
 * el eje real negativo o en |x|>1 (donde la función real ni siquiera existe, así que no hay derivada real).
 */
object Analiticidad {
    /** Analíticas en todo su dominio real (derivables con el paso complejo). */
    internal val ANALITICAS: Set<String> = setOf(
        "sin", "cos", "tan", "sinh", "cosh", "tanh", "asinh", "exp", "deg", "rad", "cbrt",
        "asin", "acos", "atan", "acosh", "atanh", "ln", "log", "log2", "sqrt", "root", "pow",
        // sum y prod (fase 17D): analíticos si su cuerpo lo es (el recorrido entra en él)
        "sum", "prod",
    )

    /** Analíticas con corte de rama. */
    internal val CON_CORTES: Set<String> = setOf("asin", "acos", "atan", "acosh", "atanh", "ln", "log", "log2", "sqrt", "root", "pow", "cbrt")

    /** NO analíticas: dependen del módulo, del signo, de un redondeo o de enteros. */
    internal val NO_ANALITICAS: Set<String> = setOf(
        "abs", "sign", "floor", "ceil", "trunc", "round", "mod", "rem", "max", "min", "hypot", "atan2",
        "re", "im", "conj", "arg", "fact", "nCr", "nPr",
        // fase 19A: métodos numéricos reales (no admiten un argumento complejo)
        "solve", "integral", "deriv",
        // fase 19L: la transformada de Laplace y su inversa (reales)
        "laplace", "ilaplace",
    ) + FuncionesLogicas.NOMBRES + // fase 21A: a trozos y lógica (saltos)
        FuncionesEnteras.ESCALARES + // fase 21C: enteros (no definidas fuera de los enteros)
        FuncionesComaFlotante.NOMBRES + // fase 21D: escalones del double guardado
        FuncionesEspeciales.NOMBRES // fase 19D: reales, sin extensión compleja en la app (el paso complejo no las admite)

    /** Necesitan vectores o matrices (álgebra lineal, polinomios como vectores de coeficientes): no son funciones reales de variable real. */
    internal val DE_MATRICES: Set<String> = setOf("det", "rank", "trace", "cond", "matnorm") + Funciones.MATRICIALES + FuncionesPolinomios.NOMBRES + FuncionesEstadistica.NOMBRES +
        FuncionesVectores.NOMBRES +
        // fase 19F: números aleatorios (cada evaluación da otro valor: no son funciones; el compilador los rechaza con su propio motivo)
        FuncionesAleatorias.NOMBRES +
        // fase 19G: Monte Carlo de un valor con incertidumbre (de la calculadora)
        FuncionesIncertidumbre.NOMBRES +
        // fase 21C: factor, divisors, egcd, crt y cf devuelven (o leen) vectores
        FuncionesEnteras.VECTORIALES

    fun analizar(fuente: String, variables: List<String>, contexto: Contexto = Contexto()): Analizado<InformeAnaliticidad> {
        val nodo = when (val parseo = Parser.parsear(fuente)) {
            is Parseo.Error -> return Analizado.Error(parseo.error)
            is Parseo.Ok -> (parseo.sentencias.singleOrNull() as? SentenciaExpresion)?.nodo
                ?: return Analizado.Error(ErrorNumerico.ExpresionInvalida(0, "se esperaba una sola expresión, sin asignaciones ni definiciones"))
        }
        return Analizado.Ok(sincronizado(contexto) { informe(nodo, variables.toSet(), contexto) })
    }

    /** Analiza la función de usuario [nombre]. */
    fun analizarFuncion(nombre: String, contexto: Contexto): Analizado<InformeAnaliticidad> {
        val f = sincronizado(contexto) { contexto.funcion(nombre) }
            ?: return Analizado.Error(ErrorNumerico.NombreNoDefinido(0, nombre, null))
        return Analizado.Ok(sincronizado(contexto) { informe(f.cuerpo, f.parametros.toSet(), contexto) })
    }

    /** Analiza el árbol [nodo] con las variables [locales] (fase 19L: el cuerpo de `ilaplace`, que se evalúa en s complejos). */
    internal fun analizarNodo(nodo: Nodo, locales: Set<String>, contexto: Contexto): InformeAnaliticidad = sincronizado(contexto) { informe(nodo, locales, contexto) }

    private fun informe(raiz: Nodo, locales: Set<String>, contexto: Contexto): InformeAnaliticidad {
        val no = LinkedHashSet<String>()
        val cortes = LinkedHashSet<String>()
        val visitadas = HashSet<String>()
        val pendientes = ArrayList<Pair<Nodo, Set<String>>>()
        pendientes.add(raiz to locales)
        while (pendientes.isNotEmpty()) {
            val (cuerpo, ambito) = pendientes.removeAt(pendientes.size - 1)
            cuerpo.recorrer { n ->
                when (n) {
                    is Postfijo -> if (n.op == OpPostfijo.FACTORIAL) no.add("!")
                    is Binario -> if (n.op == OpBinario.POT && !esExponenteEntero(n.der)) cortes.add("^")
                    // fase 21A: una comparación o una operación lógica salta de 0 a 1
                    is Comparacion -> no.add(n.op.simbolo)
                    is Logico -> no.add(n.op.simbolo)
                    is Negacion -> no.add("not")
                    is Llamada -> {
                        val nombre = n.nombre
                        if (nombre in ambito) return@recorrer
                        val usuario = contexto.funcion(nombre)
                        val variable = contexto.variable(nombre)
                        when {
                            // una función tabulada es lineal por tramos: no es derivable en los nodos (ni analítica)
                            variable is Contexto.Constante && variable.valor is Valor.FuncionTabulada -> no.add(nombre)
                            usuario != null -> if (visitadas.add(nombre)) pendientes.add(usuario.cuerpo to usuario.parametros.toSet())
                            nombre in NO_ANALITICAS -> no.add(nombre)
                            nombre in DE_MATRICES -> no.add(nombre)
                            nombre in CON_CORTES -> cortes.add(nombre)
                        }
                    }
                    else -> Unit
                }
            }
        }
        return InformeAnaliticidad(no.toList(), cortes.toList())
    }

    private fun esExponenteEntero(n: Nodo): Boolean = n is Numero && n.valor == Math.floor(n.valor)
}
