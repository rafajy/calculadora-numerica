package es.rafael.calcnumerica.core.approx

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analiticidad
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorComplejo
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionCompleja
import es.rafael.calcnumerica.core.linalg.SVD
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import es.rafael.calcnumerica.core.poly.Polinomio
import es.rafael.calcnumerica.core.poly.RaicesPolinomio
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val EPS = 2.220446049250313e-16

/** Un double a precisión completa para una expresión del lenguaje (`-1.5` entre paréntesis si hace falta). */
private fun lit(v: Double): String = if (v < 0 || (v == 0.0 && 1 / v < 0)) "(${textoDouble(v)})" else textoDouble(v)

/** El polinomio de Taylor de grado n alrededor de [centro]: Σ aₖ (x − c)ᵏ, con el error estimado de cada coeficiente. */
class AproxTaylor internal constructor(val centro: Double, val coeficientes: DoubleArray, val errores: DoubleArray, val radio: Double) : ConSalidas {
    fun evaluar(x: Double): Double {
        val t = x - centro
        var s = coeficientes.last()
        for (k in coeficientes.size - 2 downTo 0) s = s * t + coeficientes[k]
        return s
    }

    /** La forma anidada de Horner en (x − c) a precisión completa: hace las mismas operaciones que [evaluar]. */
    fun expresion(variable: String): String {
        val t = if (centro == 0.0) variable else "($variable-${lit(centro)})"
        var s = lit(coeficientes.last())
        for (k in coeficientes.size - 2 downTo 0) s = "${lit(coeficientes[k])}+$t*($s)"
        return s
    }

    override fun salidas() = listOf(Salida("coeficientes aₖ (de grado 0 a ${coeficientes.size - 1})", Valor.Vector(coeficientes.copyOf())))
    override fun toString() = "AproxTaylor(c=$centro, grado ${coeficientes.size - 1})"
}

/**
 * Coeficientes de Taylor aₖ = f⁽ᵏ⁾(c)/k! por la fórmula integral de Cauchy en un círculo de radio r, discretizada con la regla del trapecio
 * (exponencialmente exacta para f analítica): aₖ ≈ (1/(N rᵏ)) Σⱼ f(c + r e^(iθⱼ)) e^(−ikθⱼ) (Lyness y Moler, 1967; Fornberg, 1981; Bornemann, *Accuracy
 * and stability of computing high-order derivatives of analytic functions by Cauchy integrals*, FoCM 11, 2011). El radio se elige entre varios: uno
 * pequeño amplifica el redondeo (ε·máx|f|/rᵏ), uno grande se acerca a las singularidades y necesita más puntos (aliasing, que se mide comparando N y
 * 2N). Solo vale para funciones analíticas (no `abs`, `floor`…): f se evalúa en puntos complejos.
 */
object Taylor {
    const val GRADO_MAXIMO = 60

    /**
     * Desde el texto de f(x): comprueba antes que la expresión es ANALÍTICA ([Analiticidad]: `abs`, `floor`, `max`… no lo son, y en complejo darían
     * coeficientes sin sentido) y la compila en complejo.
     */
    fun desdeExpresion(fuente: String, variable: String, contexto: Contexto, c: Double, n: Int, ctx: ContextoCalculo = contextoPorOmision()): Resultado<AproxTaylor> {
        when (val a = Analiticidad.analizar(fuente, listOf(variable), contexto)) {
            is Analizado.Error -> return Resultado.fallo(a.error)
            is Analizado.Ok -> if (!a.valor.analitica) return Resultado.fallo(
                ErrorNumerico.ParametroInvalido("función", "Taylor necesita una función analítica y «${a.valor.noAnaliticas.joinToString("», «")}» no lo es; prueba Chebyshev"),
            )
        }
        val f = when (val r = CompiladorComplejo.compilar(fuente, listOf(variable), contexto)) {
            is Analizado.Error -> return Resultado.fallo(r.error)
            is Analizado.Ok -> r.valor
        }
        return coeficientes(f, c, n, ctx)
    }

