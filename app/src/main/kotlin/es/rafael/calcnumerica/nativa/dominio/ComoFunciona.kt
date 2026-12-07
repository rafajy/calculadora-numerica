package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.plataforma.Volatil
import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.sincronizado
import android.content.res.Resources
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.MetodoId.*
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.LineaHorizontal
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Primitiva
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Relleno
import es.rafael.calcnumerica.nativa.ui.raices.ExplicarRaices
import es.rafael.calcnumerica.nativa.ui.raices.FamiliaRaiz
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fase 30F (usabilidad, decisión 9b): el dibujo de «Cómo funciona», uno por familia de métodos que trabajan igual. Solo donde el dibujo es fiel
 * a lo que hace el método; los demás explican con la idea y la fórmula de su ficha (mejor nada que un dibujo que engañe).
 */
enum class DibujoMetodo {
    RAIZ_TANGENTE, RAIZ_SECANTE, RAIZ_ENCIERRO, RAIZ_PUNTO_FIJO, RAIZ_AUTOMATICO,
    DERIVADA, RECTANGULOS, TRAPECIOS, ADAPTATIVO, MONTE_CARLO,
    SISTEMA_DIRECTO, SISTEMA_ITERATIVO, NO_LINEAL, MINIMO_DESCENSO, MINIMO_ENCIERRO,
    INTERPOLACION, AJUSTE, APROXIMACION, EDO_PASOS, DISPARO, SERIE, TELARANA, CALOR,
}

/**
 * Fase 30F: los dibujos de «Cómo funciona» (ver [DibujoMetodo]). Son escenas fijas sobre problemas de juguete, calculadas aquí mismo con la
 * idea del método (el corte de la tangente, el zigzag de Gauss-Seidel, el polígono de Euler…), para que lo que se ve sea lo que el método hace.
 */
object ComoFunciona {
    private val AZUL = GraficosRaiz.COLOR_CURVA
    private val NARANJA = GraficosRaiz.COLOR_MARCA
    private val VERDE = GraficosRaiz.COLOR_RAIZ
    private val GRIS = GraficosRaiz.COLOR_EJE
    private val ROJO = GraficosRaiz.COLOR_PUNTOS
    private const val NARANJA_SUAVE = 0x55E65100

    private val RAIZ = mapOf(
        FamiliaRaiz.TANGENTE to DibujoMetodo.RAIZ_TANGENTE, FamiliaRaiz.SECANTE to DibujoMetodo.RAIZ_SECANTE,
        FamiliaRaiz.ENCIERRO to DibujoMetodo.RAIZ_ENCIERRO, FamiliaRaiz.PUNTO_FIJO to DibujoMetodo.RAIZ_PUNTO_FIJO,
        FamiliaRaiz.AUTOMATICO to DibujoMetodo.RAIZ_AUTOMATICO,
    )

