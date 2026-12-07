package es.rafael.calcnumerica.core.ode

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.nonlinear.JacobianoCentral
import es.rafael.calcnumerica.core.nonlinear.NewtonAmortiguado
import es.rafael.calcnumerica.core.nonlinear.OpcionesNoLineales
import es.rafael.calcnumerica.core.plot.Malla
import es.rafael.calcnumerica.core.plot.MarchingSquares
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** El rectángulo [xMin, xMax] × [yMin, yMax] del plano (t × y en una ecuación escalar). */
data class VentanaPlano(val xMin: Double, val xMax: Double, val yMin: Double, val yMax: Double) {
    val cx: Double get() = 0.5 * (xMin + xMax)
    val cy: Double get() = 0.5 * (yMin + yMax)
    val hx: Double get() = 0.5 * (xMax - xMin)
    val hy: Double get() = 0.5 * (yMax - yMin)

    fun contiene(x: Double, y: Double): Boolean = x in xMin..xMax && y in yMin..yMax

    /** Por qué la ventana no vale (`null` si vale). */
    fun motivoInvalida(): String? = when {
        !(xMin.isFinite() && xMax.isFinite() && yMin.isFinite() && yMax.isFinite()) -> "los límites de la ventana deben ser finitos"
        !(xMax > xMin) -> "en la ventana, el máximo del eje horizontal debe ser mayor que el mínimo"
        !(yMax > yMin) -> "en la ventana, el máximo del eje vertical debe ser mayor que el mínimo"
        !(hx.isFinite() && hy.isFinite()) -> "la ventana es demasiado grande"
        else -> null
    }
}

/** Tipo de un equilibrio según los valores propios del jacobiano (el sistema linealizado). */
enum class TipoEquilibrio { NODO_ESTABLE, NODO_INESTABLE, SILLA, FOCO_ESTABLE, FOCO_INESTABLE, CENTRO, NO_HIPERBOLICO }

/**
 * Un equilibrio (x, y) con los valores propios λ₁ = re1 + i·im1 y λ₂ = re2 + i·im2 del jacobiano (reales: λ₁ ≥ λ₂; complejos: im1 > 0) y su
 * [tipo]. [certificado]: el Newton de la 7C convergió con el jacobiano regular (si no, puede ser un equilibrio múltiple).
 */
class Equilibrio(
    val x: Double, val y: Double,
    val re1: Double, val im1: Double, val re2: Double, val im2: Double,
    val tipo: TipoEquilibrio, val certificado: Boolean,
) {
    override fun toString() = "Equilibrio($x, $y, $tipo)"
}

/** Una curva de nivel trazada en el plano: polilíneas separadas por NaN. */
class CurvaPlano(val nivel: Double, val xs: DoubleArray, val ys: DoubleArray)

/**
 * El **campo de pendientes** de y′ = f(t, y) en una malla de n × n nodos ([ts] × [ys], pendiente del nodo (i, j) en `pendientes[j·n + i]`, NaN si f
 * no está definida) y las **isoclinas** f(t, y) = c pedidas. Salida guardable: la tabla (t, y, f) de los nodos donde f está definida.
 */
class CampoPendientes internal constructor(
    val nombres: List<String>,
    val ventana: VentanaPlano,
    val ts: DoubleArray,
    val ys: DoubleArray,
    val pendientes: DoubleArray,
    val isoclinas: List<CurvaPlano>,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("campo de pendientes (t, ${nombres[0]}, f(t, ${nombres[0]}))", Valor.Tabla(listOf("t", nombres[0], "f(t, ${nombres[0]})"), filas())),
    )

    private fun filas(): List<DoubleArray> {
        val n = ts.size
        return (0 until n * n).filter { pendientes[it].isFinite() }.map { k -> doubleArrayOf(ts[k % n], ys[k / n], pendientes[k]) }
    }
}

