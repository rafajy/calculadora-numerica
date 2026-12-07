package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * **Método automático protegido** (SPEC §4): usa TOMS 748 si puede encerrar la raíz, y si no, Newton/secante AMORTIGUADOS.
 *
 * 1. Con un intervalo [a, b] con cambio de signo: TOMS 748 (siempre converge).
 * 2. Con un punto inicial (o un intervalo sin cambio de signo, cuyo punto medio es el inicial): se BUSCA un encierro expandiendo
 *    alrededor del punto (pasos geométricos de razón 1,6, como `zbrac` de *Numerical Recipes*, hasta 60 evaluaciones) y, si se encuentra, TOMS 748.
 * 3. Si no se halla encierro (raíz de multiplicidad par, tangencial, o ninguna): Newton con derivada numérica y AMORTIGUACIÓN (se
 *    divide el paso por 2 hasta que |f| baje) y, si la derivada se anula, un paso de secante. Si |f| no baja con ningún paso se
 *    detiene con un fallo tipado («posible mínimo local de |f|»).
 *
 * En todos los casos el resultado pasa por la comprobación posterior. Un aviso dice qué camino se siguió.
 */
object Automatico {
    fun resolver(f: FuncionEscalar, a: Double?, b: Double?, x0: Double?, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.RAICES_AUTOMATICO, ctx, f)
        p.problema()?.let { return c.fallo(it) }
        val punto = x0 ?: (if (a != null && b != null) 0.5 * a + 0.5 * b else null)
            ?: return c.fallo(ErrorNumerico.ParametroInvalido("entrada", "hace falta un intervalo [a, b] o un punto inicial x₀"))
        return c.proteger {
            // 1) intervalo dado con cambio de signo
            if (a != null && b != null && a.isFinite() && b.isFinite() && a != b) {
                val lo = min(a, b)
                val hi = max(a, b)
                val fl = c.f.en(lo)
                val fh = c.f.en(hi)
                if (fl == 0.0 || fh == 0.0 || (fl < 0.0) != (fh < 0.0)) {
                    return@proteger etiquetar(Toms748.resolver(f, lo, hi, p, ctx), c, "Hay un cambio de signo en [$lo, $hi]: se usó TOMS 748 (encierro garantizado).", 2L)
                }
            }
            // 2) buscar un encierro alrededor del punto
            var evaluacionesBusqueda = 0L
            val encierro = buscarEncierro(c, punto)
            evaluacionesBusqueda = c.evaluaciones()
            if (encierro != null) {
                val r = Toms748.resolver(f, encierro.first, encierro.second, p, ctx)
                return@proteger etiquetar(r, c, "No había intervalo con cambio de signo: se buscó uno alrededor de x₀ = $punto y se encontró [${encierro.first}, ${encierro.second}]; se usó TOMS 748.", evaluacionesBusqueda)
            }
            // 3) Newton / secante amortiguados
            amortiguado(c, p, punto)
        }
    }

    /** Re-etiqueta el resultado de [Toms748] como del método automático, con un aviso y las evaluaciones de la preparación. */
    private fun etiquetar(r: Resultado<Raiz>, c: Corrida, mensaje: String, extraEvaluaciones: Long): Resultado<Raiz> {
        val aviso = Aviso(CodigoAviso.GENERAL, mensaje)
        return when (r) {
            is Resultado.Exito<Raiz> -> Resultado.exito(
                r.valor, r.criterioParada, MetodoId.RAICES_AUTOMATICO, r.errorEstimado, r.residuo, r.iteraciones, r.evaluaciones + extraEvaluaciones,
                listOf(aviso) + r.avisos, r.comprobacion, r.traza,
            )
            is Resultado.Fallo -> Resultado.fallo(r.error, r.mejorParcial, r.iteraciones, r.evaluaciones + extraEvaluaciones, listOf(aviso) + r.avisos, r.traza)
        }
    }

    /** Expande geométricamente alrededor de [x0] hasta hallar un cambio de signo (máx. 60 evaluaciones). */
    private fun buscarEncierro(c: Corrida, x0: Double): Pair<Double, Double>? {
        var paso = max(abs(x0) * 0.1, 0.1)
        var izq = x0
        var der = x0
        var fIzq = c.f.en(izq)
        var fDer = fIzq
        if (fIzq == 0.0) return izq to izq.let { Math.nextUp(it) } // raíz exacta en x0: encierro mínimo
        var evaluaciones = 1
        while (evaluaciones < 60) {
            c.ctx.punto()
            val nuevaIzq = izq - paso
            val nuevaDer = der + paso
            val fNuevaIzq = intentar(c, nuevaIzq)
            val fNuevaDer = intentar(c, nuevaDer)
            evaluaciones += 2
            if (fNuevaIzq != null && (fNuevaIzq < 0.0) != (fIzq < 0.0)) return nuevaIzq to izq
            if (fNuevaDer != null && (fNuevaDer < 0.0) != (fDer < 0.0)) return der to nuevaDer
            if (fNuevaIzq != null && fNuevaDer != null && (fNuevaIzq < 0.0) != (fNuevaDer < 0.0)) return nuevaIzq to nuevaDer
            if (fNuevaIzq != null) { izq = nuevaIzq; fIzq = fNuevaIzq }
            if (fNuevaDer != null) { der = nuevaDer; fDer = fNuevaDer }
            paso *= 1.6
        }
        return null
    }

    /** f(x), o `null` si no está definida allí (la búsqueda sigue por otro lado). */
    private fun intentar(c: Corrida, x: Double): Double? = try {
        c.f.en(x)
    } catch (e: FuncionIndefinida) {
        null
    }

    private fun amortiguado(c: Corrida, p: ParametrosRaiz, x0: Double): Resultado<Raiz> {
        var x = x0
        var fx = c.f.en(x)
        c.fila(0, x, fx)
        c.avisos.add(Aviso(CodigoAviso.GENERAL, "No se encontró un encierro: se usaron Newton (derivada numérica) y secante AMORTIGUADOS desde x₀ = $x0. El resultado es una raíz local verificada; puede haber otras."))
        if (fx == 0.0) return c.cerrar(x, CriterioParada.Exacto, 0.0, OrigenError.PASO_SUCESIVO, abs(fx), p.tol(x))
        var xPrevio = Double.NaN
        var fPrevio = Double.NaN
        var k = 0
        var pendiente = 0.0
        while (k < p.maxIter) {
            c.ctx.punto()
            k++
            var d = try {
                DerivadasNumericas.primera(c.f, x)
            } catch (e: FuncionIndefinida) {
                Double.NaN // a un lado no está definida: se prueba la secante
            }
            if (!d.isFinite() || d == 0.0) {
                d = if (xPrevio.isFinite() && xPrevio != x) (fx - fPrevio) / (x - xPrevio) else Double.NaN
            }
            if (!d.isFinite() || d == 0.0) return c.fallo(ErrorNumerico.RupturaMetodo("la pendiente de f es 0 o no existe cerca de x = $x: no se puede avanzar sin encierro"), x)
            pendiente = abs(d)
            val dx = fx / d
            var lambda = 1.0
            var aceptado = false
            var xn = x
            var fn = fx
            repeat(30) {
                if (!aceptado) {
                    xn = x - lambda * dx
                    val v = if (xn.isFinite()) intentar(c, xn) else null
                    if (v != null && abs(v) < abs(fx)) {
                        fn = v
                        aceptado = true
                    } else {
                        lambda *= 0.5
                    }
                }
            }
            if (!aceptado) {
                return c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "ningún paso reduce |f|: x = $x parece un mínimo local de |f| que no es una raíz"), x)
            }
            val paso = abs(xn - x)
            c.fila(k, xn, fn)
            xPrevio = x
            fPrevio = fx
            x = xn
            fx = fn
            if (fx == 0.0) return c.cerrar(x, CriterioParada.Exacto, paso, OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(x), pendiente)
            if (paso <= p.tol(x) && lambda == 1.0 || paso <= 0.1 * p.tol(x)) {
                return c.cerrar(x, CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel), paso, OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(x), pendiente)
            }
        }
        return c.fallo(ErrorNumerico.NoConverge(k, p.maxIter), x)
    }
}