    private val FAMILIAS: Map<MetodoId, DibujoMetodo> = buildMap {
        fun pon(d: DibujoMetodo, vararg ms: MetodoId) = ms.forEach { put(it, d) }
        for (m in listOf(BISECCION, ILLINOIS, SECANTE, NEWTON, NEWTON_NUMERICO, PUNTO_FIJO, BRENT, TOMS748, HALLEY, NEWTON_MODIFICADO, RAICES_AUTOMATICO, TODAS_LAS_RAICES)) {
            put(m, RAIZ.getValue(FamiliaRaiz.de(m)))
        }
        pon(DibujoMetodo.RAIZ_TANGENTE, REGIONES_ATRACCION) // Newton desde cada punto inicial
        pon(DibujoMetodo.RAIZ_ENCIERRO, EXPLORADOR_RAICES) // malla, cambios de signo y refinado
        pon(DibujoMetodo.DERIVADA, DERIV_DIFERENCIAS, DERIV_RICHARDSON, DERIV_BARRIDO_H, DERIV_ESQUINAS, DERIV_DATOS)
        pon(DibujoMetodo.RECTANGULOS, INTEG_RECT_IZQUIERDO, INTEG_RECT_DERECHO, INTEG_PUNTO_MEDIO)
        pon(DibujoMetodo.TRAPECIOS, INTEG_TRAPECIO, INTEG_SIMPSON_13, INTEG_SIMPSON_38, INTEG_ROMBERG)
        pon(DibujoMetodo.ADAPTATIVO, INTEG_SIMPSON_ADAPTATIVO, INTEG_GK_ADAPTATIVO, INTEG_GK_GLOBAL)
        pon(DibujoMetodo.MONTE_CARLO, INTEG_MONTE_CARLO, MULTI_MONTE_CARLO)
        pon(DibujoMetodo.SISTEMA_DIRECTO, SISTEMAS_LU, SISTEMAS_QR, MATRICES_THOMAS, SISTEMAS_LEONTIEF)
        pon(
            DibujoMetodo.SISTEMA_ITERATIVO, SISTEMAS_JACOBI, SISTEMAS_GAUSS_SEIDEL, SISTEMAS_SOR, SISTEMAS_SOR_BARRIDO, SISTEMAS_GRADIENTE_CONJUGADO,
            SPARSE_PCG, SPARSE_MINRES, SPARSE_GMRES, SPARSE_BICGSTAB, SPARSE_COMPARAR, SPARSE_COMPARAR_PREC,
        )
        pon(DibujoMetodo.NO_LINEAL, NOLINEAL_NEWTON, NOLINEAL_BROYDEN, NOLINEAL_LM, NOLINEAL_DOGLEG, NOLINEAL_COMPARAR, EXPLORADOR_INTERSECCIONES)
        pon(DibujoMetodo.MINIMO_DESCENSO, OPT_GRADIENTE, OPT_NEWTON, OPT_BFGS, OPT_COORDENADAS, OPT_LBFGSB, OPT_REGION_CONFIANZA, OPT_COMPARAR)
        pon(DibujoMetodo.MINIMO_ENCIERRO, OPT_SECCION_AUREA, OPT_BRENT_1D)
        pon(DibujoMetodo.INTERPOLACION, INTERP_NEWTON, INTERP_LAGRANGE, INTERP_HERMITE, INTERP_SPLINE)
        pon(
            DibujoMetodo.AJUSTE, AJUSTE_POLINOMICO, AJUSTE_ROBUSTO, AJUSTE_NO_LINEAL, AJUSTE_BASES, SUAVIZADO_MEDIA_MOVIL, SUAVIZADO_SAVITZKY_GOLAY,
            SUAVIZADO_SPLINE, BIO_CRECIMIENTO_AJUSTE, BIO_FARMACO_AJUSTE, REAC_AJUSTE_K,
        )
        pon(DibujoMetodo.APROXIMACION, APROX_TAYLOR, APROX_CHEBYSHEV, APROX_PADE)
        pon(
            DibujoMetodo.EDO_PASOS, EDO_EULER, EDO_RALSTON, EDO_HEUN, EDO_PUNTO_MEDIO, EDO_RK4, EDO_RK45, EDO_AB2, EDO_AB4, EDO_AB2_AM2, EDO_AB4_AM4,
            EDO_EULER_IMPLICITO, EDO_TRAPECIO_IMPLICITO, EDO_BDF2, EDO_VERLET, EDO_YOSHIDA4, EDO_PUNTO_MEDIO_IMPLICITO, EDO_TRAPECIO_ADAPTATIVO,
            EDO_BDF2_ADAPTATIVO, EDO_REFINAMIENTO, EDO_COMPARATIVA, REAC_CINETICA, DDE_PASOS,
        )
        pon(DibujoMetodo.DISPARO, BVP_DISPARO)
        pon(DibujoMetodo.SERIE, SERIES_SUMA_FINITA, SERIES_LEVIN, SERIES_WYNN, SERIES_AITKEN, SERIES_RICHARDSON, SUMA_COMPENSADA)
        pon(DibujoMetodo.TELARANA, ITERACION_ORBITA)
        pon(DibujoMetodo.CALOR, EDP_CALOR_EXPLICITO, EDP_CALOR_IMPLICITO, EDP_CALOR_CRANK_NICOLSON, FIS_CALOR_CONDUCCION)
    }

    /** El dibujo de [m], o `null` si no tiene uno fiel. */
    fun dibujo(m: MetodoId): DibujoMetodo? = FAMILIAS[m]

    /** La solución del sistema de juguete (x + 2y = 4, 3x − y = 2): donde se cortan las dos rectas. */
    val SOLUCION_SISTEMA: Pair<Double, Double> = 8.0 / 7.0 to 10.0 / 7.0