/**
 * El **plano de fases** de un sistema autónomo x′ = f(x, y), y′ = g(x, y): el campo (u, v) = (f, g) en una malla de n × n nodos, las nulclinas
 * f = 0 ([nulclinaX]) y g = 0 ([nulclinaY]) y los [equilibrios] de la ventana ordenados por x y luego por y. Salidas guardables: la tabla de
 * equilibrios con sus valores propios, cada equilibrio como vector y la tabla del campo.
 */
class PlanoFases internal constructor(
    val nombres: List<String>,
    val ventana: VentanaPlano,
    val xs: DoubleArray,
    val ys: DoubleArray,
    val u: DoubleArray,
    val v: DoubleArray,
    val nulclinaX: CurvaPlano,
    val nulclinaY: CurvaPlano,
    val equilibrios: List<Equilibrio>,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        val (a, b) = nombres
        if (equilibrios.isNotEmpty()) {
            add(Salida("equilibrios ($a, $b, Re λ1, Im λ1, Re λ2, Im λ2)", Valor.Tabla(listOf(a, b, "Re λ1", "Im λ1", "Re λ2", "Im λ2"), equilibrios.map { doubleArrayOf(it.x, it.y, it.re1, it.im1, it.re2, it.im2) })))
            for ((k, e) in equilibrios.take(MAX_VECTORES).withIndex()) add(Salida("equilibrio ${k + 1} ($a, $b)", Valor.Vector(doubleArrayOf(e.x, e.y))))
        }
        val n = xs.size
        val filas = (0 until n * n).filter { u[it].isFinite() && v[it].isFinite() }.map { k -> doubleArrayOf(xs[k % n], ys[k / n], u[k], v[k]) }
        add(Salida("campo ($a, $b, ${prima(a)}, ${prima(b)})", Valor.Tabla(listOf(a, b, prima(a), prima(b)), filas)))
    }

    companion object {
        const val MAX_VECTORES = 6

        /** El nombre de la derivada de un estado: x → x′, x′ → x″, x″ → x‴. */
        fun prima(n: String): String = when {
            n.endsWith("‴") -> "$n′"
            n.endsWith("″") -> n.dropLast(1) + "‴"
            n.endsWith("′") -> n.dropLast(1) + "″"
            else -> "$n′"
        }
    }
}

/**
 * Una trayectoria por un punto, hacia atrás y hacia delante: los instantes [ts] (crecientes) y los puntos ([xs], [ys]) del plano; en una
 * ecuación escalar, xs = t. [inicio]: el instante del punto por el que pasa. Salida guardable: la tabla (t, y) o (t, x, y).
 */
class Trayectoria internal constructor(
    val nombres: List<String>,
    val escalar: Boolean,
    val inicio: Double,
    val ts: DoubleArray,
    val xs: DoubleArray,
    val ys: DoubleArray,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        if (escalar) Salida("trayectoria (t, ${nombres[0]})", Valor.Tabla(listOf("t", nombres[0]), ts.indices.map { doubleArrayOf(ts[it], ys[it]) }))
        else Salida("trayectoria (t, ${nombres[0]}, ${nombres[1]})", Valor.Tabla(listOf("t") + nombres, ts.indices.map { doubleArrayOf(ts[it], xs[it], ys[it]) })),
    )

    override fun toString() = "Trayectoria(${ts.size} puntos, t de ${ts.firstOrNull()} a ${ts.lastOrNull()})"
}

