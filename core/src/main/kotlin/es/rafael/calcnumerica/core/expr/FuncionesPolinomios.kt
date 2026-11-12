package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.poly.Polinomio
import es.rafael.calcnumerica.core.poly.RaicesPolinomio

/**
 * Funciones de polinomios de la calculadora (fase 17B): un polinomio es un VECTOR de coeficientes de mayor a menor grado (`[1, -3, 2]` = x² − 3x + 2),
 * como en MATLAB; un escalar es un polinomio constante. No son funciones reales de variable real (no se compilan para métodos ni gráficos).
 */
internal object FuncionesPolinomios {
    /** Los nombres, que se añaden a los de SPEC §3. */
    val NOMBRES: Set<String> = setOf("roots", "polyval", "polyder", "polyint", "polyadd", "polymul", "polydiv", "polyrem")

    fun anadir(m: MutableMap<String, Funcion>) {
        m["roots"] = Funcion("roots", 1, 1) { a, p, _ ->
            when (val r = RaicesPolinomio.calcular(polinomio("roots", a[0], p))) {
                is Resultado.Exito -> r.valor.salidas()[0].valor
                is Resultado.Fallo -> falla(p, "«roots»: ${r.error.mensaje}")
            }
        }
        m["polyval"] = Funcion("polyval", 2, 2) { a, p, _ ->
            val pol = polinomio("polyval", a[0], p)
            when (val x = a[1]) {
                is Valor.Escalar -> Valor.Escalar(Mat.finito(pol.evaluar(x.valor), p))
                is Valor.Complejo -> pol.evaluarComplejo(x.re, x.im).let { (r, i) -> valorDeCx(Cx(r, i), null, null, p) }
                is Valor.Vector -> Valor.Vector(DoubleArray(x.tamano) { Mat.finito(pol.evaluar(x[it]), p) })
                else -> falla(p, "«polyval»: el segundo argumento es un número o un vector de puntos, no ${Tipos.nombre(x)}")
            }
        }
        m["polyder"] = Funcion("polyder", 1, 1) { a, p, _ -> vector(polinomio("polyder", a[0], p).derivada()) }
        m["polyint"] = Funcion("polyint", 1, 1) { a, p, _ -> vector(polinomio("polyint", a[0], p).integral()) }
        m["polyadd"] = Funcion("polyadd", 2, 2) { a, p, _ -> vector(polinomio("polyadd", a[0], p) + polinomio("polyadd", a[1], p)) }
        m["polymul"] = Funcion("polymul", 2, 2) { a, p, _ -> vector(polinomio("polymul", a[0], p) * polinomio("polymul", a[1], p)) }
        m["polydiv"] = Funcion("polydiv", 2, 2) { a, p, _ -> vector(division("polydiv", a, p).first) }
        m["polyrem"] = Funcion("polyrem", 2, 2) { a, p, _ -> vector(division("polyrem", a, p).second) }
    }

    private fun division(nombre: String, a: List<Valor>, p: Int): Pair<Polinomio, Polinomio> {
        val d = polinomio(nombre, a[1], p)
        if (d.esCero) falla(p, "«$nombre»: no se puede dividir entre el polinomio nulo")
        return polinomio(nombre, a[0], p).dividir(d)
    }

    /** Un vector de coeficientes (de mayor a menor grado) o un escalar como polinomio. */
    private fun polinomio(nombre: String, v: Valor, p: Int): Polinomio = when (v) {
        is Valor.Vector -> Polinomio.deDescendentes(DoubleArray(v.tamano) { v[it] })
        is Valor.Escalar -> Polinomio.deDescendentes(doubleArrayOf(v.valor))
        is Valor.Complejo, is Valor.VectorComplejo -> falla(p, "«$nombre»: solo admite polinomios de coeficientes reales, no complejos")
        else -> falla(p, "«$nombre» necesita un vector de coeficientes de mayor a menor grado (como [1, -3, 2] para x² − 3x + 2), no ${Tipos.nombre(v)}")
    }

    private fun vector(pol: Polinomio): Valor = Valor.Vector(pol.descendentes())
}
