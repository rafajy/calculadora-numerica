package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.pde.Edp
import kotlin.math.abs
import kotlin.math.max

/** Cómo es un extremo de la barra. */
enum class TipoFronteraTermica { TEMPERATURA, FLUJO, AISLADO, CONVECCION, RADIACION, CONVECCION_RADIACION }

/**
 * Un extremo: [valor] es la temperatura (TEMPERATURA) o el flujo de calor que ENTRA en la barra en W/m² (FLUJO); [h] el coeficiente de convección
 * (W/m²K), [tInf] la temperatura del ambiente y [emisividad] la de la superficie (0 a 1) para la radiación εσ(T∞⁴ − T⁴).
 */
data class FronteraTermica(val tipo: TipoFronteraTermica, val valor: Double = 0.0, val h: Double = 0.0, val tInf: Double = 0.0, val emisividad: Double = 0.0)

/** Un material con su conductividad k (W/mK), densidad ρ (kg/m³) y calor específico c (J/kgK). */
data class Material(val nombre: String, val k: Double, val rho: Double, val c: Double)

/**
 * ρc·∂T/∂t = ∂/∂x(k·∂T/∂x) + q(x, t) en [0, [l]] (m) hasta [tFinal] (s), con T(x, 0) = [inicial] y una condición en cada extremo. Las temperaturas
 * van en °C, o en K si [kelvin]; [fuente] en W/m³.
 */
data class ProblemaCalorFisico(
    val l: Double,
    val k: Double,
    val rho: Double,
    val c: Double,
    val inicial: (Double) -> Double,
    val izquierda: FronteraTermica,
    val derecha: FronteraTermica,
    val fuente: ((Double, Double) -> Double)? = null,
    val tFinal: Double,
    val kelvin: Boolean = false,
)

/**
 * La evolución: [x], los perfiles guardados ([tiempos], [perfiles]) y el [final]; [flujoFinal] q = −k·∂T/∂x en cada nodo al final. En cada
 * instante guardado: [medias] (temperatura media), [energia] ΔE = ∫ρc(T − T₀)dx, [calorEntrado] (por los extremos y la fuente desde t = 0) y los
 * flujos que entran por cada extremo ([flujoIzquierda], [flujoDerecha], W/m²). Energías por unidad de área de la sección (J/m²).
 * [residuoBalance] = máx|ΔE − Q| / [escalaEnergia], con la escala máx(|ΔE|, |Q|, Σ ρc·w·|T|) (la última fija el redondeo de ΔE).
 */
class SolucionCalorFisico internal constructor(
    val x: DoubleArray,
    val tiempos: DoubleArray,
    val perfiles: List<DoubleArray>,
    val final: DoubleArray,
    val flujoFinal: DoubleArray,
    val medias: DoubleArray,
    val energia: DoubleArray,
    val calorEntrado: DoubleArray,
    val flujoIzquierda: DoubleArray,
    val flujoDerecha: DoubleArray,
    val residuoBalance: Double,
    val escalaEnergia: Double,
    val alfa: Double,
    val numeroR: Double,
    val pasos: Int,
    val errorEstimadoAbs: Double?,
    val kelvin: Boolean,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("perfil final (x, T, q)", Valor.Tabla(listOf("x", "T", "q"), x.indices.map { doubleArrayOf(x[it], final[it], flujoFinal[it]) })),
        Salida(
            "energía (t, T media, ΔE, Q entrado, q izquierda, q derecha)",
            Valor.Tabla(listOf("t", "T media", "ΔE", "Q", "q izq", "q der"), tiempos.indices.map { doubleArrayOf(tiempos[it], medias[it], energia[it], calorEntrado[it], flujoIzquierda[it], flujoDerecha[it]) }),
        ),
        Salida("T en cada instante guardado (filas: t; columnas: x)", Valor.Matriz(perfiles.size, x.size, DoubleArray(perfiles.size * x.size) { perfiles[it / x.size][it % x.size] })),
    )
}

/**
 * **Conducción del calor en una barra con pérdidas físicas** (fase 24B; Incropera y DeWitt, *Fundamentals of Heat and Mass Transfer*, cap. 2, 3 y 5;
 * Patankar, *Numerical Heat Transfer and Fluid Flow*, 1980): volúmenes finitos centrados en los nodos, con medias celdas en los extremos (es la
 * misma δ² con punto fantasma de la EDP del calor de la 17G), y el método θ en el tiempo (implícito o Crank–Nicolson). Convección y flujo son
 * condiciones lineales; la radiación εσ(T∞⁴ − T⁴), con temperaturas absolutas, es no lineal y se resuelve por **Newton en cada paso**, con el
 * jacobiano tridiagonal (Thomas). Los flujos de los extremos se acumulan con los mismos pesos θ que el esquema y, si un extremo tiene la temperatura
 * fijada, su flujo sale del balance de su media celda: así ΔE = Q a la precisión de máquina (el esquema es conservativo).
 */
