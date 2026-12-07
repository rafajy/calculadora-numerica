package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.SVD
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Componentes principales: [varianzas] de cada componente, [proporcion] explicada, [componentes] (p×k, por columnas) y [puntuaciones] (m×k). */
class AnalisisComponentes internal constructor(
    val varianzas: DoubleArray,
    val proporcion: DoubleArray,
    val componentes: Valor.Matriz,
    val puntuaciones: Valor.Matriz,
    val medias: DoubleArray,
    val escalas: DoubleArray,
    val estandarizado: Boolean,
) : ConSalidas {
    val acumulada: DoubleArray get() { var s = 0.0; return DoubleArray(proporcion.size) { s += proporcion[it]; s } }
    fun componente(k: Int): DoubleArray = DoubleArray(componentes.filas) { componentes[it, k] }
    override fun salidas(): List<Salida> = listOf(
        Salida("proporción explicada", Valor.Vector(proporcion)),
        Salida("varianzas", Valor.Vector(varianzas)),
        Salida("componentes", componentes),
        Salida("puntuaciones", puntuaciones),
    )
}

/** Resultado de k-medias: [centros], el grupo (0…k−1) de cada dato y la inercia (suma de distancias² a su centro). */
class Agrupamiento internal constructor(val centros: List<DoubleArray>, val grupos: IntArray, val inercia: Double, val arranques: Int) : ConSalidas {
    val tamanos: IntArray get() = IntArray(centros.size) { g -> grupos.count { it == g } }
    override fun salidas(): List<Salida> = listOf(
        Salida("inercia", Valor.Escalar(inercia)),
        Salida("centros", Valor.Matriz(centros.size, centros[0].size, DoubleArray(centros.size * centros[0].size) { centros[it / centros[0].size][it % centros[0].size] })),
        Salida("grupos", Valor.Vector(DoubleArray(grupos.size) { grupos[it] + 1.0 })),
    )
}

/**
 * Una superficie z = s(x, y) construida a partir de datos dispersos: [evaluar] devuelve null donde no está definida (fuera de la envolvente
 * convexa en Delaunay). [triangulos] solo en Delaunay; [r2] y [formula] en la regresión.
 */
class InterpolacionPlano internal constructor(
    val xs: DoubleArray,
    val ys: DoubleArray,
    val zs: DoubleArray,
    val triangulos: List<IntArray>,
    val r2: Double?,
    val formula: String,
    private val f: (Double, Double) -> Double?,
) : ConSalidas {
    fun evaluar(x: Double, y: Double): Double? = f(x, y)

    /** z en una malla de n×n sobre el rectángulo de los datos (NaN donde no está definida). */
    fun malla(n: Int): Valor.Tabla {
        val x0 = xs.min(); val x1 = xs.max(); val y0 = ys.min(); val y1 = ys.max()
        val filas = ArrayList<DoubleArray>()
        for (i in 0..n) for (j in 0..n) {
            val x = x0 + (x1 - x0) * i / n; val y = y0 + (y1 - y0) * j / n
            val z = f(x, y) ?: continue
            filas.add(doubleArrayOf(x, y, z))
        }
        return Valor.Tabla(listOf("x", "y", "z"), filas)
    }

    override fun salidas(): List<Salida> = listOfNotNull(
        f(xs.average(), ys.average())?.let { Salida("z en el centro de los datos", Valor.Escalar(it)) },
        r2?.let { Salida("R²", Valor.Escalar(it)) },
        Salida("malla", malla(30)),
    )
}

/**
 * **Análisis multivariante y datos en el plano** (fase 27E, PM17):
 * - PCA por la SVD de los datos centrados (y estandarizados) (Jolliffe, *Principal Component Analysis*, 2.ª ed., 2002, cap. 3), nunca por la
 *   matriz de covarianzas, que eleva al cuadrado el número de condición;
 * - k-medias de Lloyd con inicio k-means++ (Arthur y Vassilvitskii, 2007), varios arranques con semilla y el de menor inercia;
 * - interpolación lineal sobre la triangulación de Delaunay (Bowyer-Watson, 1981) en coordenadas normalizadas;
 * - funciones de base radial de placa delgada φ(r) = r² ln r con parte lineal (Duchon, 1977; Wendland, *Scattered Data Approximation*, cap. 8);
 * - regresión polinómica en dos variables por QR (21J).
 */
