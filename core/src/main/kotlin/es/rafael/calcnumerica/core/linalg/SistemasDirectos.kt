package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/**
 * La solución x de A·x = b de cualquier método de sistemas, con los números que la acompañan: la norma del residuo ‖b − A·x‖₂, el error hacia atrás
 * η (ver [SistemasComunes.errorHaciaAtras]), el número de condición κ₂(A) si se pudo calcular y el radio espectral ρ de la iteración (métodos
 * iterativos con n pequeño).
 */
class SolucionSistema internal constructor(
    val x: Valor.Vector,
    val residuoNorma2: Double,
    val errorHaciaAtras: Double,
    val condicion: Double? = null,
    val radioEspectral: Double? = null,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("x", x))
        add(Salida("‖b − A·x‖₂", Valor.Escalar(residuoNorma2)))
        add(Salida("error hacia atrás η", Valor.Escalar(errorHaciaAtras)))
        condicion?.let { add(Salida("κ₂(A)", Valor.Escalar(it))) }
        radioEspectral?.let { add(Salida("ρ de la iteración", Valor.Escalar(it))) }
    }

    override fun toString() = "SolucionSistema(η=$errorHaciaAtras, κ=$condicion)"
}

/** Comprobaciones y medidas que comparten todos los métodos de sistemas lineales. */
internal object SistemasComunes {
    /** Por encima de este κ₂ se avisa de que se pierden cifras (≈ ½ de las 16 de un double). */
    const val KAPPA_AVISO = 1e8

    /** Hasta este lado se calcula κ₂ con la SVD en cada resolución (es O(n³) con constante grande). */
    const val LADO_MAXIMO_CONDICION = 100

    /** Hasta este lado se calcula el radio espectral de las iteraciones (Schur real, O(n³)). */
    const val LADO_MAXIMO_RADIO = 60

    /** Valida A y b (finitos, dimensiones); [cuadrada] pide además n×n. */
    fun validar(a: Valor.Matriz, b: DoubleArray, cuadrada: Boolean): ErrorNumerico? {
        Entrada.problema(a)?.let { return it }
        if (cuadrada) Entrada.cuadrada(a)?.let { return it }
        if (b.size != a.filas) return ErrorNumerico.ProblemaIncompatible("b tiene ${b.size} elementos y A tiene ${a.filas} filas")
        if (b.any { !it.isFinite() }) return ErrorNumerico.ParametroInvalido("b", "contiene NaN o infinitos")
        return null
    }

    /** r = b − A·x. */
    fun residuo(a: MatrizDensa, x: DoubleArray, b: DoubleArray): DoubleArray = DoubleArray(a.filas) { i ->
        var s = b[i]
        for (j in 0 until a.columnas) s -= a[i, j] * x[j]
        s
    }

    /**
     * El **error hacia atrás normwise** η = ‖b − A·x‖∞ / (‖A‖∞‖x‖∞ + ‖b‖∞) (Rigal y Gaches, 1967; Higham, *Accuracy and Stability*, teorema 7.1):
     * es el tamaño relativo de la menor perturbación de A y b para la que x es la solución EXACTA. No depende de la escala del problema, y un
     * método estable lo deja en ≈ ε. 0 si el denominador es 0 (x = 0 y b = 0).
     */
    fun errorHaciaAtras(a: MatrizDensa, r: DoubleArray, x: DoubleArray, b: DoubleArray): Double {
        val denom = Normas.normaInf(a) * Normas.normaInf(x) + Normas.normaInf(b)
        return if (denom == 0.0) 0.0 else Normas.normaInf(r) / denom
    }

    /** κ₂(A) por la SVD, o `null` si A es demasiado grande para pagarlo, singular o no se pudo calcular. */
    fun condicion(a: Valor.Matriz, ctx: ContextoCalculo): Double? {
        if (minOf(a.filas, a.columnas) > LADO_MAXIMO_CONDICION) return null
        val r = Condicion.de(a, TipoNorma.DOS, ctx) as? Resultado.Exito ?: return null
        return r.valor.valor.takeIf { it.isFinite() }
    }

