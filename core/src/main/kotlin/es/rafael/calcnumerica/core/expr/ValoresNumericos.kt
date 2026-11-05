package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor

/** Un número del lenguaje: real o complejo. */
internal fun esNumero(v: Valor): Boolean = v is Valor.Escalar || v is Valor.Complejo

internal fun Valor.aCx(): Cx = when (this) {
    is Valor.Escalar -> Cx(valor, 0.0)
    is Valor.Complejo -> Cx(re, im)
    else -> throw IllegalArgumentException("no es un número: $this")
}

internal fun exactoRe(v: Valor): Exacto? = when (v) {
    is Valor.Escalar -> v.exacto
    is Valor.Complejo -> v.exactoRe
    else -> null
}

/** La parte imaginaria de un real es el 0 exacto. */
internal fun exactoIm(v: Valor): Exacto? = when (v) {
    is Valor.Escalar -> Exacto.CERO
    is Valor.Complejo -> v.exactoIm
    else -> null
}

/**
 * Convierte el resultado de una operación compleja en un [Valor], aplicando las reglas del lenguaje:
 * - un infinito o un NaN (desbordamiento) es un error en [pos], nunca un valor;
 * - un cero con signo se normaliza a 0 (la calculadora no muestra «-0»);
 * - un complejo con parte imaginaria 0 vuelve a ser real (`i·i = -1`), salvo que su etiqueta diga que no es 0.
 */
internal fun valorDeCx(z: Cx, exactoRe: Exacto?, exactoIm: Exacto?, pos: Int): Valor {
    // con argumentos finitos y los polos ya excluidos, un infinito o un NaN (0·∞ en sin(1000i)) es siempre un desbordamiento
    if (!z.re.isFinite() || !z.im.isFinite()) falla(pos, RANGO)
    val re = if (z.re == 0.0) 0.0 else z.re
    val im = if (z.im == 0.0) 0.0 else z.im
    return if (im == 0.0 && (exactoIm == null || exactoIm.num == 0L)) Valor.Escalar(re, exactoRe) else Valor.Complejo(re, im, exactoRe, exactoIm)
}
