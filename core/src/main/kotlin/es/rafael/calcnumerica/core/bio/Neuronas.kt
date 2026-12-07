package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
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
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.SchurReal
import es.rafael.calcnumerica.core.ode.CampoEdo
import es.rafael.calcnumerica.core.ode.FuncionEvento
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

enum class ModeloNeurona { HODGKIN_HUXLEY, FITZHUGH_NAGUMO }

/** Una simulación: los estados en el tiempo (V y las compuertas, o v y w), los instantes de los potenciales de acción y su frecuencia. */
class SimulacionNeurona internal constructor(
    val modelo: ModeloNeurona,
    val corriente: Double,
    val t: DoubleArray,
    val estados: List<DoubleArray>,
    val nombres: List<String>,
    val disparos: DoubleArray,
    /** Disparos por segundo (HH, t en ms) o por unidad de tiempo (FHN) en la segunda mitad, por el intervalo medio entre disparos. */
    val frecuencia: Double,
    val pico: Double?,
    val reposo: DoubleArray?,
    val reposoEstable: Boolean?,
) : ConSalidas {
    val v: DoubleArray get() = estados[0]

    override fun salidas(): List<Salida> = buildList {
        // en un orden fijo: el pico va al final porque solo existe si hubo algún disparo
        add(Salida("disparos", Valor.Escalar(disparos.size.toDouble())))
        add(Salida("frecuencia", Valor.Escalar(frecuencia)))
        reposo?.let { add(Salida("equilibrio", Valor.Vector(it))) }
        add(Salida("trayectoria", Valor.Tabla(listOf("t") + nombres, t.indices.map { k -> doubleArrayOf(t[k]) + DoubleArray(estados.size) { estados[it][k] } })))
        pico?.let { add(Salida("pico del primer potencial de acción", Valor.Escalar(it))) }
    }
}

/** La curva frecuencia-corriente y, para cada I, el equilibrio y la mayor parte real de sus valores propios; [hopf]: el I donde cruza 0. */
class CurvaFI internal constructor(
    val modelo: ModeloNeurona,
    val corrientes: DoubleArray,
    val frecuencias: DoubleArray,
    val vEquilibrio: DoubleArray,
    val parteReal: DoubleArray,
    val hopf: Double?,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        hopf?.let { add(Salida("I de la bifurcación de Hopf", Valor.Escalar(it))) }
        add(Salida("curva f–I", Valor.Tabla(listOf("I", "frecuencia", "V del equilibrio", "máx Re λ"), corrientes.indices.map { doubleArrayOf(corrientes[it], frecuencias[it], vEquilibrio[it], parteReal[it]) })))
    }
}

/**
 * **Neuronas excitables** (fase 26H, PB05):
 * - **Hodgkin–Huxley** (*J. Physiol.* 117, 1952), en la convención moderna (reposo en −65 mV; Ermentrout y Terman, *Mathematical Foundations of
 *   Neuroscience*, 2010, cap. 1): C·V′ = I − ḡ_Na·m³h(V − E_Na) − ḡ_K·n⁴(V − E_K) − ḡ_L(V − E_L), x′ = α_x(V)(1 − x) − β_x(V)·x para m, h, n;
 *   C = 1 µF/cm², ḡ = 120, 36 y 0,3 mS/cm², E = 50, −77 y −54,387 mV; t en ms e I en µA/cm².
 * - **FitzHugh–Nagumo** (FitzHugh, *Biophys. J.* 1, 1961): v′ = v − v³/3 − w + I, w′ = ε(v + a − b·w), con a = 0,7, b = 0,8 y ε = 0,08.
 * - La integración, con Dormand-Prince adaptativo (10A, rtol 1e-8: con estos parámetros el sistema no es rígido; si lo fuera, el detector de
 *   la 10B lo avisa); los potenciales de acción, como eventos V = umbral subiendo (TOMS 748 sobre la salida densa).
 * - Equilibrios: en HH, las compuertas en su valor estacionario x∞(V) y la corriente total, una ecuación en V resuelta por bisección; en FHN, la
 *   cúbica. Su estabilidad, por los valores propios del jacobiano (diferencias centradas; Schur, 6C); el **Hopf**, donde la mayor parte real
 *   cruza 0 (bisección sobre I). En FHN coincide con la fórmula cerrada traza = 1 − v² − εb = 0.
 */
object Neuronas {
    const val C = 1.0
    const val G_NA = 120.0
    const val G_K = 36.0
    const val G_L = 0.3
    const val E_NA = 50.0
    const val E_K = -77.0
    const val E_L = -54.387
    const val A_FHN = 0.7
    const val B_FHN = 0.8
    const val EPS_FHN = 0.08
    const val MAX_PUNTOS = 200

