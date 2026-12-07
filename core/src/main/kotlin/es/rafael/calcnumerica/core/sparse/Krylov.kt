package es.rafael.calcnumerica.core.sparse

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Normas
import es.rafael.calcnumerica.core.linalg.SolucionSistema
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Las opciones de un método para sistemas dispersos: la [tolerancia] sobre el error hacia atrás η = ‖b − A·x‖∞/(‖A‖∞‖x‖∞ + ‖b‖∞) (no depende de la escala),
 * el máximo de iteraciones (productos matriz-vector), el [reinicio] m de GMRES(m), el [precondicionador] y la aproximación inicial [x0] (`null`: el vector nulo).
 */
class OpcionesDispersas(
    val tolerancia: Double = 1e-10,
    val maxIteraciones: Int = 1000,
    val reinicio: Int = 30,
    val precondicionador: TipoPrecondicionador = TipoPrecondicionador.NINGUNO,
    val x0: DoubleArray? = null,
)

private const val EPS = 2.220446049250313E-16

private fun dot(a: DoubleArray, b: DoubleArray): Double {
    var s = 0.0
    for (i in a.indices) s += a[i] * b[i]
    return s
}

private fun norma2(a: DoubleArray): Double = sqrt(dot(a, a))

/**
 * El estado común de una resolución dispersa: las validaciones, el residuo VERDADERO b − A·x (que es lo único que decide si hay convergencia: los
 * residuos de las recurrencias derivan por el redondeo), la traza, las evaluaciones (productos A·v) y la construcción del resultado.
 */
private class Problema(
    val a: Csr, val b: DoubleArray, val op: OpcionesDispersas, val ctx: ContextoCalculo, val metodo: MetodoId, val nombre: String, val precond: Precondicionador,
) {
    val n = a.filas
    val normaA = a.normaInf()
    val normaB = Normas.normaInf(b)
    var evaluaciones = 0L
    var r2 = 0.0
    private val filasTraza = ArrayList<DoubleArray>()

    fun matvec(v: DoubleArray, y: DoubleArray) {
        a.multiplicar(v, y)
        evaluaciones++
        ctx.contarEvaluaciones(1)
    }

    /** Calcula r = b − A·x en [r] y devuelve η. */
    fun etaVerdadero(x: DoubleArray, r: DoubleArray): Double {
        matvec(x, r)
        for (i in 0 until n) r[i] = b[i] - r[i]
        r2 = norma2(r)
        val denom = normaA * Normas.normaInf(x) + normaB
        return if (denom == 0.0) 0.0 else Normas.normaInf(r) / denom
    }

    /** ‖r‖₂ ≤ umbral(x) garantiza η ≤ tolerancia (‖r‖∞ ≤ ‖r‖₂). */
    fun umbral(x: DoubleArray): Double = op.tolerancia * (normaA * Normas.normaInf(x) + normaB)

    fun traza(k: Int, estimado: Double, x: DoubleArray) {
        val u = umbral(x)
        filasTraza.add(doubleArrayOf(k.toDouble(), estimado, if (u > 0.0) estimado / u * op.tolerancia else 0.0))
    }

    private fun trazaFinal(): Traza? {
        if (filasTraza.isEmpty()) return null
        val paso = (filasTraza.size + 399) / 400
        val filas = if (paso <= 1) filasTraza else filasTraza.filterIndexed { i, _ -> i % paso == 0 || i == filasTraza.lastIndex }
        return Traza(listOf("iteración", "‖r‖₂ (estimado)", "error hacia atrás η (estimado)"), filas)
    }

    fun exito(x: DoubleArray, iteraciones: Int, eta: Double): Resultado<SolucionSistema> {
        val avisos = ArrayList<Aviso>()
        val densidad = a.nnz.toDouble() / (n.toDouble() * n)
        avisos.add(Aviso(CodigoAviso.GENERAL, "Matriz de $n×$n con ${a.nnz} elementos no nulos (densidad ${"%.3g".formatearRaiz(densidad * 100)} %), ${a.celdas()} celdas de memoria; precondicionador: ${nombrePrecond(precond.tipo)}."))
        return Resultado.exito(
            SolucionSistema(Valor.Vector(x), r2, eta), CriterioParada.ResiduoPequeno(op.tolerancia), metodo,
            residuo = Residuo(r2, norma2(b), "‖b − A·x‖₂ (recalculado, no el de la recurrencia)"),
            iteraciones = iteraciones, evaluaciones = evaluaciones, avisos = avisos,
            comprobacion = Comprobacion("residuo verdadero recalculado: ‖b − A·x‖∞/(‖A‖∞‖x‖∞ + ‖b‖∞) ≤ ${f3(op.tolerancia)} ($nombre)", eta <= op.tolerancia, eta),
            traza = trazaFinal(),
        )
    }

    fun noConverge(x: DoubleArray, iteraciones: Int, detalle: String): Resultado<SolucionSistema> =
        Resultado.fallo(ErrorNumerico.NoConverge(iteraciones, op.maxIteraciones, detalle), Valor.Vector(x), iteraciones, evaluaciones, emptyList(), trazaFinal())

    fun ruptura(x: DoubleArray, iteraciones: Int, detalle: String): Resultado<SolucionSistema> =
        Resultado.fallo(ErrorNumerico.RupturaMetodo(detalle), Valor.Vector(x), iteraciones, evaluaciones, emptyList(), trazaFinal())

    fun cero(): Resultado<SolucionSistema> = Resultado.exito(
        SolucionSistema(Valor.Vector(DoubleArray(n)), 0.0, 0.0), CriterioParada.Exacto, metodo,
        residuo = Residuo(0.0, 0.0, "‖b − A·x‖₂"), avisos = listOf(Aviso(CodigoAviso.GENERAL, "b = 0: la solución es x = 0, exacta.")),
    )

    fun f3(x: Double) = "%.3g".formatearRaiz(x)
}

