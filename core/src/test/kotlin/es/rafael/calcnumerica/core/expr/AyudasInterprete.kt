package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.assertIs

/*
 * Ayudas de las pruebas del lenguaje (evaluar una expresión y quedarse con su valor, su escalar o su error). Estaban en EvaluadorTest; aquí
 * también sirven a la versión web de las pruebas, que no ejecuta EvaluadorTest (es parametrizada de JUnit).
 */

internal fun Interprete.valor(texto: String): Valor {
    val r = ejecutar(texto)
    return assertIs<Resultado.Exito<Valor>>(r, "«$texto» debería evaluarse bien pero dio: $r").valor
}

internal fun Interprete.escalar(texto: String): Double = assertIs<Valor.Escalar>(valor(texto), "«$texto»").valor

internal fun Interprete.error(texto: String): ErrorNumerico =
    assertIs<Resultado.Fallo>(ejecutar(texto), "«$texto» debería fallar").error

internal fun vector(vararg x: Double) = Valor.Vector(x)
internal fun matriz(filas: Int, columnas: Int, vararg x: Double) = Valor.Matriz(filas, columnas, x)

internal fun Valor.partes(): Pair<Double, Double> = when (this) {
    is Valor.Escalar -> valor to 0.0
    is Valor.Complejo -> re to im
    else -> throw AssertionError("no es un número: $this")
}
