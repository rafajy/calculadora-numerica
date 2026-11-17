package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ComaFlotante
import es.rafael.calcnumerica.core.common.Valor

/**
 * Fase 21D: `ulp(x)` (la distancia de |x| al siguiente double: ulp(1) = 2⁻⁵²), `nextup(x)` y `nextdown(x)` (los doubles vecinos). Son
 * funciones del double guardado, no de x como número real: no tienen extensión compleja ni derivada útil (escalones).
 */
internal object FuncionesComaFlotante {
    val NOMBRES: Set<String> = setOf("ulp", "nextup", "nextdown")

    fun anadir(m: MutableMap<String, Funcion>) {
        for (n in NOMBRES) m[n] = Funcion(n, 1, 1) { a, p, _ -> Valor.Escalar(Mat.finito(evaluar(n, real(n, a[0], p)), p)) }
    }

    fun evaluar(nombre: String, x: Double): Double = when (nombre) {
        "ulp" -> ComaFlotante.ulp(x)
        "nextup" -> ComaFlotante.siguiente(x)
        "nextdown" -> ComaFlotante.anterior(x)
        else -> Double.NaN
    }

    private fun real(nombre: String, v: Valor, p: Int): Double = when (v) {
        is Valor.Escalar -> v.valor
        is Valor.Complejo -> falla(p, "«$nombre» solo admite números reales")
        else -> falla(p, "«$nombre» necesita un número, no ${Tipos.nombre(v)}")
    }

    fun compilar(nombre: String, a: List<NodoReal>): NodoReal {
        val x0 = a[0]
        return NodoReal { x ->
            val v = x0.ev(x)
            val r = evaluar(nombre, v)
            if (r.isFinite()) r else Double.NaN
        }
    }
}
