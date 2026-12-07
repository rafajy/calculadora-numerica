package es.rafael.calcnumerica.core.bio

import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.signal.Fft
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tanh

/** Los modelos: Fisher–KPP (una especie), Gray–Scott, Schnakenberg o f y g escritas. */
enum class ModeloRD(val especies: Int, val parametros: List<String>) {
    FISHER_KPP(1, listOf("r")),
    GRAY_SCOTT(2, listOf("F", "k")),
    SCHNAKENBERG(2, listOf("a", "b", "gamma")),
    ESCRITO(2, emptyList()),
}

/** El contorno: flujo nulo (Neumann) o periódico. */
enum class BordeRD { NEUMANN, PERIODICO }

/** El estado inicial: el propio de cada modelo, o un frente suave (para estudiar el orden en el tiempo). */
enum class InicialRD { POR_OMISION, SUAVE }

/** Un problema de reacción-difusión: el modelo con sus parámetros, las difusiones, el dominio (1D o 2D, cuadrado), el contorno y el paso. */
data class ProblemaRD(
    val modelo: ModeloRD,
    val parametros: Map<String, Double> = emptyMap(),
    val du: Double = 1.0,
    val dv: Double = 1.0,
    val f: String? = null,
    val g: String? = null,
    val dimension: Int = 1,
    val celdas: Int = 200,
    val longitud: Double = 100.0,
    val borde: BordeRD = BordeRD.NEUMANN,
    val dt: Double = 0.1,
    val tFinal: Double = 10.0,
    val fotogramas: Int = 51,
    val inicial: InicialRD = InicialRD.POR_OMISION,
    val semilla: Long = 1,
    val ruido: Double = 0.01,
)

/**
 * La simulación: los [fotogramas] de u (y de v en el último), sus [tiempos], la velocidad del frente (Fisher, 1D), la longitud de onda dominante
 * del patrón final (FFT) y la mayor variación relativa de la masa en un paso de difusión.
 */
class SimulacionRD internal constructor(
    val problema: ProblemaRD,
    val tiempos: DoubleArray,
    val fotogramas: List<DoubleArray>,
    val vFinal: DoubleArray?,
    val velocidadFrente: Double?,
    val frente: Pair<DoubleArray, DoubleArray>?,
    val longitudOnda: Double?,
    val derivaMasa: Double,
    val pasos: Int,
) : ConSalidas {
    fun final(): DoubleArray = fotogramas.last().copyOf()
    val minimo: Double get() = fotogramas.minOf { it.min() }
    val maximo: Double get() = fotogramas.maxOf { it.max() }

    override fun salidas(): List<Salida> = buildList {
        velocidadFrente?.let { add(Salida("velocidad del frente", Valor.Escalar(it))) }
        longitudOnda?.let { add(Salida("longitud de onda dominante", Valor.Escalar(it))) }
        if (problema.dimension == 1) {
            val h = problema.longitud / problema.celdas
            add(Salida("u(x) final", Valor.Tabla(listOf("x", "u"), fotogramas.last().indices.map { doubleArrayOf((it + 0.5) * h, fotogramas.last()[it]) })))
        } else {
            add(Salida("u final", Valor.Matriz(problema.celdas, problema.celdas, fotogramas.last())))
        }
    }
}

/** La relación de dispersión de Turing: el estado estacionario, el jacobiano de la reacción, Re λ(k), la banda inestable y el k dominante. */
class DispersionTuring internal constructor(
    val estacionario: DoubleArray,
    val jacobiano: DoubleArray,
    val k: DoubleArray,
    val reLambda: DoubleArray,
    val banda: Pair<Double, Double>?,
    val kDominante: Double,
    val longitudOnda: Double?,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("estado estacionario (u*, v*)", Valor.Vector(estacionario)))
        banda?.let { add(Salida("banda inestable (k₁, k₂)", Valor.Vector(doubleArrayOf(it.first, it.second)))) }
        add(Salida("Re λ(k)", Valor.Tabla(listOf("k", "Re λ"), k.indices.map { doubleArrayOf(k[it], reLambda[it]) })))
    }
}

