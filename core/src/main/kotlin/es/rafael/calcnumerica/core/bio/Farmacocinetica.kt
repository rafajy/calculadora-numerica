package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.interp.AjusteNoLineal
import es.rafael.calcnumerica.core.interp.DistribucionT
import es.rafael.calcnumerica.core.interp.ModeloParametrico
import es.rafael.calcnumerica.core.interp.OpcionesAjuste
import es.rafael.calcnumerica.core.ode.CampoEdo
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.reactions.Reacciones
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** La vía de administración. */
enum class ViaPK { BOLO, INFUSION, ORAL }

/** El modelo: uno o dos compartimentos (central y periférico). */
enum class ModeloPK { UN_COMPARTIMENTO, DOS_COMPARTIMENTOS }

/**
 * Los parámetros: la eliminación [k10] (1/tiempo) y el volumen [v] del compartimento central; con dos compartimentos, los intercambios [k12]
 * y [k21]; por vía oral, la absorción [ka] y la biodisponibilidad [f].
 */
data class ParametrosPK(val k10: Double, val v: Double, val k12: Double = 0.0, val k21: Double = 0.0, val ka: Double? = null, val f: Double = 1.0) {
    val modelo: ModeloPK get() = if (k12 > 0 || k21 > 0) ModeloPK.DOS_COMPARTIMENTOS else ModeloPK.UN_COMPARTIMENTO

    /** El aclaramiento CL = k₁₀·V. */
    val aclaramiento: Double get() = k10 * v
}

/** La pauta: la [via], la [cantidad] de cada dosis, la [duracion] de cada infusión, el número de [dosis] y el [intervalo] τ entre ellas. */
data class PautaPK(val via: ViaPK, val cantidad: Double, val duracion: Double = 0.0, val dosis: Int = 1, val intervalo: Double = 0.0) {
    /** El instante de cada dosis. */
    fun tiempos(): DoubleArray = DoubleArray(dosis) { it * intervalo }
}

/** El estado estacionario de una pauta repetida indefinidamente: máximo, mínimo y media en un intervalo. */
class EstacionarioPK(val cmax: Double, val cmin: Double, val cmedia: Double, val tmax: Double)

/**
 * La simulación: las [concentraciones] (cerradas) y las de la EDO en cada uno de los [tiempos] (con las dosis en bolo, el valor justo antes y
 * justo después), el máximo, la semivida terminal, el AUC por el trapecio lineal-logarítmico (y su extrapolación a ∞), el AUC exacto de toda
 * la pauta y, con dosis repetidas, la acumulación y el estado estacionario.
 */
class SimulacionPK internal constructor(
    tiempos: DoubleArray,
    concentraciones: DoubleArray,
    concentracionesEdo: DoubleArray,
    val tiemposDosis: DoubleArray,
    val cmax: Double,
    val tmax: Double,
    val semivida: Double,
    val aucTrapecio: Double,
    val extrapolacion: Double,
    val aucInfinito: Double,
    val acumulacion: Double?,
    val estacionario: EstacionarioPK?,
) : ConSalidas {
    private val t = tiempos.copyOf()
    private val c = concentraciones.copyOf()
    private val e = concentracionesEdo.copyOf()
    val tiempos: DoubleArray get() = t.copyOf()
    val concentraciones: DoubleArray get() = c.copyOf()
    val concentracionesEdo: DoubleArray get() = e.copyOf()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("Cmax", Valor.Escalar(cmax)))
        add(Salida("Tmax, t½, AUC 0–t, AUC 0–∞", Valor.Vector(doubleArrayOf(tmax, semivida, aucTrapecio, aucInfinito))))
        estacionario?.let { add(Salida("estacionario (Cmax, Cmin, Cmedia)", Valor.Vector(doubleArrayOf(it.cmax, it.cmin, it.cmedia)))) }
        add(Salida("C(t)", Valor.Tabla(listOf("t", "C", "C (EDO)"), t.indices.map { doubleArrayOf(t[it], c[it], e[it]) })))
    }
}

