package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.ode.FuncionEvento
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Un cuerpo: su masa, su posición y su velocidad (2 o 3 componentes) y su radio (0: puntual, sin colisiones). */
class Cuerpo(val masa: Double, posicion: DoubleArray, velocidad: DoubleArray, val radio: Double = 0.0) {
    val posicion: DoubleArray = posicion.copyOf()
    val velocidad: DoubleArray = velocidad.copyOf()
}

/** N cuerpos en [dimension] = 2 o 3 con la constante de gravitación [g] y el suavizado [suavizado] ε (r² → r² + ε²). */
class ProblemaNCuerpos(val cuerpos: List<Cuerpo>, val dimension: Int, val g: Double = 1.0, val suavizado: Double = 0.0)

enum class TipoEventoOrbital { COLISION, PERIASTRO, APOASTRO }

/** Un evento: cuándo, qué y la distancia entre los cuerpos en ese instante (la de la pareja que choca, o la de los dos cuerpos). */
class EventoOrbital(val t: Double, val tipo: TipoEventoOrbital, val distancia: Double) {
    override fun toString() = "EventoOrbital($tipo, t=$t, r=$distancia)"
}

/**
 * Los elementos de la órbita relativa de dos cuerpos (problema de Kepler, μ = G(m₁ + m₂)): semieje a = −μ/(2ε) (negativo si es hiperbólica),
 * excentricidad e = √(1 + 2εh²/μ²), periodo 2π√(a³/μ) (solo si está ligada), energía específica ε = v²/2 − μ/r y momento angular específico h.
 */
class ElementosOrbitales(val semieje: Double, val excentricidad: Double, val periodo: Double?, val energiaEspecifica: Double, val momentoEspecifico: Double) {
    val periastro: Double? get() = if (periodo != null) semieje * (1 - excentricidad) else null
}

/**
 * La integración: instantes, posiciones (por instante, N·dim valores: x₁, y₁[, z₁], x₂…), velocidades, energía total, momento angular (z en 2D,
 * |L| en 3D) y momento lineal |P| en cada instante, los eventos y, con dos cuerpos, los elementos orbitales iniciales.
 */
class OrbitasNCuerpos internal constructor(
    val n: Int,
    val dimension: Int,
    val t: DoubleArray,
    val posiciones: List<DoubleArray>,
    val velocidades: List<DoubleArray>,
    val energia: DoubleArray,
    val momentoAngular: DoubleArray,
    val momentoLineal: DoubleArray,
    val eventos: List<EventoOrbital>,
    val elementos: ElementosOrbitales?,
    val integrador: MetodoId,
) : ConSalidas {
    override fun salidas(): List<Salida> {
        val coord = if (dimension == 2) listOf("x", "y") else listOf("x", "y", "z")
        val cols = listOf("t") + (1..n).flatMap { b -> coord.map { "$it$b" } } + listOf("E", "L")
        val r = arrayListOf(
            Salida("posiciones finales", Valor.Vector(posiciones.last())),
            Salida("tabla", Valor.Tabla(cols, t.indices.map { k -> DoubleArray(cols.size) { c -> when { c == 0 -> t[k]; c <= n * dimension -> posiciones[k][c - 1]; c == n * dimension + 1 -> energia[k]; else -> momentoAngular[k] } } })),
        )
        if (eventos.isNotEmpty()) r.add(Salida("eventos", Valor.Tabla(listOf("t", "tipo", "r"), eventos.map { doubleArrayOf(it.t, it.tipo.ordinal.toDouble(), it.distancia) })))
        return r
    }
}

