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
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.SVD
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Una función base φ(x) del ajuste: su [texto] (lo que escribió el usuario, en la variable `x`) y su evaluación (NaN donde no está definida). */
class FuncionBase(val texto: String, val funcion: FuncionEscalar)

/**
 * y(x) = a₁·φ₁(x) + … + aₘ·φₘ(x) con los coeficientes ajustados. Se evalúa sumando los términos de izquierda a derecha, y [expresion] es
 * `a₁*(φ₁)+a₂*(φ₂)+…` con cada aₖ a precisión completa: hace las mismas operaciones IEEE, así que guardada como función da los mismos
 * valores bit a bit.
 */
class CombinacionBases internal constructor(textos: List<String>, coeficientes: DoubleArray, private val funciones: List<FuncionEscalar>) : Interpolante {
    val textos: List<String> = textos.toList()
    private val c = coeficientes.copyOf()
    fun coeficientes(): DoubleArray = c.copyOf()

    override fun evaluar(x: Double): Double {
        var s = c[0] * funciones[0].evaluar(x)
        for (k in 1 until c.size) s += c[k] * funciones[k].evaluar(x)
        return s
    }

    /** «2·sin(x) + 0,5·exp(x) − 1»: cada base con su texto, entre paréntesis si no es un solo factor; la base `1` es la constante. */
    override fun formulaLegible(formato: (Double) -> String, maxLineas: Int): List<String> =
        listOf("y(x) = " + FormulaLegible.suma(textos.indices.map { k -> c[k] to (if (textos[k].trim() == "1") "" else comoFactor(textos[k].trim())) }, formato))

    private val texto: String by lazy { textos.indices.joinToString("+") { k -> "${FormulaLegible.literal(c[k])}*(${textos[k]})" } }
    private val problema: String? by lazy { FormulaLegible.problemaDeExpresion(texto) }
    override fun expresion(): String? = if (problema == null) texto else null
    override fun motivoSinExpresion(): String? = problema
    override fun copiaCompleta(): String = texto
    override fun toString() = "CombinacionBases(${textos.joinToString()})"

    private companion object {
        /** Entre paréntesis si a nivel 0 hay un operador que el «·» de delante cambiaría (+ − * / ,), o si empieza por un número seguido de letras. */
        fun comoFactor(t: String): String {
            var nivel = 0
            var operador = false
            for (ch in t) {
                when (ch) {
                    '(', '[' -> nivel++
                    ')', ']' -> nivel--
                    '+', '-', '−', '*', '/', '·', '×', '÷', ',', ' ' -> if (nivel == 0) operador = true
                }
            }
            val numeroDelante = t.first().isDigit() && t.any { it.isLetter() }
            return if (operador || numeroDelante) "($t)" else t
        }
    }
}

/**
 * **Ajuste lineal en los coeficientes con funciones base elegidas**, y = Σ aₖ·φₖ(x) (Björck, *Numerical Methods for Least Squares Problems*,
 * §1.1 y §2.7; Lawson y Hanson, *Solving Least Squares Problems*, cap. 14): min Σ wᵢ(yᵢ − Σ aₖφₖ(xᵢ))² por QR de Householder sobre la matriz
 * de diseño con las columnas escaladas a norma unidad, nunca por las ecuaciones normales. Es lineal en los aₖ: no necesita valores iniciales
 * y siempre tiene solución si las bases son independientes en los datos. Las bases dependientes (|r_kk| ≈ 0 en una QR en el orden dado) son
 * un error que nombra la que sobra y de cuáles depende; una matriz mal condicionada (κ₂ de la escalada > 1e8, por la SVD de R), un aviso.
 * Con [perdida], regresión robusta por IRLS (Huber o Soft-L1, como la polinómica de la 9B). Errores estándar de σ²(AᵀWA)⁻¹ e IC con la t.
 */
object AjusteBase {
    const val MAX_BASES = 30
    private const val EPS = 2.220446049250313E-16
    private const val UMBRAL_CONDICION = 1e8