/** El ajuste de un modelo a datos C(t): los [parametros] (nombres en [nombres]) con sus IC, los datos y los ajustados. */
class AjustePK internal constructor(
    val modelo: ModeloPK,
    val via: ViaPK,
    val nombres: List<String>,
    parametros: DoubleArray,
    val intervalos: List<Pair<Double, Double>>?,
    val nivel: Double,
    val sumaCuadrados: Double,
    val r2: Double?,
    t: DoubleArray,
    c: DoubleArray,
    ajustados: DoubleArray,
    /** Los parámetros como [ParametrosPK] (para simular la curva ajustada). */
    val pk: ParametrosPK,
) : ConSalidas {
    private val p = parametros.copyOf()
    private val ts = t.copyOf()
    private val cs = c.copyOf()
    private val yh = ajustados.copyOf()
    val parametros: DoubleArray get() = p.copyOf()
    val t: DoubleArray get() = ts.copyOf()
    val c: DoubleArray get() = cs.copyOf()
    val ajustados: DoubleArray get() = yh.copyOf()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("parámetros (${nombres.joinToString(", ")})", Valor.Vector(p)))
        if (intervalos != null) add(Salida("IC ${(nivel * 100).toInt()} %", Valor.Tabla(listOf("parámetro", "valor", "inf", "sup"), p.indices.map { k -> doubleArrayOf(k + 1.0, p[k], intervalos[k].first, intervalos[k].second) })))
        add(Salida("datos y ajuste", Valor.Tabla(listOf("t", "C", "ajuste"), ts.indices.map { doubleArrayOf(ts[it], cs[it], yh[it]) })))
    }
}

/**
 * **Farmacocinética de compartimentos** (fase 26A, PB01; Gibaldi y Perrier, *Pharmacokinetics*, 2.ª ed., 1982, cap. 1–4; Rowland y Tozer,
 * *Clinical Pharmacokinetics and Pharmacodynamics*, 4.ª ed., 2011):
 * - La respuesta a una dosis en el compartimento central es una suma de exponenciales: un compartimento, e^(−kt); dos, A·e^(−αt) + B·e^(−βt)
 *   con α, β las raíces de λ² − (k₁₀ + k₁₂ + k₂₁)λ + k₁₀k₂₁. El bolo, la infusión (su integral) y la vía oral (su convolución con la absorción
 *   ka·e^(−ka·t), Bateman) dan **soluciones cerradas**, y las dosis repetidas se suman (superposición, el sistema es lineal).
 * - **EDO de contraste** con el motor de reacciones de la 24D (Intestino → Central → ∅, Central ⇄ Periférico) por Dormand–Prince, por tramos
 *   entre dosis: cada bolo o dosis oral se suma al compartimento en su instante.
 * - **Cmax y Tmax**: los extremos de cada tramo y las raíces de dC/dt (analítica) por TOMS 748. **AUC**: trapecio lineal al subir y logarítmico
 *   al bajar (exacto en un tramo exponencial), con la extrapolación C_última/λz; el exacto de toda la pauta es n·F·D/CL.
 * - **Estado estacionario**: la suma geométrica de cada exponencial, Σⱼ e^(−λ(t + jτ)) = e^(−λt)/(1 − e^(−λτ)); acumulación 1/(1 − e^(−λz·τ)).
 * - **Ajuste** a datos por Levenberg–Marquardt con todos los parámetros en escala logarítmica (positivos), varios arranques e IC t de Student.
 * **No es una herramienta clínica.**
 */
object Farmacocinetica {
    const val MAX_DOSIS = 1000
    const val MAX_PUNTOS = 4001
    const val AVISO_CLINICO = "No es una herramienta clínica: es un modelo teórico para aprender; no lo uses para decidir dosis."

    /** α ≥ β, los exponentes de la respuesta de dos compartimentos (con uno, k₁₀ y 0). */
    fun exponentes(p: ParametrosPK): Pair<Double, Double> {
        if (p.modelo == ModeloPK.UN_COMPARTIMENTO) return p.k10 to 0.0
        val a = p.k10 + p.k12 + p.k21
        val disc = sqrt(max(a * a - 4 * p.k10 * p.k21, 0.0))
        val alfa = (a + disc) / 2
        // β = k₁₀k₂₁/α evita la cancelación de (a − disc)/2
        return alfa to p.k10 * p.k21 / alfa
    }

