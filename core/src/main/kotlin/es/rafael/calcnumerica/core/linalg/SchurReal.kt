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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A = Q·T·Qᵀ con Q ortogonal y T casi triangular superior: los bloques de la diagonal son 1×1 (valor propio real) o 2×2 (un par complejo
 * conjugado). [valores] son los n valores propios (en el orden de la diagonal de T).
 */
class FactorizacionSchur internal constructor(val q: Valor.Matriz, val t: Valor.Matriz, val valores: Valor.VectorComplejo, val iteraciones: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("Q", q), Salida("T", t), Salida("valores propios", valores))
    override fun toString() = "FactorizacionSchur(${q.filas}×${q.filas}, $iteraciones iteraciones)"
}

/**
 * **Forma de Schur real** por el algoritmo QR de Francis con doble desplazamiento implícito (Francis, «The QR transformation», *Computer J.* 1961-62;
 * Golub y Van Loan, alg. 7.5.1; la formulación de EISPACK `hqr2` de Martin, Peters y Wilkinson, 1970): A se reduce a Hessenberg y se aplican pasos QR
 * con un desplazamiento doble (un par de valores propios del bloque 2×2 final, real o complejo conjugado) SIN salir de la aritmética real. Cada vez
 * que una subdiagonal es ≤ ε·(|h_ii| + |h_{i+1,i+1}|) se deflaciona: queda un valor propio real (1×1) o un par (2×2). Se acumulan las
 * transformaciones, así que Q es ortogonal y A = Q·T·Qᵀ. Hay desplazamientos excepcionales (Wilkinson, a las 10 iteraciones, y el de MATLAB, a las 30)
 * contra los ciclos. Un bloque 2×2 con valores propios REALES se rota hasta quedar triangular.
 *
 * Las matrices a las que no conviene (muy no normales, valores propios múltiples defectivos) tienen valores propios con una precisión de ≈ ε^(1/m) para
 * multiplicidad m: es una propiedad del PROBLEMA (condicionamiento de los valores propios), no del método.
 */
object SchurReal {
    const val MAX_ITERACIONES_POR_VALOR = 50

