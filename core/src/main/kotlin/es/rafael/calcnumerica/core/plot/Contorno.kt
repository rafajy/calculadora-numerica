package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Una curva de nivel ya trazada: su [nivel] y sus polilíneas (separadas por NaN). */
class CurvaDeNivel(val nivel: Double, val trazado: MarchingSquares.Trazado)

/**
 * Gráficos de dos variables: la curva implícita F(x, y) = 0 y el contorno (curvas de nivel) de z = f(x, y), ambos con [MarchingSquares] sobre una
 * malla de celdas regulares. La malla es lo que fija la precisión (error O(h²) en la posición); una estructura más pequeña que una celda puede
 * no aparecer (la prueba `ContornoTest` lo documenta).
 */
object Contorno {
    /** Celdas por eje según el tamaño en píxeles de la zona de dibujo: unos 4 px por celda, entre 40 y 400. */
    fun celdasPara(pixeles: Int): Int = (pixeles / 4).coerceIn(40, 400)

    /** La curva F(x, y) = 0 en la [vista]. */
    fun implicita(f: (Double, Double) -> Double, vista: Vista, celdasX: Int, celdasY: Int, ctx: ContextoCalculo? = null): MarchingSquares.Trazado {
        val malla = Malla.evaluar(f, vista, celdasX, celdasY, ctx)
        return MarchingSquares.curvaNivel(malla, 0.0, f, ctx)
    }

    /**
     * Las curvas de nivel de f en la [vista]: unos [cuantos] niveles «redondos» (1, 2, 5 × 10ⁿ, [Ejes.marcasLineales]) entre los valores que
     * toma f en la malla (sin los extremos de un polo, que aplastarían todos los niveles).
     */
    fun niveles(f: (Double, Double) -> Double, vista: Vista, cuantos: Int, celdasX: Int, celdasY: Int, ctx: ContextoCalculo? = null): List<CurvaDeNivel> {
        val malla = Malla.evaluar(f, vista, celdasX, celdasY, ctx)
        val lista = nivelesDe(malla, cuantos)
        return lista.map { CurvaDeNivel(it, MarchingSquares.curvaNivel(malla, it, f, ctx)) }.filter { !it.trazado.vacio }
    }

    /** Los niveles que se trazarían para los valores de [malla] (visible para las pruebas). */
    fun nivelesDe(malla: Malla, cuantos: Int): List<Double> {
        val finitos = malla.valores.filter { it.isFinite() }.sorted()
        if (finitos.isEmpty()) return emptyList()
        var lo = finitos.first()
        var hi = finitos.last()
        if (finitos.size >= 8) {
            val q02 = finitos[(0.02 * (finitos.size - 1)).toInt()]
            val q98 = finitos[(0.98 * (finitos.size - 1)).toInt()]
            if (q98 > q02 && hi - lo > 20.0 * (q98 - q02)) { lo = q02; hi = q98 }
        }
        if (!(hi > lo)) return emptyList()
        return Ejes.marcasLineales(lo, hi, max(cuantos + 1, 2)).map { it.valor }.filter { abs(it) < Double.MAX_VALUE }
    }

    /** Un color para el nivel que ocupa la posición [t] (0 a 1) de la gama: del azul (bajo) al rojo (alto). */
    fun colorNivel(t: Double): Int {
        val u = min(max(t, 0.0), 1.0)
        val r = (0x15 + u * (0xC6 - 0x15)).toInt()
        val g = (0x65 + u * (0x28 - 0x65)).toInt()
        val b = (0xC0 + u * (0x28 - 0xC0)).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