/**
 * **Reacción-difusión** (fase 26I, PB06; Murray, *Mathematical Biology II*, 3.ª ed., 2003, cap. 2 y 13; Hundsdorfer y Verwer, *Numerical Solution
 * of Time-Dependent Advection-Diffusion-Reaction Equations*, 2003, §IV.1–4):
 * - **Separación de Strang**: medio paso de reacción (RK4 en cada celda), un paso de difusión y otro medio de reacción; orden 2 en el tiempo.
 * - **Difusión implícita**: Crank–Nicolson en 1D y Peaceman–Rachford (ADI) en 2D, con Thomas (cíclico, por Sherman–Morrison, si es periódico):
 *   O(N) por paso y sin límite de estabilidad. Volúmenes finitos centrados: con flujo nulo, cada paso conserva la masa exactamente.
 * - **Frente** de Fisher–KPP: el cruce de u = ½ en el tiempo; su pendiente tiende a 2√(rD) (Kolmogorov, Petrovskii y Piskunov, 1937).
 * - **Turing**: los autovalores de J − k²·diag(Du, Dv) en el estado estacionario dan Re λ(k), la banda de k inestables y la longitud de onda que
 *   crece más deprisa; el patrón simulado se mide por la FFT (17F).
 */
object ReaccionDifusion {
    const val MAX_CELDAS_1D = 20_000
    const val MAX_LADO_2D = 128
    const val MAX_TRABAJO = 400_000_000L

    /** Re λ máxima de J − k²·diag(du, dv) (J por filas: j11, j12, j21, j22). */
    fun reLambda(j: DoubleArray, du: Double, dv: Double, k: Double): Double {
        val a = j[0] - du * k * k
        val d = j[3] - dv * k * k
        val tr = a + d
        val det = a * d - j[1] * j[2]
        val disc = tr * tr / 4 - det
        return if (disc >= 0) tr / 2 + sqrt(disc) else tr / 2
    }

    /** La reacción (f, g) en cada celda: predefinida o compilada. */
    private class Reaccion(private val m: ModeloRD, private val p: Map<String, Double>, private val fc: FuncionReal?, private val gc: FuncionReal?, private val nombres: List<String>) {
        private val arg = DoubleArray(2 + nombres.size).also { a -> for ((i, n) in nombres.withIndex()) a[2 + i] = p.getValue(n) }
        fun f(u: Double, v: Double): Double = when (m) {
            ModeloRD.FISHER_KPP -> p.getValue("r") * u * (1 - u)
            ModeloRD.GRAY_SCOTT -> -u * v * v + p.getValue("F") * (1 - u)
            ModeloRD.SCHNAKENBERG -> p.getValue("gamma") * (p.getValue("a") - u + u * u * v)
            ModeloRD.ESCRITO -> { arg[0] = u; arg[1] = v; fc!!.evaluar(arg) }
        }

        fun g(u: Double, v: Double): Double = when (m) {
            ModeloRD.FISHER_KPP -> 0.0
            ModeloRD.GRAY_SCOTT -> u * v * v - (p.getValue("F") + p.getValue("k")) * v
            ModeloRD.SCHNAKENBERG -> p.getValue("gamma") * (p.getValue("b") - u * u * v)
            ModeloRD.ESCRITO -> { arg[0] = u; arg[1] = v; gc!!.evaluar(arg) }
        }

        /** El jacobiano por diferencias centradas (exacto a O(h²); se usa solo para la dispersión). */
        fun jacobiano(u: Double, v: Double): DoubleArray {
            val hu = 1e-6 * max(1.0, abs(u))
            val hv = 1e-6 * max(1.0, abs(v))
            return doubleArrayOf(
                (f(u + hu, v) - f(u - hu, v)) / (2 * hu), (f(u, v + hv) - f(u, v - hv)) / (2 * hv),
                (g(u + hu, v) - g(u - hu, v)) / (2 * hu), (g(u, v + hv) - g(u, v - hv)) / (2 * hv),
            )
        }
    }