    fun coeficientes(f: FuncionCompleja, c: Double, n: Int, ctx: ContextoCalculo = contextoPorOmision()): Resultado<AproxTaylor> {
        if (n !in 0..GRADO_MAXIMO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grado", "entre 0 y $GRADO_MAXIMO"))
        if (!c.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "debe ser un número finito"))
        val f0 = f.evaluar(doubleArrayOf(c), doubleArrayOf(0.0), ctx)
            ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(c, "f no está definida en c = $c"))
        if (f0[1] != 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("función", "f(c) no es real: la función no es real en ese punto"))
        val escala = max(1.0, abs(c))
        var mejor: Triple<DoubleArray, DoubleArray, Double>? = null
        var mejorPuntuacion = Double.MAX_VALUE
        var noAnalitica = false
        for (j in -12..6) {
            ctx.punto()
            val r = escala * 2.0.pow(j / 2.0)
            val nPuntos = java.lang.Integer.highestOneBit(max(4 * (n + 1), 64)) * 2
            val a = cauchy(f, c, r, n, nPuntos, ctx) ?: continue
            val b = cauchy(f, c, r, n, nPuntos * 2, ctx) ?: continue
            if (a.second > 0 && b.first.indices.any { abs(a.first[it] - b.first[it]) > 1e3 * EPS * a.second / r.pow(it) + 1e-6 * abs(b.first[it]) } && r < escala * 1e-2) {
                noAnalitica = true
            }
            val coef = b.first
            val maxF = b.second
            // error de cada coeficiente: lo que cambia al doblar los puntos (aliasing) más el redondeo amplificado
            val err = DoubleArray(n + 1) { k -> abs(a.first[k] - coef[k]) + 10 * EPS * maxF / r.pow(k) }
            val escalado = (0..n).maxOf { abs(coef[it]) * r.pow(it) }
            // un círculo que cruza un corte de rama (ln, sqrt…) o una singularidad da coeficientes sin sentido: a₀ ya no es f(c)
            if (abs(coef[0] - f0[0]) > 1e-8 * max(abs(f0[0]), escalado)) continue
            // error relativo de cada coeficiente; uno casi nulo frente a la escala del círculo (los pares de sin, el a₀ de ln(1 + x)) se juzga por su
            // error absoluto escalado, no por un relativo sin sentido
            val puntuacion = (0..n).maxOf { k -> err[k] / max(abs(coef[k]), 1e-6 * escalado / r.pow(k)) }
            if (puntuacion < mejorPuntuacion) { mejorPuntuacion = puntuacion; mejor = Triple(coef, err, r) }
        }
        val (coef, err, r) = mejor ?: return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(c, "f no se puede evaluar en ningún círculo alrededor de c = $c (¿tiene una singularidad en el mismo punto?)"))
        // comprobación: a₀ debe ser f(c)
        val disc = abs(coef[0] - f0[0]) / max(abs(f0[0]), 1e-300)
        val avisos = ArrayList<Aviso>()
        if (mejorPuntuacion > 1e-6) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Algún coeficiente solo tiene ≈ ${maxOf(0, (-Math.log10(mejorPuntuacion)).toInt())} cifras fiables (singularidad cercana, función que crece mucho o grado alto)."))
        if (noAnalitica) avisos.add(Aviso(CodigoAviso.GENERAL, "Los coeficientes cambian al variar el círculo: ¿es f analítica cerca de c?"))
        val maxErr = err.max()
        val maxCoef = coef.maxOf { abs(it) }
        return Resultado.exito(
            AproxTaylor(c, coef, err, r), CriterioParada.MetodoDirecto, MetodoId.APROX_TAYLOR,
            errorEstimado = ErrorEstimado(maxErr, if (maxCoef > 0) maxErr / maxCoef else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            avisos = avisos,
            comprobacion = Comprobacion("a₀ = f(c)", disc <= 1e-10 || abs(coef[0] - f0[0]) <= 1e-14, disc),
            traza = Traza(listOf("k", "aₖ", "error estimado"), (0..n).map { doubleArrayOf(it.toDouble(), coef[it], err[it]) }),
        )
    }

    /** Los coeficientes por la regla del trapecio con [m] puntos en el círculo de radio [r], y el máximo de |f| en él; null si f no se puede evaluar. */
    private fun cauchy(f: FuncionCompleja, c: Double, r: Double, n: Int, m: Int, ctx: ContextoCalculo): Pair<DoubleArray, Double>? {
        val re = DoubleArray(m)
        val im = DoubleArray(m)
        var maxF = 0.0
        for (j in 0 until m) {
            val th = 2 * PI * j / m
            val v = f.evaluar(doubleArrayOf(c + r * cos(th)), doubleArrayOf(r * sin(th)), ctx) ?: return null
            re[j] = v[0]; im[j] = v[1]
            maxF = max(maxF, hypot(v[0], v[1]))
        }
        val coef = DoubleArray(n + 1) { k ->
            var s = 0.0
            for (j in 0 until m) {
                val th = 2 * PI * j * k / m
                s += re[j] * cos(th) + im[j] * sin(th) // Re(f·e^(−ikθ))
            }
            s / m / r.pow(k)
        }
        return coef to maxF
    }
}