/**
 * **Campo de direcciones y puntos de equilibrio** (fase 19I; Strogatz, *Nonlinear Dynamics and Chaos*, 2015, cap. 5 y 6; Boyce y DiPrima,
 * *Elementary Differential Equations*, §1.1, §2.7 y cap. 9):
 *
 * - una ecuación y′ = f(t, y): el campo de pendientes y las isoclinas f = c (marching squares sobre una malla de 100 × 100 celdas);
 * - un sistema autónomo de 2 ecuaciones: el campo vectorial, las nulclinas f = 0 y g = 0 y los equilibrios, hallados con el **Newton amortiguado
 *   de la 7C** desde una malla de 7 × 7 semillas, en las variables normalizadas de la ventana (u = (x − cx)/hx), que es lo que hace que funcione
 *   igual con datos de 1e-8 y de 1e8. Cada equilibrio se clasifica por la traza τ y el determinante Δ del jacobiano (central, de la 7C): silla si
 *   Δ < 0; nodo si τ² ≥ 4Δ; foco si τ² < 4Δ; centro si además τ = 0 (dentro de 1e-7 relativo); no hiperbólico si Δ = 0. **Un centro del
 *   linealizado no demuestra un centro del no lineal** (Strogatz §6.3): se avisa;
 * - la trayectoria por un punto, con RK45 hacia delante y hacia atrás, hasta salir de la ventana ampliada ([MARGEN_TRAYECTORIA] × la semianchura
 *   alrededor del centro, con un evento terminal) o, en un sistema, hasta ±T.
 */
object CampoDirecciones {
    const val MIN_MALLA = 5
    const val MAX_MALLA = 60
    const val MAX_ISOCLINAS = 12
    const val CELDAS_CURVAS = 100
    const val SEMILLAS = 7
    const val MARGEN_TRAYECTORIA = 1.5
    const val PUNTOS_TRAYECTORIA = 400
    const val TOL_LINEAL = 1e-7
    private const val TOL_DUPLICADO = 1e-6
    private const val TOL_MULTIPLE = 1e-3

