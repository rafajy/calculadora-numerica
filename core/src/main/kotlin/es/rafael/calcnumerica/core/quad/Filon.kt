package es.rafael.calcnumerica.core.quad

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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * **Filon** (SPEC §6; Filon, «On a quadrature formula for trigonometric integrals», *Proc. Royal Soc. Edinburgh* 49, 1928; Abramowitz y Stegun 25.4.47): para
 * `∫ f(x)·sin(ωx) dx` y `∫ f(x)·cos(ωx) dx` con ω GRANDE y f suave, se aproxima f (no el producto) por una parábola en cada par de subintervalos y se integra
 * esa parábola contra sin/cos EXACTAMENTE. Con 2n subintervalos de ancho h y θ = ωh:
 *
 *     ∫ f cos(ωx) ≈ h·[α(θ)·(f(b) sin ωb − f(a) sin ωa) + β(θ)·C₂ₙ + γ(θ)·C₂ₙ₋₁]
 *     ∫ f sin(ωx) ≈ h·[−α(θ)·(f(b) cos ωb − f(a) cos ωa) + β(θ)·S₂ₙ + γ(θ)·S₂ₙ₋₁]
 *
 * donde C₂ₙ suma f·cos(ωx) en los nodos pares (con los extremos a la mitad) y C₂ₙ₋₁ en los impares. El error es O(h⁴·f⁽⁴⁾), INDEPENDIENTE de ω (una regla
 * ordinaria necesita ≈ 10 puntos por oscilación, o sea ≈ 10ω/2π nodos); es exacta si f es un polinomio de grado ≤ 2. Con ω → 0 (θ → 0) los pesos tienden a los
 * de Simpson (β = 2/3, γ = 4/3, α = 0).
 *
 * Para |θ| < 1 la fórmula cerrada de α, β, γ pierde casi todos los dígitos (cancelación de términos ≈ 1/θ³), y se usan sus series de potencias (12 términos,
 * generadas con fracciones exactas por `tools/referencia/filon.py`; error < 1e-30).
 *
 * Se duplican los subintervalos (a partir de [PANELES_INICIALES] pares) hasta que el cambio entre niveles cumple la tolerancia; el error estimado es ese cambio × 16/15
 * (orden 4) más el redondeo de la fase (ε·|ω|·max(|a|, |b|)·∫|f|: el argumento ωx de seno y coseno ya lleva ese error). La comprobación posterior es la integral del
 * producto con Gauss-Kronrod global, posible solo si ω(b − a) no es enorme; si lo es, se avisa.
 */
object Filon {
    const val PANELES_INICIALES = 16
    const val PANELES_MAXIMOS = 1_000_000

    // Series de α/θ³, β y γ en potencias de θ² (tools/referencia/filon.py): α = θ³·ΣAₖθ²ᵏ; β = ΣBₖθ²ᵏ; γ = ΣGₖθ²ᵏ
    private val A = doubleArrayOf(
        0.044444444444444446, -0.006349206349206349, 0.0004232804232804233, -1.7102239324461548e-05, 4.698417396830095e-07, -9.39683479366019e-09,
        1.4330684870505738e-10, -1.7239921648728706e-12, 1.6792131476034455e-14, -1.3520234682797467e-16, 9.152158862201363e-19,
    )
    private val B = doubleArrayOf(
        0.6666666666666666, 0.13333333333333333, -0.0380952380952381, 0.003527336860670194, -0.00017957351290684624, 5.92000592000592e-06,
        -1.3782024364034945e-07, 2.3952716140702444e-09, -3.2324853091366326e-11, 3.4890317622427146e-13, -3.0826135076778226e-15, 2.2713994267099746e-17,
    )
    private val G = doubleArrayOf(
        1.3333333333333333, -0.13333333333333333, 0.004761904761904762, -8.818342151675486e-05, 1.0020843354176687e-06, -7.708341041674375e-09,
        4.282411689819097e-11, -1.7993326427811332e-13, 5.918857377569517e-16, -1.565835285071301e-18, 3.403989750155002e-21, -6.189072273009094e-24,
    )

