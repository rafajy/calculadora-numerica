package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * **Romberg** (SPEC §6): el trapecio con n = 1, 2, 4, … 2ᵏ subintervalos (cada nivel reutiliza los nodos del anterior y solo evalúa los puntos medios
 * nuevos) y la extrapolación de Richardson sobre el desarrollo de Euler–Maclaurin `T(h) = I + c₂h² + c₄h⁴ + …`:
 *
 *     R(k, 0) = T(2ᵏ),    R(k, j) = R(k, j−1) + (R(k, j−1) − R(k−1, j−1)) / (4ʲ − 1)
 *
 * Referencia: Romberg, «Vereinfachte numerische Integration», *Det Kongelige Norske Videnskabers Selskab Forhandlinger* 28, 1955; Bauer, Rutishauser y
 * Stiefel, 1963.
 *
 * **El peligro del aliasing.** Se da por convergido cuando la diagonal R(k,k) cambia menos que la tolerancia entre dos niveles. Pero si el integrando
 * oscila más rápido que la malla, los trapecios sucesivos pueden VALER LO MISMO por casualidad (∫₀¹ cos(2π·8x) dx = 0, y sin embargo T(1) = T(2) = T(4) = T(8) = 1):
 * la tabla «converge» a un valor equivocado con diferencia 0. Por eso, antes de aceptar la convergencia, se contrasta el valor con una regla INDEPENDIENTE
 * que no comparte sus nodos: Gauss-Legendre de 5 puntos con un número PRIMO de paneles (≈ n/2); si discrepa, se sigue refinando (y se avisa). Si con los niveles
 * permitidos nunca coincide, es un fallo `NoConverge`, no un resultado.
 */
object Romberg {
    private const val NIVEL_MINIMO = 3

    fun integrar(f: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> {
        p.problema()?.let { return Resultado.fallo(it) }
        val (limites, error) = ordenarLimites(a, b)
        if (limites == null) return Resultado.fallo(error!!)
        if (limites.longitud == 0.0) return Resultado.exito(Integral(0.0), CriterioParada.Exacto, MetodoId.INTEG_ROMBERG)
        val inicio = ctx.evaluaciones
        val c = FuncionContada(f, ctx)
        try {
            val x0 = limites.a
            val x1 = limites.b
            val longitud = limites.longitud
            val maxK = p.niveles
            val r = Array(maxK + 1) { DoubleArray(maxK + 1) { Double.NaN } }
            val fa = c.en(x0)
            val fb = c.en(x1)
            var trapecio = 0.5 * longitud * (fa + fb)
            var trapecioAbs = 0.5 * longitud * (abs(fa) + abs(fb))
            r[0][0] = trapecio
            val avisos = ArrayList<Aviso>()
            var aliasingVisto = false
            var nivelAliasing = 0
            var k = 0
            var aceptado = false
            var escala = trapecioAbs
            while (k < maxK) {
                ctx.punto()
                k++
                val n = 1 shl k
                val h = longitud / n
                val suma = AcumuladorNeumaier()
                val sumaAbs = AcumuladorNeumaier()
                for (i in 1..n / 2) {
                    ctx.punto()
                    val fx = c.en(x0 + (2 * i - 1) * h)
                    suma.sumar(fx)
                    sumaAbs.sumar(abs(fx))
                }
                trapecio = 0.5 * trapecio + h * suma.total()
                trapecioAbs = 0.5 * trapecioAbs + h * sumaAbs.total()
                escala = trapecioAbs
                r[k][0] = trapecio
                for (j in 1..k) r[k][j] = r[k][j - 1] + (r[k][j - 1] - r[k - 1][j - 1]) / (4.0.pow(j) - 1.0)
                val diferencia = abs(r[k][k] - r[k - 1][k - 1])
                val tol = tolerancia(p, r[k][k], escala)
                if (k >= NIVEL_MINIMO && diferencia <= tol) {
                    // contraste independiente: Gauss-Legendre de 5 puntos con un primo de paneles ≈ n/2, que no comparte nodos con los trapecios
                    val paneles = primoHasta(max(3, n / 2))
                    val testigo = GaussLegendre5.integrar(c, x0, x1, paneles, ctx).valor
                    if (abs(testigo - r[k][k]) <= max(10.0 * tol, 1e-7 * escala)) {
                        aceptado = true
                        break
                    }
                    if (!aliasingVisto) nivelAliasing = k
                    aliasingVisto = true
                }
            }
            val filas = (0..k).map { i -> doubleArrayOf(i.toDouble(), (1 shl i).toDouble(), *DoubleArray(k + 1) { j -> r[i][j] }) }
            val traza = Traza(listOf("k", "n") + List(k + 1) { "R(k,$it)" }, filas)
            val valor = r[k][k]
            val signo = limites.signo
            if (!aceptado) {
                return Resultado.fallo(
                    ErrorNumerico.NoConverge(
                        k, maxK,
                        if (aliasingVisto) "la tabla parecía converger, pero una regla independiente (Gauss-Legendre de 5 puntos con un número primo de paneles) discrepa: posible aliasing (el integrando oscila más rápido que la malla de ${1 shl k} subintervalos)"
                        else "el error estimado ${"%.2e".formatear(abs(r[k][k] - r[k - 1][k - 1]))} no llega a la tolerancia (¿un integrando no suave, con una esquina o una singularidad?)",
                    ),
                    Valor.Escalar(signo * valor), k, ctx.evaluaciones - inicio, avisos, traza,
                )
            }
            if (aliasingVisto) {
                avisos.add(
                    Aviso(
                        CodigoAviso.GENERAL,
                        "Romberg parecía converger en el nivel $nivelAliasing, pero una regla independiente discrepaba: aliasing (el integrando oscila más rápido que la malla). Se siguió refinando hasta el nivel $k.",
                    ),
                )
            }
            val errorEst = abs(r[k][k] - r[k - 1][k - 1]) + 4.0 * EPS * escala
            val comprobacion = ComprobacionIntegral.otraRegla(c, x0, x1, valor, errorEst, escala, usadoGk = false, ctx = ctx, avisos = avisos)
            return Resultado.exito(
                Integral(signo * valor),
                CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
                MetodoId.INTEG_ROMBERG,
                errorEstimado = ErrorEstimado(errorEst, if (valor != 0.0) errorEst / abs(valor) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
                iteraciones = k,
                evaluaciones = ctx.evaluaciones - inicio,
                avisos = avisos,
                comprobacion = comprobacion,
                traza = traza,
            )
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
    }

    /** El mayor primo ≤ [n] (n ≥ 3). */
    internal fun primoHasta(n: Int): Int {
        var m = n
        while (m > 2) {
            var primo = true
            var d = 2
            while (d.toLong() * d <= m) {
                if (m % d == 0) { primo = false; break }
                d++
            }
            if (primo) return m
            m--
        }
        return 3
    }
}