    private fun malla(a: Double, b: Double, n: Int = 160) = DoubleArray(n) { a + (b - a) * it / (n - 1) }
    private fun curva(a: Double, b: Double, color: Int = AZUL, grosor: Float = 2f, f: (Double) -> Double): Polilinea {
        val xs = malla(a, b)
        return Polilinea(xs, DoubleArray(xs.size) { f(xs[it]) }, color, grosor)
    }
    private fun escena(prims: List<Primitiva>, x: String, y: String) = PlotScene(prims, EjeSpec(x), EjeSpec(y))

    /** La escena de [d]. */
    fun escena(d: DibujoMetodo): PlotScene = when (d) {
        DibujoMetodo.RAIZ_TANGENTE -> ExplicarRaices.ilustracion(FamiliaRaiz.TANGENTE)
        DibujoMetodo.RAIZ_SECANTE -> ExplicarRaices.ilustracion(FamiliaRaiz.SECANTE)
        DibujoMetodo.RAIZ_ENCIERRO -> ExplicarRaices.ilustracion(FamiliaRaiz.ENCIERRO)
        DibujoMetodo.RAIZ_PUNTO_FIJO -> ExplicarRaices.ilustracion(FamiliaRaiz.PUNTO_FIJO)
        DibujoMetodo.RAIZ_AUTOMATICO -> ExplicarRaices.ilustracion(FamiliaRaiz.AUTOMATICO)
        DibujoMetodo.DERIVADA -> derivada()
        DibujoMetodo.RECTANGULOS -> area(malla(0.0, 3.0, 7), rectangulos = true)
        DibujoMetodo.TRAPECIOS -> area(malla(0.0, 3.0, 7), rectangulos = false)
        DibujoMetodo.ADAPTATIVO -> adaptativo()
        DibujoMetodo.MONTE_CARLO -> monteCarlo()
        DibujoMetodo.SISTEMA_DIRECTO -> sistema(iterativo = false)
        DibujoMetodo.SISTEMA_ITERATIVO -> sistema(iterativo = true)
        DibujoMetodo.NO_LINEAL -> noLineal()
        DibujoMetodo.MINIMO_DESCENSO -> descenso()
        DibujoMetodo.MINIMO_ENCIERRO -> encierroMinimo()
        DibujoMetodo.INTERPOLACION -> interpolacion()
        DibujoMetodo.AJUSTE -> ajuste()
        DibujoMetodo.APROXIMACION -> aproximacion()
        DibujoMetodo.EDO_PASOS -> euler()
        DibujoMetodo.DISPARO -> disparo()
        DibujoMetodo.SERIE -> serie()
        DibujoMetodo.TELARANA -> telarana()
        DibujoMetodo.CALOR -> calor()
    }

    /** Diferencias finitas: las secantes por x₀ y x₀ + h se acercan a la tangente (verde) al encoger h. */
    private fun derivada(): PlotScene {
        val f = { x: Double -> 0.5 * x * x + 0.3 }
        val x0 = 0.8
        val prims = mutableListOf<Primitiva>(curva(0.0, 2.2, f = f))
        for ((h, g) in listOf(1.1 to 1f, 0.6 to 1.5f, 0.25 to 2f)) {
            val m = (f(x0 + h) - f(x0)) / h
            prims.add(Polilinea(doubleArrayOf(0.0, 2.2), doubleArrayOf(f(x0) - m * x0, f(x0) + m * (2.2 - x0)), NARANJA, g, discontinua = true))
            prims.add(Puntos(doubleArrayOf(x0 + h), doubleArrayOf(f(x0 + h)), NARANJA, 3.5f))
        }
        prims.add(Polilinea(doubleArrayOf(0.0, 2.2), doubleArrayOf(f(x0) - x0 * x0, f(x0) + x0 * (2.2 - x0)), VERDE, 2.5f))
        prims.add(Puntos(doubleArrayOf(x0), doubleArrayOf(f(x0)), VERDE, 4.5f))
        return escena(prims, "x", "f(x)")
    }

    private val conBulto = { x: Double -> 1.0 + 0.5 * sin(2 * x) + 0.3 * x }

    /** Rectángulos (altura del extremo izquierdo) o trapecios entre los [nodos]: su área suma la integral aproximada. */
    private fun area(nodos: DoubleArray, rectangulos: Boolean, f: (Double) -> Double = conBulto): PlotScene {
        val prims = mutableListOf<Primitiva>()
        for (i in 0 until nodos.size - 1) {
            val (a, b) = nodos[i] to nodos[i + 1]
            val (ya, yb) = if (rectangulos) f(a) to f(a) else f(a) to f(b)
            prims.add(Relleno(doubleArrayOf(a, a, b, b), doubleArrayOf(0.0, ya, yb, 0.0), NARANJA_SUAVE))
            prims.add(Polilinea(doubleArrayOf(a, a, b, b), doubleArrayOf(0.0, ya, yb, 0.0), NARANJA, 1.2f))
        }
        prims.add(curva(nodos.first(), nodos.last(), f = f))
        prims.add(LineaHorizontal(0.0, GRIS, 1f, false))
        return escena(prims, "x", "f(x)")
    }