    fun avisoCondicion(kappa: Double?): Aviso? =
        if (kappa != null && kappa > KAPPA_AVISO) {
            Aviso(
                CodigoAviso.MATRIZ_MAL_CONDICIONADA,
                "κ₂(A) ≈ ${"%.3g".formatearRaiz(kappa)}: el sistema está mal condicionado, se pierden ≈ ${log10(kappa).toInt()} cifras decimales y x puede tener solo ≈ ${max(0, 16 - log10(kappa).toInt())} correctas aunque el residuo sea diminuto.",
            )
        } else {
            null
        }

    fun f3(x: Double) = "%.3g".formatearRaiz(x)
}

/**
 * **Sistemas lineales directos** A·x = b (SPEC §10).
 *
 * - [lu]: eliminación de Gauss con pivoteo parcial, P·A = L·U y dos sustituciones (Golub y Van Loan, *Matrix Computations*, alg. 3.4.1 y 3.1.1-3.1.2).
 *   Una matriz singular (algún pivote ≤ n·ε·máx|aᵢⱼ|, relativo a la escala) es un error tipado que remite a QR y a la solución de norma mínima, no una
 *   «solución» de números enormes.
 * - [qr]: QR de Householder con pivoteo de columnas (Businger y Golub, 1965) y x = P·R⁻¹·Qᵀ·b: la solución de MÍNIMOS CUADRADOS de un sistema alto
 *   (m ≥ n) de rango completo, que es la solución exacta si es compatible; no eleva al cuadrado el condicionamiento como las ecuaciones normales.
 *
 * Ambos informan del error hacia atrás η (que un método estable deja en ≈ ε), de κ₂(A) y de una cota κ₂·η del error relativo de x (sistemas
 * cuadrados). «Un residuo pequeño NO certifica una solución precisa»: con κ grande lo dicen en un aviso.
 */
