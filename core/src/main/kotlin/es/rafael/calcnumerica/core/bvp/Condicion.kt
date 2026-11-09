package es.rafael.calcnumerica.core.bvp

import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor

/**
 * Una condición de contorno en un extremo (SPEC §14), siempre de la forma de **Robin** cy·y + cd·y′ = γ: **Dirichlet** es (1, 0, valor) y
 * **Neumann** (0, 1, valor). Cada extremo lleva la suya, independiente de la del otro.
 */
class Condicion(val cy: Double, val cd: Double, val gamma: Double) {
    enum class Tipo { DIRICHLET, NEUMANN, ROBIN }

    val tipo: Tipo get() = when {
        cd == 0.0 -> Tipo.DIRICHLET
        cy == 0.0 -> Tipo.NEUMANN
        else -> Tipo.ROBIN
    }

    /** Si fija y′ (y no y): Neumann. */
    val esNeumann: Boolean get() = cy == 0.0 && cd != 0.0

    internal fun problema(extremo: String): String? = when {
        !cy.isFinite() || !cd.isFinite() || !gamma.isFinite() -> "los coeficientes de la condición en $extremo deben ser finitos"
        cy == 0.0 && cd == 0.0 -> "la condición en $extremo no puede tener cy = cd = 0 (no fija nada)"
        else -> null
    }

    override fun toString() = when (tipo) {
        Tipo.DIRICHLET -> "y = ${gamma / cy}"
        Tipo.NEUMANN -> "y′ = ${gamma / cd}"
        Tipo.ROBIN -> "$cy·y + $cd·y′ = $gamma"
    }

    companion object {
        fun dirichlet(valor: Double) = Condicion(1.0, 0.0, valor)
        fun neumann(valor: Double) = Condicion(0.0, 1.0, valor)
        fun robin(cy: Double, cd: Double, gamma: Double) = Condicion(cy, cd, gamma)
    }
}

/** El problema: el intervalo [a, b] y una condición en cada extremo. */
class ProblemaContorno(val a: Double, val b: Double, val izquierda: Condicion, val derecha: Condicion) {
    internal fun problema(): String? = when {
        !a.isFinite() || !b.isFinite() -> "a y b deben ser finitos"
        !(b > a) -> "hace falta a < b"
        else -> izquierda.problema("a") ?: derecha.problema("b")
    }
}

/** La ecuación lineal y″ = p(t)·y′ + q(t)·y + r(t) de las diferencias finitas. */
class EcuacionLineal(val p: (Double) -> Double, val q: (Double) -> Double, val r: (Double) -> Double)

/**
 * La solución en la rejilla t₀ = a, …, t_N = b: y, y′ y, para guardarla como función tabulada, y″ (la de la ecuación en cada nodo). En el
 * disparo, además, el parámetro libre ajustado (y′(a) o y(a)). Salidas guardables: los valores pedidos, la tabla (t, y, y′), y(t) como
 * función tabulada (spline con esas y″) y el parámetro.
 */
class SolucionContorno internal constructor(
    val metodo: MetodoId,
    t: DoubleArray,
    y: DoubleArray,
    dy: DoubleArray,
    d2y: DoubleArray?,
    puntos: DoubleArray,
    valores: DoubleArray,
    val parametroAjustado: Double? = null,
    /** «y′(a)» o «y(a)». */
    val nombreParametro: String? = null,
    val iteraciones: Int = 0,
) : ConSalidas {
    private val ts = t.copyOf()
    private val ys = y.copyOf()
    private val dys = dy.copyOf()
    private val d2ys = d2y?.copyOf()
    private val p = puntos.copyOf()
    private val v = valores.copyOf()
    val t: DoubleArray get() = ts.copyOf()
    val y: DoubleArray get() = ys.copyOf()
    val dy: DoubleArray get() = dys.copyOf()
    val puntos: DoubleArray get() = p.copyOf()
    val valores: DoubleArray get() = v.copyOf()

    fun tabla(): Valor.Tabla = Valor.Tabla(listOf("t", "y", "y′"), ts.indices.map { doubleArrayOf(ts[it], ys[it], dys[it]) })

    /** y(t) como función tabulada: spline con las segundas derivadas de la propia ecuación (error O(h⁴) entre nodos), o lineal si no las hay. */
    fun comoTabulada(): Valor.FuncionTabulada = Valor.FuncionTabulada(ts, ys, d2ys?.takeIf { m -> m.all { it.isFinite() } })

    override fun salidas(): List<Salida> = buildList {
        if (v.size == 1) add(Salida("valor de y en el punto pedido", Valor.Escalar(v[0])))
        else if (v.size > 1) add(Salida("y en los puntos", Valor.Vector(v)))
        parametroAjustado?.let { add(Salida("parámetro ajustado $nombreParametro", Valor.Escalar(it))) }
        add(Salida("solución (t, y, y′)", tabla()))
        add(Salida("y(t) como función tabulada", comoTabulada()))
    }

    override fun toString() = "SolucionContorno($metodo, ${ts.size} nodos)"
}
