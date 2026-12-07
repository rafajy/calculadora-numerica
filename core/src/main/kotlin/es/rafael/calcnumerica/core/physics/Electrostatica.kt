package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.plot.Contorno
import es.rafael.calcnumerica.core.plot.CurvaDeNivel
import es.rafael.calcnumerica.core.plot.Malla
import es.rafael.calcnumerica.core.plot.MarchingSquares
import es.rafael.calcnumerica.core.plot.Vista
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Una fuente en el plano: una carga puntual q (en el plano z = 0), un hilo con carga λ por unidad de longitud o un hilo con corriente I (los hilos, perpendiculares al plano). */
data class Fuente(val x: Double, val y: Double, val valor: Double)

/** Un conductor: un rectángulo [x1, x2] × [y1, y2] o un disco de centro (x1, y1) y radio x2, al potencial [potencial]. */
data class Conductor(val disco: Boolean, val x1: Double, val y1: Double, val x2: Double, val y2: Double, val potencial: Double) {
    /** ¿(x, y) está en el conductor? [tol] admite los nodos a esa distancia del borde (una placa de grosor nulo sobre una fila de la malla). */
    fun contiene(x: Double, y: Double, tol: Double = 0.0): Boolean =
        if (disco) hypot(x - x1, y - y1) <= x2 + tol else x >= min(x1, x2) - tol && x <= max(x1, x2) + tol && y >= min(y1, y2) - tol && y <= max(y1, y2) + tol
}

/**
 * Un campo en el plano resuelto: el potencial (o el potencial vector A_z) en una malla de la [vista], sus curvas de nivel, las líneas de campo, el
 * valor del campo (y del potencial) en un punto, y el flujo (eléctrico) o la circulación (magnético) por una circunferencia frente al valor de la
 * ley de Gauss o de Ampère. En el caso de los conductores, además la carga por unidad de longitud de cada uno y la capacidad del primero.
 */
class CampoPlano internal constructor(
    val magnetico: Boolean,
    val vista: Vista,
    val malla: Malla,
    val niveles: List<CurvaDeNivel>,
    val lineas: List<Pair<DoubleArray, DoubleArray>>,
    val fuentes: List<Pair<Fuente, Boolean>>,
    val conductores: List<Conductor>,
    val punto: DoubleArray?,
    /** (Ex, Ey) o (Bx, By) en [punto]. */
    val campo: DoubleArray?,
    val potencial: Double?,
    /** ∮ E·n dl (o ∮ B·dl) por la circunferencia pedida, y lo que da la ley de Gauss (Σλ/ε₀) o de Ampère (μ₀ΣI). */
    val flujo: Double?,
    val flujoLey: Double?,
    val cargas: DoubleArray?,
    val capacidad: Double?,
    val capacidadEnergia: Double?,
) : ConSalidas {
    val modulo: Double? get() = campo?.let { hypot(it[0], it[1]) }

    override fun salidas(): List<Salida> = buildList {
        campo?.let { add(Salida(if (magnetico) "B en el punto" else "E en el punto", Valor.Vector(it))) }
        potencial?.let { add(Salida(if (magnetico) "A_z en el punto" else "V en el punto", Valor.Escalar(it))) }
        flujo?.let { add(Salida(if (magnetico) "circulación ∮B·dl" else "flujo ∮E·n dl", Valor.Escalar(it))) }
        cargas?.let { add(Salida("carga por unidad de longitud de cada conductor", Valor.Vector(it))) }
        capacidad?.let { add(Salida("capacidad por unidad de longitud", Valor.Escalar(it))) }
        // la malla solo se ofrece si ningún nodo cae sobre una fuente (allí el potencial no está definido)
        if (malla.valores.all { it.isFinite() }) add(Salida(if (magnetico) "A_z en la malla" else "V en la malla", Valor.Matriz(malla.celdasY + 1, malla.celdasX + 1, DoubleArray(malla.valores.size) { malla.valores[it] })))
    }
}

