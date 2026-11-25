package es.rafael.calcnumerica.core.bio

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
import es.rafael.calcnumerica.core.linalg.SchurReal
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max

/**
 * Una población estructurada resuelta: el valor propio dominante λ₁ (la tasa de crecimiento por paso), el segundo en módulo |λ₂|, la estructura
 * estable w (vector propio derecho, suma 1), el valor reproductivo v (izquierdo, v₁ = 1), las sensibilidades ∂λ/∂aᵢⱼ, las elasticidades y la
 * proyección x₀, x₁ = L·x₀, … con la distancia de cada estructura a la estable.
 */
class ModeloLeslie internal constructor(
    val matriz: Valor.Matriz,
    val lambda: Double,
    val modulo2: Double,
    val estable: DoubleArray,
    val reproductivo: DoubleArray,
    val sensibilidades: Valor.Matriz,
    val elasticidades: Valor.Matriz,
    /** Fila k = la población por clases en la generación k (k = 0…generaciones). */
    val proyeccion: Valor.Matriz,
    val totales: DoubleArray,
    /** ‖xₖ/Σxₖ − w‖₁ en cada generación. */
    val distancias: DoubleArray,
) : ConSalidas {
    /** r = ln λ₁ (tasa intrínseca por paso). */
    val tasaIntrinseca: Double get() = ln(lambda)

    /** El cociente de amortiguamiento λ₁/|λ₂| (> 1: la estructura converge a la estable como (|λ₂|/λ₁)ⁿ); ∞ si |λ₂| = 0. */
    val amortiguamiento: Double get() = if (modulo2 == 0.0) Double.POSITIVE_INFINITY else lambda / modulo2

    override fun salidas(): List<Salida> = listOf(
        Salida("λ₁", Valor.Escalar(lambda)), Salida("estructura estable", Valor.Vector(estable)), Salida("valor reproductivo", Valor.Vector(reproductivo)),
        Salida("elasticidades", elasticidades), Salida("sensibilidades", sensibilidades), Salida("proyección", proyeccion), Salida("|λ₂|", Valor.Escalar(modulo2)),
    )

    override fun toString() = "ModeloLeslie(λ = $lambda)"
}

/**
 * **Matrices de Leslie y poblaciones estructuradas** (fase 26B, PB02; Leslie, *Biometrika* 33, 1945; Caswell, *Matrix Population Models*, 2.ª
 * ed., 2001, cap. 4 y 9). La población por clases de edad cumple xₙ₊₁ = L·xₙ, con las fecundidades fᵢ en la primera fila y las supervivencias sᵢ
 * en la subdiagonal (o una matriz de proyección no negativa cualquiera, como las de Lefkovitch por estados).
 * - λ₁ es el valor propio de mayor módulo, real y positivo por Perron–Frobenius; se toma de la forma de Schur (6C).
 * - λ₁ se refina con Newton sobre el residuo del sistema orlado (abajo): con fecundidades diminutas la matriz es casi nilpotente y Schur solo da
 *   λ₁ con error absoluto ε·‖L‖, que es relativo enorme.
 * - Los vectores propios derecho w (estructura estable) e izquierdo v (valor reproductivo) se obtienen del sistema orlado
 *   [[L − λ₁I, 1], [1ᵀ, 0]]·[w; μ] = [0; 1], que es regular cuando λ₁ es simple y w, v > 0 (irreducible), y en el que μ ≈ 0 mide el residuo.
 * - Sensibilidad sᵢⱼ = vᵢ·wⱼ/⟨v, w⟩ (Caswell, ec. 9.10) y elasticidad eᵢⱼ = (aᵢⱼ/λ₁)·sᵢⱼ; las elasticidades suman 1 (se comprueba).
 * - La estructura de xₙ converge a w a la velocidad (|λ₂|/λ₁)ⁿ si L es primitiva; si |λ₂| = λ₁ (imprimitiva) oscila y se avisa.
 */
object Leslie {
    private const val EPS = 2.220446049250313e-16
    const val MAX_CLASES = 30
    const val MAX_GENERACIONES = 10_000

