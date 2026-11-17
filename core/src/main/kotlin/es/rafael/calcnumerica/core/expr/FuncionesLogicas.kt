package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/**
 * Funciones a trozos y lógica en el lenguaje (fase 21A). Verdadero es 1 y falso es 0, como en las calculadoras gráficas: así `x*(x > 0)` o
 * `ind(x < 1)` funcionan sin tipos nuevos. Una condición es verdadera si es un número real distinto de 0.
 *
 * - `if(c, a, b)`: a si c es verdadera y b si no; solo se evalúa la rama elegida (`if(x > 0, ln(x), 0)` vale en x = −1).
 * - `piecewise(c1, v1, c2, v2, …[, otro])`: el valor de la primera condición verdadera; con un número impar de argumentos, el último es «en otro
 *   caso». Si ninguna se cumple y no hay «otro», no está definida (un error en la calculadora; NaN en una función compilada).
 * - `heaviside(x[, h0])`: escalón unitario, 0 si x < 0 y 1 si x > 0; en 0 vale h0, por omisión 1/2 (la convención simétrica de los textos de
 *   señales: Oppenheim y Willsky, *Señales y sistemas*, 2.ª ed., §1.4).
 * - `ind(c)`: indicadora, 1 si c se cumple y 0 si no.
 * - `isclose(a, b[, rtol[, atol]])`: |a − b| ≤ máx(rtol·máx(|a|, |b|), atol), con rtol = 1e-9 y atol = 0 por omisión (como `math.isclose` de
 *   Python, PEP 485): la comparación con tolerancia que hay que usar en lugar de `==` con resultados de coma flotante.
 *
 * `if` y `piecewise` no son funciones ordinarias (evalúan solo lo que hace falta): las resuelven el evaluador y el compilador.
 */
internal object FuncionesLogicas {
    val NOMBRES: Set<String> = setOf("if", "piecewise", "heaviside", "ind", "isclose")

    /** Las que no evalúan todos sus argumentos. */
    val PEREZOSAS: Set<String> = setOf("if", "piecewise")

    const val RTOL_ISCLOSE = 1e-9

    /** Por encima de esta discrepancia relativa, dos números distintos ya no se consideran «iguales salvo redondeo» al avisar de un `==`. */
    const val CERCA_REDONDEO = 1e-9

    fun anadir(m: MutableMap<String, Funcion>) {
        m["if"] = Funcion("if", 3, 3) { _, p, _ -> falla(p, "«if» se evalúa aparte") }
        m["piecewise"] = Funcion("piecewise", 2, Int.MAX_VALUE) { _, p, _ -> falla(p, "«piecewise» se evalúa aparte") }
        m["heaviside"] = Funcion("heaviside", 1, 2) { a, p, aj ->
            val x = real("heaviside", a[0], p)
            val h0 = if (a.size == 2) real("heaviside", a[1], p) else 0.5
            logicoONumero(heaviside(x, h0), aj)
        }
        m["ind"] = Funcion("ind", 1, 1) { a, p, aj -> booleano(verdad("ind", a[0], p), aj) }
        m["isclose"] = Funcion("isclose", 2, 4) { a, p, aj ->
            val x = real("isclose", a[0], p)
            val y = real("isclose", a[1], p)
            val rtol = if (a.size >= 3) real("isclose", a[2], p) else RTOL_ISCLOSE
            val atol = if (a.size == 4) real("isclose", a[3], p) else 0.0
            if (rtol < 0.0 || atol < 0.0) falla(p, "«isclose»: las tolerancias no pueden ser negativas")
            booleano(cerca(x, y, rtol, atol), aj)
        }
    }

    fun heaviside(x: Double, h0: Double): Double = if (x > 0.0) 1.0 else if (x < 0.0) 0.0 else h0

    fun cerca(x: Double, y: Double, rtol: Double, atol: Double): Boolean = x == y || abs(x - y) <= max(rtol * max(abs(x), abs(y)), atol)

    /** 1 o 0, con su etiqueta exacta si la sentencia las usa. */
    fun booleano(b: Boolean, aj: Ajustes): Valor =
        if (b) Valor.Escalar(1.0, if (aj.exactos) Exacto.UNO else null) else Valor.Escalar(0.0, if (aj.exactos) Exacto.CERO else null)

    private fun logicoONumero(v: Double, aj: Ajustes): Valor = when (v) {
        1.0 -> booleano(true, aj)
        0.0 -> booleano(false, aj)
        else -> Valor.Escalar(v)
    }

    /** Si [v] (una condición) es verdadera: un número real distinto de 0. */
    fun verdad(quien: String, v: Valor, p: Int): Boolean = when (v) {
        is Valor.Escalar -> v.valor != 0.0
        is Valor.Magnitud -> if (v.dimension.esAdimensional && !v.angulo) v.valor != 0.0 else falla(p, "«$quien»: una condición es un número sin unidades (verdadero si no es 0)")
        is Valor.Complejo -> falla(p, "«$quien»: una condición debe ser un número real (verdadero si no es 0), no un número complejo")
        is Valor.Incierto -> falla(p, "«$quien»: una condición no puede tener incertidumbre (compara su valor central)")
        else -> falla(p, "«$quien»: una condición debe ser un número (verdadero si no es 0), no ${Tipos.nombre(v)}")
    }

    private fun real(nombre: String, v: Valor, p: Int): Double = when (v) {
        is Valor.Escalar -> v.valor
        is Valor.Complejo -> falla(p, "«$nombre» solo admite números reales")
        else -> falla(p, "$nombre espera un número, no ${Tipos.nombre(v)}")
    }
}