/**
 * **Gravitación de N cuerpos** (fase 23F; Aarseth, *Gravitational N-Body Simulations*, 2003; Murray y Dermott, *Solar System Dynamics*, 1999):
 * rᵢ″ = Σⱼ G mⱼ (rⱼ − rᵢ)/(|rⱼ − rᵢ|² + ε²)^(3/2), integrado con Störmer–Verlet o Yoshida de la 23D (paso fijo, sin deriva de energía; Verlet
 * conserva el momento angular salvo redondeo) o con RK45 (adaptativo, para encuentros próximos). Eventos (con la salida densa y TOMS 748 de la 10B):
 * si algún cuerpo tiene radio, la COLISIÓN (la menor |rᵢⱼ| − (Rᵢ + Rⱼ) llega a 0) detiene la integración; si son dos cuerpos puntuales, los
 * PERIASTROS y APOASTROS (r·v = 0 creciendo o decreciendo).
 */
object NCuerpos {
    const val MAX_CUERPOS = 50

    fun elementos(cuerpos: List<Cuerpo>, g: Double): ElementosOrbitales? {
        if (cuerpos.size != 2) return null
        val dim = cuerpos[0].posicion.size
        val r = DoubleArray(dim) { cuerpos[1].posicion[it] - cuerpos[0].posicion[it] }
        val v = DoubleArray(dim) { cuerpos[1].velocidad[it] - cuerpos[0].velocidad[it] }
        val mu = g * (cuerpos[0].masa + cuerpos[1].masa)
        val rr = sqrt(r.sumOf { it * it })
        val v2 = v.sumOf { it * it }
        val eps = v2 / 2 - mu / rr
        val h = momento(r, v)
        val e = sqrt(max(0.0, 1 + 2 * eps * h * h / (mu * mu)))
        val a = if (eps != 0.0) -mu / (2 * eps) else Double.POSITIVE_INFINITY
        return ElementosOrbitales(a, e, if (eps < 0) 2 * PI * sqrt(a * a * a / mu) else null, eps, h)
    }

    /** |r × v| (en 2D, la componente z con su signo). */
    private fun momento(r: DoubleArray, v: DoubleArray): Double = if (r.size == 2) r[0] * v[1] - r[1] * v[0] else {
        val cx = r[1] * v[2] - r[2] * v[1]
        val cy = r[2] * v[0] - r[0] * v[2]
        val cz = r[0] * v[1] - r[1] * v[0]
        sqrt(cx * cx + cy * cy + cz * cz)
    }

