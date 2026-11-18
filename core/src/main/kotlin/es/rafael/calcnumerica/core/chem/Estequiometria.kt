package es.rafael.calcnumerica.core.chem

/** La cantidad de un reactivo: en gramos o en moles. */
sealed interface Cantidad {
    data class Gramos(val g: Double) : Cantidad
    data class Moles(val n: Double) : Cantidad
}

/** Una fila de la tabla: la especie, su coeficiente y masa molar, los moles al empezar, los que reaccionan (o se forman) y los finales, y sus gramos. */
class FilaEstequiometria(
    val especie: Formula, val coeficiente: Long, val masaMolar: Double, val esReactivo: Boolean,
    val molesIniciales: Double, val molesReaccion: Double, val molesFinales: Double,
) {
    val gramosIniciales: Double get() = molesIniciales * masaMolar
    val gramosFinales: Double get() = molesFinales * masaMolar
}

/** El reactivo [limitante] (índice entre los reactivos), el [avance] ξ (moles de «reacción») y la tabla. */
class ResultadoEstequiometria(val limitante: Int, val avance: Double, val rendimiento: Double, val filas: List<FilaEstequiometria>)

/**
 * Estequiometría (fase 21I): con las cantidades de los reactivos, el avance máximo es ξ = mínᵢ nᵢ/νᵢ (el reactivo que lo da es el limitante); con
 * el [rendimiento] r, el avance es r·ξ: cada reactivo pierde νᵢ·r·ξ moles y cada producto gana νⱼ·r·ξ.
 */
object Estequiometria {
    fun calcular(r: ReaccionAjustada, cantidades: List<Cantidad>, rendimiento: Double): ResultadoEstequiometria {
        val reactivos = r.reaccion.reactivos
        require(cantidades.size == reactivos.size) { "hacen falta las cantidades de los ${reactivos.size} reactivos" }
        require(rendimiento > 0.0 && rendimiento <= 1.0) { "el rendimiento debe estar entre 0 y 100 %" }
        val moles = cantidades.mapIndexed { k, c ->
            val m = reactivos[k].masaMolar
            val n = when (c) {
                is Cantidad.Gramos -> { require(m > 0) { "«${reactivos[k].texto}» no tiene masa: da su cantidad en moles" }; c.g / m }
                is Cantidad.Moles -> c.n
            }
            require(n >= 0.0 && n.isFinite()) { "las cantidades no pueden ser negativas" }
            n
        }
        val coef = r.coeficientes.map { it.toLong() }
        val limitante = moles.indices.minByOrNull { moles[it] / coef[it] }!!
        val avance = moles[limitante] / coef[limitante] * rendimiento
        val filas = r.reaccion.especies.mapIndexed { k, f ->
            val esReactivo = k < reactivos.size
            val inicial = if (esReactivo) moles[k] else 0.0
            val cambio = coef[k] * avance
            // el limitante con rendimiento 1 queda exactamente en 0
            val final = if (esReactivo) (if (k == limitante && rendimiento == 1.0) 0.0 else inicial - cambio) else cambio
            FilaEstequiometria(f, coef[k], f.masaMolar, esReactivo, inicial, cambio, final)
        }
        return ResultadoEstequiometria(limitante, avance, rendimiento, filas)
    }
}