    fun ajustar(
        bases: List<FuncionBase>,
        x: DoubleArray,
        y: DoubleArray,
        pesos: DoubleArray? = null,
        perdida: Perdida? = null,
        evaluarEn: DoubleArray = DoubleArray(0),
        opciones: OpcionesAjuste = OpcionesAjuste(),
        ctx: ContextoCalculo = ComunInterpolacion.porOmision(),
    ): Resultado<ResultadoAjuste> {
        validar(bases, x, y, pesos)?.let { return Resultado.fallo(it) }
        ComunInterpolacion.validarPuntos(evaluarEn)?.let { return Resultado.fallo(it) }
        val m = bases.size
        ctx.reservarCeldas(3L * x.size * m + 2L * m * m)
        // la matriz de diseño Φ (todas las filas, para los ajustados) y los valores en los puntos pedidos
        val phi = Array(x.size) { DoubleArray(m) }
        for (i in x.indices) {
            if (i % 64 == 0) ctx.punto()
            for (k in 0 until m) {
                val v = bases[k].funcion.evaluar(x[i])
                if (!v.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x[i], "la función base «${bases[k].texto}» no está definida (o no es finita) en x = ${x[i]} (punto ${i + 1} de los datos)"))
                phi[i][k] = v
            }
            ctx.contarEvaluaciones(m)
        }
        val phiPuntos = Array(evaluarEn.size) { j ->
            DoubleArray(m) { k ->
                val v = bases[k].funcion.evaluar(evaluarEn[j])
                if (!v.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(evaluarEn[j], "la función base «${bases[k].texto}» no está definida (o no es finita) en x = ${evaluarEn[j]}, uno de los puntos donde evaluar"))
                v
            }
        }
        val usados = x.indices.filter { (pesos?.get(it) ?: 1.0) > 0 }
        // dependencias y condición con los pesos dados (los robustos no cambian qué bases son independientes)
        val filasPonderadas = Array(usados.size) { r -> val i = usados[r]; val s = sqrt(pesos?.get(i) ?: 1.0); DoubleArray(m) { s * phi[i][it] } }
        val analisis = analizar(filasPonderadas)
        analisis.dependiente?.let { k ->
            val textos = bases.map { it.texto }
            val mensaje = if (analisis.de.isEmpty()) "la función base «${textos[k]}» vale 0 en todos los datos (con peso positivo): no aporta nada al ajuste; quítala"
            else "la función base «${textos[k]}» es combinación lineal de ${if (analisis.de.size == 1) "la anterior" else "las anteriores"} en estos datos (${analisis.de.joinToString(", ") { textos[it] }}): los coeficientes no están determinados; quítala o cámbiala"
            return Resultado.fallo(ErrorNumerico.MatrizSingular(mensaje))
        }
        val inicial = ajustePonderado(phi, y, pesos, ctx) ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("las funciones base no son independientes en estos datos (la matriz de diseño es de rango deficiente)"))
        val avisos = ArrayList<Aviso>()
        analisis.condicion(ctx)?.takeIf { it > UMBRAL_CONDICION }?.let { k ->
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "la matriz de diseño (con las columnas escaladas) tiene número de condición κ ≈ ${FormulaLegible.corto(k)}: las bases son casi dependientes en estos datos y los coeficientes pueden perder unas ${log10(k).roundToInt()} cifras (el ajuste ŷ sí es fiable)"))
        }
        if (perdida == null) return cerrar(inicial, bases, phi, phiPuntos, x, y, pesos, null, evaluarEn, 1, avisos, CriterioParada.MetodoDirecto)
        return when (val fin = RegresionRobusta.iterar(x, y, pesos, perdida, opciones, ctx, inicial, { w -> ajustePonderado(phi, y, w, ctx) }, { a, i -> a.evaluarFila(phi[i]) }, { it.coeficientes })) {
            is RegresionRobusta.FinIrls.Convergido -> cerrar(fin.ajuste, bases, phi, phiPuntos, x, y, pesos, fin.pesos, evaluarEn, fin.iteraciones, avisos + fin.avisos, CriterioParada.ToleranciaRelativa(opciones.tolerancia))
            RegresionRobusta.FinIrls.Singular -> Resultado.fallo(ErrorNumerico.MatrizSingular("los datos con los pesos robustos no determinan los coeficientes de las funciones base"))
            is RegresionRobusta.FinIrls.SinConvergencia -> Resultado.fallo(ErrorNumerico.NoConverge(opciones.maxIteraciones, opciones.maxIteraciones), Valor.Vector(fin.ultimo.coeficientes), opciones.maxIteraciones)
        }
    }

    private fun validar(bases: List<FuncionBase>, x: DoubleArray, y: DoubleArray, pesos: DoubleArray?): ErrorNumerico? {
        if (bases.isEmpty()) return ErrorNumerico.ParametroInvalido("funciones base", "hace falta al menos una función base")
        if (bases.size > MAX_BASES) return ErrorNumerico.ParametroInvalido("funciones base", "como mucho $MAX_BASES funciones base y hay ${bases.size}")
        if (x.size != y.size) return ErrorNumerico.ParametroInvalido("datos", "hay ${x.size} abscisas y ${y.size} ordenadas")
        if (x.isEmpty()) return ErrorNumerico.ParametroInvalido("datos", "hace falta al menos un punto")
        for (i in x.indices) if (!x[i].isFinite() || !y[i].isFinite()) return ErrorNumerico.ParametroInvalido("datos", "el punto ${i + 1} no es finito")
        if (pesos != null) {
            if (pesos.size != x.size) return ErrorNumerico.ParametroInvalido("pesos", "hace falta un peso por punto: hay ${x.size} puntos y ${pesos.size} pesos")
            pesos.indexOfFirst { !(it >= 0 && it.isFinite()) }.takeIf { it >= 0 }?.let { return ErrorNumerico.ParametroInvalido("pesos", "el peso del punto ${it + 1} debe ser un número ≥ 0") }
        }
        val n = x.indices.count { (pesos?.get(it) ?: 1.0) > 0 }
        if (n < bases.size) return ErrorNumerico.ParametroInvalido("datos", "hay ${bases.size} funciones base y solo $n puntos con peso positivo: hacen falta al menos tantos puntos como bases")
        return null
    }

    /** Un ajuste ponderado: los coeficientes y (AᵀWA)⁻¹. La fila de un punto se evalúa con la misma suma que [CombinacionBases.evaluar]. */
    internal class Ajuste(val coeficientes: DoubleArray, val inversaNormal: Array<DoubleArray>) {
        fun evaluarFila(fila: DoubleArray): Double {
            var s = coeficientes[0] * fila[0]
            for (k in 1 until fila.size) s += coeficientes[k] * fila[k]
            return s
        }
    }

    private fun ajustePonderado(phi: Array<DoubleArray>, y: DoubleArray, pesos: DoubleArray?, ctx: ContextoCalculo): Ajuste? {
        val usados = phi.indices.filter { (pesos?.get(it) ?: 1.0) > 0 }
        val filas = Array(usados.size) { r -> val i = usados[r]; val s = sqrt(pesos?.get(i) ?: 1.0); DoubleArray(phi[i].size) { s * phi[i][it] } }
        val lado = DoubleArray(usados.size) { r -> sqrt(pesos?.get(usados[r]) ?: 1.0) * y[usados[r]] }
        val s = MinimosCuadradosQR.resolver(filas, lado, ctx)
        return Ajuste(s.coeficientes, s.inversaNormal ?: return null)
    }

    /**
     * QR de Householder EN EL ORDEN DADO sobre las columnas normalizadas: la primera columna cuya parte ortogonal a las anteriores es
     * ≤ 10·máx(m, p)·ε es la que sobra; sus coeficientes sobre las anteriores (por sustitución hacia atrás en R) dicen de cuáles depende.
     * Sin dependencias, R da la condición κ₂ (la de la matriz escalada).
     */
    private class Analisis(val dependiente: Int?, val de: List<Int>, private val r: Array<DoubleArray>?) {
        fun condicion(ctx: ContextoCalculo): Double? {
            val rr = r ?: return null
            val p = rr.size
            val datos = DoubleArray(p * p) { rr[it / p][it % p] }
            val s = (SVD.valoresSingulares(Valor.Matriz(p, p, datos), ctx) as? Resultado.Exito)?.valor ?: return null
            val menor = s[s.tamano - 1]
            return if (menor > 0) s[0] / menor else Double.POSITIVE_INFINITY
        }
    }

    private fun analizar(a0: Array<DoubleArray>): Analisis {
        val m = a0.size
        val p = a0[0].size
        val escala = DoubleArray(p) { j -> sqrt(a0.sumOf { it[j] * it[j] }) }
        escala.indexOfFirst { it == 0.0 }.takeIf { it >= 0 }?.let { return Analisis(it, emptyList(), null) }
        val a = Array(m) { i -> DoubleArray(p) { j -> a0[i][j] / escala[j] } }
        val umbral = 10.0 * max(m, p) * EPS
        val v = DoubleArray(m)
        for (k in 0 until p) {
            // a estas alturas la columna k ya lleva las reflexiones de las k anteriores: su parte bajo la fila k es la ortogonal a ellas
            var norma = 0.0
            for (i in k until m) norma += a[i][k] * a[i][k]
            norma = sqrt(norma)
            if (norma <= umbral) {
                val c = DoubleArray(k)
                for (i in k - 1 downTo 0) {
                    var s = a[i][k]
                    for (j in i + 1 until k) s -= a[i][j] * c[j]
                    c[i] = s / a[i][i]
                }
                val mayor = c.maxOfOrNull { abs(it) } ?: 0.0
                return Analisis(k, c.indices.filter { abs(c[it]) > 1e-8 * mayor }, null)
            }
            val alfa = if (a[k][k] > 0) -norma else norma
            for (i in k until m) v[i] = a[i][k]
            v[k] -= alfa
            var vv = 0.0
            for (i in k until m) vv += v[i] * v[i]
            for (j in k until p) {
                var d = 0.0
                for (i in k until m) d += v[i] * a[i][j]
                val f = 2.0 * d / vv
                for (i in k until m) a[i][j] -= f * v[i]
            }
        }
        return Analisis(null, emptyList(), Array(p) { i -> DoubleArray(p) { j -> if (j >= i) a[i][j] else 0.0 } })
    }

    /** Estadísticos, comprobación (Aᵀ·W·r ≈ 0) y avisos. */
    private fun cerrar(
        ajuste: Ajuste,
        bases: List<FuncionBase>,
        phi: Array<DoubleArray>,
        phiPuntos: Array<DoubleArray>,
        x: DoubleArray,
        y: DoubleArray,
        pesos: DoubleArray?,
        pesosFinales: DoubleArray?,
        puntos: DoubleArray,
        iteraciones: Int,
        avisosPrevios: List<Aviso>,
        criterio: CriterioParada,
    ): Resultado<ResultadoAjuste> {
        val m = bases.size
        val efectivos = RegresionPolinomica.combinar(pesos, pesosFinales)
        val yh = DoubleArray(x.size) { ajuste.evaluarFila(phi[it]) }
        val est = Inferencia.calcular(y, yh, efectivos, m, ajuste.inversaNormal)
        val avisos = ArrayList(avisosPrevios)
        if (est.gradosLibertad == 0) avisos.add(Aviso(CodigoAviso.GENERAL, "sin grados de libertad (tantas funciones base como puntos): el ajuste pasa por los datos y no se pueden estimar errores estándar ni intervalos"))
        val a = x.minOrNull() ?: 0.0
        val b = x.maxOrNull() ?: 0.0
        val fuera = puntos.count { it < a || it > b }
        if (fuera > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "${if (fuera == 1) "un punto está" else "$fuera puntos están"} fuera del intervalo de los datos: es una extrapolación del ajuste"))
        // comprobación: los residuos ponderados son ortogonales a cada columna de la matriz de diseño
        var discrepancia = 0.0
        for (k in 0 until m) {
            var s = 0.0
            var sa = 0.0
            for (i in x.indices) {
                val w = efectivos?.get(i) ?: 1.0
                if (w <= 0) continue
                s += w * phi[i][k] * (y[i] - yh[i])
                sa += w * abs(phi[i][k]) * (abs(y[i]) + abs(yh[i]))
            }
            if (sa > 0) discrepancia = max(discrepancia, abs(s) / sa)
        }
        val modelo = CombinacionBases(bases.map { it.texto }, ajuste.coeficientes, bases.map { it.funcion })
        val ssr = x.indices.sumOf { i -> (efectivos?.get(i) ?: 1.0) * (y[i] - yh[i]) * (y[i] - yh[i]) }
        val res = ResultadoAjuste(
            modelo, List(m) { "a${it + 1}" }, ajuste.coeficientes, est.covarianza, est.sigma, est.r2, est.gradosLibertad, x, y, yh, pesos, pesosFinales,
            puntos, DoubleArray(puntos.size) { ajuste.evaluarFila(phiPuntos[it]) }, iteraciones,
        )
        return Resultado.exito(
            res, criterio, MetodoId.AJUSTE_BASES,
            residuo = Residuo(sqrt(ssr), max(sqrt(x.indices.sumOf { i -> (efectivos?.get(i) ?: 1.0) * y[i] * y[i] }), Double.MIN_VALUE), "‖√w·(y − ŷ)‖₂"),
            iteraciones = iteraciones, evaluaciones = x.size.toLong() * m, avisos = avisos,
            comprobacion = Comprobacion("los residuos son ortogonales a cada función base (Φᵀ·W·r ≈ 0)", discrepancia <= 1e-10, discrepancia),
        )
    }
}
