package es.rafael.calcnumerica.core.interp

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Polinomio ajustado en la variable REESCALADA t = (x − c)/s (c el centro y s la semianchura de las abscisas), p(x) = Σ bₖtᵏ: con abscisas
 * como 1990…2030 las potencias de x serían casi colineales y se perderían todos los dígitos; en t ∈ [−1, 1] la matriz está bien
 * condicionada (Forsythe, 1957; Björck, §4.4). Se evalúa por Horner en t, y [expresion] es exactamente esa evaluación.
 */
class PolinomioAjustado internal constructor(val centro: Double, val escala: Double, coeficientesT: DoubleArray) : Interpolante {
    private val b = coeficientesT.copyOf()

    /** Los coeficientes bₖ en t = (x − c)/s. */
    fun coeficientesReescalados(): DoubleArray = b.copyOf()
    val grado: Int get() = b.size - 1

    override fun evaluar(x: Double): Double {
        val t = (x - centro) / escala
        var p = b[b.size - 1]
        for (k in b.size - 2 downTo 0) p = b[k] + t * p
        return p
    }

    /** La matriz T con a = T·b (aⱼ el coeficiente de xʲ): ((x − c)/s)ᵏ = s⁻ᵏ Σⱼ C(k, j) xʲ (−c)ᵏ⁻ʲ. */
    internal fun cambioABase(): Array<DoubleArray> {
        val n = b.size
        val t = Array(n) { DoubleArray(n) }
        for (k in 0 until n) {
            var binom = 1.0
            for (j in 0..k) {
                if (j > 0) binom = binom * (k - j + 1) / j
                t[j][k] = binom * (-centro).pow(k - j) / escala.pow(k)
            }
        }
        return t
    }

    /** Los coeficientes a₀, a₁, … en potencias de x (para leerlos; la evaluación usa t). */
    fun enPotencias(): DoubleArray {
        val t = cambioABase()
        return DoubleArray(b.size) { j -> var s = 0.0; for (k in b.indices) s += t[j][k] * b[k]; s }
    }

    /** Cuánto amplifica el paso a potencias de x los errores relativos: ((|c| + s)/s)ᵍʳᵃᵈᵒ. */
    internal val amplificacion: Double get() = ((abs(centro) + escala) / escala).pow(grado)

    override fun formulaLegible(formato: (Double) -> String, maxLineas: Int): List<String> {
        if (b.size > FormulaLegible.MAX_TERMINOS) return listOf(FormulaLegible.resumen(b.size))
        if (amplificacion <= 1e10) {
            val a = enPotencias()
            return listOf("y(x) = " + FormulaLegible.suma(a.indices.map { k -> a[k] to if (k == 0) "" else FormulaLegible.potencia(0.0, k, formato) }, formato))
        }
        val terminos = b.indices.map { k -> b[k] to if (k == 0) "" else "t" + if (k == 1) "" else FormulaLegible.superindice(k) }
        val c = if (centro < 0) "x + ${formato(-centro)}" else "x − ${formato(centro)}"
        return listOf("y(x) = ${FormulaLegible.suma(terminos, formato)},  t = ($c)/${formato(escala)}")
    }

    private val texto: String by lazy { FormulaLegible.anidadaCon(b, "(${FormulaLegible.factorCompleto(centro)}/$escala)") }
    private val problema: String? by lazy { FormulaLegible.problemaDeExpresion(texto) }
    override fun expresion(): String? = if (problema == null) texto else null
    override fun motivoSinExpresion(): String? = problema
    override fun copiaCompleta(): String = texto
    override fun toString() = "PolinomioAjustado(grado $grado)"
}

/**
 * **Regresión polinómica por mínimos cuadrados (ponderados) con QR** (Björck, *Numerical Methods for Least Squares Problems*, §2.7 y §4.4):
 * min Σ wᵢ (yᵢ − p(xᵢ))² con la matriz de Vandermonde en la variable reescalada t = (x − c)/s, factorizada por Householder (nunca por las
 * ecuaciones normales). Errores estándar de σ²(AᵀWA)⁻¹, llevados a las potencias de x con la matriz del cambio de base, e IC con la t de Student.
 */
