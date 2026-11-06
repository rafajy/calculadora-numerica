package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.roots.FuncionContada

/**
 * Una regla de cuadratura COMPUESTA con n subintervalos iguales de [a, b]: n = 1 es la regla simple. Cada regla dice su [orden] (el error
 * del compuesto es O(hᵖ)) y de qué [multiplo] ha de ser n (Simpson 1/3: par; Simpson 3/8: múltiplo de 3).
 */
internal interface ReglaCompuesta {
    val id: MetodoId
    val orden: Int
    val multiplo: Int

    /** El motivo (en español) por el que [n] no vale, o `null`. */
    fun problema(n: Int): String? = if (n % multiplo != 0) "n debe ser múltiplo de $multiplo" else null

    fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion

    companion object {
        fun de(id: MetodoId): ReglaCompuesta = when (id) {
            MetodoId.INTEG_RECT_IZQUIERDO -> RectanguloIzquierdo
            MetodoId.INTEG_RECT_DERECHO -> RectanguloDerecho
            MetodoId.INTEG_PUNTO_MEDIO -> PuntoMedio
            MetodoId.INTEG_TRAPECIO -> Trapecio
            MetodoId.INTEG_SIMPSON_13 -> Simpson13
            MetodoId.INTEG_SIMPSON_38 -> Simpson38
            MetodoId.INTEG_GAUSS_LEGENDRE5 -> GaussLegendre5
            else -> throw IllegalArgumentException("$id no es una regla compuesta")
        }
    }
}

/** El nodo x_i = a + (b − a)·i/n: NO se acumula h (el error crecería con n) y los extremos son exactos. */
internal fun nodo(a: Double, b: Double, i: Int, n: Int): Double = if (i == n) b else a + (b - a) * i / n

private fun punto(ctx: ContextoCalculo, i: Int) {
    if (i % CADA == 0) ctx.punto()
}

/** Rectángulo izquierdo (SPEC §6): `h·Σ f(xᵢ)`, i = 0..n−1. Orden 1. */
internal object RectanguloIzquierdo : ReglaCompuesta {
    override val id = MetodoId.INTEG_RECT_IZQUIERDO
    override val orden = 1
    override val multiplo = 1
    override fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion {
        val s = Sumas()
        for (i in 0 until n) { punto(ctx, i); s.sumar(1.0, f.en(nodo(a, b, i, n))) }
        return s.estimacion((b - a) / n)
    }
}

/** Rectángulo derecho: `h·Σ f(xᵢ)`, i = 1..n. Orden 1. */
internal object RectanguloDerecho : ReglaCompuesta {
    override val id = MetodoId.INTEG_RECT_DERECHO
    override val orden = 1
    override val multiplo = 1
    override fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion {
        val s = Sumas()
        for (i in 1..n) { punto(ctx, i); s.sumar(1.0, f.en(nodo(a, b, i, n))) }
        return s.estimacion((b - a) / n)
    }
}

/** Punto medio: `h·Σ f(a + (i + ½)h)`. Orden 2; no evalúa en los extremos (sirve con singularidades integrables en ellos). */
internal object PuntoMedio : ReglaCompuesta {
    override val id = MetodoId.INTEG_PUNTO_MEDIO
    override val orden = 2
    override val multiplo = 1
    override fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion {
        val s = Sumas()
        for (i in 0 until n) { punto(ctx, i); s.sumar(1.0, f.en(a + (b - a) * (i + 0.5) / n)) }
        return s.estimacion((b - a) / n)
    }
}

/** Trapecio: `h·(f(a)/2 + Σ f(xᵢ) + f(b)/2)`. Orden 2. */
internal object Trapecio : ReglaCompuesta {
    override val id = MetodoId.INTEG_TRAPECIO
    override val orden = 2
    override val multiplo = 1
    override fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion {
        val s = Sumas()
        for (i in 0..n) { punto(ctx, i); s.sumar(if (i == 0 || i == n) 0.5 else 1.0, f.en(nodo(a, b, i, n))) }
        return s.estimacion((b - a) / n)
    }
}

/** Simpson 1/3 compuesto: `(h/3)·(f₀ + 4·Σ impares + 2·Σ pares interiores + fₙ)`, n par (n = 2: la regla simple). Orden 4. */
internal object Simpson13 : ReglaCompuesta {
    override val id = MetodoId.INTEG_SIMPSON_13
    override val orden = 4
    override val multiplo = 2
    override fun problema(n: Int): String? = if (n % 2 != 0) "n debe ser par (la regla de Simpson 1/3 toma los puntos de dos en dos subintervalos)" else null
    override fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion {
        val s = Sumas()
        for (i in 0..n) {
            punto(ctx, i)
            s.sumar(if (i == 0 || i == n) 1.0 else if (i % 2 == 1) 4.0 else 2.0, f.en(nodo(a, b, i, n)))
        }
        return s.estimacion((b - a) / (3.0 * n))
    }
}

/** Simpson 3/8 compuesto: `(3h/8)·(f₀ + 3·Σ(i no múltiplo de 3) + 2·Σ(múltiplos de 3 interiores) + fₙ)`, n múltiplo de 3. Orden 4. */
internal object Simpson38 : ReglaCompuesta {
    override val id = MetodoId.INTEG_SIMPSON_38
    override val orden = 4
    override val multiplo = 3
    override fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion {
        val s = Sumas()
        for (i in 0..n) {
            punto(ctx, i)
            s.sumar(if (i == 0 || i == n) 1.0 else if (i % 3 == 0) 2.0 else 3.0, f.en(nodo(a, b, i, n)))
        }
        return s.estimacion(3.0 * (b - a) / (8.0 * n))
    }
}

/**
 * Gauss-Legendre de 5 puntos compuesto (SPEC §6): en cada subintervalo la regla de 5 nodos (raíces de P₅), exacta hasta el grado 9; el
 * compuesto tiene orden 10. Nodos y pesos de las tablas clásicas (Abramowitz y Stegun, tabla 25.4), a precisión `double`.
 */
internal object GaussLegendre5 : ReglaCompuesta {
    override val id = MetodoId.INTEG_GAUSS_LEGENDRE5
    override val orden = 10
    override val multiplo = 1

    private val X = doubleArrayOf(0.9061798459386640, 0.5384693101056831, 0.0)
    private val W = doubleArrayOf(0.2369268850561891, 0.4786286704993665, 0.5688888888888889)

    override fun integrar(f: FuncionContada, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Estimacion {
        val s = Sumas()
        val h = (b - a) / n
        for (j in 0 until n) {
            punto(ctx, j)
            val medio = a + h * (j + 0.5)
            val m = 0.5 * h
            s.sumar(W[2], f.en(medio))
            for (k in 0..1) {
                s.sumar(W[k], f.en(medio - m * X[k]))
                s.sumar(W[k], f.en(medio + m * X[k]))
            }
        }
        return s.estimacion(0.5 * h)
    }
}
