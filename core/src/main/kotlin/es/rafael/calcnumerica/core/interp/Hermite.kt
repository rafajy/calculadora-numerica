package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado

/**
 * **Interpolación de Hermite** (Burden y Faires, §3.4, alg. 3.3): el polinomio de grado ≤ 2n − 1 con p(xᵢ) = yᵢ y p′(xᵢ) = y′ᵢ en n nodos
 * distintos. Son las diferencias divididas sobre los nodos DUPLICADOS z = (x₀, x₀, x₁, x₁, …), tomando f[xᵢ, xᵢ] = y′ᵢ; el resultado es un
 * [PolinomioNewton] con nodos repetidos (misma evaluación anidada y misma copia a precisión completa).
 */
object Hermite {
    fun interpolar(
        x: DoubleArray,
        y: DoubleArray,
        derivadas: DoubleArray,
        evaluarEn: DoubleArray = DoubleArray(0),
        ctx: ContextoCalculo = ComunInterpolacion.porOmision(),
    ): Resultado<ResultadoInterpolacion> {
        ComunInterpolacion.validar(x, y, 1, ordenadas = false)?.let { return Resultado.fallo(it) }
        if (derivadas.size != x.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("derivadas", "hace falta una derivada por nodo: hay ${x.size} nodos y ${derivadas.size} derivadas"))
        derivadas.indexOfFirst { !it.isFinite() }.takeIf { it >= 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("derivadas", "la derivada del punto ${it + 1} no es finita")) }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        val n = x.size
        ctx.reservarCeldas(4L * n)
        val z = DoubleArray(2 * n) { x[it / 2] }
        val c = DoubleArray(2 * n) { y[it / 2] }
        // orden 1: en un nodo doble es la derivada; entre nodos distintos, el cociente de siempre (de derecha a izquierda, en sitio)
        for (i in 2 * n - 1 downTo 1) c[i] = if (i % 2 == 1) derivadas[i / 2] else (c[i] - c[i - 1]) / (z[i] - z[i - 1])
        for (j in 2 until 2 * n) {
            ctx.punto()
            for (i in 2 * n - 1 downTo j) c[i] = (c[i] - c[i - 1]) / (z[i] - z[i - j])
        }
        return ComunInterpolacion.cerrar(MetodoId.INTERP_HERMITE, PolinomioNewton(z, c, esHermite = true), x, y, evaluarEn, ctx, derivadas = derivadas)
    }
}
