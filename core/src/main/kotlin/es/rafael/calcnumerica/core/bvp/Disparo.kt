package es.rafael.calcnumerica.core.bvp

import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import kotlin.math.abs
import kotlin.math.max

/**
 * **Método de disparo** para y″ = g(t, y, y′) en [a, b] (SPEC §14; Burden y Faires, §11.1-11.2; Ascher, Mattheij y Russell, *Numerical Solution
 * of BVPs for ODEs*, §4.1): el extremo a deja libre un parámetro s —y′(a) si la condición en a es de Dirichlet, y(a) si es de Neumann o Robin
 * (y entonces y′(a) = (γ − cy·s)/cd)—; se integra el problema de valor inicial con Dormand-Prince y se ajusta s con la **secante** hasta que
 * se cumple la condición en b, F(s) = cy·y(b) + cd·y′(b) − γ = 0. En un problema lineal F es afín en s y bastan dos disparos; si F no depende
 * de s, el problema es incompatible (F ≠ 0) o no tiene solución única (F = 0). Si el PVI explota con un s, se retrocede hacia el anterior.
 */
object Disparo {
    fun resolver(
        sistema: SistemaEdo,
        problema: ProblemaContorno,
        n: Int,
        evaluarEn: DoubleArray = DoubleArray(0),
        estimacion: Double? = null,
        rtol: Double = 1e-10,
        maxIteraciones: Int = 50,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SolucionContorno> {
        problema.problema()?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("problema", it)) }
        if (sistema.dimension != 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ecuación", "el disparo resuelve una ecuación de segundo orden y″ = g(t, y, y′)"))
        if (n !in 2..20_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("subintervalos", "N debe estar entre 2 y 20000"))
        if (!(rtol >= 1e-14 && rtol < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 1e-14 y 1"))
        evaluarEn.firstOrNull { !(it >= problema.a && it <= problema.b) }?.let {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "t = ${FormulaLegible.corto(it)} está fuera de [a, b]"))
        }
        val ca = problema.izquierda
        val cb = problema.derecha
        val libreDerivada = ca.cd == 0.0
        val nombre = if (libreDerivada) "y′(a)" else "y(a)"
        fun inicial(s: Double) = if (libreDerivada) doubleArrayOf(ca.gamma / ca.cy, s) else doubleArrayOf(s, (ca.gamma - ca.cy * s) / ca.cd)
        var evaluaciones = 0L
        var ultimoError: ErrorNumerico? = null

        /** F(s) y su escala, o `null` si el PVI falla con ese s. */
        fun disparar(s: Double): Pair<Double, Double>? {
            val r = Integrador.resolver(MetodoId.EDO_RK45, sistema, problema.a, problema.b, inicial(s), OpcionesEdo(rtol = rtol, puntosSalida = 2, comprobar = false), ctx)
            evaluaciones += r.evaluaciones
            return when (r) {
                is Resultado.Exito -> {
                    val f = r.valor.final()
                    (cb.cy * f[0] + cb.cd * f[1] - cb.gamma) to (abs(cb.cy * f[0]) + abs(cb.cd * f[1]) + abs(cb.gamma))
                }
                is Resultado.Fallo -> { ultimoError = r.error; null }
            }
        }

        var s0 = estimacion ?: 0.0
        var d0 = disparar(s0) ?: return Resultado.fallo(ultimoError ?: ErrorNumerico.ResultadoNoFinito("el problema de valor inicial no se puede integrar"), evaluaciones = evaluaciones)
        var s1 = s0 + 0.1 * max(1.0, abs(s0))
        var iter = 0
        var convergido: Double? = null
        var residuo = abs(d0.first)
        var escalaF = d0.second
        while (convergido == null) {
            if (++iter > maxIteraciones) {
                return Resultado.fallo(ErrorNumerico.NoConverge(maxIteraciones, maxIteraciones, "la secante del disparo no ajusta el parámetro $nombre"), Valor.Escalar(s0), maxIteraciones, evaluaciones)
            }
            ctx.punto()
            var d1 = disparar(s1)
            var retrocesos = 0
            while (d1 == null && retrocesos < 30) { // el PVI explota con s₁: se acerca a s₀
                s1 = 0.5 * (s0 + s1)
                d1 = disparar(s1)
                retrocesos++
            }
            if (d1 == null) return Resultado.fallo(ultimoError ?: ErrorNumerico.ResultadoNoFinito("el problema de valor inicial no se puede integrar"), Valor.Escalar(s0), iter, evaluaciones)
            val (f1, e1) = d1
            escalaF = max(escalaF, e1)
            residuo = abs(f1)
            // primero, si F depende de s (aunque el primer disparo ya cumpliera la condición: con Neumann-Neumann la cumplen todos)
            if (abs(f1 - d0.first) <= 1e-12 * max(escalaF, Double.MIN_VALUE)) {
                // F no depende de s (problema lineal singular): incompatible o sin unicidad
                return Resultado.fallo(
                    if (abs(f1) <= 1e-8 * max(escalaF, Double.MIN_VALUE)) ErrorNumerico.SinUnicidad("la condición en b se cumple con cualquier $nombre: hay infinitas soluciones")
                    else ErrorNumerico.ProblemaIncompatible("la condición en b no depende de $nombre y no se cumple con ninguno (falta ${FormulaLegible.corto(f1)}): el problema no tiene solución"),
                    evaluaciones = evaluaciones,
                )
            }
            if (abs(f1) <= 1e-11 * max(escalaF, Double.MIN_VALUE)) { convergido = s1; break }
            if (abs(d0.first) <= 1e-11 * max(escalaF, Double.MIN_VALUE)) { convergido = s0; residuo = abs(d0.first); break }
            val pendiente = (f1 - d0.first) / (s1 - s0)
            val s2 = s1 - f1 / pendiente
            s0 = s1
            d0 = d1
            s1 = s2
            if (abs(s1 - s0) <= 1e-13 * (1 + abs(s1))) {
                val d2 = disparar(s1)
                if (d2 != null) { residuo = abs(d2.first); convergido = s1 }
            }
        }
        val s = checkNotNull(convergido)
        val final = Integrador.resolver(MetodoId.EDO_RK45, sistema, problema.a, problema.b, inicial(s), OpcionesEdo(rtol = rtol, puntosSalida = n + 1, comprobar = false), ctx)
        evaluaciones += final.evaluaciones
        if (final !is Resultado.Exito) return Resultado.fallo((final as Resultado.Fallo).error, Valor.Escalar(s), iter, evaluaciones)
        val sol = final.valor
        val t = sol.t
        val y = DoubleArray(t.size) { sol.y[it][0] }
        val dy = DoubleArray(t.size) { sol.y[it][1] }
        val d2y = DoubleArray(t.size) { k -> DoubleArray(2).also { sistema.campo.evaluar(t[k], sol.y[k], it) }[1] }
        val provisional = SolucionContorno(MetodoId.BVP_DISPARO, t, y, dy, d2y, DoubleArray(0), DoubleArray(0))
        val f = provisional.comoTabulada()
        val resultado = SolucionContorno(MetodoId.BVP_DISPARO, t, y, dy, d2y, evaluarEn, DoubleArray(evaluarEn.size) { f.evaluar(evaluarEn[it]) ?: Double.NaN }, s, nombre, iter)
        // error estimado: el mismo disparo con una tolerancia 10 veces menor
        var errorEstimado: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        if (rtol / 10 >= 1e-15) {
            val fino = Integrador.resolver(MetodoId.EDO_RK45, sistema, problema.a, problema.b, inicial(s), OpcionesEdo(rtol = rtol / 10, puntosSalida = n + 1, comprobar = false), ctx)
            evaluaciones += fino.evaluaciones
            if (fino is Resultado.Exito) {
                var dif = 0.0
                var esc = 0.0
                for (k in t.indices) { dif = max(dif, abs(y[k] - fino.valor.y[k][0])); esc = max(esc, abs(y[k])) }
                val relativo = if (esc > 0) dif / esc else null
                errorEstimado = ErrorEstimado(dif, relativo, OrigenError.DIFERENCIA_ENTRE_MALLAS)
                comprobacion = Comprobacion("repetir el disparo con una tolerancia 10 veces menor", (relativo ?: dif) <= max(1000 * rtol, 1e-12), relativo ?: dif)
            }
        }
        return Resultado.exito(
            resultado, CriterioParada.ToleranciaRelativa(rtol), MetodoId.BVP_DISPARO,
            errorEstimado = errorEstimado,
            residuo = Residuo(residuo, max(escalaF, Double.MIN_VALUE), "|cy·y(b) + cd·y′(b) − γ| de la condición en b"),
            iteraciones = iter, evaluaciones = evaluaciones, comprobacion = comprobacion,
        )
    }
}