object CalorFisico {
    const val SIGMA = 5.670374419e-8
    const val CERO_ABSOLUTO_C = -273.15
    const val MAX_TRABAJO = 50_000_000L

    /** Valores típicos a temperatura ambiente (Incropera, tablas A.1 y A.3). */
    val MATERIALES: List<Material> = listOf(
        Material("cobre", 401.0, 8933.0, 385.0),
        Material("aluminio", 237.0, 2702.0, 903.0),
        Material("acero", 60.5, 7854.0, 434.0),
        Material("acero inoxidable", 14.9, 7900.0, 477.0),
        Material("vidrio", 1.4, 2500.0, 750.0),
        Material("ladrillo", 0.72, 1920.0, 835.0),
        Material("madera", 0.12, 510.0, 1380.0),
        Material("agua (quieta)", 0.613, 997.0, 4179.0),
    )

    private class Integrada(
        val final: DoubleArray, val tiempos: DoubleArray, val perfiles: List<DoubleArray>, val medias: DoubleArray, val energia: DoubleArray,
        val calor: DoubleArray, val qIzq: DoubleArray, val qDer: DoubleArray, val contenido: Double,
    )

    private class NoDefinida(val error: ErrorNumerico) : ExcepcionLigera(null)
    private class SinConvergencia(val t: Double) : ExcepcionLigera(null)

    private fun desplazamiento(kelvin: Boolean) = if (kelvin) 0.0 else -CERO_ABSOLUTO_C

