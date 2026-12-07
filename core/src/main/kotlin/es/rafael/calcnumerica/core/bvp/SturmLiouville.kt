package es.rafael.calcnumerica.core.bvp

import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.AutoparesGeneralizados
import es.rafael.calcnumerica.core.linalg.Generalizado
import es.rafael.calcnumerica.core.linalg.SeleccionAutovalores
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

/**
 * El problema de Sturm–Liouville −(p y′)′ + q y = λ w y en [[a], [b]] con p > 0 y w > 0, y una condición HOMOGÉNEA en cada extremo con el convenio de
 * la fase 11: cy·y + cd·y′ = 0 (Dirichlet, Neumann o Robin; la derivada es respecto al eje x).
 */
class ProblemaSturmLiouville(
    val p: (Double) -> Double,
    val q: (Double) -> Double,
    val w: (Double) -> Double,
    val a: Double,
    val b: Double,
    val izquierda: Condicion,
    val derecha: Condicion,
)

/**
 * Los primeros autovalores (ascendentes) en la malla de N subintervalos, el error estimado de cada uno por refinamiento (N/4, N/2, N), el valor
 * extrapolado, el orden observado (`null` si las diferencias son nulas), el número de nodos (ceros interiores) de cada autofunción, la malla [x] y
 * las autofunciones en ella, normalizadas con ∫ w y² = 1 y con signo fijado (la primera componente apreciable positiva: y(a) > 0 o y′(a) > 0).
 */
class AutovaloresSturmLiouville internal constructor(
    val valores: Valor.Vector,
    val errores: DoubleArray,
    val extrapolados: DoubleArray,
    val ordenes: Array<Double?>,
    val nodos: IntArray,
    val x: DoubleArray,
    val funciones: List<DoubleArray>,
    val ortogonalidad: Double,
    val residuos: DoubleArray,
) : ConSalidas {
    override fun salidas(): List<Salida> {
        val r = ArrayList<Salida>()
        r.add(Salida("valores propios", valores))
        val columnas = listOf("x") + funciones.indices.map { "y${it + 1}" }
        r.add(Salida("tabla", Valor.Tabla(columnas, x.indices.map { i -> DoubleArray(columnas.size) { c -> if (c == 0) x[i] else funciones[c - 1][i] } })))
        for ((k, y) in funciones.withIndex()) r.add(Salida("y${k + 1}", Valor.FuncionTabulada(x, y)))
        return r
    }
}

/**
 * **Autovalores de Sturm–Liouville** por diferencias finitas CONSERVATIVAS (volúmenes finitos centrados en los nodos; Pryce, *Numerical Solution of
 * Sturm–Liouville Problems*, 1993, cap. 2; LeVeque, 2007, §2.15): en el nodo xᵢ, con p en los puntos medios,
 *
 *   [−p_{i+½}(y_{i+1} − yᵢ) + p_{i−½}(yᵢ − y_{i−1})]/h + h·qᵢ·yᵢ = λ·h·wᵢ·yᵢ,
 *
 * con qᵢ y wᵢ las MEDIAS de q y w en el volumen de control del nodo (punto medio compuesto de 8 subintervalos: un salto del coeficiente, como el
 * de un pozo finito, no se convierte en un error O(h) por caer en un nodo), que da K tridiagonal SIMÉTRICA y M = diag(h·wᵢ) definida positiva: el motor de la 23A (bisección de Sturm + iteración inversa) los resuelve con
 * garantía de recuento. Dirichlet elimina el nodo; Neumann y Robin cy·y + cd·y′ = 0 usan la media celda del extremo con el flujo p·y′ = −p·(cy/cd)·y
 * (orden 2, como la regla del trapecio en la forma débil). El error de λ es O(h²); se estima con tres mallas (N/4, N/2, N): el orden observado
 * p = log₂(|λ_{N/4} − λ_{N/2}|/|λ_{N/2} − λ_N|) y la extrapolación de Richardson λ_N + (λ_N − λ_{N/2})/(2ᵖ − 1).
 */
object SturmLiouville {
    const val MIN_N = 8
    const val MAX_N = 2_000_000

