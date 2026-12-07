package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs
import kotlin.math.pow

/**
 * **Reglas de cuadratura compuestas** (SPEC §6): rectángulo izquierdo y derecho, punto medio, trapecio, Simpson 1/3, Simpson 3/8 y
 * Gauss-Legendre de 5 puntos, con n subintervalos (n = 1, o el múltiplo mínimo de la regla, es la regla simple).
 *
 * El resultado es `I(n)`. Su error se estima con la misma regla y 2n subintervalos: el truncamiento de I(n) es
 * ≈ |I(2n) − I(n)|·2ᵖ/(2ᵖ − 1) (p = orden de la regla), más 4ε·∫|f| de redondeo. La TABLA de convergencia (n, I(n), diferencia, orden) va como
 * traza, y si el orden observado es menor que el teórico se avisa (el integrando no es suave). La comprobación posterior es OTRA regla distinta
 * (Gauss-Kronrod adaptativo): si no coincide dentro de los errores estimados, el resultado se marca como no comprobado.
 *
 * Referencias: Burden y Faires, *Numerical Analysis*, cap. 4; Davis y Rabinowitz, *Methods of Numerical Integration*, 2.ª ed., 1984.
 */
object Compuestas {
    const val N_MAXIMO = 5_000_000

    /** Las reglas compuestas, en el orden del menú. */
    val METODOS: List<MetodoId> = listOf(
        MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO, MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_TRAPECIO,
        MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38, MetodoId.INTEG_GAUSS_LEGENDRE5,
    )

    /** El orden p de la regla (error del compuesto O(hᵖ)). */
    fun orden(metodo: MetodoId): Int = ReglaCompuesta.de(metodo).orden

    /** De qué número ha de ser múltiplo n (Simpson 1/3: 2; Simpson 3/8: 3; las demás: 1). */
    fun multiplo(metodo: MetodoId): Int = ReglaCompuesta.de(metodo).multiplo

    fun integrar(metodo: MetodoId, f: FuncionEscalar, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Resultado<Integral> {
        val regla = ReglaCompuesta.de(metodo)
        if (n < 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("n", "debe ser un entero positivo"))
        if (n > N_MAXIMO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("n", "como máximo $N_MAXIMO subintervalos"))
        regla.problema(n)?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("n", it)) }
        val (limites, error) = ordenarLimites(a, b)
        if (limites == null) return Resultado.fallo(error!!)
        if (limites.longitud == 0.0) return Resultado.exito(Integral(0.0), CriterioParada.Exacto, metodo)
        val inicio = ctx.evaluaciones
        val c = FuncionContada(f, ctx)
        try {
            val s1 = regla.integrar(c, limites.a, limites.b, n, ctx)
            val s2 = regla.integrar(c, limites.a, limites.b, 2 * n, ctx)
            val p2 = 2.0.pow(regla.orden)
            val truncamiento = abs(s2.valor - s1.valor) * p2 / (p2 - 1.0)
            val redondeo = 4.0 * EPS * s1.absoluto
            val errorTotal = truncamiento + redondeo
            val tabla = TablaConvergencia.construir(regla, c, limites.a, limites.b, ctx)
            val avisos = ArrayList<Aviso>()
            TablaConvergencia.ordenFinal(tabla)?.let { observado ->
                if (observado < regla.orden - 0.5) {
                    avisos.add(
                        Aviso(
                            CodigoAviso.GENERAL,
                            "El orden de convergencia observado (≈ ${"%.2f".formatearRaiz(observado)}) es menor que el teórico (${regla.orden}): " +
                                "el integrando no es suficientemente suave (una esquina, una singularidad o una derivada muy grande). Aumentar n ayuda poco; prueba un método adaptativo.",
                        ),
                    )
                }
            }
            val comprobacion = ComprobacionIntegral.otraRegla(c, limites.a, limites.b, s1.valor, errorTotal, s1.absoluto, usadoGk = false, ctx = ctx, avisos = avisos)
            return Resultado.exito(
                Integral(limites.signo * s1.valor),
                CriterioParada.PasosFijos(n.toLong()),
                metodo,
                errorEstimado = ErrorEstimado(errorTotal, if (s1.valor != 0.0) errorTotal / abs(s1.valor) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
                residuo = null,
                iteraciones = n,
                evaluaciones = ctx.evaluaciones - inicio,
                avisos = avisos,
                comprobacion = comprobacion,
                traza = tabla.traza,
            )
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
    }
}