    /** El campo de pendientes de una ecuación escalar y′ = f(t, y) y sus isoclinas f = c para cada c de [isoclinas]. */
    fun pendientes(sistema: SistemaEdo, ventana: VentanaPlano, malla: Int, isoclinas: DoubleArray, ctx: ContextoCalculo): Resultado<CampoPendientes> {
        if (sistema.dimension != 1) return invalido("ecuaciones", "las pendientes son de una sola ecuación de primer orden y′ = f(t, y); con 2 estados se dibuja el plano de fases")
        validar(ventana, malla)?.let { return Resultado.fallo(it) }
        if (isoclinas.size > MAX_ISOCLINAS) return invalido("isoclinas", "como mucho $MAX_ISOCLINAS isoclinas (hay ${isoclinas.size})")
        if (isoclinas.any { !it.isFinite() }) return invalido("isoclinas", "los valores de las isoclinas deben ser finitos")
        ctx.reservarCeldas(3L * malla * malla + (CELDAS_CURVAS + 1L) * (CELDAS_CURVAS + 1) * 2)
        val ev = Evaluador(sistema, ctx)
        val f = { t: Double, y: Double -> ev.campo(t, y)[0] }
        val ts = nodos(ventana.xMin, ventana.xMax, malla)
        val ys = nodos(ventana.yMin, ventana.yMax, malla)
        val p = DoubleArray(malla * malla) { k -> f(ts[k % malla], ys[k / malla]) }
        val definidos = p.count { it.isFinite() }
        if (definidos == 0) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "f(t, y) no está definida (o no es finita) en ningún nodo de la ventana"), evaluaciones = ev.evaluaciones)
        val m = mallaDe(ventana) { t, y -> f(t, y) }
        val curvas = isoclinas.map { c -> MarchingSquares.curvaNivel(m, c, f, ctx).let { CurvaPlano(c, it.xs, it.ys) } }
        val avisos = ArrayList<Aviso>()
        if (definidos < p.size) avisos.add(Aviso(CodigoAviso.GENERAL, "f no está definida en ${p.size - definidos} de los ${p.size} nodos de la malla; allí no se dibuja pendiente."))
        curvas.filter { it.xs.isEmpty() }.takeIf { it.isNotEmpty() }?.let { vacias ->
            avisos.add(Aviso(CodigoAviso.GENERAL, "La isoclina f = ${vacias.joinToString(", ") { FormulaLegible.corto(it.nivel) }} no corta la ventana."))
        }
        return Resultado.exito(CampoPendientes(sistema.nombres, ventana, ts, ys, p, curvas), CriterioParada.MetodoDirecto, MetodoId.EDO_CAMPO_DIRECCIONES, evaluaciones = ev.evaluaciones, avisos = avisos)
    }

    /** El plano de fases de un sistema autónomo de 2 ecuaciones: campo, nulclinas y equilibrios clasificados. */
    fun fases(sistema: SistemaEdo, ventana: VentanaPlano, malla: Int, ctx: ContextoCalculo): Resultado<PlanoFases> {
        if (sistema.dimension != 2) {
            return invalido("ecuaciones", "el plano de fases es de un sistema de 2 estados (x′ = f(x, y), y′ = g(x, y), o una ecuación de orden 2); hay ${sistema.dimension}")
        }
        if (!sistema.autonomo) return invalido("ecuaciones", "el plano de fases necesita un sistema autónomo: las ecuaciones no pueden depender de t")
        validar(ventana, malla)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(4L * malla * malla + (CELDAS_CURVAS + 1L) * (CELDAS_CURVAS + 1) * 4)
        val ev = Evaluador(sistema, ctx)
        val xs = nodos(ventana.xMin, ventana.xMax, malla)
        val ys = nodos(ventana.yMin, ventana.yMax, malla)
        val u = DoubleArray(malla * malla)
        val v = DoubleArray(malla * malla)
        for (k in u.indices) ev.campo(0.0, xs[k % malla], ys[k / malla]).let { u[k] = it[0]; v[k] = it[1] }
        val definidos = u.indices.count { u[it].isFinite() && v[it].isFinite() }
        if (definidos == 0) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "el sistema no está definido (o no es finito) en ningún nodo de la ventana"), evaluaciones = ev.evaluaciones)
        // las nulclinas: una sola pasada por la malla fina para las dos componentes
        val n = CELDAS_CURVAS
        val dx = (ventana.xMax - ventana.xMin) / n
        val dy = (ventana.yMax - ventana.yMin) / n
        val f = DoubleArray((n + 1) * (n + 1))
        val g = DoubleArray(f.size)
        for (j in 0..n) for (i in 0..n) {
            val r = ev.campo(0.0, ventana.xMin + i * dx, ventana.yMin + j * dy)
            f[j * (n + 1) + i] = r[0]
            g[j * (n + 1) + i] = r[1]
        }
        val nulX = MarchingSquares.curvaNivel(Malla(n, n, ventana.xMin, ventana.yMin, dx, dy, f), 0.0, { x, y -> ev.campo(0.0, x, y)[0] }, ctx)
        val nulY = MarchingSquares.curvaNivel(Malla(n, n, ventana.xMin, ventana.yMin, dx, dy, g), 0.0, { x, y -> ev.campo(0.0, x, y)[1] }, ctx)
        val equilibrios = equilibrios(ev, ventana, ctx)
        val avisos = ArrayList<Aviso>()
        if (definidos < u.size) avisos.add(Aviso(CodigoAviso.GENERAL, "El sistema no está definido en ${u.size - definidos} de los ${u.size} nodos de la malla; allí no se dibuja flecha."))
        if (equilibrios.isEmpty()) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "No se ha hallado ningún equilibrio en la ventana (Newton desde $SEMILLAS × $SEMILLAS semillas); puede haberlos fuera de ella."))
        }
        for (e in equilibrios.filter { it.tipo == TipoEquilibrio.CENTRO }) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "En ${punto(e)} el sistema linealizado tiene un centro (valores propios ±${FormulaLegible.corto(e.im1)}·i): eso no demuestra un centro del sistema no lineal, cuyos términos de orden superior pueden convertirlo en un foco (débil) estable o inestable."))
        }
        for (e in equilibrios.filter { it.tipo == TipoEquilibrio.NO_HIPERBOLICO }) {
            avisos.add(Aviso(CodigoAviso.JACOBIANO_SINGULAR, "En ${punto(e)} el jacobiano tiene un valor propio nulo: el equilibrio no es hiperbólico y el linealizado no decide su estabilidad (y su posición es menos precisa)."))
        }
        return Resultado.exito(
            PlanoFases(sistema.nombres, ventana, xs, ys, u, v, CurvaPlano(0.0, nulX.xs, nulX.ys), CurvaPlano(0.0, nulY.xs, nulY.ys), equilibrios),
            CriterioParada.MetodoDirecto, MetodoId.EDO_CAMPO_DIRECCIONES, iteraciones = SEMILLAS * SEMILLAS, evaluaciones = ev.evaluaciones, avisos = avisos,
        )
    }

    /**
     * La trayectoria por (x, y): en una ecuación escalar, (t, y) desde t = x hasta los bordes de la ventana; en un sistema, desde t = 0 hasta
     * ±[tiempo]. En los dos casos se detiene al salir de la ventana ampliada [MARGEN_TRAYECTORIA] veces alrededor de su centro.
     */
    fun trayectoria(sistema: SistemaEdo, ventana: VentanaPlano, x: Double, y: Double, tiempo: Double?, ctx: ContextoCalculo): Resultado<Trayectoria> {
        ventana.motivoInvalida()?.let { return invalido("ventana", it) }
        if (sistema.dimension !in 1..2) return invalido("ecuaciones", "la trayectoria se traza para una ecuación o un sistema de 2 estados")
        if (!x.isFinite() || !y.isFinite() || !ventana.contiene(x, y)) return invalido("punto", "el punto (${FormulaLegible.corto(x)}, ${FormulaLegible.corto(y)}) está fuera de la ventana")
        val escalar = sistema.dimension == 1
        if (!escalar) {
            if (!sistema.autonomo) return invalido("ecuaciones", "el plano de fases necesita un sistema autónomo: las ecuaciones no pueden depender de t")
            if (tiempo == null || !(tiempo > 0) || !tiempo.isFinite()) return invalido("tiempo", "el tiempo de la trayectoria debe ser un número positivo")
        }
        val salida = if (escalar) {
            FuncionEvento { _, yy -> abs(yy[0] - ventana.cy) / ventana.hy - MARGEN_TRAYECTORIA }
        } else {
            FuncionEvento { _, yy -> max(abs(yy[0] - ventana.cx) / ventana.hx, abs(yy[1] - ventana.cy) / ventana.hy) - MARGEN_TRAYECTORIA }
        }
        val op = OpcionesEdo(rtol = 1e-9, puntosSalida = PUNTOS_TRAYECTORIA, comprobar = false, evento = salida, eventoTerminal = true)
        val y0 = if (escalar) doubleArrayOf(y) else doubleArrayOf(x, y)
        val t0 = if (escalar) x else 0.0
        val fin = if (escalar) ventana.xMax to ventana.xMin else (t0 + tiempo!!) to (t0 - tiempo)
        var delante: SolucionEdo? = null
        var atras: SolucionEdo? = null
        val avisos = ArrayList<Aviso>()
        var evaluaciones = 0L
        var primerFallo: Resultado.Fallo? = null
        for ((k, t1) in listOf(fin.first, fin.second).withIndex()) {
            if (t1 == t0) continue
            when (val r = Integrador.resolver(MetodoId.EDO_RK45, sistema, t0, t1, y0, op, ctx)) {
                is Resultado.Exito -> { if (k == 0) delante = r.valor else atras = r.valor; evaluaciones += r.evaluaciones }
                is Resultado.Fallo -> {
                    evaluaciones += r.evaluaciones
                    if (primerFallo == null) primerFallo = r
                    avisos.add(Aviso(CodigoAviso.GENERAL, "Hacia ${if (k == 0) "delante" else "atrás"} la trayectoria no se pudo seguir: ${r.error.mensaje}"))
                }
            }
        }
        if (delante == null && atras == null) return primerFallo?.let { Resultado.fallo(it.error, evaluaciones = evaluaciones) } ?: invalido("punto", "el punto está en el borde de la ventana")
        // atrás (dado la vuelta y sin repetir el punto inicial) + adelante
        val ts = ArrayList<Double>()
        val px = ArrayList<Double>()
        val py = ArrayList<Double>()
        fun anadir(s: SolucionEdo, alReves: Boolean, saltarInicio: Boolean) {
            val t = s.t
            val yy = s.y
            val orden = if (alReves) t.indices.reversed() else t.indices
            for (i in orden) {
                if (saltarInicio && i == 0) continue
                ts.add(t[i])
                px.add(if (escalar) t[i] else yy[i][0])
                py.add(if (escalar) yy[i][0] else yy[i][1])
            }
        }
        atras?.let { anadir(it, alReves = true, saltarInicio = delante != null) }
        delante?.let { anadir(it, alReves = false, saltarInicio = false) }
        return Resultado.exito(
            Trayectoria(sistema.nombres, escalar, t0, ts.toDoubleArray(), px.toDoubleArray(), py.toDoubleArray()),
            CriterioParada.MetodoDirecto, MetodoId.EDO_CAMPO_DIRECCIONES, evaluaciones = evaluaciones, avisos = avisos,
        )
    }

    /**
     * El tipo de un equilibrio por la traza y el determinante de su jacobiano [[a, b], [c, d]], y sus valores propios. Las tolerancias son
     * relativas a la mayor entrada del jacobiano (s): |Δ| ≤ 1e-7·s² es un valor propio nulo y |τ| ≤ 1e-7·s con valores propios complejos, un
     * centro.
     */
    internal fun clasificar(a: Double, b: Double, c: Double, d: Double): Pair<TipoEquilibrio, DoubleArray> {
        val s = maxOf(abs(a), abs(b), abs(c), abs(d))
        val tr = a + d
        val det = a * d - b * c
        val disc = tr * tr - 4 * det
        val lambdas = if (disc >= 0) {
            val raiz = sqrt(disc)
            val l1 = 0.5 * (tr + if (tr >= 0) raiz else -raiz)
            val l2 = if (l1 != 0.0) det / l1 else 0.5 * (tr - raiz)
            doubleArrayOf(max(l1, l2), 0.0, minOf(l1, l2), 0.0)
        } else {
            val w = 0.5 * sqrt(-disc)
            doubleArrayOf(0.5 * tr, w, 0.5 * tr, -w)
        }
        val tipo = when {
            s == 0.0 || abs(det) <= TOL_LINEAL * s * s -> TipoEquilibrio.NO_HIPERBOLICO
            det < 0 -> TipoEquilibrio.SILLA
            disc >= 0 -> if (tr < 0) TipoEquilibrio.NODO_ESTABLE else TipoEquilibrio.NODO_INESTABLE
            abs(tr) <= TOL_LINEAL * s -> TipoEquilibrio.CENTRO
            tr < 0 -> TipoEquilibrio.FOCO_ESTABLE
            else -> TipoEquilibrio.FOCO_INESTABLE
        }
        if (tipo == TipoEquilibrio.CENTRO) { lambdas[0] = 0.0; lambdas[2] = 0.0 }
        return tipo to lambdas
    }

    /** Newton (7C) desde cada semilla, en las variables normalizadas u = (x − cx)/hx, v = (y − cy)/hy; se quedan los de dentro, sin repetir. */
    private fun equilibrios(ev: Evaluador, w: VentanaPlano, ctx: ContextoCalculo): List<Equilibrio> {
        val normal = CampoVectorial { q -> ev.campo(0.0, w.cx + w.hx * q[0], w.cy + w.hy * q[1]) }
        val op = OpcionesNoLineales(tolerancia = 1e-12, maxIteraciones = 60)
        val hallados = ArrayList<Pair<DoubleArray, Boolean>>()
        for (j in 0 until SEMILLAS) for (i in 0 until SEMILLAS) {
            ctx.progreso((j * SEMILLAS + i).toDouble() / (SEMILLAS * SEMILLAS), "equilibrios")
            val semilla = doubleArrayOf(-1 + (2 * i + 1.0) / SEMILLAS, -1 + (2 * j + 1.0) / SEMILLAS)
            val r = NewtonAmortiguado.resolver(normal, semilla, op, ctx) as? Resultado.Exito ?: continue
            val q = DoubleArray(2) { r.valor.x[it] }
            if (abs(q[0]) > 1 + 1e-9 || abs(q[1]) > 1 + 1e-9) continue
            // un equilibrio no certificado (jacobiano singular: múltiple) solo se conoce a ≈ √ε, así que se agrupa con más holgura
            val certificado = r.valor.certificada
            val repetido = hallados.indexOfFirst { (p, c) ->
                val tol = if (c && certificado) TOL_DUPLICADO else TOL_MULTIPLE
                abs(p[0] - q[0]) <= tol && abs(p[1] - q[1]) <= tol
            }
            if (repetido < 0) hallados.add(q to certificado)
            else if (certificado && !hallados[repetido].second) hallados[repetido] = q to true
        }
        return hallados.mapNotNull { (q, certificado) ->
            val j = JacobianoCentral.calcular(normal, q, ctx) ?: return@mapNotNull null
            // J en x, y: la columna k se divide por la semianchura del eje k
            val (tipo, l) = clasificar(j[0, 0] / w.hx, j[0, 1] / w.hy, j[1, 0] / w.hx, j[1, 1] / w.hy)
            // sin certificar, Newton no convergió cuadráticamente: el jacobiano es (casi) singular y el linealizado no decide
            Equilibrio(w.cx + w.hx * q[0], w.cy + w.hy * q[1], l[0], l[1], l[2], l[3], if (certificado) tipo else TipoEquilibrio.NO_HIPERBOLICO, certificado)
        }.sortedWith(compareBy({ it.x }, { it.y }))
    }

    private fun validar(ventana: VentanaPlano, malla: Int): ErrorNumerico? {
        ventana.motivoInvalida()?.let { return ErrorNumerico.ParametroInvalido("ventana", it) }
        if (malla !in MIN_MALLA..MAX_MALLA) return ErrorNumerico.ParametroInvalido("malla", "el número de flechas por eje debe estar entre $MIN_MALLA y $MAX_MALLA")
        return null
    }

    /** n nodos en los centros de n celdas iguales de [a, b] (así ninguna flecha toca el borde). */
    private fun nodos(a: Double, b: Double, n: Int) = DoubleArray(n) { a + (b - a) * (it + 0.5) / n }

    private fun mallaDe(w: VentanaPlano, f: (Double, Double) -> Double): Malla {
        val n = CELDAS_CURVAS
        val dx = (w.xMax - w.xMin) / n
        val dy = (w.yMax - w.yMin) / n
        val v = DoubleArray((n + 1) * (n + 1)) { k -> f(w.xMin + (k % (n + 1)) * dx, w.yMin + (k / (n + 1)) * dy) }
        return Malla(n, n, w.xMin, w.yMin, dx, dy, v)
    }

    private fun punto(e: Equilibrio) = "(${FormulaLegible.corto(e.x)}, ${FormulaLegible.corto(e.y)})"

    private fun <V : ConSalidas> invalido(parametro: String, motivo: String): Resultado<V> = Resultado.fallo(ErrorNumerico.ParametroInvalido(parametro, motivo))

    /** Evalúa el campo contando las evaluaciones; NaN donde no está definido (o no es finito). */
    private class Evaluador(private val sistema: SistemaEdo, private val ctx: ContextoCalculo) {
        var evaluaciones = 0L
            private set
        private val y = DoubleArray(sistema.dimension)
        private val dy = DoubleArray(sistema.dimension)

        fun campo(t: Double, vararg estado: Double): DoubleArray {
            evaluaciones++
            if (evaluaciones % 64 == 0L) ctx.punto()
            ctx.contarEvaluaciones(1)
            System.arraycopy(estado, 0, y, 0, y.size)
            sistema.campo.evaluar(t, y, dy)
            return DoubleArray(dy.size) { if (dy[it].isFinite()) dy[it] else Double.NaN }
        }
    }
}
