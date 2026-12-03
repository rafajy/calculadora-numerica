package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ListaRaices
import es.rafael.calcnumerica.core.roots.RegionesAtraccion
import es.rafael.calcnumerica.core.roots.SensibilidadRaiz
import es.rafael.calcnumerica.core.roots.TipoRaiz
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Las gráficas del módulo de raíces (SPEC §4: «gráfica del residuo»). */
object GraficosRaiz {
    const val COLOR_CURVA = 0xFF1F4E8C.toInt()
    const val COLOR_PUNTOS = 0xFFC62828.toInt()
    const val COLOR_RAIZ = 0xFF2E7D32.toInt()
    const val COLOR_EJE = 0xFF9E9E9E.toInt()

    /**
     * |f(xₖ)| frente a la iteración k, con el eje vertical LOGARÍTMICO: se ve cuánto baja el residuo y a qué ritmo (una recta = convergencia
     * lineal; una curva que se acelera = superlineal). Los residuos exactamente 0 no se pueden dibujar en escala logarítmica y se omiten.
     * `null` si la traza no tiene las columnas `k` y `f(x)`.
     */
    fun residuo(traza: Traza): PlotScene? {
        val columnaK = traza.columnas.indexOf("k")
        val columnaF = traza.columnas.indexOf("f(x)")
        if (columnaK < 0 || columnaF < 0 || traza.filas.isEmpty()) return null
        val ks = DoubleArray(traza.filas.size) { traza.filas[it][columnaK] }
        val residuos = DoubleArray(traza.filas.size) { abs(traza.filas[it][columnaF]) }
        val validos = residuos.indices.filter { residuos[it] > 0.0 && residuos[it].isFinite() }
        val x = DoubleArray(validos.size) { ks[validos[it]] }
        val y = DoubleArray(validos.size) { residuos[validos[it]] }
        return PlotScene(
            listOf(Polilinea(x, y, COLOR_CURVA), Puntos(x, y, COLOR_PUNTOS)),
            ejeX = EjeSpec("iteración k"),
            ejeY = EjeSpec("|f(x)|", TipoEscala.LOGARITMICA),
            titulo = "Residuo",
        )
    }

    /**
     * La función f en [a, b] (muestreo uniforme de [muestras] puntos; donde no está definida, la línea se corta), el eje y = 0, los puntos de
     * las iteraciones (columnas `x` y `f(x)` de la [traza]) y la raíz marcada.
     */
    fun funcion(f: FuncionEscalar, a: Double, b: Double, traza: Traza?, raiz: Double?, muestras: Int = 400): PlotScene {
        val n = muestras.coerceAtLeast(2)
        val xs = DoubleArray(n) { a + (b - a) * it / (n - 1) }
        val ys = DoubleArray(n) { val v = f.evaluar(xs[it]); if (v.isFinite()) v else Double.NaN }
        val ventana = ventanaY(ys)
        val primitivas = ArrayList<Primitiva>()
        primitivas.add(LineaHorizontal(0.0, COLOR_EJE, 1f, false))
        primitivas.add(if (ventana == null) Polilinea(xs, ys, COLOR_CURVA) else cortarPolos(xs, ys, ventana))
        if (traza != null) {
            val cx = traza.columnas.indexOf("x")
            val cf = traza.columnas.indexOf("f(x)")
            if (cx >= 0 && cf >= 0) {
                val px = DoubleArray(traza.filas.size) { traza.filas[it][cx] }
                val py = DoubleArray(traza.filas.size) { traza.filas[it][cf] }
                primitivas.add(Puntos(px, py, COLOR_PUNTOS, 3f))
            }
        }
        if (raiz != null) primitivas.add(LineaVertical(raiz, COLOR_RAIZ))
        return PlotScene(primitivas, EjeSpec("x"), EjeSpec("f(x)", min = ventana?.first, max = ventana?.second), "f(x)")
    }

    /** Fase 30A: el color de las marcas de la minigráfica (el intervalo [a, b] y el punto inicial). */
    const val COLOR_MARCA = 0xFFE65100.toInt()

    /**
     * Fase 30A (usabilidad): la minigráfica de f que se ve mientras se escribe en Raíces, para elegir bien el intervalo o el punto inicial. La
     * ventana horizontal es [a, b] con un 20 % de margen a cada lado (con las dos líneas del intervalo), o x₀ ± 5 (con x₀ marcado), o [−10, 10];
     * el eje y = 0 siempre, y la ventana vertical, la de [funcion] (recorta los polos). Un intervalo vacío o al revés no se usa.
     */
    fun vistaPrevia(f: FuncionEscalar, a: Double?, b: Double?, x0: Double?, muestras: Int = 240): PlotScene {
        val intervalo = if (a != null && b != null && a.isFinite() && b.isFinite() && b > a) a to b else null
        val (lo, hi) = when {
            intervalo != null -> (intervalo.second - intervalo.first).let { w -> (intervalo.first - 0.2 * w) to (intervalo.second + 0.2 * w) }
            x0 != null && x0.isFinite() -> (x0 - 5.0) to (x0 + 5.0)
            else -> -10.0 to 10.0
        }
        val base = funcion(f, lo, hi, null, null, muestras)
        val marcas = ArrayList<Primitiva>()
        intervalo?.let { (ia, ib) -> marcas.add(LineaVertical(ia, COLOR_MARCA, 1.5f, true)); marcas.add(LineaVertical(ib, COLOR_MARCA, 1.5f, true)) }
        if (intervalo == null && x0 != null && x0.isFinite()) {
            val y = f.evaluar(x0)
            marcas.add(Puntos(doubleArrayOf(x0), doubleArrayOf(if (y.isFinite()) y else 0.0), COLOR_MARCA, 4f))
        }
        return PlotScene(base.primitivas + marcas, EjeSpec("x", min = lo, max = hi), base.ejeY, base.titulo)
    }

