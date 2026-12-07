package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import java.lang.Math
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
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** La ecuación de estado. */
enum class EcuacionEstado { IDEAL, VAN_DER_WAALS, REDLICH_KWONG }

/** Un gas: su ecuación y sus constantes a (L²·bar/mol², con K^½ en Redlich–Kwong) y b (L/mol). */
data class Gas(val ecuacion: EcuacionEstado, val a: Double = 0.0, val b: Double = 0.0)

/** El punto crítico (molar): V_c (L/mol), P_c (bar) y T_c (K). */
data class PuntoCritico(val v: Double, val p: Double, val t: Double)

/** La coexistencia líquido-vapor por la regla de Maxwell a una temperatura: la presión de vapor, los volúmenes de las dos fases y las dos áreas. */
class SaturacionMaxwell(val presion: Double, val vLiquido: Double, val vGas: Double, val area1: Double, val area2: Double)

/** Las isotermas P(V) (molares) de un gas en las temperaturas [t], con la coexistencia de cada una (null por encima de T_c) y el punto crítico. */
class IsotermasGas internal constructor(val gas: Gas, val t: DoubleArray, v: DoubleArray, val p: List<DoubleArray>, val saturacion: List<SaturacionMaxwell?>, val critico: PuntoCritico?) : ConSalidas {
    private val vs = v.copyOf()
    val v: DoubleArray get() = vs.copyOf()

    override fun salidas(): List<Salida> = buildList {
        critico?.let { add(Salida("punto crítico (V, P, T)", Valor.Vector(doubleArrayOf(it.v, it.p, it.t)))) }
        val sat = t.indices.filter { saturacion[it] != null }
        if (sat.isNotEmpty()) add(Salida("saturación (T, P, V líquido, V gas)", Valor.Tabla(listOf("T", "P", "V líquido", "V gas"), sat.map { k -> saturacion[k]!!.let { doubleArrayOf(t[k], it.presion, it.vLiquido, it.vGas) } })))
        add(Salida("isotermas", Valor.Tabla(listOf("V") + t.map { "P(${it} K)" }, vs.indices.map { i -> doubleArrayOf(vs[i]) + DoubleArray(t.size) { p[it][i] } })))
    }
}

/** Un proceso de un gas ideal. */
enum class Proceso(val palabra: String) { ISOTERMO("isotermo"), ADIABATICO("adiabatico"), ISOBARO("isobaro"), ISOCORO("isocoro") }

/** Hasta dónde llega un proceso: un volumen, una presión, una temperatura, el estado inicial o (isotermo) la adiabática del estado inicial. */
enum class Hasta { V, P, T, INICIO, ADIABATICA_INICIAL }

/** Un paso de un ciclo. */
data class PasoCiclo(val proceso: Proceso, val hasta: Hasta, val valor: Double = 0.0)

/** El estado inicial de un ciclo: presión (bar) y volumen (L). */
data class EstadoInicial(val p: Double, val v: Double)

/** Lo leído de un ciclo escrito. */
class CicloLeido internal constructor(val pasos: List<PasoCiclo>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("pasos", Valor.Escalar(pasos.size.toDouble())))
}

/** Un estado (P en bar, V en L, T en K). */
data class EstadoGas(val p: Double, val v: Double, val t: Double)

/** Un proceso ya resuelto: su tipo, los estados de los extremos, el trabajo que hace el gas, el calor que recibe y ΔU (J), y la curva P–V. */
class ProcesoResuelto internal constructor(val proceso: Proceso, val inicio: EstadoGas, val fin: EstadoGas, val trabajo: Double, val calor: Double, val variacionU: Double, val curvaV: DoubleArray, val curvaP: DoubleArray)