object RegresionPolinomica {
    const val MAX_GRADO = 30

    fun ajustar(
        x: DoubleArray,
        y: DoubleArray,
        grado: Int,
        pesos: DoubleArray? = null,
        evaluarEn: DoubleArray = DoubleArray(0),
        ctx: ContextoCalculo = ComunInterpolacion.porOmision(),
    ): Resultado<ResultadoAjuste> {
        validar(x, y, grado, pesos)?.let { return Resultado.fallo(it) }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        val ajuste = ajustePonderado(x, y, grado, pesos, ctx) ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("los datos no determinan un polinomio de grado $grado (la matriz del ajuste es de rango deficiente)"))
        return cerrar(MetodoId.AJUSTE_POLINOMICO, ajuste, x, y, pesos, null, evaluarEn, 1, emptyList())
    }

    internal fun validar(x: DoubleArray, y: DoubleArray, grado: Int, pesos: DoubleArray?): ErrorNumerico? {
        if (grado < 0 || grado > MAX_GRADO) return ErrorNumerico.ParametroInvalido("grado", "debe estar entre 0 y $MAX_GRADO")
        if (x.size != y.size) return ErrorNumerico.ParametroInvalido("datos", "hay ${x.size} abscisas y ${y.size} ordenadas")
        if (x.isEmpty()) return ErrorNumerico.ParametroInvalido("datos", "hace falta al menos un punto")
        for (i in x.indices) if (!x[i].isFinite() || !y[i].isFinite()) return ErrorNumerico.ParametroInvalido("datos", "el punto ${i + 1} no es finito")
        if (pesos != null) {
            if (pesos.size != x.size) return ErrorNumerico.ParametroInvalido("pesos", "hace falta un peso por punto: hay ${x.size} puntos y ${pesos.size} pesos")
            pesos.indexOfFirst { !(it >= 0 && it.isFinite()) }.takeIf { it >= 0 }?.let { return ErrorNumerico.ParametroInvalido("pesos", "el peso del punto ${it + 1} debe ser un número ≥ 0") }
        }
        val distintas = x.indices.filter { (pesos?.get(it) ?: 1.0) > 0 }.map { x[it] }.toSet().size
        if (distintas < grado + 1) return ErrorNumerico.ParametroInvalido("datos", "un polinomio de grado $grado necesita al menos ${grado + 1} abscisas distintas (con peso positivo) y hay $distintas")
        return null
    }

    /** El ajuste ponderado (la base de la regresión ordinaria y de cada paso de IRLS); `null` si es de rango deficiente. */
    internal class Ajuste(val polinomio: PolinomioAjustado, val inversaNormalT: Array<DoubleArray>)

    internal fun ajustePonderado(x: DoubleArray, y: DoubleArray, grado: Int, pesos: DoubleArray?, ctx: ContextoCalculo): Ajuste? {
        val usados = x.indices.filter { (pesos?.get(it) ?: 1.0) > 0 }
        var a = Double.POSITIVE_INFINITY
        var bMax = Double.NEGATIVE_INFINITY
        for (i in usados) { a = minOf(a, x[i]); bMax = maxOf(bMax, x[i]) }
        val centro = 0.5 * (a + bMax)
        val semi = 0.5 * (bMax - a)
        val escala = if (semi > 0) semi else max(abs(centro), 1.0)
        val p = grado + 1
        val filas = Array(usados.size) { k ->
            val i = usados[k]
            val raiz = sqrt(pesos?.get(i) ?: 1.0)
            val t = (x[i] - centro) / escala
            var pot = raiz
            DoubleArray(p) { j -> val v = pot; pot *= t; v }
        }
        val lado = DoubleArray(usados.size) { k -> sqrt(pesos?.get(usados[k]) ?: 1.0) * y[usados[k]] }
        val s = MinimosCuadradosQR.resolver(filas, lado, ctx)
        val inv = s.inversaNormal ?: return null
        return Ajuste(PolinomioAjustado(centro, escala, s.coeficientes), inv)
    }

    /** Estadísticos, covarianza en potencias de x, comprobación y avisos (común a la regresión ordinaria y a la robusta). */
    internal fun cerrar(
        metodo: MetodoId,
        ajuste: Ajuste,
        x: DoubleArray,
        y: DoubleArray,
        pesos: DoubleArray?,
        pesosFinales: DoubleArray?,
        puntos: DoubleArray,
        iteraciones: Int,
        avisosPrevios: List<Aviso>,
        criterio: CriterioParada = CriterioParada.MetodoDirecto,
    ): Resultado<ResultadoAjuste> {
        val pol = ajuste.polinomio
        val p = pol.grado + 1
        val efectivos = combinar(pesos, pesosFinales)
        val yh = DoubleArray(x.size) { pol.evaluar(x[it]) }
        val est = Inferencia.calcular(y, yh, efectivos, p, ajuste.inversaNormalT)
        // covarianza en potencias de x: C_a = T·C_b·Tᵀ
        val covX = est.covarianza?.let { cb ->
            val t = pol.cambioABase()
            Array(p) { i -> DoubleArray(p) { j -> var s = 0.0; for (k in 0 until p) for (l in 0 until p) s += t[i][k] * cb[k][l] * t[j][l]; s } }
        }
        val avisos = ArrayList(avisosPrevios)
        if (est.gradosLibertad == 0) avisos.add(Aviso(CodigoAviso.GENERAL, "sin grados de libertad (tantos coeficientes como puntos): el polinomio pasa por los datos y no se pueden estimar errores estándar ni intervalos"))
        if (pol.amplificacion > 1e8) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "los coeficientes en potencias de x están mal condicionados (abscisas lejos del origen): úsalos solo para leer; el ajuste y su copia completa usan t = (x − c)/s y no pierden precisión"))
        }
        val a = x.minOrNull() ?: 0.0
        val b = x.maxOrNull() ?: 0.0
        val fuera = puntos.count { it < a || it > b }
        if (fuera > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "${if (fuera == 1) "un punto está" else "$fuera puntos están"} fuera del intervalo de los datos: es una extrapolación del ajuste"))
        // comprobación: los residuos ponderados son ortogonales a las columnas del modelo (ecuaciones normales en t)
        var maxOrt = 0.0
        var escalaOrt = 0.0
        for (k in 0 until p) {
            var s = 0.0
            var sa = 0.0
            for (i in x.indices) {
                val w = efectivos?.get(i) ?: 1.0
                if (w <= 0) continue
                val tk = ((x[i] - pol.centro) / pol.escala).pow(k)
                s += w * tk * (y[i] - yh[i])
                sa += w * abs(tk) * (abs(y[i]) + abs(yh[i]))
            }
            maxOrt = max(maxOrt, abs(s))
            escalaOrt = max(escalaOrt, sa)
        }
        val discrepancia = if (escalaOrt > 0) maxOrt / escalaOrt else 0.0
        val ssr = x.indices.sumOf { i -> (efectivos?.get(i) ?: 1.0) * (y[i] - yh[i]) * (y[i] - yh[i]) }
        val res = ResultadoAjuste(
            pol, List(p) { "a$it" }, pol.enPotencias(), covX, est.sigma, est.r2, est.gradosLibertad, x, y, yh, pesos, pesosFinales,
            puntos, DoubleArray(puntos.size) { pol.evaluar(puntos[it]) }, iteraciones,
        )
        return Resultado.exito(
            res, criterio, metodo,
            residuo = Residuo(sqrt(ssr), max(sqrt(x.indices.sumOf { i -> (efectivos?.get(i) ?: 1.0) * y[i] * y[i] }), Double.MIN_VALUE), "‖√w·(y − ŷ)‖₂"),
            iteraciones = iteraciones, avisos = avisos,
            comprobacion = Comprobacion("los residuos son ortogonales a las columnas del modelo (Aᵀ·W·r ≈ 0)", discrepancia <= 1e-10, discrepancia),
        )
    }

    internal fun combinar(a: DoubleArray?, b: DoubleArray?): DoubleArray? = when {
        a == null -> b
        b == null -> a
        else -> DoubleArray(a.size) { a[it] * b[it] }
    }
}