/** El interpolante de Chebyshev en [a, b]: Σ cₖ Tₖ(t), t = (2x − a − b)/(b − a). Fuera de [a, b] no está definido. */
class AproxChebyshev internal constructor(val a: Double, val b: Double, val coeficientes: DoubleArray, val errorEstimado: Double) : ConSalidas {
    val grado: Int get() = coeficientes.size - 1

    /** Clenshaw. */
    fun evaluar(x: Double): Double {
        if (x < a || x > b) return Double.NaN
        val t = (2 * x - a - b) / (b - a)
        var b1 = 0.0
        var b2 = 0.0
        for (k in coeficientes.size - 1 downTo 1) {
            val b0 = 2 * t * b1 - b2 + coeficientes[k]
            b2 = b1; b1 = b0
        }
        return t * b1 - b2 + coeficientes[0]
    }

    /**
     * Σ cₖ·cos(k·acos(t)) a precisión completa (fuera de [a, b], acos no está definido: el dominio queda explícito), o `null` con grado > [GRADO_EXPRESION]
     * (la fórmula sería demasiado larga).
     */
    fun expresion(variable: String): String? {
        if (grado > GRADO_EXPRESION) return null
        val t = "((2*$variable-${lit(a + b)})/${lit(b - a)})"
        return coeficientes.indices.joinToString("+") { k -> if (k == 0) lit(coeficientes[0]) else "${lit(coeficientes[k])}*cos($k*acos($t))" }
    }

    override fun salidas() = listOf(Salida("coeficientes cₖ de Chebyshev", Valor.Vector(coeficientes.copyOf())), Salida("grado", Valor.Escalar(grado.toDouble())))
    override fun toString() = "AproxChebyshev([$a, $b], grado $grado)"

    companion object {
        const val GRADO_EXPRESION = 60
    }
}

/**
 * Interpolación en los puntos de Chebyshev de segunda especie xⱼ = cos(jπ/n) (Trefethen, *Approximation Theory and Approximation Practice*, 2013): los
 * coeficientes salen de una transformada del coseno. Con [gradoFijo] = null el grado es ADAPTATIVO: se dobla n (16, 32… 4096) hasta que los últimos
 * coeficientes caen por debajo de tol·máx|cₖ| y se recorta la cola (como `chebfun`); si no se llega, es un fallo (f no es suave en [a, b]).
 */
object Chebyshev {
    const val GRADO_MAXIMO = 4096

