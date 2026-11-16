package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Un interpolante ya construido: se evalúa, se escribe término a término ([formulaLegible]) y se copia a precisión completa
 * ([copiaCompleta]; [expresion] si cabe en UNA expresión del lenguaje, la que se guarda como función `p(x) = …`).
 */
sealed interface Interpolante {
    /** El valor del interpolante en [x] (un spline fuera de su dominio da NaN: no se extrapola). */
    fun evaluar(x: Double): Double

    /**
     * La fórmula término a término, con los números escritos por [formato]: una línea (un polinomio de más de [FormulaLegible.MAX_TERMINOS]
     * términos solo se resume) o, en el spline, una por tramo hasta [maxLineas] (y una última que dice cuántos faltan).
     */
    fun formulaLegible(formato: (Double) -> String = FormulaLegible::corto, maxLineas: Int = 200): List<String>

    /**
     * El interpolante como expresión del lenguaje en la variable `x`, con todos los dígitos (la representación más corta que recupera cada
     * `double`), o `null` si no cabe en una ([motivoSinExpresion] dice por qué).
     */
    fun expresion(): String?

    fun motivoSinExpresion(): String?

    /** Todo el interpolante a precisión completa (la expresión, o un tramo por línea en el spline): lo que se copia al portapapeles. */
    fun copiaCompleta(): String
}

/**
 * Resultado de interpolar: el [interpolante] y sus [valores] en los [puntos] pedidos. Salidas (todas guardables en una variable): los valores
 * (si se pidieron), los coeficientes y, en el spline, la función tabulada que lo reproduce bit a bit y la tabla de tramos.
 */
class ResultadoInterpolacion internal constructor(
    val interpolante: Interpolante,
    puntos: DoubleArray,
    valores: DoubleArray,
) : ConSalidas {
    private val p = puntos.copyOf()
    private val v = valores.copyOf()
    val puntos: DoubleArray get() = p.copyOf()
    val valores: DoubleArray get() = v.copyOf()

    override fun salidas(): List<Salida> = buildList {
        if (v.size == 1) add(Salida("valor interpolado", Valor.Escalar(v[0])))
        else if (v.size > 1) add(Salida("valores en los puntos", Valor.Vector(v)))
        when (val i = interpolante) {
            is PolinomioNewton -> {
                add(Salida(if (i.esHermite) "coeficientes de Newton (nodos repetidos)" else "coeficientes de Newton", Valor.Vector(i.coeficientes())))
                add(Salida("nodos", Valor.Vector(i.nodos())))
                i.enPotencias()?.let { add(Salida("coeficientes en potencias de x (a₀, a₁…)", Valor.Vector(it))) }
            }
            is PolinomioLagrange -> {
                add(Salida("pesos baricéntricos", Valor.Vector(i.pesos())))
                add(Salida("nodos", Valor.Vector(i.nodos())))
            }
            is SplineCubico -> {
                add(Salida("spline (función tabulada)", i.funcion))
                add(Salida("tramos", i.tablaTramos()))
            }
            is PolinomioAjustado, is ModeloAjustado, is CombinacionBases -> Unit // son de un ajuste: sus salidas están en ResultadoAjuste
        }
    }

    override fun toString() = "ResultadoInterpolacion($interpolante)"
}

/** Comprobaciones de entrada y cierre comunes a los cuatro métodos. */
internal object ComunInterpolacion {
    fun porOmision(): ContextoCalculo = ContextoLimitado(Limites.Predeterminados)

    /** Comprueba longitudes, finitud y abscisas distintas ([ordenadas]: estrictamente crecientes, lo que pide el spline). */
    /** Un polinomio interpolador de más nodos no tiene sentido (grado enorme, O(n²) operaciones): para muchos datos está el spline. */
    const val MAX_NODOS_POLINOMIO = 5000

    fun validar(x: DoubleArray, y: DoubleArray, minimo: Int, ordenadas: Boolean): ErrorNumerico? {
        if (!ordenadas && x.size > MAX_NODOS_POLINOMIO) {
            return ErrorNumerico.ParametroInvalido("datos", "hay ${x.size} puntos y un polinomio interpolador admite como mucho $MAX_NODOS_POLINOMIO (tendría un grado absurdo); para tantos datos usa el spline cúbico")
        }
        if (x.size < minimo) {
            return ErrorNumerico.ParametroInvalido("datos", if (minimo == 1) "hace falta al menos un punto" else "hacen falta al menos $minimo puntos")
        }
        if (x.size != y.size) return ErrorNumerico.ParametroInvalido("datos", "hay ${x.size} abscisas y ${y.size} ordenadas")
        for (i in x.indices) {
            if (!x[i].isFinite() || !y[i].isFinite()) return ErrorNumerico.ParametroInvalido("datos", "el punto ${i + 1} no es finito")
        }
        if (ordenadas) {
            for (i in 1 until x.size) {
                if (!(x[i] > x[i - 1])) {
                    return ErrorNumerico.ParametroInvalido("datos", "las abscisas deben ser estrictamente crecientes y no lo son en el punto ${i + 1} (x = ${FormulaLegible.corto(x[i])})")
                }
            }
        } else {
            val orden = x.indices.sortedBy { x[it] }
            for (k in 1 until orden.size) {
                if (x[orden[k]] == x[orden[k - 1]]) {
                    val (a, b) = minOf(orden[k], orden[k - 1]) + 1 to maxOf(orden[k], orden[k - 1]) + 1
                    return ErrorNumerico.ParametroInvalido("datos", "la abscisa x = ${FormulaLegible.corto(x[orden[k]])} está repetida (puntos $a y $b): un polinomio interpolador necesita nodos distintos")
                }
            }
        }
        return null
    }

