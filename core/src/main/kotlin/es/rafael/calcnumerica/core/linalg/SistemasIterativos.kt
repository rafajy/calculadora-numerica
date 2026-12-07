package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System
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
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Lo que se puede elegir de un método iterativo: la aproximación inicial [x0] (`null`: el vector nulo), la [tolerancia] sobre el error hacia atrás
 * η = ‖b − A·x‖∞/(‖A‖∞‖x‖∞ + ‖b‖∞) —que no depende de la escala del problema— y el máximo de iteraciones.
 */
class OpcionesIterativas(val x0: DoubleArray? = null, val tolerancia: Double = 1e-10, val maxIteraciones: Int = 1000)

internal enum class TipoEstacionario(val metodo: MetodoId, val nombre: String) {
    JACOBI(MetodoId.SISTEMAS_JACOBI, "Jacobi"),
    GAUSS_SEIDEL(MetodoId.SISTEMAS_GAUSS_SEIDEL, "Gauss-Seidel"),
    SOR(MetodoId.SISTEMAS_SOR, "SOR"),
}

/**
 * El **radio espectral** ρ(T) de la matriz de una iteración estacionaria x⁽ᵏ⁺¹⁾ = T·x⁽ᵏ⁾ + c (Varga, *Matrix Iterative Analysis*, 2.ª ed., cap. 3): el
 * método converge para TODO x₀ si y solo si ρ(T) < 1, y el error se reduce ≈ ρ por iteración. Con A = D + L + U (diagonal, estrictamente inferior y
 * superior): T_J = −D⁻¹(L + U), T_GS = −(D + L)⁻¹U, T_SOR(ω) = (D + ωL)⁻¹((1 − ω)D − ωU). Se calcula con los valores propios de la forma de Schur real
 * (solo para n ≤ [SistemasComunes.LADO_MAXIMO_RADIO]).
 */
internal object RadioEspectral {
    /** Los valores propios de T, o `null` si A es grande, tiene un cero en la diagonal o el cálculo no converge. */
    fun valores(a: Valor.Matriz, tipo: TipoEstacionario, omega: Double, ctx: ContextoCalculo): Valor.VectorComplejo? {
        val n = a.filas
        if (a.filas != a.columnas || n > SistemasComunes.LADO_MAXIMO_RADIO) return null
        val densa = MatrizDensa.de(a)
        for (i in 0 until n) if (densa[i, i] == 0.0) return null
        val t = MatrizDensa(n, n)
        if (tipo == TipoEstacionario.JACOBI) {
            for (i in 0 until n) for (j in 0 until n) if (i != j) t[i, j] = -densa[i, j] / densa[i, i]
        } else {
            val w = if (tipo == TipoEstacionario.GAUSS_SEIDEL) 1.0 else omega
            // M = D + ωL (triangular inferior), N = (1 − ω)D − ωU; T = M⁻¹N por sustitución hacia delante, columna a columna
            for (j in 0 until n) {
                for (i in 0 until n) {
                    var s = when {
                        i == j -> (1.0 - w) * densa[i, i]
                        i < j -> -w * densa[i, j]
                        else -> 0.0
                    }
                    for (k in 0 until i) s -= w * densa[i, k] * t[k, j]
                    t[i, j] = s / densa[i, i]
                }
            }
        }
        return (SchurReal.factorizar(t.aValor(), ctx) as? Resultado.Exito)?.valor?.valores
    }

    fun radio(v: Valor.VectorComplejo): Double = (0 until v.tamano).maxOfOrNull { hypot(v.re(it), v.im(it)) } ?: 0.0

    fun de(a: Valor.Matriz, tipo: TipoEstacionario, omega: Double, ctx: ContextoCalculo): Double? = valores(a, tipo, omega, ctx)?.let { radio(it) }
}

private class Iteracion(
    val x: DoubleArray,
    val iteraciones: Int,
    val eta: Double,
    val r2: Double,
    val converge: Boolean,
    val diverge: Boolean,
    val filas: List<DoubleArray>,
)