object Multivariante {
    private const val ARRANQUES = 10
    private const val MAX_PUNTOS_PLANO = 3000

    // ---------- PCA ----------

    fun componentesPrincipales(datos: List<DoubleArray>, estandarizar: Boolean, ctx: ContextoCalculo): Resultado<AnalisisComponentes> {
        val m = datos.size
        if (m < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos 2 filas"))
        val p = datos[0].size
        if (p < 2 || datos.any { it.size != p }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "todas las filas con el mismo número de columnas (al menos 2)"))
        if (datos.any { f -> f.any { !it.isFinite() } }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        ctx.reservarCeldas(m.toLong() * p * 3)
        val medias = DoubleArray(p) { j -> Momentos.media(DoubleArray(m) { datos[it][j] }) }
        val escalas = DoubleArray(p) { j ->
            if (!estandarizar) 1.0 else {
                val d = sqrt((0 until m).sumOf { (datos[it][j] - medias[j]).let { v -> v * v } } / (m - 1))
                d
            }
        }
        escalas.indexOfFirst { !(it > 0) }.takeIf { it >= 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "la columna ${it + 1} es constante: no se puede estandarizar")) }
        val z = DoubleArray(m * p) { (datos[it / p][it % p] - medias[it % p]) / escalas[it % p] }
        val svd = (SVD.factorizar(Valor.Matriz(m, p, z), ctx) as? Resultado.Exito)?.valor ?: return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la SVD de los datos no converge"))
        val k = svd.k
        val total = (0 until m * p).sumOf { z[it] * z[it] } / (m - 1)
        val varianzas = DoubleArray(k) { svd.s[it] * svd.s[it] / (m - 1) }
        val suma = varianzas.sum()
        val proporcion = DoubleArray(k) { if (suma > 0) varianzas[it] / suma else 0.0 }
        val comp = Valor.Matriz(p, k, DoubleArray(p * k) { svd.v[it / k, it % k] })
        val punt = Valor.Matriz(m, k, DoubleArray(m * k) { svd.u[it / k, it % k] * svd.s[it % k] })
        // comprobación: Σ varianzas = varianza total y reconstrucción U·S·Vᵀ = Z
        var err = 0.0; var nz = 0.0
        for (i in 0 until m) for (j in 0 until p) {
            var s = 0.0
            for (c in 0 until k) s += punt[i, c] * comp[j, c]
            err = max(err, abs(s - z[i * p + j])); nz = max(nz, abs(z[i * p + j]))
        }
        val rel = err / max(nz, 1e-300)
        val difTotal = abs(total - suma) / max(total, 1e-300)
        return Resultado.exito(
            AnalisisComponentes(varianzas, proporcion, comp, punt, medias, escalas, estandarizar), CriterioParada.MetodoDirecto, MetodoId.MULTI_PCA,
            comprobacion = Comprobacion("puntuaciones·componentesᵀ reconstruyen los datos y las varianzas suman la total", rel <= 1e-12 * max(m, p) && difTotal <= 1e-12, max(rel, difTotal)),
        )
    }

    // ---------- k-medias ----------

    fun kMedias(datos: List<DoubleArray>, k: Int, semilla: Long, ctx: ContextoCalculo): Resultado<Agrupamiento> {
        val n = datos.size
        if (k < 1 || k > 50) return Resultado.fallo(ErrorNumerico.ParametroInvalido("k", "entre 1 y 50"))
        if (n < k) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos k = $k filas (hay $n)"))
        val p = datos[0].size
        if (p < 1 || datos.any { it.size != p }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "todas las filas con el mismo número de columnas"))
        if (datos.any { f -> f.any { !it.isFinite() } }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        val rng = Rng(semilla)
        var mejor: Triple<List<DoubleArray>, IntArray, Double>? = null
        for (arranque in 0 until ARRANQUES) {
            ctx.punto()
            val r = lloyd(datos, k, p, rng, ctx)
            if (mejor == null || r.third < mejor.third) mejor = r
        }
        val (centros, grupos, inercia) = mejor!!
        // comprobación: cada dato está en el grupo de su centro más cercano
        val ok = datos.indices.all { i -> grupos[i] == masCercano(datos[i], centros).first }
        return Resultado.exito(
            Agrupamiento(centros, grupos, inercia, ARRANQUES), CriterioParada.MetodoDirecto, MetodoId.MULTI_KMEDIAS,
            avisos = listOf(es.rafael.calcnumerica.core.common.Aviso(es.rafael.calcnumerica.core.common.CodigoAviso.GENERAL, "k-medias da un óptimo local: el mejor de $ARRANQUES arranques con la semilla $semilla; las distancias se miden en las unidades de los datos")),
            comprobacion = Comprobacion("cada dato pertenece al grupo de su centro más cercano", ok, if (ok) 0.0 else 1.0),
        )
    }

    private fun d2(a: DoubleArray, b: DoubleArray): Double { var s = 0.0; for (i in a.indices) { val d = a[i] - b[i]; s += d * d }; return s }

    private fun masCercano(x: DoubleArray, c: List<DoubleArray>): Pair<Int, Double> {
        var bi = 0; var bd = Double.POSITIVE_INFINITY
        for (j in c.indices) { val d = d2(x, c[j]); if (d < bd) { bd = d; bi = j } }
        return bi to bd
    }

    private fun lloyd(datos: List<DoubleArray>, k: Int, p: Int, rng: Rng, ctx: ContextoCalculo): Triple<List<DoubleArray>, IntArray, Double> {
        val n = datos.size
        // k-means++
        val centros = ArrayList<DoubleArray>()
        centros.add(datos[rng.siguienteInt(n)].copyOf())
        val dist = DoubleArray(n) { d2(datos[it], centros[0]) }
        while (centros.size < k) {
            val total = dist.sum()
            var elegido = rng.siguienteInt(n)
            if (total > 0) {
                var u = rng.siguienteDouble() * total
                for (i in 0 until n) { u -= dist[i]; if (u <= 0) { elegido = i; break } }
            }
            centros.add(datos[elegido].copyOf())
            for (i in 0 until n) dist[i] = min(dist[i], d2(datos[i], centros.last()))
        }
        val grupos = IntArray(n) { -1 }
        for (it in 0 until 300) {
            ctx.punto()
            var cambios = 0
            for (i in 0 until n) { val g = masCercano(datos[i], centros).first; if (g != grupos[i]) { grupos[i] = g; cambios++ } }
            if (cambios == 0) break
            for (g in 0 until k) {
                val miembros = (0 until n).filter { grupos[it] == g }
                if (miembros.isEmpty()) {
                    // grupo vacío: se recoloca en el dato más lejano de su centro
                    val lejos = (0 until n).maxByOrNull { d2(datos[it], centros[grupos[it]]) }!!
                    centros[g] = datos[lejos].copyOf(); grupos[lejos] = g
                } else centros[g] = DoubleArray(p) { j -> miembros.sumOf { datos[it][j] } / miembros.size }
            }
        }
        val inercia = (0 until n).sumOf { d2(datos[it], centros[grupos[it]]) }
        return Triple(centros, grupos, inercia)
    }

    // ---------- datos en el plano ----------

    private fun validarPlano(xs: DoubleArray, ys: DoubleArray, zs: DoubleArray, minimo: Int): ErrorNumerico? {
        if (xs.size != ys.size || xs.size != zs.size) return ErrorNumerico.ParametroInvalido("datos", "x, y, z con el mismo número de datos")
        if (xs.size < minimo) return ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos $minimo puntos")
        if (xs.size > MAX_PUNTOS_PLANO) return ErrorNumerico.ParametroInvalido("datos", "como mucho $MAX_PUNTOS_PLANO puntos")
        if ((xs + ys + zs).any { !it.isFinite() }) return ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito")
        val vistos = HashSet<Pair<Double, Double>>()
        for (i in xs.indices) if (!vistos.add(xs[i] to ys[i])) return ErrorNumerico.ParametroInvalido("datos", "el punto (${xs[i]}, ${ys[i]}) está repetido")
        return null
    }

    /** Normalización afín al cuadrado unidad (mismo factor en x e y para no deformar los círculos). */
    private class Norma(xs: DoubleArray, ys: DoubleArray) {
        val cx = (xs.min() + xs.max()) / 2; val cy = (ys.min() + ys.max()) / 2
        val s = max(max(xs.max() - xs.min(), ys.max() - ys.min()), 1e-300)
        fun x(v: Double) = (v - cx) / s
        fun y(v: Double) = (v - cy) / s
    }

    private fun orient(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double) = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)

    /** > 0 si d está dentro del círculo de a, b, c (en orden antihorario). */
    private fun enCirculo(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, dx: Double, dy: Double): Double {
        val adx = ax - dx; val ady = ay - dy; val bdx = bx - dx; val bdy = by - dy; val cdx = cx - dx; val cdy = cy - dy
        val a2 = adx * adx + ady * ady; val b2 = bdx * bdx + bdy * bdy; val c2 = cdx * cdx + cdy * cdy
        return adx * (bdy * c2 - b2 * cdy) - ady * (bdx * c2 - b2 * cdx) + a2 * (bdx * cdy - bdy * cdx)
    }

    /** Triangulación de Delaunay por Bowyer-Watson; triángulos con los índices en orden antihorario. */
    internal fun triangular(px: DoubleArray, py: DoubleArray, ctx: ContextoCalculo): List<IntArray> {
        val n = px.size
        val x = px.copyOf(n + 3); val y = py.copyOf(n + 3)
        // supertriángulo alrededor del cuadrado [−½, ½]² normalizado
        x[n] = -50.0; y[n] = -50.0; x[n + 1] = 50.0; y[n + 1] = -50.0; x[n + 2] = 0.0; y[n + 2] = 50.0
        var tris = ArrayList<IntArray>()
        tris.add(intArrayOf(n, n + 1, n + 2))
        for (i in 0 until n) {
            ctx.punto()
            val malos = ArrayList<IntArray>(); val buenos = ArrayList<IntArray>()
            for (t in tris) if (enCirculo(x[t[0]], y[t[0]], x[t[1]], y[t[1]], x[t[2]], y[t[2]], x[i], y[i]) > 0) malos.add(t) else buenos.add(t)
            // borde de la cavidad: aristas que pertenecen a un solo triángulo malo
            val cuenta = HashMap<Long, Int>()
            fun clave(a: Int, b: Int) = min(a, b).toLong() * (n + 3) + max(a, b)
            for (t in malos) for (e in 0..2) { val k = clave(t[e], t[(e + 1) % 3]); cuenta[k] = (cuenta[k] ?: 0) + 1 }
            for (t in malos) for (e in 0..2) {
                val a = t[e]; val b = t[(e + 1) % 3]
                if (cuenta[clave(a, b)] == 1) {
                    val nt = if (orient(x[a], y[a], x[b], y[b], x[i], y[i]) > 0) intArrayOf(a, b, i) else intArrayOf(b, a, i)
                    buenos.add(nt)
                }
            }
            tris = buenos
        }
        return tris.filter { t -> t.all { it < n } && orient(px[t[0]], py[t[0]], px[t[1]], py[t[1]], px[t[2]], py[t[2]]) > 1e-14 }
    }

    /** Ningún punto dentro (estrictamente, con tolerancia) del círculo circunscrito de ningún triángulo. */
    fun cumpleDelaunay(xs: DoubleArray, ys: DoubleArray, tris: List<IntArray>): Boolean {
        val nm = Norma(xs, ys)
        val x = DoubleArray(xs.size) { nm.x(xs[it]) }; val y = DoubleArray(ys.size) { nm.y(ys[it]) }
        return tris.all { t -> x.indices.all { i -> i in t || enCirculo(x[t[0]], y[t[0]], x[t[1]], y[t[1]], x[t[2]], y[t[2]], x[i], y[i]) <= 1e-12 } }
    }

    fun delaunay(xs: DoubleArray, ys: DoubleArray, zs: DoubleArray, ctx: ContextoCalculo): Resultado<InterpolacionPlano> {
        validarPlano(xs, ys, zs, 3)?.let { return Resultado.fallo(it) }
        val nm = Norma(xs, ys)
        val x = DoubleArray(xs.size) { nm.x(xs[it]) }; val y = DoubleArray(ys.size) { nm.y(ys[it]) }
        val tris = triangular(x, y, ctx)
        if (tris.isEmpty()) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("los puntos están alineados: no hay ningún triángulo"))
        val f = { qx: Double, qy: Double ->
            val ux = nm.x(qx); val uy = nm.y(qy)
            var r: Double? = null
            for (t in tris) {
                val (a, b, c) = Triple(t[0], t[1], t[2])
                val area = orient(x[a], y[a], x[b], y[b], x[c], y[c])
                val l1 = orient(ux, uy, x[b], y[b], x[c], y[c]) / area
                val l2 = orient(x[a], y[a], ux, uy, x[c], y[c]) / area
                val l3 = 1 - l1 - l2
                if (l1 >= -1e-12 && l2 >= -1e-12 && l3 >= -1e-12) { r = l1 * zs[a] + l2 * zs[b] + l3 * zs[c]; break }
            }
            r
        }
        val ok = cumpleDelaunay(xs, ys, tris)
        return Resultado.exito(
            InterpolacionPlano(xs, ys, zs, tris, null, "lineal por tramos en ${tris.size} triángulos", f), CriterioParada.MetodoDirecto, MetodoId.MULTI_DELAUNAY,
            avisos = listOf(es.rafael.calcnumerica.core.common.Aviso(es.rafael.calcnumerica.core.common.CodigoAviso.GENERAL, "solo está definida dentro de la envolvente convexa de los puntos: no se extrapola")),
            comprobacion = Comprobacion("propiedad de Delaunay (círculos circunscritos vacíos)", ok, if (ok) 0.0 else 1.0),
        )
    }

    private fun resolver(m: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val escala = m.maxOf { f -> f.maxOf { abs(it) } }
        for (c in 0 until n) {
            val p = (c until n).maxByOrNull { abs(m[it][c]) }!!
            if (!(abs(m[p][c]) > 1e-13 * escala)) return null
            if (p != c) { val tm = m[p]; m[p] = m[c]; m[c] = tm; val tb = b[p]; b[p] = b[c]; b[c] = tb }
            for (r in c + 1 until n) { val f = m[r][c] / m[c][c]; if (f != 0.0) { for (k in c until n) m[r][k] -= f * m[c][k]; b[r] -= f * b[c] } }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) { var s = b[r]; for (k in r + 1 until n) s -= m[r][k] * x[k]; x[r] = s / m[r][r] }
        return x
    }

    private fun phi(r2: Double) = if (r2 <= 0.0) 0.0 else 0.5 * r2 * ln(r2) // r² ln r = ½ r² ln r²

    fun rbfPlacaDelgada(xs: DoubleArray, ys: DoubleArray, zs: DoubleArray, ctx: ContextoCalculo): Resultado<InterpolacionPlano> {
        validarPlano(xs, ys, zs, 3)?.let { return Resultado.fallo(it) }
        val n = xs.size
        ctx.reservarCeldas((n + 3).toLong() * (n + 3))
        val nm = Norma(xs, ys)
        val x = DoubleArray(n) { nm.x(xs[it]) }; val y = DoubleArray(n) { nm.y(ys[it]) }
        val zesc = max(zs.maxOf { abs(it) }, 1e-300)
        val m = Array(n + 3) { i -> DoubleArray(n + 3) { j ->
            ctx.punto()
            when {
                i < n && j < n -> phi((x[i] - x[j]).let { it * it } + (y[i] - y[j]).let { it * it })
                i < n -> when (j - n) { 0 -> 1.0; 1 -> x[i]; else -> y[i] }
                j < n -> when (i - n) { 0 -> 1.0; 1 -> x[j]; else -> y[j] }
                else -> 0.0
            }
        } }
        val b = DoubleArray(n + 3) { if (it < n) zs[it] / zesc else 0.0 }
        val c = resolver(m, b) ?: return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("el sistema de la placa delgada es singular (¿todos los puntos alineados?)"))
        val f = { qx: Double, qy: Double ->
            val ux = nm.x(qx); val uy = nm.y(qy)
            var s = c[n] + c[n + 1] * ux + c[n + 2] * uy
            for (i in 0 until n) s += c[i] * phi((ux - x[i]).let { it * it } + (uy - y[i]).let { it * it })
            s * zesc
        }
        val peor = (0 until n).maxOf { abs(f(xs[it], ys[it]) - zs[it]) } / zesc
        return Resultado.exito(
            InterpolacionPlano(xs, ys, zs, emptyList(), null, "Σ wᵢ·r² ln r + a + b·x + c·y ($n centros)") { qx, qy -> f(qx, qy) }, CriterioParada.MetodoDirecto, MetodoId.MULTI_RBF,
            comprobacion = Comprobacion("interpola los $n nodos", peor <= 1e-9, peor),
        )
    }

    fun regresion2D(xs: DoubleArray, ys: DoubleArray, zs: DoubleArray, grado: Int, ctx: ContextoCalculo): Resultado<InterpolacionPlano> {
        if (grado !in 1..6) return Resultado.fallo(ErrorNumerico.ParametroInvalido("grado", "entre 1 y 6"))
        if (xs.size != ys.size || xs.size != zs.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "x, y, z con el mismo número de datos"))
        val terminos = ArrayList<Pair<Int, Int>>()
        for (g in 1..grado) for (j in 0..g) terminos.add((g - j) to j)
        fun nombre(i: Int, j: Int): String {
            val px = when (i) { 0 -> ""; 1 -> "x"; else -> "x^$i" }; val py = when (j) { 0 -> ""; 1 -> "y"; else -> "y^$j" }
            return listOf(px, py).filter { it.isNotEmpty() }.joinToString("*")
        }
        val cols = terminos.map { (i, j) -> DoubleArray(xs.size) { Math.pow(xs[it], i.toDouble()) * Math.pow(ys[it], j.toDouble()) } }
        val r = RegresionMultiple.ajustar(zs, cols, terminos.map { nombre(it.first, it.second) }, ctx)
        if (r !is Resultado.Exito) return r as Resultado.Fallo
        val c = r.valor.coeficientes
        val f = { x: Double, y: Double -> c[0] + terminos.indices.sumOf { k -> c[k + 1] * Math.pow(x, terminos[k].first.toDouble()) * Math.pow(y, terminos[k].second.toDouble()) } }
        val formula = "z = " + (listOf(fmt(c[0])) + terminos.indices.map { k -> "${fmt(c[k + 1])}*${nombre(terminos[k].first, terminos[k].second)}" }).joinToString(" + ").replace("+ -", "- ")
        // comprobación independiente: los residuos son ortogonales a la constante y a cada término (ecuaciones normales)
        val res = DoubleArray(xs.size) { zs[it] - f(xs[it], ys[it]) }
        val nr = sqrt(res.sumOf { it * it }); val nz = sqrt(zs.sumOf { it * it })
        val peor = if (nr <= 1e-13 * max(nz, 1e-300)) nr / max(nz, 1e-300) else (listOf(DoubleArray(xs.size) { 1.0 }) + cols).maxOf { c ->
            abs(c.indices.sumOf { c[it] * res[it] }) / (sqrt(c.sumOf { it * it }) * nr)
        }
        return Resultado.exito(
            InterpolacionPlano(xs, ys, zs, emptyList(), r.valor.r2, formula) { x, y -> f(x, y) }, CriterioParada.MetodoDirecto, MetodoId.MULTI_REGRESION_2D,
            avisos = r.avisos, comprobacion = Comprobacion("residuos ortogonales a los términos (ecuaciones normales)", peor <= 1e-8, peor),
        )
    }

    private fun fmt(v: Double) = "%.6g".formatearRaiz(v)
}
