package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/**
 * El análisis de una matriz de coeficientes y el método que se recomienda para A·x = b: [principal], los que [aplicables] (con garantía o con ρ < 1
 * comprobado), los [noAplicables] con su motivo y las [razones] en español.
 */
class Recomendacion internal constructor(
    val principal: MetodoId,
    val aplicables: List<MetodoId>,
    val noAplicables: List<Pair<MetodoId, String>>,
    val razones: List<String>,
    val filas: Int,
    val columnas: Int,
    val simetrica: Boolean,
    val definidaPositiva: Boolean,
    val dominanteFilas: Boolean,
    val dominanteColumnas: Boolean,
    val rango: Int,
    val condicion: Double?,
    val radioJacobi: Double?,
    val radioGaussSeidel: Double?,
    val densidad: Double,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("rango", Valor.Escalar(rango.toDouble())))
        condicion?.let { add(Salida("κ₂(A)", Valor.Escalar(it))) }
        radioJacobi?.let { add(Salida("ρ(T_J)", Valor.Escalar(it))) }
        radioGaussSeidel?.let { add(Salida("ρ(T_GS)", Valor.Escalar(it))) }
        add(Salida("densidad (no nulos)", Valor.Escalar(densidad)))
    }

    override fun toString() = "Recomendacion($principal, aplicables=$aplicables)"
}

/**
 * **Recomendador de método** (SPEC §10) para A·x = b. Se mira la FORMA (cuadrada, alta, ancha), el rango numérico (SVD), la simetría, si es definida
 * positiva (un intento de Cholesky), la dominancia diagonal estricta por filas y por columnas, el condicionamiento y, para n pequeña, los radios
 * espectrales ρ(T_J) y ρ(T_GS) (convergen si y solo si ρ < 1: Varga, *Matrix Iterative Analysis*, teorema 3.1). Reglas:
 *
 * - **ancha o deficiente de rango** → solución de norma mínima (SVD): LU y QR no tienen solución única;
 * - **alta de rango completo** → QR (mínimos cuadrados);
 * - **cuadrada no singular** → LU con pivoteo (con n moderada los directos son los más rápidos y fiables); para n > [LADO_ITERATIVO] y SPD, gradiente
 *   conjugado; y Gauss-Seidel si es dominante. Se explica por qué cada alternativa se aplica o no.
 */
object Recomendador {
    /** Desde este tamaño (n×n densa) tiene sentido preferir un iterativo si A es SPD o dominante. */
    const val LADO_ITERATIVO = 500

