package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.lang.Math
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * Un nivel del estudio: el índice [k], el número de subintervalos o pasos [n] (si lo hay), el paso [h], la aproximación [valor]
 * (`null` si el método falló: [mensaje] dice por qué), la [diferencia] con el nivel anterior, el [error] (el real si se dio un valor
 * exacto; si no, la estimación de Richardson) y el [orden] observado en este nivel.
 */
class NivelConvergencia internal constructor(
    val k: Int,
    val n: Long?,
    val h: Double,
    val valor: Double?,
    val diferencia: Double?,
    val error: Double?,
    val orden: Double?,
    val mensaje: String?,
)

/**
 * El resultado del laboratorio de convergencia: los [niveles], el [ordenFinal] observado (la mediana de la ventana de tres órdenes
 * seguidos más estable antes de que mande el redondeo) y desde qué nivel manda el redondeo ([meseta], o `null` si no se llegó).
 */
class EstudioConvergencia internal constructor(
    val metodo: MetodoId,
    val ordenTeorico: Int?,
    val referencia: Double?,
    val niveles: List<NivelConvergencia>,
    val ordenFinal: Double?,
    val meseta: Int?,
) : ConSalidas {
    /** La tabla completa, para mostrarla y exportarla (NaN = sin dato). */
    fun traza(): Traza = Traza(
        listOf("k", "n", "h", "valor", "|Δ|", if (referencia != null) "error real" else "error estimado", "orden"),
        niveles.map { doubleArrayOf(it.k.toDouble(), it.n?.toDouble() ?: Double.NaN, it.h, it.valor ?: Double.NaN, it.diferencia ?: Double.NaN, it.error ?: Double.NaN, it.orden ?: Double.NaN) },
    )

    override fun salidas(): List<Salida> {
        val validos = niveles.filter { it.valor != null }
        val tabla = Salida("aproximaciones (h, valor)", Valor.Tabla(listOf("h", "valor"), validos.map { doubleArrayOf(it.h, it.valor!!) }))
        return listOfNotNull(ordenFinal?.let { Salida("orden observado", Valor.Escalar(it)) }, tabla)
    }

    override fun toString() = "EstudioConvergencia($metodo, ${niveles.size} niveles, orden $ordenFinal)"
}

/**
 * **Laboratorio de convergencia** (SPEC §15): repite una aproximación con una malla cada vez más fina (n·factor subintervalos o
 * h/factor de paso) y presenta la tabla de convergencia: el valor, cuánto cambia, el error y el orden observado
 * p ≈ ln(eₖ₋₁/eₖ)/ln(factor) (con el error real eₖ si hay valor exacto; si no, con las diferencias entre niveles, que tienen el mismo
 * orden). Sin valor exacto el error se estima por Richardson: |Δₖ|/(factorᵖ − 1). Referencia: Richardson (1911); Burden y Faires,
 * *Análisis numérico*, §4.5; Higham, *Accuracy and Stability of Numerical Algorithms* (2002), §1.14 para el suelo del redondeo.
 *
 * Detecta cuándo afinar ya no mejora (el error deja de bajar o llega al nivel del redondeo): a partir de ahí los órdenes no cuentan y se
 * avisa. Un nivel que falla es una fila con su mensaje, no un fallo del estudio.
 */
object LaboratorioConvergencia {
    const val MAX_NIVELES = 30

    /**
     * @param paso el paso h y, si lo hay, el número de subintervalos o pasos n de cada nivel k = 0, 1, …
     * @param aproximar el trabajo del nivel (recibe h y n).
     * @param valor qué número del resultado se estudia (por omisión, el primer escalar).
     */
    fun estudiar(
        metodo: MetodoId,
        ordenTeorico: Int?,
        niveles: Int,
        paso: (Int) -> Pair<Double, Long?>,
        aproximar: (Double, Long?) -> Trabajo<ConSalidas>,
        referencia: Double?,
        factor: Double = 2.0,
        valor: (ConSalidas) -> Double? = ::primerEscalar,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<EstudioConvergencia> {
        if (niveles !in 2..MAX_NIVELES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("niveles", "deben estar entre 2 y $MAX_NIVELES"))
        if (!(factor > 1.0) || !factor.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("factor", "debe ser mayor que 1"))
        if (referencia != null && !referencia.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("valor exacto", "debe ser un número finito"))
        val hs = DoubleArray(niveles)
        val ns = arrayOfNulls<Long>(niveles)
        val valores = arrayOfNulls<Double>(niveles)
        val mensajes = arrayOfNulls<String>(niveles)
        var evaluaciones = 0L
        for (k in 0 until niveles) {
            ctx.punto()
            ctx.progreso(k.toDouble() / niveles, "nivel $k")
            val (h, n) = paso(k)
            hs[k] = h
            ns[k] = n
            val r = ejecutarNivel(aproximar(h, n), ctx)
            evaluaciones += r.evaluaciones
            when (r) {
                is Resultado.Exito -> {
                    val v = valor(r.valor)
                    if (v != null && v.isFinite()) valores[k] = v else mensajes[k] = "el resultado no es un número"
                }
                is Resultado.Fallo -> mensajes[k] = r.error.mensaje
            }
        }
        val validos = valores.count { it != null }
        if (validos < 2) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("hacen falta al menos dos niveles con resultado y hay $validos" + (mensajes.firstOrNull { it != null }?.let { " ($it)" } ?: "")), evaluaciones = evaluaciones)
        }