    fun interpolante(f: (Double) -> Double, a: Double, b: Double, gradoFijo: Int?, tolRel: Double = 1e-14, ctx: ContextoCalculo = contextoPorOmision()): Resultado<AproxChebyshev> {
        if (!(a < b) || !a.isFinite() || !b.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "debe ser [a, b] con a < b finitos"))
        if (gradoFijo != null) {
            if (gradoFijo !in 0..GRADO_MAXIMO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grado", "entre 0 y $GRADO_MAXIMO"))
            val c = coeficientes(f, a, b, gradoFijo, ctx) ?: return noDefinida(f, a, b)
            val cola = if (c.size > 2) abs(c.last()) + abs(c[c.size - 2]) else 0.0
            return Resultado.exito(
                AproxChebyshev(a, b, c, cola), CriterioParada.MetodoDirecto, MetodoId.APROX_CHEBYSHEV,
                errorEstimado = ErrorEstimado(cola, null, OrigenError.COTA_TEORICA),
            )
        }
        if (!(tolRel > 0 && tolRel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 0 y 1"))
        var n = 16
        val filas = ArrayList<DoubleArray>()
        var ultimo: DoubleArray? = null
        while (n <= GRADO_MAXIMO) {
            ctx.punto()
            val c = coeficientes(f, a, b, n, ctx) ?: return noDefinida(f, a, b)
            ultimo = c
            val escala = c.maxOf { abs(it) }
            val umbral = max(tolRel, 2 * EPS) * escala
            val cola = max(3, n / 8)
            val colaMax = (n - cola + 1..n).maxOf { abs(c[it]) }
            filas.add(doubleArrayOf(n.toDouble(), colaMax / max(escala, 1e-300)))
            if (colaMax <= umbral) {
                // se recorta la cola: el último coeficiente por encima del umbral
                var k = n
                while (k > 0 && abs(c[k]) <= umbral) k--
                val recortada = c.copyOf(k + 1)
                val err = (k + 1..n).sumOf { abs(c[it]) } + umbral
                return Resultado.exito(
                    AproxChebyshev(a, b, recortada, err), CriterioParada.ToleranciaRelativa(tolRel), MetodoId.APROX_CHEBYSHEV,
                    errorEstimado = ErrorEstimado(err, if (escala > 0) err / escala else null, OrigenError.COTA_TEORICA),
                    traza = Traza(listOf("n", "cola / máx|cₖ|"), filas),
                )
            }
            n *= 2
        }
        return Resultado.fallo(
            ErrorNumerico.NoConverge(filas.size, filas.size, "con grado $GRADO_MAXIMO los coeficientes aún no bajan de la tolerancia: f no es suave en [a, b] (esquinas, saltos o singularidades); prueba un grado fijo"),
            mejorParcial = ultimo?.let { Valor.Vector(it) }, traza = Traza(listOf("n", "cola / máx|cₖ|"), filas),
        )
    }

    private fun noDefinida(f: (Double) -> Double, a: Double, b: Double): Resultado.Fallo {
        val x = (0..200).map { a + (b - a) * it / 200 }.firstOrNull { !f(it).isFinite() }
        return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "f no está definida en todo [a, b]" + (x?.let { " (por ejemplo en x = $it)" } ?: "")))
    }

    /** cₖ = (2/n) Σ″ f(xⱼ) cos(kjπ/n) (los extremos de la suma y c₀, cₙ a la mitad); null si f no está definida en algún nodo. */
    private fun coeficientes(f: (Double) -> Double, a: Double, b: Double, n: Int, ctx: ContextoCalculo): DoubleArray? {
        if (n == 0) return f(0.5 * (a + b)).takeIf { it.isFinite() }?.let { doubleArrayOf(it) }
        val v = DoubleArray(n + 1) { j -> f(0.5 * (a + b) + 0.5 * (b - a) * cos(PI * j / n)) }
        ctx.contarEvaluaciones(n + 1)
        if (v.any { !it.isFinite() }) return null
        val c = DoubleArray(n + 1)
        for (k in 0..n) {
            var s = 0.0
            for (j in 0..n) {
                val w = if (j == 0 || j == n) 0.5 else 1.0
                s += w * v[j] * cos(PI * ((k.toLong() * j) % (2L * n)) / n)
            }
            c[k] = 2.0 * s / n
        }
        c[0] *= 0.5
        c[n] *= 0.5
        return c
    }
}

