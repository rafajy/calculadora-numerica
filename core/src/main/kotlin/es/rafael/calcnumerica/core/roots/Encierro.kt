package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/** Entrada común de los métodos con encierro: valida los parámetros y el intervalo y evalúa f en los extremos. */
internal class Intervalo(val a: Double, val b: Double, val fa: Double, val fb: Double) {
    val escala: Double get() = max(abs(fa), abs(fb))
}

internal object Encierros {
    /**
     * Prepara un método con encierro: parámetros válidos, [a0] < [b0] finitos, f finita en los dos extremos y cambio de signo.
     * Devuelve el [Intervalo] o el resultado (éxito si un extremo ya es raíz exacta; fallo si no hay encierro o los datos no valen).
     */
    fun preparar(c: Corrida, a0: Double, b0: Double, p: ParametrosRaiz): Pair<Intervalo?, Resultado<Raiz>?> {
        p.problema()?.let { return null to c.fallo(it) }
        if (!a0.isFinite() || !b0.isFinite()) return null to c.fallo(ErrorNumerico.ParametroInvalido("intervalo", "los extremos deben ser números finitos"))
        if (a0 == b0) return null to c.fallo(ErrorNumerico.ParametroInvalido("intervalo", "a y b deben ser distintos"))
        val a = min(a0, b0)
        val b = max(a0, b0)
        val fa = c.f.en(a)
        val fb = c.f.en(b)
        c.fila(0, a, fa, a, fa, b, fb)
        if (fa == 0.0) return null to c.cerrar(a, CriterioParada.Exacto, 0.0, OrigenError.COTA_ENCIERRO, abs(fb), p.tol(a))
        if (fb == 0.0) return null to c.cerrar(b, CriterioParada.Exacto, 0.0, OrigenError.COTA_ENCIERRO, abs(fa), p.tol(b))
        if ((fa < 0.0) == (fb < 0.0)) {
            return null to c.fallo(ErrorNumerico.SinEncierro(a, b, fa, fb), if (abs(fa) < abs(fb)) a else b)
        }
        return Intervalo(a, b, fa, fb) to null
    }
}

/**
 * **Bisección** (Burden y Faires, *Análisis numérico*, §2.1): se parte el encierro [a, b] por la mitad y se conserva el
 * trozo donde f cambia de signo. Siempre converge si hay cambio de signo, con error ≤ (b−a)/2ᵏ; solo usa el SIGNO de f, así que
 * no depende de su escala. Termina por tolerancia, por f(m) = 0 exacto o cuando a y b son dos números consecutivos.
 *
 * Un cambio de signo en una DISCONTINUIDAD (`1/x`, `tan x`) no es una raíz: la comprobación posterior lo detecta y da un fallo.
 */
object Biseccion {
    fun resolver(f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.BISECCION, ctx, f, listOf("a", "f(a)", "b", "f(b)"))
        return c.proteger {
            val (inicio, listo) = Encierros.preparar(c, a, b, p)
            if (listo != null) return@proteger listo
            var lo = inicio!!.a
            var hi = inicio.b
            var fLo = inicio.fa
            var fHi = inicio.fb
            var k = 0
            while (k < p.maxIter) {
                ctx.punto()
                k++
                val m = 0.5 * lo + 0.5 * hi
                if (m <= lo || m >= hi) { // a y b consecutivos: no se puede partir más
                    return@proteger c.cerrar(m, CriterioParada.PrecisionMaquina, hi - lo, OrigenError.COTA_ENCIERRO, inicio.escala, p.tol(m), extremosEncierro = max(abs(fLo), abs(fHi)))
                }
                val fm = c.f.en(m)
                c.fila(k, m, fm, lo, fLo, hi, fHi)
                if (fm == 0.0) return@proteger c.cerrar(m, CriterioParada.Exacto, 0.0, OrigenError.COTA_ENCIERRO, inicio.escala, p.tol(m), extremosEncierro = max(abs(fLo), abs(fHi)))
                if ((fm < 0.0) == (fLo < 0.0)) { lo = m; fLo = fm } else { hi = m; fHi = fm }
                val x = 0.5 * lo + 0.5 * hi
                val semiancho = 0.5 * (hi - lo)
                if (semiancho <= p.tol(x)) {
                    return@proteger c.cerrar(x, CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel), semiancho, OrigenError.COTA_ENCIERRO, inicio.escala, p.tol(x), pendiente = abs(fHi - fLo) / (hi - lo), extremosEncierro = max(abs(fLo), abs(fHi)))
                }
            }
            c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "el encierro mide ${hi - lo}"), 0.5 * lo + 0.5 * hi)
        }
    }
}

/**
 * **Regula falsi con modificación de Illinois** (Dowell y Jarratt, 1971): falsa posición, pero cuando el mismo extremo se
 * conserva dos veces seguidas se divide por 2 su valor de f. Así no se estanca (la regula falsi clásica converge a un solo lado, muy
 * despacio) y su orden es ≈ 1,442. Siempre mantiene el encierro. Para cuando dos aproximaciones consecutivas coinciden con la tolerancia.
 */
