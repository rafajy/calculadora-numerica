package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.formato.formatearRaiz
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
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs

/** Lo que devuelve el motor de un método adaptativo, antes de convertirlo en `Resultado`. */
internal class Nucleo(
    val valor: Double,
    val error: Double,
    /** ∫|f| estimada con las evaluaciones del propio método. */
    val escala: Double,
    /** Los extremos de los subintervalos finales, ordenados (incluye a y b). */
    val bordes: DoubleArray,
    val subdivisiones: Int,
    /** `false` si se agotaron las subdivisiones sin llegar a la tolerancia (o un subintervalo ya no se puede partir). */
    val cumplida: Boolean,
    val columnas: List<String>,
    val filas: List<DoubleArray>,
    val motivoSiNo: String? = null,
)

/** Las partes comunes de los métodos adaptativos: validar, ordenar los límites, ejecutar, comprobar y empaquetar. */
internal object Adaptativos {
    const val PANELES_INICIALES = 4

    fun ejecutar(
        metodo: MetodoId,
        f: FuncionEscalar,
        a: Double,
        b: Double,
        p: ParametrosIntegral,
        ctx: ContextoCalculo,
        usadoGk: Boolean,
        abierta: Boolean = false,
        motor: (FuncionContada, Double, Double, ParametrosIntegral, ContextoCalculo) -> Nucleo,
    ): Resultado<Integral> {
        p.problema()?.let { return Resultado.fallo(it) }
        val (limites, error) = ordenarLimites(a, b)
        if (limites == null) return Resultado.fallo(error!!)
        if (limites.longitud == 0.0) return Resultado.exito(Integral(0.0), CriterioParada.Exacto, metodo)
        val inicio = ctx.evaluaciones
        val c = FuncionContada(f, ctx)
        try {
            val n = motor(c, limites.a, limites.b, p, ctx)
            ctx.punto() // un método que converge sin más iteraciones también respeta los límites de evaluaciones y la cancelación
            val traza = Traza(n.columnas, n.filas)
            val avisos = ArrayList<Aviso>()
            val signo = limites.signo
            val integral = Integral(signo * n.valor, if (signo > 0) n.bordes else n.bordes.reversedArray())
            if (!n.cumplida) {
                return Resultado.fallo(
                    ErrorNumerico.NoConverge(n.subdivisiones, p.maxSubdivisiones, n.motivoSiNo ?: "se agotaron las subdivisiones con un error estimado ${"%.2e".formatear(n.error)}"),
                    Valor.Escalar(integral.valor), n.subdivisiones, ctx.evaluaciones - inicio, avisos, traza,
                )
            }
            val comprobacion = ComprobacionIntegral.otraRegla(c, limites.a, limites.b, n.valor, n.error, n.escala, usadoGk, ctx, avisos, abierta)
            return Resultado.exito(
                integral,
                CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
                metodo,
                errorEstimado = ErrorEstimado(n.error, if (n.valor != 0.0) n.error / abs(n.valor) else null, OrigenError.EMBEBIDO),
                iteraciones = n.subdivisiones,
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

/**
 * La comprobación posterior de una integral (SPEC §15): se calcula con OTRA regla —Gauss-Kronrod global si el método no era de Gauss-Kronrod, y
 * Simpson adaptativo si lo era— y se compara. Pasa si la diferencia es ≤ 5·(error estimado propio + error estimado de la otra) + 8ε·∫|f|. Si no pasa,
 * el resultado no se da por comprobado (lleva un aviso); si la otra regla no puede ni calcularse (f indefinida en un punto que ella sí evalúa:
 * una singularidad escondida entre los nodos del método) también.
 */
internal object ComprobacionIntegral {
    fun otraRegla(
        f: FuncionContada,
        a: Double,
        b: Double,
        valor: Double,
        error: Double,
        escala: Double,
        usadoGk: Boolean,
        ctx: ContextoCalculo,
        avisos: MutableList<Aviso>,
        abierta: Boolean = false,
    ): Comprobacion? {
        val nombre = if (abierta) "Tanh-sinh" else if (usadoGk) "Simpson adaptativo" else "Gauss-Kronrod 15/7 global"
        // con una regla ABIERTA (que no toca los extremos) cuando el integrando transformado no está definido en ellos
        val otro = try {
            if (abierta) TanhSinh.nucleo(f, a, b, ParametrosIntegral(0.0, 1e-10, 500, 14), ctx).let { Nucleo(it.valor, it.error + it.perdida, it.escala, DoubleArray(0), 0, it.cumplida, emptyList(), emptyList()) }
            else if (usadoGk) SimpsonAdaptativo.nucleo(f, a, b, ParametrosIntegral(0.0, 1e-9, 5000), ctx)
            else GaussKronrodGlobal.nucleo(f, a, b, ParametrosIntegral(0.0, 1e-10, 500), ctx)
        } catch (e: FuncionIndefinida) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "No se pudo comprobar con $nombre: el integrando no está definido en x = ${e.x}, que el método no había evaluado (¿una singularidad escondida?)."))
            return Comprobacion(nombre, false, 0.0)
        }
        if (!otro.cumplida) {
            // si la otra regla ni siquiera converge, su valor no sirve de contraste (p. ej. una integral que oscila sin parar o diverge)
            avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo comprobar con $nombre: no convergió con su límite de subdivisiones (integrando muy oscilante, singular o divergente)."))
            return null
        }
        val discrepancia = abs(valor - otro.valor)
        val tolerancia = 5.0 * (error + otro.error) + 8.0 * EPS * max(escala, otro.escala)
        val superada = discrepancia <= tolerancia
        if (!superada) {
            avisos.add(
                Aviso(
                    CodigoAviso.PRECISION_LIMITADA,
                    "$nombre da ${"%.15g".formatearRaiz(otro.valor)} y difiere en ${"%.2e".formatear(discrepancia)}, más de lo que dicen los errores estimados " +
                        "(${"%.2e".formatear(error)} y ${"%.2e".formatear(otro.error)}): el resultado no se da por comprobado (¿un máximo estrecho entre los nodos, o una singularidad?).",
                ),
            )
        }
        return Comprobacion(nombre, superada, discrepancia)
    }

    private fun max(x: Double, y: Double) = if (x > y) x else y
}
