package es.rafael.calcnumerica.core.plot

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoCalculo
import kotlin.math.abs

/** Una curva muestreada: puntos (xs[i], ys[i]) con NaN donde la línea se corta, y las x de los polos (asíntotas verticales) hallados. */
class Curva(val xs: DoubleArray, val ys: DoubleArray, val asintotas: DoubleArray = DoubleArray(0)) {
    init {
        require(xs.size == ys.size) { "xs e ys deben tener la misma longitud" }
    }

    val tamano: Int get() = xs.size
}

/** Lista de doubles que crece (sin boxing), para ir acumulando muestras. */
internal class ListaDoubles(capacidad: Int = 256) {
    var datos = DoubleArray(capacidad)
    var tamano = 0
        private set

    fun anadir(v: Double) {
        if (tamano == datos.size) datos = datos.copyOf(datos.size * 2)
        datos[tamano++] = v
    }

    fun ultimo(): Double = datos[tamano - 1]

    fun aArray(): DoubleArray = datos.copyOf(tamano)
}

/**
 * Muestreo adaptativo de y = f(x) en [xMin, xMax] para dibujarla en la ventana vertical [yMin, yMax].
 *
 * 1. Se parte de [muestras] puntos uniformes.
 * 2. Cada intervalo se biseca mientras el punto medio se aparte de la cuerda más de 0,15 % de la altura de la ventana (hasta [profundidad]
 *    niveles): una curva suave gasta pocos puntos y una oscilación o un codo, los que necesita. Los tramos que quedan fuera de la ventana por el
 *    mismo lado no se refinan (no se ven).
 * 3. Si un extremo de un intervalo no está definido (NaN) y el otro sí, se biseca hasta 45 veces para hallar el borde del dominio
 *    (`sqrt x` en 0, `ln x` en 0) y la línea llega hasta él.
 * 4. Un intervalo ya agotado cuyo salto sigue siendo apreciable ([Asintotas.hayCorte]) corta la línea: `floor` y `tan x` no se unen en sus saltos.
 *
 * La función de [f] debe devolver NaN donde no esté definida (como `FuncionReal`). Es determinista: la misma entrada da la misma curva. [ctx]
 * permite cancelar y limitar las evaluaciones.
 */
object MuestreoAdaptativo {
    private const val TOLERANCIA = 0.0015
    private const val PROFUNDIDAD_BORDE = 45

    fun muestrear(
        f: (Double) -> Double,
        xMin: Double,
        xMax: Double,
        yMin: Double,
        yMax: Double,
        muestras: Int = 400,
        profundidad: Int = 10,
        maxPuntos: Int = 60_000,
        ctx: ContextoCalculo? = null,
        /**
         * Fase 21A: los saltos que declara la función (`FuncionReal.saltos`, los de una función a trozos): cada tramo entre dos saltos se muestrea
         * por separado, hasta el double contiguo al salto, y la línea se corta en él aunque el salto sea pequeño frente a la ventana.
         */
        saltos: DoubleArray = DoubleArray(0),
    ): Curva {
        require(xMax > xMin && xMin.isFinite() && xMax.isFinite()) { "el intervalo debe ser finito y no vacío" }
        val m = Muestreador(f, yMin, yMax, profundidad, maxPuntos, ctx)
        val cortes = saltos.filter { it > xMin && it < xMax }.sorted()
        if (cortes.isEmpty()) return m.ejecutar(xMin, xMax, muestras.coerceAtLeast(8))
        val bordes = listOf(xMin) + cortes + listOf(xMax)
        for (k in 0 until bordes.size - 1) {
            val a = if (k == 0) xMin else Math.nextUp(bordes[k])
            val b = if (k == bordes.size - 2) xMax else Math.nextDown(bordes[k + 1])
            if (k > 0) m.cortar(bordes[k])
            if (!(b > a)) continue
            m.tramo(a, b, (muestras * (b - a) / (xMax - xMin)).toInt().coerceAtLeast(8))
        }
        return m.curva(xMin, xMax)
    }

