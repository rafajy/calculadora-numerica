package es.rafael.calcnumerica.core.physics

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
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

enum class RegimenFlujo { LAMINAR, TRANSICION, TURBULENTO }

/** Una tubería resuelta: Reynolds, el factor de fricción (Colebrook o laminar) y el de Haaland, la pérdida de carga y la caída de presión. */
class FriccionTuberia internal constructor(
    val reynolds: Double,
    val regimen: RegimenFlujo,
    val friccion: Double,
    val haaland: Double?,
    val velocidad: Double,
    val perdidaCarga: Double,
    val caidaPresion: Double,
    val rugosidadRelativa: Double,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("f", Valor.Escalar(friccion)))
        add(Salida("Re", Valor.Escalar(reynolds)))
        add(Salida("pérdida de carga (m)", Valor.Escalar(perdidaCarga)))
        add(Salida("caída de presión (Pa)", Valor.Escalar(caidaPresion)))
        add(Salida("velocidad (m/s)", Valor.Escalar(velocidad)))
        haaland?.let { add(Salida("f (Haaland)", Valor.Escalar(it))) }
    }
}

/** Un nudo de la red: con altura piezométrica fija (un depósito) o con un caudal de salida (demanda, m³/s). */
data class NudoRed(val nombre: String, val alturaFija: Double?, val demanda: Double)

/** Un tramo entre dos nudos (índices) con su longitud, diámetro y rugosidad absoluta. */
data class TramoRed(val desde: Int, val hasta: Int, val longitud: Double, val diametro: Double, val rugosidad: Double)

/** La red resuelta: las alturas de los nudos, el caudal (positivo de «desde» a «hasta»), la velocidad y la pérdida de cada tramo, y las comprobaciones. */
class RedTuberias internal constructor(
    val nudos: List<NudoRed>,
    val tramos: List<TramoRed>,
    val alturas: DoubleArray,
    val caudales: DoubleArray,
    val velocidades: DoubleArray,
    val perdidas: DoubleArray,
    /** Máx |Σ Q| − demanda en los nudos de demanda. */
    val continuidad: Double,
    /** Máx |Σ ±h_f| por cada malla independiente (con la h_f de Darcy–Weisbach y Colebrook recalculada desde el caudal). */
    val mallas: Double,
    val numeroMallas: Int,
    val iteracionesNewton: Int,
    val iteracionesCross: Int,
    /** Máx |H_Newton − H_Cross|. */
    val discrepanciaCross: Double,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("alturas de los nudos (m)", Valor.Vector(alturas)), Salida("caudales (m³/s)", Valor.Vector(caudales)),
        Salida("tramos", Valor.Tabla(listOf("Q", "V", "h_f"), tramos.indices.map { doubleArrayOf(caudales[it], velocidades[it], perdidas[it]) })),
    )
}

/**
 * **Fluidos en tuberías** (fase 26N, PF07; White, *Fluid Mechanics*, 7.ª ed., cap. 6; Moody, *Trans. ASME* 66, 1944):
 * - **Reynolds** Re = V·D/ν; **laminar** (Re < 2300) f = 64/Re; **turbulento**, Colebrook–White 1/√f = −2·log₁₀(ε/(3,7D) + 2,51/(Re·√f)),
 *   resuelta por TOMS 748 (3A) en x = 1/√f con un encierro analítico (la función es monótona en x); **Haaland** (1983)
 *   1/√f = −1,8·log₁₀((ε/D/3,7)^1,11 + 6,9/Re) como aproximación explícita. Pérdida de Darcy–Weisbach h_f = f·(L/D)·V²/(2g).
 * - **Redes**: dada la pérdida unitaria J = h/L de un tramo, Colebrook da la velocidad en forma CERRADA,
 *   V = −2√(2gDJ)·log₁₀(ε/(3,7D) + 2,51ν/(D√(2gDJ))) (o Hagen–Poiseuille si sale laminar), así que el caudal de cada tramo es una función
 *   explícita y monótona de la diferencia de alturas. La continuidad en los nudos de demanda es un sistema en las alturas, resuelto por **Newton**
 *   (jacobiano por diferencias, con amortiguación) y, como comparación, por el **método de Cross de equilibrio de alturas** (cada nudo corrige
 *   su altura con su propio desequilibrio; Cross, *Univ. Illinois Bull.* 286, 1936).
 * - Comprobaciones: continuidad en cada nudo a 1e-10 del caudal y suma de pérdidas nula en cada malla independiente (las del árbol generador),
 *   recalculando h_f desde Q por Darcy–Weisbach y Colebrook.
 */
