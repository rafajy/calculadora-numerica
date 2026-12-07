package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.formato.formatearRaiz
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
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** El mínimo hallado: el punto [x] y el valor de la función [fx] en él. */
class Minimo(val x: Double, val fx: Double) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("x del mínimo", Valor.Escalar(x)), Salida("f(mínimo)", Valor.Escalar(fx)))
    override fun toString() = "Minimo(x=$x, f(x)=$fx)"
}

/**
 * Tolerancias de x de un mínimo 1D (como [es.rafael.calcnumerica.core.roots.ParametrosRaiz]): se para cuando el encierro mide
 * `≤ 2·(tolAbs + tolRel·|x|)`. Un mínimo no se puede localizar mejor que ≈ √ε·|x| (cerca del mínimo f es plana: f(x) = f(x*) hasta
 * redondeo, Brent 1973, §5.2), así que una tolerancia relativa menor se eleva a ese límite y se avisa.
 */
data class ParametrosMinimo(val tolAbs: Double = 1e-12, val tolRel: Double = 1e-8, val maxIter: Int = 200) {
    fun tol(x: Double): Double = tolAbs + max(tolRel, RAIZ_EPS) * abs(x)

    fun problema(): ErrorNumerico.ParametroInvalido? = when {
        !tolAbs.isFinite() || tolAbs < 0.0 -> ErrorNumerico.ParametroInvalido("tolerancia absoluta", "debe ser un número no negativo")
        !tolRel.isFinite() || tolRel < 0.0 -> ErrorNumerico.ParametroInvalido("tolerancia relativa", "debe ser un número no negativo")
        tolAbs == 0.0 && tolRel == 0.0 -> ErrorNumerico.ParametroInvalido("tolerancias", "no pueden ser las dos 0")
        maxIter !in 1..100_000 -> ErrorNumerico.ParametroInvalido("máximo de iteraciones", "debe estar entre 1 y 100000")
        else -> null
    }

    /** La misma con la tolerancia absoluta acotada a 1e-10 veces el ancho del intervalo: así vale con x de 1e-8 igual que con x de 1e8. */
    fun paraIntervalo(a: Double, b: Double): ParametrosMinimo = copy(tolAbs = min(tolAbs, 1e-10 * abs(b - a)))

    /** Si la tolerancia relativa pedida es menor que el límite √ε y se ha elevado a él. */
    val relativaElevada: Boolean get() = tolRel < RAIZ_EPS

    companion object {
        const val RAIZ_EPS = 1.4901161193847656E-8 // √ε
    }
}

/** Lo común a los dos motores: validar, contar evaluaciones y cerrar con avisos y comprobación posterior. */
internal object CierreMinimo {
    fun validar(a: Double, b: Double, p: ParametrosMinimo): ErrorNumerico? = when {
        !a.isFinite() || !b.isFinite() || a == b -> ErrorNumerico.ParametroInvalido("intervalo", "hace falta un intervalo [a, b] finito con a ≠ b")
        else -> p.problema()
    }

    fun cerrar(
        metodo: MetodoId,
        f: FuncionContada,
        a: Double,
        b: Double,
        x: Double,
        fx: Double,
        lo: Double,
        hi: Double,
        iteraciones: Int,
        p: ParametrosMinimo,
        ctx: ContextoCalculo,
    ): Resultado<Minimo> {
        val tolX = p.tol(x)
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "Mínimo local candidato: se supone que f es unimodal en [a, b]; no se afirma que sea el mínimo global."))
        if (x - a <= 4.0 * tolX || b - x <= 4.0 * tolX) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "El mínimo está en el borde del intervalo: puede que no sea un mínimo interior (prueba con un intervalo más ancho)."))
        }
        if (p.relativaElevada) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La tolerancia relativa pedida (${p.tolRel}) es menor que √ε ≈ 1,5e-8: un mínimo no se puede localizar mejor, se usó √ε."))
        }
        // comprobación posterior: f en el mínimo no supera a f a ambos lados, a una distancia mayor que la tolerancia
        val delta = max(8.0 * tolX, 1e-6 * (b - a))
        var peor = 0.0
        try {
            if (x - delta >= a) peor = max(peor, fx - f.en(x - delta))
            if (x + delta <= b) peor = max(peor, fx - f.en(x + delta))
        } catch (e: FuncionIndefinida) {
            // un vecino sin definir no invalida el mínimo: simplemente no se contrasta por ese lado
        }
        val ruido = 8.0 * 2.220446049250313E-16 * max(abs(fx), 1e-300)
        val superada = peor <= ruido
        val comprobacion = Comprobacion("f(x ± δ) no es menor que f en el mínimo (δ = ${"%.3g".formatearRaiz(delta)})", superada, max(peor, 0.0))
        return Resultado.exito(
            Minimo(x, fx),
            CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
            metodo,
            errorEstimado = ErrorEstimado(max(x - lo, hi - x), null, OrigenError.COTA_ENCIERRO),
            iteraciones = iteraciones,
            evaluaciones = ctx.evaluaciones,
            avisos = avisos,
            comprobacion = comprobacion,
        )
    }

    fun fallo(e: FuncionIndefinida, iteraciones: Int, ctx: ContextoCalculo): Resultado<Minimo> =
        Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.x, "f no es un número real finito en ese punto del intervalo"), iteraciones = iteraciones, evaluaciones = ctx.evaluaciones)
}

/**
 * **Sección áurea** (Kiefer, «Sequential minimax search for a maximum», 1953; Press et al., *Numerical Recipes*, §10.2): minimiza una función
 * unimodal en [a, b] sin derivadas. Cada paso descarta una fracción 1 − 1/φ ≈ 38,2 % del encierro con UNA evaluación nueva: ≈ 0,618 por
 * evaluación (convergencia lineal, la más lenta pero la más robusta). Los extremos no se evalúan: un mínimo en el borde se acerca a él sin llegar.
 */
