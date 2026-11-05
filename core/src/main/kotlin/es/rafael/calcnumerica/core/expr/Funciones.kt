package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.PI
import kotlin.math.abs

/** Una función integrada. [cuerpo] recibe los argumentos ya evaluados y la posición de la llamada. */
internal class Funcion(val nombre: String, val minArgs: Int, val maxArgs: Int, val cuerpo: (List<Valor>, Int) -> Valor)

/**
 * Las funciones integradas de SPEC §3 (46 nombres). Todas devuelven un número finito o fallan con un
 * error de dominio en español; nunca un NaN ni un infinito en silencio. Las que necesitan complejos
 * (fase 1B) o el módulo de matrices (fase 6) responden con un error claro mientras no existan.
 */
internal object Funciones {
    private val tabla: Map<String, Funcion> = construir()

    fun buscar(nombre: String): Funcion? = tabla[nombre]
    fun existe(nombre: String): Boolean = nombre in tabla
    fun nombres(): Set<String> = tabla.keys

    private fun plural(k: Int) = if (k == 1) "1 argumento" else "$k argumentos"

    fun comprobarAridad(f: Funcion, recibidos: Int, pos: Int) {
        if (recibidos in f.minArgs..f.maxArgs) return
        val esperado = when {
            f.maxArgs == Int.MAX_VALUE -> "necesita al menos ${plural(f.minArgs)}"
            f.minArgs == f.maxArgs -> "espera ${plural(f.minArgs)}"
            else -> "espera de ${f.minArgs} a ${plural(f.maxArgs)}"
        }
        falla(pos, "${f.nombre} $esperado, pero recibió $recibidos")
    }

    private fun numero(nombre: String, v: Valor, pos: Int): Double =
        if (v is Valor.Escalar) v.valor else falla(pos, "$nombre espera un número, no ${Tipos.nombre(v)}")

    private fun escalar(r: Double, pos: Int): Valor = Valor.Escalar(Mat.finito(r, pos))