object SistemasLineales {
    fun lu(a: Valor.Matriz, b: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> {
        SistemasComunes.validar(a, b, cuadrada = true)?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(3L * n * n)
        val densa = MatrizDensa.de(a)
        val f = LU.factorizarDensa(densa, ctx)
        if (f.singular) {
            return Resultado.fallo(
                ErrorNumerico.MatrizSingular(
                    "algún pivote de la eliminación es ≤ n·ε·máx|aᵢⱼ|: A·x = b no tiene solución única. Pruebe QR (mínimos cuadrados) o la solución de norma mínima de «Álgebra +», que sí dan una respuesta con sentido",
                ),
            )
        }
        val x = LU.resolver(f, b)
        return cerrar(a, densa, b, x, MetodoId.SISTEMAS_LU, ctx, cuadrada = true, avisos = emptyList())
    }

    fun qr(a: Valor.Matriz, b: DoubleArray, ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> {
        SistemasComunes.validar(a, b, cuadrada = false)?.let { return Resultado.fallo(it) }
        val m = a.filas
        val n = a.columnas
        if (m < n) {
            return Resultado.fallo(
                ErrorNumerico.ProblemaIncompatible(
                    "el sistema tiene menos ecuaciones ($m) que incógnitas ($n): si es compatible tiene infinitas soluciones. QR no da una; use la solución de norma mínima de «Álgebra +»",
                ),
            )
        }
        ctx.reservarCeldas(3L * m * m + 2L * m * n)
        val densa = MatrizDensa.de(a)
        val perm = IntArray(n) { it }
        val f = QR.reflexiones(densa.copia(), ctx, perm)
        val r11 = abs(f.r[0, 0])
        val tolRango = max(m, n) * EPS * r11
        var rango = 0
        while (rango < n && abs(f.r[rango, rango]) > tolRango) rango++
        if (r11 == 0.0 || rango < n) {
            return Resultado.fallo(
                ErrorNumerico.MatrizSingular(
                    "las columnas de A son linealmente dependientes (rango numérico $rango de $n): los mínimos cuadrados no tienen solución única. Use la solución de norma mínima de «Álgebra +»",
                ),
            )
        }
        // y = Qᵀ·b (las n primeras componentes), R·z = y por sustitución hacia atrás, x = P·z
        val z = DoubleArray(n)
        for (i in 0 until n) {
            var s = 0.0
            for (k in 0 until m) s += f.q[k, i] * b[k]
            z[i] = s
        }
        for (i in n - 1 downTo 0) {
            var s = z[i]
            for (j in i + 1 until n) s -= f.r[i, j] * z[j]
            z[i] = s / f.r[i, i]
        }
        val x = DoubleArray(n)
        for (j in 0 until n) x[perm[j]] = z[j]
        return cerrar(a, densa, b, x, MetodoId.SISTEMAS_QR, ctx, cuadrada = m == n, avisos = emptyList())
    }

    private fun cerrar(
        a: Valor.Matriz, densa: MatrizDensa, b: DoubleArray, x: DoubleArray, metodo: MetodoId, ctx: ContextoCalculo, cuadrada: Boolean, avisos: List<Aviso>,
    ): Resultado<SolucionSistema> {
        val m = a.filas
        val n = a.columnas
        val r = SistemasComunes.residuo(densa, x, b)
        val eta = SistemasComunes.errorHaciaAtras(densa, r, x, b)
        val r2 = Normas.norma2(r)
        val b2 = Normas.norma2(b)
        val kappa = SistemasComunes.condicion(a, ctx)
        val todos = ArrayList(avisos)
        SistemasComunes.avisoCondicion(kappa)?.let { todos.add(it) }
        val tolerancia = 1000.0 * max(m, n) * EPS
        val comprobacion: Comprobacion
        if (cuadrada) {
            comprobacion = Comprobacion("error hacia atrás ‖b − A·x‖∞/(‖A‖∞‖x‖∞ + ‖b‖∞) ≤ 1000·n·ε", eta <= tolerancia, eta)
        } else {
            // mínimos cuadrados: el residuo no es 0, lo que se anula es Aᵀ·r (ecuaciones normales)
            val atr = DoubleArray(n) { j -> (0 until m).sumOf { i -> densa[i, j] * r[i] } }
            val normaA = Normas.normaInf(densa)
            val escala = normaA * (normaA * Normas.normaInf(x) + Normas.normaInf(r))
            val desvio = if (escala == 0.0) 0.0 else Normas.normaInf(atr) / escala
            comprobacion = Comprobacion("ecuaciones normales ‖Aᵀ·(b − A·x)‖∞/(‖A‖∞(‖A‖∞‖x‖∞ + ‖r‖∞)) ≤ 1000·máx(m,n)·ε", desvio <= tolerancia, desvio)
            if (r2 > 1000.0 * m * EPS * max(b2, 1e-300)) {
                todos.add(
                    Aviso(
                        CodigoAviso.GENERAL,
                        "El sistema es incompatible (sobredeterminado): x es la solución de mínimos cuadrados, la que minimiza ‖A·x − b‖₂; el residuo ‖b − A·x‖₂ = ${SistemasComunes.f3(r2)} no es 0.",
                    ),
                )
            }
        }
        val error = if (cuadrada && kappa != null) (kappa * eta).takeIf { it.isFinite() }?.let { ErrorEstimado(null, it, OrigenError.COTA_TEORICA) } else null
        return Resultado.exito(
            SolucionSistema(Valor.Vector(x), r2, eta, kappa), CriterioParada.MetodoDirecto, metodo,
            errorEstimado = error,
            residuo = Residuo(r2, b2, "‖b − A·x‖₂"),
            avisos = todos,
            comprobacion = comprobacion,
        )
    }
}