object Illinois {
    fun resolver(f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.ILLINOIS, ctx, f, listOf("a", "f(a)", "b", "f(b)"))
        return c.proteger {
            val (inicio, listo) = Encierros.preparar(c, a, b, p)
            if (listo != null) return@proteger listo
            var lo = inicio!!.a
            var hi = inicio.b
            var fLo = inicio.fa
            var fHi = inicio.fb
            var lado = 0
            var previa = Double.NaN
            var k = 0
            while (k < p.maxIter) {
                ctx.punto()
                k++
                var x = hi - fHi * (hi - lo) / (fHi - fLo)
                if (!(x > lo && x < hi)) x = 0.5 * lo + 0.5 * hi // el redondeo la sacó del encierro
                val fx = c.f.en(x)
                c.fila(k, x, fx, lo, fLo, hi, fHi)
                if (fx == 0.0) return@proteger c.cerrar(x, CriterioParada.Exacto, 0.0, OrigenError.COTA_ENCIERRO, inicio.escala, p.tol(x), extremosEncierro = max(abs(fLo), abs(fHi)))
                if ((fx < 0.0) == (fHi < 0.0)) { // la raíz queda en [lo, x]
                    hi = x
                    fHi = fx
                    if (lado == -1) fLo *= 0.5
                    lado = -1
                } else {
                    lo = x
                    fLo = fx
                    if (lado == 1) fHi *= 0.5
                    lado = 1
                }
                val paso = abs(x - previa)
                val ancho = hi - lo
                if (ancho <= 2.0 * p.tol(x) || (paso <= p.tol(x) && k >= 3)) {
                    return@proteger c.cerrar(x, CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel), if (paso.isNaN()) ancho else minOf(paso, ancho), OrigenError.PASO_SUCESIVO, inicio.escala, p.tol(x), pendiente = abs(inicio.fb - inicio.fa) / (inicio.b - inicio.a), extremosEncierro = max(abs(fLo), abs(fHi)))
                }
                previa = x
            }
            c.fallo(ErrorNumerico.NoConverge(k, p.maxIter), previa)
        }
    }
}

/**
 * **Método de Brent** (Brent, *Algorithms for Minimization without Derivatives*, 1973, cap. 4; versión de *Numerical Recipes* `zbrent`):
 * combina bisección (siempre segura), secante e interpolación cuadrática inversa. Mantiene un encierro [b, c], de modo que converge
 * siempre (como la bisección) y casi siempre con la rapidez de los métodos de interpolación (orden ≈ 1,84). Es el método recomendado
 * por defecto cuando hay un intervalo con cambio de signo y no se conoce la derivada.
 */
object Brent {
    fun resolver(f: FuncionEscalar, a0: Double, b0: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.BRENT, ctx, f, listOf("a", "f(a)", "c", "f(c)"))
        return c.proteger {
            val (inicio, listo) = Encierros.preparar(c, a0, b0, p)
            if (listo != null) return@proteger listo
            var a = inicio!!.a
            var b = inicio.b
            var fa = inicio.fa
            var fb = inicio.fb
            var cc = b
            var fc = fb
            var d = b - a
            var e = d
            var k = 0
            while (k < p.maxIter) {
                ctx.punto()
                k++
                if ((fb > 0.0 && fc > 0.0) || (fb < 0.0 && fc < 0.0)) {
                    cc = a
                    fc = fa
                    d = b - a
                    e = d
                }
                if (abs(fc) < abs(fb)) {
                    a = b; b = cc; cc = a
                    fa = fb; fb = fc; fc = fa
                }
                val tol1 = 2.0 * EPS * abs(b) + 0.5 * p.tol(b)
                val xm = 0.5 * (cc - b)
                if (abs(xm) <= tol1 || fb == 0.0) {
                    val criterio = if (fb == 0.0) CriterioParada.Exacto else CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel)
                    return@proteger c.cerrar(b, criterio, abs(xm) + tol1, OrigenError.COTA_ENCIERRO, inicio.escala, p.tol(b), pendiente = if (cc != b) abs(fc - fb) / abs(cc - b) else 0.0, extremosEncierro = max(abs(fb), abs(fc)))
                }
                if (abs(e) >= tol1 && abs(fa) > abs(fb)) {
                    val s = fb / fa
                    var pp: Double
                    var q: Double
                    if (a == cc) { // secante
                        pp = 2.0 * xm * s
                        q = 1.0 - s
                    } else { // interpolación cuadrática inversa
                        val qq = fa / fc
                        val r = fb / fc
                        pp = s * (2.0 * xm * qq * (qq - r) - (b - a) * (r - 1.0))
                        q = (qq - 1.0) * (r - 1.0) * (s - 1.0)
                    }
                    if (pp > 0.0) q = -q
                    pp = abs(pp)
                    val min1 = 3.0 * xm * q - abs(tol1 * q)
                    val min2 = abs(e * q)
                    if (2.0 * pp < min(min1, min2)) {
                        e = d
                        d = pp / q
                    } else {
                        d = xm
                        e = d
                    }
                } else {
                    d = xm
                    e = d
                }
                a = b
                fa = fb
                b += if (abs(d) > tol1) d else tol1 * sign(xm)
                fb = c.f.en(b)
                c.fila(k, b, fb, a, fa, cc, fc)
            }
            c.fallo(ErrorNumerico.NoConverge(k, p.maxIter), b)
        }
    }
}
