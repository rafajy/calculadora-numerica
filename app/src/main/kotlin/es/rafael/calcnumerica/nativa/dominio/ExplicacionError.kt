package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.nativa.R

/**
 * Fase 30A (usabilidad, decisión 17): la explicación de un fallo en tres partes. «Qué ha pasado» es el mensaje preciso del motor (no cambia);
 * aquí están «por qué» ([porque]) y «qué puedes hacer» ([hacer]) de cada tipo de error. El `when` de [de] es exhaustivo sobre la clase sellada:
 * un error nuevo del motor no compila sin su explicación.
 */
enum class ExplicacionError(val clave: String, @StringRes val porque: Int, @StringRes val hacer: Int) {
    NO_CONVERGE("err_no_converge", R.string.err_no_converge_porque, R.string.err_no_converge_hacer),
    SIN_ENCIERRO("err_sin_encierro", R.string.err_sin_encierro_porque, R.string.err_sin_encierro_hacer),
    RAIZ_NO_VERIFICADA("err_raiz_no_verificada", R.string.err_raiz_no_verificada_porque, R.string.err_raiz_no_verificada_hacer),
    SIN_RAICES("err_sin_raices", R.string.err_sin_raices_porque, R.string.err_sin_raices_hacer),
    SIN_HALLAZGOS("err_sin_hallazgos", R.string.err_sin_hallazgos_porque, R.string.err_sin_hallazgos_hacer),
    FUNCION_NO_DEFINIDA("err_funcion_no_definida", R.string.err_funcion_no_definida_porque, R.string.err_funcion_no_definida_hacer),
    MATRIZ_SINGULAR("err_matriz_singular", R.string.err_matriz_singular_porque, R.string.err_matriz_singular_hacer),
    JACOBIANO_SINGULAR("err_jacobiano_singular", R.string.err_jacobiano_singular_porque, R.string.err_jacobiano_singular_hacer),
    NO_SPD("err_no_spd", R.string.err_no_spd_porque, R.string.err_no_spd_hacer),
    RUPTURA_METODO("err_ruptura_metodo", R.string.err_ruptura_metodo_porque, R.string.err_ruptura_metodo_hacer),
    INCOMPATIBLE("err_incompatible", R.string.err_incompatible_porque, R.string.err_incompatible_hacer),
    NO_ACOTADO("err_no_acotado", R.string.err_no_acotado_porque, R.string.err_no_acotado_hacer),
    SIN_UNICIDAD("err_sin_unicidad", R.string.err_sin_unicidad_porque, R.string.err_sin_unicidad_hacer),
    PARAMETRO_INVALIDO("err_parametro_invalido", R.string.err_parametro_invalido_porque, R.string.err_parametro_invalido_hacer),
    EXPRESION_INVALIDA("err_expresion_invalida", R.string.err_expresion_invalida_porque, R.string.err_expresion_invalida_hacer),
    EVALUACION_FALLIDA("err_evaluacion_fallida", R.string.err_evaluacion_fallida_porque, R.string.err_evaluacion_fallida_hacer),
    NOMBRE_NO_DEFINIDO("err_nombre_no_definido", R.string.err_nombre_no_definido_porque, R.string.err_nombre_no_definido_hacer),
    DEPENDENCIA_CIRCULAR("err_dependencia_circular", R.string.err_dependencia_circular_porque, R.string.err_dependencia_circular_hacer),
    CANCELADO("err_cancelado", R.string.err_cancelado_porque, R.string.err_cancelado_hacer),
    LIMITE_TIEMPO("err_limite_tiempo", R.string.err_limite_tiempo_porque, R.string.err_limite_tiempo_hacer),
    LIMITE_EVALUACIONES("err_limite_evaluaciones", R.string.err_limite_evaluaciones_porque, R.string.err_limite_evaluaciones_hacer),
    MEMORIA("err_memoria", R.string.err_memoria_porque, R.string.err_memoria_hacer),
    NO_FINITO("err_no_finito", R.string.err_no_finito_porque, R.string.err_no_finito_hacer),
    INTERNO("err_interno", R.string.err_interno_porque, R.string.err_interno_hacer),
    ;

    companion object {
        /** La explicación de [error]. */
        fun de(error: ErrorNumerico): ExplicacionError = when (error) {
            is ErrorNumerico.NoConverge -> NO_CONVERGE
            is ErrorNumerico.SinEncierro -> SIN_ENCIERRO
            is ErrorNumerico.RaizNoVerificada -> RAIZ_NO_VERIFICADA
            is ErrorNumerico.SinRaices -> SIN_RAICES
            is ErrorNumerico.SinHallazgos -> SIN_HALLAZGOS
            is ErrorNumerico.FuncionNoDefinida -> FUNCION_NO_DEFINIDA
            is ErrorNumerico.MatrizSingular -> MATRIZ_SINGULAR
            is ErrorNumerico.JacobianoSingular -> JACOBIANO_SINGULAR
            is ErrorNumerico.NoSPD -> NO_SPD
            is ErrorNumerico.RupturaMetodo -> RUPTURA_METODO
            is ErrorNumerico.ProblemaIncompatible -> INCOMPATIBLE
            is ErrorNumerico.NoAcotado -> NO_ACOTADO
            is ErrorNumerico.SinUnicidad -> SIN_UNICIDAD
            is ErrorNumerico.ParametroInvalido -> PARAMETRO_INVALIDO
            is ErrorNumerico.ExpresionInvalida -> EXPRESION_INVALIDA
            is ErrorNumerico.EvaluacionFallida -> EVALUACION_FALLIDA
            is ErrorNumerico.NombreNoDefinido -> NOMBRE_NO_DEFINIDO
            is ErrorNumerico.DependenciaCircular -> DEPENDENCIA_CIRCULAR
            ErrorNumerico.Cancelado -> CANCELADO
            is ErrorNumerico.LimiteTiempo -> LIMITE_TIEMPO
            is ErrorNumerico.LimiteEvaluaciones -> LIMITE_EVALUACIONES
            is ErrorNumerico.MemoriaInsuficiente -> MEMORIA
            is ErrorNumerico.ResultadoNoFinito -> NO_FINITO
            is ErrorNumerico.ErrorInterno -> INTERNO
        }
    }
}
