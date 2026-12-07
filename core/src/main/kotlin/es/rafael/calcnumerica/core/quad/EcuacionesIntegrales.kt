package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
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
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.linalg.JacobiSimetrica
import es.rafael.calcnumerica.core.linalg.ValoresPropios
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt

/**
 * La solución u(x) de una ecuación integral en [a, b]: [evaluar] usa la interpolación natural de Nyström (Fredholm) o el spline de la malla
 * (Volterra); [xs]/[ys] son la tabla que se muestra y se guarda como función tabulada.
 */
class SolucionIntegral internal constructor(
    val a: Double,
    val b: Double,
    val xs: DoubleArray,
    val ys: DoubleArray,
    val puntos: Int,
    private val interpolante: (Double) -> Double,
) : ConSalidas {
    fun evaluar(x: Double): Double = interpolante(x)
    val funcion: Valor.FuncionTabulada get() = Valor.FuncionTabulada(xs, ys, EcuacionesIntegrales.segundasNaturales(xs, ys))
    override fun salidas(): List<Salida> = listOf(
        Salida("u(b)", Valor.Escalar(ys.last())),
        Salida("u(x)", funcion),
        Salida("tabla", Valor.Tabla(listOf("x", "u"), xs.indices.map { doubleArrayOf(xs[it], ys[it]) })),
    )
}

/** Los valores característicos λₖ = 1/μₖ del núcleo (μₖ sus valores propios), ordenados por |λ| creciente. */
class ValoresNucleo internal constructor(val caracteristicos: DoubleArray, val simetrico: Boolean, val puntos: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("valores característicos", Valor.Vector(caracteristicos)))
}

/**
 * **Ecuaciones integrales lineales de segunda especie** (fase 27D, PM16; Atkinson, *The Numerical Solution of Integral Equations of the Second
 * Kind*, 1997, caps. 4 y 7; Delves y Mohamed, 1985):
 * - Fredholm u(x) = f(x) + λ∫ₐᵇ K(x, t)u(t) dt por **Nyström** con Gauss-Legendre de n puntos: (I − λKW)u = f, y la interpolación natural
 *   u(x) = f(x) + λ Σ wⱼK(x, tⱼ)uⱼ; n se duplica hasta que dos interpolantes seguidos coinciden (convergencia exponencial si K y f son suaves);
 * - Volterra u(x) = f(x) + λ∫ₐˣ K(x, t)u(t) dt por **trapecio en marcha** con N, 2N y 4N pasos y extrapolación de Richardson (el trapecio tiene
 *   desarrollo del error en h²);
 * - los valores característicos del núcleo por los valores propios de W^½KW^½ (simétrico, Jacobi) o de KW (general, Schur real).
 * La comprobación sustituye u en la ecuación en unos puntos con la integral calculada por Gauss-Kronrod (4B), independiente de la malla.
 */
object EcuacionesIntegrales {
    private const val N_MAX_NYSTROM = 512
    private const val N_MAX_VOLTERRA = 1024
    private const val TOL = 1e-12

    /** Nodos y pesos de Gauss-Legendre de n puntos en [a, b] (Newton sobre Pₙ desde las aproximaciones de Chebyshev). */
    fun gaussLegendre(n: Int, a: Double, b: Double): Pair<DoubleArray, DoubleArray> {
        require(n >= 1)
        val x = DoubleArray(n); val w = DoubleArray(n)
        for (i in 0 until (n + 1) / 2) {
            var z = cos(PI * (i + 0.75) / (n + 0.5))
            var dp = 0.0
            for (it in 0 until 100) {
                var p0 = 1.0; var p1 = z
                if (n == 1) { p1 = z; p0 = 1.0 }
                for (k in 2..n) { val p2 = ((2 * k - 1) * z * p1 - (k - 1) * p0) / k; p0 = p1; p1 = p2 }
                val pn = if (n == 1) z else p1
                val pn1 = if (n == 1) 1.0 else p0
                dp = n * (z * pn - pn1) / (z * z - 1)
                val dz = pn / dp
                z -= dz
                if (abs(dz) < 1e-16) {
                    // derivada en el nodo final
                    var q0 = 1.0; var q1 = z
                    for (k in 2..n) { val q2 = ((2 * k - 1) * z * q1 - (k - 1) * q0) / k; q0 = q1; q1 = q2 }
                    dp = if (n == 1) 1.0 else n * (z * q1 - q0) / (z * z - 1)
                    break
                }
            }
            val wi = 2.0 / ((1 - z * z) * dp * dp)
            x[i] = -z; x[n - 1 - i] = z; w[i] = wi; w[n - 1 - i] = wi
        }
        if (n % 2 == 1) x[n / 2] = 0.0
        val c = (a + b) / 2; val h = (b - a) / 2
        return DoubleArray(n) { c + h * x[it] } to DoubleArray(n) { h * w[it] }
    }