    fun factorizar(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<FactorizacionSchur> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(6L * n * n)
        val densa = MatrizDensa.de(a)
        val hes = Hessenberg.reducir(densa, ctx)
        val h = hes.h
        val v = hes.q
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        val iteraciones = hqr2(h, v, re, im, ctx) ?: return Resultado.fallo(
            ErrorNumerico.NoConverge(MAX_ITERACIONES_POR_VALOR * n, MAX_ITERACIONES_POR_VALOR * n, "el algoritmo QR de Francis no deflactó todos los valores propios"),
        )
        // T limpia: nada bajo la primera subdiagonal, y las subdiagonales de bloques 1×1 a cero
        for (i in 0 until n) for (j in 0 until n) if (i > j + 1) h[i, j] = 0.0
        val avisos = ArrayList<Aviso>()
        val escala = max(Normas.normaInf(densa), 1e-300)
        // comprobación posterior: ‖A − Q·T·Qᵀ‖ y la ortogonalidad de Q
        val qt = MatrizDensa.producto(MatrizDensa.producto(v, h), v.transpuesta())
        for (i in qt.datos.indices) qt.datos[i] -= densa.datos[i]
        val residuo = Normas.normaInf(qt)
        val g = MatrizDensa.producto(v.transpuesta(), v)
        for (i in 0 until n) g[i, i] -= 1.0
        val ort = Normas.normaInf(g)
        val tol = 100.0 * n * EPS
        // la suma de los valores propios es la traza y su producto el determinante (coherencia del espectro)
        var traza = 0.0
        for (i in 0 until n) traza += densa[i, i]
        val suma = re.sum()
        val trazaOk = abs(suma - traza) <= 1e3 * n * EPS * max(escala, 1.0)
        if (!trazaOk) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La suma de los valores propios (${"%.6g".formatearRaiz(suma)}) se aparta de la traza (${"%.6g".formatearRaiz(traza)}): el espectro es muy sensible."))
        val f = FactorizacionSchur(v.aValor(), h.aValor(), Valor.VectorComplejo(re, im), iteraciones)
        return Resultado.exito(
            f, CriterioParada.MetodoDirecto, MetodoId.MATRICES_SCHUR,
            iteraciones = iteraciones,
            residuo = Residuo(residuo, escala, "‖A − Q·T·Qᵀ‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("‖A − Q·T·Qᵀ‖∞/‖A‖∞ y ‖QᵀQ − I‖∞ ≤ 100·n·ε", residuo <= tol * escala && ort <= tol, max(residuo / escala, ort)),
        )
    }

    /**
     * Algoritmo QR de Francis sobre la Hessenberg [h] (se destruye) acumulando en [v]. Escribe los valores propios en [d] (partes reales) y [e] (partes
     * imaginarias). Devuelve el número de iteraciones o `null` si no converge. Es la parte de forma de Schur de `hqr2` (JAMA / EISPACK), sin el paso de
     * vectores propios (que aquí se hace por iteración inversa).
     */
    private fun hqr2(h: MatrizDensa, v: MatrizDensa, d: DoubleArray, e: DoubleArray, ctx: ContextoCalculo): Int? {
        val nn = h.filas
        var n = nn - 1
        val low = 0
        val high = nn - 1
        val eps = EPS
        var exshift = 0.0
        var p = 0.0
        var q = 0.0
        var r = 0.0
        var s: Double
        var z: Double
        var w: Double
        var x: Double
        var y: Double
        var norma = 0.0
        for (i in 0 until nn) for (j in max(i - 1, 0) until nn) norma += abs(h[i, j])
        var iter = 0
        var total = 0
        val maximo = MAX_ITERACIONES_POR_VALOR * nn
        while (n >= low) {
            ctx.punto()
            // buscar una subdiagonal pequeña
            var l = n
            while (l > low) {
                s = abs(h[l - 1, l - 1]) + abs(h[l, l])
                if (s == 0.0) s = norma
                if (abs(h[l, l - 1]) < eps * s) break
                l--
            }
            if (l == n) {
                // una raíz
                h[n, n] = h[n, n] + exshift
                d[n] = h[n, n]
                e[n] = 0.0
                if (n > 0) h[n, n - 1] = 0.0
                n--
                iter = 0
            } else if (l == n - 1) {
                // dos raíces
                w = h[n, n - 1] * h[n - 1, n]
                p = (h[n - 1, n - 1] - h[n, n]) / 2.0
                q = p * p + w
                z = sqrt(abs(q))
                h[n, n] = h[n, n] + exshift
                h[n - 1, n - 1] = h[n - 1, n - 1] + exshift
                x = h[n, n]
                if (q >= 0) {
                    // par real: se rota el bloque 2×2 hasta dejarlo triangular
                    z = if (p >= 0) p + z else p - z
                    d[n - 1] = x + z
                    d[n] = d[n - 1]
                    if (z != 0.0) d[n] = x - w / z
                    e[n - 1] = 0.0
                    e[n] = 0.0
                    x = h[n, n - 1]
                    s = abs(x) + abs(z)
                    p = x / s
                    q = z / s
                    r = sqrt(p * p + q * q)
                    p /= r
                    q /= r
                    for (j in n - 1 until nn) {
                        z = h[n - 1, j]
                        h[n - 1, j] = q * z + p * h[n, j]
                        h[n, j] = q * h[n, j] - p * z
                    }
                    for (i in 0..n) {
                        z = h[i, n - 1]
                        h[i, n - 1] = q * z + p * h[i, n]
                        h[i, n] = q * h[i, n] - p * z
                    }
                    for (i in low..high) {
                        z = v[i, n - 1]
                        v[i, n - 1] = q * z + p * v[i, n]
                        v[i, n] = q * v[i, n] - p * z
                    }
                    h[n, n - 1] = 0.0
                } else {
                    // par complejo conjugado
                    d[n - 1] = x + p
                    d[n] = x + p
                    e[n - 1] = z
                    e[n] = -z
                }
                if (n - 2 >= 0) h[n - 1, n - 2] = 0.0
                n -= 2
                iter = 0
            } else {
                // sin convergencia: paso de Francis
                x = h[n, n]
                y = 0.0
                w = 0.0
                if (l < n) {
                    y = h[n - 1, n - 1]
                    w = h[n, n - 1] * h[n - 1, n]
                }
                if (iter == 10) {
                    // desplazamiento excepcional de Wilkinson
                    exshift += x
                    for (i in low..n) h[i, i] -= x
                    s = abs(h[n, n - 1]) + abs(h[n - 1, n - 2])
                    x = 0.75 * s
                    y = x
                    w = -0.4375 * s * s
                }
                if (iter == 30) {
                    // el desplazamiento excepcional de MATLAB
                    s = (y - x) / 2.0
                    s = s * s + w
                    if (s > 0) {
                        s = sqrt(s)
                        if (y < x) s = -s
                        s = x - w / ((y - x) / 2.0 + s)
                        for (i in low..n) h[i, i] -= s
                        exshift += s
                        x = 0.964
                        y = x
                        w = x
                    }
                }
                iter++
                total++
                if (total > maximo) return null
                // dos subdiagonales pequeñas consecutivas
                var m = n - 2
                while (m >= l) {
                    z = h[m, m]
                    r = x - z
                    s = y - z
                    p = (r * s - w) / h[m + 1, m] + h[m, m + 1]
                    q = h[m + 1, m + 1] - z - r - s
                    r = h[m + 2, m + 1]
                    s = abs(p) + abs(q) + abs(r)
                    p /= s
                    q /= s
                    r /= s
                    if (m == l) break
                    if (abs(h[m, m - 1]) * (abs(q) + abs(r)) < eps * (abs(p) * (abs(h[m - 1, m - 1]) + abs(z) + abs(h[m + 1, m + 1])))) break
                    m--
                }
                for (i in m + 2..n) {
                    h[i, i - 2] = 0.0
                    if (i > m + 2) h[i, i - 3] = 0.0
                }
                // paso doble QR sobre las filas l..n y columnas m..n
                var k = m
                while (k <= n - 1) {
                    val notlast = k != n - 1
                    var saltar = false
                    if (k != m) {
                        p = h[k, k - 1]
                        q = h[k + 1, k - 1]
                        r = if (notlast) h[k + 2, k - 1] else 0.0
                        x = abs(p) + abs(q) + abs(r)
                        if (x == 0.0) saltar = true else {
                            p /= x
                            q /= x
                            r /= x
                        }
                    }
                    if (!saltar) {
                        s = sqrt(p * p + q * q + r * r)
                        if (p < 0) s = -s
                        if (s != 0.0) {
                            if (k != m) h[k, k - 1] = -s * x else if (l != m) h[k, k - 1] = -h[k, k - 1]
                            p += s
                            x = p / s
                            y = q / s
                            z = r / s
                            q /= p
                            r /= p
                            for (j in k until nn) {
                                p = h[k, j] + q * h[k + 1, j]
                                if (notlast) {
                                    p += r * h[k + 2, j]
                                    h[k + 2, j] = h[k + 2, j] - p * z
                                }
                                h[k, j] = h[k, j] - p * x
                                h[k + 1, j] = h[k + 1, j] - p * y
                            }
                            for (i in 0..min(n, k + 3)) {
                                p = x * h[i, k] + y * h[i, k + 1]
                                if (notlast) {
                                    p += z * h[i, k + 2]
                                    h[i, k + 2] = h[i, k + 2] - p * r
                                }
                                h[i, k] = h[i, k] - p
                                h[i, k + 1] = h[i, k + 1] - p * q
                            }
                            for (i in low..high) {
                                p = x * v[i, k] + y * v[i, k + 1]
                                if (notlast) {
                                    p += z * v[i, k + 2]
                                    v[i, k + 2] = v[i, k + 2] - p * r
                                }
                                v[i, k] = v[i, k] - p
                                v[i, k + 1] = v[i, k + 1] - p * q
                            }
                        }
                    }
                    k++
                }
            }
        }
        return total
    }
}