/** El ciclo: los [estados], los [procesos], el trabajo neto, el calor absorbido, el rendimiento (si absorbe calor) y si vuelve al estado inicial. */
class CicloTermo internal constructor(val estados: List<EstadoGas>, val procesos: List<ProcesoResuelto>, val trabajoNeto: Double, val calorAbsorbido: Double, val rendimiento: Double?, val cerrado: Boolean) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        rendimiento?.let { add(Salida("rendimiento", Valor.Escalar(it))) }
        add(Salida("trabajo neto y calor absorbido (J)", Valor.Vector(doubleArrayOf(trabajoNeto, calorAbsorbido))))
        add(Salida("estados (P, V, T)", Valor.Tabla(listOf("P (bar)", "V (L)", "T (K)"), estados.map { doubleArrayOf(it.p, it.v, it.t) })))
        add(Salida("procesos (W, Q, ΔU)", Valor.Tabla(listOf("W (J)", "Q (J)", "ΔU (J)"), procesos.map { doubleArrayOf(it.trabajo, it.calor, it.variacionU) })))
    }
}

/** Los ciclos clásicos de un gas ideal, como estado inicial y pasos (presión inicial 1 bar si no se da). */
object Ciclos {
    /** Carnot entre [tc] y [tf] con [n] moles: expansión isoterma de [v1] a [v2], adiabática hasta [tf], compresión isoterma y adiabática. */
    fun carnot(tc: Double, tf: Double, n: Double, v1: Double, v2: Double): Pair<EstadoInicial, List<PasoCiclo>> =
        EstadoInicial(n * Termodinamica.R * tc / v1, v1) to listOf(
            PasoCiclo(Proceso.ISOTERMO, Hasta.V, v2), PasoCiclo(Proceso.ADIABATICO, Hasta.T, tf),
            PasoCiclo(Proceso.ISOTERMO, Hasta.ADIABATICA_INICIAL), PasoCiclo(Proceso.ADIABATICO, Hasta.INICIO),
        )

    /** Otto con [n] moles desde [t1] a 1 bar: compresión adiabática de razón [r], calentamiento isócoro hasta [t3], expansión y enfriamiento isócoro. */
    fun otto(n: Double, t1: Double, r: Double, t3: Double): Pair<EstadoInicial, List<PasoCiclo>> {
        val v1 = n * Termodinamica.R * t1
        return EstadoInicial(1.0, v1) to listOf(PasoCiclo(Proceso.ADIABATICO, Hasta.V, v1 / r), PasoCiclo(Proceso.ISOCORO, Hasta.T, t3), PasoCiclo(Proceso.ADIABATICO, Hasta.V, v1), PasoCiclo(Proceso.ISOCORO, Hasta.INICIO))
    }

    /** Diesel: compresión adiabática de razón [r], calentamiento isobaro con razón de corte [rc], expansión adiabática y enfriamiento isócoro. */
    fun diesel(n: Double, t1: Double, r: Double, rc: Double): Pair<EstadoInicial, List<PasoCiclo>> {
        val v1 = n * Termodinamica.R * t1
        return EstadoInicial(1.0, v1) to listOf(PasoCiclo(Proceso.ADIABATICO, Hasta.V, v1 / r), PasoCiclo(Proceso.ISOBARO, Hasta.V, rc * v1 / r), PasoCiclo(Proceso.ADIABATICO, Hasta.V, v1), PasoCiclo(Proceso.ISOCORO, Hasta.INICIO))
    }

    /** Brayton: compresión adiabática hasta [rp] bar, calentamiento isobaro hasta [t3], expansión adiabática a 1 bar y enfriamiento isobaro. */
    fun brayton(n: Double, t1: Double, rp: Double, t3: Double): Pair<EstadoInicial, List<PasoCiclo>> {
        val v1 = n * Termodinamica.R * t1
        return EstadoInicial(1.0, v1) to listOf(PasoCiclo(Proceso.ADIABATICO, Hasta.P, rp), PasoCiclo(Proceso.ISOBARO, Hasta.T, t3), PasoCiclo(Proceso.ADIABATICO, Hasta.P, 1.0), PasoCiclo(Proceso.ISOBARO, Hasta.INICIO))
    }
}

