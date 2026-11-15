package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.special.Especiales

/**
 * Las funciones especiales en el lenguaje (fase 19D): `gamma lgamma beta erf erfc erfinv besselj bessely besseli besselk zeta lambertw ellipk
 * ellipe`, todas reales (el algoritmo de cada una está en `core/special`). Fuera del dominio, un error con el motivo; si el resultado no cabe en un
 * double, el error de rango de siempre. En una función compilada (gráficos y métodos) son funciones reales más: NaN donde no están definidas.
 */
internal object FuncionesEspeciales {
    val NOMBRES: Set<String> get() = Especiales.NOMBRES

    fun anadir(m: MutableMap<String, Funcion>) {
        for ((nombre, aridad) in Especiales.ARIDAD) {
            m[nombre] = Funcion(nombre, aridad.first, aridad.second) { a, p, _ ->
                val x = DoubleArray(a.size) { k -> real(nombre, a[k], p) }
                val r = Especiales.evaluar(nombre, x)
                if (r.isNaN()) falla(p, Especiales.motivo(nombre, x) ?: "«$nombre» no está definida en ese punto")
                Valor.Escalar(Mat.finito(r, p))
            }
        }
    }

    private fun real(nombre: String, v: Valor, p: Int): Double = when (v) {
        is Valor.Escalar -> v.valor
        is Valor.Complejo -> falla(p, "«$nombre» solo admite números reales")
        else -> falla(p, "$nombre espera un número, no ${Tipos.nombre(v)}")
    }

    /** La función compilada: NaN si algún argumento lo es, fuera del dominio o si se desborda. */
    fun compilar(nombre: String, a: List<NodoReal>): NodoReal {
        val args = a.toTypedArray()
        return NodoReal { x ->
            val v = DoubleArray(args.size)
            for (k in args.indices) {
                v[k] = args[k].ev(x)
                if (v[k].isNaN()) return@NodoReal Double.NaN
            }
            val r = Especiales.evaluar(nombre, v)
            if (r.isFinite()) (if (r == 0.0) 0.0 else r) else Double.NaN
        }
    }
}
