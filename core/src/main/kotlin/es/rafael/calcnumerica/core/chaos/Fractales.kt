package es.rafael.calcnumerica.core.chaos

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Primitiva
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Rejilla
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Una imagen fractal: la [escena] (rejilla de colores), la fracción de puntos que no escapan y el número de iteraciones de cada píxel. */
class ImagenFractal internal constructor(val escena: PlotScene, val fraccionDentro: Double, val iteraciones: IntArray, val columnas: Int, val filas: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("fracción dentro", Valor.Escalar(fraccionDentro)))
}

/** Las cuencas de Newton: las [raices] encontradas (re, im), la fracción de la ventana que va a cada una y la imagen. */
class CuencasNewton internal constructor(val escena: PlotScene, val raices: List<DoubleArray>, val fracciones: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("raíces", Valor.Tabla(listOf("re", "im", "fracción"), raices.indices.map { doubleArrayOf(raices[it][0], raices[it][1], fracciones[it]) })),
    )
}

/**
 * **Fractales por tiempo de escape** (fase 25G, PM10; Peitgen y Richter, *The Beauty of Fractals*, 1986; Devaney, *An Introduction to Chaotic
 * Dynamical Systems*, cap. 3): Mandelbrot (z ← z² + c desde 0) y Julia (z ← z² + c desde el píxel) hasta |z| > 2, con colores por el número de
 * iteraciones suavizado; **cuencas de Newton** de un polinomio real (z ← z − p(z)/p′(z), Horner complejo), una por raíz.
 */
object Fractales {
    const val MAX_DEFECTO = 500
    private const val MAX_PIXELES = 400 * 400

    /** Iteraciones hasta que |z| > 2 para z ← z² + c desde 0 ([max] si no escapa). */
    fun escapeMandelbrot(cx: Double, cy: Double, max: Int): Int = escape(0.0, 0.0, cx, cy, max)

    private fun escape(x0: Double, y0: Double, cx: Double, cy: Double, max: Int): Int {
        var x = x0; var y = y0
        for (k in 1..max) {
            val nx = x * x - y * y + cx
            y = 2 * x * y + cy
            x = nx
            if (x * x + y * y > 4) return k
        }
        return max
    }

    private fun validarVentana(x0: Double, x1: Double, y0: Double, y1: Double, col: Int, fil: Int): ErrorNumerico.ParametroInvalido? = when {
        listOf(x0, x1, y0, y1).any { !it.isFinite() } || x1 <= x0 || y1 <= y0 -> ErrorNumerico.ParametroInvalido("ventana", "x mín < x máx e y mín < y máx")
        col < 2 || fil < 2 || col.toLong() * fil > MAX_PIXELES -> ErrorNumerico.ParametroInvalido("resolución", "entre 2 y 400 por lado")
        else -> null
    }

    /** Un color por número de iteraciones (paleta cíclica suave); negro si no escapa. */
    private fun color(k: Int, max: Int): Int {
        if (k >= max) return 0xFF000000.toInt()
        val t = sqrt(k.toDouble() / max)
        val r = (9 * (1 - t) * t * t * t * 255).roundToInt().coerceIn(0, 255)
        val g = (15 * (1 - t) * (1 - t) * t * t * 255).roundToInt().coerceIn(0, 255)
        val b = (8.5 * (1 - t) * (1 - t) * (1 - t) * t * 255).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun imagen(x0: Double, x1: Double, y0: Double, y1: Double, col: Int, fil: Int, max: Int, metodo: MetodoId, ctx: ContextoCalculo, pixel: (Double, Double) -> Int): Resultado<ImagenFractal> {
        validarVentana(x0, x1, y0, y1, col, fil)?.let { return Resultado.fallo(it) }
        if (max !in 1..100_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("iteraciones", "entre 1 y 100000"))
        val its = IntArray(col * fil)
        val colores = IntArray(col * fil)
        var dentro = 0
        for (j in 0 until fil) {
            ctx.punto()
            val y = y0 + (y1 - y0) * (j + 0.5) / fil
            for (i in 0 until col) {
                val k = pixel(x0 + (x1 - x0) * (i + 0.5) / col, y)
                its[j * col + i] = k
                colores[j * col + i] = color(k, max)
                if (k >= max) dentro++
            }
            ctx.contarEvaluaciones(col)
        }
        val escena = PlotScene(listOf(Rejilla(x0, x1, y0, y1, fil, col, colores)), EjeSpec("Re", min = x0, max = x1), EjeSpec("Im", min = y0, max = y1))
        return Resultado.exito(ImagenFractal(escena, dentro.toDouble() / (col * fil), its, col, fil), CriterioParada.PasosFijos(max.toLong()), metodo)
    }

    fun mandelbrot(x0: Double, x1: Double, y0: Double, y1: Double, col: Int, fil: Int, max: Int = MAX_DEFECTO, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)) =
        imagen(x0, x1, y0, y1, col, fil, max, MetodoId.FRACTAL_MANDELBROT, ctx) { x, y -> escape(0.0, 0.0, x, y, max) }

