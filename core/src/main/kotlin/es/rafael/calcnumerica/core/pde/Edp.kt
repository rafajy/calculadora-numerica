package es.rafael.calcnumerica.core.pde

import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max

/**
 * Condición en un extremo (1D, función del tiempo) o en un lado del rectángulo (2D, función de la coordenada a lo largo del lado).
 * Neumann da la derivada respecto a la variable del eje (∂u/∂x en x = a y en x = b; ∂u/∂y abajo y arriba), no la normal exterior: el mismo
 * convenio que los problemas de contorno de la fase 11. Robin (fase 18C) es c_u·u + c_d·∂u/∂x = g (∂u/∂y abajo y arriba), con c_u y c_d
 * constantes: con c_d = 0 es Dirichlet u = g/c_u y con c_u = 0, Neumann.
 */
sealed interface Frontera {
    val valor: (Double) -> Double

    data class Dirichlet(override val valor: (Double) -> Double) : Frontera
    data class Neumann(override val valor: (Double) -> Double) : Frontera
    data class Robin(val cu: Double, val cd: Double, override val valor: (Double) -> Double) : Frontera
}

/**
 * Evolución en el tiempo de u(x, t) en la malla x₀ … x_n: los perfiles guardados ([tiempos] y [perfiles], como mucho [Edp.MAX_PERFILES] a intervalos
 * regulares, para la animación y el mapa x–t) y el perfil [final] en [tFinal].
 */
class SolucionEvolucion internal constructor(
    val x: DoubleArray,
    val tiempos: DoubleArray,
    val perfiles: List<DoubleArray>,
    val final: DoubleArray,
    val tFinal: Double,
    /** r = α·Δt/Δx² (calor) o el número de Courant c·Δt/Δx (onda). */
    val numeroEstabilidad: Double,
    val pasos: Int,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("perfil final (x, u)", Valor.Tabla(listOf("x", "u"), x.indices.map { doubleArrayOf(x[it], final[it]) })))
        add(Salida("u en cada instante guardado (filas: t; columnas: x)", Valor.Matriz(perfiles.size, x.size, DoubleArray(perfiles.size * x.size) { perfiles[it / x.size][it % x.size] })))
        add(Salida("instantes guardados", Valor.Vector(tiempos)))
    }
}

/** u(x, y) en la malla: u[j][i] = u(x_i, y_j). */
class SolucionPoisson internal constructor(val x: DoubleArray, val y: DoubleArray, val u: Array<DoubleArray>, val iteraciones: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("u (filas: y; columnas: x)", Valor.Matriz(y.size, x.size, DoubleArray(y.size * x.size) { u[it / x.size][it % x.size] })),
        Salida("tabla (x, y, u)", Valor.Tabla(listOf("x", "y", "u"), y.indices.flatMap { j -> x.indices.map { i -> doubleArrayOf(x[i], y[j], u[j][i]) } })),
    )
}

/**
 * Fase 18C: el factor 1 + Δx·s/2 con que los bordes de Robin que disipan endurecen el límite de estabilidad: el explícito del calor exige
 * r ≤ ½/factor y el salto de rana, C² ≤ 1/factor (1 sin Robin). [inicial] es el extremo x = a y [final], x = b.
 */
fun factorEstabilidadRobin(h: Double, inicial: Frontera, final: Frontera): Double = 1 + h * Edp.disipacion(inicial, final) / 2

internal object Edp {
    /** Perfiles que se guardan de una evolución (para animar y dibujar el mapa x–t). */
    const val MAX_PERFILES = 201

    /** Factor de crecimiento a partir del cual se declara inestable un esquema (frente a la escala de los datos). */
    const val CRECIMIENTO_INESTABLE = 1e6

    class NoDefinida(val error: ErrorNumerico) : Exception()

    /** Evalúa un dato del problema; NaN o infinito = error con el punto. */
    fun evaluar(f: (Double) -> Double, x: Double, que: String, ctx: ContextoCalculo): Double {
        val v = f(x)
        ctx.contarEvaluaciones()
        if (!v.isFinite()) throw NoDefinida(ErrorNumerico.FuncionNoDefinida(x, "$que no está definida en $x"))
        return v
    }

    fun evaluar2(f: (Double, Double) -> Double, x: Double, y: Double, que: String, ctx: ContextoCalculo): Double {
        val v = f(x, y)
        ctx.contarEvaluaciones()
        if (!v.isFinite()) throw NoDefinida(ErrorNumerico.FuncionNoDefinida(x, "$que no está definida en ($x, $y)"))
        return v
    }

