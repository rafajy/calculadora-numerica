package es.rafael.calcnumerica.core.quad

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.TodasLasRaices
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Una curva del plano: y = f(x), (x(t), y(t)) o r = r(θ). */
sealed interface Curva {
    class Cartesiana(val f: FuncionEscalar) : Curva
    class Parametrica(val x: FuncionEscalar, val y: FuncionEscalar) : Curva
    class Polar(val r: FuncionEscalar) : Curva

    /** El punto (x, y) del parámetro [t] (x, t o θ). */
    fun punto(t: Double): Pair<Double, Double> = when (this) {
        is Cartesiana -> t to f.evaluar(t)
        is Parametrica -> x.evaluar(t) to y.evaluar(t)
        is Polar -> r.evaluar(t).let { it * kotlin.math.cos(t) to it * kotlin.math.sin(t) }
    }
}

/** Un valor con la cota de su error (la suma de las de Gauss–Kronrod de cada tramo). */
class ValorConError(val valor: Double, val error: Double?)

/** El área entre dos curvas: el total, su error, los cortes interiores y el área de cada tramo entre cortes. */
class AreaEntreCurvas(val valor: Double, val error: Double?, val cortes: List<Double>, val tramos: List<Double>)

/** La curvatura κ en el punto (x, y) del parámetro t, el radio 1/κ (∞ si κ = 0) y el centro del círculo osculador (NaN si κ = 0). */
class Curvatura(val t: Double, val x: Double, val y: Double, val kappa: Double, val radio: Double, val centroX: Double, val centroY: Double)

/** El centroide (x̄, ȳ) de la región entre dos curvas y su área. */
class Centroide(val area: Double, val x: Double, val y: Double, val error: Double?)

/**
 * Aplicaciones de la integral (fase 21G; Stewart, *Cálculo de una variable*, cap. 6 y 8; Apostol, *Calculus* I, cap. 2 y 14). Toda integral
 * es Gauss–Kronrod 15/7 global (4B) con su error estimado; un integrando con valor absoluto (|f − g|) se parte en los ceros, hallados con
 * «Todas las raíces» (3B, la del explorador 5B), para integrar en cada tramo una función suave.
 *
 * Las derivadas de la longitud de arco y la curvatura son diferencias centradas de 5 puntos (orden 4) con un paso que no sale del intervalo
 * [a, b] (cerca de un extremo, un octavo de la distancia a él: el error relativo de la diferencia, que entonces no baja con el paso, queda en ~(1/8)⁴): así x^(3/2) en [0, 4] no se evalúa en x < 0.
 */
object AplicacionesIntegral {
    private val PARAMETROS = ParametrosIntegral(tolRel = 1e-12)
    private const val EPS = 2.220446049250313E-16
    private val PASO1 = Math.pow(EPS, 1.0 / 5)
    private val PASO2 = Math.pow(EPS, 1.0 / 6)

    /** ∫ₐᵇ h, con una tolerancia absoluta de 1e-13 × (b − a)·máx|h| (para que una integral nula también converja). */
    fun integrar(h: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): ValorConError {
        if (a == b) return ValorConError(0.0, 0.0)
        var m = 0.0
        for (k in 0..32) h.evaluar(a + (b - a) * (k + 0.5) / 33.5).takeIf { it.isFinite() }?.let { m = max(m, abs(it)) }
        val p = PARAMETROS.copy(tolAbs = 1e-13 * abs(b - a) * m)
        return when (val r = GaussKronrodGlobal.integrar(h, a, b, p, ctx)) {
            is Resultado.Exito -> ValorConError(r.valor.valor, r.errorEstimado?.absoluto)
            is Resultado.Fallo -> throw InterrupcionCalculo(r.error)
        }
    }

    /** Los ceros de [h] estrictamente dentro de (a, b), ordenados. */
    fun ceros(h: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): List<Double> {
        val margen = 1e-9 * (b - a)
        return when (val r = TodasLasRaices.buscar(h, a, b, ParametrosRaiz(), ctx)) {
            is Resultado.Exito -> r.valor.raices.map { it.x }.filter { it > a + margen && it < b - margen }.sorted()
            is Resultado.Fallo -> if (r.error is ErrorNumerico.SinRaices) emptyList() else throw InterrupcionCalculo(r.error)
        }
    }