    fun resolver(problema: ProblemaCalorFisico, nx: Int, nt: Int, crankNicolson: Boolean = true, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SolucionCalorFisico> {
        val p = problema
        validar(p, nx, nt)?.let { return Resultado.fallo(it) }
        val off = desplazamiento(p.kelvin)
        val h = p.l / nx
        val dt = p.tFinal / nt
        val alfa = p.k / (p.rho * p.c)
        val r = alfa * dt / (h * h)
        val theta = if (crankNicolson) 0.5 else 1.0
        // temperaturas iniciales y fijas por encima del cero absoluto
        for (i in 0..nx) {
            val t0 = p.inicial(i * h)
            if (!t0.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(i * h, "la temperatura inicial no está definida (o no es finita) en x = ${i * h}"))
            if (t0 + off < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("temperatura inicial", "en x = ${i * h} está por debajo del cero absoluto"))
        }
        val avisos = ArrayList<Aviso>()
        if (crankNicolson && r > 1) avisos.add(Aviso(CodigoAviso.GENERAL, "Crank–Nicolson con r = α·Δt/Δx² = ${redondeo(r)} > 1 puede oscilar si la temperatura inicial tiene saltos o esquinas; el implícito no oscila."))
        val principal = try {
            integrar(p, nx, nt, theta, true, ctx)
        } catch (e: NoDefinida) {
            return Resultado.fallo(e.error)
        } catch (e: SinConvergencia) {
            return Resultado.fallo(ErrorNumerico.NoConverge(50, 50, "el Newton de la condición de radiación no converge en el paso que llega a t = ${e.t}: use más pasos de tiempo"))
        }
        var errorEst: ErrorEstimado? = null
        val factorT = if (crankNicolson) 2 else 4
        if ((2L * nx + 1) * nt * factorT <= MAX_TRABAJO) {
            try {
                val fina = integrar(p, 2 * nx, nt * factorT, theta, false, ctx)
                val d = (0..nx).maxOf { abs(principal.final[it] - fina.final[2 * it]) }
                val escala = principal.final.maxOf { abs(it + off) }
                errorEst = ErrorEstimado(d, if (escala > 0) d / escala else null, OrigenError.DIFERENCIA_ENTRE_MALLAS)
            } catch (_: NoDefinida) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo repetir con una malla más fina: no hay error estimado."))
            } catch (_: SinConvergencia) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "En la malla más fina el Newton de la radiación no converge: no hay error estimado."))
            }
        } else {
            avisos.add(Aviso(CodigoAviso.GENERAL, "La malla es demasiado grande para repetirla más fina: no hay error estimado."))
        }
        // la escala del balance incluye la energía térmica de la barra (Σ cap·|T|): es la que fija el redondeo de ΔE
        var escala = principal.contenido
        var residuo = 0.0
        for (j in principal.tiempos.indices) {
            escala = max(escala, max(abs(principal.energia[j]), abs(principal.calor[j])))
            residuo = max(residuo, abs(principal.energia[j] - principal.calor[j]))
        }
        val rel = if (escala > 0) residuo / escala else 0.0
        val x = DoubleArray(nx + 1) { it * h }
        val f = principal.final
        val q = DoubleArray(nx + 1) { i ->
            -p.k * when (i) {
                0 -> (-3 * f[0] + 4 * f[1] - f[2]) / (2 * h)
                nx -> (3 * f[nx] - 4 * f[nx - 1] + f[nx - 2]) / (2 * h)
                else -> (f[i + 1] - f[i - 1]) / (2 * h)
            }
        }
        return Resultado.exito(
            SolucionCalorFisico(x, principal.tiempos, principal.perfiles, f, q, principal.medias, principal.energia, principal.calor, principal.qIzq, principal.qDer, rel, escala, alfa, r, nt, errorEst?.absoluto, p.kelvin),
            CriterioParada.PasosFijos(nt.toLong()), MetodoId.FIS_CALOR_CONDUCCION,
            errorEstimado = errorEst, iteraciones = nt, avisos = avisos,
            comprobacion = Comprobacion("balance de energía: ΔE = calor entrado por los extremos y la fuente", rel < 1e-9, rel),
        )
    }

    private fun validar(p: ProblemaCalorFisico, nx: Int, nt: Int): ErrorNumerico? {
        if (!(p.l > 0 && p.l.isFinite())) return ErrorNumerico.ParametroInvalido("longitud L", "debe ser positiva")
        if (!(p.k > 0 && p.k.isFinite())) return ErrorNumerico.ParametroInvalido("conductividad k", "debe ser positiva")
        if (!(p.rho > 0 && p.rho.isFinite())) return ErrorNumerico.ParametroInvalido("densidad ρ", "debe ser positiva")
        if (!(p.c > 0 && p.c.isFinite())) return ErrorNumerico.ParametroInvalido("calor específico c", "debe ser positivo")
        if (!(p.tFinal > 0 && p.tFinal.isFinite())) return ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo")
        if (nx < 2 || nx > 100_000) return ErrorNumerico.ParametroInvalido("intervalos en x", "entre 2 y 100000 (es $nx)")
        if (nt < 1 || nt > 10_000_000) return ErrorNumerico.ParametroInvalido("pasos de tiempo", "entre 1 y 10⁷ (es $nt)")
        if ((nx + 1L) * nt > MAX_TRABAJO) return ErrorNumerico.ParametroInvalido("malla", "(intervalos + 1) × pasos no puede pasar de $MAX_TRABAJO")
        val off = desplazamiento(p.kelvin)
        for ((f, lado) in listOf(p.izquierda to "izquierdo", p.derecha to "derecho")) {
            if (!f.valor.isFinite() || !f.h.isFinite() || !f.tInf.isFinite()) return ErrorNumerico.ParametroInvalido("extremo $lado", "los datos deben ser finitos")
            when (f.tipo) {
                TipoFronteraTermica.TEMPERATURA -> if (f.valor + off < 0) return ErrorNumerico.ParametroInvalido("temperatura del extremo $lado", "está por debajo del cero absoluto")
                TipoFronteraTermica.CONVECCION, TipoFronteraTermica.RADIACION, TipoFronteraTermica.CONVECCION_RADIACION -> {
                    if (f.tInf + off < 0) return ErrorNumerico.ParametroInvalido("temperatura ambiente del extremo $lado", "está por debajo del cero absoluto")
                    if (f.tipo != TipoFronteraTermica.RADIACION && !(f.h >= 0)) return ErrorNumerico.ParametroInvalido("coeficiente h del extremo $lado", "debe ser ≥ 0")
                    if (f.tipo != TipoFronteraTermica.CONVECCION && !(f.emisividad in 0.0..1.0)) return ErrorNumerico.ParametroInvalido("emisividad del extremo $lado", "debe estar entre 0 y 1")
                }
                else -> Unit
            }
        }
        return null
    }

    /** El flujo que entra por un extremo libre (no TEMPERATURA) con temperatura [t], y su derivada respecto a t. */
    private fun entrada(f: FronteraTermica, t: Double, off: Double): Pair<Double, Double> = when (f.tipo) {
        TipoFronteraTermica.FLUJO -> f.valor to 0.0
        TipoFronteraTermica.AISLADO, TipoFronteraTermica.TEMPERATURA -> 0.0 to 0.0
        TipoFronteraTermica.CONVECCION -> f.h * (f.tInf - t) to -f.h
        TipoFronteraTermica.RADIACION, TipoFronteraTermica.CONVECCION_RADIACION -> {
            val ta = t + off
            val ti = f.tInf + off
            var q = f.emisividad * SIGMA * (ti * ti * ti * ti - ta * ta * ta * ta)
            var d = -4 * f.emisividad * SIGMA * ta * ta * ta
            if (f.tipo == TipoFronteraTermica.CONVECCION_RADIACION) { q += f.h * (f.tInf - t); d -= f.h }
            q to d
        }
    }

    private fun integrar(p: ProblemaCalorFisico, nx: Int, nt: Int, theta: Double, guardar: Boolean, ctx: ContextoCalculo): Integrada {
        val n = nx + 1
        val h = p.l / nx
        val dt = p.tFinal / nt
        val off = desplazamiento(p.kelvin)
        val g = p.k / h
        val w = DoubleArray(n) { if (it == 0 || it == nx) h / 2 else h }
        val cap = DoubleArray(n) { p.rho * p.c * w[it] }
        val fijaIzq = p.izquierda.tipo == TipoFronteraTermica.TEMPERATURA
        val fijaDer = p.derecha.tipo == TipoFronteraTermica.TEMPERATURA
        val noLineal = p.izquierda.tipo.name.startsWith("RAD") || p.derecha.tipo.name.startsWith("RAD") ||
            p.izquierda.tipo == TipoFronteraTermica.CONVECCION_RADIACION || p.derecha.tipo == TipoFronteraTermica.CONVECCION_RADIACION
        val x = DoubleArray(n) { it * h }
        var t = DoubleArray(n) { p.inicial(x[it]) }
        if (fijaIzq) t[0] = p.izquierda.valor
        if (fijaDer) t[nx] = p.derecha.valor
        val t0 = t.copyOf()
        val fuente = p.fuente
        fun q(i: Int, tiempo: Double): Double {
            if (fuente == null) return 0.0
            val v = fuente(x[i], tiempo)
            if (!v.isFinite()) throw NoDefinida(ErrorNumerico.FuncionNoDefinida(x[i], "la fuente no está definida (o no es finita) en x = ${x[i]}, t = $tiempo"))
            return v
        }
        /** La parte explícita: F_i(T) = conducción + w·q + flujo libre del extremo. */
        fun fExplicita(tt: DoubleArray, tiempo: Double, out: DoubleArray) {
            for (i in 0 until n) {
                var s = w[i] * q(i, tiempo)
                if (i > 0) s -= g * (tt[i] - tt[i - 1])
                if (i < nx) s += g * (tt[i + 1] - tt[i])
                out[i] = s
            }
            if (!fijaIzq) out[0] += entrada(p.izquierda, tt[0], off).first
            if (!fijaDer) out[nx] += entrada(p.derecha, tt[nx], off).first
        }
        val guardados = if (guardar) Edp.pasosGuardados(nt) else intArrayOf(0, nt)
        val m = guardados.size
        val tiempos = DoubleArray(m) { guardados[it] * dt }
        val perfiles = ArrayList<DoubleArray>(m)
        val medias = DoubleArray(m)
        val energia = DoubleArray(m)
        val calor = DoubleArray(m)
        val qIzq = DoubleArray(m)
        val qDer = DoubleArray(m)
        var acumulado = 0.0
        var flujoIzq = if (fijaIzq) 0.0 else entrada(p.izquierda, t[0], off).first
        var flujoDer = if (fijaDer) 0.0 else entrada(p.derecha, t[nx], off).first
        fun anotar(k: Int) {
            if (guardar) perfiles.add(t.copyOf())
            var e = 0.0
            var med = 0.0
            for (i in 0 until n) { e += cap[i] * (t[i] - t0[i]); med += w[i] * t[i] }
            medias[k] = med / p.l; energia[k] = e; calor[k] = acumulado; qIzq[k] = flujoIzq; qDer[k] = flujoDer
        }
        val fAnt = DoubleArray(n)
        val fNue = DoubleArray(n)
        val a = DoubleArray(n)
        val b = DoubleArray(n)
        val c = DoubleArray(n)
        val d = DoubleArray(n)
        val cp = DoubleArray(n)
        val tAnt = DoubleArray(n)
        var primerFijo = true
        anotar(0)
        var siguiente = 1
        for (k in 0 until nt) {
            if (k and 63 == 0) { ctx.punto(); ctx.progreso(k.toDouble() / nt, null) }
            val ta = k * dt
            val tb = if (k == nt - 1) p.tFinal else (k + 1) * dt
            System.arraycopy(t, 0, tAnt, 0, n)
            fExplicita(tAnt, ta, fAnt)
            val nuevo = tAnt.copyOf()
            // Newton: R_i = cap_i(T_i − T_iⁿ)/Δt − θ·F_i(T) − (1 − θ)·F_i(Tⁿ)
            var convergido = false
            for (it in 0 until 50) {
                fExplicita(nuevo, tb, fNue)
                var escalaT = 0.0
                for (i in 0 until n) {
                    a[i] = if (i > 0) -theta * g else 0.0
                    c[i] = if (i < nx) theta * -g else 0.0
                    b[i] = cap[i] / dt + theta * g * ((if (i > 0) 1 else 0) + (if (i < nx) 1 else 0))
                    d[i] = -(cap[i] * (nuevo[i] - tAnt[i]) / dt - theta * fNue[i] - (1 - theta) * fAnt[i])
                    escalaT = max(escalaT, abs(nuevo[i] + off))
                }
                if (!fijaIzq) b[0] -= theta * entrada(p.izquierda, nuevo[0], off).second
                if (!fijaDer) b[nx] -= theta * entrada(p.derecha, nuevo[nx], off).second
                if (fijaIzq) { a[0] = 0.0; b[0] = 1.0; c[0] = 0.0; d[0] = 0.0 }
                if (fijaDer) { a[nx] = 0.0; b[nx] = 1.0; c[nx] = 0.0; d[nx] = 0.0 }
                Edp.thomas(a, b, c, d, cp)
                var mayor = 0.0
                for (i in 0 until n) { nuevo[i] += d[i]; mayor = max(mayor, abs(d[i])) }
                if (!noLineal) { convergido = true; break }
                for (i in listOf(0, nx)) if (nuevo[i] + off < 0) throw SinConvergencia(tb)
                if (mayor <= 1e-14 * max(escalaT, 1.0)) { convergido = true; break }
            }
            if (!convergido) throw SinConvergencia(tb)
            if (!nuevo.all { it.isFinite() }) throw SinConvergencia(tb)
            fExplicita(nuevo, tb, fNue)
            // calor que entra en el paso: fuente + extremos libres con los pesos θ; un extremo fijo, por el balance de su media celda
            var paso = 0.0
            for (i in 0 until n) paso += dt * w[i] * (theta * q(i, tb) + (1 - theta) * q(i, ta))
            fun libre(f: FronteraTermica, i: Int) = dt * (theta * entrada(f, nuevo[i], off).first + (1 - theta) * entrada(f, tAnt[i], off).first)
            fun fijo(i: Int): Double {
                // cap·ΔT = Δt·[θ·F(Tⁿ⁺¹) + (1 − θ)·F(Tⁿ)] + entrada  (F sin el término del extremo)
                return cap[i] * (nuevo[i] - tAnt[i]) - dt * (theta * fNue[i] + (1 - theta) * fAnt[i])
            }
            val eIzq = if (fijaIzq) fijo(0) else libre(p.izquierda, 0)
            val eDer = if (fijaDer) fijo(nx) else libre(p.derecha, nx)
            paso += eIzq + eDer
            acumulado += paso
            flujoIzq = if (fijaIzq) eIzq / dt else entrada(p.izquierda, nuevo[0], off).first
            flujoDer = if (fijaDer) eDer / dt else entrada(p.derecha, nuevo[nx], off).first
            if (primerFijo) {
                // en t = 0 el flujo de un extremo fijo es el del primer paso
                if (fijaIzq) qIzq[0] = flujoIzq
                if (fijaDer) qDer[0] = flujoDer
                primerFijo = false
            }
            t = nuevo
            while (siguiente < m && guardados[siguiente] == k + 1) { anotar(siguiente); siguiente++ }
        }
        var contenido = 0.0
        for (i in 0 until n) contenido += cap[i] * max(abs(t0[i]), abs(t[i]))
        return Integrada(t, tiempos, perfiles, medias, energia, calor, qIzq, qDer, contenido)
    }

    private fun redondeo(v: Double): String = if (abs(v) >= 0.01 && abs(v) < 1e5) "%.3g".formatearRaiz(v) else "%.3e".formatearRaiz(v)
}