    fun julia(cx: Double, cy: Double, x0: Double, x1: Double, y0: Double, y1: Double, col: Int, fil: Int, max: Int = MAX_DEFECTO, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ImagenFractal> {
        if (!cx.isFinite() || !cy.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("c", "debe ser finito"))
        return imagen(x0, x1, y0, y1, col, fil, max, MetodoId.FRACTAL_JULIA, ctx) { x, y -> escape(x, y, cx, cy, max) }
    }

    /** p(z) y p′(z) por Horner con coeficientes reales [c] de menor a mayor grado. */
    private fun horner(c: List<Double>, x: Double, y: Double): DoubleArray {
        var pr = 0.0; var pi = 0.0; var dr = 0.0; var di = 0.0
        for (k in c.indices.reversed()) {
            val ndr = dr * x - di * y + pr; val ndi = dr * y + di * x + pi
            dr = ndr; di = ndi
            val npr = pr * x - pi * y + c[k]; val npi = pr * y + pi * x
            pr = npr; pi = npi
        }
        return doubleArrayOf(pr, pi, dr, di)
    }

    /** Newton desde (x, y): el punto final y las iteraciones, o null si no converge en 100. */
    private fun newtonDesde(c: List<Double>, x0: Double, y0: Double): Pair<DoubleArray, Int>? {
        var x = x0; var y = y0
        for (k in 1..100) {
            val h = horner(c, x, y)
            val d = h[2] * h[2] + h[3] * h[3]
            if (d == 0.0 || !d.isFinite()) return null
            val sx = (h[0] * h[2] + h[1] * h[3]) / d; val sy = (h[1] * h[2] - h[0] * h[3]) / d
            x -= sx; y -= sy
            if (!x.isFinite() || !y.isFinite()) return null
            if (hypot(sx, sy) <= 1e-14 * max(1.0, hypot(x, y))) return doubleArrayOf(x, y) to k
        }
        return null
    }

    /** El índice de la raíz de [raices] a la que lleva Newton desde (x, y), o −1. */
    fun cuenca(c: List<Double>, x: Double, y: Double, raices: List<DoubleArray>): Int {
        val (z, _) = newtonDesde(c, x, y) ?: return -1
        val k = raices.indices.minByOrNull { hypot(raices[it][0] - z[0], raices[it][1] - z[1]) } ?: return -1
        return if (hypot(raices[k][0] - z[0], raices[k][1] - z[1]) <= 1e-6 * max(1.0, hypot(z[0], z[1]))) k else -1
    }

    /** Las cuencas de atracción de Newton del polinomio de coeficientes [c] (de menor a mayor grado) en la ventana. */
    fun newton(c: List<Double>, x0: Double, x1: Double, y0: Double, y1: Double, col: Int, fil: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<CuencasNewton> {
        if (c.size < 2 || c.last() == 0.0 || c.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("polinomio", "grado ≥ 1 con el coeficiente principal no nulo"))
        if (c.size > 21) return Resultado.fallo(ErrorNumerico.ParametroInvalido("polinomio", "grado ≤ 20"))
        validarVentana(x0, x1, y0, y1, col, fil)?.let { return Resultado.fallo(it) }
        val raices = ArrayList<DoubleArray>()
        val destino = IntArray(col * fil) { -1 }
        val pasos = IntArray(col * fil)
        for (j in 0 until fil) {
            ctx.punto()
            val y = y0 + (y1 - y0) * (j + 0.5) / fil
            for (i in 0 until col) {
                val r = newtonDesde(c, x0 + (x1 - x0) * (i + 0.5) / col, y) ?: continue
                val z = r.first
                var k = raices.indexOfFirst { hypot(it[0] - z[0], it[1] - z[1]) <= 1e-6 * max(1.0, hypot(z[0], z[1])) }
                if (k < 0) { raices.add(z); k = raices.size - 1 }
                destino[j * col + i] = k
                pasos[j * col + i] = r.second
            }
        }
        // las raíces ordenadas por argumento (y el índice de cada píxel con ellas)
        // por argumento en [0, 2π); una parte imaginaria de ruido (±1e-17) no debe mandar una raíz real positiva al final
        val orden = raices.indices.sortedBy { val ang = atan2(raices[it][1], raices[it][0]); if (ang < -1e-9) ang + 2 * PI else maxOf(ang, 0.0) }
        val nuevo = IntArray(raices.size).also { for ((n, v) in orden.withIndex()) it[v] = n }
        val ordenadas = orden.map { raices[it] }
        for (p in destino.indices) if (destino[p] >= 0) destino[p] = nuevo[destino[p]]
        val fr = DoubleArray(ordenadas.size) { k -> destino.count { it == k }.toDouble() / destino.size }
        val colores = IntArray(col * fil) { p ->
            val k = destino[p]
            if (k < 0) 0xFF000000.toInt() else {
                val base = Graficos2D.color(k)
                val s = (1.0 - 0.6 * ln(1.0 + pasos[p]) / ln(101.0)).coerceIn(0.35, 1.0)
                val r = (((base shr 16) and 0xFF) * s).roundToInt(); val g = (((base shr 8) and 0xFF) * s).roundToInt(); val b = ((base and 0xFF) * s).roundToInt()
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val prim = ArrayList<Primitiva>()
        prim.add(Rejilla(x0, x1, y0, y1, fil, col, colores))
        prim.add(Puntos(DoubleArray(ordenadas.size) { ordenadas[it][0] }, DoubleArray(ordenadas.size) { ordenadas[it][1] }, 0xFFFFFFFF.toInt(), 5f))
        return Resultado.exito(
            CuencasNewton(PlotScene(prim, EjeSpec("Re", min = x0, max = x1), EjeSpec("Im", min = y0, max = y1)), ordenadas, fr),
            CriterioParada.PasosFijos(100L), MetodoId.FRACTAL_NEWTON,
        )
    }
}
