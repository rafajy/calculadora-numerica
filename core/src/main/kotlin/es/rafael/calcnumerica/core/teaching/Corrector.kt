package es.rafael.calcnumerica.core.teaching

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import kotlin.math.abs

/** El resultado de corregir una respuesta: [valor] leído (o `null` si no se pudo leer, con [problema] diciendo por qué) y si es [correcta]. */
class Correccion(val valor: Double?, val correcta: Boolean, val error: Double?, val problema: String?)

/**
 * Autocorrección (SPEC §15): lee la respuesta como número con coma o punto decimal («1,5», «1.5», «-2e-3») o como expresión de la calculadora
 * («sqrt(2)», «1/3», «pi/4»), en un contexto vacío (las variables del usuario no cuentan), y la compara con la solución con las tolerancias de la
 * pregunta. Nunca dice la solución: solo si vale y, si no, cuánto se aparta.
 */
object Corrector {
    private val NUMERO_CON_COMA = Regex("""^[+\-−]?\d+,\d+([eE][+\-−]?\d+)?$""")

    fun leer(texto: String): Pair<Double?, String?> {
        val t = texto.trim()
        if (t.isEmpty()) return null to "escribe una respuesta"
        val expresion = if (NUMERO_CON_COMA.matches(t)) t.replace(',', '.') else t
        return when (val r = Interprete(Contexto()).ejecutar(expresion, enSesion = false)) {
            is Resultado.Fallo -> null to r.error.mensaje
            is Resultado.Exito -> {
                val v = (r.valor as? Valor.Escalar)?.valor
                if (v == null || !v.isFinite()) null to "la respuesta debe ser un número real" else v to null
            }
        }
    }

    fun corregir(pregunta: Pregunta, respuesta: String): Correccion {
        val (v, problema) = leer(respuesta)
        if (v == null) return Correccion(null, false, null, problema)
        return Correccion(v, pregunta.admite(v), abs(v - pregunta.solucion), null)
    }
}
