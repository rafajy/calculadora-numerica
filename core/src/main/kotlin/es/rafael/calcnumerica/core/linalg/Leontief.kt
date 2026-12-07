package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * El modelo de Leontief resuelto: la producción [produccion] de cada sector, la inversa de Leontief (I − A)⁻¹, los multiplicadores de producción
 * (las sumas de sus columnas: cuánto hay que producir en total por cada unidad de demanda final de ese sector), ρ(A) y los menores de
 * Hawkins–Simon.
 */
class ModeloLeontief internal constructor(
    val produccion: Valor.Vector,
    val inversa: Valor.Matriz,
    val multiplicadores: Valor.Vector,
    val radio: Double,
    val menores: DoubleArray,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("x (producción)", produccion), Salida("(I − A)⁻¹", inversa), Salida("multiplicadores", multiplicadores), Salida("ρ(A)", Valor.Escalar(radio)),
    )

    override fun toString() = "ModeloLeontief(ρ = $radio)"
}

/**
 * **Modelo input-output de Leontief** (fase 28F; Leontief, *Rev. Econ. Stat.* 18, 1936; Lay, *Linear Algebra and Its Applications*, §2.6):
 * con la matriz de coeficientes técnicos A (aᵢⱼ = lo que el sector i aporta por unidad producida en el j) y la demanda final d, la producción x
 * cumple x = A·x + d, es decir, (I − A)·x = d.
 * - **Condición de productividad**: A ≥ 0 y ρ(A) < 1 (radio espectral por la forma de Schur, 6C). Entonces (I − A)⁻¹ = I + A + A² + … ≥ 0 y toda
 *   demanda d ≥ 0 tiene una producción x ≥ 0. Equivale a la de Hawkins y Simon (*Econometrica* 17, 1949): todos los menores principales
 *   iniciales de I − A son positivos, que se calcula también como comprobación.
 * - x por LU con pivoteo (6A) y la inversa de Leontief columna a columna; residuo ‖(I − A)x − d‖.
 * Un coeficiente negativo, o ρ(A) ≥ 1 (la economía consume más de lo que produce), es un error tipado.
 */
object Leontief {
    private const val EPS = 2.220446049250313e-16

    fun resolver(a: Valor.Matriz, d: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ModeloLeontief> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        if (d.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("d", "la demanda final debe tener $n componentes, una por sector"))
        if (d.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("d", "tiene componentes que no son números finitos"))
        val m = MatrizDensa.de(a)
        for (i in 0 until n) for (j in 0 until n) if (m[i, j] < 0) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("A", "los coeficientes técnicos no pueden ser negativos (a${i + 1}${j + 1} = ${m[i, j]})"))
        }
        // ρ(A) por la forma de Schur
        val schur = SchurReal.factorizar(a, ctx) as? Resultado.Exito ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudieron calcular los valores propios de A"))
        val v = schur.valor.valores
        val radio = (0 until v.tamano).maxOfOrNull { hypot(v.re(it), v.im(it)) } ?: 0.0
        if (radio >= 1 - 1e-12) {
            return Resultado.fallo(
                ErrorNumerico.ProblemaIncompatible(
                    "la economía no es productiva: ρ(A) = ${"%.6g".formatearRaiz(radio)} ≥ 1 (los sectores consumen al menos lo que producen), así que (I − A)⁻¹ no es ≥ 0 y no hay producción para cualquier demanda",
                ),
            )
        }
        val iMenosA = MatrizDensa(n, n)
        for (i in 0 until n) for (j in 0 until n) iMenosA[i, j] = (if (i == j) 1.0 else 0.0) - m[i, j]
        val lu = LU.factorizarDensa(iMenosA, ctx)
        if (lu.singular) return Resultado.fallo(ErrorNumerico.MatrizSingular("I − A es singular"))
        val x = LU.resolver(lu, d)
        val inversa = FuncionesMatriz.inversa(iMenosA, ctx) ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("I − A es singular"))
        val multiplicadores = DoubleArray(n) { j -> (0 until n).sumOf { i -> inversa[i, j] } }
        // residuo verdadero y Hawkins–Simon (menores principales iniciales de I − A, por la LU sin pivoteo: productos de pivotes)
        var residuo = 0.0
        var escala = 0.0
        for (i in 0 until n) {
            var s = -d[i]
            var e = abs(d[i])
            for (j in 0 until n) {
                s += iMenosA[i, j] * x[j]
                e += abs(iMenosA[i, j] * x[j])
            }
            residuo = max(residuo, abs(s))
            escala = max(escala, e)
        }
        val menores = menoresPrincipales(iMenosA)
        val hawkinsSimon = menores.all { it > 0 }
        val avisos = ArrayList<Aviso>()
        if (d.any { it < 0 }) avisos.add(Aviso(CodigoAviso.GENERAL, "La demanda final tiene componentes negativas: la producción puede salir negativa en algún sector."))
        if (!hawkinsSimon) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "ρ(A) < 1 pero algún menor de Hawkins–Simon no sale positivo: la economía está al borde de no ser productiva."))
        if (radio > 0.95) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "ρ(A) = ${"%.4g".formatearRaiz(radio)} está cerca de 1: la producción es muy sensible a la demanda (los multiplicadores son grandes)."))
        return Resultado.exito(
            ModeloLeontief(Valor.Vector(x), inversa.aValor(), Valor.Vector(multiplicadores), radio, menores),
            CriterioParada.MetodoDirecto, MetodoId.SISTEMAS_LEONTIEF,
            residuo = Residuo(residuo, escala, "‖(I − A)·x − d‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("ρ(A) < 1 y Hawkins–Simon (menores principales de I − A > 0); residuo ≤ 16·n·ε·escala", hawkinsSimon && residuo <= 16 * n * EPS * max(escala, Double.MIN_VALUE), residuo / max(escala, Double.MIN_VALUE)),
        )
    }

    /** Los menores principales iniciales det((I − A)[1..k, 1..k]), k = 1…n, por eliminación sin pivoteo (los productos de los pivotes). */
    private fun menoresPrincipales(b: MatrizDensa): DoubleArray {
        val n = b.filas
        val m = b.copia()
        val r = DoubleArray(n)
        var producto = 1.0
        for (k in 0 until n) {
            val p = m[k, k]
            producto *= p
            r[k] = producto
            if (p == 0.0) {
                for (q in k + 1 until n) r[q] = 0.0
                return r
            }
            for (i in k + 1 until n) {
                val f = m[i, k] / p
                for (j in k until n) m[i, j] -= f * m[k, j]
            }
        }
        return r
    }
}