/** r(x) = p(t)/q(t), t = x − c, con los coeficientes de menor a mayor grado (q₀ = 1) y los polos (raíces de q, en x). */
class AproxPade internal constructor(
    val centro: Double,
    val numerador: DoubleArray,
    val denominador: DoubleArray,
    val polosRe: DoubleArray,
    val polosIm: DoubleArray,
) : ConSalidas {
    val gradoNumerador: Int get() = numerador.size - 1
    val gradoDenominador: Int get() = denominador.size - 1

    fun evaluar(x: Double): Double = Polinomio.de(numerador).evaluar(x - centro) / Polinomio.de(denominador).evaluar(x - centro)

    fun expresion(variable: String): String {
        val t = if (centro == 0.0) variable else "($variable-${lit(centro)})"
        fun horner(c: DoubleArray): String {
            var s = lit(c.last())
            for (k in c.size - 2 downTo 0) s = "${lit(c[k])}+$t*($s)"
            return s
        }
        return "(${horner(numerador)})/(${horner(denominador)})"
    }

    override fun salidas(): List<Salida> = listOfNotNull(
        Salida("numerador pₖ", Valor.Vector(numerador.copyOf())),
        Salida("denominador qₖ", Valor.Vector(denominador.copyOf())),
        if (polosRe.isEmpty()) null else Salida("polos", if (polosIm.all { it == 0.0 }) Valor.Vector(polosRe.copyOf()) else Valor.VectorComplejo(polosRe.copyOf(), polosIm.copyOf())),
    )

    override fun toString() = "AproxPade([$gradoNumerador/$gradoDenominador])"
}

/**
 * Aproximante de Padé [L/M] a partir de los coeficientes de Taylor c₀…c_{L+M}, por el algoritmo robusto con SVD de Gonnet, Güttel y Trefethen (*Robust
 * Padé approximation via SVD*, SIAM Rev. 55, 2013): el denominador es el vector nulo de la matriz de Toeplitz de los coeficientes c_{L+1}…c_{L+M}; si
 * esa matriz tiene rango deficiente (el aproximante pedido es degenerado), se rebajan L y M hasta que no lo sea, en vez de dividir por cero o dar polos
 * falsos.
 */
