package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * **TOMS 748** (Alefeld, Potra y Shi, «Algorithm 748: Enclosing zeros of continuous functions», ACM TOMS 21(3), 1995, algoritmo 4.2
 * con n = 2): método con encierro que alterna interpolaciones cuadráticas y CÚBICAS inversas con un paso de secante doble y una
 * bisección de seguridad cuando el encierro no se reduce a la mitad. Su orden de convergencia asintótico es 1 + √2 ≈ 2,41 por
 * evaluación y necesita menos evaluaciones que Brent en la batería del artículo, manteniendo siempre el encierro.
 *
 * Es uno de los «métodos especializados» (nivel avanzado, PLAN.md). Cuenta como iteración cada evaluación de f dentro del bucle.
 */
object Toms748 {
    fun resolver(f: FuncionEscalar, a0: Double, b0: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.TOMS748, ctx, f, listOf("a", "f(a)", "b", "f(b)"))
        return c.proteger {
            val (inicio, listo) = Encierros.preparar(c, a0, b0, p)
            if (listo != null) return@proteger listo
            val escala = inicio!!.escala
            var a = inicio.a
            var b = inicio.b
            var fa = inicio.fa
            var fb = inicio.fb
            var d = 0.0
            var fd = FICTICIO
            var e = FICTICIO
            var fe = FICTICIO
            var k = 0

            fun convergido(): Boolean {
                val referencia = if (a < 0.0 && b > 0.0) 0.0 else min(abs(a), abs(b))
                return b - a <= p.tolAbs + p.tolRel * referencia
            }

            /** Evalúa f en [punto] (ajustado para no pegarse a un extremo) y se queda con el subintervalo con cambio de signo. */
            fun encerrar(punto: Double) {
                ctx.punto()
                var cc = punto
                val tol = EPS * 2.0
                if (b - a < 2.0 * tol * a) {
                    cc = a + (b - a) / 2.0
                } else if (cc <= a + abs(a) * tol) {
                    cc = a + abs(a) * tol
                } else if (cc >= b - abs(b) * tol) {
                    cc = b - abs(b) * tol
                }
                val fc = c.f.en(cc)
                k++
                if (fc == 0.0) {
                    a = cc
                    fa = 0.0
                    d = 0.0
                    fd = 0.0
                } else if ((fa < 0.0) != (fc < 0.0)) { // f(a) y f(c) de signos distintos: la raíz queda en [a, c]
                    d = b
                    fd = fb
                    b = cc
                    fb = fc
                } else {
                    d = a
                    fd = fa
                    a = cc
                    fa = fc
                }
                val mejor = if (abs(fa) <= abs(fb)) a else b
                c.fila(k, mejor, if (abs(fa) <= abs(fb)) fa else fb, a, fa, b, fb)
            }

            fun cierre(): Resultado<Raiz> {
                val x = if (fa == 0.0) a else if (abs(fa) <= abs(fb)) a else b
                val criterio = if (fa == 0.0) CriterioParada.Exacto else CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel)
                return c.cerrar(x, criterio, b - a, OrigenError.COTA_ENCIERRO, escala, p.tol(x), pendiente = abs(fb - fa) / max(b - a, Double.MIN_VALUE), extremosEncierro = max(abs(fa), abs(fb)))
            }