/**
 * **Termodinámica de gases reales y ciclos** (fase 26L, PF05; Çengel y Boles, *Thermodynamics*, 9.ª ed., 2019, cap. 3, 9 y 10; Poling,
 * Prausnitz y O'Connell, *The Properties of Gases and Liquids*, 5.ª ed., 2001, cap. 4). Unidades: bar, L, K y mol (R = 0,08314462618
 * L·bar/(mol·K)); los trabajos y calores, en J (1 L·bar = 100 J).
 * - **Ecuaciones de estado**: ideal P = RT/V; Van der Waals P = RT/(V − b) − a/V²; Redlich–Kwong P = RT/(V − b) − a/(√T·V(V + b)).
 * - **Volúmenes** a (P, T): las raíces de la cúbica en V > b, cada una con encierro garantizado entre los extremos de la cúbica (TOMS 748).
 * - **Regla de Maxwell** (áreas iguales): la presión de vapor P_s cumple ∫ P dV = P_s(V_g − V_l) entre los volúmenes de las dos fases, con la
 *   integral exacta de la ecuación; se resuelve por TOMS 748 entre los extremos locales de la isoterma.
 * - **Ciclos de un gas ideal** (n moles, γ): isotermo W = nRT·ln(V₂/V₁); adiabático W = (P₁V₁ − P₂V₂)/(γ − 1); isobaro W = P·ΔV; isócoro W = 0;
 *   ΔU = n·Cv·ΔT con Cv = R/(γ − 1) y Q = ΔU + W. Rendimiento = W neto/Q absorbido.
 */
object Termodinamica {
    /** R en L·bar/(mol·K). */
    const val R = 0.08314462618
    const val LBAR_J = 100.0
    const val MAX_TEMPERATURAS = 12
    const val MAX_PASOS = 40
    private const val OMEGA_A_RK = 0.42748023354034140 // 1/(9(2^(1/3) − 1))
    private const val OMEGA_B_RK = 0.08664034996495772 // (2^(1/3) − 1)/3

    /** P(V, T) molar. */
    fun presion(g: Gas, v: Double, t: Double): Double = when (g.ecuacion) {
        EcuacionEstado.IDEAL -> R * t / v
        EcuacionEstado.VAN_DER_WAALS -> R * t / (v - g.b) - g.a / (v * v)
        EcuacionEstado.REDLICH_KWONG -> R * t / (v - g.b) - g.a / (sqrt(t) * v * (v + g.b))
    }

    /** ∫ P dV (primitiva exacta) en [v]. */
    private fun primitiva(g: Gas, v: Double, t: Double): Double = when (g.ecuacion) {
        EcuacionEstado.IDEAL -> R * t * ln(v)
        EcuacionEstado.VAN_DER_WAALS -> R * t * ln(v - g.b) + g.a / v
        EcuacionEstado.REDLICH_KWONG -> R * t * ln(v - g.b) - g.a / (g.b * sqrt(t)) * ln(v / (v + g.b))
    }

    /** dP/dV en [v]. */
    private fun derivada(g: Gas, v: Double, t: Double): Double = when (g.ecuacion) {
        EcuacionEstado.IDEAL -> -R * t / (v * v)
        EcuacionEstado.VAN_DER_WAALS -> -R * t / ((v - g.b) * (v - g.b)) + 2 * g.a / (v * v * v)
        EcuacionEstado.REDLICH_KWONG -> -R * t / ((v - g.b) * (v - g.b)) + g.a * (2 * v + g.b) / (sqrt(t) * v * v * (v + g.b) * (v + g.b))
    }

    /** El punto crítico (null para el gas ideal). */
    fun critico(g: Gas): PuntoCritico? = when (g.ecuacion) {
        EcuacionEstado.IDEAL -> null
        EcuacionEstado.VAN_DER_WAALS -> PuntoCritico(3 * g.b, g.a / (27 * g.b * g.b), 8 * g.a / (27 * R * g.b))
        EcuacionEstado.REDLICH_KWONG -> {
            val tc = (g.a * OMEGA_B_RK / (OMEGA_A_RK * R * g.b)).pow(2.0 / 3)
            val pc = OMEGA_B_RK * R * tc / g.b
            PuntoCritico(g.b / (3 * OMEGA_B_RK), pc, tc)
        }
    }

