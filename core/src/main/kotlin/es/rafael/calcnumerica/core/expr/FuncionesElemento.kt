package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Valor

/**
 * Fase 25A: las funciones de números que, con un vector o una matriz como argumento, se aplican a cada elemento (`sin(v)`, `sqrt(A)`,
 * `mod(v, 3)`, `hypot(u, v)`). Las que ya trabajan con vectores (max, min, norm, dot…) no están aquí: siguen siendo lo que eran.
 */
internal object FuncionesElemento {
    val NOMBRES: Set<String> = setOf(
        "sin", "cos", "tan", "asin", "acos", "atan", "atan2", "sinh", "cosh", "tanh", "asinh", "acosh", "atanh", "sec", "csc", "cot",
        "exp", "ln", "log", "log2", "log10", "sqrt", "cbrt", "root", "pow", "hypot", "abs", "sign", "floor", "ceil", "trunc", "round",
        "mod", "rem", "fact", "nCr", "nPr", "deg", "rad", "heaviside",
    ) + FuncionesEspeciales.NOMBRES

    /** Aplica [f] a cada elemento: los argumentos que son vectores o matrices deben tener la misma forma; los escalares valen para todos. */
    fun aplicar(f: Funcion, args: List<Valor>, pos: Int, ajustes: Ajustes): Valor {
        val formas = args.filter { it is Valor.Vector || it is Valor.Matriz }
        val molde = formas.first()
        for (v in formas) {
            val igual = when {
                molde is Valor.Vector && v is Valor.Vector -> v.tamano == molde.tamano
                molde is Valor.Matriz && v is Valor.Matriz -> v.filas == molde.filas && v.columnas == molde.columnas
                else -> false
            }
            if (!igual) falla(pos, "«${f.nombre}» elemento a elemento: los tamaños no coinciden (${tam(molde)} y ${tam(v)})")
        }
        for (v in args) if (v !is Valor.Escalar && v !is Valor.Vector && v !is Valor.Matriz) falla(pos, "«${f.nombre}» elemento a elemento: no admite ${Tipos.nombre(v)}")
        val n = when (molde) { is Valor.Vector -> molde.tamano; else -> (molde as Valor.Matriz).let { it.filas * it.columnas } }
        val datos = args.map { v -> when (v) { is Valor.Vector -> v.aArray(); is Valor.Matriz -> v.aArray(); else -> null } }
        val r = DoubleArray(n) { k ->
            val elemento = args.mapIndexed { i, v -> datos[i]?.let { Valor.Escalar(it[k]) } ?: v }
            val y = try {
                f.cuerpo(elemento, pos, ajustes)
            } catch (e: ErrorEvaluacion) {
                falla(pos, "«${f.nombre}», elemento ${k + 1}: ${e.error.mensaje}")
            }
            when (y) {
                is Valor.Escalar -> y.valor
                is Valor.Complejo -> falla(pos, "«${f.nombre}», elemento ${k + 1}: da un número complejo, y los vectores y las matrices son reales")
                else -> falla(pos, "«${f.nombre}», elemento ${k + 1}: no da un número")
            }
        }
        return when (molde) {
            is Valor.Vector -> Valor.Vector(r)
            else -> (molde as Valor.Matriz).let { Valor.Matriz(it.filas, it.columnas, r) }
        }
    }

    private fun tam(v: Valor) = when (v) { is Valor.Vector -> "${v.tamano}"; is Valor.Matriz -> "${v.filas}×${v.columnas}"; else -> Tipos.nombre(v) }
}