object Tuberias {
    const val G = 9.80665
    const val RE_LAMINAR = 2300.0
    const val RE_TURBULENTO = 4000.0
    const val MAX_NUDOS = 60
    const val MAX_TRAMOS = 120

    /** El factor de Colebrook por TOMS 748 en x = 1/√f ∈ [x_lo, x_hi]; null si no converge. */
    fun colebrook(re: Double, rugRel: Double, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Double? {
        val a = rugRel / 3.7
        val b = 2.51 / re
        // g(x) = x + 2·log₁₀(a + b·x): creciente; g(lo) < 0 < g(hi) con lo = 0,1 y hi = 30 para Re ≥ 2000 y ε/D ≤ 0,1
        val g = FuncionEscalar { x -> x + 2 * log10(a + b * x) }
        val r = Toms748.resolver(g, 0.1, 30.0, ParametrosRaiz(tolAbs = 1e-15, tolRel = 1e-15, maxIter = 200), ctx)
        val x = (r as? Resultado.Exito)?.valor?.x ?: return null
        return 1 / (x * x)
    }

    fun haaland(re: Double, rugRel: Double): Double {
        val x = -1.8 * log10((rugRel / 3.7).pow(1.11) + 6.9 / re)
        return 1 / (x * x)
    }

    /** f para Re y ε/D: laminar por debajo de 2300 y Colebrook por encima (en la transición se avisa). */
    fun friccionDe(re: Double, rugRel: Double, ctx: ContextoCalculo): Double? = if (re < RE_LAMINAR) 64 / re else colebrook(re, rugRel, ctx)

    fun tuberia(
        diametro: Double, rugosidad: Double, caudal: Double, viscosidad: Double, longitud: Double, densidad: Double, g: Double = G,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<FriccionTuberia> {
        for ((n, v) in listOf("D" to diametro, "Q" to caudal, "ν" to viscosidad, "L" to longitud, "ρ" to densidad, "g" to g)) {
            if (!(v > 0) || !v.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido(n, "debe ser positivo"))
        }
        if (!(rugosidad >= 0) || rugosidad > 0.1 * diametro) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ε", "la rugosidad debe estar entre 0 y D/10"))
        val v = caudal / (PI * diametro * diametro / 4)
        val re = v * diametro / viscosidad
        if (re > 1e9) return Resultado.fallo(ErrorNumerico.ParametroInvalido("Q", "Re = ${"%.3g".format(java.util.Locale.ROOT, re)} fuera del diagrama de Moody (≤ 1e9)"))
        val rugRel = rugosidad / diametro
        val regimen = when {
            re < RE_LAMINAR -> RegimenFlujo.LAMINAR
            re < RE_TURBULENTO -> RegimenFlujo.TRANSICION
            else -> RegimenFlujo.TURBULENTO
        }
        val f = friccionDe(re, rugRel, ctx) ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 200, "Colebrook no convergió"))
        val hf = f * longitud / diametro * v * v / (2 * g)
        val avisos = ArrayList<Aviso>()
        if (regimen == RegimenFlujo.TRANSICION) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Re = ${"%.0f".format(java.util.Locale.ROOT, re)} está en la zona de transición (2300–4000): el flujo puede ser laminar o turbulento; se da el de Colebrook."))
        val hl = if (regimen == RegimenFlujo.LAMINAR) null else haaland(re, rugRel)
        // comprobación: residuo de Colebrook en f (o laminar exacto)
        val comp = if (regimen == RegimenFlujo.LAMINAR) {
            Comprobacion("laminar: f = 64/Re (Hagen–Poiseuille)", true, 0.0)
        } else {
            val x = 1 / sqrt(f)
            val res = abs(x + 2 * log10(rugRel / 3.7 + 2.51 / re * x)) / x
            Comprobacion("f cumple la ecuación de Colebrook a 1e-13", res <= 1e-13, res)
        }
        return Resultado.exito(
            FriccionTuberia(re, regimen, f, hl, v, hf, densidad * g * hf, rugRel), CriterioParada.MetodoDirecto, MetodoId.FIS_TUBERIA,
            avisos = avisos, comprobacion = comp,
        )
    }