    /** ∫ₐᵇ |h|: se parte en los ceros de h y se suma |∫ h| de cada tramo. */
    fun integralAbsoluta(h: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): AreaEntreCurvas {
        require(a < b) { "hace falta a < b" }
        val cortes = ceros(h, a, b, ctx)
        val bordes = listOf(a) + cortes + b
        val tramos = ArrayList<Double>()
        var error = 0.0
        for (k in 0 until bordes.size - 1) {
            val r = integrar(h, bordes[k], bordes[k + 1], ctx)
            tramos.add(abs(r.valor))
            error += r.error ?: 0.0
        }
        return AreaEntreCurvas(tramos.sum(), error, cortes, tramos)
    }

    /** El área entre y = f(x) e y = g(x) en [a, b]: ∫ |f − g|, partida en los cortes. */
    fun areaEntre(f: FuncionEscalar, g: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): AreaEntreCurvas =
        integralAbsoluta(FuncionEscalar { f.evaluar(it) - g.evaluar(it) }, a, b, ctx)

    /** Discos o arandelas alrededor del eje horizontal y = [c]: π ∫ |(f − c)² − (g − c)²| (g = c, discos, si [g] es `null`). */
    fun volumenDiscos(f: FuncionEscalar, g: FuncionEscalar?, a: Double, b: Double, c: Double, ctx: ContextoCalculo): ValorConError {
        val r = integralAbsoluta(FuncionEscalar { x -> val u = f.evaluar(x) - c; val v = (g?.evaluar(x) ?: c) - c; u * u - v * v }, a, b, ctx)
        return ValorConError(PI * r.valor, r.error?.let { PI * it })
    }

    /** Capas cilíndricas alrededor del eje vertical x = [c]: 2π ∫ |x − c|·|f − g| (g = 0 si [g] es `null`). */
    fun volumenCapas(f: FuncionEscalar, g: FuncionEscalar?, a: Double, b: Double, c: Double, ctx: ContextoCalculo): ValorConError {
        val r = integralAbsoluta(FuncionEscalar { x -> (x - c) * (f.evaluar(x) - (g?.evaluar(x) ?: 0.0)) }, a, b, ctx)
        return ValorConError(2 * PI * r.valor, r.error?.let { 2 * PI * it })
    }

    /** f′(t) con diferencias centradas de 5 puntos; el paso no sale de [a, b]. */
    internal fun derivada1(f: FuncionEscalar, t: Double, a: Double, b: Double, escala: Double): Double {
        val h = min(PASO1 * max(abs(t), escala), min(t - a, b - t) / 8)
        return (-f.evaluar(t + 2 * h) + 8 * f.evaluar(t + h) - 8 * f.evaluar(t - h) + f.evaluar(t - 2 * h)) / (12 * h)
    }

    internal fun derivada2(f: FuncionEscalar, t: Double, a: Double, b: Double, escala: Double): Double {
        val h = min(PASO2 * max(abs(t), escala), min(t - a, b - t) / 8)
        return (-f.evaluar(t + 2 * h) + 16 * f.evaluar(t + h) - 30 * f.evaluar(t) + 16 * f.evaluar(t - h) - f.evaluar(t - 2 * h)) / (12 * h * h)
    }

    /** La longitud de arco: ∫ √(1 + f′²) dx, ∫ √(x′² + y′²) dt o ∫ √(r² + r′²) dθ. */
    fun longitud(curva: Curva, a: Double, b: Double, ctx: ContextoCalculo): ValorConError {
        require(a < b) { "hace falta a < b" }
        val s = b - a
        val h = when (curva) {
            is Curva.Cartesiana -> FuncionEscalar { t -> hypot(1.0, derivada1(curva.f, t, a, b, s)) }
            is Curva.Parametrica -> FuncionEscalar { t -> hypot(derivada1(curva.x, t, a, b, s), derivada1(curva.y, t, a, b, s)) }
            is Curva.Polar -> FuncionEscalar { t -> hypot(curva.r.evaluar(t), derivada1(curva.r, t, a, b, s)) }
        }
        return integrar(h, a, b, ctx)
    }