    /** Los coeficientes de la cúbica en V (de V³ a V⁰) a (P, T). */
    private fun cubica(g: Gas, p: Double, t: Double): DoubleArray = when (g.ecuacion) {
        EcuacionEstado.IDEAL -> doubleArrayOf(0.0, 0.0, p, -R * t)
        EcuacionEstado.VAN_DER_WAALS -> doubleArrayOf(p, -(p * g.b + R * t), g.a, -g.a * g.b)
        EcuacionEstado.REDLICH_KWONG -> doubleArrayOf(p, -R * t, -(p * g.b * g.b + R * t * g.b - g.a / sqrt(t)), -g.a * g.b / sqrt(t))
    }

    private fun raiz(f: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): Double? {
        val fa = f.evaluar(a)
        val fb = f.evaluar(b)
        if (fa == 0.0) return a
        if (fb == 0.0) return b
        if (fa * fb > 0) return null
        return (Toms748.resolver(f, a, b, ParametrosRaiz(0.0, 4e-16, 200), ctx) as? Resultado.Exito)?.valor?.x
    }

    /** Los volúmenes molares (V > b, de menor a mayor) a [p] y [t]: las raíces de la cúbica, cada una encerrada entre los extremos de la cúbica. */
    fun volumenes(g: Gas, p: Double, t: Double, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): List<Double> {
        if (g.ecuacion == EcuacionEstado.IDEAL) return listOf(R * t / p)
        val c = cubica(g, p, t)
        val f = FuncionEscalar { v -> ((c[0] * v + c[1]) * v + c[2]) * v + c[3] }
        // los extremos de la cúbica: raíces de 3c₀V² + 2c₁V + c₂ (forma estable)
        val qa = 3 * c[0]
        val qb = 2 * c[1]
        val qc = c[2]
        val disc = qb * qb - 4 * qa * qc
        val cortes = ArrayList<Double>()
        if (disc > 0) {
            val q = -(qb + Math.copySign(sqrt(disc), qb)) / 2
            cortes.add(q / qa)
            cortes.add(qc / q)
        }
        val b = g.b
        val arriba = b + 2 * R * t / p + 10 * b + 1e-300
        val bordes = (listOf(b * (1 + 1e-14)) + cortes.filter { it > b && it < arriba }.sorted() + arriba).distinct()
        val raices = ArrayList<Double>()
        for (i in 0 until bordes.size - 1) raiz(f, bordes[i], bordes[i + 1], ctx)?.let { r -> if (raices.none { abs(it - r) <= 1e-12 * r }) raices.add(r) }
        return raices.sorted()
    }

    /** La coexistencia a [t] por áreas iguales (null si t ≥ T_c o el gas es ideal). */
    fun maxwell(g: Gas, t: Double, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): SaturacionMaxwell? {
        val c = critico(g) ?: return null
        if (t >= c.t) return null
        // los extremos locales de la isoterma (dP/dV = 0) a los dos lados de V_c
        val d = FuncionEscalar { v -> derivada(g, v, t) }
        val vMin = raiz(d, g.b * (1 + 1e-9), c.v, ctx) ?: return null
        var arriba = c.v * 2
        while (derivada(g, arriba, t) > 0 && arriba < 1e6 * c.v) arriba *= 2
        val vMax = raiz(d, c.v, arriba, ctx) ?: return null
        val pBajo = max(presion(g, vMin, t), 1e-12 * c.p)
        val pAlto = presion(g, vMax, t)
        if (!(pAlto > pBajo)) return null
        fun diferencia(p: Double): Double {
            val v = volumenes(g, p, t, ctx)
            if (v.size < 3) return Double.NaN
            return primitiva(g, v.last(), t) - primitiva(g, v.first(), t) - p * (v.last() - v.first())
        }
        val f = FuncionEscalar { p -> diferencia(p) }
        val ps = raiz(f, pBajo + 1e-12 * (pAlto - pBajo), pAlto - 1e-12 * (pAlto - pBajo), ctx) ?: return null
        val v = volumenes(g, ps, t, ctx)
        if (v.size < 3) return null
        val (vl, vm, vg) = Triple(v[0], v[1], v[2])
        val a1 = ps * (vm - vl) - (primitiva(g, vm, t) - primitiva(g, vl, t))
        val a2 = primitiva(g, vg, t) - primitiva(g, vm, t) - ps * (vg - vm)
        return SaturacionMaxwell(ps, vl, vg, a1, a2)
    }

