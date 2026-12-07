package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.sincronizado
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor

/**
 * Una expresión evaluable con argumentos COMPLEJOS (el mismo árbol y las mismas funciones que la calculadora, con la aritmética compleja de
 * rama principal). Es lo que necesita el **paso complejo** de derivación (SPEC §5): `f′(x) ≈ Im f(x + ih)/h`. Solo tiene sentido si la
 * expresión es analítica ([Analiticidad]); este tipo no lo comprueba.
 *
 * Es IEEE puro, sin etiquetas exactas, y usa el modo de ángulo vigente al compilar.
 */
class FuncionCompleja internal constructor(
    val variables: List<String>,
    private val nodo: Nodo,
    private val contexto: Contexto,
    private val modoAngulo: ModoAngulo,
) {
    /**
     * `f(re + i·im)` como `[parte real, parte imaginaria]`, o `null` si la expresión no está definida en ese punto (división por cero,
     * dominio, desbordamiento) o su resultado no es un número (vector, matriz…). Cada evaluación se cuenta en [ctx].
     */
    fun evaluar(re: DoubleArray, im: DoubleArray, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): DoubleArray? {
        require(re.size == variables.size && im.size == variables.size) { "se esperaban ${variables.size} valores" }
        val locales = HashMap<String, Valor>()
        for (k in variables.indices) locales[variables[k]] = Valor.Complejo(re[k], im[k])
        return try {
            val v = sincronizado(contexto) { Evaluador(contexto, ctx, Ajustes(modoAngulo, exactos = false)).evaluarConLocales(nodo, locales) }
            when (v) {
                is Valor.Escalar -> doubleArrayOf(v.valor, 0.0).takeIf { v.valor.isFinite() }
                is Valor.Complejo -> doubleArrayOf(v.re, v.im).takeIf { v.re.isFinite() && v.im.isFinite() }
                else -> null
            }
        } catch (e: ErrorEvaluacion) {
            null
        }
    }

    override fun toString() = "FuncionCompleja(${variables.joinToString(", ")})"
}

/** Compila una expresión a una [FuncionCompleja] (con las variables libres [variables], como `CompiladorReal`). */
object CompiladorComplejo {
    fun compilar(fuente: String, variables: List<String>, contexto: Contexto = Contexto(), modoAngulo: ModoAngulo = contexto.modoAngulo): Analizado<FuncionCompleja> {
        val nodo = when (val parseo = Parser.parsear(fuente)) {
            is Parseo.Error -> return Analizado.Error(parseo.error)
            is Parseo.Ok -> (parseo.sentencias.singleOrNull() as? SentenciaExpresion)?.nodo
                ?: return Analizado.Error(ErrorNumerico.ExpresionInvalida(0, "se esperaba una sola expresión, sin asignaciones ni definiciones"))
        }
        // se valida ya con un punto real cualquiera, para que un nombre sin definir se señale al compilar y no al derivar
        val f = FuncionCompleja(variables, nodo, contexto, modoAngulo)
        val prueba = DoubleArray(variables.size) { 1.0 }
        try {
            sincronizado(contexto) {
                Evaluador(contexto, ContextoLimitado(Limites.Predeterminados), Ajustes(modoAngulo, exactos = false))
                    .evaluarConLocales(nodo, variables.associateWith { Valor.Complejo(prueba[variables.indexOf(it)], 0.0) })
            }
        } catch (e: ErrorEvaluacion) {
            if (e.error is ErrorNumerico.NombreNoDefinido || e.error is ErrorNumerico.EvaluacionFallida && "no está definid" in e.error.mensaje) return Analizado.Error(e.error)
            // cualquier otro error (p. ej. 1/(x-1) en x = 1) es del punto de prueba, no de la expresión
        }
        return Analizado.Ok(f)
    }
}