    fun resolver(problema: ProblemaSturmLiouville, n: Int, k: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<AutovaloresSturmLiouville> {
        val a = problema.a
        val b = problema.b
        if (!(a.isFinite() && b.isFinite() && a < b)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta a < b, los dos finitos"))
        for ((c, ext) in listOf(problema.izquierda to "a", problema.derecha to "b")) {
            c.problema(ext)?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("condición en $ext", it)) }
            if (c.gamma != 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("condición en $ext", "en un problema de autovalores las condiciones son homogéneas (γ = 0)"))
        }
        if (n < MIN_N || n > MAX_N) return Resultado.fallo(ErrorNumerico.ParametroInvalido("N", "debe estar entre $MIN_N y $MAX_N subintervalos"))
        val avisos = ArrayList<Aviso>()
        val nUsado = (n + 3) / 4 * 4
        if (nUsado != n) avisos.add(Aviso(CodigoAviso.GENERAL, "N se ha redondeado a $nUsado (múltiplo de 4, para las mallas N/4 y N/2 del error estimado)"))
        val incognitasGruesa = nUsado / 4 + 1 - dirichlets(problema)
        if (k < 1 || k > incognitasGruesa) return Resultado.fallo(ErrorNumerico.ParametroInvalido("número de autovalores", "debe estar entre 1 y $incognitasGruesa (las incógnitas de la malla de N/4 subintervalos)"))
        ctx.reservarCeldas(6L * (nUsado + 1) + (k + 1).toLong() * (nUsado + 1))
        val mallas = ArrayList<Pair<DoubleArray, AutoparesGeneralizados>>()
        var residuo: Residuo? = null
        for (m in intArrayOf(nUsado / 4, nUsado / 2, nUsado)) {
            ctx.punto()
            val d = discretizar(problema, m, ctx)
            when (d) {
                is Discretizacion.Error -> return Resultado.fallo(d.error)
                is Discretizacion.Ok -> {
                    val r = Generalizado.tridiagonal(d.kDiag, d.kSub, d.mDiag, null, SeleccionAutovalores.Menores(k), ctx)
                    val e = when (r) {
                        is Resultado.Exito -> { residuo = r.residuo; r.valor }
                        is Resultado.Fallo -> return Resultado.fallo(r.error)
                    }
                    mallas.add(d.x to e)
                }
            }
        }
        val (x, fino) = mallas[2]
        val l4 = mallas[0].second.valores
        val l2 = mallas[1].second.valores
        val l1 = fino.valores
        val escala = (0 until k).maxOf { abs(l1[it]) }.let { if (it > 0) it else 1.0 }
        val errores = DoubleArray(k)
        val extrapolados = DoubleArray(k)
        val ordenes = arrayOfNulls<Double>(k)
        for (i in 0 until k) {
            val d1 = l4[i] - l2[i]
            val d2 = l2[i] - l1[i]
            val suelo = 1e-13 * max(abs(l1[i]), 1e-3 * escala)
            val p = if (abs(d2) > suelo && abs(d1) > suelo && d1 * d2 > 0) ln(abs(d1 / d2)) / ln(2.0) else null
            ordenes[i] = p
            val pUsado = when {
                p == null -> 2.0
                p in 1.5..2.5 -> 2.0
                else -> p.coerceIn(0.5, 3.0)
            }
            val corr = d2 / (Math.pow(2.0, pUsado) - 1)
            extrapolados[i] = l1[i] - corr
            errores[i] = max(abs(corr), suelo)
        }
        // las autofunciones en la malla completa (con los ceros de Dirichlet), normalizadas en ∫ w y² = 1 (lo da la M-normalización)
        val nodosX = x.size
        val dirIzq = problema.izquierda.cd == 0.0
        val funciones = (0 until k).map { j ->
            val y = DoubleArray(nodosX)
            var fila = 0
            for (i in 0 until nodosX) {
                val esDir = (i == 0 && dirIzq) || (i == nodosX - 1 && problema.derecha.cd == 0.0)
                y[i] = if (esDir) 0.0 else fino.vectores[fila++, j]
            }
            Generalizado.fijarSigno(y)
            y
        }
        val nodos = IntArray(k) { contarNodos(funciones[it]) }
        for (i in 0 until k) if (nodos[i] != i) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "la autofunción ${i + 1} tiene ${nodos[i]} nodos (la teoría de Sturm dice ${i}): la malla es demasiado gruesa para ella"))
            break
        }
        val peorRel = (0 until k).maxOf { errores[it] / max(abs(l1[it]), 1e-300 + 1e-3 * escala) }
        if (peorRel > 1e-2) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "el error estimado de algún autovalor pasa del 1 %: aumenta N"))
        val ordenMalo = (0 until k).firstOrNull { ordenes[it] != null && abs(ordenes[it]!! - 2.0) > 0.5 }
        if (ordenMalo != null) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "el orden observado del autovalor ${ordenMalo + 1} es ${"%.2f".formatearRaiz(ordenes[ordenMalo])} (el teórico es 2): la malla aún no está en el régimen asintótico o los coeficientes no son suaves"))
        val sl = AutovaloresSturmLiouville(l1, errores, extrapolados, ordenes, nodos, x, funciones, fino.ortogonalidad, fino.residuos)
        return Resultado.exito(
            sl, CriterioParada.MetodoDirecto, MetodoId.SL_DIFERENCIAS,
            errorEstimado = ErrorEstimado(errores.maxOrNull(), peorRel, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            residuo = residuo,
            comprobacion = Comprobacion("orden observado ≈ 2 en las tres mallas y vectores M-ortonormales", ordenMalo == null && fino.ortogonalidad <= 1e-8, peorRel),
            avisos = avisos,
        )
    }

    private fun dirichlets(p: ProblemaSturmLiouville) = (if (p.izquierda.cd == 0.0) 1 else 0) + (if (p.derecha.cd == 0.0) 1 else 0)

    private sealed interface Discretizacion {
        class Ok(val x: DoubleArray, val kDiag: DoubleArray, val kSub: DoubleArray, val mDiag: DoubleArray) : Discretizacion
        class Error(val error: ErrorNumerico) : Discretizacion
    }

    /** K y M de la malla de [m] subintervalos sobre las incógnitas (los nodos que no son Dirichlet). */
    private fun discretizar(pr: ProblemaSturmLiouville, m: Int, ctx: ContextoCalculo): Discretizacion {
        val h = (pr.b - pr.a) / m
        val x = DoubleArray(m + 1) { if (it == m) pr.b else pr.a + it * h }
        fun eval(f: (Double) -> Double, t: Double): Double? {
            val v = f(t)
            return if (v.isFinite()) v else null
        }
        val pm = DoubleArray(m)
        for (i in 0 until m) {
            val t = pr.a + (i + 0.5) * h
            pm[i] = eval(pr.p, t) ?: return Discretizacion.Error(ErrorNumerico.FuncionNoDefinida(t, "p no está definida en x = $t"))
            if (!(pm[i] > 0)) return Discretizacion.Error(ErrorNumerico.ParametroInvalido("p", "debe ser positiva en todo [a, b] y p(${t}) = ${pm[i]}"))
        }
        // q y w: su MEDIA en el volumen de control de cada nodo (lo que pide el balance ∫ q·y ≈ yᵢ·∫ q): orden 2 con coeficientes suaves y, con un
        // salto (un pozo finito), sin el error O(h) de evaluar justo en el nodo
        val qv = DoubleArray(m + 1)
        val wv = DoubleArray(m + 1)
        for (i in 0..m) {
            val desde = if (i == 0) x[0] else x[i] - 0.5 * h
            val hasta = if (i == m) x[m] else x[i] + 0.5 * h
            qv[i] = when (val r = mediaCelda(pr.q, desde, hasta)) {
                is Media.Ok -> r.valor
                is Media.NoDefinida -> return Discretizacion.Error(ErrorNumerico.FuncionNoDefinida(r.x, "q no está definida en x = ${r.x}"))
            }
            wv[i] = when (val r = mediaCelda(pr.w, desde, hasta)) {
                is Media.Ok -> r.valor
                is Media.NoDefinida -> return Discretizacion.Error(ErrorNumerico.FuncionNoDefinida(r.x, "w no está definida en x = ${r.x}"))
            }
            if (!(wv[i] > 0)) return Discretizacion.Error(ErrorNumerico.ParametroInvalido("w", "debe ser positiva en todo [a, b] y su media cerca de x = ${x[i]} es ${wv[i]}"))
            if (i % 1024 == 0) ctx.punto()
        }
        // la matriz completa de los m + 1 nodos y luego se quitan los de Dirichlet
        val kd = DoubleArray(m + 1)
        val ks = DoubleArray(m)
        val md = DoubleArray(m + 1)
        for (i in 0..m) {
            val izq = if (i > 0) pm[i - 1] / h else 0.0
            val der = if (i < m) pm[i] / h else 0.0
            val medio = if (i == 0 || i == m) 0.5 * h else h
            kd[i] = izq + der + medio * qv[i]
            md[i] = medio * wv[i]
            if (i < m) ks[i] = -pm[i] / h
        }
        // flujo de Robin/Neumann: p(a)·y′(a) = −p(a)(cy/cd)·y(a) entra en la fila 0 con −p(a)·cy/cd; en b, con +p(b)·cy/cd
        val izqC = pr.izquierda
        val derC = pr.derecha
        if (izqC.cd != 0.0) {
            val pa = eval(pr.p, pr.a) ?: return Discretizacion.Error(ErrorNumerico.FuncionNoDefinida(pr.a, "p no está definida en x = a"))
            if (!(pa > 0)) return Discretizacion.Error(ErrorNumerico.ParametroInvalido("p", "debe ser positiva en todo [a, b] y p(a) = $pa"))
            kd[0] += -pa * izqC.cy / izqC.cd
        }
        if (derC.cd != 0.0) {
            val pb = eval(pr.p, pr.b) ?: return Discretizacion.Error(ErrorNumerico.FuncionNoDefinida(pr.b, "p no está definida en x = b"))
            if (!(pb > 0)) return Discretizacion.Error(ErrorNumerico.ParametroInvalido("p", "debe ser positiva en todo [a, b] y p(b) = $pb"))
            kd[m] += pb * derC.cy / derC.cd
        }
        val desde = if (izqC.cd == 0.0) 1 else 0
        val hasta = if (derC.cd == 0.0) m - 1 else m
        val nInc = hasta - desde + 1
        if (nInc < 1) return Discretizacion.Error(ErrorNumerico.ParametroInvalido("N", "la malla no tiene incógnitas"))
        return Discretizacion.Ok(x, DoubleArray(nInc) { kd[desde + it] }, DoubleArray(nInc - 1) { ks[desde + it] }, DoubleArray(nInc) { md[desde + it] })
    }

    internal sealed interface Media {
        class Ok(val valor: Double) : Media
        class NoDefinida(val x: Double) : Media
    }

    /** Subintervalos del punto medio compuesto con que se promedia un coeficiente en cada celda. */
    internal const val SUBCELDAS = 8

    /** La media de [f] en [desde, hasta] por el punto medio compuesto de [SUBCELDAS] subintervalos (nunca evalúa en los extremos ni en los nodos). */
    internal fun mediaCelda(f: (Double) -> Double, desde: Double, hasta: Double): Media {
        val d = (hasta - desde) / SUBCELDAS
        var s = 0.0
        for (j in 0 until SUBCELDAS) {
            val t = desde + (j + 0.5) * d
            val v = f(t)
            if (!v.isFinite()) return Media.NoDefinida(t)
            s += v
        }
        return Media.Ok(s / SUBCELDAS)
    }

    /** Ceros interiores: cambios de signo entre valores apreciables (> 1e-9·máx|y|). */
    internal fun contarNodos(y: DoubleArray): Int {
        var m = 0.0
        for (v in y) m = max(m, abs(v))
        var signo = 0
        var c = 0
        for (v in y) {
            if (abs(v) <= 1e-9 * m) continue
            val s = if (v > 0) 1 else -1
            if (signo != 0 && s != signo) c++
            signo = s
        }
        return c
    }
}