    /** x/(1 − e^(−x)), con el límite 1 en x = 0 (las tasas α_n y α_m tienen ahí una singularidad evitable). */
    private fun x1mexp(x: Double): Double = if (abs(x) < 1e-9) 1 + x / 2 else x / -Math.expm1(-x)

    /**
     * Las tasas se evalúan con V acotado a [−300, 300] mV: fuera de ahí ya están saturadas o son exponenciales que desbordarían en un paso de
     * prueba del integrador (que luego se rechaza por su error); en el rango fisiológico no cambian nada.
     */
    private fun acotar(v: Double) = v.coerceIn(-300.0, 300.0)

    fun alfaN(v: Double) = 0.1 * x1mexp((acotar(v) + 55) / 10)
    fun betaN(v: Double) = 0.125 * exp(-(acotar(v) + 65) / 80)
    fun alfaM(v: Double) = 1.0 * x1mexp((acotar(v) + 40) / 10)
    fun betaM(v: Double) = 4 * exp(-(acotar(v) + 65) / 18)
    fun alfaH(v: Double) = 0.07 * exp(-(acotar(v) + 65) / 20)
    fun betaH(v: Double) = 1 / (1 + exp(-(acotar(v) + 35) / 10))

    private fun inf(a: Double, b: Double) = a / (a + b)

    /** El campo de HH en (V, m, h, n). */
    fun campoHH(i: Double, y: DoubleArray, d: DoubleArray) {
        val v = y[0]
        val m = y[1]
        val h = y[2]
        val n = y[3]
        d[0] = (i - G_NA * m * m * m * h * (v - E_NA) - G_K * n * n * n * n * (v - E_K) - G_L * (v - E_L)) / C
        d[1] = alfaM(v) * (1 - m) - betaM(v) * m
        d[2] = alfaH(v) * (1 - h) - betaH(v) * h
        d[3] = alfaN(v) * (1 - n) - betaN(v) * n
    }

    fun campoFHN(i: Double, y: DoubleArray, d: DoubleArray) {
        d[0] = y[0] - y[0] * y[0] * y[0] / 3 - y[1] + i
        d[1] = EPS_FHN * (y[0] + A_FHN - B_FHN * y[1])
    }

    private fun dimension(m: ModeloNeurona) = if (m == ModeloNeurona.HODGKIN_HUXLEY) 4 else 2

    private fun campo(m: ModeloNeurona, i: Double, y: DoubleArray, d: DoubleArray) = if (m == ModeloNeurona.HODGKIN_HUXLEY) campoHH(i, y, d) else campoFHN(i, y, d)

    /**
     * El equilibrio para la corriente [i]: en HH, la única raíz de I_total(V) = I con las compuertas estacionarias (es monótona en el rango
     * fisiológico); en FHN, la raíz real de la cúbica v − v³/3 − (v + a)/b + I = 0 (única con estos parámetros).
     */
    fun equilibrio(m: ModeloNeurona, i: Double): DoubleArray {
        val g: (Double) -> Double = if (m == ModeloNeurona.HODGKIN_HUXLEY) { v ->
            val mi = inf(alfaM(v), betaM(v))
            val hi = inf(alfaH(v), betaH(v))
            val ni = inf(alfaN(v), betaN(v))
            i - G_NA * mi * mi * mi * hi * (v - E_NA) - G_K * ni * ni * ni * ni * (v - E_K) - G_L * (v - E_L)
        } else { v -> v - v * v * v / 3 - (v + A_FHN) / B_FHN + i }
        var a = if (m == ModeloNeurona.HODGKIN_HUXLEY) -100.0 else -10.0
        var b = if (m == ModeloNeurona.HODGKIN_HUXLEY) 60.0 else 10.0
        var ga = g(a)
        repeat(200) {
            val c = 0.5 * (a + b)
            val gc = g(c)
            if (gc == 0.0) { a = c; b = c } else if (ga * gc < 0) b = c else { a = c; ga = gc }
        }
        val v = 0.5 * (a + b)
        return if (m == ModeloNeurona.HODGKIN_HUXLEY) doubleArrayOf(v, inf(alfaM(v), betaM(v)), inf(alfaH(v), betaH(v)), inf(alfaN(v), betaN(v))) else doubleArrayOf(v, (v + A_FHN) / B_FHN)
    }