    /** La respuesta a un bolo unidad en la concentración central: (Aᵢ/V, λᵢ). */
    private fun impulso(p: ParametrosPK): List<Pair<Double, Double>> {
        if (p.modelo == ModeloPK.UN_COMPARTIMENTO) return listOf(1 / p.v to p.k10)
        val (alfa, beta) = exponentes(p)
        return listOf((alfa - p.k21) / (alfa - beta) / p.v to alfa, (p.k21 - beta) / (alfa - beta) / p.v to beta)
    }

    /**
     * Un término de la respuesta a una dosis para s ≥ [Respuesta.inicioCola]: b·e^(−λu) o, si [conT], b·u·e^(−λu), con u = s − inicioCola.
     */
    private class Termino(val b: Double, val lambda: Double, val conT: Boolean)

    /** La respuesta a una dosis: los [terminos] de la cola (s ≥ [inicioCola]) y, si es una infusión, la subida durante ella. */
    private class Respuesta(val terminos: List<Termino>, val inicioCola: Double, val subida: ((Double) -> Double)?, val dSubida: ((Double) -> Double)?) {
        fun valor(s: Double): Double {
            if (s < 0) return 0.0
            if (s < inicioCola) return subida!!(s)
            val u = s - inicioCola
            var c = 0.0
            for (t in terminos) c += if (t.conT) t.b * u * exp(-t.lambda * u) else t.b * exp(-t.lambda * u)
            return c
        }

        fun derivada(s: Double): Double {
            if (s < 0) return 0.0
            if (s < inicioCola) return dSubida!!(s)
            val u = s - inicioCola
            var d = 0.0
            for (t in terminos) d += if (t.conT) t.b * (1 - t.lambda * u) * exp(-t.lambda * u) else -t.lambda * t.b * exp(-t.lambda * u)
            return d
        }

        /** Σⱼ≥1 de la cola en s + jτ (la contribución de infinitas dosis anteriores), por la suma geométrica. */
        fun anteriores(s: Double, tau: Double): Double {
            val u = s - inicioCola
            var c = 0.0
            for (t in terminos) {
                val q = exp(-t.lambda * tau)
                val g = q / (1 - q)
                c += if (t.conT) t.b * exp(-t.lambda * u) * (u * g + tau * q / ((1 - q) * (1 - q))) else t.b * exp(-t.lambda * u) * g
            }
            return c
        }
    }

    private fun respuesta(p: ParametrosPK, d: PautaPK): Respuesta {
        val g = impulso(p)
        return when (d.via) {
            ViaPK.BOLO -> Respuesta(g.map { (a, l) -> Termino(d.cantidad * a, l, false) }, 0.0, null, null)
            ViaPK.INFUSION -> {
                val tInf = d.duracion
                val r0 = d.cantidad / tInf
                // durante la infusión: R₀·Σ Aᵢ/λᵢ·(1 − e^(−λᵢs)); después, la cola desde T
                val subida = { s: Double -> g.sumOf { (a, l) -> r0 * a * -kotlin.math.expm1(-l * s) / l } }
                val dSubida = { s: Double -> g.sumOf { (a, l) -> r0 * a * exp(-l * s) } }
                Respuesta(g.map { (a, l) -> Termino(r0 * a * -kotlin.math.expm1(-l * tInf) / l, l, false) }, tInf, subida, dSubida)
            }
            ViaPK.ORAL -> {
                val ka = checkNotNull(p.ka)
                val fd = p.f * d.cantidad * ka
                val lista = ArrayList<Termino>()
                var absorcion = 0.0
                for ((a, l) in g) {
                    if (abs(ka - l) <= 1e-7 * max(ka, l)) {
                        lista.add(Termino(fd * a, l, true))
                    } else {
                        val b = fd * a / (ka - l)
                        lista.add(Termino(b, l, false))
                        absorcion -= b
                    }
                }
                if (absorcion != 0.0) lista.add(Termino(absorcion, ka, false))
                Respuesta(lista, 0.0, null, null)
            }
        }
    }

