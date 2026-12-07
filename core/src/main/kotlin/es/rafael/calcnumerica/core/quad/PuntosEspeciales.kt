package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.conAvisos
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max

/**
 * **Puntos especiales** (SPEC §6): divide [a, b] en los tramos que separan unos puntos dados —esquinas (|x − 0,3|), saltos (floor, sign) y singularidades en el
 * interior (1/√|x| en 0)— y suma las integrales de los tramos con el método elegido. Cada punto especial pasa a ser un EXTREMO, donde las reglas abiertas
 * (Gauss-Kronrod, tanh-sinh, punto medio) no evalúan y el integrando suele ser suave o tener una singularidad que tanh-sinh sí domina. `floor` en [0, 3] con los
 * saltos 1 y 2 es una suma de tres constantes: exacta. Sin los puntos, el método adaptativo tiene que ir cercando cada salto a base de bisecciones.
 *
 * Los puntos se ordenan y se quitan los repetidos; deben estar estrictamente dentro de (a, b). El método puede ser cualquiera de intervalo finito (las reglas
 * compuestas usan [n] subintervalos en CADA tramo). Si un tramo falla, el fallo dice cuál.
 *
 * **Saltos y reglas CERRADAS**: un método que evalúa en los extremos del tramo (Simpson adaptativo, Romberg, trapecio, rectángulos…) ve en cada punto especial el valor
 * del integrando de UN lado, que en un salto no es el del tramo; para saltos hay que elegir una regla ABIERTA (Gauss-Kronrod, tanh-sinh, punto medio, Gauss-Legendre).
 */
object PuntosEspeciales {
    /** Fase 21A: los métodos que, sin puntos especiales escritos, parten solos en los saltos que declara una función a trozos (reglas abiertas). */
    val CON_SALTOS_AUTOMATICOS: Set<MetodoId> = setOf(MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_TANH_SINH)

    /** Fase 21A: [integrar] en los [saltos] de una función a trozos (sus condiciones), con un aviso que lo dice. */
    fun integrarEnSaltos(metodo: MetodoId, f: FuncionEscalar, a: Double, b: Double, saltos: DoubleArray, p: ParametrosIntegral, n: Int, ctx: ContextoCalculo): Resultado<Integral> {
        val lista = saltos.joinToString(", ") { if (it == Math.rint(it) && kotlin.math.abs(it) < 1e15) it.toLong().toString() else textoDouble(it).replace('.', ',') }
        val texto = if (saltos.size == 1) "Se ha partido el intervalo en el salto de la función a trozos: x = $lista" else "Se ha partido el intervalo en los saltos de la función a trozos: x = $lista"
        return integrar(metodo, f, a, b, saltos, p, n, ctx).conAvisos(listOf(Aviso(CodigoAviso.GENERAL, texto)))
    }