    /** Una condición de Robin con c_u y c_d finitos y no los dos nulos; [lado] para el mensaje («izquierda», «de abajo»…). */
    fun validar(f: Frontera, lado: String): ErrorNumerico? {
        if (f !is Frontera.Robin) return null
        if (!(f.cu.isFinite() && f.cd.isFinite())) return ErrorNumerico.ParametroInvalido("condición $lado", "c_u y c_d deben ser números finitos (son ${f.cu} y ${f.cd})")
        if (f.cu == 0.0 && f.cd == 0.0) return ErrorNumerico.ParametroInvalido("condición $lado", "c_u y c_d no pueden ser los dos 0 (c_u·u + c_d·u′ = g no fijaría nada)")
        return null
    }

    /** Robin con c_d = 0 es Dirichlet u = g/c_u (así se trata igual, también en las esquinas de Poisson); el resto, sin cambios. */
    fun normalizar(f: Frontera): Frontera =
        if (f is Frontera.Robin && f.cd == 0.0) Frontera.Dirichlet { s -> f.valor(s) / f.cu } else f

    /**
     * En un borde que no es de Dirichlet la derivada del eje es u′ = γ − σ·u, con σ = c_u/c_d y γ = g/c_d (Neumann: σ = 0 y γ = g). El punto
     * fantasma de orden 2 se toma con esa u′: u₋₁ = u₁ − 2h·(γ − σ·u₀) en el extremo inicial y u_{n+1} = u_{n−1} + 2h·(γ − σ·u_n) en el final.
     */
    fun sigma(f: Frontera): Double = if (f is Frontera.Robin) f.cu / f.cd else 0.0

    fun gamma(f: Frontera, g: Double): Double = if (f is Frontera.Robin) g / f.cd else g

    /** Magnitud del dato del borde (para la escala que detecta un esquema que explota): u en Dirichlet, |γ|·L en Neumann, la menor estimación en Robin. */
    fun magnitud(f: Frontera, g: Double, largo: Double): Double = when (f) {
        is Frontera.Dirichlet -> abs(g)
        is Frontera.Neumann -> abs(g) * largo
        is Frontera.Robin -> if (f.cu != 0.0) minOf(abs(g / f.cd) * largo, abs(g / f.cu)) else abs(g / f.cd) * largo
    }

    /**
     * Lo que la parte de Robin «disipa» en el borde (σ ≤ 0 en el extremo inicial, σ ≥ 0 en el final, con la derivada del eje): su |σ|, que aumenta
     * el autovalor más negativo del operador discreto hasta −(4 + 2h·s)/h² (Gerschgorin); de ahí los límites del explícito y de Courant.
     */
    fun disipacion(inicial: Frontera, final: Frontera): Double = max(0.0, max(-sigma(inicial), sigma(final)))

    /** Avisos de los bordes de Robin que aportan energía (σ > 0 en el extremo inicial o σ < 0 en el final). */
    fun avisosEnergia(lados: List<Triple<Frontera, Boolean, String>>, consecuencia: String): List<Aviso> = lados.mapNotNull { (f, inicial, nombre) ->
        val s = sigma(f)
        if ((inicial && s > 0) || (!inicial && s < 0)) {
            Aviso(CodigoAviso.GENERAL, "La condición de Robin $nombre (c_u/c_d ${if (s > 0) ">" else "<"} 0 con la derivada respecto a la variable del eje) aporta energía en vez de disiparla: $consecuencia")
        } else {
            null
        }
    }

    fun intervalo(nombre: String, a: Double, b: Double): ErrorNumerico? =
        if (!(a.isFinite() && b.isFinite() && a < b)) ErrorNumerico.ParametroInvalido(nombre, "debe ser un intervalo [a, b] con a < b finitos (es [$a, $b])") else null

    /** Qué pasos se guardan: el 0, el último y hasta MAX_PERFILES − 2 intermedios equiespaciados. */
    fun pasosGuardados(nt: Int): IntArray {
        if (nt + 1 <= MAX_PERFILES) return IntArray(nt + 1) { it }
        return IntArray(MAX_PERFILES) { ((it.toLong() * nt) / (MAX_PERFILES - 1)).toInt() }.distinct().toIntArray()
    }

    /** Thomas para a_i·u_{i−1} + b_i·u_i + c_i·u_{i+1} = d_i (en sitio sobre [d]); sin pivoteo (las matrices del método θ son diagonalmente dominantes). */
    fun thomas(a: DoubleArray, b: DoubleArray, c: DoubleArray, d: DoubleArray, cp: DoubleArray) {
        val n = d.size
        cp[0] = c[0] / b[0]
        d[0] = d[0] / b[0]
        for (i in 1 until n) {
            val m = b[i] - a[i] * cp[i - 1]
            cp[i] = c[i] / m
            d[i] = (d[i] - a[i] * d[i - 1]) / m
        }
        for (i in n - 2 downTo 0) d[i] -= cp[i] * d[i + 1]
    }

    fun maxAbs(v: DoubleArray): Double {
        var m = 0.0
        for (x in v) m = max(m, abs(x))
        return m
    }
}