    /** La velocidad (con signo) de un tramo para la diferencia de alturas [dh] (positiva: de «desde» a «hasta»), en forma cerrada. */
    internal fun velocidadDe(dh: Double, t: TramoRed, nu: Double, g: Double): Double {
        if (dh == 0.0) return 0.0
        val j = abs(dh) / t.longitud
        val raiz = sqrt(2 * g * t.diametro * j)
        var v = -2 * raiz * log10(t.rugosidad / (3.7 * t.diametro) + 2.51 * nu / (t.diametro * raiz))
        if (!(v > 0) || v * t.diametro / nu < RE_LAMINAR) {
            // Hagen–Poiseuille: h = 32νLV/(gD²)
            v = g * t.diametro * t.diametro * j / (32 * nu)
            if (v * t.diametro / nu > RE_LAMINAR) {
                // en la frontera el laminar no se cumple; el turbulento tampoco: se toma el continuo entre los dos (el mínimo de los dos regímenes)
                v = RE_LAMINAR * nu / t.diametro
            }
        }
        return if (dh > 0) v else -v
    }

    private fun area(t: TramoRed) = PI * t.diametro * t.diametro / 4

    /**
     * La red de [nudos] y [tramos] con agua (o el fluido de viscosidad cinemática [nu]); al menos un nudo con altura fija. Las alturas iniciales
     * de los nudos de demanda son la media de las fijas.
     */
    fun red(nudos: List<NudoRed>, tramos: List<TramoRed>, nu: Double, g: Double = G, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<RedTuberias> {
        val n = nudos.size
        if (n < 2 || n > MAX_NUDOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nudos", "entre 2 y $MAX_NUDOS"))
        if (tramos.isEmpty() || tramos.size > MAX_TRAMOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tramos", "entre 1 y $MAX_TRAMOS"))
        if (nudos.none { it.alturaFija != null }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nudos", "hace falta al menos un nudo con altura fija (un depósito)"))
        if (nudos.any { (it.alturaFija?.isFinite() == false) || !it.demanda.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nudos", "números finitos"))
        if (!(nu > 0) || !(g > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ν", "viscosidad y gravedad positivas"))
        for ((k, t) in tramos.withIndex()) {
            if (t.desde !in 0 until n || t.hasta !in 0 until n || t.desde == t.hasta) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tramos", "el tramo ${k + 1} debe unir dos nudos distintos"))
            if (!(t.longitud > 0) || !(t.diametro > 0) || !(t.rugosidad >= 0) || t.rugosidad > 0.1 * t.diametro) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tramos", "el tramo ${k + 1}: L y D positivos y 0 ≤ ε ≤ D/10"))
        }
        // conexión: todos los nudos alcanzables desde algún depósito
        val vecinos = List(n) { ArrayList<Pair<Int, Int>>() }
        for ((k, t) in tramos.withIndex()) { vecinos[t.desde].add(t.hasta to k); vecinos[t.hasta].add(t.desde to k) }
        val visto = BooleanArray(n)
        val padreTramo = IntArray(n) { -1 }
        val cola = ArrayDeque<Int>()
        for (i in 0 until n) if (nudos[i].alturaFija != null) { visto[i] = true; cola.add(i) }
        val enArbol = BooleanArray(tramos.size)
        while (cola.isNotEmpty()) {
            val u = cola.removeFirst()
            for ((w, k) in vecinos[u]) if (!visto[w]) { visto[w] = true; padreTramo[w] = k; enArbol[k] = true; cola.add(w) }
        }
        visto.indexOfFirst { !it }.takeIf { it >= 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("tramos", "el nudo «${nudos[it].nombre}» no está conectado con ningún depósito")) }
        val libres = (0 until n).filter { nudos[it].alturaFija == null }
        val fijas = nudos.mapNotNull { it.alturaFija }
        val h0 = fijas.average()
        val escalaQ = max(nudos.sumOf { abs(it.demanda) }, 1e-12)
        fun caudales(h: DoubleArray) = DoubleArray(tramos.size) { k -> val t = tramos[k]; velocidadDe(h[t.desde] - h[t.hasta], t, nu, g) * area(t) }
        fun desequilibrio(h: DoubleArray): DoubleArray {
            val q = caudales(h)
            val d = DoubleArray(n) { -nudos[it].demanda }
            for ((k, t) in tramos.withIndex()) { d[t.hasta] += q[k]; d[t.desde] -= q[k] }
            return d
        }
        fun inicial() = DoubleArray(n) { nudos[it].alturaFija ?: h0 }
        // ---- Newton en las alturas libres
        val h = inicial()
        val m = libres.size
        var itNewton = 0
        val tol = 1e-12 * escalaQ
        if (m > 0) {
            var d = desequilibrio(h)
            var norma = libres.maxOf { abs(d[it]) }
            while (norma > tol && itNewton < 200) {
                ctx.punto()
                itNewton++
                val jac = Array(m) { DoubleArray(m) }
                for ((c, i) in libres.withIndex()) {
                    val paso = 1e-6 * max(1.0, abs(h[i]))
                    val hp = h.copyOf().also { it[i] += paso }
                    val hm = h.copyOf().also { it[i] -= paso }
                    val dp = desequilibrio(hp)
                    val dm = desequilibrio(hm)
                    for ((r, ii) in libres.withIndex()) jac[r][c] = (dp[ii] - dm[ii]) / (2 * paso)
                }
                val delta = resolverDenso(jac, DoubleArray(m) { -d[libres[it]] }) ?: return Resultado.fallo(ErrorNumerico.JacobianoSingular("el jacobiano de la red es singular (¿un nudo sin caudal posible?)"))
                var lambda = 1.0
                var aceptado = false
                while (lambda >= 1e-6) {
                    val prueba = h.copyOf()
                    for ((c, i) in libres.withIndex()) prueba[i] += lambda * delta[c]
                    val dn = desequilibrio(prueba)
                    val nn = libres.maxOf { abs(dn[it]) }
                    if (nn < norma) { prueba.copyInto(h); d = dn; norma = nn; aceptado = true; break }
                    lambda /= 2
                }
                if (!aceptado) break
            }
            if (norma > 1e-9 * escalaQ) return Resultado.fallo(ErrorNumerico.NoConverge(itNewton, 200, "Newton no equilibró la red (desequilibrio ${"%.2e".format(java.util.Locale.ROOT, norma)} m³/s)"))
        }
        // ---- método de Cross de equilibrio de alturas
        val hc = inicial()
        var itCross = 0
        if (m > 0) {
            var norma = Double.MAX_VALUE
            while (norma > tol && itCross < 20_000) {
                if (itCross % 64 == 0) ctx.punto()
                itCross++
                for (i in libres) {
                    val di = desequilibrio(hc)[i]
                    val paso = 1e-6 * max(1.0, abs(hc[i]))
                    val hp = hc.copyOf().also { it[i] += paso }
                    val hm = hc.copyOf().also { it[i] -= paso }
                    val der = (desequilibrio(hp)[i] - desequilibrio(hm)[i]) / (2 * paso)
                    if (der != 0.0) hc[i] -= di / der
                }
                val dd = desequilibrio(hc)
                norma = libres.maxOf { abs(dd[it]) }
            }
        }
        val q = caudales(h)
        val vel = DoubleArray(tramos.size) { q[it] / area(tramos[it]) }
        // pérdidas recalculadas por Darcy–Weisbach desde Q
        val perd = DoubleArray(tramos.size) { k ->
            val t = tramos[k]
            val v = abs(vel[k])
            if (v == 0.0) 0.0 else {
                val re = v * t.diametro / nu
                val f = friccionDe(re, t.rugosidad / t.diametro, ctx) ?: Double.NaN
                val hf = f * t.longitud / t.diametro * v * v / (2 * g)
                if (vel[k] >= 0) hf else -hf
            }
        }
        val dfin = desequilibrio(h)
        val continuidad = if (m == 0) 0.0 else libres.maxOf { abs(dfin[it]) }
        // mallas: cada tramo fuera del árbol cierra una malla (camino en el árbol entre sus extremos); con depósitos, el «nudo raíz» es la tierra
        var peorMalla = 0.0
        var nMallas = 0
        fun caminoARaiz(u: Int): List<Pair<Int, Int>> {
            val c = ArrayList<Pair<Int, Int>>()
            var x = u
            while (padreTramo[x] >= 0) {
                val k = padreTramo[x]
                val t = tramos[k]
                val siguiente = if (t.desde == x) t.hasta else t.desde
                c.add(k to (if (t.desde == x) 1 else -1)) // +1: se recorre de «desde» a «hasta»
                x = siguiente
            }
            return c
        }
        for ((k, t) in tramos.withIndex()) {
            if (enArbol[k]) continue
            // malla: t (desde → hasta) + camino de hasta a la raíz − camino de desde a la raíz; si las raíces son depósitos distintos, se suma la
            // diferencia de sus alturas (malla a través de la tierra)
            var suma = perd[k]
            val a = caminoARaiz(t.hasta)
            val b = caminoARaiz(t.desde)
            for ((kk, s) in a) suma += s * perd[kk]
            for ((kk, s) in b) suma -= s * perd[kk]
            fun raiz(u: Int): Int { var x = u; while (padreTramo[x] >= 0) { val tt = tramos[padreTramo[x]]; x = if (tt.desde == x) tt.hasta else tt.desde }; return x }
            suma += (nudos[raiz(t.hasta)].alturaFija ?: 0.0) - (nudos[raiz(t.desde)].alturaFija ?: 0.0)
            peorMalla = max(peorMalla, abs(suma))
            nMallas++
        }
        val escalaH = max(perd.maxOfOrNull { abs(it) } ?: 0.0, 1e-12)
        val disc = if (m == 0) 0.0 else libres.maxOf { abs(h[it] - hc[it]) }
        val avisos = ArrayList<Aviso>()
        val transicion = tramos.indices.filter { val re = abs(vel[it]) * tramos[it].diametro / nu; re in RE_LAMINAR..RE_TURBULENTO }
        if (transicion.isNotEmpty()) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Los tramos ${transicion.joinToString { "${it + 1}" }} están en la zona de transición (2300 < Re < 4000): sus pérdidas son inciertas."))
        if (disc > 1e-6 * max(1.0, fijas.maxOf { abs(it) })) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Newton y el método de Cross difieren en ${"%.2e".format(java.util.Locale.ROOT, disc)} m."))
        val ok = continuidad <= 1e-10 * escalaQ && peorMalla <= 1e-8 * escalaH
        return Resultado.exito(
            RedTuberias(nudos, tramos, h, q, vel, perd, continuidad, peorMalla, nMallas, itNewton, itCross, disc),
            CriterioParada.ToleranciaAbsoluta(tol), MetodoId.FIS_RED_TUBERIAS,
            iteraciones = itNewton,
            residuo = Residuo(continuidad, escalaQ, "máx |ΣQ − demanda| en los nudos (m³/s)"),
            avisos = avisos,
            comprobacion = Comprobacion("continuidad en cada nudo a 1e-10 del caudal y suma de pérdidas (Darcy–Weisbach desde Q) nula en cada malla", ok, max(continuidad / escalaQ, peorMalla / escalaH)),
        )
    }

    /** Eliminación gaussiana con pivoteo parcial; null si es singular. */
    private fun resolverDenso(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { i -> a[i].copyOf(n + 1).also { it[n] = b[i] } }
        for (k in 0 until n) {
            var p = k
            for (i in k + 1 until n) if (abs(m[i][k]) > abs(m[p][k])) p = i
            if (m[p][k] == 0.0) return null
            val t = m[p]; m[p] = m[k]; m[k] = t
            for (i in k + 1 until n) {
                val f = m[i][k] / m[k][k]
                for (j in k..n) m[i][j] -= f * m[k][j]
            }
        }
        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var s = m[i][n]
            for (j in i + 1 until n) s -= m[i][j] * x[j]
            x[i] = s / m[i][i]
        }
        return x
    }
}
