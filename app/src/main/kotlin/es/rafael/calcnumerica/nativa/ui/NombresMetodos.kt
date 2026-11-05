package es.rafael.calcnumerica.nativa.ui

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.R

/**
 * Nombre visible de cada método. El `when` es exhaustivo: añadir un [MetodoId] sin su nombre no compila.
 */
@StringRes
fun MetodoId.nombreRes(): Int = when (this) {
    MetodoId.SUMA_COMPENSADA -> R.string.metodo_suma_compensada
    MetodoId.EVALUAR_EXPRESION -> R.string.metodo_evaluar_expresion
}
