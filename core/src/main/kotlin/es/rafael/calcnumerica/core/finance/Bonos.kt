package es.rafael.calcnumerica.core.finance

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.Toms748
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln1p
import kotlin.math.roundToInt

/**
 * Un bono de [nominal] con cupón anual [cupon] (tanto por uno) pagado [frecuencia] veces al año durante [anos] años, que devuelve el
 * nominal con el último cupón. [anos]·[frecuencia] debe ser un número entero de periodos.
 */
class Bono(val nominal: Double, val cupon: Double, val anos: Double, val frecuencia: Int) {
    val periodos: Int

    init {
        require(nominal > 0.0 && nominal.isFinite()) { "el nominal debe ser un importe positivo" }
        require(cupon >= 0.0) { "el cupón no puede ser negativo" }
        require(frecuencia in listOf(1, 2, 4, 12)) { "la frecuencia debe ser 1, 2, 4 o 12 pagos al año" }
        val p = anos * frecuencia
        require(anos > 0.0 && abs(p - p.roundToInt()) < 1e-9 && p.roundToInt() in 1..1200) { "el vencimiento debe ser un número entero de periodos (años × pagos al año)" }
        periodos = p.roundToInt()
    }

    /** El flujo del periodo k (1…n): el cupón, y en el último además el nominal. */
    fun flujo(k: Int): Double = nominal * cupon / frecuencia + if (k == periodos) nominal else 0.0
}

/**
 * Precio, rendimiento, duraciones y convexidad de un bono (fase 21F; Fabozzi, *Bond Markets, Analysis and Strategies*, cap. 2 y 4). El
 * rendimiento [y] es nominal anual con la frecuencia del cupón: cada flujo k se descuenta con v = 1/(1 + y/m) a la k. La duración de
 * Macaulay está en años; la modificada es −P′/P y la convexidad P″/P.
 */
object Bonos {
    private fun v(b: Bono, y: Double): Double {
        require(y / b.frecuencia > -1.0) { "el rendimiento debe ser mayor que −100 % por periodo" }
        return y / b.frecuencia
    }

    private inline fun suma(b: Bono, y: Double, termino: (k: Int, descontado: Double) -> Double): Double {
        val l = ln1p(v(b, y))
        var s = 0.0
        for (k in 1..b.periodos) s += termino(k, b.flujo(k) * exp(-k * l))
        return s
    }

    fun precio(b: Bono, y: Double): Double = suma(b, y) { _, d -> d }

    fun duracionMacaulay(b: Bono, y: Double): Double = suma(b, y) { k, d -> k.toDouble() / b.frecuencia * d } / precio(b, y)

    fun duracionModificada(b: Bono, y: Double): Double = duracionMacaulay(b, y) / (1 + v(b, y))

    fun convexidad(b: Bono, y: Double): Double {
        val m = b.frecuencia.toDouble()
        val u = 1 + v(b, y)
        return suma(b, y) { k, d -> (k / m) * ((k + 1) / m) * d } / (precio(b, y) * u * u)
    }

    /** El rendimiento que da el [precio] (el precio baja al subir el rendimiento: TOMS 748 en (−99 %·m, 1000 %]). */
    fun rendimiento(b: Bono, precio: Double, ctx: ContextoCalculo): Double {
        require(precio > 0.0 && precio.isFinite()) { "el precio debe ser un importe positivo" }
        val f = FuncionEscalar { y -> precio(b, y) / precio - 1 }
        // con muchos periodos el precio desborda cerca de −99 %: el extremo se acerca a 0 hasta que sea finito
        var a = -0.99 * b.frecuencia
        while (!precio(b, a).isFinite() && a < -1e-6) a /= 2
        val z = 10.0
        require(f.evaluar(a) > 0 && f.evaluar(z) < 0) { "no hay rendimiento entre −99 % y 1000 % que dé ese precio" }
        return when (val r = Toms748.resolver(f, a, z, ParametrosRaiz(tolAbs = 1e-15, tolRel = 1e-15, maxIter = 500), ctx)) {
            is Resultado.Exito -> r.valor.x
            is Resultado.Fallo -> throw InterrupcionCalculo(r.error)
        }
    }
}