    /** La concentración central en [t] con la pauta [d] (superposición de las dosis dadas hasta [t], incluida la de [t]). */
    fun concentracion(p: ParametrosPK, d: PautaPK, t: Double): Double {
        val r = respuesta(p, d)
        var c = 0.0
        for (td in d.tiempos()) if (td <= t) c += r.valor(t - td)
        return c
    }

    private fun derivadaC(r: Respuesta, d: PautaPK, t: Double): Double {
        var s = 0.0
        for (td in d.tiempos()) if (td <= t) s += r.derivada(t - td)
        return s
    }

    private fun validar(p: ParametrosPK, d: PautaPK): ErrorNumerico? {
        fun positivo(x: Double) = x > 0 && x.isFinite()
        if (!positivo(p.k10)) return ErrorNumerico.ParametroInvalido("k₁₀", "la constante de eliminación debe ser positiva")
        if (!positivo(p.v)) return ErrorNumerico.ParametroInvalido("V", "el volumen debe ser positivo")
        if (p.modelo == ModeloPK.DOS_COMPARTIMENTOS && (!positivo(p.k12) || !positivo(p.k21))) return ErrorNumerico.ParametroInvalido("k₁₂, k₂₁", "con dos compartimentos, las dos deben ser positivas")
        if (p.k12 < 0 || p.k21 < 0) return ErrorNumerico.ParametroInvalido("k₁₂, k₂₁", "no pueden ser negativas")
        if (!(p.f > 0 && p.f <= 1)) return ErrorNumerico.ParametroInvalido("F", "la biodisponibilidad está entre 0 y 1")
        if (d.via == ViaPK.ORAL && (p.ka == null || !positivo(p.ka))) return ErrorNumerico.ParametroInvalido("ka", "la vía oral necesita una constante de absorción positiva")
        if (!positivo(d.cantidad)) return ErrorNumerico.ParametroInvalido("dosis", "debe ser positiva")
        if (d.via == ViaPK.INFUSION && !positivo(d.duracion)) return ErrorNumerico.ParametroInvalido("duración", "la infusión necesita una duración positiva")
        if (d.dosis !in 1..MAX_DOSIS) return ErrorNumerico.ParametroInvalido("número de dosis", "entre 1 y $MAX_DOSIS")
        if (d.dosis > 1 && !positivo(d.intervalo)) return ErrorNumerico.ParametroInvalido("intervalo", "con varias dosis, el intervalo τ debe ser positivo")
        if (d.dosis > 1 && d.via == ViaPK.INFUSION && d.duracion > d.intervalo) return ErrorNumerico.ParametroInvalido("duración", "cada infusión debe acabar antes de la siguiente dosis")
        return null
    }

    /** El texto del mecanismo para el motor de reacciones. */
    private fun mecanismo(p: ParametrosPK, oral: Boolean): String = buildString {
        if (oral) append("Intestino -> Central : ka\n")
        append("Central -> 0 : k10\n")
        if (p.modelo == ModeloPK.DOS_COMPARTIMENTOS) append("Central -> Periferico : k12\nPeriferico -> Central : k21\n")
    }