    /**
     * La ventana vertical de una función con polos: si el rango de los valores es mucho mayor que el que ocupan el 96 % centrales
     * (un `tan x` o un `1/x` muestreados, con valores de 1e12 junto al polo), devuelve la ventana de ese 96 % con un margen y el 0
     * dentro; si no hay polos que aplasten el dibujo, `null` (el eje se ajusta solo).
     */
    internal fun ventanaY(ys: DoubleArray): Pair<Double, Double>? {
        val v = ys.filter { it.isFinite() }.sorted()
        if (v.size < 8) return null
        val q02 = v[(0.02 * (v.size - 1)).toInt()]
        val q98 = v[(0.98 * (v.size - 1)).toInt()]
        val span = q98 - q02
        if (span <= 0.0 || v.last() - v.first() <= 20.0 * span) return null
        val lo = min(q02, 0.0)
        val hi = max(q98, 0.0)
        val margen = 0.25 * (hi - lo)
        return (lo - margen) to (hi + margen)
    }

    /** Parte la curva donde pasa de un extremo a otro de la ventana por un polo (signos opuestos y los dos fuera de la ventana). */
    private fun cortarPolos(xs: DoubleArray, ys: DoubleArray, ventana: Pair<Double, Double>): Polilinea {
        val alto = ventana.second - ventana.first
        val x = ArrayList<Double>()
        val y = ArrayList<Double>()
        for (i in xs.indices) {
            if (i > 0 && ys[i].isFinite() && ys[i - 1].isFinite() && ys[i] * ys[i - 1] < 0.0 && abs(ys[i]) > alto && abs(ys[i - 1]) > alto) {
                x.add(0.5 * (xs[i] + xs[i - 1])); y.add(Double.NaN)
            }
            x.add(xs[i]); y.add(ys[i])
        }
        return Polilinea(x.toDoubleArray(), y.toDoubleArray(), COLOR_CURVA)
    }

    /**
     * f en [a, b] con las raíces de [lista] marcadas (rojo: cambio de signo; naranja: tangencial) y los cambios de signo descartados
     * (un polo o un salto) como líneas verticales grises. Sin [lista] (no se halló ninguna raíz) solo se dibuja la función.
     */
    fun todas(f: FuncionEscalar, a: Double, b: Double, lista: ListaRaices?): PlotScene {
        val base = funcion(f, a, b, null, null, 1200)
        val extra = ArrayList<Primitiva>()
        lista?.descartadas?.forEach { extra.add(LineaVertical(it.x, COLOR_SIN_CONVERGENCIA, 1f, true)) }
        lista?.let { l ->
            for (tipo in TipoRaiz.entries) {
                val xs = l.raices.filter { it.tipo == tipo }.map { it.x }.toDoubleArray()
                if (xs.isNotEmpty()) extra.add(Puntos(xs, DoubleArray(xs.size), if (tipo == TipoRaiz.TANGENCIAL) COLORES_RAICES[3] else COLOR_PUNTOS, 4.5f))
            }
        }
        return PlotScene(base.primitivas + extra, base.ejeX, base.ejeY, "f(x) y sus raíces")
    }

    /**
     * Las curvas de convergencia de varios métodos juntas: |f(xₖ)| frente a k (escala logarítmica), una línea por método con el color
     * [COLORES_RAICES] de su posición. `null` si ninguna traza tiene datos.
     */
    fun convergencia(series: List<Traza>): PlotScene? {
        val primitivas = ArrayList<Primitiva>()
        for ((i, traza) in series.withIndex()) {
            val ck = traza.columnas.indexOf("k")
            val cf = traza.columnas.indexOf("f(x)")
            if (ck < 0 || cf < 0) continue
            val ok = traza.filas.filter { abs(it[cf]) > 0.0 && abs(it[cf]).isFinite() }
            if (ok.isEmpty()) continue
            val color = COLORES_RAICES[i % COLORES_RAICES.size]
            val xs = DoubleArray(ok.size) { ok[it][ck] }
            val ys = DoubleArray(ok.size) { abs(ok[it][cf]) }
            primitivas.add(Polilinea(xs, ys, color, 1.5f))
            primitivas.add(Puntos(xs, ys, color, 2.5f))
        }
        if (primitivas.isEmpty()) return null
        return PlotScene(primitivas, EjeSpec("iteración k"), EjeSpec("|f(x)|", TipoEscala.LOGARITMICA), "Residuo por método")
    }