    /** Adaptativo: los trozos se afinan solo donde la curva cambia deprisa (el pico). */
    private fun adaptativo(): PlotScene =
        area(doubleArrayOf(0.0, 0.75, 0.875, 1.0, 1.0625, 1.125, 1.25, 1.5, 2.0, 3.0), rectangulos = false) { x -> 0.2 + 1.0 / (1 + 25 * (x - 1) * (x - 1)) }

    /** Monte Carlo: puntos al azar en el rectángulo; la proporción que cae bajo la curva (verdes) da el área. */
    private fun monteCarlo(): PlotScene {
        var s = 12345L
        fun azar(): Double { s = (s * 6364136223846793005L + 1442695040888963407L); return ((s ushr 11).toDouble() / (1L shl 53).toDouble()) }
        val dentro = ArrayList<Pair<Double, Double>>()
        val fuera = ArrayList<Pair<Double, Double>>()
        repeat(90) {
            val x = 3 * azar()
            val y = 2.2 * azar()
            if (y <= conBulto(x)) dentro.add(x to y) else fuera.add(x to y)
        }
        return escena(
            listOf(
                Polilinea(doubleArrayOf(0.0, 0.0, 3.0, 3.0, 0.0), doubleArrayOf(0.0, 2.2, 2.2, 0.0, 0.0), GRIS, 1f),
                Puntos(dentro.map { it.first }.toDoubleArray(), dentro.map { it.second }.toDoubleArray(), VERDE, 2.5f),
                Puntos(fuera.map { it.first }.toDoubleArray(), fuera.map { it.second }.toDoubleArray(), GRIS, 2.5f),
                curva(0.0, 3.0, f = conBulto),
            ),
            "x", "f(x)",
        )
    }

    /** Un sistema 2 × 2 (x + 2y = 4, 3x − y = 2): las dos rectas y su corte; los iterativos, con el zigzag de Gauss-Seidel desde (0, 0). */
    private fun sistema(iterativo: Boolean): PlotScene {
        val prims = mutableListOf<Primitiva>(
            curva(0.0, 2.4, AZUL) { x -> (4 - x) / 2 },
            curva(0.6, 1.4, ROJO) { x -> 3 * x - 2 },
        )
        if (iterativo) {
            val xs = arrayListOf(0.0)
            val ys = arrayListOf(0.0)
            var x = 0.0
            var y = 0.0
            repeat(5) {
                x = (2 + y) / 3 // de la 2.ª ecuación
                xs.add(x); ys.add(y)
                y = (4 - x) / 2 // de la 1.ª, con la x nueva
                xs.add(x); ys.add(y)
            }
            prims.add(Polilinea(xs.toDoubleArray(), ys.toDoubleArray(), NARANJA, 2f))
        }
        prims.add(Puntos(doubleArrayOf(SOLUCION_SISTEMA.first), doubleArrayOf(SOLUCION_SISTEMA.second), VERDE, 5f))
        return escena(prims, "x", "y")
    }

    /** Dos ecuaciones no lineales (x² + y² = 4 e y = eˣ − 1): las curvas y los pasos de Newton hacia su corte. */
    private fun noLineal(): PlotScene {
        val t = malla(0.0, PI / 2)
        var x = 1.8
        var y = 1.6
        val xs = arrayListOf(x)
        val ys = arrayListOf(y)
        repeat(4) {
            val f1 = x * x + y * y - 4
            val f2 = exp(x) - 1 - y
            // jacobiano [[2x, 2y], [eˣ, −1]]
            val det = 2 * x * -1.0 - 2 * y * exp(x)
            val dx = (-f1 * -1.0 - 2 * y * -f2) / det
            val dy = (2 * x * -f2 - exp(x) * -f1) / det
            x += dx
            y += dy
            xs.add(x); ys.add(y)
        }
        return escena(
            listOf(
                Polilinea(DoubleArray(t.size) { 2 * cos(t[it]) }, DoubleArray(t.size) { 2 * sin(t[it]) }, AZUL, 2f),
                curva(0.0, ln(3.0), ROJO) { exp(it) - 1 },
                Polilinea(xs.toDoubleArray(), ys.toDoubleArray(), NARANJA, 2f),
                Puntos(xs.toDoubleArray(), ys.toDoubleArray(), NARANJA, 3.5f),
                Puntos(doubleArrayOf(xs.last()), doubleArrayOf(ys.last()), VERDE, 5f),
            ),
            "x", "y",
        )
    }