    /** La concentración por la EDO del motor de reacciones en cada instante de [ts] (con los saltos de los bolos ya en [ts] duplicados). */
    private fun porEdo(p: ParametrosPK, d: PautaPK, ts: DoubleArray, derecha: BooleanArray, ctx: ContextoCalculo): DoubleArray? {
        val oral = d.via == ViaPK.ORAL
        val red = (Reacciones.leer(mecanismo(p, oral)) as? Resultado.Exito)?.valor ?: return null
        val parametros = buildMap {
            put("k10", p.k10)
            if (oral) put("ka", checkNotNull(p.ka))
            if (p.modelo == ModeloPK.DOS_COMPARTIMENTOS) { put("k12", p.k12); put("k21", p.k21) }
        }
        val modelo = (Reacciones.compilar(red, parametros, Contexto()) as? Analizado.Ok)?.valor ?: return null
        val ic = red.especies.indexOf("Central")
        val ig = red.especies.indexOf("Intestino")
        val n = red.especies.size
        val dosis = d.tiempos()
        var tasa = 0.0
        val sistema = SistemaEdo(red.especies, campo = CampoEdo { t, y, dy -> modelo.campo(t, y, dy); dy[ic] += tasa })
        val x = DoubleArray(n)
        val salida = DoubleArray(ts.size)
        var t = 0.0
        var siguienteDosis = 0
        // ¿infusión en curso en el tramo (a, b)? (los tramos se cortan en los inicios y finales de cada infusión)
        fun tasaEn(m: Double): Double = if (d.via != ViaPK.INFUSION) 0.0 else dosis.count { m > it && m < it + d.duracion } * d.cantidad / d.duracion
        val cortes = (ts.toList() + dosis.toList() + (if (d.via == ViaPK.INFUSION) dosis.map { it + d.duracion } else emptyList())).filter { it <= ts.last() }.distinct().sorted()
        var k = 0
        for (corte in cortes) {
            ctx.punto()
            if (corte > t) {
                tasa = tasaEn((t + corte) / 2)
                val r = Integrador.resolver(MetodoId.EDO_RK45, sistema, t, corte, x, OpcionesEdo(rtol = 1e-12, atol = 1e-13 * d.cantidad, puntosSalida = 2, comprobar = false), ctx)
                val fin = (r as? Resultado.Exito)?.valor?.final() ?: return null
                fin.copyInto(x)
                t = corte
            }
            // los valores «antes» de una dosis en este instante
            while (k < ts.size && ts[k] == corte && !derecha[k]) { salida[k] = x[ic] / p.v; k++ }
            while (siguienteDosis < dosis.size && dosis[siguienteDosis] == corte) {
                when (d.via) {
                    ViaPK.BOLO -> x[ic] += d.cantidad
                    ViaPK.ORAL -> x[ig] += p.f * d.cantidad
                    ViaPK.INFUSION -> Unit
                }
                siguienteDosis++
            }
            while (k < ts.size && ts[k] == corte) { salida[k] = x[ic] / p.v; k++ }
        }
        return salida
    }

    /** Los extremos de C en [a, b] (tramo sin dosis dentro): los dos bordes (el izquierdo ya con la dosis) y las raíces de dC/dt. */
    private fun extremos(r: Respuesta, d: PautaPK, p: ParametrosPK, a: Double, b: Double, ctx: ContextoCalculo): List<Pair<Double, Double>> {
        val lista = arrayListOf(a to concentracion(p, d, a), b to concentracionIzquierda(r, d, b))
        val n = 64
        val f = FuncionEscalar { t -> derivadaC(r, d, t) }
        var ta = a + (b - a) * 1e-12
        var fa = f.evaluar(ta)
        for (i in 1..n) {
            val tb = if (i == n) b - (b - a) * 1e-12 else a + (b - a) * i / n
            val fb = f.evaluar(tb)
            if (fa == 0.0) lista.add(ta to concentracion(p, d, ta))
            else if (fa * fb < 0) {
                val raiz = (Toms748.resolver(f, ta, tb, ParametrosRaiz(1e-15 * max(1.0, b), 1e-15, 200), ctx) as? Resultado.Exito)?.valor?.x
                if (raiz != null) lista.add(raiz to concentracion(p, d, raiz))
            }
            ta = tb
            fa = fb
        }
        return lista
    }

    /** C justo antes de [t] (sin la dosis que se dé en t). */
    private fun concentracionIzquierda(r: Respuesta, d: PautaPK, t: Double): Double {
        var c = 0.0
        for (td in d.tiempos()) if (td < t) c += r.valor(t - td)
        return c
    }

    /** El AUC de 0 a tₙ por el trapecio lineal al subir (o con ceros) y logarítmico al bajar. */
    private fun trapecio(t: DoubleArray, c: DoubleArray): Double {
        var s = 0.0
        for (i in 1 until t.size) {
            val h = t[i] - t[i - 1]
            if (h <= 0) continue
            val a = c[i - 1]
            val b = c[i]
            s += if (b < a && b > 0) h * (a - b) / ln(a / b) else h * (a + b) / 2
        }
        return s
    }