    fun de(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<Recomendacion> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        val m = a.filas
        val n = a.columnas
        ctx.reservarCeldas(3L * m * n)
        val densa = MatrizDensa.de(a)
        val cuadrada = m == n
        val rango = when (val r = Rango.de(a, null, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos)
            is Resultado.Exito -> r.valor.rango
        }
        val completo = rango == minOf(m, n)
        val kappa = if (completo) SistemasComunes.condicion(a, ctx) else null
        val simetrica = cuadrada && densa.esSimetrica(TOL_SIMETRIA)
        val spd = simetrica && completo && Cholesky.factorizar(a, ctx) is Resultado.Exito
        val (domFilas, domColumnas) = dominancia(densa)
        val radioJ = if (cuadrada && completo) RadioEspectral.de(a, TipoEstacionario.JACOBI, 1.0, ctx) else null
        val radioGS = if (cuadrada && completo) RadioEspectral.de(a, TipoEstacionario.GAUSS_SEIDEL, 1.0, ctx) else null
        val escala = densa.maxAbs()
        val noNulos = densa.datos.count { abs(it) > 1e-14 * escala }
        val densidad = if (densa.datos.isEmpty()) 0.0 else noNulos.toDouble() / densa.datos.size

        val razones = ArrayList<String>()
        val aplicables = ArrayList<MetodoId>()
        val no = ArrayList<Pair<MetodoId, String>>()
        val avisos = ArrayList<Aviso>()
        val principal: MetodoId
        when {
            !completo || m < n -> {
                principal = MetodoId.MATRICES_MINIMA_NORMA
                aplicables.add(MetodoId.MATRICES_MINIMA_NORMA)
                val porQue = if (m < n) "A es ancha ($m ecuaciones, $n incógnitas): si el sistema es compatible tiene infinitas soluciones" else "A tiene rango $rango < ${minOf(m, n)}: sus columnas o filas son dependientes"
                razones.add("$porQue; la solución de mínimos cuadrados de norma mínima (SVD) es la única bien definida.")
                for (id in listOf(MetodoId.SISTEMAS_LU, MetodoId.SISTEMAS_QR, MetodoId.SISTEMAS_JACOBI, MetodoId.SISTEMAS_GAUSS_SEIDEL, MetodoId.SISTEMAS_SOR, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO)) {
                    no.add(id to "no hay solución única: A no es cuadrada o es singular")
                }
                if (!completo) avisos.add(Aviso(CodigoAviso.MATRIZ_MAL_CONDICIONADA, "A tiene rango numérico $rango de ${minOf(m, n)}: es singular o deficiente de rango; A·x = b no tiene solución única."))
            }
            !cuadrada -> {
                principal = MetodoId.SISTEMAS_QR
                aplicables.addAll(listOf(MetodoId.SISTEMAS_QR, MetodoId.MATRICES_MINIMA_NORMA))
                razones.add("A es alta ($m ecuaciones, $n incógnitas) de rango completo: QR con pivoteo da la solución de mínimos cuadrados (la exacta si el sistema es compatible) sin elevar al cuadrado el condicionamiento.")
                for (id in listOf(MetodoId.SISTEMAS_LU, MetodoId.SISTEMAS_JACOBI, MetodoId.SISTEMAS_GAUSS_SEIDEL, MetodoId.SISTEMAS_SOR, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO)) {
                    no.add(id to "piden una matriz cuadrada")
                }
            }
            else -> {
                aplicables.add(MetodoId.SISTEMAS_LU)
                aplicables.add(MetodoId.SISTEMAS_QR)
                val jacobi = if (radioJ != null) radioJ < 1.0 - 1e-12 else domFilas || domColumnas
                val gs = if (radioGS != null) radioGS < 1.0 - 1e-12 else domFilas || domColumnas || spd
                if (spd) aplicables.add(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO)
                else no.add(MetodoId.SISTEMAS_GRADIENTE_CONJUGADO to if (!simetrica) "A no es simétrica" else "A es simétrica pero no definida positiva")
                if (gs) aplicables.add(MetodoId.SISTEMAS_GAUSS_SEIDEL)
                else no.add(MetodoId.SISTEMAS_GAUSS_SEIDEL to "ρ(T_GS) = ${radioGS?.let { SistemasComunes.f3(it) } ?: "?"} ≥ 1: diverge")
                if (spd || gs) aplicables.add(MetodoId.SISTEMAS_SOR)
                else no.add(MetodoId.SISTEMAS_SOR to "ni es SPD ni Gauss-Seidel converge")
                if (jacobi) aplicables.add(MetodoId.SISTEMAS_JACOBI)
                else no.add(MetodoId.SISTEMAS_JACOBI to "ρ(T_J) = ${radioJ?.let { SistemasComunes.f3(it) } ?: "?"} ≥ 1: diverge")
                principal = when {
                    n > LADO_ITERATIVO && spd -> MetodoId.SISTEMAS_GRADIENTE_CONJUGADO
                    n > LADO_ITERATIVO && (domFilas || domColumnas) -> MetodoId.SISTEMAS_GAUSS_SEIDEL
                    else -> MetodoId.SISTEMAS_LU
                }
                razones.add(
                    if (principal == MetodoId.SISTEMAS_LU) "A es ${n}×$n no singular: LU con pivoteo es el método de referencia (directo, estable y ≈ n³/3 operaciones); con este tamaño no compensa un iterativo."
                    else "A es grande (n = $n) y ${if (spd) "SPD" else "diagonal dominante"}: un iterativo evita las ≈ n³/3 operaciones de la factorización.",
                )
                if (simetrica) razones.add(if (spd) "A es simétrica definida positiva: Cholesky (la mitad de operaciones que LU) y el gradiente conjugado se aplican; el CG termina en ≤ n pasos en aritmética exacta." else "A es simétrica pero NO definida positiva: el gradiente conjugado no se aplica.")
                else razones.add("A no es simétrica: el gradiente conjugado no se aplica.")
                if (domFilas) razones.add("A es estrictamente diagonal dominante por filas: Jacobi y Gauss-Seidel convergen para todo x₀ (Varga, teorema 3.4).")
                else if (domColumnas) razones.add("A es estrictamente diagonal dominante por columnas: Jacobi y Gauss-Seidel convergen para todo x₀.")
                if (radioJ != null) razones.add("ρ(T_J) = ${SistemasComunes.f3(radioJ)}" + (radioGS?.let { ", ρ(T_GS) = ${SistemasComunes.f3(it)}" } ?: "") + ": un método estacionario converge si y solo si su ρ < 1, y el error baja ≈ ρ por iteración.")
                if (kappa != null && kappa > SistemasComunes.KAPPA_AVISO) SistemasComunes.avisoCondicion(kappa)?.let { avisos.add(it) }
            }
        }
        return Resultado.exito(
            Recomendacion(principal, aplicables, no, razones, m, n, simetrica, spd, domFilas, domColumnas, rango, kappa, radioJ, radioGS, densidad),
            CriterioParada.MetodoDirecto, MetodoId.SISTEMAS_RECOMENDADOR, avisos = avisos,
        )
    }

    /** (dominante por filas, dominante por columnas) en sentido estricto: |aᵢᵢ| > Σⱼ≠ᵢ |aᵢⱼ| (o la suma por columnas). */
    private fun dominancia(a: MatrizDensa): Pair<Boolean, Boolean> {
        if (a.filas != a.columnas) return false to false
        val n = a.filas
        var filas = true
        var columnas = true
        for (i in 0 until n) {
            var f = 0.0
            var c = 0.0
            for (j in 0 until n) if (j != i) { f += abs(a[i, j]); c += abs(a[j, i]) }
            if (!(abs(a[i, i]) > f)) filas = false
            if (!(abs(a[i, i]) > c)) columnas = false
        }
        return filas to columnas
    }

}