/**
 * Los métodos iterativos estacionarios de **Jacobi**, **Gauss-Seidel** y **SOR** (Varga 1962; Young 1950; Golub y Van Loan, 4.ª ed., §11.2): se
 * parte A = D + L + U y en cada paso se resuelve la ecuación i para xᵢ, con las componentes viejas (Jacobi) o ya actualizadas (Gauss-Seidel), y
 * SOR mezcla el resultado con el valor anterior con el factor de relajación ω (ω = 1 es Gauss-Seidel).
 *
 * El criterio de parada es el error hacia atrás η calculado con el residuo VERDADERO b − A·x en cada paso (no con una recurrencia), de modo que no
 * depende de la escala. Un método que se aleja (residuo × 10¹² respecto al inicial) se detiene como «diverge» con el radio espectral, y agotar las
 * iteraciones es un [Resultado.Fallo], nunca un resultado.
 */
internal object Estacionario {
    fun resolver(tipo: TipoEstacionario, a: Valor.Matriz, b: DoubleArray, omega: Double, op: OpcionesIterativas, ctx: ContextoCalculo): Resultado<SolucionSistema> {
        validarOpciones(a, b, op)?.let { return Resultado.fallo(it) }
        if (tipo == TipoEstacionario.SOR) validarOmega(omega)?.let { return Resultado.fallo(it) }
        val n = a.filas
        val densa = MatrizDensa.de(a)
        diagonalNula(densa, tipo)?.let { return Resultado.fallo(it) }
        if (Normas.normaInf(b) == 0.0) return cero(n, tipo.metodo)
        val x0 = op.x0?.copyOf() ?: DoubleArray(n)
        val rho = RadioEspectral.de(a, tipo, omega, ctx)
        val it = iterar(tipo, densa, b, omega, x0, op, ctx)
        return cerrar(it, rho, a, b, op, tipo.metodo, tipo.nombre, ctx)
    }

    fun validarOpciones(a: Valor.Matriz, b: DoubleArray, op: OpcionesIterativas): ErrorNumerico? {
        SistemasComunes.validar(a, b, cuadrada = true)?.let { return it }
        if (!(op.tolerancia.isFinite() && op.tolerancia >= 8.0 * EPS && op.tolerancia < 1.0)) {
            return ErrorNumerico.ParametroInvalido("tolerancia", "debe estar entre 8·ε ≈ 1,8e-15 y 1: el error hacia atrás no puede bajar de ≈ ε con doubles")
        }
        if (op.maxIteraciones !in 1..10_000_000) return ErrorNumerico.ParametroInvalido("máximo de iteraciones", "debe ser un entero entre 1 y 10 000 000")
        op.x0?.let { x0 ->
            if (x0.size != a.filas) return ErrorNumerico.ProblemaIncompatible("x₀ tiene ${x0.size} elementos y A es ${a.filas}×${a.filas}")
            if (x0.any { !it.isFinite() }) return ErrorNumerico.ParametroInvalido("x₀", "contiene NaN o infinitos")
        }
        return null
    }

    fun validarOmega(omega: Double): ErrorNumerico? =
        if (omega.isFinite() && omega > 0.0 && omega < 2.0) null else ErrorNumerico.ParametroInvalido("ω", "debe estar estrictamente entre 0 y 2 (Kahan: fuera de (0, 2) SOR no converge nunca)")

    private fun diagonalNula(a: MatrizDensa, tipo: TipoEstacionario): ErrorNumerico? {
        val umbral = a.filas * EPS * a.maxAbs()
        for (i in 0 until a.filas) {
            if (abs(a[i, i]) <= umbral) {
                return ErrorNumerico.RupturaMetodo("el elemento diagonal a${i + 1}${i + 1} es 0 (o casi): ${tipo.nombre} divide por la diagonal. Reordene las ecuaciones para que no haya ceros en ella o use un método directo")
            }
        }
        return null
    }