/**
 * **Electrostática y magnetostática en el plano** (fase 26E, PF02; Purcell y Morin, *Electricity and Magnetism*, 3.ª ed., cap. 1–2 y 6; Jackson,
 * *Classical Electrodynamics*, cap. 1 y 5):
 * - **Superposición**: una carga puntual q (en el plano z = 0) da E = kq·r̂/r² y V = kq/r; un hilo con carga λ perpendicular al plano, E = λ/(2πε₀r)·r̂
 *   y V = −λ/(2πε₀)·ln r; un hilo con corriente I (Biot–Savart), B = μ₀I/(2πr)·φ̂ y el potencial vector A_z = −μ₀I/(2π)·ln r, cuyas curvas de nivel
 *   SON las líneas de B (en 2D, B = ∇ × (A_z ẑ)).
 * - **Líneas de E**: dr/ds = E/|E| desde un círculo pequeño alrededor de cada fuente positiva (RK4 con paso s fijo), hasta llegar junto a una negativa
 *   o salir de la vista. **Equipotenciales**: marching squares (5A) sobre V en la malla.
 * - **Gauss y Ampère** como comprobación: ∮E·n dl por una circunferencia (Gauss-Kronrod 15/7, 4B) frente a Σλ/ε₀ de los hilos de dentro; ∮B·dl
 *   frente a μ₀ΣI.
 * - **Conductores**: Laplace ΔV = 0 en un rectángulo con el borde a 0 y los conductores (rectángulos o discos) como nodos de Dirichlet, por
 *   SOR rojo-negro con el ω óptimo de la malla; la carga por unidad de longitud de cada conductor es el flujo discreto que sale de sus nodos,
 *   Q = ε₀·Σ(V_k − V_m) (la ley de Gauss discreta, exacta para la fórmula de 5 puntos), y la capacidad del primero, Q₁/V₁ (los demás a 0), se
 *   contrasta con la energía W = (ε₀/2)·Σ(ΔV)² = ½·C·V₁².
 */
object Electrostatica {
    const val EPSILON0 = 8.8541878128e-12
    const val MU0 = 1.25663706212e-6
    const val K = 1 / (4 * PI * EPSILON0)
    const val MAX_FUENTES = 50
    const val MAX_CONDUCTORES = 10
    const val MAX_NODOS = 250_000

    /** E (o B) y V (o A_z) en (x, y): [puntuales] q, [hilos] λ (o corrientes I si [magnetico]); null si (x, y) cae sobre una fuente. */
    fun evaluar(puntuales: List<Fuente>, hilos: List<Fuente>, magnetico: Boolean, x: Double, y: Double): DoubleArray? {
        var ex = 0.0
        var ey = 0.0
        var v = 0.0
        for (f in puntuales) {
            val dx = x - f.x
            val dy = y - f.y
            val r2 = dx * dx + dy * dy
            if (r2 == 0.0) return null
            val r = sqrt(r2)
            val c = K * f.valor / (r2 * r)
            ex += c * dx
            ey += c * dy
            v += K * f.valor / r
        }
        for (f in hilos) {
            val dx = x - f.x
            val dy = y - f.y
            val r2 = dx * dx + dy * dy
            if (r2 == 0.0) return null
            if (magnetico) {
                val c = MU0 * f.valor / (2 * PI * r2)
                ex += -c * dy
                ey += c * dx
                v += -MU0 * f.valor / (2 * PI) * 0.5 * ln(r2)
            } else {
                val c = f.valor / (2 * PI * EPSILON0 * r2)
                ex += c * dx
                ey += c * dy
                v += -f.valor / (2 * PI * EPSILON0) * 0.5 * ln(r2)
            }
        }
        return doubleArrayOf(ex, ey, v)
    }

    private fun validar(puntuales: List<Fuente>, hilos: List<Fuente>, vista: Vista): ErrorNumerico? {
        if (puntuales.size + hilos.size == 0) return ErrorNumerico.ParametroInvalido("fuentes", "escriba al menos una carga, un hilo o una corriente")
        if (puntuales.size + hilos.size > MAX_FUENTES) return ErrorNumerico.ParametroInvalido("fuentes", "como mucho $MAX_FUENTES")
        if ((puntuales + hilos).any { !it.x.isFinite() || !it.y.isFinite() || !it.valor.isFinite() }) return ErrorNumerico.ParametroInvalido("fuentes", "posiciones y valores deben ser números finitos")
        if ((puntuales + hilos).all { it.valor == 0.0 }) return ErrorNumerico.ParametroInvalido("fuentes", "todas valen 0: no hay campo")
        val todas = puntuales + hilos
        for (i in todas.indices) for (j in i + 1 until todas.size) if (todas[i].x == todas[j].x && todas[i].y == todas[j].y) return ErrorNumerico.ParametroInvalido("fuentes", "dos fuentes en el mismo punto (${todas[i].x}, ${todas[i].y})")
        return validarVista(vista)
    }