private fun nombrePrecond(t: TipoPrecondicionador) = when (t) {
    TipoPrecondicionador.NINGUNO -> "ninguno"
    TipoPrecondicionador.JACOBI -> "Jacobi"
    TipoPrecondicionador.ILU0 -> "ILU(0)"
    TipoPrecondicionador.IC0 -> "IC(0)"
}

private class Preparacion(val problema: Problema?, val error: ErrorNumerico?)

/**
 * Las comprobaciones previas de todos los métodos: A cuadrada y finita, b del tamaño de A y finito, opciones en rango, A simétrica si el método lo exige
 * ([simetrica]; [definida] pide además el error de «no definida positiva») y el precondicionador, que ha de ser simétrico definido positivo si
 * [precSimetrico]. Devuelve el problema listo o el error tipado.
 */
private fun preparar(
    metodo: MetodoId, nombre: String, a: Csr, b: DoubleArray, op: OpcionesDispersas, ctx: ContextoCalculo, simetrica: Boolean, definida: Boolean, precSimetrico: Boolean,
): Preparacion {
    fun error(e: ErrorNumerico) = Preparacion(null, e)
    if (a.filas != a.columnas) return error(ErrorNumerico.ProblemaIncompatible("la matriz es de ${a.filas}×${a.columnas}: $nombre pide una matriz cuadrada"))
    if (b.size != a.filas) return error(ErrorNumerico.ProblemaIncompatible("b tiene ${b.size} elementos y A es de ${a.filas}×${a.filas}"))
    if (b.any { !it.isFinite() }) return error(ErrorNumerico.ParametroInvalido("b", "contiene NaN o infinitos"))
    if (!(op.tolerancia.isFinite() && op.tolerancia >= 8.0 * EPS && op.tolerancia < 1.0)) {
        return error(ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 8·ε ≈ 1,8e-15 y 1: el error hacia atrás no puede bajar de ≈ ε con doubles"))
    }
    if (op.maxIteraciones !in 1..10_000_000) return error(ErrorNumerico.ParametroInvalido("máximo de iteraciones", "debe ser un entero entre 1 y 10 000 000"))
    if (op.reinicio < 1) return error(ErrorNumerico.ParametroInvalido("reinicio m de GMRES", "debe ser al menos 1"))
    op.x0?.let { x0 ->
        if (x0.size != a.filas) return error(ErrorNumerico.ProblemaIncompatible("x₀ tiene ${x0.size} elementos y A es de ${a.filas}×${a.filas}"))
        if (x0.any { !it.isFinite() }) return error(ErrorNumerico.ParametroInvalido("x₀", "contiene NaN o infinitos"))
    }
    if (simetrica && !a.esSimetrica(1e-10)) {
        return error(
            if (definida) ErrorNumerico.NoSPD("la matriz no es simétrica (aᵢⱼ ≠ aⱼᵢ): $nombre necesita A = Aᵀ definida positiva; pruebe GMRES o BiCGSTAB")
            else ErrorNumerico.ProblemaIncompatible("la matriz no es simétrica (aᵢⱼ ≠ aⱼᵢ): $nombre necesita A = Aᵀ; pruebe GMRES o BiCGSTAB"),
        )
    }
    if (precSimetrico && op.precondicionador == TipoPrecondicionador.ILU0) {
        return error(ErrorNumerico.ProblemaIncompatible("ILU(0) no es simétrico: $nombre necesita un precondicionador simétrico definido positivo (Jacobi o IC(0)); ILU(0) sirve a GMRES y BiCGSTAB"))
    }
    val c = Precondicionadores.construir(op.precondicionador, a, ctx)
    c.error?.let { return error(it) }
    val m = checkNotNull(c.precondicionador)
    if (precSimetrico && !m.simetricoDefinido) {
        return error(ErrorNumerico.ProblemaIncompatible("la diagonal de A no es positiva: Jacobi no es un precondicionador simétrico definido positivo, y $nombre lo necesita; pruebe sin precondicionador"))
    }
    ctx.reservarCeldas(a.celdas() + 8L * a.filas)
    return Preparacion(Problema(a, b, op, ctx, metodo, nombre, m), null)
}

private fun inicial(p: Problema): DoubleArray = p.op.x0?.copyOf() ?: DoubleArray(p.n)

/**
 * **Gradiente conjugado precondicionado** (Hestenes y Stiefel, 1952; Saad, alg. 9.1) para A simétrica definida positiva y un precondicionador simétrico definido
 * positivo (ninguno, Jacobi o IC(0)). Una dirección de curvatura pᵀA·p ≤ 0 prueba que A no es definida positiva: ruptura tipada. Al cumplirse la tolerancia
 * con el residuo de la recurrencia se RECALCULA b − A·x; si el verdadero no la cumple (deriva por redondeo) se reinicia con él, a lo sumo 5 veces.
 */
object Pcg {
    fun resolver(a: Csr, b: DoubleArray, opciones: OpcionesDispersas = OpcionesDispersas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> {
        val prep = preparar(MetodoId.SPARSE_PCG, "el gradiente conjugado", a, b, opciones, ctx, simetrica = true, definida = true, precSimetrico = true)
        val p = prep.problema ?: return Resultado.fallo(checkNotNull(prep.error))
        if (p.normaB == 0.0) return p.cero()
        val n = p.n
        val x = inicial(p)
        val r = DoubleArray(n)
        val z = DoubleArray(n)
        val dir = DoubleArray(n)
        val ap = DoubleArray(n)
        var eta = p.etaVerdadero(x, r)
        if (eta <= opciones.tolerancia) return p.exito(x, 0, eta)
        p.precond.aplicar(r, z)
        System.arraycopy(z, 0, dir, 0, n)
        var rz = dot(r, z)
        var reinicios = 0
        for (k in 1..opciones.maxIteraciones) {
            ctx.punto()
            p.matvec(dir, ap)
            val pap = dot(dir, ap)
            if (!(pap > 0.0) || !pap.isFinite()) {
                return p.ruptura(x, k, "pᵀA·p = ${p.f3(pap)} ≤ 0 en la iteración $k: la matriz no es definida positiva (el gradiente conjugado la necesita; pruebe MINRES si es simétrica indefinida)")
            }
            val alfa = rz / pap
            for (i in 0 until n) { x[i] += alfa * dir[i]; r[i] -= alfa * ap[i] }
            val estimado = norma2(r)
            p.traza(k, estimado, x)
            if (estimado <= p.umbral(x)) {
                eta = p.etaVerdadero(x, r)
                if (eta <= opciones.tolerancia) return p.exito(x, k, eta)
                if (++reinicios > 5) return p.noConverge(x, k, "el residuo de la recurrencia y el verdadero (η = ${p.f3(eta)}) se separaron por el redondeo: A está demasiado mal condicionada para esta tolerancia")
                p.precond.aplicar(r, z)
                System.arraycopy(z, 0, dir, 0, n)
                rz = dot(r, z)
                continue
            }
            p.precond.aplicar(r, z)
            val rzNuevo = dot(r, z)
            if (!(rzNuevo > 0.0)) return p.ruptura(x, k, "rᵀM⁻¹r = ${p.f3(rzNuevo)} ≤ 0: el precondicionador no es definido positivo")
            val beta = rzNuevo / rz
            for (i in 0 until n) dir[i] = z[i] + beta * dir[i]
            rz = rzNuevo
        }
        eta = p.etaVerdadero(x, r)
        return p.noConverge(x, opciones.maxIteraciones, "error hacia atrás η = ${p.f3(eta)} frente a la tolerancia ${p.f3(opciones.tolerancia)}")
    }
}

/**
 * **MINRES** (Paige y Saunders, 1975; versión precondicionada del código de Choi, Paige y Saunders, 2011) para A simétrica, DEFINIDA O INDEFINIDA: Lanczos más
 * rotaciones de Givens, minimiza ‖r‖₂ en cada paso. El precondicionador, si lo hay, ha de ser simétrico definido positivo. La estimación del residuo
 * (|φ̄|) decide cuándo mirar el verdadero; si éste no cumple la tolerancia se exige a la estimación una más estricta (÷10) y se sigue.
 */
object Minres {
    fun resolver(a: Csr, b: DoubleArray, opciones: OpcionesDispersas = OpcionesDispersas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> {
        val prep = preparar(MetodoId.SPARSE_MINRES, "MINRES", a, b, opciones, ctx, simetrica = true, definida = false, precSimetrico = true)
        val p = prep.problema ?: return Resultado.fallo(checkNotNull(prep.error))
        if (p.normaB == 0.0) return p.cero()
        val n = p.n
        val x = inicial(p)
        var r1 = DoubleArray(n)
        var eta = p.etaVerdadero(x, r1)
        if (eta <= opciones.tolerancia) return p.exito(x, 0, eta)
        var y = DoubleArray(n)
        var r2 = r1.copyOf()
        val v = DoubleArray(n)
        var w = DoubleArray(n)
        var w1 = DoubleArray(n)
        var w2 = DoubleArray(n)
        p.precond.aplicar(r1, y)
        val beta1sq = dot(r1, y)
        if (beta1sq < 0.0) return p.ruptura(x, 0, "rᵀM⁻¹r < 0: el precondicionador no es definido positivo")
        var beta = sqrt(beta1sq)
        var oldb = 0.0
        var dbar = 0.0
        var epsln = 0.0
        var phibar = beta
        var cs = -1.0
        var sn = 0.0
        var exigencia = 1.0
        val verdadero = DoubleArray(n)
        for (k in 1..opciones.maxIteraciones) {
            ctx.punto()
            if (beta == 0.0) break
            val s = 1.0 / beta
            for (i in 0 until n) v[i] = s * y[i]
            p.matvec(v, y)
            if (k >= 2) { val c = beta / oldb; for (i in 0 until n) y[i] -= c * r1[i] }
            val alfa = dot(v, y)
            val c2 = alfa / beta
            for (i in 0 until n) y[i] -= c2 * r2[i]
            val t = r1; r1 = r2; r2 = y; y = t
            p.precond.aplicar(r2, y)
            oldb = beta
            val betaSq = dot(r2, y)
            if (betaSq < 0.0) return p.ruptura(x, k, "rᵀM⁻¹r < 0 en la iteración $k: el precondicionador no es definido positivo")
            beta = sqrt(betaSq)
            val oldeps = epsln
            val delta = cs * dbar + sn * alfa
            val gbar = sn * dbar - cs * alfa
            epsln = sn * beta
            dbar = -cs * beta
            val gamma = max(hypot(gbar, beta), EPS)
            cs = gbar / gamma
            sn = beta / gamma
            val phi = cs * phibar
            phibar *= sn
            val tw = w1; w1 = w2; w2 = w; w = tw
            val denom = 1.0 / gamma
            for (i in 0 until n) { w[i] = (v[i] - oldeps * w1[i] - delta * w2[i]) * denom; x[i] += phi * w[i] }
            val estimado = abs(phibar)
            p.traza(k, estimado, x)
            if (estimado <= exigencia * p.umbral(x) || beta == 0.0) {
                eta = p.etaVerdadero(x, verdadero)
                if (eta <= opciones.tolerancia) return p.exito(x, k, eta)
                exigencia *= 0.1
            }
        }
        eta = p.etaVerdadero(x, verdadero)
        if (eta <= opciones.tolerancia) return p.exito(x, opciones.maxIteraciones, eta)
        return p.noConverge(x, opciones.maxIteraciones, "error hacia atrás η = ${p.f3(eta)} frente a la tolerancia ${p.f3(opciones.tolerancia)}")
    }
}

/**
 * **GMRES(m)** (Saad y Schultz, 1986; Saad, alg. 6.9 y 9.5) para una A cualquiera: el espacio de Krylov se construye con Arnoldi (Gram-Schmidt modificado) y el
 * problema de mínimos cuadrados se resuelve con rotaciones de Givens; se REINICIA cada m pasos (memoria (m + 1)·n). Precondicionamiento por la derecha, así
 * que el residuo del problema mínimo ES el de A·x = b. Sin reinicio (m ≥ n) termina en ≤ n pasos. Con m pequeño puede estancarse: entonces agota las
 * iteraciones y es un fallo, no un resultado.
 */
object Gmres {
    fun resolver(a: Csr, b: DoubleArray, opciones: OpcionesDispersas = OpcionesDispersas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> {
        val prep = preparar(MetodoId.SPARSE_GMRES, "GMRES", a, b, opciones, ctx, simetrica = false, definida = false, precSimetrico = false)
        val p = prep.problema ?: return Resultado.fallo(checkNotNull(prep.error))
        if (p.normaB == 0.0) return p.cero()
        val n = p.n
        val m = minOf(opciones.reinicio, n)
        ctx.reservarCeldas((m + 1).toLong() * n + (m + 1).toLong() * m)
        val x = inicial(p)
        val r = DoubleArray(n)
        val w = DoubleArray(n)
        val z = DoubleArray(n)
        val base = Array(m + 1) { DoubleArray(n) }
        val h = Array(m + 1) { DoubleArray(m) }
        val cs = DoubleArray(m)
        val sn = DoubleArray(m)
        val g = DoubleArray(m + 1)
        var total = 0
        while (true) {
            val eta = p.etaVerdadero(x, r)
            if (eta <= opciones.tolerancia) return p.exito(x, total, eta)
            if (total >= opciones.maxIteraciones) return p.noConverge(x, total, "error hacia atrás η = ${p.f3(eta)} frente a la tolerancia ${p.f3(opciones.tolerancia)} (GMRES($m): si se estanca, pruebe un reinicio mayor)")
            val beta = norma2(r)
            for (i in 0 until n) base[0][i] = r[i] / beta
            java.util.Arrays.fill(g, 0.0)
            g[0] = beta
            val corte = p.umbral(x)
            var j = 0
            while (j < m && total < opciones.maxIteraciones) {
                ctx.punto()
                p.precond.aplicar(base[j], z)
                p.matvec(z, w)
                total++
                for (i in 0..j) {
                    val hij = dot(w, base[i])
                    h[i][j] = hij
                    for (q in 0 until n) w[q] -= hij * base[i][q]
                }
                val hn = norma2(w)
                h[j + 1][j] = hn
                if (hn > 0.0) for (q in 0 until n) base[j + 1][q] = w[q] / hn
                for (i in 0 until j) {
                    val t = cs[i] * h[i][j] + sn[i] * h[i + 1][j]
                    h[i + 1][j] = -sn[i] * h[i][j] + cs[i] * h[i + 1][j]
                    h[i][j] = t
                }
                val den = hypot(h[j][j], h[j + 1][j])
                if (den == 0.0) { cs[j] = 1.0; sn[j] = 0.0 } else { cs[j] = h[j][j] / den; sn[j] = h[j + 1][j] / den }
                h[j][j] = cs[j] * h[j][j] + sn[j] * h[j + 1][j]
                h[j + 1][j] = 0.0
                g[j + 1] = -sn[j] * g[j]
                g[j] = cs[j] * g[j]
                j++
                val estimado = abs(g[j])
                p.traza(total, estimado, x)
                if (estimado <= corte) break
            }
            // y = H⁻¹g (triangular superior) y x += M⁻¹(V·y)
            val y = DoubleArray(j)
            for (i in j - 1 downTo 0) {
                var s = g[i]
                for (q in i + 1 until j) s -= h[i][q] * y[q]
                y[i] = s / h[i][i]
            }
            java.util.Arrays.fill(w, 0.0)
            for (i in 0 until j) for (q in 0 until n) w[q] += y[i] * base[i][q]
            p.precond.aplicar(w, z)
            for (q in 0 until n) x[q] += z[q]
        }
    }
}

/**
 * **BiCGSTAB** (van der Vorst, 1992; Saad, alg. 7.7) para una A cualquiera: dos productos matriz-vector por iteración y memoria de ≈ 8 vectores.
 * Precondicionamiento por la derecha. Puede romperse (ρ = r̂ᵀr ≈ 0, r̂ᵀv ≈ 0 o ω ≈ 0): ruptura tipada. Al cumplirse la tolerancia se recalcula el
 * residuo verdadero y, si no la cumple, se reinicia con él.
 */
object BiCgStab {
    fun resolver(a: Csr, b: DoubleArray, opciones: OpcionesDispersas = OpcionesDispersas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> {
        val prep = preparar(MetodoId.SPARSE_BICGSTAB, "BiCGSTAB", a, b, opciones, ctx, simetrica = false, definida = false, precSimetrico = false)
        val p = prep.problema ?: return Resultado.fallo(checkNotNull(prep.error))
        if (p.normaB == 0.0) return p.cero()
        val n = p.n
        val x = inicial(p)
        val r = DoubleArray(n)
        var eta = p.etaVerdadero(x, r)
        if (eta <= opciones.tolerancia) return p.exito(x, 0, eta)
        val rh = r.copyOf()
        val dir = DoubleArray(n)
        val v = DoubleArray(n)
        val ph = DoubleArray(n)
        val s = DoubleArray(n)
        val sh = DoubleArray(n)
        val t = DoubleArray(n)
        var rho = 1.0
        var alfa = 1.0
        var omega = 1.0
        var reinicios = 0
        val tiny = EPS * EPS
        for (k in 1..opciones.maxIteraciones) {
            ctx.punto()
            val rhoNuevo = dot(rh, r)
            if (abs(rhoNuevo) <= tiny * norma2(rh) * norma2(r)) return p.ruptura(x, k, "ρ = r̂ᵀr ≈ 0 en la iteración $k (el vector de sombra es casi ortogonal al residuo): BiCGSTAB se rompe; pruebe GMRES")
            val beta = (rhoNuevo / rho) * (alfa / omega)
            for (i in 0 until n) dir[i] = r[i] + beta * (dir[i] - omega * v[i])
            p.precond.aplicar(dir, ph)
            p.matvec(ph, v)
            val den = dot(rh, v)
            if (abs(den) <= tiny * norma2(rh) * norma2(v)) return p.ruptura(x, k, "r̂ᵀv ≈ 0 en la iteración $k: BiCGSTAB se rompe; pruebe GMRES")
            alfa = rhoNuevo / den
            for (i in 0 until n) s[i] = r[i] - alfa * v[i]
            var estimado = norma2(s)
            if (estimado <= p.umbral(x)) {
                for (i in 0 until n) x[i] += alfa * ph[i]
                eta = p.etaVerdadero(x, r)
                p.traza(k, p.r2, x)
                if (eta <= opciones.tolerancia) return p.exito(x, k, eta)
                if (++reinicios > 5) return p.noConverge(x, k, "el residuo de la recurrencia y el verdadero (η = ${p.f3(eta)}) se separaron por el redondeo")
                System.arraycopy(r, 0, rh, 0, n)
                java.util.Arrays.fill(dir, 0.0); java.util.Arrays.fill(v, 0.0)
                rho = 1.0; alfa = 1.0; omega = 1.0
                continue
            }
            p.precond.aplicar(s, sh)
            p.matvec(sh, t)
            val tt = dot(t, t)
            if (tt == 0.0) return p.ruptura(x, k, "tᵀt = 0 en la iteración $k: BiCGSTAB se rompe; pruebe GMRES")
            omega = dot(t, s) / tt
            if (abs(omega) <= tiny) return p.ruptura(x, k, "ω ≈ 0 en la iteración $k: BiCGSTAB se estanca; pruebe GMRES")
            for (i in 0 until n) { x[i] += alfa * ph[i] + omega * sh[i]; r[i] = s[i] - omega * t[i] }
            rho = rhoNuevo
            estimado = norma2(r)
            p.traza(k, estimado, x)
            if (estimado <= p.umbral(x)) {
                eta = p.etaVerdadero(x, r)
                if (eta <= opciones.tolerancia) return p.exito(x, k, eta)
                if (++reinicios > 5) return p.noConverge(x, k, "el residuo de la recurrencia y el verdadero (η = ${p.f3(eta)}) se separaron por el redondeo")
                System.arraycopy(r, 0, rh, 0, n)
                java.util.Arrays.fill(dir, 0.0); java.util.Arrays.fill(v, 0.0)
                rho = 1.0; alfa = 1.0; omega = 1.0
            }
        }
        eta = p.etaVerdadero(x, r)
        return p.noConverge(x, opciones.maxIteraciones, "error hacia atrás η = ${p.f3(eta)} frente a la tolerancia ${p.f3(opciones.tolerancia)}")
    }
}
