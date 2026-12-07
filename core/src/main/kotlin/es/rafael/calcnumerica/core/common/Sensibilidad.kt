package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import kotlin.math.abs
import kotlin.math.max

/**
 * Un punto del barrido: el parámetro [p], el resultado [valor], su [derivada] respecto a p (con su [errorDerivada]) y el número de
 * condición relativo [condicion] κ = |p·R′(p)/R(p)|. Lo que no se pudo calcular es `null` ([mensaje] dice por qué si falló el método).
 */
class PuntoSensibilidad internal constructor(
    val p: Double,
    val valor: Double?,
    val derivada: Double?,
    val errorDerivada: Double?,
    val condicion: Double?,
    val mensaje: String?,
)

class Sensibilidad internal constructor(val parametro: String, val metodo: MetodoId, val puntos: List<PuntoSensibilidad>) : ConSalidas {
    /** La tabla completa, para mostrarla y exportarla (NaN = sin dato). */
    fun traza(): Traza = Traza(
        listOf(parametro, "valor", "d valor/d$parametro", "condición κ"),
        puntos.map { doubleArrayOf(it.p, it.valor ?: Double.NaN, it.derivada ?: Double.NaN, it.condicion ?: Double.NaN) },
    )

    override fun salidas(): List<Salida> {
        val completos = puntos.filter { it.valor != null && it.derivada != null }
        return if (completos.isNotEmpty()) {
            listOf(Salida("sensibilidad ($parametro, valor, derivada)", Valor.Tabla(listOf(parametro, "valor", "derivada"), completos.map { doubleArrayOf(it.p, it.valor!!, it.derivada!!) })))
        } else {
            listOf(Salida("valores ($parametro, valor)", Valor.Tabla(listOf(parametro, "valor"), puntos.filter { it.valor != null }.map { doubleArrayOf(it.p, it.valor!!) })))
        }
    }

    override fun toString() = "Sensibilidad($parametro, ${puntos.size} puntos)"
}

/**
 * **Sensibilidad de un método a un parámetro del problema** (SPEC §15): R(p) es lo que da el método con el parámetro p. En cada punto
 * del barrido se calcula R′(p) por diferencias centradas con los pasos h y 2h y extrapolación de Richardson,
 * R′ ≈ D(h) + (D(h) − D(2h))/3 (error O(h⁴)), con |D(h) − D(2h)|/3 como estimación de su error, y la condición relativa
 * κ = |p·R′/R|: un κ grande dice que un error relativo pequeño en p se amplifica en el resultado. El paso es
 * h = 10⁻⁴·máx(|p|, |b − a|): bastante grande para que la tolerancia del método (≈ 10⁻¹⁰ relativo) no domine la diferencia.
 * Referencia: Higham (2002), §1.6 (condición); Burden y Faires, §4.1 y §4.2 (diferencias y Richardson).
 */
object AnalisisSensibilidad {
    const val MAX_PUNTOS = 201
    private const val PASO_RELATIVO = 1e-4

    fun barrer(
        parametro: String,
        desde: Double,
        hasta: Double,
        puntos: Int,
        metodo: MetodoId,
        problema: (Double) -> Trabajo<ConSalidas>,
        valor: (ConSalidas) -> Double? = ::primerEscalar,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<Sensibilidad> {
        if (puntos !in 1..MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "deben estar entre 1 y $MAX_PUNTOS"))
        if (!desde.isFinite() || !hasta.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo del parámetro", "debe ser finito"))
        if (puntos > 1 && desde == hasta) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo del parámetro", "con varios puntos, el inicio y el final deben ser distintos"))
        var evaluaciones = 0L
        var primerError: ErrorNumerico? = null
        fun r(p: Double): Pair<Double?, String?> {
            val res = LaboratorioConvergencia.ejecutarNivel(problema(p), ctx)
            evaluaciones += res.evaluaciones
            return when (res) {
                is Resultado.Exito -> valor(res.valor)?.takeIf { it.isFinite() }?.let { it to null } ?: (null to "el resultado no es un número")
                is Resultado.Fallo -> { if (primerError == null) primerError = res.error; null to res.error.mensaje }
            }
        }
        val ancho = abs(hasta - desde)
        val lista = ArrayList<PuntoSensibilidad>(puntos)
        for (i in 0 until puntos) {
            ctx.punto()
            ctx.progreso(i.toDouble() / puntos, "$parametro = punto ${i + 1}")
            val p = if (puntos == 1) desde else if (i == puntos - 1) hasta else desde + (hasta - desde) * i / (puntos - 1)
            val h = PASO_RELATIVO * max(abs(p), ancho).let { if (it == 0.0) 1.0 else it }
            val (v, mensaje) = r(p)
            var derivada: Double? = null
            var errorDerivada: Double? = null
            if (v != null) {
                val m1 = r(p - h).first
                val p1 = r(p + h).first
                val m2 = r(p - 2 * h).first
                val p2 = r(p + 2 * h).first
                if (m1 != null && p1 != null && m2 != null && p2 != null) {
                    val d1 = (p1 - m1) / (2 * h)
                    val d2 = (p2 - m2) / (4 * h)
                    derivada = d1 + (d1 - d2) / 3
                    errorDerivada = abs(d1 - d2) / 3
                }
            }
            val condicion = if (v != null && derivada != null && v != 0.0) abs(p * derivada / v) else null
            lista.add(PuntoSensibilidad(p, v, derivada, errorDerivada, condicion, mensaje))
        }
        if (lista.none { it.valor != null }) return Resultado.fallo(primerError ?: ErrorNumerico.ProblemaIncompatible("el método no dio resultado en ningún punto"), evaluaciones = evaluaciones)
        val avisos = ArrayList<Aviso>()
        val sinValor = lista.count { it.valor == null }
        val sinDerivada = lista.count { it.valor != null && it.derivada == null }
        if (sinValor > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "en $sinValor de $puntos puntos el método no dio resultado (se ven en la tabla con su motivo)"))
        if (sinDerivada > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "en $sinDerivada puntos no se pudo derivar: el método falla muy cerca de ellos"))
        lista.mapNotNull { it.condicion }.maxOrNull()?.takeIf { it > 1e4 }?.let {
            avisos.add(Aviso(CodigoAviso.GENERAL, "problema mal condicionado respecto a $parametro: κ llega a ${FormatoBreve.de(it)} (un error relativo en $parametro se multiplica por κ en el resultado)"))
        }
        val s = Sensibilidad(parametro, metodo, lista)
        return Resultado.exito(s, CriterioParada.PasosFijos(puntos.toLong()), MetodoId.ANALISIS_SENSIBILIDAD, iteraciones = puntos, evaluaciones = evaluaciones, avisos = avisos, traza = s.traza())
    }
}