    fun cero(n: Int, metodo: MetodoId): Resultado<SolucionSistema> =
        Resultado.exito(SolucionSistema(Valor.Vector(DoubleArray(n)), 0.0, 0.0), CriterioParada.Exacto, metodo, residuo = Residuo(0.0, 0.0, "‖b − A·x‖₂"), avisos = listOf(Aviso(CodigoAviso.GENERAL, "b = 0: la solución es x = 0, exacta.")))

    /** Las iteraciones (sin construir resultado): las usa también el barrido de ω. */
    private fun iterar(tipo: TipoEstacionario, a: MatrizDensa, b: DoubleArray, omega: Double, x0: DoubleArray, op: OpcionesIterativas, ctx: ContextoCalculo, conTraza: Boolean = true): Iteracion {
        val n = a.filas
        val x = x0
        val w = if (tipo == TipoEstacionario.GAUSS_SEIDEL) 1.0 else omega
        val viejo = DoubleArray(n)
        val normaB = Normas.normaInf(b)
        var r = SistemasComunes.residuo(a, x, b)
        var eta = SistemasComunes.errorHaciaAtras(a, r, x, b)
        val normaR0 = Normas.normaInf(r)
        val filas = ArrayList<DoubleArray>()
        if (eta <= op.tolerancia) return Iteracion(x, 0, eta, Normas.norma2(r), true, false, filas)
        for (k in 1..op.maxIteraciones) {
            ctx.punto()
            var salto = 0.0
            if (tipo == TipoEstacionario.JACOBI) {
                System.arraycopy(x, 0, viejo, 0, n)
                for (i in 0 until n) {
                    var s = b[i]
                    for (j in 0 until n) if (j != i) s -= a[i, j] * viejo[j]
                    x[i] = s / a[i, i]
                    salto = max(salto, abs(x[i] - viejo[i]))
                }
            } else {
                for (i in 0 until n) {
                    var s = b[i]
                    for (j in 0 until n) if (j != i) s -= a[i, j] * x[j]
                    val nuevo = (1.0 - w) * x[i] + w * s / a[i, i]
                    salto = max(salto, abs(nuevo - x[i]))
                    x[i] = nuevo
                }
            }
            r = SistemasComunes.residuo(a, x, b)
            eta = SistemasComunes.errorHaciaAtras(a, r, x, b)
            val normaR = Normas.normaInf(r)
            if (conTraza) filas.add(doubleArrayOf(k.toDouble(), normaR, salto, eta))
            if (!eta.isFinite() || !normaR.isFinite() || normaR > 1e12 * max(normaB, normaR0)) return Iteracion(x, k, eta, Normas.norma2(r), false, true, filas)
            if (eta <= op.tolerancia) return Iteracion(x, k, eta, Normas.norma2(r), true, false, filas)
        }
        return Iteracion(x, op.maxIteraciones, eta, Normas.norma2(r), false, false, filas)
    }

    /** ¿Converge con este ω y cuántos pasos necesita? (sin traza: para el barrido). Devuelve (iteraciones, η) o (−1, η) si no converge. */
    fun pasos(a: MatrizDensa, b: DoubleArray, omega: Double, op: OpcionesIterativas, ctx: ContextoCalculo): Pair<Int, Double> {
        val it = iterar(TipoEstacionario.SOR, a, b, omega, op.x0?.copyOf() ?: DoubleArray(a.filas), op, ctx, conTraza = false)
        return (if (it.converge) it.iteraciones else -1) to it.eta
    }