            if (fa != 0.0) {
                // primer paso: secante
                encerrar(secante(a, b, fa, fb))
                if (k < p.maxIter && fa != 0.0 && !convergido()) {
                    // segundo paso: interpolación cuadrática
                    val cc = cuadratica(a, b, d, fa, fb, fd, 2)
                    e = d
                    fe = fd
                    encerrar(cc)
                }
            }
            while (k < p.maxIter && fa != 0.0 && !convergido()) {
                val a0m = a
                val b0m = b
                // a partir del tercer paso: cúbica si las cuatro ordenadas son distintas; si no, cuadrática
                val diferenciaMinima = Double.MIN_VALUE * 32.0 * 4.5035996273704960E15 // ≈ el menor normal ×32
                fun degenerado() = abs(fa - fb) < diferenciaMinima || abs(fa - fd) < diferenciaMinima || abs(fa - fe) < diferenciaMinima ||
                    abs(fb - fd) < diferenciaMinima || abs(fb - fe) < diferenciaMinima || abs(fd - fe) < diferenciaMinima
                var cc = if (degenerado()) cuadratica(a, b, d, fa, fb, fd, 2) else cubica(a, b, d, e, fa, fb, fd, fe)
                e = d
                fe = fd
                encerrar(cc)
                if (k >= p.maxIter || fa == 0.0 || convergido()) break
                cc = if (degenerado()) cuadratica(a, b, d, fa, fb, fd, 3) else cubica(a, b, d, e, fa, fb, fd, fe)
                encerrar(cc)
                if (k >= p.maxIter || fa == 0.0 || convergido()) break
                // paso de secante de longitud doble
                val (u, fu) = if (abs(fa) < abs(fb)) a to fa else b to fb
                cc = u - 2.0 * (fu / (fb - fa)) * (b - a)
                if (abs(cc - u) > (b - a) / 2.0) cc = a + (b - a) / 2.0
                e = d
                fe = fd
                encerrar(cc)
                if (k >= p.maxIter || fa == 0.0 || convergido()) break
                // si el encierro no se ha reducido a la mitad, una bisección
                if (b - a < MU * (b0m - a0m)) continue
                e = d
                fe = fd
                encerrar(a + (b - a) / 2.0)
            }
            if (fa == 0.0 || convergido()) cierre() else c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "el encierro mide ${b - a}"), if (abs(fa) <= abs(fb)) a else b)
        }
    }

    private const val FICTICIO = 1e5
    private const val MU = 0.5

    /** num / denom sin desbordar; si desbordaría, [r]. */
    private fun divisionSegura(num: Double, denom: Double, r: Double): Double {
        if (abs(denom) < 1.0 && abs(denom * Double.MAX_VALUE) <= abs(num)) return r
        return num / denom
    }

    /** Secante en [a, b]; una bisección si cae demasiado cerca de un extremo. */
    private fun secante(a: Double, b: Double, fa: Double, fb: Double): Double {
        val tol = EPS * 5.0
        val c = a - (fa / (fb - fa)) * (b - a)
        return if (c <= a + abs(a) * tol || c >= b - abs(b) * tol) (a + b) / 2.0 else c
    }

    /** Interpolación cuadrática de f por a, b y d (d fuera de [a, b]) con [pasos] pasos de Newton; secante si falla. */
    private fun cuadratica(a: Double, b: Double, d: Double, fa: Double, fb: Double, fd: Double, pasos: Int): Double {
        val bb = divisionSegura(fb - fa, b - a, Double.MAX_VALUE)
        var aa = divisionSegura(fd - fb, d - b, Double.MAX_VALUE)
        aa = divisionSegura(aa - bb, d - a, 0.0)
        if (aa == 0.0) return secante(a, b, fa, fb)
        var c = if (sign(aa) * sign(fa) > 0.0) a else b
        for (i in 1..pasos) {
            c -= divisionSegura(fa + (bb + aa * (c - b)) * (c - a), bb + aa * (2.0 * c - a - b), 1.0 + c - a)
        }
        return if (c <= a || c >= b) secante(a, b, fa, fb) else c
    }

    /** Interpolación cúbica INVERSA de f por a, b, d y e (d y e fuera de [a, b]); cuadrática si cae fuera del encierro. */
    private fun cubica(a: Double, b: Double, d: Double, e: Double, fa: Double, fb: Double, fd: Double, fe: Double): Double {
        val q11 = (d - e) * fd / (fe - fd)
        val q21 = (b - d) * fb / (fd - fb)
        val q31 = (a - b) * fa / (fb - fa)
        val d21 = (b - d) * fd / (fd - fb)
        val d31 = (a - b) * fb / (fb - fa)
        val q22 = (d21 - q11) * fb / (fe - fb)
        val q32 = (d31 - q21) * fa / (fd - fa)
        val d32 = (d31 - q21) * fd / (fd - fa)
        val q33 = (d32 - q22) * fa / (fe - fa)
        val c = q31 + q32 + q33 + a
        return if (c <= a || c >= b) cuadratica(a, b, d, fa, fb, fd, 3) else c
    }
}