    /** La raíz x*(λ) (lineal) y la condición κ(λ) (logarítmica); cada una es `null` si no hay datos que dibujar. */
    fun sensibilidad(s: SensibilidadRaiz): Pair<PlotScene?, PlotScene?> {
        val ok = s.lambdas.indices.filter { !s.raices[it].isNaN() }
        val raiz = if (ok.isEmpty()) null else PlotScene(
            listOf(Polilinea(DoubleArray(ok.size) { s.lambdas[ok[it]] }, DoubleArray(ok.size) { s.raices[ok[it]] }, COLOR_CURVA), Puntos(DoubleArray(ok.size) { s.lambdas[ok[it]] }, DoubleArray(ok.size) { s.raices[ok[it]] }, COLOR_PUNTOS, 2.5f)),
            EjeSpec("λ"), EjeSpec("x*(λ)"), "Raíz según el parámetro",
        )
        val kk = ok.filter { s.condiciones[it].isFinite() && s.condiciones[it] > 0.0 }
        val condicion = if (kk.isEmpty()) null else PlotScene(
            listOf(Polilinea(DoubleArray(kk.size) { s.lambdas[kk[it]] }, DoubleArray(kk.size) { s.condiciones[kk[it]] }, COLORES_RAICES[1]), Puntos(DoubleArray(kk.size) { s.lambdas[kk[it]] }, DoubleArray(kk.size) { s.condiciones[kk[it]] }, COLOR_PUNTOS, 2.5f)),
            EjeSpec("λ"), EjeSpec("κ", TipoEscala.LOGARITMICA), "Condición relativa κ(λ)",
        )
        return raiz to condicion
    }

    /** La ventana [a, b] para dibujar f: alrededor de las iteraciones de la [traza] con un margen, o alrededor de [raiz]. */
    fun ventana(traza: Traza?, raiz: Double?, intervalo: Pair<Double, Double>?): Pair<Double, Double> {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        intervalo?.let { lo = min(lo, it.first); hi = max(hi, it.second) }
        val cx = traza?.columnas?.indexOf("x") ?: -1
        if (traza != null && cx >= 0) traza.filas.forEach { if (it[cx].isFinite()) { lo = min(lo, it[cx]); hi = max(hi, it[cx]) } }
        raiz?.takeIf { it.isFinite() }?.let { lo = min(lo, it); hi = max(hi, it) }
        if (!lo.isFinite() || !hi.isFinite()) return -1.0 to 1.0
        val ancho = if (hi > lo) hi - lo else max(abs(lo), 1.0) * 0.5
        return (lo - 0.15 * ancho) to (hi + 0.15 * ancho + if (hi > lo) 0.0 else ancho)
    }

    /** Los colores de las raíces del gráfico de regiones (distinguibles entre sí y del gris de «sin convergencia»). */
    val COLORES_RAICES = intArrayOf(0xFF1F4E8C.toInt(), 0xFFC62828.toInt(), 0xFF2E7D32.toInt(), 0xFFEF6C00.toInt(), 0xFF6A1B9A.toInt(), 0xFF00838F.toInt(), 0xFF8D6E63.toInt(), 0xFFAD1457.toInt(), 0xFF827717.toInt(), 0xFF37474F.toInt())
    const val COLOR_SIN_CONVERGENCIA = 0xFF9E9E9E.toInt()

    /**
     * Regiones de atracción: para cada punto inicial x₀ (eje horizontal) la raíz a la que llegó (eje vertical), coloreado por raíz; los
     * puntos que no convergieron van en gris en una fila por debajo de la raíz menor. `null` si no hay nada que dibujar.
     */
    fun regiones(r: RegionesAtraccion): PlotScene? {
        if (r.raices.isEmpty()) return null
        val primitivas = ArrayList<Primitiva>()
        val minimo = r.raices.min()
        val maximo = r.raices.max()
        val alto = if (maximo > minimo) maximo - minimo else max(1.0, abs(minimo))
        for (k in r.raices.indices) {
            val xs = r.x0s.filterIndexed { i, _ -> r.indiceRaiz[i] == k }.toDoubleArray()
            if (xs.isEmpty()) continue
            primitivas.add(Puntos(xs, DoubleArray(xs.size) { r.raices[k] }, COLORES_RAICES[k % COLORES_RAICES.size], 3f))
        }
        val sinConvergir = r.x0s.filterIndexed { i, _ -> r.indiceRaiz[i] < 0 }.toDoubleArray()
        if (sinConvergir.isNotEmpty()) primitivas.add(Puntos(sinConvergir, DoubleArray(sinConvergir.size) { minimo - 0.15 * alto }, COLOR_SIN_CONVERGENCIA, 3f))
        for (k in r.raices.indices) primitivas.add(LineaHorizontal(r.raices[k], COLORES_RAICES[k % COLORES_RAICES.size], 1f, true))
        return PlotScene(primitivas, EjeSpec("x₀ (punto inicial)"), EjeSpec("raíz alcanzada"), "Regiones de atracción")
    }
}