    private class Muestreador(
        val f: (Double) -> Double,
        val yMin: Double,
        val yMax: Double,
        val profundidad: Int,
        val maxPuntos: Int,
        val ctx: ContextoCalculo?,
    ) {
        val xs = ListaDoubles(1024)
        val ys = ListaDoubles(1024)
        val polos = ArrayList<Double>()
        val alto = Asintotas.altura(yMin, yMax)
        var evaluaciones = 0

        fun evaluar(x: Double): Double {
            if (++evaluaciones % 256 == 0) ctx?.punto()
            ctx?.contarEvaluaciones(1)
            val y = f(x)
            return if (y.isFinite()) y else Double.NaN
        }

        fun ejecutar(xMin: Double, xMax: Double, n: Int): Curva {
            tramo(xMin, xMax, n)
            return curva(xMin, xMax)
        }

        /** Un corte de la línea en [x] (un salto declarado). */
        fun cortar(x: Double) = anadir(x, Double.NaN)

        fun curva(xMin: Double, xMax: Double): Curva {
            ctx?.punto()
            return Curva(xs.aArray(), ys.aArray(), fusionar(polos, 1e-6 * (xMax - xMin)))
        }

        fun tramo(xMin: Double, xMax: Double, n: Int) {
            var x0 = xMin
            var y0 = evaluar(x0)
            anadir(x0, y0)
            for (i in 1 until n) {
                val x1 = if (i == n - 1) xMax else xMin + (xMax - xMin) * i / (n - 1)
                val y1 = evaluar(x1)
                refinar(x0, y0, x1, y1, 0, 0)
                x0 = x1
                y0 = y1
            }
        }

        /** Ordena los polos y junta los que distan menos de [tol] (los dos lados de un polo se hallan por separado). */
        fun fusionar(lista: List<Double>, tol: Double): DoubleArray {
            val ordenados = lista.sorted()
            val r = ArrayList<Double>()
            for (x in ordenados) if (r.isEmpty() || x - r.last() > tol) r.add(x)
            return r.toDoubleArray()
        }

        fun anadir(x: Double, y: Double) {
            // dos NaN seguidos no aportan nada
            if (y.isNaN() && xs.tamano > 0 && ys.ultimo().isNaN()) return
            xs.anadir(x)
            ys.anadir(y)
        }

        fun fuera(y: Double) = y < yMin || y > yMax

        fun mismoLadoFuera(a: Double, b: Double, c: Double) =
            (a > yMax && b > yMax && c > yMax) || (a < yMin && b < yMin && c < yMin)

        /** Añade los puntos de (x0, x1] refinando el intervalo según haga falta (x0 ya está añadido). */
        fun refinar(x0: Double, y0: Double, x1: Double, y1: Double, prof: Int, profBorde: Int) {
            val ok0 = y0.isFinite()
            val ok1 = y1.isFinite()
            if (!ok0 && !ok1) {
                anadir(x1, Double.NaN)
                return
            }
            val mixto = ok0 != ok1
            val agotado = if (mixto) profBorde >= PROFUNDIDAD_BORDE else prof >= profundidad
            if (agotado || xs.tamano >= maxPuntos || x1 - x0 <= 0.0) {
                hoja(x0, y0, x1, y1, agotado)
                return
            }
            val xm = 0.5 * (x0 + x1)
            if (xm <= x0 || xm >= x1) {
                hoja(x0, y0, x1, y1, true)
                return
            }
            val ym = evaluar(xm)
            val partir = when {
                mixto -> true
                !ym.isFinite() -> true // un hueco dentro de un intervalo con los dos extremos definidos
                mismoLadoFuera(y0, y1, ym) -> false
                else -> abs(ym - 0.5 * (y0 + y1)) > TOLERANCIA * alto
            }
            if (!partir) {
                hoja(x0, y0, x1, y1, false)
                return
            }
            val sigProf = if (mixto) prof else prof + 1
            val sigBorde = if (mixto) profBorde + 1 else profBorde
            refinar(x0, y0, xm, ym, sigProf, sigBorde)
            refinar(xm, ym, x1, y1, sigProf, sigBorde)
        }

        /**
         * Emite el final de un intervalo que ya no se divide. Solo si el intervalo está [agotado] (no se puede partir más y sigue sin ser suave)
         * se corta la línea por un salto o un polo; un intervalo que la prueba de suavidad da por bueno se une siempre.
         */
        fun hoja(x0: Double, y0: Double, x1: Double, y1: Double, agotado: Boolean) {
            if (y1.isNaN()) {
                // el dominio acaba aquí; si la curva llegaba fuera de la ventana (ln x en 0, 1/x en 0) es una asíntota
                if (y0.isFinite() && fuera(y0)) polos.add(x0)
                anadir(x1, Double.NaN)
                return
            }
            if (y0.isNaN() && fuera(y1)) polos.add(x1)
            if (agotado && y0.isFinite() && Asintotas.hayCorte(y0, y1, yMin, yMax)) {
                if (Asintotas.esAsintota(y0, y1, yMin, yMax)) polos.add(0.5 * (x0 + x1))
                anadir(0.5 * (x0 + x1), Double.NaN)
            }
            anadir(x1, y1)
        }
    }
}