    fun integrar(
        p: ProblemaNCuerpos, metodo: MetodoId, t1: Double, paso: Double = 0.01, rtol: Double = 1e-10, puntos: Int = 2001,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<OrbitasNCuerpos> {
        val n = p.cuerpos.size
        val dim = p.dimension
        if (dim != 2 && dim != 3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dimensión", "debe ser 2 o 3"))
        if (n < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpos", "hacen falta al menos 2"))
        if (n > MAX_CUERPOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpos", "como mucho $MAX_CUERPOS"))
        for ((i, c) in p.cuerpos.withIndex()) {
            if (c.posicion.size != dim || c.velocidad.size != dim) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpo ${i + 1}", "hacen falta $dim componentes de posición y $dim de velocidad"))
            if (!(c.masa > 0 && c.masa.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpo ${i + 1}", "la masa debe ser positiva"))
            if (!(c.radio >= 0 && c.radio.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpo ${i + 1}", "el radio debe ser ≥ 0"))
            if (!(c.posicion.all { it.isFinite() } && c.velocidad.all { it.isFinite() })) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpo ${i + 1}", "posición y velocidad deben ser finitas"))
        }
        if (!(p.g > 0 && p.g.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("G", "debe ser positiva"))
        if (!(p.suavizado >= 0 && p.suavizado.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("suavizado", "debe ser ≥ 0"))
        if (!(t1 > 0 && t1.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo", "debe ser positivo"))
        for (i in 0 until n) for (j in i + 1 until n) {
            val d = sqrt((0 until dim).sumOf { val x = p.cuerpos[i].posicion[it] - p.cuerpos[j].posicion[it]; x * x })
            if (d == 0.0 && p.suavizado == 0.0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpos ${i + 1} y ${j + 1}", "están en el mismo sitio (la fuerza sería infinita)"))
            if (d < p.cuerpos[i].radio + p.cuerpos[j].radio) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cuerpos ${i + 1} y ${j + 1}", "ya se solapan (la distancia es menor que la suma de los radios)"))
        }
        val masas = DoubleArray(n) { p.cuerpos[it].masa }
        val eps2 = p.suavizado * p.suavizado
        val g = p.g
        // estado: por cada cuerpo b y coordenada c, (posición, velocidad) en 2(b·dim + c) y 2(b·dim + c) + 1
        val nombres = (1..n).flatMap { b -> (0 until dim).flatMap { c -> val x = "xyz"[c]; listOf("$x$b", "$x$b′") } }
        val acel = DoubleArray(n * dim)
        val sistema = SistemaEdo(nombres, autonomo = true, mecanico = true) { _, y, dy ->
            acel.fill(0.0)
            for (i in 0 until n) for (j in i + 1 until n) {
                var r2 = eps2
                for (c in 0 until dim) { val d = y[2 * (j * dim + c)] - y[2 * (i * dim + c)]; r2 += d * d }
                val inv = 1.0 / (r2 * sqrt(r2))
                for (c in 0 until dim) {
                    val d = (y[2 * (j * dim + c)] - y[2 * (i * dim + c)]) * inv * g
                    acel[i * dim + c] += masas[j] * d
                    acel[j * dim + c] -= masas[i] * d
                }
            }
            for (k in 0 until n * dim) { dy[2 * k] = y[2 * k + 1]; dy[2 * k + 1] = acel[k] }
        }
        val y0 = DoubleArray(2 * n * dim) { idx -> val k = idx / 2; val b = k / dim; val c = k % dim; if (idx % 2 == 0) p.cuerpos[b].posicion[c] else p.cuerpos[b].velocidad[c] }
        val conRadios = p.cuerpos.any { it.radio > 0 }
        val radios = DoubleArray(n) { p.cuerpos[it].radio }
        fun distancia(y: DoubleArray, i: Int, j: Int) = sqrt((0 until dim).sumOf { val d = y[2 * (j * dim + it)] - y[2 * (i * dim + it)]; d * d })
        val evento: FuncionEvento? = when {
            conRadios -> FuncionEvento { _, y ->
                var m = Double.POSITIVE_INFINITY
                for (i in 0 until n) for (j in i + 1 until n) if (radios[i] + radios[j] > 0) m = min(m, distancia(y, i, j) - radios[i] - radios[j])
                m
            }
            n == 2 -> FuncionEvento { _, y -> (0 until dim).sumOf { (y[2 * (dim + it)] - y[2 * it]) * (y[2 * (dim + it) + 1] - y[2 * it + 1]) } }
            else -> null
        }
        val opciones = if (metodo == MetodoId.EDO_RK45) OpcionesEdo(rtol = rtol, puntosSalida = puntos, evento = evento, eventoTerminal = conRadios)
        else OpcionesEdo(paso = paso, evento = evento, eventoTerminal = conRadios)
        val r = when (val s = Integrador.resolver(metodo, sistema, 0.0, t1, y0, opciones, ctx)) {
            is Resultado.Exito -> s
            is Resultado.Fallo -> return Resultado.fallo(s.error, s.mejorParcial, s.iteraciones, s.evaluaciones, s.avisos)
        }
        val sol = r.valor
        val ys = sol.y
        val pos = ys.map { y -> DoubleArray(n * dim) { y[2 * it] } }
        val vel = ys.map { y -> DoubleArray(n * dim) { y[2 * it + 1] } }
        fun energia(q: DoubleArray, v: DoubleArray): Double {
            var e = 0.0
            for (b in 0 until n) { var v2 = 0.0; for (c in 0 until dim) v2 += v[b * dim + c] * v[b * dim + c]; e += 0.5 * masas[b] * v2 }
            for (i in 0 until n) for (j in i + 1 until n) {
                var r2 = eps2
                for (c in 0 until dim) { val d = q[j * dim + c] - q[i * dim + c]; r2 += d * d }
                e -= g * masas[i] * masas[j] / sqrt(r2)
            }
            return e
        }
        fun angular(q: DoubleArray, v: DoubleArray): Double {
            if (dim == 2) return (0 until n).sumOf { b -> masas[b] * (q[b * 2] * v[b * 2 + 1] - q[b * 2 + 1] * v[b * 2]) }
            var lx = 0.0; var ly = 0.0; var lz = 0.0
            for (b in 0 until n) {
                val x = q[b * 3]; val y = q[b * 3 + 1]; val z = q[b * 3 + 2]
                val vx = v[b * 3]; val vy = v[b * 3 + 1]; val vz = v[b * 3 + 2]
                lx += masas[b] * (y * vz - z * vy); ly += masas[b] * (z * vx - x * vz); lz += masas[b] * (x * vy - y * vx)
            }
            return sqrt(lx * lx + ly * ly + lz * lz)
        }
        fun lineal(v: DoubleArray): Double = sqrt((0 until dim).sumOf { c -> val s = (0 until n).sumOf { b -> masas[b] * v[b * dim + c] }; s * s })
        val e = DoubleArray(pos.size) { energia(pos[it], vel[it]) }
        val l = DoubleArray(pos.size) { angular(pos[it], vel[it]) }
        val pl = DoubleArray(pos.size) { lineal(vel[it]) }
        // los eventos con su tipo: colisión, o periastro/apoastro por el signo de d(r·v)/dt = v² + r·a
        val eventos = sol.eventos.mapNotNull { ev ->
            val y = ev.y
            if (conRadios) {
                var m = Double.POSITIVE_INFINITY
                for (i in 0 until n) for (j in i + 1 until n) if (radios[i] + radios[j] > 0) m = min(m, distancia(y, i, j))
                EventoOrbital(ev.t, TipoEventoOrbital.COLISION, m)
            } else {
                if (ev.t <= 1e-12 * t1) return@mapNotNull null // el instante inicial (r·v = 0 al empezar en un ápside) no es un evento
                val dy = DoubleArray(y.size).also { sistema.campo.evaluar(ev.t, y, it) }
                var v2 = 0.0
                var ra = 0.0
                for (c in 0 until dim) {
                    val rc = y[2 * (dim + c)] - y[2 * c]
                    val vc = y[2 * (dim + c) + 1] - y[2 * c + 1]
                    val ac = dy[2 * (dim + c) + 1] - dy[2 * c + 1]
                    v2 += vc * vc; ra += rc * ac
                }
                EventoOrbital(ev.t, if (v2 + ra > 0) TipoEventoOrbital.PERIASTRO else TipoEventoOrbital.APOASTRO, distancia(y, 0, 1))
            }
        }
        val avisos = ArrayList(r.avisos)
        if (eventos.any { it.tipo == TipoEventoOrbital.COLISION }) avisos.add(Aviso(CodigoAviso.GENERAL, "colisión en t = ${"%.6g".formatearRaiz(eventos.first { it.tipo == TipoEventoOrbital.COLISION }.t)}: la integración se detiene ahí"))
        val e0 = e[0]
        val deriva = e.maxOf { abs(it - e0) }
        if (e0 != 0.0 && deriva > 1e-3 * abs(e0)) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "la energía cambia un ${"%.2g".formatearRaiz(100 * deriva / abs(e0))} %: el paso es grande para algún encuentro próximo (reduce h o usa RK45, o añade suavizado)"))
        return Resultado.exito(
            OrbitasNCuerpos(n, dim, sol.t, pos, vel, e, l, pl, eventos, elementos(p.cuerpos.map { Cuerpo(it.masa, it.posicion, it.velocidad) }, g), metodo),
            r.criterioParada, MetodoId.FIS_N_CUERPOS,
            errorEstimado = r.errorEstimado, iteraciones = r.iteraciones, evaluaciones = r.evaluaciones, avisos = avisos, comprobacion = r.comprobacion,
        )
    }
}
