package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System

/** Un método que participa en una comparación: su [id] y el trabajo que lo ejecuta con los mismos datos que los demás. */
class Candidato<V : ConSalidas>(val id: MetodoId, val trabajo: Trabajo<V>)

/**
 * Una fila de la comparación: el [resultado] completo de un método y sus cifras ya extraídas. [valorPrincipal] es el primer escalar de la
 * primera salida (o `null` si falló o no es un escalar); [discrepancia] es la distancia al resultado de referencia (`null` si no hay).
 */
class FilaComparacion<V : ConSalidas>(
    val metodo: MetodoId,
    val resultado: Resultado<V>,
    val tiempoMs: Long,
    val discrepancia: Double?,
) {
    val exito: Boolean get() = resultado is Resultado.Exito
    val iteraciones: Int get() = resultado.iteraciones
    val evaluaciones: Long get() = resultado.evaluaciones
    val errorAbsoluto: Double? get() = (resultado as? Resultado.Exito)?.errorEstimado?.absoluto
    val residuo: Double? get() = (resultado as? Resultado.Exito)?.residuo?.norma
    val mensaje: String? get() = (resultado as? Resultado.Fallo)?.error?.mensaje
    val valorPrincipal: Double?
        get() = ((resultado as? Resultado.Exito)?.valor?.salidas()?.firstOrNull()?.valor as? Valor.Escalar)?.valor
}

/** El resultado de comparar: una fila por candidato, en el orden dado. */
class Comparacion<V : ConSalidas>(val filas: List<FilaComparacion<V>>, val referencia: FilaComparacion<V>?) {
    /** El éxito con menos evaluaciones de f ([porEvaluaciones]) o con menos iteraciones; `null` si ninguno tuvo éxito. */
    fun masRapido(porEvaluaciones: Boolean): FilaComparacion<V>? =
        filas.filter { it.exito }.minByOrNull { if (porEvaluaciones) it.evaluaciones.toDouble() else it.iteraciones.toDouble() }
}

/**
 * **Comparador de métodos genérico** (SPEC §15): ejecuta varios métodos sobre el mismo problema y los pone lado a lado. Lo usan raíces y,
 * más adelante, sistemas, optimización y EDO.
 *
 * Los candidatos comparten el contexto recibido, así que la cancelación y los límites de tiempo y de evaluaciones valen para TODA la
 * comparación (superarlos la corta). En cambio, el fallo de un método —no converge, ruptura, excepción— es una fila más y no tira la
 * comparación. La referencia es, por omisión, el éxito de menor residuo (el que mejor cumple el problema original, no el que más
 * rápido acaba; [criterio] permite elegir otro, p. ej. el menor error estimado), y la discrepancia de cada éxito es su [distancia] a ella.
 */
object Comparador {
    /** Criterio de referencia por omisión: el éxito de menor residuo. */
    val POR_RESIDUO: (Resultado.Exito<*>) -> Double = { it.residuo?.norma ?: Double.POSITIVE_INFINITY }

    /** Para métodos sin residuo (derivadas, integrales): el éxito de menor error estimado. */
    val POR_ERROR_ESTIMADO: (Resultado.Exito<*>) -> Double = { it.errorEstimado?.absoluto ?: Double.POSITIVE_INFINITY }

    fun <V : ConSalidas> comparar(candidatos: List<Candidato<V>>, ctx: ContextoCalculo, distancia: (V, V) -> Double): Comparacion<V> =
        comparar(candidatos, ctx, POR_RESIDUO, distancia)

    fun <V : ConSalidas> comparar(
        candidatos: List<Candidato<V>>,
        ctx: ContextoCalculo,
        criterio: (Resultado.Exito<*>) -> Double,
        distancia: (V, V) -> Double,
    ): Comparacion<V> {
        val resultados = ArrayList<Pair<Candidato<V>, Pair<Resultado<V>, Long>>>()
        for ((k, c) in candidatos.withIndex()) {
            ctx.punto()
            ctx.progreso(k.toDouble() / candidatos.size, c.id.name)
            val inicio = System.nanoTime()
            val r = try {
                c.trabajo.ejecutar(ctx)
            } catch (e: InterrupcionCalculo) {
                throw e // la cancelación y los límites globales cortan toda la comparación
            } catch (e: OutOfMemoryError) {
                Resultado.fallo(ErrorNumerico.MemoriaInsuficiente(e.message ?: "sin memoria"))
            } catch (e: Exception) {
                Resultado.fallo(ErrorNumerico.ErrorInterno(e.message ?: e::class.simpleName.orEmpty(), e))
            }
            resultados.add(c to (r to (System.nanoTime() - inicio) / 1_000_000L))
        }
        val referencia = resultados.map { it.second.first }.filterIsInstance<Resultado.Exito<V>>().minByOrNull(criterio)
        val filas = resultados.map { (c, par) ->
            val (r, ms) = par
            val d = if (r is Resultado.Exito<V> && referencia != null) distancia(r.valor, referencia.valor).takeIf { it.isFinite() } else null
            FilaComparacion(c.id, r, ms, d)
        }
        return Comparacion(filas, filas.firstOrNull { f -> referencia != null && f.resultado === referencia })
    }
}

/**
 * Una comparación sin tipo propio de módulo (derivadas, integrales en el módulo Comparaciones): su salida es el valor del método de
 * referencia, para poder guardarlo.
 */
class ComparacionMetodos(val comparacion: Comparacion<ConSalidas>) : ConSalidas {
    override fun salidas(): List<Salida> = comparacion.referencia?.valorPrincipal?.let { listOf(Salida("valor de referencia", Valor.Escalar(it))) }
        ?: listOf(Salida("métodos comparados", Valor.Escalar(comparacion.filas.size.toDouble())))

    override fun toString() = "ComparacionMetodos(${comparacion.filas.size} métodos)"
}