    private fun cerrar(
        it: Iteracion, rho: Double?, a: Valor.Matriz, b: DoubleArray, op: OpcionesIterativas, metodo: MetodoId, nombre: String, ctx: ContextoCalculo,
    ): Resultado<SolucionSistema> {
        val traza = trazaDe(it.filas)
        val textoRho = rho?.let { r -> "ρ(T) = ${SistemasComunes.f3(r)}" + if (r >= 1.0) " ≥ 1: la iteración no converge para este sistema" else "" }
        if (it.diverge) {
            return Resultado.fallo(
                ErrorNumerico.NoConverge(it.iteraciones, op.maxIteraciones, "el residuo crece sin control" + (textoRho?.let { t -> "; $t" } ?: "") + ". Compruebe la dominancia diagonal o use un método directo", diverge = true),
                Valor.Vector(it.x), it.iteraciones, 0L, emptyList(), traza,
            )
        }
        if (!it.converge) {
            return Resultado.fallo(
                ErrorNumerico.NoConverge(it.iteraciones, op.maxIteraciones, "error hacia atrás η = ${SistemasComunes.f3(it.eta)} frente a la tolerancia ${SistemasComunes.f3(op.tolerancia)}" + (textoRho?.let { t -> "; $t" } ?: "")),
                Valor.Vector(it.x), it.iteraciones, 0L, emptyList(), traza,
            )
        }
        val kappa = SistemasComunes.condicion(a, ctx)
        return exitoIterativo(it.x, it.iteraciones, it.eta, it.r2, kappa, rho, op, metodo, nombre, b, traza)
    }
}

/** Comprime una traza muy larga a ≈ 400 filas (conserva la primera y la última). */
internal fun trazaDe(filas: List<DoubleArray>): Traza? {
    if (filas.isEmpty()) return null
    val paso = (filas.size + 399) / 400
    val elegidas = if (paso <= 1) filas else filas.filterIndexed { i, _ -> i % paso == 0 || i == filas.lastIndex }
    return Traza(listOf("iteración", "‖r‖∞", "‖Δx‖∞", "error hacia atrás η"), elegidas)
}

internal fun exitoIterativo(
    x: DoubleArray, iteraciones: Int, eta: Double, r2: Double, kappa: Double?, rho: Double?, op: OpcionesIterativas, metodo: MetodoId, nombre: String,
    b: DoubleArray, traza: Traza?,
): Resultado<SolucionSistema> {
    val avisos = ArrayList<Aviso>()
    if (rho != null && rho < 1.0 && rho > 0.0) {
        avisos.add(Aviso(CodigoAviso.GENERAL, "ρ(T) = ${SistemasComunes.f3(rho)}: el error se reduce ≈ ×${SistemasComunes.f3(rho)} por iteración (≈ ${SistemasComunes.f3(ln(10.0) / -ln(rho))} iteraciones por cifra decimal)."))
    }
    SistemasComunes.avisoCondicion(kappa)?.let { avisos.add(it) }
    val error = kappa?.let { (it * eta).takeIf { v -> v.isFinite() } }?.let { ErrorEstimado(null, it, OrigenError.COTA_TEORICA) }
    return Resultado.exito(
        SolucionSistema(Valor.Vector(x), r2, eta, kappa, rho), CriterioParada.ResiduoPequeno(op.tolerancia), metodo,
        errorEstimado = error,
        residuo = Residuo(r2, Normas.norma2(b), "‖b − A·x‖₂ (recalculado)"),
        iteraciones = iteraciones,
        avisos = avisos,
        comprobacion = Comprobacion("residuo verdadero recalculado: ‖b − A·x‖∞/(‖A‖∞‖x‖∞ + ‖b‖∞) ≤ ${SistemasComunes.f3(op.tolerancia)} ($nombre)", eta <= op.tolerancia, eta),
        traza = traza,
    )
}