    private class Funciones(val f: FuncionReal, val k: FuncionReal, val ctx: ContextoCalculo) {
        fun f(x: Double): Double { val v = f.evaluar(doubleArrayOf(x)); ctx.contarEvaluaciones(1); if (!v.isFinite()) throw NoDefinida(x, "f"); return v }
        fun k(x: Double, t: Double): Double { val v = k.evaluar(doubleArrayOf(x, t)); ctx.contarEvaluaciones(1); if (!v.isFinite()) throw NoDefinida(x, "K(x, t) en t = $t"); return v }
    }

    private class NoDefinida(val x: Double, val que: String) : ExcepcionLigera(null)
    private class Singular : ExcepcionLigera(null)

    private fun compilar(f: String, k: String, contexto: Contexto, ctx: ContextoCalculo): Funciones? {
        val ff = (CompiladorReal.compilar(f, listOf("x"), contexto) as? Analizado.Ok)?.valor ?: return null
        val kk = (CompiladorReal.compilar(k, listOf("x", "t"), contexto) as? Analizado.Ok)?.valor ?: return null
        return Funciones(ff, kk, ctx)
    }

    private fun validar(f: String, k: String, a: Double, b: Double, lambda: Double, contexto: Contexto): ErrorNumerico? {
        if (!a.isFinite() || !b.isFinite() || !(a < b)) return ErrorNumerico.ParametroInvalido("intervalo", "a < b, los dos finitos")
        if (!lambda.isFinite()) return ErrorNumerico.ParametroInvalido("λ", "un número finito")
        (CompiladorReal.compilar(f, listOf("x"), contexto) as? Analizado.Error)?.let { return it.error }
        (CompiladorReal.compilar(k, listOf("x", "t"), contexto) as? Analizado.Error)?.let { return it.error }
        return null
    }

    /** Resuelve el sistema de Nyström de n puntos (sin refinar). */
    internal fun nystrom(f: String, k: String, lambda: Double, a: Double, b: Double, n: Int, contexto: Contexto, ctx: ContextoCalculo): SolucionIntegral =
        nystromCon(checkNotNull(compilar(f, k, contexto, ctx)), lambda, a, b, n, ctx)

    private fun nystromCon(fn: Funciones, lambda: Double, a: Double, b: Double, n: Int, ctx: ContextoCalculo): SolucionIntegral {
        val (t, w) = gaussLegendre(n, a, b)
        val m = Array(n) { i -> DoubleArray(n) { j -> ctx.punto(); (if (i == j) 1.0 else 0.0) - lambda * w[j] * fn.k(t[i], t[j]) } }
        val rhs = DoubleArray(n) { fn.f(t[it]) }
        val u = resolver(m, rhs)
        val interp = { x: Double -> fn.f(x) + lambda * (0 until n).sumOf { j -> w[j] * fn.k(x, t[j]) * u[j] } }
        val xs = DoubleArray(201) { a + (b - a) * it / 200 }
        return SolucionIntegral(a, b, xs, DoubleArray(xs.size) { interp(xs[it]) }, n, interp)
    }