    fun integrar(
        metodo: MetodoId,
        f: FuncionEscalar,
        a0: Double,
        b0: Double,
        puntos: DoubleArray,
        p: ParametrosIntegral,
        n: Int,
        ctx: ContextoCalculo,
    ): Resultado<Integral> {
        if (metodo !in METODOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("método", "los puntos especiales solo valen con un método de intervalo finito (no con $metodo)"))
        p.problema()?.let { return Resultado.fallo(it) }
        val (limites, error) = ordenarLimites(a0, b0)
        if (limites == null) return Resultado.fallo(error!!)
        val a = limites.a
        val b = limites.b
        for (x in puntos) {
            if (!x.isFinite() || x <= a || x >= b) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos especiales", "$x no está estrictamente dentro de ($a, $b)"))
        }
        val orden = puntos.toList().distinct().sorted()
        if (limites.longitud == 0.0) return Resultado.exito(Integral(0.0), CriterioParada.Exacto, metodo)
        val extremos = listOf(a) + orden + listOf(b)
        val inicio = ctx.evaluaciones

        val valor = AcumuladorNeumaier()
        val errorTotal = AcumuladorNeumaier()
        val avisos = ArrayList<Aviso>()
        val bordes = java.util.TreeSet<Double>()
        val filas = ArrayList<DoubleArray>()
        var comprobaciones: MutableList<Comprobacion>? = ArrayList()
        for (i in 0 until extremos.size - 1) {
            val desde = extremos[i]
            val hasta = extremos[i + 1]
            val antes = ctx.evaluaciones
            val r = tramo(metodo, f, desde, hasta, p, n, ctx)
            when (r) {
                is Resultado.Fallo -> {
                    val e = r.error
                    return if (e is ErrorNumerico.NoConverge) {
                        Resultado.fallo(
                            ErrorNumerico.NoConverge(e.iteraciones, e.maxIteraciones, "en el tramo [$desde, $hasta]: ${e.detalle ?: "no se llega a la tolerancia"}"),
                            null, r.iteraciones, ctx.evaluaciones - inicio, avisos, null,
                        )
                    } else {
                        Resultado.fallo(e, null, r.iteraciones, ctx.evaluaciones - inicio, avisos, null)
                    }
                }
                is Resultado.Exito -> {
                    valor.sumar(r.valor.valor)
                    val err = r.errorEstimado?.absoluto ?: 0.0
                    errorTotal.sumar(err)
                    r.avisos.forEach { avisos.add(Aviso(it.codigo, "Tramo [$desde, $hasta]: ${it.mensaje}")) }
                    r.comprobacion?.let { comprobaciones?.add(it) } ?: run { comprobaciones = null }
                    bordes.add(desde)
                    bordes.add(hasta)
                    r.valor.bordes.forEach { bordes.add(it) }
                    filas.add(doubleArrayOf(desde, hasta, r.valor.valor, err, (ctx.evaluaciones - antes).toDouble()))
                }
            }
        }
        val v = valor.total()
        val e = errorTotal.total()
        val comprobacion = comprobaciones?.takeIf { it.isNotEmpty() }?.let { cs -> Comprobacion("Otra regla en cada tramo", cs.all { it.superada }, cs.maxOf { it.discrepancia }) }
        return Resultado.exito(
            Integral(limites.signo * v, bordes.toDoubleArray()),
            if (metodo in ADAPTATIVOS) CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel) else CriterioParada.PasosFijos(filas.size.toLong()),
            metodo,
            errorEstimado = ErrorEstimado(e, if (v != 0.0) e / abs(v) else null, OrigenError.EMBEBIDO),
            iteraciones = filas.size,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = comprobacion,
            traza = Traza(listOf("a", "b", "integral", "error", "evaluaciones"), filas),
        )
    }

    private val ADAPTATIVOS = setOf(MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_ROMBERG, MetodoId.INTEG_TANH_SINH)
    private val REGLAS = setOf(
        MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO, MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_TRAPECIO,
        MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38, MetodoId.INTEG_GAUSS_LEGENDRE5,
    )
    private val METODOS = ADAPTATIVOS + REGLAS

    private fun tramo(m: MetodoId, f: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral, n: Int, ctx: ContextoCalculo): Resultado<Integral> = when (m) {
        MetodoId.INTEG_SIMPSON_ADAPTATIVO -> SimpsonAdaptativo.integrar(f, a, b, p, ctx)
        MetodoId.INTEG_GK_ADAPTATIVO -> GaussKronrodAdaptativo.integrar(f, a, b, p, ctx)
        MetodoId.INTEG_GK_GLOBAL -> GaussKronrodGlobal.integrar(f, a, b, p, ctx)
        MetodoId.INTEG_ROMBERG -> Romberg.integrar(f, a, b, p, ctx)
        MetodoId.INTEG_TANH_SINH -> TanhSinh.integrar(f, a, b, p, ctx)
        else -> Compuestas.integrar(m, f, a, b, n, ctx)
    }

    @Suppress("unused")
    private fun mayor(x: Double, y: Double) = max(x, y)
}