    /** Las isotermas de [g] en las temperaturas [t] de [vMin] a [vMax] (L/mol) en [puntos] volúmenes repartidos logarítmicamente. */
    fun isotermas(g: Gas, t: DoubleArray, vMin: Double, vMax: Double, puntos: Int = 401, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<IsotermasGas> {
        if (t.isEmpty() || t.size > MAX_TEMPERATURAS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("temperaturas", "entre 1 y $MAX_TEMPERATURAS"))
        if (t.any { !(it > 0 && it.isFinite()) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("temperaturas", "deben ser positivas (K)"))
        if (g.ecuacion != EcuacionEstado.IDEAL && !(g.a > 0 && g.b > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("a, b", "deben ser positivas"))
        if (!(vMin > g.b && vMax > vMin && vMax.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("volúmenes", "b < V mínimo < V máximo (b = ${g.b} L/mol)"))
        if (puntos !in 21..4001) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 21 y 4001"))
        val v = DoubleArray(puntos) { vMin * (vMax / vMin).pow(it.toDouble() / (puntos - 1)) }
        val p = t.map { tk -> DoubleArray(puntos) { presion(g, v[it], tk) } }
        val sat = t.map { ctx.punto(); maxwell(g, it, ctx) }
        val avisos = ArrayList<Aviso>()
        if (p.any { c -> c.any { it < 0 } }) avisos.add(Aviso(CodigoAviso.GENERAL, "la isoterma llega a presiones negativas: es un artefacto de la ecuación por debajo de T_c (la regla de Maxwell lo sustituye por la recta de coexistencia)"))
        val peor = sat.filterNotNull().maxOfOrNull { abs(it.area1 - it.area2) / max(abs(it.area1), Double.MIN_VALUE) }
        return Resultado.exito(
            IsotermasGas(g, t.copyOf(), v, p, sat, critico(g)), CriterioParada.ToleranciaRelativa(4e-16), MetodoId.FIS_TERMO_GAS, avisos = avisos,
            comprobacion = peor?.let { Comprobacion("regla de Maxwell: las dos áreas entre la isoterma y la recta de vapor son iguales", it <= 1e-9, it) },
        )
    }

    private fun sinTildes(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    /** Lee un ciclo: un proceso por línea, «isotermo V = 2», «adiabatico T = 300», «isobaro V = 1», «isocoro P = 2» o «… inicio». */
    fun leerCiclo(texto: String): Resultado<CicloLeido> {
        val pasos = ArrayList<PasoCiclo>()
        for ((k, bruta) in texto.lines().withIndex()) {
            val l = sinTildes(bruta.substringBefore('#')).trim()
            if (l.isEmpty()) continue
            fun falla(m: String) = Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${k + 1}", m))
            val proceso = Proceso.entries.firstOrNull { l.startsWith(it.palabra) } ?: return falla("debe empezar por «isotermo», «adiabatico», «isobaro» o «isocoro»")
            val resto = l.removePrefix(proceso.palabra).trim()
            if (resto == "inicio" || resto == "hasta inicio" || resto == "al inicio") { pasos.add(PasoCiclo(proceso, Hasta.INICIO)); continue }
            val m = Regex("^([vpt])\\s*=\\s*(\\S+)$").matchEntire(resto) ?: return falla("después del proceso, «V = …», «P = …», «T = …» o «inicio»")
            val valor = m.groupValues[2].toDoubleOrNull() ?: return falla("«${m.groupValues[2]}» no es un número")
            if (!(valor > 0 && valor.isFinite())) return falla("el valor debe ser positivo")
            val hasta = when (m.groupValues[1]) { "v" -> Hasta.V; "p" -> Hasta.P; else -> Hasta.T }
            if (proceso == Proceso.ISOTERMO && hasta == Hasta.T) return falla("un isotermo no cambia T: da V o P")
            if (proceso == Proceso.ISOBARO && hasta == Hasta.P) return falla("un isobaro no cambia P: da V o T")
            if (proceso == Proceso.ISOCORO && hasta == Hasta.V) return falla("un isócoro no cambia V: da P o T")
            pasos.add(PasoCiclo(proceso, hasta, valor))
        }
        if (pasos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("procesos", "escribe al menos un proceso"))
        if (pasos.size > MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("procesos", "como mucho $MAX_PASOS"))
        return Resultado.exito(CicloLeido(pasos), CriterioParada.MetodoDirecto, MetodoId.FIS_TERMO_CICLO)
    }

    /** El estado al que lleva [paso] desde [e] (n moles, γ), o un mensaje de por qué no se puede. */
    private fun siguiente(e: EstadoGas, paso: PasoCiclo, inicio: EstadoGas, n: Double, gamma: Double): Pair<EstadoGas?, String?> {
        fun conPV(p: Double, v: Double) = EstadoGas(p, v, p * v / (n * R))
        val pr = paso.proceso
        return when (pr) {
            Proceso.ISOTERMO -> when (paso.hasta) {
                Hasta.V -> conPV(n * R * e.t / paso.valor, paso.valor) to null
                Hasta.P -> conPV(paso.valor, n * R * e.t / paso.valor) to null
                Hasta.INICIO -> if (abs(e.t - inicio.t) <= 1e-9 * inicio.t) conPV(inicio.p, inicio.v) to null else null to "el estado inicial no está en esta isoterma"
                Hasta.ADIABATICA_INICIAL -> {
                    // T·V^(γ−1) del estado inicial
                    val v = inicio.v * (inicio.t / e.t).pow(1 / (gamma - 1))
                    conPV(n * R * e.t / v, v) to null
                }
                Hasta.T -> null to "un isotermo no cambia T"
            }
            Proceso.ADIABATICO -> {
                val v = when (paso.hasta) {
                    Hasta.V -> paso.valor
                    Hasta.P -> e.v * (e.p / paso.valor).pow(1 / gamma)
                    Hasta.T -> e.v * (e.t / paso.valor).pow(1 / (gamma - 1))
                    Hasta.INICIO -> if (abs(e.p * e.v.pow(gamma) - inicio.p * inicio.v.pow(gamma)) <= 1e-9 * inicio.p * inicio.v.pow(gamma)) inicio.v else return null to "el estado inicial no está en esta adiabática"
                    Hasta.ADIABATICA_INICIAL -> return null to "solo un isotermo puede ir hasta la adiabática inicial"
                }
                conPV(e.p * (e.v / v).pow(gamma), v) to null
            }
            Proceso.ISOBARO -> when (paso.hasta) {
                Hasta.V -> conPV(e.p, paso.valor) to null
                Hasta.T -> conPV(e.p, n * R * paso.valor / e.p) to null
                Hasta.INICIO -> if (abs(e.p - inicio.p) <= 1e-9 * inicio.p) conPV(inicio.p, inicio.v) to null else null to "el estado inicial no tiene esta presión"
                else -> null to "un isobaro no cambia P"
            }
            Proceso.ISOCORO -> when (paso.hasta) {
                Hasta.P -> conPV(paso.valor, e.v) to null
                Hasta.T -> conPV(n * R * paso.valor / e.v, e.v) to null
                Hasta.INICIO -> if (abs(e.v - inicio.v) <= 1e-9 * inicio.v) conPV(inicio.p, inicio.v) to null else null to "el estado inicial no tiene este volumen"
                else -> null to "un isócoro no cambia V"
            }
        }
    }

    private fun resolver(pr: Proceso, a: EstadoGas, b: EstadoGas, n: Double, gamma: Double): ProcesoResuelto {
        val du = n * R / (gamma - 1) * (b.t - a.t) * LBAR_J
        val w = when (pr) {
            Proceso.ISOTERMO -> n * R * a.t * ln(b.v / a.v)
            Proceso.ADIABATICO -> (a.p * a.v - b.p * b.v) / (gamma - 1)
            Proceso.ISOBARO -> a.p * (b.v - a.v)
            Proceso.ISOCORO -> 0.0
        } * LBAR_J
        val q = if (pr == Proceso.ADIABATICO) 0.0 else du + w
        val m = 60
        val cv = DoubleArray(m + 1)
        val cp = DoubleArray(m + 1)
        for (i in 0..m) {
            val s = i.toDouble() / m
            when (pr) {
                Proceso.ISOCORO -> { cv[i] = a.v; cp[i] = a.p + (b.p - a.p) * s }
                Proceso.ISOBARO -> { cv[i] = a.v + (b.v - a.v) * s; cp[i] = a.p }
                Proceso.ISOTERMO -> { cv[i] = a.v * (b.v / a.v).pow(s); cp[i] = a.p * a.v / cv[i] }
                Proceso.ADIABATICO -> { cv[i] = a.v * (b.v / a.v).pow(s); cp[i] = a.p * (a.v / cv[i]).pow(gamma) }
            }
        }
        return ProcesoResuelto(pr, a, b, w, q, du, cv, cp)
    }

    /** Recorre el ciclo [definicion] (estado inicial y pasos) de [n] moles de un gas ideal con γ = [gamma]. */
    fun ciclo(definicion: Pair<EstadoInicial, List<PasoCiclo>>, gamma: Double, n: Double): Resultado<CicloTermo> {
        val (ini, pasos) = definicion
        if (!(gamma > 1 && gamma <= 5.0 / 3 + 1e-12)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("γ", "entre 1 (sin llegar) y 5/3"))
        if (!(n > 0 && n.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("n", "los moles deben ser positivos"))
        if (!(ini.p > 0 && ini.v > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("estado inicial", "P y V positivos"))
        if (pasos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("procesos", "hace falta al menos uno"))
        val inicio = EstadoGas(ini.p, ini.v, ini.p * ini.v / (n * R))
        val estados = arrayListOf(inicio)
        val procesos = ArrayList<ProcesoResuelto>()
        for ((k, paso) in pasos.withIndex()) {
            val (sig, motivo) = siguiente(estados.last(), paso, inicio, n, gamma)
            if (sig == null) return Resultado.fallo(ErrorNumerico.ParametroInvalido("proceso ${k + 1}", checkNotNull(motivo)))
            if (!(sig.p > 0 && sig.v > 0 && sig.t > 0) || !sig.p.isFinite() || !sig.v.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("proceso ${k + 1}", "lleva a un estado imposible"))
            procesos.add(resolver(paso.proceso, estados.last(), sig, n, gamma))
            estados.add(sig)
        }
        val fin = estados.last()
        val cerrado = abs(fin.p - inicio.p) <= 1e-9 * inicio.p && abs(fin.v - inicio.v) <= 1e-9 * inicio.v
        val w = procesos.sumOf { it.trabajo }
        val qin = procesos.sumOf { max(it.calor, 0.0) }
        val rendimiento = if (cerrado && qin > 0 && w > 0) w / qin else null
        val avisos = ArrayList<Aviso>()
        if (!cerrado) avisos.add(Aviso(CodigoAviso.GENERAL, "los procesos no vuelven al estado inicial: no es un ciclo (no hay rendimiento)"))
        if (cerrado && w <= 0) avisos.add(Aviso(CodigoAviso.GENERAL, "el trabajo neto no es positivo: el ciclo funciona como refrigerador o bomba de calor"))
        val qNeto = procesos.sumOf { it.calor }
        val escala = procesos.sumOf { abs(it.calor) + abs(it.trabajo) }.let { if (it > 0) it else 1.0 }
        return Resultado.exito(
            CicloTermo(estados, procesos, w, qin, rendimiento, cerrado), CriterioParada.MetodoDirecto, MetodoId.FIS_TERMO_CICLO, avisos = avisos,
            comprobacion = if (cerrado) Comprobacion("primer principio en el ciclo cerrado: calor neto = trabajo neto (ΔU = 0)", abs(qNeto - w) <= 1e-9 * escala, abs(qNeto - w) / escala) else null,
        )
    }
}
