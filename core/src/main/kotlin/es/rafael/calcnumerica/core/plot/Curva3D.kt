package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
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
import es.rafael.calcnumerica.core.roots.FuncionEscalar

/** Lo que se dibuja de una curva: los [segmentos] proyectados (x₀, y₀, x₁, y₁), el color de cada uno (por t) y la caja. */
class FotogramaCurva3D internal constructor(val segmentos: FloatArray, val colores: IntArray, val ejes: FloatArray, val etiquetas: List<Etiqueta3D>)

/**
 * La curva (x(t), y(t), z(t)) muestreada en [t] equiespaciados (SPEC §8). Cada eje se normaliza a [−1, 1] por separado (la «caja cúbica», como
 * en las superficies); un punto donde alguna coordenada no está definida corta la curva.
 */
class Curva3D internal constructor(t: DoubleArray, x: DoubleArray, y: DoubleArray, z: DoubleArray, private val rangos: Array<DoubleArray>) : ConSalidas {
    private val ts = t.copyOf()
    private val xs = x.copyOf()
    private val ys = y.copyOf()
    private val zs = z.copyOf()
    val t: DoubleArray get() = ts.copyOf()
    val x: DoubleArray get() = xs.copyOf()
    val y: DoubleArray get() = ys.copyOf()
    val z: DoubleArray get() = zs.copyOf()

    private fun valido(k: Int) = xs[k].isFinite() && ys[k].isFinite() && zs[k].isFinite()
    private fun normalizar(v: Double, r: DoubleArray) = if (r[1] > r[0]) 2 * (v - r[0]) / (r[1] - r[0]) - 1 else 0.0

    fun fotograma(cam: Camara): FotogramaCurva3D {
        val n = ts.size
        val px = FloatArray(n)
        val py = FloatArray(n)
        val tmp = DoubleArray(3)
        for (k in 0 until n) if (valido(k)) {
            cam.proyectar(normalizar(xs[k], rangos[0]), normalizar(ys[k], rangos[1]), normalizar(zs[k], rangos[2]), tmp)
            px[k] = tmp[0].toFloat(); py[k] = tmp[1].toFloat()
        }
        var cuenta = 0
        for (k in 1 until n) if (valido(k - 1) && valido(k)) cuenta++
        val segmentos = FloatArray(cuenta * 4)
        val colores = IntArray(cuenta)
        var s = 0
        for (k in 1 until n) if (valido(k - 1) && valido(k)) {
            segmentos[4 * s] = px[k - 1]; segmentos[4 * s + 1] = py[k - 1]; segmentos[4 * s + 2] = px[k]; segmentos[4 * s + 3] = py[k]
            colores[s] = OrdenPintor.color(k.toDouble() / (n - 1), 0.95)
            s++
        }
        val (ejes, etiquetas) = OrdenPintor.caja(cam, rangos, listOf("x", "y", "z"))
        return FotogramaCurva3D(segmentos, colores, ejes, etiquetas)
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("curva (t, x, y, z)", Valor.Tabla(listOf("t", "x", "y", "z"), ts.indices.filter { valido(it) }.map { doubleArrayOf(ts[it], xs[it], ys[it], zs[it]) })),
    )

    override fun toString() = "Curva3D(${ts.size} puntos)"

    companion object {
        const val MAX_PUNTOS = 200_000

        /** El muestreo (cancelable cada 64 puntos). */
        fun muestrear(
            fx: FuncionEscalar, fy: FuncionEscalar, fz: FuncionEscalar, t0: Double, t1: Double, puntos: Int,
            ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
        ): Resultado<Curva3D> {
            if (!(t0.isFinite() && t1.isFinite()) || !(t1 > t0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta t₀ < t₁, finitos"))
            if (puntos !in 2..MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "deben estar entre 2 y $MAX_PUNTOS"))
            ctx.reservarCeldas(4L * puntos)
            val t = DoubleArray(puntos) { if (it == puntos - 1) t1 else t0 + (t1 - t0) * it / (puntos - 1) }
            val x = DoubleArray(puntos)
            val y = DoubleArray(puntos)
            val z = DoubleArray(puntos)
            for (k in 0 until puntos) {
                if (k % 64 == 0) { ctx.punto(); ctx.contarEvaluaciones(3 * 64) }
                x[k] = fx.evaluar(t[k]); y[k] = fy.evaluar(t[k]); z[k] = fz.evaluar(t[k])
            }
            val validos = t.indices.filter { x[it].isFinite() && y[it].isFinite() && z[it].isFinite() }
            if (validos.isEmpty()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "la curva no está definida en ningún punto del intervalo"))
            fun rango(v: DoubleArray) = doubleArrayOf(validos.minOf { v[it] }, validos.maxOf { v[it] })
            val avisos = if (validos.size < puntos) listOf(Aviso(CodigoAviso.GENERAL, "la curva no está definida en ${puntos - validos.size} de $puntos puntos: tiene cortes")) else emptyList()
            return Resultado.exito(Curva3D(t, x, y, z, arrayOf(rango(x), rango(y), rango(z))), CriterioParada.PasosFijos(puntos.toLong()), MetodoId.GRAF3D_CURVA, evaluaciones = 3L * puntos, avisos = avisos)
        }
    }
}