object SeccionAurea {
    private val INV_PHI = (sqrt(5.0) - 1.0) / 2.0

    fun minimizar(f: FuncionEscalar, a0: Double, b0: Double, pedidos: ParametrosMinimo = ParametrosMinimo(), ctx: ContextoCalculo): Resultado<Minimo> {
        CierreMinimo.validar(a0, b0, pedidos)?.let { return Resultado.fallo(it) }
        val a = min(a0, b0)
        val b = max(a0, b0)
        val p = pedidos.paraIntervalo(a, b)
        val fc = FuncionContada(f, ctx)
        var iter = 0
        try {
            var lo = a
            var hi = b
            var c = hi - INV_PHI * (hi - lo)
            var d = lo + INV_PHI * (hi - lo)
            var fcv = fc.en(c)
            var fdv = fc.en(d)
            while (true) {
                ctx.punto()
                val x = if (fcv < fdv) c else d
                if (hi - lo <= 2.0 * p.tol(x)) {
                    val xm = if (fcv < fdv) c else d
                    return CierreMinimo.cerrar(MetodoId.OPT_SECCION_AUREA, fc, a, b, xm, if (fcv < fdv) fcv else fdv, lo, hi, iter, p, ctx)
                }
                if (iter >= p.maxIter) {
                    return Resultado.fallo(ErrorNumerico.NoConverge(iter, p.maxIter, "el encierro mide ${hi - lo}"), Valor.Escalar(x), iter, ctx.evaluaciones)
                }
                iter++
                if (fcv < fdv) {
                    hi = d
                    d = c
                    fdv = fcv
                    c = hi - INV_PHI * (hi - lo)
                    fcv = fc.en(c)
                } else {
                    lo = c
                    c = d
                    fcv = fdv
                    d = lo + INV_PHI * (hi - lo)
                    fdv = fc.en(d)
                }
            }
        } catch (e: FuncionIndefinida) {
            return CierreMinimo.fallo(e, iter, ctx)
        }
    }
}

/**
 * **Brent** (Brent, *Algorithms for Minimization without Derivatives*, 1973, cap. 5, `localmin`): combina interpolación parabólica por los tres
 * mejores puntos con pasos de sección áurea cuando la parábola no es aceptable (cae fuera del encierro, es demasiado larga o demasiado corta).
 * Converge superlinealmente en funciones suaves y nunca peor que ≈ 2× la sección áurea.
 */
object BrentMin {
    private const val C = 0.3819660112501051 // 1 − 1/φ

    fun minimizar(f: FuncionEscalar, a0: Double, b0: Double, pedidos: ParametrosMinimo = ParametrosMinimo(), ctx: ContextoCalculo): Resultado<Minimo> {
        CierreMinimo.validar(a0, b0, pedidos)?.let { return Resultado.fallo(it) }
        val a0o = min(a0, b0)
        val b0o = max(a0, b0)
        val p = pedidos.paraIntervalo(a0o, b0o)
        val fc = FuncionContada(f, ctx)
        var iter = 0
        try {
            var a = a0o
            var b = b0o
            var v = a + C * (b - a)
            var w = v
            var x = v
            var e = 0.0
            var d = 0.0
            var fx = fc.en(x)
            var fv = fx
            var fw = fx
            while (true) {
                ctx.punto()
                val xm = 0.5 * (a + b)
                val tol1 = p.tolRel.coerceAtLeast(ParametrosMinimo.RAIZ_EPS) * abs(x) + p.tolAbs / 3.0
                val tol2 = 2.0 * tol1
                if (abs(x - xm) <= tol2 - 0.5 * (b - a)) return CierreMinimo.cerrar(MetodoId.OPT_BRENT_1D, fc, a0o, b0o, x, fx, a, b, iter, p, ctx)
                if (iter >= p.maxIter) return Resultado.fallo(ErrorNumerico.NoConverge(iter, p.maxIter, "el encierro mide ${b - a}"), Valor.Escalar(x), iter, ctx.evaluaciones)
                iter++
                var parabola = false
                if (abs(e) > tol1) {
                    var r = (x - w) * (fx - fv)
                    var q = (x - v) * (fx - fw)
                    var pp = (x - v) * q - (x - w) * r
                    q = 2.0 * (q - r)
                    if (q > 0.0) pp = -pp
                    q = abs(q)
                    r = e
                    e = d
                    if (abs(pp) < abs(0.5 * q * r) && pp > q * (a - x) && pp < q * (b - x)) {
                        d = pp / q
                        val u = x + d
                        if (u - a < tol2 || b - u < tol2) d = if (xm >= x) tol1 else -tol1
                        parabola = true
                    }
                }
                if (!parabola) {
                    e = if (x >= xm) a - x else b - x
                    d = C * e
                }
                val u = if (abs(d) >= tol1) x + d else x + (if (d >= 0.0) tol1 else -tol1)
                val fu = fc.en(u)
                if (fu <= fx) {
                    if (u >= x) a = x else b = x
                    v = w; fv = fw
                    w = x; fw = fx
                    x = u; fx = fu
                } else {
                    if (u < x) a = u else b = u
                    if (fu <= fw || w == x) {
                        v = w; fv = fw
                        w = u; fw = fu
                    } else if (fu <= fv || v == x || v == w) {
                        v = u; fv = fu
                    }
                }
            }
        } catch (ex: FuncionIndefinida) {
            return CierreMinimo.fallo(ex, iter, ctx)
        }
    }
}
