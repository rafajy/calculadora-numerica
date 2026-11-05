package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Valor

/**
 * Una definición de la sesión tal como se guarda y se restaura (persistencia de la app y, en 2C, exportación de
 * proyectos): [VariableFija] guarda el VALOR a precisión completa («Guardar en variable», instantáneas de `Ans`),
 * [VariableViva] la EXPRESIÓN (`b = a^2+1`, se reevalúa al usarla) y [Funcion] su cuerpo (`f(x) = x^2+1`).
 */
sealed interface DefinicionGuardada {
    val nombre: String

    data class VariableFija(override val nombre: String, val valor: Valor) : DefinicionGuardada
    data class VariableViva(override val nombre: String, val fuente: String) : DefinicionGuardada
    data class Funcion(override val nombre: String, val parametros: List<String>, val cuerpo: String) : DefinicionGuardada
}