    private fun construir(): Map<String, Funcion> {
        val m = LinkedHashMap<String, Funcion>()

        fun f1(n: String, op: (Double, Int) -> Double) {
            m[n] = Funcion(n, 1, 1) { a, p -> escalar(op(numero(n, a[0], p), p), p) }
        }

        fun f2(n: String, op: (Double, Double, Int) -> Double) {
            m[n] = Funcion(n, 2, 2) { a, p -> escalar(op(numero(n, a[0], p), numero(n, a[1], p), p), p) }
        }

        fun sinMatrices(n: String, min: Int, max: Int) {
            m[n] = Funcion(n, min, max) { _, p -> falla(p, "«$n» necesita el módulo de matrices (aún no disponible)") }
        }

        fun agregado(n: String, elegir: (Double, Double) -> Double) {
            m[n] = Funcion(n, 1, Int.MAX_VALUE) { args, p ->
                var r = Double.NaN
                var vacio = true
                fun acumular(x: Double) {
                    r = if (vacio) x else elegir(r, x)
                    vacio = false
                }
                for (v in args) {
                    when (v) {
                        is Valor.Escalar -> acumular(v.valor)
                        is Valor.Vector -> for (k in 0 until v.tamano) acumular(v[k])
                        is Valor.Matriz -> for (x in v.aArray()) acumular(x)
                        else -> falla(p, "$n espera números, vectores o matrices, no ${Tipos.nombre(v)}")
                    }
                }
                escalar(r, p)
            }
        }

        // trigonométricas e hiperbólicas (radianes)
        f1("sin") { x, _ -> Math.sin(x) }
        f1("cos") { x, _ -> Math.cos(x) }
        f1("tan") { x, _ -> Math.tan(x) }
        f1("atan") { x, _ -> Math.atan(x) }
        f2("atan2") { y, x, _ -> Math.atan2(y, x) }
        f1("asin") { x, p -> if (abs(x) > 1.0) falla(p, "asin(x) solo está definido para |x| ≤ 1"); Math.asin(x) }
        f1("acos") { x, p -> if (abs(x) > 1.0) falla(p, "acos(x) solo está definido para |x| ≤ 1"); Math.acos(x) }
        f1("sinh") { x, _ -> Math.sinh(x) }
        f1("cosh") { x, _ -> Math.cosh(x) }
        f1("tanh") { x, _ -> Math.tanh(x) }
        f1("asinh") { x, _ -> Mat.asinh(x) }
        f1("acosh") { x, p -> if (x < 1.0) falla(p, "acosh(x) solo está definido para x ≥ 1"); Mat.acosh(x) }
        f1("atanh") { x, p -> if (abs(x) >= 1.0) falla(p, "atanh(x) solo está definido para |x| < 1"); Mat.atanh(x) }
        f1("deg") { x, _ -> Math.toDegrees(x) }
        f1("rad") { x, _ -> Math.toRadians(x) }

        // exponenciales, logaritmos y raíces
        f1("exp") { x, _ -> Math.exp(x) }
        f1("ln") { x, p -> if (x <= 0.0) falla(p, "ln(x) solo está definido para x > 0"); Math.log(x) }
        f1("log2") { x, p -> if (x <= 0.0) falla(p, "log2(x) solo está definido para x > 0"); Mat.log2(x) }
        m["log"] = Funcion("log", 1, 2) { a, p ->
            val x = numero("log", a[0], p)
            if (x <= 0.0) falla(p, "log(x) solo está definido para x > 0")
            if (a.size == 1) {
                escalar(Math.log10(x), p)
            } else {
                val b = numero("log", a[1], p)
                if (b <= 0.0 || b == 1.0) falla(p, "la base del logaritmo debe ser positiva y distinta de 1")
                escalar(Mat.logBase(x, b), p)
            }
        }
        f1("sqrt") { x, p -> if (x < 0.0) falla(p, "sqrt(x) con x < 0 no es real (aún no hay números complejos)"); Math.sqrt(x) }
        f1("cbrt") { x, _ -> Math.cbrt(x) }
        f2("root") { x, n, p -> Mat.raiz(x, n, p) }
        f2("pow") { x, y, p -> Mat.potencia(x, y, p) }
        f2("hypot") { x, y, _ -> Math.hypot(x, y) }

        // redondeos, signo y restos
        f1("abs") { x, _ -> abs(x) }
        f1("sign") { x, _ -> if (x > 0.0) 1.0 else if (x < 0.0) -1.0 else 0.0 }
        f1("floor") { x, _ -> Math.floor(x) }
        f1("ceil") { x, _ -> Math.ceil(x) }
        f1("trunc") { x, _ -> Mat.truncar(x) }
        f1("round") { x, _ -> Mat.redondear(x) }
        f2("mod") { a, b, p -> Mat.modulo(a, b, p) }
        f2("rem") { a, b, p -> Mat.resto(a, b, p) }

        // combinatoria exacta
        f1("fact") { n, p -> Mat.factorial(n, p) }
        f2("nCr") { n, k, p -> Mat.combinaciones(n, k, p) }
        f2("nPr") { n, k, p -> Mat.variaciones(n, k, p) }

        // máximo y mínimo de números, vectores o matrices
        agregado("max") { a, b -> if (b > a) b else a }
        agregado("min") { a, b -> if (b < a) b else a }

        // sobre números reales las funciones complejas son triviales (la fase 1B las extiende)
        f1("re") { x, _ -> x }
        f1("im") { _, _ -> 0.0 }
        f1("conj") { x, _ -> x }
        f1("arg") { x, _ -> if (x < 0.0) PI else 0.0 }

        // álgebra lineal: llegan con el módulo de matrices (fase 6)
        sinMatrices("det", 1, 1)
        sinMatrices("rank", 1, 1)
        sinMatrices("trace", 1, 1)
        sinMatrices("cond", 1, 2)
        sinMatrices("matnorm", 1, 2)
        return m
    }
}