    private fun preparar(p: ProblemaRD, contexto: Contexto): Pair<Reaccion?, ErrorNumerico?> {
        for (n in p.modelo.parametros) {
            val v = p.parametros[n] ?: return null to ErrorNumerico.ParametroInvalido(n, "falta el parámetro «$n»")
            if (!v.isFinite()) return null to ErrorNumerico.ParametroInvalido(n, "debe ser un número finito")
        }
        if (p.modelo != ModeloRD.ESCRITO) return Reaccion(p.modelo, p.parametros, null, null, emptyList()) to null
        val nombres = p.parametros.keys.toList()
        val vars = listOf("u", "v") + nombres
        fun compilar(texto: String?, que: String): FuncionReal? = when (val c = CompiladorReal.compilar(texto?.takeIf { it.isNotBlank() } ?: "0", vars, contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> null
        }
        val fc = compilar(p.f, "f") ?: return null to ErrorNumerico.ParametroInvalido("f(u, v)", "no se puede leer: usa u, v y los parámetros")
        val gc = compilar(p.g, "g") ?: return null to ErrorNumerico.ParametroInvalido("g(u, v)", "no se puede leer: usa u, v y los parámetros")
        return Reaccion(p.modelo, p.parametros, fc, gc, nombres) to null
    }

    /** El estado estacionario homogéneo: cerrado en los modelos predefinidos, por Newton desde (u₀, v₀) en los escritos (null si no converge). */
    private fun estacionario(p: ProblemaRD, r: Reaccion): DoubleArray? {
        when (p.modelo) {
            ModeloRD.FISHER_KPP -> return doubleArrayOf(1.0, 0.0)
            ModeloRD.SCHNAKENBERG -> { val a = p.parametros.getValue("a"); val b = p.parametros.getValue("b"); return doubleArrayOf(a + b, b / ((a + b) * (a + b))) }
            ModeloRD.GRAY_SCOTT -> {
                val f = p.parametros.getValue("F")
                val k = p.parametros.getValue("k")
                val disc = f * f - 4 * f * (f + k) * (f + k)
                if (disc < 0) return doubleArrayOf(1.0, 0.0)
                val v = (f + sqrt(disc)) / (2 * (f + k))
                return doubleArrayOf((f + k) / v, v)
            }
            ModeloRD.ESCRITO -> {
                var u = p.parametros["u0"] ?: 1.0
                var v = p.parametros["v0"] ?: 1.0
                repeat(100) {
                    val fu = r.f(u, v)
                    val gv = r.g(u, v)
                    if (!fu.isFinite() || !gv.isFinite()) return null
                    if (abs(fu) + abs(gv) <= 1e-14 * (1 + abs(u) + abs(v))) return doubleArrayOf(u, v)
                    val j = r.jacobiano(u, v)
                    val det = j[0] * j[3] - j[1] * j[2]
                    if (abs(det) < 1e-300) return null
                    u -= (j[3] * fu - j[1] * gv) / det
                    v -= (-j[2] * fu + j[0] * gv) / det
                }
                return null
            }
        }
    }

    /** La relación de dispersión del problema (dos especies). */
    fun dispersion(p: ProblemaRD, contexto: Contexto, puntos: Int = 401): Resultado<DispersionTuring> {
        if (p.modelo.especies < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("modelo", "la inestabilidad de Turing necesita dos especies"))
        if (!(p.du > 0 && p.dv > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("difusiones", "deben ser positivas"))
        val (r, e) = preparar(p, contexto)
        if (r == null) return Resultado.fallo(checkNotNull(e))
        val s = estacionario(p, r) ?: return Resultado.fallo(ErrorNumerico.NoConverge(100, 100, "no se encontró un estado estacionario homogéneo (da u0 y v0 en los parámetros como punto de partida)"))
        val j = when (p.modelo) {
            ModeloRD.SCHNAKENBERG -> { val g = p.parametros.getValue("gamma"); doubleArrayOf(g * (-1 + 2 * s[0] * s[1]), g * s[0] * s[0], -2 * g * s[0] * s[1], -g * s[0] * s[0]) }
            ModeloRD.GRAY_SCOTT -> { val f = p.parametros.getValue("F"); val k = p.parametros.getValue("k"); doubleArrayOf(-s[1] * s[1] - f, -2 * s[0] * s[1], s[1] * s[1], 2 * s[0] * s[1] - f - k) }
            else -> r.jacobiano(s[0], s[1])
        }
        // escala de k: hasta donde la difusión domina a la reacción
        val escala = sqrt(max(abs(j[0]) + abs(j[3]) + abs(j[1] * j[2]).let { sqrt(it) }, 1e-300) / minOf(p.du, p.dv))
        val kMax = 4 * escala
        val k = DoubleArray(puntos) { kMax * it / (puntos - 1) }
        val re = DoubleArray(puntos) { reLambda(j, p.du, p.dv, k[it]) }
        val estableSinDifusion = j[0] + j[3] < 0 && j[0] * j[3] - j[1] * j[2] > 0
        // la banda: k > 0 con Re λ > 0 cuando el estado es estable sin difusión
        var banda: Pair<Double, Double>? = null
        val positivos = (1 until puntos).filter { re[it] > 0 }
        if (estableSinDifusion && positivos.isNotEmpty()) {
            val fe = es.rafael.calcnumerica.core.roots.FuncionEscalar { x -> reLambda(j, p.du, p.dv, x) }
            fun borde(a: Double, b: Double): Double = (es.rafael.calcnumerica.core.roots.Toms748.resolver(fe, a, b, es.rafael.calcnumerica.core.roots.ParametrosRaiz(0.0, 1e-15, 200), ContextoLimitado(Limites.Predeterminados)) as? Resultado.Exito)?.valor?.x ?: (a + b) / 2
            val i1 = positivos.first()
            val i2 = positivos.last()
            val k1 = borde(k[i1 - 1], k[i1])
            val k2 = if (i2 < puntos - 1) borde(k[i2], k[i2 + 1]) else k[i2]
            banda = k1 to k2
        }
        val iMax = (1 until puntos).maxBy { re[it] }
        val kDom = k[iMax]
        val avisos = ArrayList<Aviso>()
        if (!estableSinDifusion) avisos.add(Aviso(CodigoAviso.GENERAL, "el estado homogéneo ya es inestable sin difusión: no es una inestabilidad de Turing"))
        return Resultado.exito(
            DispersionTuring(s, j, k, re, banda, kDom, if (banda != null && kDom > 0) 2 * Math.PI / kDom else null),
            CriterioParada.MetodoDirecto, MetodoId.BIO_TURING, avisos = avisos,
        )
    }

    // ---------- difusión ----------

    /** Thomas para el sistema tridiagonal (a, b, c) con el lado derecho [d] (en su sitio). */
    private fun thomas(a: Double, b0: Double, b: Double, bN: Double, c: Double, d: DoubleArray, desde: Int, paso: Int, n: Int, cp: DoubleArray) {
        // diagonal principal: b0 en la primera fila, bN en la última y b en el resto; subdiagonal a y superdiagonal c constantes
        var beta = b0
        d[desde] /= beta
        for (i in 1 until n) {
            cp[i - 1] = c / beta
            beta = (if (i == n - 1) bN else b) - a * cp[i - 1]
            val k = desde + i * paso
            d[k] = (d[k] - a * d[k - paso]) / beta
        }
        for (i in n - 2 downTo 0) { val k = desde + i * paso; d[k] -= cp[i] * d[k + paso] }
    }

    /** Thomas cíclico (periódico) por Sherman–Morrison: (b; a fuera de la diagonal y en las esquinas). */
    private fun thomasCiclico(a: Double, b: Double, d: DoubleArray, desde: Int, paso: Int, n: Int, cp: DoubleArray, z: DoubleArray, y: DoubleArray) {
        val gamma = -b
        // A' = A − u vᵀ con u = (γ, 0, …, a), v = (1, 0, …, a/γ)
        for (i in 0 until n) y[i] = d[desde + i * paso]
        thomas(a, b - gamma, b, b - a * a / gamma, a, y, 0, 1, n, cp)
        z.fill(0.0, 0, n)
        z[0] = gamma; z[n - 1] = a
        thomas(a, b - gamma, b, b - a * a / gamma, a, z, 0, 1, n, cp)
        val fac = (y[0] + a / gamma * y[n - 1]) / (1 + z[0] + a / gamma * z[n - 1])
        for (i in 0 until n) d[desde + i * paso] = y[i] - fac * z[i]
    }

    /** (I + θ·L) aplicado en una línea (Neumann: espejo de la celda; periódico: toro), escrito en [out]. */
    private fun explicito(u: DoubleArray, out: DoubleArray, desde: Int, paso: Int, n: Int, theta: Double, periodico: Boolean) {
        for (i in 0 until n) {
            val k = desde + i * paso
            val izq = if (i > 0) u[k - paso] else if (periodico) u[desde + (n - 1) * paso] else u[k]
            val der = if (i < n - 1) u[k + paso] else if (periodico) u[desde] else u[k]
            out[k] = u[k] + theta * (izq - 2 * u[k] + der)
        }
    }

    /** (I − θ·L)x = d en una línea. */
    private fun implicito(d: DoubleArray, desde: Int, paso: Int, n: Int, theta: Double, periodico: Boolean, cp: DoubleArray, z: DoubleArray, y: DoubleArray) {
        if (n == 1) return
        if (periodico) thomasCiclico(-theta, 1 + 2 * theta, d, desde, paso, n, cp, z, y)
        else thomas(-theta, 1 + theta, 1 + 2 * theta, 1 + theta, -theta, d, desde, paso, n, cp)
    }

    /** Un paso de difusión dt con coeficiente [dif]: Crank–Nicolson (1D) o Peaceman–Rachford (2D). */
    private fun difundir(u: DoubleArray, tmp: DoubleArray, dif: Double, dt: Double, h: Double, n: Int, dim: Int, periodico: Boolean, cp: DoubleArray, z: DoubleArray, y: DoubleArray) {
        val theta = dif * dt / (2 * h * h)
        if (dim == 1) {
            explicito(u, tmp, 0, 1, n, theta, periodico)
            implicito(tmp, 0, 1, n, theta, periodico, cp, z, y)
            tmp.copyInto(u)
            return
        }
        // medio paso implícito en x (filas), explícito en y (columnas)
        for (j in 0 until n) explicito(u, tmp, j, n, n, theta, periodico)
        for (i in 0 until n) implicito(tmp, i * n, 1, n, theta, periodico, cp, z, y)
        // medio paso implícito en y, explícito en x
        for (i in 0 until n) explicito(tmp, u, i * n, 1, n, theta, periodico)
        for (j in 0 until n) implicito(u, j, n, n, theta, periodico, cp, z, y)
    }

    // ---------- reacción ----------

    private fun reaccionar(r: Reaccion, u: DoubleArray, v: DoubleArray, dt: Double, dosEspecies: Boolean) {
        for (i in u.indices) {
            val u0 = u[i]
            val v0 = v[i]
            val k1u = r.f(u0, v0); val k1v = if (dosEspecies) r.g(u0, v0) else 0.0
            val k2u = r.f(u0 + dt / 2 * k1u, v0 + dt / 2 * k1v); val k2v = if (dosEspecies) r.g(u0 + dt / 2 * k1u, v0 + dt / 2 * k1v) else 0.0
            val k3u = r.f(u0 + dt / 2 * k2u, v0 + dt / 2 * k2v); val k3v = if (dosEspecies) r.g(u0 + dt / 2 * k2u, v0 + dt / 2 * k2v) else 0.0
            val k4u = r.f(u0 + dt * k3u, v0 + dt * k3v); val k4v = if (dosEspecies) r.g(u0 + dt * k3u, v0 + dt * k3v) else 0.0
            u[i] = u0 + dt / 6 * (k1u + 2 * k2u + 2 * k3u + k4u)
            if (dosEspecies) v[i] = v0 + dt / 6 * (k1v + 2 * k2v + 2 * k3v + k4v)
        }
    }

    /** La posición del frente de u = ½ (desde la derecha, con interpolación lineal) en 1D; null si no hay cruce. */
    private fun frente(u: DoubleArray, h: Double): Double? {
        for (i in u.size - 1 downTo 1) {
            if (u[i - 1] >= 0.5 && u[i] < 0.5) {
                val s = (u[i - 1] - 0.5) / (u[i - 1] - u[i])
                return (i - 0.5 + s) * h
            }
        }
        return null
    }

    /** La longitud de onda dominante (FFT de u − ū en x, promediada por filas en 2D); null si el campo es casi uniforme. */
    private fun longitudOnda(u: DoubleArray, n: Int, dim: Int, l: Double): Double? {
        val media = u.average()
        val amp = u.maxOf { abs(it - media) }
        if (!(amp > 1e-6 * max(abs(media), 1e-300))) return null
        val potencia = DoubleArray(n)
        val filas = if (dim == 1) 1 else n
        for (f in 0 until filas) {
            val re = DoubleArray(n) { u[f * n + it] - media }
            val (a, b) = Fft.transformar(re, DoubleArray(n))
            for (m in 0 until n) potencia[m] += a[m] * a[m] + b[m] * b[m]
        }
        val m = (1..n / 2).maxBy { potencia[it] }
        return l / m
    }

    /** Simula [p] de 0 a tFinal y guarda los fotogramas de u. */
    fun simular(p: ProblemaRD, contexto: Contexto, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionRD> {
        if (!(p.du > 0 && p.du.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("Du", "la difusión debe ser positiva"))
        if (p.modelo.especies == 2 && !(p.dv > 0 && p.dv.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("Dv", "la difusión debe ser positiva"))
        if (p.dimension !in 1..2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dimensión", "1 o 2"))
        val maxN = if (p.dimension == 1) MAX_CELDAS_1D else MAX_LADO_2D
        if (p.celdas !in 8..maxN) return Resultado.fallo(ErrorNumerico.ParametroInvalido("celdas", "entre 8 y $maxN${if (p.dimension == 2) " por lado" else ""}"))
        if (!(p.longitud > 0 && p.longitud.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("longitud", "debe ser positiva"))
        if (!(p.dt > 0 && p.dt.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("Δt", "debe ser positivo"))
        if (!(p.tFinal > 0 && p.tFinal.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo"))
        if (p.fotogramas !in 2..201) return Resultado.fallo(ErrorNumerico.ParametroInvalido("fotogramas", "entre 2 y 201"))
        val (r, e) = preparar(p, contexto)
        if (r == null) return Resultado.fallo(checkNotNull(e))
        val n = p.celdas
        val total = if (p.dimension == 1) n else n * n
        val pasos = max(1, ceil(p.tFinal / p.dt - 1e-9).toInt())
        if (pasos.toLong() * total > MAX_TRABAJO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("Δt", "pasos × celdas como mucho ${MAX_TRABAJO / 1_000_000}·10⁶: usa un Δt mayor o menos celdas"))
        ctx.reservarCeldas(total.toLong() * (p.fotogramas + 6))
        val dt = p.tFinal / pasos
        val h = p.longitud / n
        val dos = p.modelo.especies == 2
        val u = DoubleArray(total)
        val v = DoubleArray(total)
        val rng = Rng(p.semilla)
        val s = estacionario(p, r) ?: doubleArrayOf(1.0, 1.0)
        fun x(i: Int) = (i % n + 0.5) * h
        fun y(i: Int) = (i / n + 0.5) * h
        for (i in 0 until total) {
            when {
                p.inicial == InicialRD.SUAVE -> { u[i] = 0.5 * (1 - tanh((x(i) - 0.3 * p.longitud) / 2)); v[i] = 0.5 * u[i] }
                p.modelo == ModeloRD.FISHER_KPP -> {
                    u[i] = if (p.dimension == 1) (if (x(i) < 0.1 * p.longitud) 1.0 else 0.0)
                    else (if ((x(i) - p.longitud / 2).let { it * it } + (y(i) - p.longitud / 2).let { it * it } < (0.1 * p.longitud).let { it * it }) 1.0 else 0.0)
                }
                p.modelo == ModeloRD.GRAY_SCOTT -> {
                    val centro = abs(x(i) - p.longitud / 2) < 0.1 * p.longitud && (p.dimension == 1 || abs(y(i) - p.longitud / 2) < 0.1 * p.longitud)
                    u[i] = (if (centro) 0.5 else 1.0) + p.ruido * (rng.siguienteDouble() - 0.5)
                    v[i] = (if (centro) 0.25 else 0.0) + p.ruido * (rng.siguienteDouble() - 0.5)
                }
                else -> {
                    u[i] = s[0] * (1 + p.ruido * (2 * rng.siguienteDouble() - 1))
                    v[i] = s[1] * (1 + p.ruido * (2 * rng.siguienteDouble() - 1))
                }
            }
        }
        val tmp = DoubleArray(total)
        val cp = DoubleArray(n)
        val z = DoubleArray(n)
        val yy = DoubleArray(n)
        val periodico = p.borde == BordeRD.PERIODICO
        val fotogramas = ArrayList<DoubleArray>()
        val tiempos = ArrayList<Double>()
        fotogramas.add(u.copyOf()); tiempos.add(0.0)
        val cada = (1..pasos).map { k -> (k.toLong() * (p.fotogramas - 1) / pasos).toInt() }
        var deriva = 0.0
        val tf = ArrayList<Double>()
        val xf = ArrayList<Double>()
        val seguirFrente = p.modelo == ModeloRD.FISHER_KPP && p.dimension == 1
        for (k in 1..pasos) {
            if (k % 16 == 0) ctx.punto()
            reaccionar(r, u, v, dt / 2, dos)
            val m0 = u.sum()
            val a0 = u.sumOf { abs(it) }
            difundir(u, tmp, p.du, dt, h, n, p.dimension, periodico, cp, z, yy)
            deriva = max(deriva, abs(u.sum() - m0) / max(a0, Double.MIN_VALUE))
            if (dos) {
                val m1 = v.sum()
                val a1 = v.sumOf { abs(it) }
                difundir(v, tmp, p.dv, dt, h, n, p.dimension, periodico, cp, z, yy)
                if (a1 > 0) deriva = max(deriva, abs(v.sum() - m1) / a1)
            }
            reaccionar(r, u, v, dt / 2, dos)
            if (u.any { !it.isFinite() } || (dos && v.any { !it.isFinite() })) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la solución deja de ser finita en t ≈ ${"%.4g".formatearRaiz(k * dt)}: la reacción explota o el paso es demasiado grande para ella"))
            if (seguirFrente) frente(u, h)?.let { pos -> if (pos < 0.95 * p.longitud) { tf.add(k * dt); xf.add(pos) } }
            while (fotogramas.size - 1 < cada[k - 1]) { fotogramas.add(u.copyOf()); tiempos.add(k * dt) }
        }
        // velocidad: pendiente por mínimos cuadrados en la segunda mitad del tiempo seguido
        var velocidad: Double? = null
        if (seguirFrente && tf.size >= 20) {
            val desde = tf.size / 2
            val t = tf.subList(desde, tf.size)
            val xs = xf.subList(desde, xf.size)
            val mt = t.average()
            val mx = xs.average()
            var sxx = 0.0
            var sxy = 0.0
            for (i in t.indices) { sxx += (t[i] - mt) * (t[i] - mt); sxy += (t[i] - mt) * (xs[i] - mx) }
            if (sxx > 0) velocidad = sxy / sxx
        }
        val avisos = ArrayList<Aviso>()
        if (seguirFrente && velocidad == null) avisos.add(Aviso(CodigoAviso.GENERAL, "el frente no avanzó lo bastante (o llegó al borde) para medir su velocidad"))
        val onda = if (p.modelo != ModeloRD.FISHER_KPP) longitudOnda(u, n, p.dimension, p.longitud) else null
        return Resultado.exito(
            SimulacionRD(p, tiempos.toDoubleArray(), fotogramas, if (dos) v.copyOf() else null, velocidad, if (seguirFrente && tf.isNotEmpty()) tf.toDoubleArray() to xf.toDoubleArray() else null, onda, deriva, pasos),
            CriterioParada.MetodoDirecto, MetodoId.BIO_REACCION_DIFUSION, avisos = avisos,
            comprobacion = Comprobacion("cada paso de difusión conserva la masa (volúmenes finitos con flujo nulo o periódico)", deriva <= 1e-11, deriva),
        )
    }
}