    /** Simula la pauta [d] con los parámetros [p] de 0 a [tFinal] en [puntos] instantes (más los de las dosis). */
    fun simular(p: ParametrosPK, d: PautaPK, tFinal: Double, puntos: Int = 401, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionPK> {
        validar(p, d)?.let { return Resultado.fallo(it) }
        if (!(tFinal > 0 && tFinal.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo"))
        if (puntos !in 21..MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 21 y $MAX_PUNTOS"))
        val r = respuesta(p, d)
        val dosis = d.tiempos().filter { it <= tFinal }
        // la rejilla: uniforme, más cada dosis (con un bolo, dos veces: antes y después del salto) y cada final de infusión
        val marcas = ArrayList<Pair<Double, Boolean>>()
        for (i in 0 until puntos) marcas.add(tFinal * i / (puntos - 1) to true)
        for (td in dosis) {
            if (d.via == ViaPK.BOLO && td > 0) marcas.add(td to false)
            marcas.add(td to true)
            if (d.via == ViaPK.INFUSION && td + d.duracion < tFinal) marcas.add(td + d.duracion to true)
        }
        val ordenadas = marcas.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        val ts = DoubleArray(ordenadas.size) { ordenadas[it].first }
        val derecha = BooleanArray(ordenadas.size) { ordenadas[it].second }
        val c = DoubleArray(ts.size) { if (derecha[it]) concentracion(p, d, ts[it]) else concentracionIzquierda(r, d, ts[it]) }
        val ce = porEdo(p, d, ts, derecha, ctx) ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "la EDO de contraste no se pudo integrar"))
        // Cmax y Tmax: los extremos de cada tramo entre dosis
        var cmax = -1.0
        var tmax = 0.0
        val bordes = dosis + tFinal
        for (i in 0 until bordes.size - 1) {
            if (bordes[i + 1] <= bordes[i]) continue
            for ((t, v) in extremos(r, d, p, bordes[i], bordes[i + 1], ctx)) if (v > cmax + 1e-15 * abs(v)) { cmax = v; tmax = t }
        }
        val (alfa, beta) = exponentes(p)
        val lz = if (p.modelo == ModeloPK.UN_COMPARTIMENTO) alfa else beta
        val lambdaZ = if (d.via == ViaPK.ORAL) min(lz, checkNotNull(p.ka)) else lz
        val auc = trapecio(ts, c)
        val extrapolacion = c.last() / lambdaZ
        val aucInf = d.dosis * (if (d.via == ViaPK.ORAL) p.f else 1.0) * d.cantidad / p.aclaramiento
        var acumulacion: Double? = null
        var estacionario: EstacionarioPK? = null
        if (d.dosis > 1) {
            val tau = d.intervalo
            acumulacion = 1 / -kotlin.math.expm1(-lambdaZ * tau)
            val ss = { t: Double -> r.valor(t) + r.anteriores(t, tau) }
            val dss = FuncionEscalar { t -> r.derivada(t) + derivadaAnteriores(r, t, tau) }
            val cand = arrayListOf(0.0 to ss(0.0), tau to (r.valor(tau) + r.anteriores(tau, tau)))
            val n = 64
            var ta = tau * 1e-12
            var fa = dss.evaluar(ta)
            for (i in 1..n) {
                val tb = if (i == n) tau * (1 - 1e-12) else tau * i / n
                val fb = dss.evaluar(tb)
                if (fa * fb < 0) (Toms748.resolver(dss, ta, tb, ParametrosRaiz(1e-15 * tau, 1e-15, 200), ctx) as? Resultado.Exito)?.valor?.x?.let { cand.add(it to ss(it)) }
                ta = tb
                fa = fb
            }
            val mx = cand.maxBy { it.second }
            val mn = cand.minBy { it.second }
            val f = if (d.via == ViaPK.ORAL) p.f else 1.0
            estacionario = EstacionarioPK(mx.second, mn.second, f * d.cantidad / (p.aclaramiento * tau), mx.first)
        }
        val avisos = arrayListOf(Aviso(CodigoAviso.GENERAL, AVISO_CLINICO))
        if (d.via == ViaPK.ORAL && checkNotNull(p.ka) < lz) avisos.add(Aviso(CodigoAviso.GENERAL, "ka < k: la absorción es más lenta que la eliminación («flip-flop») y la fase terminal la marca la absorción"))
        if (dosis.size < d.dosis) avisos.add(Aviso(CodigoAviso.GENERAL, "solo ${dosis.size} de las ${d.dosis} dosis caen antes del tiempo final"))
        var dif = 0.0
        for (i in c.indices) dif = max(dif, abs(c[i] - ce[i]))
        val escala = max(c.max(), Double.MIN_VALUE)
        return Resultado.exito(
            SimulacionPK(ts, c, ce, dosis.toDoubleArray(), cmax, tmax, ln(2.0) / lambdaZ, auc, extrapolacion, aucInf, acumulacion, estacionario),
            CriterioParada.MetodoDirecto, MetodoId.BIO_FARMACO_SIMULACION, avisos = avisos,
            comprobacion = Comprobacion("la solución cerrada y la EDO del motor de reacciones (Dormand–Prince) coinciden", dif <= 1e-8 * escala, dif / escala),
        )
    }

    private fun derivadaAnteriores(r: Respuesta, s: Double, tau: Double): Double {
        val h = 1e-7 * tau
        return (r.anteriores(s + h, tau) - r.anteriores(s - h, tau)) / (2 * h)
    }

    /** Los nombres de los parámetros que se ajustan con [modelo] y [via]. */
    fun nombres(modelo: ModeloPK, via: ViaPK): List<String> = (if (via == ViaPK.ORAL) listOf("ka") else emptyList()) +
        if (modelo == ModeloPK.UN_COMPARTIMENTO) listOf("k", "V") else listOf("k10", "k12", "k21", "V1")

    private fun desdeVector(modelo: ModeloPK, via: ViaPK, q: DoubleArray, f: Double): ParametrosPK {
        var i = 0
        val ka = if (via == ViaPK.ORAL) q[i++] else null
        return if (modelo == ModeloPK.UN_COMPARTIMENTO) ParametrosPK(k10 = q[i], v = q[i + 1], ka = ka, f = f)
        else ParametrosPK(k10 = q[i], k12 = q[i + 1], k21 = q[i + 2], v = q[i + 3], ka = ka, f = f)
    }

    /**
     * Ajusta el [modelo] a las concentraciones [c] medidas en [t] tras la pauta [d] (con la biodisponibilidad [f] fija: con V libre no se puede
     * estimar). Todos los parámetros, en escala logarítmica.
     */
    fun ajustar(modelo: ModeloPK, d: PautaPK, f: Double, t: DoubleArray, c: DoubleArray, nivel: Double = 0.95, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<AjustePK> {
        val nombres = nombres(modelo, d.via)
        val np = nombres.size
        if (t.size != c.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hace falta una concentración por cada tiempo"))
        if (t.size < np + 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos ${np + 1} puntos para $np parámetros"))
        if (t.size > MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "como mucho $MAX_PUNTOS puntos"))
        for (i in t.indices) {
            if (!t[i].isFinite() || !c[i].isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "el punto ${i + 1} no es finito"))
            if (t[i] < 0 || c[i] < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "tiempos y concentraciones deben ser ≥ 0 (punto ${i + 1})"))
        }
        if (!(f > 0 && f <= 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("F", "la biodisponibilidad está entre 0 y 1"))
        if (!(nivel > 0 && nivel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "entre 0 y 1"))
        val prueba = ParametrosPK(k10 = 1.0, v = 1.0, ka = if (d.via == ViaPK.ORAL) 2.0 else null, f = f)
        validar(prueba, d)?.let { return Resultado.fallo(it) }
        // arranques: λz de la pendiente de ln C en los tres últimos puntos positivos; V de la dosis y el AUC (V ≈ F·D/(AUC·λz))
        val pos = t.indices.filter { c[it] > 0 }.sortedBy { t[it] }
        if (pos.size < 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos tres concentraciones positivas"))
        val cola = pos.takeLast(3)
        val mt = cola.map { t[it] }.average()
        val ml = cola.map { ln(c[it]) }.average()
        val sxx = cola.sumOf { (t[it] - mt) * (t[it] - mt) }
        val pend = if (sxx > 0) cola.sumOf { (t[it] - mt) * (ln(c[it]) - ml) } / sxx else -0.1
        val lz = if (pend < 0) -pend else 1 / max(t[pos.last()], 1e-12)
        val orden = t.indices.sortedBy { t[it] }
        val auc = trapecio(DoubleArray(orden.size + 1) { if (it == 0) 0.0 else t[orden[it - 1]] }, DoubleArray(orden.size + 1) { if (it == 0) (if (d.via == ViaPK.BOLO) c[orden[0]] else 0.0) else c[orden[it - 1]] }) + c[pos.last()] / lz
        val v0 = f * d.cantidad * d.dosis / max(auc * lz, 1e-300)
        val arranques = buildList {
            for (fv in doubleArrayOf(1.0, 0.5, 2.0)) for (fa in if (d.via == ViaPK.ORAL) doubleArrayOf(5.0, 2.0, 15.0) else doubleArrayOf(1.0)) {
                val q = ArrayList<Double>()
                if (d.via == ViaPK.ORAL) q.add(lz * fa)
                if (modelo == ModeloPK.UN_COMPARTIMENTO) { q.add(lz); q.add(v0 * fv) } else { q.add(3 * lz); q.add(3 * lz); q.add(1.5 * lz); q.add(v0 * fv / 3) }
                add(DoubleArray(q.size) { ln(q[it]) })
            }
        }
        val x = DoubleArray(t.size) { it.toDouble() }
        val modeloLM = ModeloParametrico { i, q ->
            val pk = desdeVector(modelo, d.via, DoubleArray(q.size) { exp(q[it]) }, f)
            concentracion(pk, d, t[i.toInt()])
        }
        var mejor: es.rafael.calcnumerica.core.interp.ResultadoAjuste? = null
        var mejorRss = Double.POSITIVE_INFINITY
        var motivo: String? = null
        val suelo = 1e-28 * c.sumOf { it * it }
        for (q0 in arranques) {
            ctx.punto()
            when (val r = AjusteNoLineal.ajustar("C", modeloLM, nombres.map { "ln$it" }, q0, x, c, opciones = OpcionesAjuste(1e-13, 500), ctx = ctx)) {
                is Resultado.Exito -> {
                    val rss = r.valor.residuos.sumOf { it * it }
                    if (rss < mejorRss) { mejorRss = rss; mejor = r.valor }
                    if (rss <= suelo) break
                }
                is Resultado.Fallo -> motivo = r.error.mensaje
            }
        }
        val a = mejor ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudo ajustar el modelo: ${motivo ?: "sin convergencia"}"))
        val q = a.coeficientes
        val p = DoubleArray(np) { exp(q[it]) }
        val se = a.erroresEstandar
        val dof = a.gradosLibertad
        val ic = if (se != null && dof > 0) {
            val tq = DistribucionT.cuantil(0.5 + nivel / 2, dof.toDouble())
            List(np) { exp(q[it] - tq * se[it]) to exp(q[it] + tq * se[it]) }.takeIf { l -> l.all { it.first.isFinite() && it.second.isFinite() } }
        } else null
        val avisos = arrayListOf(Aviso(CodigoAviso.GENERAL, AVISO_CLINICO), Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "el ajuste es un mínimo local de la suma de cuadrados desde varios arranques"))
        if (d.via == ViaPK.ORAL && modelo == ModeloPK.UN_COMPARTIMENTO && p[0] < p[1]) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "«flip-flop»: con ka < k, intercambiar ka y k (con V·k/ka) da la misma curva; sin datos intravenosos no se puede saber cuál es cuál"))
        }
        if (ic == null) avisos.add(Aviso(CodigoAviso.GENERAL, "sin grados de libertad o con parámetros no determinados por los datos, no hay intervalos de confianza"))
        val pk = desdeVector(modelo, d.via, p, f)
        val ajustados = DoubleArray(t.size) { concentracion(pk, d, t[it]) }
        return Resultado.exito(
            AjustePK(modelo, d.via, nombres, p, ic, nivel, mejorRss, a.r2, t, c, ajustados, pk),
            CriterioParada.ToleranciaRelativa(1e-13), MetodoId.BIO_FARMACO_AJUSTE, iteraciones = a.iteraciones, avisos = avisos,
        )
    }
}