    /** Gauss con pivoteo parcial; un pivote relativo ≤ 1e-11 es una matriz (casi) singular. */
    private fun resolver(m: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size
        val escala = m.maxOf { fila -> fila.maxOf { abs(it) } }
        for (c in 0 until n) {
            val p = (c until n).maxByOrNull { abs(m[it][c]) }!!
            if (!(abs(m[p][c]) > 1e-11 * escala)) throw Singular()
            if (p != c) { val tm = m[p]; m[p] = m[c]; m[c] = tm; val tb = b[p]; b[p] = b[c]; b[c] = tb }
            for (r in c + 1 until n) {
                val fct = m[r][c] / m[c][c]
                if (fct == 0.0) continue
                for (k in c until n) m[r][k] -= fct * m[c][k]
                b[r] -= fct * b[c]
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) { var s = b[r]; for (k in r + 1 until n) s -= m[r][k] * x[k]; x[r] = s / m[r][r] }
        return x
    }

    fun fredholm(f: String, k: String, lambda: Double, a: Double, b: Double, contexto: Contexto, ctx: ContextoCalculo): Resultado<SolucionIntegral> {
        validar(f, k, a, b, lambda, contexto)?.let { return Resultado.fallo(it) }
        val fn = compilar(f, k, contexto, ctx)!!
        return try {
            val control = DoubleArray(41) { a + (b - a) * it / 40 }
            var n = 8
            var anterior = nystromCon(fn, lambda, a, b, n, ctx)
            while (true) {
                val n2 = 2 * n
                val actual = nystromCon(fn, lambda, a, b, n2, ctx)
                val esc = max(control.maxOf { abs(actual.evaluar(it)) }, 1e-300)
                val dif = control.maxOf { abs(actual.evaluar(it) - anterior.evaluar(it)) }
                if (dif <= TOL * esc || n2 >= N_MAX_NYSTROM) {
                    val comp = comprobar(fn, lambda, a, b, actual, false, ctx)
                    if (dif > 1e-6 * esc) return Resultado.fallo(ErrorNumerico.NoConverge(n2, N_MAX_NYSTROM, "Nyström no converge con $n2 nodos (¿núcleo singular o discontinuo?)"))
                    return Resultado.exito(actual, CriterioParada.MetodoDirecto, MetodoId.INTEGRAL_FREDHOLM,
                        errorEstimado = ErrorEstimado(dif, dif / esc, OrigenError.DIFERENCIA_ENTRE_MALLAS), iteraciones = n2, comprobacion = comp)
                }
                anterior = actual; n = n2
            }
            @Suppress("UNREACHABLE_CODE") error("inalcanzable")
        } catch (e: NoDefinida) {
            Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.x, "${e.que} no está definida en x = ${e.x} (un núcleo singular necesita otro método)"))
        } catch (e: Singular) {
            Resultado.fallo(ErrorNumerico.SinUnicidad("λ = $lambda es (casi) un valor característico del núcleo: la ecuación homogénea tiene soluciones no nulas y la solución, si existe, no es única"))
        }
    }

    /** Residuo de la ecuación en 7 puntos con la integral por Gauss-Kronrod global. */
    private fun comprobar(fn: Funciones, lambda: Double, a: Double, b: Double, s: SolucionIntegral, volterra: Boolean, ctx: ContextoCalculo): Comprobacion? {
        var peor = 0.0
        val esc = max(s.ys.maxOf { abs(it) }, 1e-300)
        for (i in 1..7) {
            val x = a + (b - a) * i / 8
            val hasta = if (volterra) x else b
            val r = GaussKronrodGlobal.integrar(FuncionEscalar { t -> fn.k(x, t) * s.evaluar(t) }, a, hasta, ParametrosIntegral(tolRel = 1e-12), ctx)
            val integral = (r as? Resultado.Exito)?.valor?.valor ?: return null
            peor = max(peor, abs(s.evaluar(x) - fn.f(x) - lambda * integral) / esc)
        }
        return Comprobacion("u sustituida en la ecuación en 7 puntos (integral por Gauss-Kronrod)", peor <= (if (volterra) 1e-7 else 1e-9), peor)
    }

    /** Trapecio en marcha con N pasos: uᵢ = (fᵢ + λh(½Kᵢ₀u₀ + Σ Kᵢⱼuⱼ)) / (1 − λh/2·Kᵢᵢ). */
    private fun trapecio(fn: Funciones, lambda: Double, a: Double, b: Double, n: Int, ctx: ContextoCalculo): DoubleArray {
        val h = (b - a) / n
        val x = DoubleArray(n + 1) { a + h * it }
        val u = DoubleArray(n + 1)
        u[0] = fn.f(a)
        for (i in 1..n) {
            ctx.punto()
            var s = 0.5 * fn.k(x[i], x[0]) * u[0]
            for (j in 1 until i) s += fn.k(x[i], x[j]) * u[j]
            val den = 1 - lambda * h / 2 * fn.k(x[i], x[i])
            if (abs(den) < 1e-12) throw Singular()
            u[i] = (fn.f(x[i]) + lambda * h * s) / den
        }
        return u
    }

    fun volterra(f: String, k: String, lambda: Double, a: Double, b: Double, contexto: Contexto, ctx: ContextoCalculo): Resultado<SolucionIntegral> {
        validar(f, k, a, b, lambda, contexto)?.let { return Resultado.fallo(it) }
        val fn = compilar(f, k, contexto, ctx)!!
        return try {
            var n = 64
            var t1 = trapecio(fn, lambda, a, b, n, ctx)
            var t2 = trapecio(fn, lambda, a, b, 2 * n, ctx)
            while (true) {
                val t4 = trapecio(fn, lambda, a, b, 4 * n, ctx)
                // Richardson en la malla de N: R₁ con (N, 2N), R₂ con (2N, 4N)
                val r1 = DoubleArray(n + 1) { t2[2 * it] + (t2[2 * it] - t1[it]) / 3 }
                val r2 = DoubleArray(n + 1) { t4[4 * it] + (t4[4 * it] - t2[2 * it]) / 3 }
                val esc = max(r2.maxOf { abs(it) }, 1e-300)
                val dif = r1.indices.maxOf { abs(r2[it] - r1[it]) }
                if (dif <= 1e-11 * esc || n >= N_MAX_VOLTERRA) {
                    // la malla final es la de 2N con los valores de 4N extrapolados (Richardson de 2N, 4N)
                    val m = 2 * n
                    val xs = DoubleArray(m + 1) { a + (b - a) * it / m }
                    val ys = DoubleArray(m + 1) { t4[2 * it] + (t4[2 * it] - t2[it]) / 3 }
                    val seg = segundasNaturales(xs, ys)
                    val ft = Valor.FuncionTabulada(xs, ys, seg)
                    // error de interpolación: spline con la mitad de los nodos frente al completo en los nodos impares, ÷16
                    val medio = Valor.FuncionTabulada(DoubleArray(n + 1) { xs[2 * it] }, DoubleArray(n + 1) { ys[2 * it] }, segundasNaturales(DoubleArray(n + 1) { xs[2 * it] }, DoubleArray(n + 1) { ys[2 * it] }))
                    val interp = (0 until n).maxOf { abs((medio.evaluar(xs[2 * it + 1]) ?: 0.0) - ys[2 * it + 1]) } / 16
                    val s = SolucionIntegral(a, b, xs, ys, m) { x -> ft.evaluar(x) ?: Double.NaN }
                    val est = dif + interp
                    if (dif > 1e-5 * esc) return Resultado.fallo(ErrorNumerico.NoConverge(4 * n, 4 * N_MAX_VOLTERRA, "el trapecio en marcha no converge (¿núcleo o f no suaves?)"))
                    return Resultado.exito(s, CriterioParada.MetodoDirecto, MetodoId.INTEGRAL_VOLTERRA,
                        errorEstimado = ErrorEstimado(est, est / esc, OrigenError.DIFERENCIA_ENTRE_MALLAS), iteraciones = 4 * n,
                        comprobacion = comprobar(fn, lambda, a, b, s, true, ctx))
                }
                t1 = t2; t2 = t4; n *= 2
            }
            @Suppress("UNREACHABLE_CODE") error("inalcanzable")
        } catch (e: NoDefinida) {
            Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.x, "${e.que} no está definida en x = ${e.x}"))
        } catch (e: Singular) {
            Resultado.fallo(ErrorNumerico.ProblemaIncompatible("1 − λh/2·K(x, x) se anula: el paso implícito del trapecio no se puede dar"))
        }
    }

    /** Segundas derivadas del spline cúbico natural (Thomas). */
    internal fun segundasNaturales(x: DoubleArray, y: DoubleArray): DoubleArray {
        val n = x.size
        val m = DoubleArray(n)
        if (n < 3) return m
        val c = DoubleArray(n); val d = DoubleArray(n)
        for (i in 1 until n - 1) {
            val h0 = x[i] - x[i - 1]; val h1 = x[i + 1] - x[i]
            val diag = 2 * (h0 + h1) - h0 * c[i - 1]
            c[i] = h1 / diag
            d[i] = (6 * ((y[i + 1] - y[i]) / h1 - (y[i] - y[i - 1]) / h0) - h0 * d[i - 1]) / diag
        }
        for (i in n - 2 downTo 1) m[i] = d[i] - c[i] * m[i + 1]
        return m
    }

    fun valoresCaracteristicos(k: String, a: Double, b: Double, cuantos: Int, contexto: Contexto, ctx: ContextoCalculo): Resultado<ValoresNucleo> {
        validar("0", k, a, b, 1.0, contexto)?.let { return Resultado.fallo(it) }
        if (cuantos !in 1..50) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuántos", "entre 1 y 50"))
        val fn = compilar("0", k, contexto, ctx)!!
        return try {
            var n = 32
            var anterior = calcularValores(fn, a, b, n, cuantos, ctx)
            var difAnterior = Double.NaN
            while (true) {
                val n2 = 2 * n
                val actual = calcularValores(fn, a, b, n2, cuantos, ctx)
                val comunes = minOf(actual.caracteristicos.size, anterior.caracteristicos.size)
                val dif = if (comunes == 0) 0.0 else (0 until comunes).maxOf { abs(actual.caracteristicos[it] - anterior.caracteristicos[it]) / abs(actual.caracteristicos[it]) }
                if ((dif <= 1e-9 && actual.caracteristicos.size == anterior.caracteristicos.size) || n2 >= 256) {
                    if (actual.caracteristicos.isEmpty()) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("el núcleo es nulo (o casi): no tiene valores característicos"))
                    // error de la última malla: con el orden p observado en tres mallas, dif/(2^p − 1) (Richardson); sin orden fiable, dif
                    val p = if (difAnterior.isFinite() && dif > 0 && difAnterior > dif) kotlin.math.ln(difAnterior / dif) / kotlin.math.ln(2.0) else Double.NaN
                    val est = if (dif <= 1e-9) dif else if (p.isFinite() && p >= 0.5) dif / (Math.pow(2.0, minOf(p, 10.0)) - 1) else dif
                    val texto = "cambio con $n y $n2 nodos" + (if (p.isFinite()) "; orden observado %.1f".formatearRaiz(p) else "")
                    return Resultado.exito(actual, CriterioParada.MetodoDirecto, MetodoId.INTEGRAL_VALORES_NUCLEO,
                        errorEstimado = ErrorEstimado(null, est, OrigenError.DIFERENCIA_ENTRE_MALLAS), iteraciones = n2,
                        comprobacion = Comprobacion(texto, est <= 1e-3 && (dif <= 1e-9 || p.isFinite()), est))
                }
                anterior = actual; difAnterior = dif; n = n2
            }
            @Suppress("UNREACHABLE_CODE") error("inalcanzable")
        } catch (e: NoDefinida) {
            Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.x, "${e.que} no está definida en x = ${e.x}"))
        }
    }

    private fun calcularValores(fn: Funciones, a: Double, b: Double, n: Int, cuantos: Int, ctx: ContextoCalculo): ValoresNucleo {
        val (t, w) = gaussLegendre(n, a, b)
        val kk = Array(n) { i -> DoubleArray(n) { j -> ctx.punto(); fn.k(t[i], t[j]) } }
        val escK = max(kk.maxOf { fila -> fila.maxOf { abs(it) } }, 1e-300)
        val simetrico = (0 until n).all { i -> (0 until i).all { j -> abs(kk[i][j] - kk[j][i]) <= 1e-12 * escK } }
        val mu: DoubleArray = if (simetrico) {
            val datos = DoubleArray(n * n) { val i = it / n; val j = it % n; sqrt(w[i]) * kk[i][j] * sqrt(w[j]) }
            val r = JacobiSimetrica.de(Valor.Matriz(n, n, datos), ctx) as? Resultado.Exito ?: throw NoDefinida(a, "la descomposición del núcleo")
            DoubleArray(r.valor.valores.tamano) { r.valor.valores[it] }
        } else {
            val datos = DoubleArray(n * n) { val i = it / n; val j = it % n; kk[i][j] * w[j] }
            val r = ValoresPropios.general(Valor.Matriz(n, n, datos), ctx) as? Resultado.Exito ?: throw NoDefinida(a, "la descomposición del núcleo")
            val v = r.valor.valores
            (0 until v.tamano).filter { abs(v.im(it)) <= 1e-9 * max(abs(v.re(it)), 1e-300) }.map { v.re(it) }.toDoubleArray()
        }
        val maxMu = mu.maxOfOrNull { abs(it) } ?: 0.0
        val lam = mu.filter { abs(it) > 1e-10 * maxMu && maxMu > 0 }.map { 1 / it }.sortedBy { abs(it) }.take(cuantos)
        return ValoresNucleo(lam.toDoubleArray(), simetrico, n)
    }
}
