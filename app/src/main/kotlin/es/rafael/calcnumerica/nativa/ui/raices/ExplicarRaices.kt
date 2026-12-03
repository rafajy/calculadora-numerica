package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.LineaHorizontal
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Primitiva
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.cos

/** Fase 30A: cómo avanza un método de raíces, para explicarlo (ver [ExplicarRaices]). */
enum class FamiliaRaiz {
    /** Newton y sus variantes (numérico, Halley, modificado): la tangente en el punto corta el eje en el siguiente. */
    TANGENTE,
    /** La secante: la recta por los dos últimos puntos corta el eje en el siguiente. */
    SECANTE,
    /** Los de intervalo (bisección, Illinois, Brent, TOMS 748, todas las raíces): encierran la raíz entre dos puntos de signo distinto. */
    ENCIERRO,
    /** Punto fijo: x ← g(x) hasta que deja de cambiar. */
    PUNTO_FIJO,
    /** El automático protegido: encierra la raíz y, dentro, acelera con pasos rápidos. */
    AUTOMATICO,
    ;

    companion object {
        fun de(m: MetodoId): FamiliaRaiz = when (m) {
            MetodoId.NEWTON, MetodoId.NEWTON_NUMERICO, MetodoId.HALLEY, MetodoId.NEWTON_MODIFICADO -> TANGENTE
            MetodoId.SECANTE -> SECANTE
            MetodoId.BISECCION, MetodoId.ILLINOIS, MetodoId.BRENT, MetodoId.TOMS748, MetodoId.TODAS_LAS_RAICES -> ENCIERRO
            MetodoId.PUNTO_FIJO -> PUNTO_FIJO
            else -> AUTOMATICO
        }
    }
}

/** Qué pasa en un paso de «Paso a paso». */
enum class TipoPaso { INICIO, TANGENTE, SECANTE, ENCIERRO, PUNTO_FIJO, GENERICO }

/**
 * Un paso: la fila [k] de la traza. [desde] (con [fDesde]) es el punto del que sale y [hasta] (con [fHasta]) al que llega; [anterior] es el
 * penúltimo punto (secante); [intervalo], el [a, b] que encierra la raíz (métodos de intervalo); [ultimo], si es el paso en el que se para.
 */
data class Paso(
    val k: Int,
    val tipo: TipoPaso,
    val desde: Double,
    val fDesde: Double,
    val hasta: Double,
    val fHasta: Double,
    val anterior: Double? = null,
    val fAnterior: Double? = null,
    val intervalo: Pair<Double, Double>? = null,
    val ultimo: Boolean = false,
)

/**
 * Fase 30A (usabilidad, decisión 9): «Paso a paso» y «Cómo funciona» de Raíces. Los pasos salen de la traza del motor (columnas `k`, `x`, `f(x)`
 * y, en los de intervalo, `a`/`b` o `a`/`c`), así que cuentan exactamente lo que hizo el método, sin volver a calcular.
 */
object ExplicarRaices {
    private val NARANJA = GraficosRaiz.COLOR_MARCA
    private val VERDE = GraficosRaiz.COLOR_RAIZ

    /** Los pasos de [metodo] según su [traza] (uno por fila). */
    fun pasos(metodo: MetodoId, traza: Traza): List<Paso> {
        val c = traza.columnas
        val ix = c.indexOf("x")
        val ifx = c.indexOf("f(x)")
        if (ix < 0 || ifx < 0) return emptyList()
        val ia = c.indexOf("a")
        val ib = c.indexOf("b").takeIf { it >= 0 } ?: c.indexOf("c")
        val familia = FamiliaRaiz.de(metodo)
        val filas = traza.filas
        return filas.mapIndexed { i, f ->
            val x = f[ix]
            val fx = f[ifx]
            val previo = filas.getOrNull(i - 1)
            val previo2 = filas.getOrNull(i - 2)
            val intervalo = if (ia >= 0 && ib >= 0) minOf(f[ia], f[ib]) to maxOf(f[ia], f[ib]) else null
            val tipo = when {
                intervalo != null && (familia == FamiliaRaiz.ENCIERRO || familia == FamiliaRaiz.AUTOMATICO) -> TipoPaso.ENCIERRO
                previo == null -> TipoPaso.INICIO
                familia == FamiliaRaiz.TANGENTE -> TipoPaso.TANGENTE
                familia == FamiliaRaiz.SECANTE && previo2 != null -> TipoPaso.SECANTE
                familia == FamiliaRaiz.PUNTO_FIJO -> TipoPaso.PUNTO_FIJO
                else -> TipoPaso.GENERICO
            }
            Paso(
                k = f[0].toInt(), tipo = tipo,
                desde = previo?.get(ix) ?: x, fDesde = previo?.get(ifx) ?: fx, hasta = x, fHasta = fx,
                anterior = previo2?.get(ix), fAnterior = previo2?.get(ifx), intervalo = intervalo, ultimo = i == filas.lastIndex,
            )
        }
    }