    private fun horner(c: DoubleArray, t2: Double): Double {
        var r = 0.0
        for (i in c.indices.reversed()) r = r * t2 + c[i]
        return r
    }

    /** (α, β, γ) de θ = ωh. Para θ < 0, α es impar y β, γ pares. */
    internal fun coeficientes(theta: Double): Triple<Double, Double, Double> {
        val t = abs(theta)
        val alfa: Double
        val beta: Double
        val gamma: Double
        if (t < 1.0) {
            val t2 = t * t
            alfa = t * t2 * horner(A, t2)
            beta = horner(B, t2)
            gamma = horner(G, t2)
        } else {
            val s = sin(t)
            val c = cos(t)
            val t2 = t * t
            val t3 = t2 * t
            alfa = 1.0 / t + sin(2.0 * t) / (2.0 * t2) - 2.0 * s * s / t3
            beta = 2.0 * ((1.0 + c * c) / t2 - sin(2.0 * t) / t3)
            gamma = 4.0 * (s / t3 - c / t2)
        }
        return Triple(if (theta < 0) -alfa else alfa, beta, gamma)
    }

    private class Nivel(val integral: Double, val escala: Double)

    private fun nivel(f: FuncionContada, a: Double, b: Double, omega: Double, seno: Boolean, n: Int, ctx: ContextoCalculo): Nivel {
        val subintervalos = 2 * n
        val h = (b - a) / subintervalos
        val (alfa, beta, gamma) = coeficientes(omega * h)
        val trig = { x: Double -> if (seno) sin(omega * x) else cos(omega * x) }
        val trigOtro = { x: Double -> if (seno) cos(omega * x) else sin(omega * x) }
        val pares = AcumuladorNeumaier()
        val impares = AcumuladorNeumaier()
        val escala = AcumuladorNeumaier()
        var fa = 0.0
        var fb = 0.0
        for (i in 0..subintervalos) {
            if (i % 2048 == 0) ctx.punto()
            val x = nodo(a, b, i, subintervalos)
            val fx = f.en(x)
            escala.sumar(abs(fx) * if (i == 0 || i == subintervalos) 0.5 else 1.0)
            val termino = fx * trig(x)
            if (i == 0) { fa = fx; pares.sumar(0.5 * termino) } else if (i == subintervalos) { fb = fx; pares.sumar(0.5 * termino) } else if (i % 2 == 0) pares.sumar(termino) else impares.sumar(termino)
        }
        val extremos = if (seno) -alfa * (fb * trigOtro(b) - fa * trigOtro(a)) else alfa * (fb * trigOtro(b) - fa * trigOtro(a))
        // para el coseno el factor es sin(ωx); para el seno, −cos(ωx): trigOtro da sin para el coseno y cos para el seno
        val integral = h * (extremos + beta * pares.total() + gamma * impares.total())
        return Nivel(integral, h * escala.total())
    }

