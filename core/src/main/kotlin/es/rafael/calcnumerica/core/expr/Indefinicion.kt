package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.sincronizado
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor

/**
 * Por qué una expresión real no está definida en un punto (fase 19C: el «—» de la tabla de valores lleva su motivo). La función compilada solo
 * dice NaN; aquí se repite la evaluación con el evaluador completo de la calculadora (el mismo árbol, con complejos y errores tipados) y se
 * traduce lo que pasa: un error («división por cero», «fuera del dominio de t»…), un resultado complejo o uno que no es finito.
 */
object Indefinicion {
    /** El motivo, en español y sin punto final, de que [fuente] (función de [variable]) no dé un número real finito en [x]. */
    fun motivo(fuente: String, variable: String, x: Double, contexto: Contexto, modoAngulo: ModoAngulo = contexto.modoAngulo): String {
        val nodo = when (val p = Parser.parsear(fuente)) {
            is Parseo.Error -> return p.error.mensaje.trimEnd('.')
            is Parseo.Ok -> (p.sentencias.singleOrNull() as? SentenciaExpresion)?.nodo ?: return "no es una sola expresión"
        }
        return try {
            val v = sincronizado(contexto) {
                Evaluador(contexto, ContextoLimitado(Limites.Predeterminados), Ajustes(modoAngulo, exactos = false)).evaluarConLocales(nodo, mapOf(variable to Valor.Escalar(x)))
            }
            when (v) {
                is Valor.Complejo -> if (v.re.isFinite() && v.im.isFinite()) "el resultado es un número complejo, no real" else "el resultado no es finito (se desborda)"
                // un escalar finito aquí sería una discrepancia con la función compilada (que solo da NaN si no es finito): se dice lo mismo
                is Valor.Escalar -> "el resultado no es finito (se desborda)"
                else -> "el resultado no es un número"
            }
        } catch (e: ErrorEvaluacion) {
            when (val err = e.error) {
                is ErrorNumerico.EvaluacionFallida -> err.detalle
                else -> err.mensaje.trimEnd('.')
            }
        }
    }
}
