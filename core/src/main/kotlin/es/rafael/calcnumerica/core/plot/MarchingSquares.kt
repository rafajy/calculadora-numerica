package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.abs

/** Valores de un campo z = F(x, y) en los (celdasX+1)·(celdasY+1) nodos de una malla regular; `valores[j·(celdasX+1) + i]` es el del nodo (i, j). */
class Malla(
    val celdasX: Int,
    val celdasY: Int,
    val xMin: Double,
    val yMin: Double,
    val dx: Double,
    val dy: Double,
    val valores: DoubleArray,
) {
    init {
        require(celdasX >= 1 && celdasY >= 1) { "la malla necesita al menos una celda por eje" }
        require(valores.size == (celdasX + 1) * (celdasY + 1)) { "faltan valores en la malla" }
    }

    fun valor(i: Int, j: Int): Double = valores[j * (celdasX + 1) + i]
    fun x(i: Int): Double = xMin + i * dx
    fun y(j: Int): Double = yMin + j * dy

    companion object {
        /** Evalúa [f] en los nodos de la [vista] con [celdasX] × [celdasY] celdas (NaN donde no está definida). */
        fun evaluar(f: (Double, Double) -> Double, vista: Vista, celdasX: Int, celdasY: Int, ctx: ContextoCalculo? = null): Malla {
            ctx?.reservarCeldas((celdasX + 1).toLong() * (celdasY + 1))
            val dx = (vista.xMax - vista.xMin) / celdasX
            val dy = (vista.yMax - vista.yMin) / celdasY
            val v = DoubleArray((celdasX + 1) * (celdasY + 1))
            for (j in 0..celdasY) {
                ctx?.punto()
                ctx?.contarEvaluaciones(celdasX + 1)
                val y = vista.yMin + j * dy
                for (i in 0..celdasX) {
                    val z = f(vista.xMin + i * dx, y)
                    v[j * (celdasX + 1) + i] = if (z.isFinite()) z else Double.NaN
                }
            }
            return Malla(celdasX, celdasY, vista.xMin, vista.yMin, dx, dy, v)
        }
    }
}

/**
 * Curvas de nivel F(x, y) = nivel de una [Malla] por «marching squares» (Lorensen y Cline, 1987, en 2D): cada celda con cambio de signo entre sus
 * esquinas aporta un segmento cuyos extremos se interpolan linealmente sobre las aristas; las celdas ambiguas (las 4 aristas con cambio) se
 * resuelven con el valor medio del centro. Los segmentos se enlazan en polilíneas por las aristas que comparten, de modo que una curva cerrada es
 * una sola línea.
 *
 * Precisión: la interpolación lineal sobre una arista de longitud h comete un error O(h²) en la posición del cero (la prueba lo mide: duplicar
 * las celdas divide el error por 4). Una celda con una esquina sin definir (NaN) se omite.
 *
 * **Polos.** Entre dos nodos de signos opuestos F puede cambiar de signo por un polo (`y − tan x`) y no por un cero. Si se pasa [verificar]
 * (la propia F), se evalúa F en el punto interpolado y se descarta la arista si ahí |F| no es bastante menor que en los nodos (como en un cero
 * verdadero): así no aparece la vertical falsa de los polos.
 */
object MarchingSquares {
    /** Polilíneas separadas por NaN. */
    class Trazado(val xs: DoubleArray, val ys: DoubleArray) {
        val vacio: Boolean get() = xs.isEmpty()
    }

    fun curvaNivel(m: Malla, nivel: Double, verificar: ((Double, Double) -> Double)? = null, ctx: ContextoCalculo? = null): Trazado =
        Constructor(m, nivel, verificar, ctx).construir()

    private class Constructor(val m: Malla, val nivel: Double, val verificar: ((Double, Double) -> Double)?, val ctx: ContextoCalculo?) {
        val nx = m.celdasX
        val ny = m.celdasY
        val horizontales = nx * (ny + 1)
        val total = horizontales + (nx + 1) * ny
        val vecinos = IntArray(2 * total) { -1 }
        val estado = ByteArray(total) // 0 sin mirar, 1 válida, 2 descartada
        val px = DoubleArray(total)
        val py = DoubleArray(total)

        fun g(i: Int, j: Int) = m.valor(i, j) - nivel
        fun h(i: Int, j: Int) = j * nx + i // arista entre (i,j) y (i+1,j)
        fun v(i: Int, j: Int) = horizontales + i * ny + j // arista entre (i,j) y (i,j+1)