    /** La mayor parte real de los valores propios del jacobiano (diferencias centradas) en [y]. */
    fun maxParteReal(m: ModeloNeurona, i: Double, y: DoubleArray, ctx: ContextoCalculo): Double {
        val n = y.size
        val j = DoubleArray(n * n)
        val dp = DoubleArray(n)
        val dm = DoubleArray(n)
        for (k in 0 until n) {
            val h = 1e-6 * max(1.0, abs(y[k]))
            val yp = y.copyOf().also { it[k] += h }
            val ym = y.copyOf().also { it[k] -= h }
            campo(m, i, yp, dp)
            campo(m, i, ym, dm)
            for (r in 0 until n) j[r * n + k] = (dp[r] - dm[r]) / (2 * h)
        }
        val s = SchurReal.factorizar(Valor.Matriz(n, n, j), ctx) as? Resultado.Exito ?: return Double.NaN
        val vals = s.valor.valores
        return (0 until vals.tamano).maxOf { vals.re(it) }
    }

    /** En FHN, la corriente del Hopf de la rama inferior por la fórmula cerrada: v* = −√(1 − εb), I = (v* + a)/b − v* + v*³/3. */
    fun hopfFhnCerrado(): Double {
        val v = -sqrt(1 - EPS_FHN * B_FHN)
        return (v + A_FHN) / B_FHN - v + v * v * v / 3
    }

    private fun validar(m: ModeloNeurona, i: Double, tFinal: Double): ErrorNumerico? = when {
        !i.isFinite() -> ErrorNumerico.ParametroInvalido("I", "la corriente debe ser un número finito")
        abs(i) > (if (m == ModeloNeurona.HODGKIN_HUXLEY) 1000.0 else 100.0) -> ErrorNumerico.ParametroInvalido("I", "fuera del rango del modelo (|I| ≤ ${if (m == ModeloNeurona.HODGKIN_HUXLEY) 1000 else 100})")
        !(tFinal > 0) || !tFinal.isFinite() -> ErrorNumerico.ParametroInvalido("tiempo", "debe ser positivo")
        tFinal > (if (m == ModeloNeurona.HODGKIN_HUXLEY) 20_000.0 else 100_000.0) -> ErrorNumerico.ParametroInvalido("tiempo", "demasiado largo para este modelo")
        else -> null
    }

    /**
     * Simula [m] con la corriente [i] durante [tFinal] desde el reposo con I = 0 (o desde [y0]); el umbral de los disparos es 0 mV en HH y v = 1
     * en FHN.
     */
    fun simular(m: ModeloNeurona, i: Double, tFinal: Double, y0: DoubleArray? = null, puntos: Int = 2001, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionNeurona> {
        validar(m, i, tFinal)?.let { return Resultado.fallo(it) }
        val n = dimension(m)
        if (y0 != null && (y0.size != n || y0.any { !it.isFinite() })) return Resultado.fallo(ErrorNumerico.ParametroInvalido("estado inicial", "$n números finitos"))
        val inicio = y0 ?: equilibrio(m, 0.0)
        val nombres = if (m == ModeloNeurona.HODGKIN_HUXLEY) listOf("V", "m", "h", "n") else listOf("v", "w")
        val umbral = if (m == ModeloNeurona.HODGKIN_HUXLEY) 0.0 else 1.0
        val sistema = SistemaEdo(nombres, autonomo = true, campo = CampoEdo { _, y, d -> campo(m, i, y, d) })
        val r = Integrador.resolver(
            MetodoId.EDO_RK45, sistema, 0.0, tFinal, inicio,
            OpcionesEdo(rtol = 1e-8, comprobar = false, puntosSalida = puntos, evento = FuncionEvento { _, y -> y[0] - umbral }), ctx,
        )
        val sol = when (r) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return Resultado.fallo(r.error)
        }
        // solo los cruces hacia arriba
        val d = DoubleArray(n)
        val disparos = sol.eventos.filter { e -> campo(m, i, e.y, d); d[0] > 0 }.map { it.t }.toDoubleArray()
        val ys = sol.y
        val estados = List(n) { k -> DoubleArray(ys.size) { ys[it][k] } }
        val ts = sol.t
        // frecuencia en la segunda mitad (régimen permanente)
        // por los intervalos entre disparos de la segunda mitad (con uno solo, por el recuento)
        val mitad = tFinal / 2
        val enMitad = disparos.filter { it >= mitad }
        val escalaT = if (m == ModeloNeurona.HODGKIN_HUXLEY) 1000.0 else 1.0
        val frecuencia = when {
            enMitad.size >= 2 -> (enMitad.size - 1) / (enMitad.last() - enMitad.first()) * escalaT
            else -> enMitad.size / (tFinal - mitad) * escalaT
        }
        // pico del primer potencial de acción: el máximo de V en el tramo siguiente al primer cruce
        val pico = disparos.firstOrNull()?.let { t0 -> ts.indices.filter { ts[it] >= t0 && ts[it] <= t0 + (if (m == ModeloNeurona.HODGKIN_HUXLEY) 3.0 else 10.0) }.maxOfOrNull { estados[0][it] } }
        val eq = equilibrio(m, i)
        val re = maxParteReal(m, i, eq, ctx)
        val avisos = ArrayList<Aviso>()
        if (sol.pasosRechazados > sol.pasosAceptados) avisos.add(Aviso(CodigoAviso.RIGIDEZ, "Muchos pasos rechazados: el sistema es rígido a esta corriente."))
        // comprobación: el equilibrio anula el campo
        campo(m, i, eq, d)
        val res = d.maxOf { abs(it) }
        return Resultado.exito(
            SimulacionNeurona(m, i, ts, estados, nombres, disparos, frecuencia, pico, eq, re < 0),
            CriterioParada.MetodoDirecto, if (m == ModeloNeurona.HODGKIN_HUXLEY) MetodoId.BIO_NEURONA_HH else MetodoId.BIO_NEURONA_FHN,
            iteraciones = sol.pasosAceptados.toInt().coerceAtLeast(0),
            avisos = avisos,
            comprobacion = Comprobacion("el equilibrio anula el campo (|f| ≤ 1e-9)", res <= 1e-9, res),
        )
    }

