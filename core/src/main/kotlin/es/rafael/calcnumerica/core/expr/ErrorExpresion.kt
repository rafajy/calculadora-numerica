package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ErrorNumerico

/** Error de sintaxis interno; el analizador lo convierte en [Parseo.Error]. Sin traza: es flujo de control. */
internal class ErrorSintaxis(val error: ErrorNumerico.ExpresionInvalida) : ExcepcionLigera(error.mensaje)

/**
 * Error al evaluar. Interno: el intérprete lo convierte en un `Resultado.Fallo`.
 *
 * @property niveles cuántas funciones/variables lo han envuelto ya («en g: en f: …»); se limita para que
 * una cadena larga de llamadas no produzca un mensaje interminable.
 */
internal class ErrorEvaluacion(val error: ErrorNumerico, val niveles: Int = 0) : ExcepcionLigera(error.mensaje)

internal fun falla(posicion: Int, detalle: String): Nothing =
    throw ErrorEvaluacion(ErrorNumerico.EvaluacionFallida(posicion, detalle))

internal fun errorSintaxis(posicion: Int, detalle: String): Nothing =
    throw ErrorSintaxis(ErrorNumerico.ExpresionInvalida(posicion, detalle))