    private val valle = { x: Double -> 0.8 * (x - 1.6) * (x - 1.6) + 0.3 }

    /** Descenso: cada paso baja por la pendiente (x ← x − α·f′(x)) hasta el fondo del valle. */
    private fun descenso(): PlotScene {
        val xs = DoubleArray(6)
        xs[0] = 0.1
        for (k in 1 until xs.size) xs[k] = xs[k - 1] - 0.35 * 1.6 * (xs[k - 1] - 1.6)
        val ys = DoubleArray(xs.size) { valle(xs[it]) }
        return escena(
            listOf(
                Puntos(xs, ys, NARANJA, 4f),
                curva(0.0, 3.0, f = valle),
                Polilinea(xs, ys, NARANJA, 1.5f, discontinua = true),
                Puntos(doubleArrayOf(1.6), doubleArrayOf(valle(1.6)), VERDE, 5f),
            ),
            "x", "f(x)",
        )
    }

    /** Sección áurea: el mínimo queda encerrado en [a, b]; se comparan dos puntos interiores y se descarta el trozo con el valor más alto. */
    private fun encierroMinimo(): PlotScene {
        val (a, b) = 0.0 to 3.0
        val r = (sqrt(5.0) - 1) / 2
        val c = b - r * (b - a)
        val d = a + r * (b - a)
        return escena(
            listOf(
                Relleno(doubleArrayOf(c, c, b, b), doubleArrayOf(0.0, 2.6, 2.6, 0.0), 0x229E9E9E),
                curva(a, b, f = valle),
                LineaVertical(a, NARANJA, 2f, false), LineaVertical(b, NARANJA, 2f, false),
                LineaVertical(c, NARANJA, 1f, true), LineaVertical(d, NARANJA, 1f, true),
                Puntos(doubleArrayOf(c, d), doubleArrayOf(valle(c), valle(d)), NARANJA, 4f),
                Puntos(doubleArrayOf(1.6), doubleArrayOf(valle(1.6)), VERDE, 5f),
            ),
            "x", "f(x)",
        )
    }

    /** Interpolación: el polinomio (Lagrange) pasa exactamente por los cuatro datos. */
    private fun interpolacion(): PlotScene {
        val px = doubleArrayOf(0.0, 1.0, 2.0, 3.0)
        val py = doubleArrayOf(1.0, 2.2, 1.6, 2.8)
        fun p(x: Double) = px.indices.sumOf { i -> py[i] * px.indices.filter { it != i }.fold(1.0) { acc, j -> acc * (x - px[j]) / (px[i] - px[j]) } }
        return escena(listOf(curva(0.0, 3.0) { p(it) }, Puntos(px, py, ROJO, 4.5f)), "x", "y")
    }

    /** Ajuste: la recta de mínimos cuadrados pasa cerca de los datos con ruido, no por ellos. */
    private fun ajuste(): PlotScene {
        val ruido = doubleArrayOf(0.25, -0.2, 0.1, -0.3, 0.35, -0.05, -0.25, 0.2, 0.05, -0.15)
        val xs = DoubleArray(ruido.size) { 0.3 * it }
        val ys = DoubleArray(xs.size) { 0.5 + 0.6 * xs[it] + ruido[it] }
        val mx = xs.average()
        val my = ys.average()
        val m = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / xs.indices.sumOf { (xs[it] - mx) * (xs[it] - mx) }
        val prims = mutableListOf<Primitiva>(curva(0.0, 2.7) { my + m * (it - mx) })
        for (i in xs.indices) prims.add(Polilinea(doubleArrayOf(xs[i], xs[i]), doubleArrayOf(ys[i], my + m * (xs[i] - mx)), NARANJA, 1f, discontinua = true))
        prims.add(Puntos(xs, ys, ROJO, 4f))
        return escena(prims, "x", "y")
    }