    /**
     * La curva f–I de [m] en [iMin, iMax] con [puntos] corrientes (cada una, [tFinal] desde el reposo) y la estabilidad del equilibrio; el Hopf
     * por bisección sobre la mayor parte real entre los dos puntos de la malla donde cambia de signo.
     */
    fun barrido(m: ModeloNeurona, iMin: Double, iMax: Double, puntos: Int, tFinal: Double, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<CurvaFI> {
        validar(m, iMin, tFinal)?.let { return Resultado.fallo(it) }
        validar(m, iMax, tFinal)?.let { return Resultado.fallo(it) }
        if (!(iMax > iMin)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("I", "I mín < I máx"))
        if (puntos !in 2..MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 2 y $MAX_PUNTOS"))
        val cs = DoubleArray(puntos) { iMin + (iMax - iMin) * it / (puntos - 1) }
        val fs = DoubleArray(puntos)
        val ve = DoubleArray(puntos)
        val re = DoubleArray(puntos)
        for (k in cs.indices) {
            ctx.punto()
            ctx.progreso(k.toDouble() / puntos, null)
            val s = simular(m, cs[k], tFinal, null, 201, ctx)
            fs[k] = (s as? Resultado.Exito)?.valor?.frecuencia ?: return Resultado.fallo((s as Resultado.Fallo).error)
            val eq = equilibrio(m, cs[k])
            ve[k] = eq[0]
            re[k] = maxParteReal(m, cs[k], eq, ctx)
        }
        var hopf: Double? = null
        for (k in 0 until puntos - 1) {
            if (re[k] < 0 && re[k + 1] > 0 || re[k] > 0 && re[k + 1] < 0) {
                var a = cs[k]
                var b = cs[k + 1]
                val sa = re[k] < 0
                repeat(60) {
                    val c = 0.5 * (a + b)
                    val rc = maxParteReal(m, c, equilibrio(m, c), ctx)
                    if ((rc < 0) == sa) a = c else b = c
                }
                hopf = 0.5 * (a + b)
                break
            }
        }
        val avisos = ArrayList<Aviso>()
        if (hopf == null) avisos.add(Aviso(CodigoAviso.GENERAL, "El equilibrio no cambia de estabilidad en este intervalo de corrientes: no hay bifurcación de Hopf en él."))
        val comp = if (m == ModeloNeurona.FITZHUGH_NAGUMO && hopf != null) {
            val d = abs(hopf - hopfFhnCerrado())
            Comprobacion("el Hopf coincide con la fórmula cerrada traza = 0 (a 1e-9)", d <= 1e-9, d)
        } else null
        return Resultado.exito(
            CurvaFI(m, cs, fs, ve, re, hopf), CriterioParada.MetodoDirecto,
            if (m == ModeloNeurona.HODGKIN_HUXLEY) MetodoId.BIO_NEURONA_HH else MetodoId.BIO_NEURONA_FHN,
            avisos = avisos, comprobacion = comp,
        )
    }
}