        val lnF = ln(factor)
        val dif = arrayOfNulls<Double>(niveles)
        for (k in 1 until niveles) { val a = valores[k - 1]; val b = valores[k]; if (a != null && b != null) dif[k] = abs(b - a) }
        // la cantidad que debe bajar como hᵖ: el error real o, sin valor exacto, la diferencia entre niveles
        val q = Array(niveles) { k -> if (referencia != null) valores[k]?.let { abs(it - referencia) } else dif[k] }
        val orden = arrayOfNulls<Double>(niveles)
        for (k in 1 until niveles) { val a = q[k - 1]; val b = q[k]; if (a != null && b != null && a > 0 && b > 0) orden[k] = ln(a / b) / lnF }
        // meseta: el primer nivel en que la cantidad no baja o ya está en el redondeo (lo de después no cuenta)
        val suelo = { k: Int -> 64 * Math.ulp(max(abs(valores[k] ?: 0.0), abs(referencia ?: 0.0))) }
        var meseta: Int? = null
        var anterior: Double? = null
        for (k in 0 until niveles) {
            val b = q[k] ?: continue
            if (b <= suelo(k) || (anterior != null && b >= anterior)) { meseta = k; break }
            anterior = b
        }
        val utiles = (1 until (meseta ?: niveles)).mapNotNull { orden[it] }.filter { it.isFinite() }
        // la ventana de tres órdenes seguidos más estable (a igualdad, la más fina): antes de la meseta el redondeo ya empieza a
        // torcer los últimos órdenes, y al principio la malla puede no estar aún en el régimen asintótico
        val ordenFinal = when {
            utiles.isEmpty() -> null
            utiles.size < 3 -> utiles.last()
            else -> {
                fun ventana(i: Int) = utiles.subList(i, i + 3)
                val mejor = (0..utiles.size - 3).minWith(compareBy<Int> { i -> ventana(i).let { (it.max() - it.min()) / max(abs(it[1]), 1e-3) } }.thenByDescending { it })
                ventana(mejor).sorted()[1]
            }
        }
        val pRichardson = ordenTeorico?.toDouble() ?: ordenFinal?.takeIf { it > 0.2 }
        val error = Array(niveles) { k ->
            if (referencia != null) q[k] else dif[k]?.let { d -> pRichardson?.let { p -> d / (factor.pow(p) - 1.0) } }
        }

        val filas = (0 until niveles).map { k -> NivelConvergencia(k, ns[k], hs[k], valores[k], dif[k], error[k], orden[k], mensajes[k]) }
        val avisos = ArrayList<Aviso>()
        val fallidos = niveles - validos
        if (fallidos > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "$fallidos nivel(es) no dieron resultado: se ven en la tabla con su motivo"))
        if (meseta != null) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "a partir de h = ${FormatoBreve.de(hs[meseta])} (nivel $meseta) el error ya no baja: manda el redondeo y afinar más no mejora; esos niveles no cuentan para el orden"))
        }
        var comprobacion: Comprobacion? = null
        if (ordenTeorico != null && ordenFinal != null) {
            val d = ordenFinal - ordenTeorico
            if (d < -0.5) avisos.add(Aviso(CodigoAviso.GENERAL, "el orden observado (${FormatoBreve.de(ordenFinal)}) es menor que el teórico ($ordenTeorico): el problema no es lo bastante suave (o la malla aún no está en el régimen asintótico)"))
            if (d > 0.5) avisos.add(Aviso(CodigoAviso.GENERAL, "el orden observado (${FormatoBreve.de(ordenFinal)}) es mayor que el teórico ($ordenTeorico): superconvergencia o cancelación de errores en este problema"))
            comprobacion = Comprobacion("orden observado frente al teórico ($ordenTeorico)", abs(d) <= 0.5, abs(d))
        }
        if (ordenFinal == null) avisos.add(Aviso(CodigoAviso.GENERAL, "no hay bastantes niveles útiles para medir el orden"))
        val estudio = EstudioConvergencia(metodo, ordenTeorico, referencia, filas, ordenFinal, meseta)
        return Resultado.exito(
            estudio, CriterioParada.PasosFijos(niveles.toLong()), MetodoId.LABORATORIO_CONVERGENCIA,
            iteraciones = niveles, evaluaciones = evaluaciones, avisos = avisos, comprobacion = comprobacion, traza = estudio.traza(),
        )
    }

    /** Ejecuta un nivel: un fallo o una excepción del método es un nivel fallido; la cancelación y los límites cortan el estudio. */
    internal fun ejecutarNivel(t: Trabajo<ConSalidas>, ctx: ContextoCalculo): Resultado<ConSalidas> = try {
        t.ejecutar(ctx)
    } catch (e: InterrupcionCalculo) {
        throw e
    } catch (e: Exception) {
        Resultado.fallo(ErrorNumerico.ErrorInterno(e.message ?: e::class.simpleName.orEmpty(), e))
    }
}

/** El primer escalar de las salidas de un resultado (lo que se estudia o se compara por omisión). */
fun primerEscalar(v: ConSalidas): Double? = (v.salidas().firstOrNull()?.valor as? Valor.Escalar)?.valor

/** Un número corto para los mensajes (6 cifras, coma decimal). */
internal object FormatoBreve {
    fun de(x: Double): String {
        if (x == 0.0 || !x.isFinite()) return textoDouble(x)
        val r = java.math.BigDecimal(x).round(java.math.MathContext(4)).stripTrailingZeros()
        val s = if (abs(r.scale()) <= 8) r.toPlainString() else r.toString()
        return s.replace('.', ',').replace('-', '−')
    }
}