/** **Jacobi** (SPEC §10): x⁽ᵏ⁺¹⁾ = D⁻¹(b − (L + U)x⁽ᵏ⁾). Converge si A es estrictamente diagonal dominante (por filas o por columnas) y, en general, si ρ(T_J) < 1. */
object Jacobi {
    fun resolver(a: Valor.Matriz, b: DoubleArray, opciones: OpcionesIterativas = OpcionesIterativas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> =
        Estacionario.resolver(TipoEstacionario.JACOBI, a, b, 1.0, opciones, ctx)
}

/** **Gauss-Seidel** (SPEC §10): como Jacobi pero usa las componentes ya actualizadas. Converge si A es estrictamente diagonal dominante o simétrica definida positiva. */
object GaussSeidel {
    fun resolver(a: Valor.Matriz, b: DoubleArray, opciones: OpcionesIterativas = OpcionesIterativas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> =
        Estacionario.resolver(TipoEstacionario.GAUSS_SEIDEL, a, b, 1.0, opciones, ctx)
}

/**
 * El resultado de explorar ω en SOR: para cada ω de la rejilla, las iteraciones que necesita (−1: no converge) y su error hacia atrás final.
 * [omegaTeorico] es el ω óptimo de Young (si A es consistentemente ordenada y T_J tiene el espectro real).
 */
class BarridoOmega internal constructor(
    val omegas: DoubleArray,
    val iteraciones: IntArray,
    val etas: DoubleArray,
    val mejorOmega: Double,
    val mejorIteraciones: Int,
    val omegaTeorico: Double?,
    val radioJacobi: Double?,
) : ConSalidas {
    /** Las iteraciones con el ω de la rejilla más cercano a [omega] (≤ 1e-9), o `null` si no está o no converge. */
    fun iteracionesEn(omega: Double): Int? {
        val k = omegas.indices.firstOrNull { abs(omegas[it] - omega) <= 1e-9 } ?: return null
        return iteraciones[k].takeIf { it >= 0 }
    }

    override fun salidas(): List<Salida> = buildList {
        add(Salida("ω con menos iteraciones", Valor.Escalar(mejorOmega)))
        add(Salida("iteraciones de ese ω", Valor.Escalar(mejorIteraciones.toDouble())))
        omegaTeorico?.let { add(Salida("ω óptimo de Young", Valor.Escalar(it))) }
        radioJacobi?.let { add(Salida("ρ(T_J)", Valor.Escalar(it))) }
        add(
            Salida(
                "barrido",
                Valor.Tabla(listOf("ω", "iteraciones", "error hacia atrás", "convergió"), omegas.indices.map { k -> doubleArrayOf(omegas[k], iteraciones[k].toDouble(), etas[k], if (iteraciones[k] >= 0) 1.0 else 0.0) }),
            ),
        )
    }

    override fun toString() = "BarridoOmega(mejor ω=$mejorOmega, $mejorIteraciones iteraciones)"
}

/**
 * **SOR** (Successive Over-Relaxation; Young, 1950; Frankel, 1950): xᵢ ← (1 − ω)xᵢ + ω/aᵢᵢ·(bᵢ − Σⱼ<ᵢ aᵢⱼxⱼ(nuevo) − Σⱼ>ᵢ aᵢⱼxⱼ(viejo)). Con 0 < ω < 2 converge
 * para toda A simétrica definida positiva (Ostrowski-Reich) y no converge nunca fuera de ese intervalo (Kahan, 1958). En matrices consistentemente
 * ordenadas con T_J de espectro real y ρ_J < 1, el óptimo es ω = 2/(1 + √(1 − ρ_J²)) (Young, 1950): [barrido] lo compara con la exploración numérica.
 */
object SOR {
    fun resolver(a: Valor.Matriz, b: DoubleArray, omega: Double, opciones: OpcionesIterativas = OpcionesIterativas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> =
        Estacionario.resolver(TipoEstacionario.SOR, a, b, omega, opciones, ctx)

    /** La rejilla por omisión: 0,05; 0,10; …; 1,95. */
    val REJILLA_OMEGAS: DoubleArray = DoubleArray(39) { (it + 1) / 20.0 }

    fun barrido(a: Valor.Matriz, b: DoubleArray, opciones: OpcionesIterativas = OpcionesIterativas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<BarridoOmega> {
        Estacionario.validarOpciones(a, b, opciones)?.let { return Resultado.fallo(it) }
        val densa = MatrizDensa.de(a)
        val n = a.filas
        for (i in 0 until n) {
            if (abs(densa[i, i]) <= n * EPS * densa.maxAbs()) {
                return Resultado.fallo(ErrorNumerico.RupturaMetodo("el elemento diagonal a${i + 1}${i + 1} es 0 (o casi): SOR divide por la diagonal"))
            }
        }
        if (Normas.normaInf(b) == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("b", "b = 0: la solución es x = 0 y todo ω la alcanza en 0 pasos"))
        val valoresJ = RadioEspectral.valores(a, TipoEstacionario.JACOBI, 1.0, ctx)
        val rhoJ = valoresJ?.let { RadioEspectral.radio(it) }
        val real = valoresJ != null && (0 until valoresJ.tamano).all { abs(valoresJ.im(it)) <= 1e-8 * max(rhoJ ?: 1.0, 1e-300) }
        val teorico = if (rhoJ != null && real && rhoJ < 1.0 && rhoJ > 0.0) 2.0 / (1.0 + sqrt(1.0 - rhoJ * rhoJ)) else null
        val omegas = (REJILLA_OMEGAS.toList() + listOfNotNull(teorico?.takeIf { t -> REJILLA_OMEGAS.none { abs(it - t) < 1e-9 } })).sorted().toDoubleArray()
        val iters = IntArray(omegas.size)
        val etas = DoubleArray(omegas.size)
        for ((k, w) in omegas.withIndex()) {
            ctx.punto()
            ctx.progreso(k.toDouble() / omegas.size, "ω = ${SistemasComunes.f3(w)}")
            val (p, eta) = Estacionario.pasos(densa, b, w, opciones, ctx)
            iters[k] = p
            etas[k] = if (eta.isFinite()) eta else 1.0
        }
        val mejor = iters.indices.filter { iters[it] >= 0 }.minByOrNull { iters[it] }
            ?: return Resultado.fallo(ErrorNumerico.NoConverge(opciones.maxIteraciones, opciones.maxIteraciones, "ningún ω de 0,05 a 1,95 converge: ni Gauss-Seidel (ω = 1) ni ninguna relajación; ρ(T_J) = ${rhoJ?.let { SistemasComunes.f3(it) } ?: "no calculado"}"))
        val avisos = ArrayList<Aviso>()
        if (teorico != null) {
            avisos.add(Aviso(CodigoAviso.GENERAL, "ω óptimo de Young = ${SistemasComunes.f3(teorico)}, válido si A es consistentemente ordenada (p. ej. tridiagonal) y T_J tiene el espectro real; si no, guíese por el barrido."))
        } else {
            avisos.add(Aviso(CodigoAviso.GENERAL, "No hay fórmula de Young para esta matriz (ρ(T_J) ≥ 1, espectro complejo o n grande): el óptimo es el del barrido."))
        }
        return Resultado.exito(
            BarridoOmega(omegas, iters, etas, omegas[mejor], iters[mejor], teorico, rhoJ), CriterioParada.PasosFijos(omegas.size.toLong()), MetodoId.SISTEMAS_SOR_BARRIDO,
            iteraciones = iters[mejor], avisos = avisos,
        )
    }
}

/**
 * **Gradiente conjugado** (Hestenes y Stiefel, 1952; Golub y Van Loan, alg. 11.3.2) para A simétrica DEFINIDA positiva: minimiza la energía ½xᵀAx − bᵀx
 * con direcciones A-conjugadas y, en aritmética exacta, termina en ≤ n pasos. Se comprueba antes que A es SPD (simetría y un intento de Cholesky) y, en
 * cada paso, que pᵀA·p > 0 (si no, es una ruptura). El residuo de la recurrencia deriva del verdadero por el redondeo: al cumplir la tolerancia se
 * RECALCULA b − A·x y, si no la cumple, se reinicia con el residuo verdadero (a lo sumo 5 veces); lo que se garantiza es el residuo verdadero.
 */
object GradienteConjugado {
    fun resolver(a: Valor.Matriz, b: DoubleArray, opciones: OpcionesIterativas = OpcionesIterativas(), ctx: ContextoCalculo = contextoPorOmision()): Resultado<SolucionSistema> {
        Estacionario.validarOpciones(a, b, opciones)?.let { return Resultado.fallo(it) }
        val n = a.filas
        when (val c = Cholesky.factorizar(a, ctx)) {
            is Resultado.Fallo -> return Resultado.fallo(c.error)
            is Resultado.Exito -> Unit
        }
        val densa = MatrizDensa.de(a)
        if (Normas.normaInf(b) == 0.0) return Estacionario.cero(n, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO)
        val x = opciones.x0?.copyOf() ?: DoubleArray(n)
        var r = SistemasComunes.residuo(densa, x, b)
        var eta = SistemasComunes.errorHaciaAtras(densa, r, x, b)
        val filas = ArrayList<DoubleArray>()
        val kappa = SistemasComunes.condicion(a, ctx)
        fun terminar(k: Int): Resultado<SolucionSistema> =
            exitoIterativo(x, k, eta, Normas.norma2(r), kappa, null, opciones, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO, "gradiente conjugado", b, trazaDe(filas))
        if (eta <= opciones.tolerancia) return terminar(0)
        var p = r.copyOf()
        var rs = r.sumOf { it * it }
        val ap = DoubleArray(n)
        var reinicios = 0
        for (k in 1..opciones.maxIteraciones) {
            ctx.punto()
            for (i in 0 until n) { var s = 0.0; for (j in 0 until n) s += densa[i, j] * p[j]; ap[i] = s }
            var pap = 0.0
            for (i in 0 until n) pap += p[i] * ap[i]
            if (!(pap > 0.0) || !pap.isFinite()) {
                return Resultado.fallo(ErrorNumerico.RupturaMetodo("pᵀA·p = ${SistemasComunes.f3(pap)} ≤ 0 en la iteración $k: A no es definida positiva a precisión de máquina"), Valor.Vector(x), k, 0L, emptyList(), trazaDe(filas))
            }
            val alfa = rs / pap
            var salto = 0.0
            for (i in 0 until n) { x[i] += alfa * p[i]; r[i] -= alfa * ap[i]; salto = max(salto, abs(alfa * p[i])) }
            val etaRec = SistemasComunes.errorHaciaAtras(densa, r, x, b)
            if (etaRec <= opciones.tolerancia) {
                // el residuo de la recurrencia ya cumple: se comprueba el VERDADERO
                val verdadero = SistemasComunes.residuo(densa, x, b)
                eta = SistemasComunes.errorHaciaAtras(densa, verdadero, x, b)
                filas.add(doubleArrayOf(k.toDouble(), Normas.normaInf(verdadero), salto, eta))
                if (eta <= opciones.tolerancia) { r = verdadero; return terminar(k) }
                if (++reinicios > 5) {
                    return Resultado.fallo(
                        ErrorNumerico.NoConverge(k, opciones.maxIteraciones, "el residuo de la recurrencia y el verdadero (η = ${SistemasComunes.f3(eta)}) se separaron por el redondeo: A está demasiado mal condicionada para esta tolerancia"),
                        Valor.Vector(x), k, 0L, emptyList(), trazaDe(filas),
                    )
                }
                r = verdadero; p = r.copyOf(); rs = r.sumOf { it * it }
                continue
            }
            filas.add(doubleArrayOf(k.toDouble(), Normas.normaInf(r), salto, etaRec))
            val rsNuevo = r.sumOf { it * it }
            val beta = rsNuevo / rs
            for (i in 0 until n) p[i] = r[i] + beta * p[i]
            rs = rsNuevo
        }
        val verdadero = SistemasComunes.residuo(densa, x, b)
        eta = SistemasComunes.errorHaciaAtras(densa, verdadero, x, b)
        return Resultado.fallo(
            ErrorNumerico.NoConverge(opciones.maxIteraciones, opciones.maxIteraciones, "error hacia atrás η = ${SistemasComunes.f3(eta)} frente a la tolerancia ${SistemasComunes.f3(opciones.tolerancia)}"),
            Valor.Vector(x), opciones.maxIteraciones, 0L, emptyList(), trazaDe(filas),
        )
    }
}