    fun validarPuntos(puntos: DoubleArray): ErrorNumerico? =
        if (puntos.all { it.isFinite() }) null else ErrorNumerico.ParametroInvalido("puntos de evaluación", "hay un punto que no es finito")

    /**
     * Cierra un interpolante: evalúa en los [puntos], comprueba que reproduce los datos (y las derivadas en Hermite) y añade los avisos de
     * extrapolación y de Runge. Es un método directo: sin iteraciones ni error estimado (el error de interpolación depende de f, que no se conoce).
     */
    fun cerrar(
        metodo: MetodoId,
        interp: Interpolante,
        x: DoubleArray,
        y: DoubleArray,
        puntos: DoubleArray,
        ctx: ContextoCalculo,
        avisosPrevios: List<Aviso> = emptyList(),
        derivadas: DoubleArray? = null,
    ): Resultado<ResultadoInterpolacion> {
        val avisos = ArrayList(avisosPrevios)
        val valores = DoubleArray(puntos.size)
        for (k in puntos.indices) {
            if (k % 256 == 0) ctx.punto()
            valores[k] = interp.evaluar(puntos[k])
        }
        val a = x.minOrNull() ?: 0.0
        val b = x.maxOrNull() ?: 0.0
        val fuera = puntos.filter { it < a || it > b }
        if (fuera.isNotEmpty() && interp !is SplineCubico) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "${if (fuera.size == 1) "x = ${FormulaLegible.corto(fuera[0])} está" else "${fuera.size} puntos están"} fuera de [${FormulaLegible.corto(a)}, ${FormulaLegible.corto(b)}]: es una extrapolación, en la que el polinomio puede alejarse mucho de los datos"))
        }
        if (interp !is SplineCubico) runge(x)?.let { avisos.add(it) }
        // comprobación posterior: reproduce los datos
        var escala = 0.0
        for (v in y) escala = max(escala, abs(v))
        var disc = 0.0
        for (i in x.indices) {
            if (i % 256 == 0) ctx.punto()
            disc = max(disc, abs(interp.evaluar(x[i]) - y[i]))
        }
        val relativa = if (escala > 0) disc / escala else disc
        var superada = relativa <= 1e-8
        var descripcion = "reproduce los datos en los nodos (máx |p(xᵢ) − yᵢ| relativo a máx |yᵢ|)"
        if (derivadas != null && interp is PolinomioNewton) {
            var escalaD = 0.0
            for (v in derivadas) escalaD = max(escalaD, abs(v))
            val ancho = b - a
            if (ancho > 0) escalaD = max(escalaD, escala / ancho)
            var discD = 0.0
            for (i in x.indices) discD = max(discD, abs(interp.derivada(x[i]) - derivadas[i]))
            val relD = if (escalaD > 0) discD / escalaD else discD
            if (relD > 1e-7) superada = false
            descripcion = "reproduce valores y derivadas en los nodos"
        }
        if (!superada) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "el interpolante no reproduce los datos con precisión (discrepancia relativa ${FormulaLegible.corto(relativa)}): demasiados nodos o abscisas mal escaladas"))
        }
        val residuo = Residuo(disc, max(escala, Double.MIN_VALUE), "máx |p(xᵢ) − yᵢ|")
        return Resultado.exito(
            ResultadoInterpolacion(interp, puntos, valores), CriterioParada.MetodoDirecto, metodo,
            residuo = residuo, avisos = avisos, comprobacion = Comprobacion(descripcion, superada, relativa),
        )
    }

    /** Aviso del fenómeno de Runge: muchos nodos (más de 15) casi equiespaciados. */
    private fun runge(x: DoubleArray): Aviso? {
        if (x.size <= 15) return null
        val s = x.sortedArray()
        var minH = Double.POSITIVE_INFINITY
        var maxH = 0.0
        for (i in 1 until s.size) {
            val h = s[i] - s[i - 1]
            minH = min(minH, h)
            maxH = max(maxH, h)
        }
        if (maxH > 3 * minH) return null // nodos agrupados en los extremos (Chebyshev): el polinomio se porta bien
        return Aviso(CodigoAviso.PRECISION_LIMITADA, "con ${x.size} nodos casi equiespaciados el polinomio interpolador puede oscilar mucho entre ellos cerca de los extremos (fenómeno de Runge); el spline cúbico, o nodos agrupados en los extremos (de Chebyshev), lo evitan")
    }
}