    /** La matriz de Leslie con las fecundidades [f] (n) en la primera fila y las supervivencias [s] (n − 1) en la subdiagonal. */
    fun matriz(f: DoubleArray, s: DoubleArray): Resultado<Valor.Matriz> {
        val n = f.size
        if (n < 2 || n > MAX_CLASES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("fecundidades", "entre 2 y $MAX_CLASES clases"))
        if (s.size != n - 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("supervivencias", "con $n clases hacen falta ${n - 1} supervivencias (de cada clase a la siguiente)"))
        f.forEachIndexed { i, x -> if (!x.isFinite() || x < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("fecundidades", "f${i + 1} = $x: deben ser ≥ 0")) }
        s.forEachIndexed { i, x -> if (!x.isFinite() || x < 0 || x > 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("supervivencias", "s${i + 1} = $x: son probabilidades, entre 0 y 1")) }
        val d = DoubleArray(n * n)
        for (j in 0 until n) d[j] = f[j]
        for (i in 1 until n) d[i * n + i - 1] = s[i - 1]
        return Resultado.exito(Valor.Matriz(n, n, d), CriterioParada.MetodoDirecto, MetodoId.BIO_LESLIE)
    }

    fun analizar(l: Valor.Matriz, x0: DoubleArray, generaciones: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ModeloLeslie> {
        val n = l.filas
        if (l.columnas != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("L", "la matriz de proyección debe ser cuadrada"))
        if (n < 2 || n > MAX_CLASES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("L", "entre 2 y $MAX_CLASES clases"))
        for (i in 0 until n) for (j in 0 until n) {
            val a = l[i, j]
            if (!a.isFinite() || a < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("L", "a${i + 1}${j + 1} = $a: una matriz de proyección no tiene entradas negativas"))
        }
        if (x0.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x₀", "la población inicial debe tener $n componentes, una por clase"))
        if (x0.any { !it.isFinite() || it < 0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("x₀", "las poblaciones iniciales deben ser ≥ 0"))
        if (generaciones !in 1..MAX_GENERACIONES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("generaciones", "entre 1 y $MAX_GENERACIONES"))
        val schur = SchurReal.factorizar(l, ctx) as? Resultado.Exito ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudieron calcular los valores propios de L"))
        val vals = schur.valor.valores
        // λ₁: el de mayor módulo (Perron: real y ≥ 0); si hay empate en módulo, el real positivo
        val modulos = DoubleArray(n) { hypot(vals.re(it), vals.im(it)) }
        val maximo = modulos.max()
        if (!(maximo > 0)) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("todos los valores propios son 0: la población se extingue en a lo sumo $n generaciones (ninguna clase se reproduce y sobrevive)"))
        val iDom = (0 until n).filter { modulos[it] >= maximo * (1 - 1e-10) }.maxByOrNull { vals.re(it) }!!
        if (!(vals.re(iDom) > 0) || abs(vals.im(iDom)) > 1e-10 * maximo) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "el valor propio de mayor módulo no salió real y positivo"))
        val lambda = refinar(l, vals.re(iDom)).let { if (esDeLeslie(l)) eulerLotka(l, it) else it }
        // |λ₂|: el mayor módulo entre los demás (contando una sola vez λ₁)
        var modulo2 = 0.0
        for (k in 0 until n) if (k != iDom) modulo2 = max(modulo2, modulos[k])
        val escala = max((0 until n).maxOf { i -> (0 until n).sumOf { j -> l[i, j] } }, Double.MIN_VALUE)
        val w = vectorPerron(l, lambda, false) ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("λ₁ no es simple: no hay una única estructura estable (matriz reducible con bloques desacoplados)"))
        val vIzq = vectorPerron(l, lambda, true) ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("λ₁ no es simple: no hay un único valor reproductivo"))
        val avisos = ArrayList<Aviso>()
        // normalización: w suma 1; v con v₁ = 1 (si v₁ = 0, con la suma)
        val sw = w.sum()
        for (i in 0 until n) w[i] /= sw
        val v1 = vIzq[0]
        val normaV = if (abs(v1) > 1e-12 * vIzq.maxOf { abs(it) }) v1 else vIzq.sum()
        for (i in 0 until n) vIzq[i] /= normaV
        if (w.any { it < -1e-12 } || vIzq.any { it < -1e-12 }) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La estructura estable o el valor reproductivo tienen componentes negativas por el redondeo: λ₁ está mal condicionado."))
        if (w.any { abs(it) <= 1e-14 } || vIzq.any { abs(it) <= 1e-14 }) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "La matriz es reducible: alguna clase no aparece en la estructura estable o no contribuye a la reproducción futura (por ejemplo, clases posreproductivas)."))
        }
        val primitiva = modulo2 < lambda * (1 - 1e-9)
        if (!primitiva) avisos.add(Aviso(CodigoAviso.GENERAL, "La matriz no es primitiva (|λ₂| = λ₁): la estructura por edades oscila y no converge a la estable; λ₁ sigue siendo la tasa media de crecimiento."))
        // residuos ‖Lw − λw‖ y ‖vᵀL − λvᵀ‖ relativos
        var res = 0.0
        for (i in 0 until n) {
            var a = -lambda * w[i]
            var b = -lambda * vIzq[i]
            for (j in 0 until n) {
                a += l[i, j] * w[j]
                b += l[j, i] * vIzq[j]
            }
            res = max(res, max(abs(a) / w.maxOf { abs(it) }, abs(b) / vIzq.maxOf { abs(it) }))
        }
        val vw = (0 until n).sumOf { vIzq[it] * w[it] }
        val sens = DoubleArray(n * n) { k -> vIzq[k / n] * w[k % n] / vw }
        val elas = DoubleArray(n * n) { k -> l[k / n, k % n] / lambda * sens[k] }
        val sumaE = elas.sum()
        // proyección
        val filas = generaciones + 1
        val p = DoubleArray(filas * n)
        x0.copyInto(p)
        val totales = DoubleArray(filas)
        val dist = DoubleArray(filas)
        var desborda = false
        for (k in 0 until filas) {
            if (k > 0) {
                ctx.punto()
                for (i in 0 until n) {
                    var s = 0.0
                    for (j in 0 until n) s += l[i, j] * p[(k - 1) * n + j]
                    p[k * n + i] = s
                }
            }
            val t = (0 until n).sumOf { p[k * n + it] }
            if (!t.isFinite()) {
                desborda = true
                for (q in k until filas) {
                    for (i in 0 until n) p[q * n + i] = Double.MAX_VALUE
                    totales[q] = Double.MAX_VALUE
                    dist[q] = dist[max(k - 1, 0)]
                }
                break
            }
            totales[k] = t
            dist[k] = if (t > 0) (0 until n).sumOf { abs(p[k * n + it] / t - w[it]) } else 0.0
        }
        if (desborda) avisos.add(Aviso(CodigoAviso.DESBORDAMIENTO, "La población desborda la coma flotante antes de la última generación (λ₁ⁿ > 10³⁰⁸): desde ahí la proyección se corta."))
        if (totales.last() == 0.0) avisos.add(Aviso(CodigoAviso.GENERAL, "La población proyectada se extingue (todas las clases a 0) con esta población inicial."))
        val tol = 1e3 * n * EPS
        return Resultado.exito(
            ModeloLeslie(l, lambda, modulo2, w, vIzq, Valor.Matriz(n, n, sens), Valor.Matriz(n, n, elas), Valor.Matriz(filas, n, p), totales, dist),
            CriterioParada.MetodoDirecto, MetodoId.BIO_LESLIE,
            iteraciones = schur.iteraciones,
            residuo = Residuo(res, max(lambda, escala), "máx(‖L·w − λw‖∞/‖w‖∞, ‖Lᵀv − λv‖∞/‖v‖∞)"),
            avisos = avisos,
            comprobacion = Comprobacion("las elasticidades suman 1 y L·w = λ₁w, Lᵀv = λ₁v (relativo a 1e3·n·ε)", abs(sumaE - 1) <= tol && res <= tol * max(lambda, escala), max(abs(sumaE - 1), res / max(lambda, escala))),
        )
    }

    /**
     * Refina el valor propio simple [lambda0] de [l] con Newton sobre μ(λ), el último componente de la solución del sistema orlado
     * [[L − λI, 1], [1ᵀ, 0]]·[w; μ] = [0; 1] (μ = 0 exactamente en un valor propio); la derivada sale del mismo sistema con el segundo miembro
     * [w; 0]. Corrige la pérdida de Schur en las matrices casi nilpotentes (fecundidades diminutas: λ₁ ≪ ‖L‖).
     */
    private fun refinar(l: Valor.Matriz, lambda0: Double): Double {
        var lambda = lambda0
        repeat(6) {
            val x = orlado(l, lambda, false, null) ?: return lambda
            val n = l.filas
            val d = orlado(l, lambda, false, DoubleArray(n + 1) { if (it < n) x[it] else 0.0 }) ?: return lambda
            if (d[n] == 0.0) return lambda
            val nuevo = lambda - x[n] / d[n]
            if (!(nuevo > 0) || abs(nuevo - lambda) > 0.5 * lambda) return lambda
            val paso = abs(nuevo - lambda)
            lambda = nuevo
            if (paso <= 4 * EPS * lambda) return lambda
        }
        return lambda
    }

    /** ¿Solo hay entradas en la primera fila y en la subdiagonal (una matriz de Leslie por edades)? */
    private fun esDeLeslie(l: Valor.Matriz): Boolean {
        val n = l.filas
        for (i in 1 until n) for (j in 0 until n) if (j != i - 1 && l[i, j] != 0.0) return false
        return (1 until n).all { l[it, it - 1] > 0 }
    }

    /**
     * En una matriz de Leslie, λ₁ es la única raíz positiva de la ecuación de Euler–Lotka φ(λ) = Σ fᵢ·ℓᵢ·λ⁻ⁱ = 1 (ℓᵢ = s₁⋯sᵢ₋₁; Caswell, §4.5),
     * decreciente en λ > 0 y con todos los términos positivos: se evalúa con error RELATIVO pequeño aunque λ₁ ≪ ‖L‖. Newton desde [lambda0].
     */
    private fun eulerLotka(l: Valor.Matriz, lambda0: Double): Double {
        val n = l.filas
        var lambda = lambda0
        repeat(8) {
            var phi = 0.0
            var dphi = 0.0
            var ell = 1.0
            var potencia = 1.0
            for (i in 0 until n) {
                potencia *= lambda
                val t = l[0, i] * ell / potencia
                phi += t
                dphi -= (i + 1) * t / lambda
                if (i < n - 1) ell *= l[i + 1, i]
            }
            if (!(dphi < 0) || !phi.isFinite()) return lambda
            val nuevo = lambda - (phi - 1) / dphi
            if (!(nuevo > 0) || abs(nuevo - lambda) > 0.5 * lambda) return lambda
            val paso = abs(nuevo - lambda)
            lambda = nuevo
            if (paso <= 2 * EPS * lambda) return lambda
        }
        return lambda
    }

    /** El vector propio de [l] (o de Lᵀ si [traspuesta]) para el valor propio simple [lambda], normalizado con suma 1; null si es singular. */
    private fun vectorPerron(l: Valor.Matriz, lambda: Double, traspuesta: Boolean): DoubleArray? = orlado(l, lambda, traspuesta, null)?.copyOf(l.filas)

    /**
     * Resuelve el sistema orlado [[L − λI, 1], [1ᵀ, 0]] (o con Lᵀ) de orden n + 1 por eliminación con pivoteo parcial, con el segundo miembro
     * [rhs] o [0; 1]. Es regular cuando λ es simple y sus vectores propios no suman 0; devuelve null si es singular.
     */
    private fun orlado(l: Valor.Matriz, lambda: Double, traspuesta: Boolean, rhs: DoubleArray?): DoubleArray? {
        val n = l.filas
        val m = n + 1
        val a = Array(m) { DoubleArray(m + 1) }
        for (i in 0 until n) {
            for (j in 0 until n) a[i][j] = (if (traspuesta) l[j, i] else l[i, j]) - if (i == j) lambda else 0.0
            a[i][n] = 1.0
        }
        for (j in 0 until n) a[n][j] = 1.0
        for (i in 0 until m) a[i][m] = rhs?.get(i) ?: if (i == n) 1.0 else 0.0
        val escala = max(lambda, 1.0)
        for (k in 0 until m) {
            var piv = k
            for (i in k + 1 until m) if (abs(a[i][k]) > abs(a[piv][k])) piv = i
            if (abs(a[piv][k]) <= 1e-13 * escala) return null
            if (piv != k) { val t = a[piv]; a[piv] = a[k]; a[k] = t }
            for (i in k + 1 until m) {
                val f = a[i][k] / a[k][k]
                if (f != 0.0) for (j in k..m) a[i][j] -= f * a[k][j]
            }
        }
        val x = DoubleArray(m)
        for (i in m - 1 downTo 0) {
            var s = a[i][m]
            for (j in i + 1 until m) s -= a[i][j] * x[j]
            x[i] = s / a[i][i]
        }
        return x
    }
}