    /** Aproximación: eˣ (azul) y su polinomio de Taylor de grado 2 en 0 (naranja), muy parecidos cerca de 0 y separándose lejos. */
    private fun aproximacion(): PlotScene = escena(
        listOf(
            curva(-1.5, 1.8) { exp(it) },
            curva(-1.5, 1.8, NARANJA, 2f) { 1 + it + it * it / 2 },
            Puntos(doubleArrayOf(0.0), doubleArrayOf(1.0), VERDE, 5f),
        ),
        "x", "y",
    )

    /** Euler para y′ = y, y(0) = 1 con h = 0,3: el polígono (naranja) sigue la pendiente de cada punto y se separa de eᵗ (azul). */
    private fun euler(): PlotScene {
        val h = 0.3
        val ts = DoubleArray(6) { h * it }
        val ys = DoubleArray(ts.size)
        ys[0] = 1.0
        for (k in 1 until ts.size) ys[k] = ys[k - 1] + h * ys[k - 1]
        return escena(listOf(curva(0.0, 1.5) { exp(it) }, Puntos(ts, ys, NARANJA, 3.5f), Polilinea(ts, ys, NARANJA, 2f)), "t", "y")
    }

    /** Disparo (y″ = −y, y(0) = 0, y(1,5) = 1): se prueban pendientes iniciales hasta que la trayectoria acierta en el otro extremo. */
    private fun disparo(): PlotScene {
        val s = 1 / sin(1.5)
        return escena(
            listOf(
                curva(0.0, 1.5, GRIS, 1.5f) { 0.5 * sin(it) },
                curva(0.0, 1.5, NARANJA, 1.5f) { 1.6 * sin(it) },
                curva(0.0, 1.5, VERDE, 2.5f) { s * sin(it) },
                Puntos(doubleArrayOf(0.0, 1.5), doubleArrayOf(0.0, 1.0), ROJO, 5f),
            ),
            "t", "y",
        )
    }

    /** Serie: las sumas parciales de 1 − ½ + ⅓ − … saltan arriba y abajo del límite ln 2 (verde) y se acercan a él. */
    private fun serie(): PlotScene {
        val ns = DoubleArray(12) { (it + 1).toDouble() }
        var suma = 0.0
        val sumas = DoubleArray(ns.size) { k -> suma += (if (k % 2 == 0) 1.0 else -1.0) / (k + 1); suma }
        return escena(listOf(LineaHorizontal(ln(2.0), VERDE, 2f, true), Polilinea(ns, sumas, NARANJA, 1.5f), Puntos(ns, sumas, NARANJA, 3.5f)), "n", "suma parcial")
    }

    /** Telaraña de xₙ₊₁ = 2,8·xₙ(1 − xₙ): la escalera entre la curva y la diagonal lleva al punto fijo. */
    private fun telarana(): PlotScene {
        val g = { x: Double -> 2.8 * x * (1 - x) }
        val ex = arrayListOf(0.1)
        val ey = arrayListOf(0.0)
        var x = 0.1
        repeat(8) {
            val y = g(x)
            ex.add(x); ey.add(y)
            ex.add(y); ey.add(y)
            x = y
        }
        return escena(
            listOf(curva(0.0, 1.0, f = g), Polilinea(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0), GRIS, 1.5f), Polilinea(ex.toDoubleArray(), ey.toDoubleArray(), NARANJA, 1.5f)),
            "xₙ", "xₙ₊₁",
        )
    }

    /** Calor: el perfil de temperatura u(x, t) = sin(πx)·e^(−π²t) se aplana con el tiempo (de azul a naranja claro). */
    private fun calor(): PlotScene {
        val tiempos = listOf(0.0 to AZUL, 0.04 to NARANJA, 0.1 to 0xFFF0A070.toInt(), 0.2 to 0xFFF5C9A8.toInt())
        return escena(tiempos.map { (t, c) -> curva(0.0, 1.0, c, 2f) { x -> sin(PI * x) * exp(-PI * PI * t) } }, "x", "u(x, t)")
    }
}

/** Fase 30F: las fichas leídas una vez por proceso (las usan «Cómo funciona» y «Paso a paso» de cualquier módulo). */
object FichasEnMemoria {
    @Volatil private var leidas: Map<MetodoId, Ficha>? = null

    /** Las fichas de la app (las lee de los recursos la primera vez; llamarla fuera del hilo principal). */
    fun de(res: Resources): Map<MetodoId, Ficha> = leidas ?: sincronizado(this) { leidas ?: Fichas.cargar(res).also { leidas = it } }
}
