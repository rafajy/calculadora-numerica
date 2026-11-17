package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.deriv.DeteccionEsquinas
import es.rafael.calcnumerica.core.deriv.Richardson
import es.rafael.calcnumerica.core.deriv.TipoPunto
import es.rafael.calcnumerica.core.quad.GaussKronrodAdaptativo
import es.rafael.calcnumerica.core.quad.PuntosEspeciales
import es.rafael.calcnumerica.core.quad.LimitesInfinitos
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.roots.Automatico
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import es.rafael.calcnumerica.core.transform.FuncionDeS
import es.rafael.calcnumerica.core.transform.Laplace
import es.rafael.calcnumerica.core.transform.TransformadaLaplace

/** Lo que da un método escrito en una expresión: el valor, su error estimado y el método que lo calculó. */
internal class SalidaMetodo(val valor: Double, val error: ErrorEstimado?, val metodo: MetodoId)

/** Por qué falló: el [texto] para el usuario (sin punto final) y si fue porque la expresión no está definida en algún punto. */
internal class FalloMetodo(val texto: String, val noDefinida: Boolean)

/**
 * Métodos numéricos en la calculadora (fase 19A), con la misma forma que `sum(expr, k, a, b)`: el 2.º argumento es el NOMBRE de una variable que
 * solo vale dentro de la expresión (no cambia la del proyecto con el mismo nombre).
 *
 * - `solve(expr, x, a, b)`: raíz en [a, b] con **TOMS 748** (Alefeld, Potra y Shi, *ACM TOMS* 21, 1995), que exige cambio de signo;
 *   `solve(expr, x, x0)`: desde un punto, con el **método automático protegido** de la fase 3A (busca un encierro y, si no, Newton amortiguado).
 * - `integral(expr, x, a, b)`: **Gauss–Kronrod 7/15 adaptativo** (Piessens et al., QUADPACK, 1983); con `inf` o `-inf` en un límite, el cambio de
 *   variable de la fase 4C sobre Gauss–Kronrod global.
 * - `deriv(expr, x, x0)` y `deriv(expr, x, x0, n)` con n de 1 a 4: diferencias centradas con **extrapolación de Richardson** y paso automático
 *   (Ridders, 1982; fase 4A).
 * - `laplace(f, t, s)`: la transformada de Laplace F(s) = ∫₀^∞ e^(−st)·f(t) dt con la cuadratura de intervalo infinito; `ilaplace(F, s, t)`: la
 *   inversa f(t) con el contorno fijo de **Talbot** (Abate y Whitt, 2006), que evalúa F en s complejos (fase 19L; ver `transform.Laplace`).
 *
 * El [Evaluador] y el compilador real las tratan aparte (`Llamada.indiceLigado`); esta entrada las registra (nombre reservado, aridad, catálogo),
 * explica el error si se escriben mal y ejecuta el método. Si el método no converge, el error dice por qué (sin encierro, no converge, función no
 * definida): nunca se devuelve un número dudoso.
 */
internal object FuncionesMetodos {
    val NOMBRES: Set<String> = setOf("solve", "integral", "deriv", "laplace", "ilaplace")

    private val ARIDAD = mapOf("solve" to 3..4, "integral" to 4..4, "deriv" to 3..4, "laplace" to 3..3, "ilaplace" to 3..3)

    /** Ejemplo de cada una, para el mensaje de error. */
    private val EJEMPLO = mapOf(
        "solve" to "solve(x^2-2, x, 0, 2)", "integral" to "integral(x^2, x, 0, 1)", "deriv" to "deriv(sin(x), x, 0)",
        "laplace" to "laplace(exp(-t), t, 2)", "ilaplace" to "ilaplace(1/(s+1), s, 1)",
    )

    /** Tolerancias: las más finas que el método alcanza sin pedir lo imposible (el suelo de redondeo lo pone cada método). */
    private val PARAMETROS_RAIZ = ParametrosRaiz(tolAbs = 1e-300, tolRel = 4e-16, maxIter = 500)
    private val PARAMETROS_INTEGRAL = ParametrosIntegral(tolAbs = 0.0, tolRel = 1e-13)

    fun admite(nombre: String, argumentos: Int): Boolean = ARIDAD[nombre]?.contains(argumentos) == true

    fun anadir(m: MutableMap<String, Funcion>) {
        for (n in NOMBRES) {
            val aridad = ARIDAD.getValue(n)
            m[n] = Funcion(n, aridad.first, aridad.last) { _, p, _ -> falla(p, errorNombre(n)) }
        }
    }

    /** El mensaje cuando el 2.º argumento no es un nombre. */
    fun errorNombre(nombre: String) = "«$nombre»: el 2.º argumento es el NOMBRE de la variable, como en ${EJEMPLO[nombre]}"

    /**
     * `inf` → +∞ y `-inf` → −∞ (solo en los límites de `integral`), si `inf` no es un nombre del proyecto; `null` si el nodo no es ninguno de los dos.
     */
    fun infinito(n: Nodo, esConocido: (String) -> Boolean): Double? {
        if (esConocido("inf")) return null
        return when {
            n is Identificador && n.nombre == "inf" -> Double.POSITIVE_INFINITY
            n is Unario && (n.operando as? Identificador)?.nombre == "inf" ->
                if (n.op == OpUnario.NEG) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
            else -> null
        }
    }