    private fun validarVista(v: Vista): ErrorNumerico? =
        if (!(v.xMax > v.xMin) || !(v.yMax > v.yMin) || listOf(v.xMin, v.xMax, v.yMin, v.yMax).any { !it.isFinite() }) ErrorNumerico.ParametroInvalido("vista", "x mín < x máx e y mín < y máx") else null

    /**
     * El campo de [puntuales] cargas puntuales e [hilos] (con carga, o con corriente si [magnetico]) en la [vista], con [celdas] celdas por eje,
     * [porFuente] líneas de campo por fuente, el valor en [punto] y el flujo o la circulación por la circunferencia [circulo] = (cx, cy, r).
     */
    fun campo(
        puntuales: List<Fuente>, hilos: List<Fuente>, magnetico: Boolean, vista: Vista, celdas: Int = 160, porFuente: Int = 12,
        punto: DoubleArray? = null, circulo: DoubleArray? = null, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<CampoPlano> {
        if (magnetico && puntuales.isNotEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("fuentes", "en magnetostática solo hay hilos con corriente"))
        validar(puntuales, hilos, vista)?.let { return Resultado.fallo(it) }
        if (celdas !in 20..400) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "entre 20 y 400 celdas por eje"))
        if (porFuente !in 0..64) return Resultado.fallo(ErrorNumerico.ParametroInvalido("líneas", "entre 0 y 64 por fuente"))
        if (circulo != null && (circulo.size != 3 || !(circulo[2] > 0))) return Resultado.fallo(ErrorNumerico.ParametroInvalido("circunferencia", "centro x, centro y y un radio positivo"))
        val malla = Malla.evaluar({ x, y -> evaluar(puntuales, hilos, magnetico, x, y)?.get(2) ?: Double.NaN }, vista, celdas, celdas, ctx)
        val niveles = nivelesRobustos(malla, 14).map { CurvaDeNivel(it, MarchingSquares.curvaNivel(malla, it, null, ctx)) }
        val lineas = if (magnetico) emptyList() else lineasE(puntuales, hilos, vista, porFuente, ctx)
        val avisos = ArrayList<Aviso>()
        var comp: Comprobacion? = null
        val enPunto = punto?.let { evaluar(puntuales, hilos, magnetico, it[0], it[1]) }
        if (punto != null && enPunto == null) avisos.add(Aviso(CodigoAviso.GENERAL, "El punto coincide con una fuente: allí el campo no está definido."))
        var flujo: Double? = null
        var ley: Double? = null
        if (circulo != null) {
            val (cx, cy, r) = Triple(circulo[0], circulo[1], circulo[2])
            if ((puntuales + hilos).any { abs(hypot(it.x - cx, it.y - cy) - r) <= 1e-9 * max(r, 1.0) }) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "Hay una fuente sobre la circunferencia: el flujo no está definido."))
            } else {
                flujo = circulacion(puntuales, hilos, magnetico, cx, cy, r, ctx)
                val dentro = hilos.filter { hypot(it.x - cx, it.y - cy) < r }.sumOf { it.valor }
                ley = if (magnetico) MU0 * dentro else dentro / EPSILON0
                if (!magnetico && puntuales.isNotEmpty()) {
                    avisos.add(Aviso(CodigoAviso.GENERAL, "Las cargas puntuales no cumplen la ley de Gauss en el plano (su campo es tridimensional): el flujo por la circunferencia solo cuenta los hilos."))
                } else if (flujo != null) {
                    val escala = max(abs(ley), (if (magnetico) MU0 else 1 / EPSILON0) * hilos.sumOf { abs(it.valor) })
                    val d = abs(flujo - ley) / escala
                    comp = Comprobacion(if (magnetico) "ley de Ampère: ∮B·dl = μ₀·ΣI de dentro (a 1e-9)" else "ley de Gauss: ∮E·n dl = Σλ/ε₀ de dentro (a 1e-9)", d <= 1e-9, d)
                }
            }
        }
        return Resultado.exito(
            CampoPlano(magnetico, vista, malla, niveles, lineas, puntuales.map { it to false } + hilos.map { it to true }, emptyList(), punto, enPunto?.copyOf(2), enPunto?.get(2), flujo, ley, null, null, null),
            CriterioParada.MetodoDirecto, if (magnetico) MetodoId.FIS_MAGNETOSTATICA else MetodoId.FIS_ELECTROSTATICA,
            avisos = avisos, comprobacion = comp,
        )
    }

    /** ∮ E·n dl (o ∮ B·t dl) por la circunferencia de centro (cx, cy) y radio r, con Gauss-Kronrod adaptativo en el ángulo. */
    internal fun circulacion(puntuales: List<Fuente>, hilos: List<Fuente>, magnetico: Boolean, cx: Double, cy: Double, r: Double, ctx: ContextoCalculo): Double? {
        val f = es.rafael.calcnumerica.core.roots.FuncionEscalar { t ->
            val x = cx + r * cos(t)
            val y = cy + r * sin(t)
            val e = evaluar(puntuales, hilos, magnetico, x, y) ?: return@FuncionEscalar Double.NaN
            if (magnetico) (-e[0] * sin(t) + e[1] * cos(t)) * r else (e[0] * cos(t) + e[1] * sin(t)) * r
        }
        // en 16 tramos (una fuente cerca de la circunferencia hace al integrando muy picudo)
        var total = 0.0
        for (k in 0 until 16) {
            val a = 2 * PI * k / 16
            val b = 2 * PI * (k + 1) / 16
            val res = GaussKronrodGlobal.integrar(f, a, b, ParametrosIntegral(tolAbs = 0.0, tolRel = 1e-13), ctx) as? Resultado.Exito ?: return null
            total += res.valor.valor
        }
        return total
    }

    /** Niveles de contorno «robustos»: equiespaciados entre los percentiles 5 y 95 de los valores finitos (los polos no aplastan los demás). */
    private fun nivelesRobustos(m: Malla, cuantos: Int): List<Double> {
        val v = m.valores.filter { it.isFinite() }.sorted()
        if (v.size < 4) return emptyList()
        val lo = v[(v.size * 0.05).toInt()]
        val hi = v[(v.size * 0.95).toInt().coerceAtMost(v.size - 1)]
        if (!(hi > lo)) return emptyList()
        return List(cuantos) { lo + (hi - lo) * (it + 0.5) / cuantos }
    }

    /** Las líneas de E desde las fuentes positivas (o desde las negativas, hacia atrás, si no hay positivas). */
    private fun lineasE(puntuales: List<Fuente>, hilos: List<Fuente>, vista: Vista, porFuente: Int, ctx: ContextoCalculo): List<Pair<DoubleArray, DoubleArray>> {
        val todas = puntuales + hilos
        val positivas = todas.filter { it.valor > 0 }
        val (origenes, signo) = if (positivas.isNotEmpty()) positivas to 1.0 else todas.filter { it.valor < 0 } to -1.0
        val tam = max(vista.xMax - vista.xMin, vista.yMax - vista.yMin)
        val r0 = 0.015 * tam
        val ds = tam / 300
        val margen = 0.1 * tam
        val sumideros = todas.filter { it.valor * signo < 0 }
        val res = ArrayList<Pair<DoubleArray, DoubleArray>>()
        fun dir(x: Double, y: Double): DoubleArray? {
            val e = evaluar(puntuales, hilos, false, x, y) ?: return null
            val n = hypot(e[0], e[1])
            if (!(n > 0) || !n.isFinite()) return null
            return doubleArrayOf(signo * e[0] / n, signo * e[1] / n)
        }
        for (f in origenes) for (k in 0 until porFuente) {
            ctx.punto()
            val ang = 2 * PI * (k + 0.5) / porFuente
            var x = f.x + r0 * cos(ang)
            var y = f.y + r0 * sin(ang)
            val xs = ArrayList<Double>()
            val ys = ArrayList<Double>()
            xs.add(f.x); ys.add(f.y); xs.add(x); ys.add(y)
            for (paso in 0 until 3000) {
                val k1 = dir(x, y) ?: break
                val k2 = dir(x + 0.5 * ds * k1[0], y + 0.5 * ds * k1[1]) ?: break
                val k3 = dir(x + 0.5 * ds * k2[0], y + 0.5 * ds * k2[1]) ?: break
                val k4 = dir(x + ds * k3[0], y + ds * k3[1]) ?: break
                x += ds / 6 * (k1[0] + 2 * k2[0] + 2 * k3[0] + k4[0])
                y += ds / 6 * (k1[1] + 2 * k2[1] + 2 * k3[1] + k4[1])
                xs.add(x); ys.add(y)
                val sumidero = sumideros.firstOrNull { hypot(it.x - x, it.y - y) < r0 }
                if (sumidero != null) { xs.add(sumidero.x); ys.add(sumidero.y); break }
                if (x < vista.xMin - margen || x > vista.xMax + margen || y < vista.yMin - margen || y > vista.yMax + margen) break
            }
            ctx.contarEvaluaciones(4 * xs.size)
            res.add(xs.toDoubleArray() to ys.toDoubleArray())
        }
        return res
    }

    // ---------- conductores ----------

    /**
     * El potencial de los [conductores] (rectángulos o discos a potencial fijo) dentro de la caja [vista] con el borde a 0, en una malla de
     * [celdas] × [celdas] celdas; la carga por unidad de longitud de cada conductor y la capacidad del primero (los demás deben estar a 0).
     */
    fun conductores(conductores: List<Conductor>, vista: Vista, celdas: Int = 160, porFuente: Int = 12, punto: DoubleArray? = null, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<CampoPlano> {
        validarVista(vista)?.let { return Resultado.fallo(it) }
        if (conductores.isEmpty() || conductores.size > MAX_CONDUCTORES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("conductores", "entre 1 y $MAX_CONDUCTORES"))
        if (conductores.any { listOf(it.x1, it.y1, it.x2, it.y2, it.potencial).any { v -> !v.isFinite() } || (it.disco && !(it.x2 > 0)) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("conductores", "números finitos y radios positivos"))
        if (conductores.all { it.potencial == 0.0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("conductores", "todos a 0 V: no hay campo"))
        if (celdas !in 20..(sqrt(MAX_NODOS.toDouble()).toInt() - 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "entre 20 y ${sqrt(MAX_NODOS.toDouble()).toInt() - 1} celdas por eje"))
        val ancho = vista.xMax - vista.xMin
        val alto = vista.yMax - vista.yMin
        // celdas cuadradas: h = el menor de los dos, más celdas en el lado largo
        val h = max(ancho, alto) / celdas
        val nx = Math.round(ancho / h).toInt().coerceAtLeast(2)
        val ny = Math.round(alto / h).toInt().coerceAtLeast(2)
        val hx = ancho / nx
        val hy = alto / ny
        if (abs(hx - hy) > 1e-9 * h) return Resultado.fallo(ErrorNumerico.ParametroInvalido("vista", "la caja debe tener lados en proporción entera con la malla"))
        ctx.reservarCeldas(3L * (nx + 1) * (ny + 1))
        val n = (nx + 1) * (ny + 1)
        val v = DoubleArray(n)
        val fijo = IntArray(n) { -1 } // −1 libre, −2 borde (0 V), k ≥ 0 el conductor k
        for (j in 0..ny) for (i in 0..nx) {
            val idx = j * (nx + 1) + i
            if (i == 0 || j == 0 || i == nx || j == ny) { fijo[idx] = -2; continue }
            val x = vista.xMin + i * hx
            val y = vista.yMin + j * hy
            val k = conductores.indexOfFirst { it.contiene(x, y, 1e-6 * hx) }
            if (k >= 0) { fijo[idx] = k; v[idx] = conductores[k].potencial }
        }
        for (k in conductores.indices) if (fijo.none { it == k }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("conductores", "el conductor ${k + 1} no cubre ningún nodo de la malla (es más pequeño que una celda o está fuera de la caja)"))
        val vmax = conductores.maxOf { abs(it.potencial) }
        // SOR rojo-negro con ω óptimo para la malla (Young): 2/(1 + sin(π·h/L))
        val omega = 2 / (1 + sin(PI / max(nx, ny)))
        var iter = 0
        val maxIter = 40 * max(nx, ny) + 2000
        var cambio: Double
        do {
            cambio = 0.0
            for (color in 0..1) for (j in 1 until ny) {
                val i0 = 1 + (j + color) % 2
                var i = i0
                while (i < nx) {
                    val idx = j * (nx + 1) + i
                    if (fijo[idx] == -1) {
                        val nuevo = 0.25 * (v[idx - 1] + v[idx + 1] + v[idx - nx - 1] + v[idx + nx + 1])
                        val d = omega * (nuevo - v[idx])
                        v[idx] += d
                        cambio = max(cambio, abs(d))
                    }
                    i += 2
                }
            }
            iter++
            if (iter % 50 == 0) { ctx.punto(); ctx.contarEvaluaciones(n) }
        } while (cambio > 1e-13 * vmax && iter < maxIter)
        if (cambio > 1e-13 * vmax) return Resultado.fallo(ErrorNumerico.NoConverge(iter, maxIter, "SOR no llegó a la tolerancia"))
        // residuo verdadero del Laplaciano discreto
        var residuo = 0.0
        for (j in 1 until ny) for (i in 1 until nx) {
            val idx = j * (nx + 1) + i
            if (fijo[idx] == -1) residuo = max(residuo, abs(v[idx - 1] + v[idx + 1] + v[idx - nx - 1] + v[idx + nx + 1] - 4 * v[idx]))
        }
        // cargas: flujo discreto que sale de los nodos de cada conductor (y del borde)
        val q = DoubleArray(conductores.size)
        var energia = 0.0
        for (j in 0..ny) for (i in 0..nx) {
            val idx = j * (nx + 1) + i
            for ((di, dj) in listOf(1 to 0, 0 to 1)) {
                val i2 = i + di
                val j2 = j + dj
                if (i2 > nx || j2 > ny) continue
                val idx2 = j2 * (nx + 1) + i2
                val a = fijo[idx]
                val b = fijo[idx2]
                if (a >= 0 && b >= 0 && a == b) continue // dentro de un mismo conductor
                if (a == -2 && b == -2) continue
                val dv = v[idx] - v[idx2]
                energia += dv * dv
                if (a >= 0) q[a] += dv
                if (b >= 0) q[b] -= dv
            }
        }
        for (k in q.indices) q[k] *= EPSILON0
        energia *= EPSILON0 / 2
        val malla = Malla(nx, ny, vista.xMin, vista.yMin, hx, hy, v.copyOf())
        val niveles = nivelesRobustos(malla, 14).map { CurvaDeNivel(it, MarchingSquares.curvaNivel(malla, it, null, ctx)) }
        val avisos = ArrayList<Aviso>()
        val v1 = conductores[0].potencial
        val solo1 = conductores.drop(1).all { it.potencial == 0.0 } && v1 != 0.0
        val capacidad = if (solo1) q[0] / v1 else null
        val capEnergia = if (solo1) 2 * energia / (v1 * v1) else null
        if (!solo1) avisos.add(Aviso(CodigoAviso.GENERAL, "La capacidad se da cuando solo el primer conductor tiene potencial (los demás y la caja a 0 V)."))
        val lineas = lineasConductores(malla, fijo, nx, ny, porFuente, conductores, ctx)
        val enPunto = punto?.let { p -> gradiente(malla, p[0], p[1])?.let { g -> doubleArrayOf(-g[0], -g[1], g[2]) } }
        val dEnergia = if (capacidad != null && capEnergia != null) abs(capacidad - capEnergia) / abs(capacidad) else null
        return Resultado.exito(
            CampoPlano(false, vista, malla, niveles, lineas, emptyList(), conductores, punto, enPunto?.copyOf(2), enPunto?.get(2), null, null, q, capacidad, capEnergia),
            CriterioParada.ToleranciaAbsoluta(1e-13 * vmax), MetodoId.FIS_CONDUCTORES,
            iteraciones = iter,
            residuo = Residuo(residuo, vmax, "máx |ΔV discreto|·h² en los nodos libres"),
            avisos = avisos,
            comprobacion = dEnergia?.let { Comprobacion("la capacidad por la carga (Gauss discreta) coincide con la de la energía ½CV² a 1e-9", it <= 1e-9, it) }
                ?: Comprobacion("residuo del laplaciano discreto ≤ 1e-11·V", residuo <= 1e-11 * vmax, residuo / vmax),
        )
    }

    /** −∇V y V en (x, y) por interpolación bilineal de la malla; null fuera. */
    private fun gradiente(m: Malla, x: Double, y: Double): DoubleArray? {
        val fx = (x - m.xMin) / m.dx
        val fy = (y - m.yMin) / m.dy
        if (fx < 0 || fy < 0 || fx > m.celdasX || fy > m.celdasY) return null
        val i = min(fx.toInt(), m.celdasX - 1)
        val j = min(fy.toInt(), m.celdasY - 1)
        val tx = fx - i
        val ty = fy - j
        val v00 = m.valor(i, j)
        val v10 = m.valor(i + 1, j)
        val v01 = m.valor(i, j + 1)
        val v11 = m.valor(i + 1, j + 1)
        val gx = ((v10 - v00) * (1 - ty) + (v11 - v01) * ty) / m.dx
        val gy = ((v01 - v00) * (1 - tx) + (v11 - v10) * tx) / m.dy
        val vv = v00 * (1 - tx) * (1 - ty) + v10 * tx * (1 - ty) + v01 * (1 - tx) * ty + v11 * tx * ty
        return doubleArrayOf(gx, gy, vv)
    }

    /** Líneas de E = −∇V desde el borde de cada conductor de potencial positivo (o negativo si no hay positivos), hasta otro conductor o el borde. */
    private fun lineasConductores(m: Malla, fijo: IntArray, nx: Int, ny: Int, porConductor: Int, cs: List<Conductor>, ctx: ContextoCalculo): List<Pair<DoubleArray, DoubleArray>> {
        val positivos = cs.indices.filter { cs[it].potencial > 0 }
        val (origenes, signo) = if (positivos.isNotEmpty()) positivos to 1.0 else cs.indices.filter { cs[it].potencial < 0 } to -1.0
        val res = ArrayList<Pair<DoubleArray, DoubleArray>>()
        val h = m.dx
        fun nodo(x: Double, y: Double): Int {
            val i = Math.round((x - m.xMin) / h).toInt().coerceIn(0, nx)
            val j = Math.round((y - m.yMin) / h).toInt().coerceIn(0, ny)
            return fijo[j * (nx + 1) + i]
        }
        for (k in origenes) {
            val c = cs[k]
            // puntos de salida: alrededor del contorno del conductor, un poco fuera
            val (cx, cy) = if (c.disco) c.x1 to c.y1 else (c.x1 + c.x2) / 2 to (c.y1 + c.y2) / 2
            val rx = if (c.disco) c.x2 else abs(c.x2 - c.x1) / 2
            val ry = if (c.disco) c.x2 else abs(c.y2 - c.y1) / 2
            for (q in 0 until porConductor) {
                ctx.punto()
                val ang = 2 * PI * (q + 0.5) / porConductor
                val dx = cos(ang)
                val dy = sin(ang)
                // del centro hacia fuera hasta salir del conductor
                val escala = if (c.disco) c.x2 else 1 / max(abs(dx) / max(rx, 1e-300), abs(dy) / max(ry, 1e-300))
                var x = cx + dx * (escala + 1.5 * h)
                var y = cy + dy * (escala + 1.5 * h)
                val xs = arrayListOf(cx + dx * escala, x)
                val ys = arrayListOf(cy + dy * escala, y)
                for (paso in 0 until 4 * (nx + ny)) {
                    val g = gradiente(m, x, y) ?: break
                    val n = hypot(g[0], g[1])
                    if (!(n > 0)) break
                    x += -signo * g[0] / n * h * 0.5
                    y += -signo * g[1] / n * h * 0.5
                    xs.add(x); ys.add(y)
                    val f = nodo(x, y)
                    if (f == -2 || (f >= 0 && f != k)) break
                }
                res.add(xs.toDoubleArray() to ys.toDoubleArray())
            }
        }
        return res
    }
}
