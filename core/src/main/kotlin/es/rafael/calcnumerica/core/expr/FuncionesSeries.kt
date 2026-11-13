package es.rafael.calcnumerica.core.expr

/**
 * `sum(expresión, k, desde, hasta)` y `prod(…)` (fase 17D). No son funciones corrientes: su 2.º argumento es el NOMBRE de un índice ligado que no se
 * evalúa; el [Evaluador] y el compilador real las tratan aparte (`Llamada.indiceLigado`). Esta entrada solo las registra (nombre reservado, aridad, catálogo)
 * y explica el error si se escriben mal.
 */
internal object FuncionesSeries {
    val NOMBRES: Set<String> = setOf("sum", "prod")

    fun anadir(m: MutableMap<String, Funcion>) {
        for (n in NOMBRES) {
            m[n] = Funcion(n, 4, 4) { _, p, _ -> falla(p, "«$n»: el 2.º argumento es el NOMBRE del índice, como en $n(k^2, k, 1, 10)") }
        }
    }
}