    /** El orden de `deriv`, o el error. */
    private fun orden(v: Double): Int? = if (v == kotlin.math.floor(v) && v in 1.0..4.0) v.toInt() else null

    /**
     * Ejecuta el método [nombre] sobre [f] con los argumentos numéricos [numeros] (los que siguen al nombre de la variable). Devuelve la salida o el error
     * con el nombre de la función delante. Las interrupciones (cancelación, límites, memoria) no se convierten en error: se relanzan, para que paren
     * todo el cálculo.
     */
    fun calcular(
        nombre: String,
        f: FuncionEscalar,
        numeros: DoubleArray,
        ctx: ContextoCalculo,
        fc: FuncionDeS? = null,
        /** Fase 21A: los saltos de una función a trozos en (a, b): `integral` los usa como puntos especiales. */
        saltos: DoubleArray = DoubleArray(0),
    ): Pair<SalidaMetodo?, FalloMetodo?> {
        val r: Resultado<*> = when (nombre) {
            "solve" -> {
                if (numeros.size == 2) Toms748.resolver(f, minOf(numeros[0], numeros[1]), maxOf(numeros[0], numeros[1]), PARAMETROS_RAIZ, ctx)
                else Automatico.resolver(f, null, null, numeros[0], PARAMETROS_RAIZ, ctx)
            }
            "integral" -> {
                val (a, b) = numeros[0] to numeros[1]
                val dentro = saltos.filter { it > minOf(a, b) && it < maxOf(a, b) }.toDoubleArray()
                if (a.isFinite() && b.isFinite() && dentro.isNotEmpty()) {
                    PuntosEspeciales.integrar(MetodoId.INTEG_GK_ADAPTATIVO, f, a, b, dentro, PARAMETROS_INTEGRAL, 1, ctx)
                } else if (a.isFinite() && b.isFinite()) GaussKronrodAdaptativo.integrar(f, a, b, PARAMETROS_INTEGRAL, ctx)
                else LimitesInfinitos.integrar(f, a, b, PARAMETROS_INTEGRAL, ctx)
            }
            "deriv" -> {
                val n = (if (numeros.size == 2) orden(numeros[1]) else 1)
                    ?: return null to FalloMetodo("el orden debe ser un entero de 1 a 4", false)
                Richardson.derivar(f, numeros[0], n, null, Richardson.NIVELES_PREDETERMINADOS, ctx)
            }
            "laplace" -> Laplace.directa(f, doubleArrayOf(numeros[0]), ctx)
            "ilaplace" -> {
                if (!(numeros[0] > 0.0)) return null to FalloMetodo("t debe ser mayor que 0", false)
                Laplace.inversa(fc!!, doubleArrayOf(numeros[0]), MetodoId.LAPLACE_TALBOT, ctx = ctx)
            }
            else -> throw IllegalArgumentException(nombre)
        }
        return when (r) {
            is Resultado.Exito<*> -> {
                val v = when (val valor = r.valor) {
                    is es.rafael.calcnumerica.core.roots.Raiz -> valor.x
                    is es.rafael.calcnumerica.core.quad.Integral -> valor.valor
                    is es.rafael.calcnumerica.core.common.Valor.Escalar -> valor.valor
                    is TransformadaLaplace -> valor.valores[0]!!
                    else -> throw IllegalStateException("salida inesperada de $nombre: $valor")
                }
                // una derivada con un valor aunque f no sea derivable (|x| en 0 da 0 con diferencias centradas): se comprueba el punto (fase 4A)
                if (nombre == "deriv") noDerivable(f, numeros[0], ctx)?.let { return null to FalloMetodo(it, false) }
                SalidaMetodo(v, r.errorEstimado, r.metodo) to null
            }
            is Resultado.Fallo -> {
                if (esInterrupcion(r.error)) throw InterrupcionCalculo(r.error)
                null to FalloMetodo(r.error.mensaje.trimEnd('.'), r.error is ErrorNumerico.FuncionNoDefinida)
            }
        }
    }

    /** Si la detección de esquinas de la fase 4A dice que f no es derivable en [x] (esquina, salto, tangente vertical…), por qué; si no, `null`. */
    private fun noDerivable(f: FuncionEscalar, x: Double, ctx: ContextoCalculo): String? {
        val r = DeteccionEsquinas.analizar(f, x, ctx)
        if (r !is Resultado.Exito || r.valor.tipo == TipoPunto.DERIVABLE) return null
        return r.avisos.firstOrNull()?.mensaje?.trimEnd('.')
    }

    private fun esInterrupcion(e: ErrorNumerico) =
        e is ErrorNumerico.Cancelado || e is ErrorNumerico.LimiteTiempo || e is ErrorNumerico.LimiteEvaluaciones || e is ErrorNumerico.MemoriaInsuficiente
}