        /** Calcula el punto de cruce de la arista [e] y comprueba que sea un cero y no un polo. */
        fun valida(e: Int): Boolean {
            if (estado[e].toInt() != 0) return estado[e].toInt() == 1
            val horizontal = e < horizontales
            val i: Int
            val j: Int
            if (horizontal) { i = e % nx; j = e / nx } else { val k = e - horizontales; i = k / ny; j = k % ny }
            val ga = g(i, j)
            val gb = if (horizontal) g(i + 1, j) else g(i, j + 1)
            val t = ga / (ga - gb)
            val x = if (horizontal) m.x(i) + t * m.dx else m.x(i)
            val y = if (horizontal) m.y(j) else m.y(j) + t * m.dy
            px[e] = x
            py[e] = y
            var bien = t.isFinite()
            if (bien && verificar != null) {
                val fp = verificar(x, y)
                val residuo = abs(fp - nivel)
                val menor = minOf(abs(ga), abs(gb))
                val mayor = maxOf(abs(ga), abs(gb))
                // un cero verdadero: F en el punto interpolado es mucho menor que en los nodos; un polo: igual o mayor
                bien = fp.isFinite() && (residuo <= 0.5 * menor || residuo <= 1e-6 * mayor)
            }
            estado[e] = if (bien) 1 else 2
            return bien
        }

        fun unir(a: Int, b: Int) {
            if (!valida(a) || !valida(b)) return
            enlazar(a, b)
            enlazar(b, a)
        }

        fun enlazar(a: Int, b: Int) {
            if (vecinos[2 * a] == -1) vecinos[2 * a] = b else if (vecinos[2 * a + 1] == -1) vecinos[2 * a + 1] = b
        }

        fun construir(): Trazado {
            for (j in 0 until ny) {
                ctx?.punto()
                for (i in 0 until nx) celda(i, j)
            }
            return recorrer()
        }

        fun celda(i: Int, j: Int) {
            val ga = g(i, j); val gb = g(i + 1, j); val gc = g(i + 1, j + 1); val gd = g(i, j + 1)
            if (ga.isNaN() || gb.isNaN() || gc.isNaN() || gd.isNaN()) return
            val sa = ga >= 0.0; val sb = gb >= 0.0; val sc = gc >= 0.0; val sd = gd >= 0.0
            val abajo = sa != sb
            val derecha = sb != sc
            val arriba = sd != sc
            val izquierda = sa != sd
            val n = (if (abajo) 1 else 0) + (if (derecha) 1 else 0) + (if (arriba) 1 else 0) + (if (izquierda) 1 else 0)
            if (n == 0) return
            val eB = h(i, j); val eT = h(i, j + 1); val eL = v(i, j); val eR = v(i + 1, j)
            if (n == 2) {
                val e = IntArray(2)
                var k = 0
                if (abajo) e[k++] = eB
                if (derecha) e[k++] = eR
                if (arriba) e[k++] = eT
                if (izquierda) e[k++] = eL
                unir(e[0], e[1])
            } else {
                // celda ambigua: el centro decide qué esquinas se conectan
                val centro = (ga + gb + gc + gd) / 4.0
                if ((centro >= 0.0) == sa) {
                    unir(eB, eR)
                    unir(eT, eL)
                } else {
                    unir(eB, eL)
                    unir(eR, eT)
                }
            }
        }

        fun recorrer(): Trazado {
            val visitada = BooleanArray(total)
            val xs = ListaDoubles(256)
            val ys = ListaDoubles(256)
            fun cadena(inicio: Int, cerrar: Boolean) {
                var previo = -1
                var actual = inicio
                if (xs.tamano > 0) { xs.anadir(Double.NaN); ys.anadir(Double.NaN) }
                while (true) {
                    visitada[actual] = true
                    xs.anadir(px[actual]); ys.anadir(py[actual])
                    val a = vecinos[2 * actual]
                    val b = vecinos[2 * actual + 1]
                    val siguiente = when {
                        a != -1 && a != previo && !visitada[a] -> a
                        b != -1 && b != previo && !visitada[b] -> b
                        else -> -1
                    }
                    if (siguiente == -1) {
                        if (cerrar && (a == inicio || b == inicio) && previo != inicio) { xs.anadir(px[inicio]); ys.anadir(py[inicio]) }
                        break
                    }
                    previo = actual
                    actual = siguiente
                }
            }
            // primero las líneas abiertas (empiezan en una arista con un solo vecino), luego los lazos
            for (e in 0 until total) if (!visitada[e] && estado[e].toInt() == 1 && vecinos[2 * e] != -1 && vecinos[2 * e + 1] == -1) cadena(e, false)
            for (e in 0 until total) if (!visitada[e] && estado[e].toInt() == 1 && vecinos[2 * e] != -1) cadena(e, true)
            return Trazado(xs.aArray(), ys.aArray())
        }
    }
}