    /**
     * ∫ₐᵇ f(x)·sin(ωx) dx (si [seno]) o ∫ₐᵇ f(x)·cos(ωx) dx. [paneles] es el número inicial de pares de subintervalos (se duplica hasta cumplir la tolerancia).
     */
    fun integrar(f: FuncionEscalar, a0: Double, b0: Double, omega: Double, seno: Boolean, paneles: Int, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> {
        p.problema()?.let { return Resultado.fallo(it) }
        if (!omega.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("frecuencia ω", "debe ser un número finito"))
        if (paneles !in 1..PANELES_MAXIMOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("subintervalos", "los pares iniciales deben estar entre 1 y $PANELES_MAXIMOS"))
        val (limites, error) = ordenarLimites(a0, b0)
        if (limites == null) return Resultado.fallo(error!!)
        if (limites.longitud == 0.0) return Resultado.exito(Integral(0.0), CriterioParada.Exacto, MetodoId.INTEG_FILON)
        // sin(−ωx) = −sin(ωx), cos(−ωx) = cos(ωx)
        val w = abs(omega)
        val signoOmega = if (seno && omega < 0.0) -1.0 else 1.0
        val inicio = ctx.evaluaciones
        val c = FuncionContada(f, ctx)
        try {
            val a = limites.a
            val b = limites.b
            val filas = ArrayList<DoubleArray>()
            var anterior = nivel(c, a, b, w, seno, paneles, ctx)
            filas.add(doubleArrayOf(2.0 * paneles, anterior.integral, Double.NaN))
            var actual = anterior
            var n = paneles
            var aceptado = false
            var diferencia = Double.NaN
            for (k in 1..p.niveles) {
                if (n > PANELES_MAXIMOS / 2) break
                n *= 2
                actual = nivel(c, a, b, w, seno, n, ctx)
                diferencia = abs(actual.integral - anterior.integral)
                filas.add(doubleArrayOf(2.0 * n, actual.integral, diferencia))
                if (diferencia <= tolerancia(p, actual.integral, actual.escala)) {
                    aceptado = true
                    break
                }
                anterior = actual
            }
            val traza = Traza(listOf("subintervalos", "integral", "diferencia"), filas)
            val valor = limites.signo * signoOmega * actual.integral
            if (!aceptado) {
                return Resultado.fallo(
                    ErrorNumerico.NoConverge(filas.size - 1, p.niveles, "el cambio al duplicar los subintervalos (${"%.2e".formatear(diferencia)}) no llega a la tolerancia: f no es lo bastante suave (Filon supone f casi una parábola en cada par de subintervalos)"),
                    Valor.Escalar(valor), filas.size - 1, ctx.evaluaciones - inicio, emptyList(), traza,
                )
            }
            val redondeoFase = EPS * w * max(abs(a), abs(b)) * actual.escala
            val errorEst = diferencia * 16.0 / 15.0 + 4.0 * EPS * actual.escala + redondeoFase
            val avisos = ArrayList<Aviso>()
            if (redondeoFase > 1e-3 * tolerancia(p, actual.integral, actual.escala) + 1e-10 * actual.escala) {
                avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "ω·|x| llega a ${"%.1e".formatear(w * max(abs(a), abs(b)))}: el argumento de seno y coseno ya tiene un error de ≈ ${"%.1e".formatear(EPS * w * max(abs(a), abs(b)))}, que limita la precisión absoluta a ≈ ${"%.1e".formatear(redondeoFase)}."))
            }
            val producto = w * (b - a)
            val comprobacion = if (producto <= 2000.0) {
                val g = FuncionContada(FuncionEscalar { x -> f.evaluar(x) * (if (seno) sin(w * x) else cos(w * x)) }, ctx)
                ComprobacionIntegral.otraRegla(g, a, b, signoOmega * actual.integral * (if (signoOmega < 0) -1.0 else 1.0), errorEst, actual.escala, usadoGk = false, ctx = ctx, avisos = avisos)
            } else {
                avisos.add(
                    Aviso(
                        CodigoAviso.GENERAL,
                        "ω·(b − a) = ${"%.3g".formatear(producto)} es demasiado grande para contrastar con otra regla ordinaria (necesitaría ≈ ${"%.2g".formatear(producto / 1.0)} nodos): " +
                            "el error estimado viene de duplicar los subintervalos de Filon.",
                    ),
                )
                null
            }
            return Resultado.exito(
                Integral(valor),
                CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
                MetodoId.INTEG_FILON,
                errorEstimado = ErrorEstimado(errorEst, if (valor != 0.0) errorEst / abs(valor) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
                iteraciones = filas.size - 1,
                evaluaciones = ctx.evaluaciones - inicio,
                avisos = avisos,
                comprobacion = comprobacion,
                traza = traza,
            )
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
    }
}