object Pade {
    fun aproximante(c: DoubleArray, l0: Int, m0: Int, centro: Double = 0.0, tolRel: Double = 1e-14, ctx: ContextoCalculo = contextoPorOmision()): Resultado<AproxPade> {
        if (l0 < 0 || m0 < 0 || l0 + m0 > 60) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grados", "L y M ≥ 0, y L + M ≤ 60"))
        if (c.size < l0 + m0 + 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("coeficientes", "hacen falta ${l0 + m0 + 1} coeficientes de Taylor"))
        val coef = DoubleArray(l0 + m0 + 1) { c[it] }
        val norma = sqrt(coef.sumOf { it * it })
        if (norma == 0.0) return Resultado.exito(AproxPade(centro, doubleArrayOf(0.0), doubleArrayOf(1.0), DoubleArray(0), DoubleArray(0)), CriterioParada.MetodoDirecto, MetodoId.APROX_PADE)
        val ts = tolRel * norma
        var l = l0
        var m = m0
        var b = doubleArrayOf(1.0)
        val avisos = ArrayList<Aviso>()
        while (m > 0) {
            ctx.punto()
            // C (m × (m+1)): fila i = coeficientes c_{l+1+i−j}, j = 0…m; se completa a cuadrada con una fila de ceros para tener V entera
            val datos = DoubleArray((m + 1) * (m + 1))
            for (i in 0 until m) for (j in 0..m) {
                val idx = l + 1 + i - j
                datos[i * (m + 1) + j] = if (idx in coef.indices) coef[idx] else 0.0
            }
            val svd = (SVD.factorizar(Valor.Matriz(m + 1, m + 1, datos), ctx) as? Resultado.Exito)?.valor
                ?: return Resultado.fallo(ErrorNumerico.RupturaMetodo("la SVD de la matriz de Toeplitz no convergió"))
            val rango = (0 until m).count { svd.s[it] > ts }
            if (rango < m) {
                // degenerado: se rebaja el grado (GGT, paso 2)
                l -= (m - rango)
                m = rango
                if (l < 0) { l = 0 }
                continue
            }
            b = DoubleArray(m + 1) { svd.v[it, m] }
            break
        }
        if (m0 != m || l0 != l) avisos.add(Aviso(CodigoAviso.GENERAL, "El aproximante [$l0/$m0] es degenerado: se ha calculado el [$l/$m], que es el mismo (o casi)."))
        if (abs(b[0]) < 1e-300) return Resultado.fallo(ErrorNumerico.RupturaMetodo("el denominador se anula en el centro (q₀ = 0)"))
        val b0 = b[0]
        for (i in b.indices) b[i] /= b0
        // numerador: los primeros L + 1 coeficientes de c·q
        val a = DoubleArray(l + 1) { i -> (0..minOf(i, m)).sumOf { j -> coef[i - j] * b[j] } }
        // se quitan los ceros de cola (dentro de la tolerancia)
        val num = recortar(a, ts)
        val den = recortar(b, tolRel)
        val raices = if (den.size > 1) (RaicesPolinomio.calcular(Polinomio.de(den), ctx) as? Resultado.Exito)?.valor else null
        // comprobación: el desarrollo de p/q reproduce c₀…c_{L+M}
        val n = coef.size
        val serie = DoubleArray(n)
        for (k in 0 until n) {
            var s = if (k < num.size) num[k] else 0.0
            for (j in 1..minOf(k, den.size - 1)) s -= den[j] * serie[k - j]
            serie[k] = s
        }
        val disc = (0 until minOf(n, num.size + den.size - 1)).maxOfOrNull { abs(serie[it] - coef[it]) }?.div(norma) ?: 0.0
        return Resultado.exito(
            AproxPade(centro, num, den, raices?.re?.map { it + centro }?.toDoubleArray() ?: DoubleArray(0), raices?.im ?: DoubleArray(0)),
            CriterioParada.MetodoDirecto, MetodoId.APROX_PADE,
            avisos = avisos,
            comprobacion = Comprobacion("el desarrollo de p/q reproduce los coeficientes de Taylor", disc <= 1e-8, disc),
        )
    }

    private fun recortar(x: DoubleArray, tol: Double): DoubleArray {
        var k = x.size - 1
        while (k > 0 && abs(x[k]) <= tol) k--
        return x.copyOf(k + 1)
    }
}

/** El error de una aproximación en [a, b], medido en una malla fina. */
class ErrorMedido(val error: Double, val x: Double)

object ErrorAproximacion {
    /** máx |f(x) − p(x)| en 2001 puntos de [a, b] (los puntos donde f no está definida se saltan). */
    fun maximo(f: (Double) -> Double, p: (Double) -> Double, a: Double, b: Double, puntos: Int = 2001): ErrorMedido {
        var peor = 0.0
        var donde = a
        for (k in 0 until puntos) {
            val x = a + (b - a) * k / (puntos - 1)
            val d = abs(f(x) - p(x))
            if (d.isFinite() && d > peor) { peor = d; donde = x }
        }
        return ErrorMedido(peor, donde)
    }
}