    /** El dibujo de [paso] sobre la gráfica de la función ([base]): el punto del que sale y la recta que lleva al siguiente, o el intervalo. */
    fun dibujoPaso(base: PlotScene, paso: Paso): PlotScene {
        val extra = ArrayList<Primitiva>()
        when (paso.tipo) {
            TipoPaso.TANGENTE -> {
                extra.add(Polilinea(doubleArrayOf(paso.desde, paso.hasta), doubleArrayOf(paso.fDesde, 0.0), NARANJA, 2f))
                extra.add(Puntos(doubleArrayOf(paso.desde), doubleArrayOf(paso.fDesde), NARANJA, 5f))
                extra.add(Puntos(doubleArrayOf(paso.hasta), doubleArrayOf(0.0), VERDE, 5f))
            }
            TipoPaso.SECANTE -> {
                val xa = paso.anterior ?: paso.desde
                val fa = paso.fAnterior ?: paso.fDesde
                extra.add(Polilinea(doubleArrayOf(xa, paso.desde, paso.hasta), doubleArrayOf(fa, paso.fDesde, 0.0), NARANJA, 2f))
                extra.add(Puntos(doubleArrayOf(xa, paso.desde), doubleArrayOf(fa, paso.fDesde), NARANJA, 5f))
                extra.add(Puntos(doubleArrayOf(paso.hasta), doubleArrayOf(0.0), VERDE, 5f))
            }
            TipoPaso.ENCIERRO -> {
                paso.intervalo?.let { (a, b) -> extra.add(LineaVertical(a, NARANJA, 2f, true)); extra.add(LineaVertical(b, NARANJA, 2f, true)) }
                extra.add(Puntos(doubleArrayOf(paso.hasta), doubleArrayOf(paso.fHasta), VERDE, 5f))
            }
            else -> extra.add(Puntos(doubleArrayOf(paso.hasta), doubleArrayOf(paso.fHasta), NARANJA, 5f))
        }
        // sin la línea vertical de la raíz final: en un paso intermedio confundiría con las del intervalo
        val sinRaiz = base.primitivas.filterNot { it is LineaVertical && it.color == VERDE }
        return PlotScene(sinRaiz + extra, base.ejeX, base.ejeY, base.titulo)
    }

    /** El dibujo fijo de «Cómo funciona» de cada familia, con f(x) = x² − 2 (raíz √2 ≈ 1,414) o, en punto fijo, g(x) = cos x. */
    fun ilustracion(familia: FamiliaRaiz): PlotScene {
        val f = FuncionEscalar { x -> x * x - 2.0 }
        val base = GraficosRaiz.funcion(f, 0.0, 2.2, null, null, 200)
        val extra = ArrayList<Primitiva>()
        fun tangente(x0: Double) = x0 - f.evaluar(x0) / (2 * x0)
        when (familia) {
            FamiliaRaiz.TANGENTE -> {
                val x1 = tangente(2.0)
                val x2 = tangente(x1)
                extra.add(Polilinea(doubleArrayOf(2.0, x1), doubleArrayOf(f.evaluar(2.0), 0.0), NARANJA, 2f))
                extra.add(Polilinea(doubleArrayOf(x1, x1, x2), doubleArrayOf(0.0, f.evaluar(x1), 0.0), NARANJA, 2f))
                extra.add(Puntos(doubleArrayOf(2.0, x1, x2), doubleArrayOf(0.0, 0.0, 0.0), VERDE, 4f))
            }
            FamiliaRaiz.SECANTE -> {
                val x2 = 2.0 - f.evaluar(2.0) * (2.0 - 1.0) / (f.evaluar(2.0) - f.evaluar(1.0))
                extra.add(Polilinea(doubleArrayOf(1.0, 2.0), doubleArrayOf(f.evaluar(1.0), f.evaluar(2.0)), NARANJA, 2f))
                extra.add(Polilinea(doubleArrayOf(1.0, x2), doubleArrayOf(f.evaluar(1.0), 0.0), NARANJA, 1f))
                extra.add(Puntos(doubleArrayOf(1.0, 2.0), doubleArrayOf(f.evaluar(1.0), f.evaluar(2.0)), NARANJA, 4f))
                extra.add(Puntos(doubleArrayOf(x2), doubleArrayOf(0.0), VERDE, 4f))
            }
            FamiliaRaiz.ENCIERRO, FamiliaRaiz.AUTOMATICO -> {
                for (x in listOf(1.0, 2.0)) extra.add(LineaVertical(x, NARANJA, 2f, true))
                extra.add(LineaVertical(1.5, NARANJA, 1f, true))
                extra.add(Puntos(doubleArrayOf(1.0, 2.0, 1.5), doubleArrayOf(f.evaluar(1.0), f.evaluar(2.0), f.evaluar(1.5)), VERDE, 4f))
                if (familia == FamiliaRaiz.AUTOMATICO) {
                    val x1 = tangente(1.5)
                    extra.add(Polilinea(doubleArrayOf(1.5, x1), doubleArrayOf(f.evaluar(1.5), 0.0), NARANJA, 2f))
                }
            }
            FamiliaRaiz.PUNTO_FIJO -> {
                val xs = DoubleArray(120) { 1.4 * it / 119 }
                val escalera = ArrayList<Double>()
                val alturas = ArrayList<Double>()
                var x = 0.2
                repeat(5) {
                    val y = cos(x)
                    escalera.add(x); alturas.add(x)
                    escalera.add(x); alturas.add(y)
                    x = y
                }
                return PlotScene(
                    listOf(
                        LineaHorizontal(0.0, GraficosRaiz.COLOR_EJE, 1f, false),
                        Polilinea(xs, DoubleArray(xs.size) { cos(xs[it]) }, GraficosRaiz.COLOR_CURVA, 2f),
                        Polilinea(xs, xs.copyOf(), GraficosRaiz.COLOR_EJE, 1.5f),
                        Polilinea(escalera.toDoubleArray(), alturas.toDoubleArray(), NARANJA, 2f),
                    ),
                    EjeSpec("x", min = 0.0, max = 1.4), EjeSpec("g(x)", min = 0.0, max = 1.4), "cos x = x",
                )
            }
        }
        return PlotScene(base.primitivas + extra, base.ejeX, base.ejeY, base.titulo)
    }
}