    /**
     * κ = |x′y″ − y′x″| / (x′² + y′²)^(3/2) en t (para y = f(x), x = t; para r(θ), x = r cos θ e y = r sin θ). El centro del círculo osculador
     * está a 1/κ del punto, hacia el lado al que se curva. [escala] es la de t (el ancho del intervalo que se mira): fija el paso.
     */
    fun curvatura(curva: Curva, t: Double, ctx: ContextoCalculo, escala: Double = 1.0): Curvatura {
        ctx.punto()
        val inf = Double.NEGATIVE_INFINITY
        val sup = Double.POSITIVE_INFINITY
        val (xt, yt) = when (curva) {
            is Curva.Cartesiana -> FuncionEscalar { it } to curva.f
            is Curva.Parametrica -> curva.x to curva.y
            is Curva.Polar -> FuncionEscalar { s -> curva.r.evaluar(s) * kotlin.math.cos(s) } to FuncionEscalar { s -> curva.r.evaluar(s) * kotlin.math.sin(s) }
        }
        val x1 = derivada1(xt, t, inf, sup, escala)
        val y1 = derivada1(yt, t, inf, sup, escala)
        val x2 = derivada2(xt, t, inf, sup, escala)
        val y2 = derivada2(yt, t, inf, sup, escala)
        val (px, py) = curva.punto(t)
        val v2 = x1 * x1 + y1 * y1
        val v = sqrt(v2)
        if (!(v > 0.0)) throw InterrupcionCalculo(ErrorNumerico.FuncionNoDefinida(t, "la velocidad de la curva es 0 o no está definida en t = $t: no hay tangente"))
        val conSigno = (x1 * y2 - y1 * x2) / (v2 * v)
        // κ por debajo del ruido de las diferencias (una recta) es 0
        val longitud = maxOf(v, abs(px), abs(py), Double.MIN_VALUE)
        if (!conSigno.isFinite()) throw InterrupcionCalculo(ErrorNumerico.FuncionNoDefinida(t, "la curvatura no está definida en t = $t"))
        if (abs(conSigno) * longitud < 1e-9) return Curvatura(t, px, py, 0.0, Double.POSITIVE_INFINITY, Double.NaN, Double.NaN)
        val radio = 1 / conSigno
        return Curvatura(t, px, py, abs(conSigno), abs(radio), px - y1 / v * radio, py + x1 / v * radio)
    }

    /** El centroide de la región entre f y g en [a, b]: A = ∫|f − g|, x̄ = ∫x|f − g|/A, ȳ = ∫((f + g)/2)|f − g|/A. */
    fun centroide(f: FuncionEscalar, g: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): Centroide {
        require(a < b) { "hace falta a < b" }
        val d = FuncionEscalar { f.evaluar(it) - g.evaluar(it) }
        val bordes = listOf(a) + ceros(d, a, b, ctx) + b
        var area = 0.0
        var mx = 0.0
        var my = 0.0
        var error = 0.0
        for (k in 0 until bordes.size - 1) {
            val (p, q) = bordes[k] to bordes[k + 1]
            val s = if (d.evaluar((p + q) / 2) >= 0) 1.0 else -1.0
            val ra = integrar(FuncionEscalar { s * d.evaluar(it) }, p, q, ctx)
            val rx = integrar(FuncionEscalar { s * it * d.evaluar(it) }, p, q, ctx)
            val ry = integrar(FuncionEscalar { x -> val u = f.evaluar(x); val w = g.evaluar(x); s * (u * u - w * w) / 2 }, p, q, ctx)
            area += ra.valor; mx += rx.valor; my += ry.valor
            error += ra.error ?: 0.0
        }
        if (!(area > 0.0)) throw InterrupcionCalculo(ErrorNumerico.FuncionNoDefinida(null, "la región tiene área 0: no hay centroide"))
        return Centroide(area, mx / area, my / area, error)
    }

    /** El área encerrada por una curva paramétrica: |∫ y·x′ dt|. */
    fun areaParametrica(x: FuncionEscalar, y: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): ValorConError {
        require(a < b) { "hace falta a < b" }
        val r = integrar(FuncionEscalar { t -> y.evaluar(t) * derivada1(x, t, a, b, b - a) }, a, b, ctx)
        return ValorConError(abs(r.valor), r.error)
    }

    /** El área barrida por r = r(θ): ½ ∫ r² dθ. */
    fun areaPolar(r: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): ValorConError {
        require(a < b) { "hace falta a < b" }
        val v = integrar(FuncionEscalar { t -> r.evaluar(t).let { it * it } / 2 }, a, b, ctx)
        return ValorConError(v.valor, v.error)
    }
}
