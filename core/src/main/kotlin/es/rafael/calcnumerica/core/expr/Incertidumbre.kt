package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Fuente
import es.rafael.calcnumerica.core.common.ResumenMonteCarlo
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.units.UnidadLeida
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.truncate

/** Fase 19G: `mc(expr[, n])` en el lenguaje (sus argumentos no se evalúan antes: el evaluador la trata aparte). */
internal object FuncionesIncertidumbre {
    val NOMBRES: Set<String> = setOf("mc")

    const val MOTIVO_NO_COMPILABLE = "«mc» (Monte Carlo de un valor con incertidumbre) es de la calculadora: no vale en gráficas ni en métodos"

    fun anadir(m: MutableMap<String, Funcion>) {
        m["mc"] = Funcion("mc", 1, 2) { _, p, _ -> falla(p, MOTIVO_NO_COMPILABLE) }
    }
}

/**
 * **Propagación de incertidumbres a primer orden** (fase 19G; JCGM 100:2008, la «GUM», §5.1.2), con números duales: cada [Valor.Incierto] lleva
 * su valor y sus derivadas respecto a CADA entrada independiente; una operación calcula el valor como siempre (con unidades si las hay, en SI) y
 * las derivadas por la regla de la cadena. Como las entradas se identifican, las dependencias se siguen solas: x − x = 0 ± 0 y x·x = x². Las
 * derivadas de las funciones del lenguaje son las analíticas (tabla) salvo las especiales (Γ, erf, Bessel…), que se derivan con diferencias
 * centradas de 5 puntos (error ≈ 1e-12 relativo, de sobra para dar la incertidumbre con 2 cifras).
 */
internal object Incertidumbre {
    /** Funciones de enteros: no tienen derivada con sentido. */
    private val DE_ENTEROS = setOf("fact", "nCr", "nPr") + FuncionesEnteras.NOMBRES

    private fun real(v: Valor) = v is Valor.Escalar || v is Valor.Magnitud

    fun central(v: Valor): Valor = (v as? Valor.Incierto)?.central ?: v

    /** El valor SI de un número o una magnitud. */
    fun si(v: Valor): Double = when (v) {
        is Valor.Escalar -> v.valor
        is Valor.Magnitud -> v.valor
        is Valor.Incierto -> v.valorSI
        else -> throw IllegalArgumentException("no es real: $v")
    }

    /** Una magnitud sin dimensiones pasa a número (un ángulo, en la unidad del modo vigente), y sus derivadas con ella. */
    fun normalizar(v: Valor, modo: ModoAngulo): Valor {
        if (v !is Valor.Incierto) return Magnitudes.normalizar(v, modo)
        val c = v.central
        if (c !is Valor.Magnitud || !c.dimension.esAdimensional) return v
        val k = if (c.angulo && modo == ModoAngulo.GRADOS) GRADOS_POR_RADIAN else 1.0
        return Valor.Incierto(Valor.Escalar(c.valor * k), v.fuentes, DoubleArray(v.fuentes.size) { v.derivada(it) * k })
    }

    /** `a ± u`: una entrada nueva [id]. Con unidad, la incertidumbre sin unidad está en la de [a]; con unidad, debe ser de su dimensión. */
    fun literal(a: Valor, u: Valor, pos: Int, id: Long): Valor.Incierto {
        if (a is Valor.Incierto) falla(pos, "el valor ya tiene incertidumbre: «±» solo se aplica a un número sin ella")
        if (u is Valor.Incierto) falla(pos, "la incertidumbre debe ser un número sin incertidumbre")
        val (central, valorFuente, factor, incert) = when (a) {
            is Valor.Escalar -> {
                if (u is Valor.Magnitud && !u.dimension.esAdimensional) {
                    falla(pos, "la incertidumbre tiene unidades y el valor no: escribe la unidad tras el paréntesis, como (9.81±0.02){m/s^2}")
                }
                val uu = (Magnitudes.normalizar(u, ModoAngulo.RADIANES) as? Valor.Escalar)?.valor
                    ?: falla(pos, "la incertidumbre debe ser un número real, no ${Tipos.nombre(u)}")
                Cuatro(Valor.Escalar(a.valor), a.valor, 1.0, uu)
            }
            is Valor.Magnitud -> {
                val f = a.unidad?.factor ?: 1.0
                val uu = when (u) {
                    is Valor.Escalar -> u.valor
                    is Valor.Magnitud -> {
                        if (u.dimension != a.dimension) falla(pos, "dimensiones distintas: la incertidumbre debe tener las mismas unidades que el valor (${Magnitudes.texto(a)})")
                        if (u.afin) falla(pos, "una incertidumbre de temperatura es una diferencia: escríbela en K o en Δ${u.unidad?.texto}")
                        u.valor / f
                    }
                    else -> falla(pos, "la incertidumbre debe ser un número real, no ${Tipos.nombre(u)}")
                }
                Cuatro(a, a.enSuUnidad, f, uu)
            }
            else -> falla(pos, "solo un número real o una magnitud con unidad pueden llevar incertidumbre, no ${Tipos.nombre(a)}")
        }
        if (incert.isNaN() || incert < 0) falla(pos, "la incertidumbre no puede ser negativa")
        if (!incert.isFinite()) falla(pos, "la incertidumbre debe ser un número finito")
        return Valor.Incierto(central, listOf(Fuente(id, valorFuente, incert)), doubleArrayOf(factor))
    }

    private data class Cuatro(val central: Valor, val valor: Double, val factor: Double, val u: Double)

    /**
     * El resultado [r] (ya calculado con los valores centrales) con las derivadas de cada operando por la regla de la cadena: [partes] son (operando,
     * ∂r/∂operando en SI). Si una derivada no es finita, la aproximación lineal no vale y es un error.
     */
    fun combinar(r: Valor, partes: List<Pair<Valor, Double>>, pos: Int, que: String): Valor {
        if (!real(r)) falla(pos, "«$que» de un valor con incertidumbre debe dar un número real (da ${Tipos.nombre(r)})")
        val central = if (r is Valor.Escalar) Valor.Escalar(r.valor) else r
        val indice = LinkedHashMap<Long, Int>()
        val fuentes = ArrayList<Fuente>()
        val derivadas = ArrayList<Double>()
        for ((v, k) in partes) {
            if (v !is Valor.Incierto) continue
            for (i in v.fuentes.indices) {
                val f = v.fuentes[i]
                val d = if (v.derivada(i) == 0.0) 0.0 else k * v.derivada(i)
                if (!d.isFinite()) {
                    falla(pos, "«$que» tiene derivada infinita en ese punto: la propagación lineal de la incertidumbre no vale (prueba con valores de la entrada más lejos de ahí)")
                }
                val j = indice[f.id]
                if (j == null) {
                    indice[f.id] = fuentes.size
                    fuentes.add(f)
                    derivadas.add(d)
                } else {
                    derivadas[j] = derivadas[j] + d
                }
            }
        }
        return Valor.Incierto(central, fuentes, derivadas.toDoubleArray())
    }

    private fun comprobarReales(args: List<Valor>, pos: Int, que: String) {
        for (c in args) if (!real(c)) falla(pos, "no se puede $que un valor con incertidumbre con ${Tipos.nombre(c)}")
    }

    /** a op b con alguno incierto: el valor con la aritmética de siempre (también la de las magnitudes) y las derivadas parciales. */
    fun operar(op: OpBinario, a0: Valor, b0: Valor, pos: Int, modo: ModoAngulo): Valor {
        val a = normalizar(a0, modo)
        val b = normalizar(b0, modo)
        val ca = central(a)
        val cb = central(b)
        comprobarReales(listOf(ca, cb), pos, "operar")
        val r = Magnitudes.aplicar(op, ca, cb, pos, modo) ?: Operaciones.aplicar(op, ca, cb, pos)
        if (!real(r)) falla(pos, "el resultado no es un número real: los valores con incertidumbre solo admiten resultados reales")
        val x = si(ca)
        val y = si(cb)
        val rv = si(r)
        val dx: Double
        val dy: Double
        when (op) {
            OpBinario.SUMA -> { dx = 1.0; dy = 1.0 }
            OpBinario.RESTA -> { dx = 1.0; dy = -1.0 }
            OpBinario.MULT -> { dx = y; dy = x }
            OpBinario.DIV -> { dx = 1 / y; dy = -rv / y }
            OpBinario.POT -> {
                dx = if (a !is Valor.Incierto || y == 0.0) 0.0 else y * Math.pow(x, y - 1)
                dy = if (b !is Valor.Incierto) 0.0 else derivadaExponente(x, y, rv, ca, pos)
            }
        }
        return combinar(r, listOf(a to dx, b to dy), pos, op.simbolo)
    }

    /** ∂(xʸ)/∂y = xʸ·ln x: solo con base positiva (o nula con y > 0). */
    private fun derivadaExponente(x: Double, y: Double, rv: Double, base: Valor, pos: Int): Double {
        if (base is Valor.Magnitud) falla(pos, "el exponente de una magnitud con unidades no puede tener incertidumbre")
        return when {
            x > 0 -> rv * ln(x)
            x == 0.0 && y > 0 -> 0.0
            else -> falla(pos, "si el exponente tiene incertidumbre, la base debe ser positiva")
        }
    }

    fun signo(negar: Boolean, v: Valor.Incierto, pos: Int): Valor {
        if (!negar) return v
        val c = v.central
        val r = if (c is Valor.Magnitud) Magnitudes.signo(true, c, pos) else Valor.Escalar(-(c as Valor.Escalar).valor)
        return combinar(r, listOf(v to -1.0), pos, "−")
    }

    fun porcentaje(v: Valor.Incierto, pos: Int): Valor {
        val c = v.central
        val r = if (c is Valor.Magnitud) Magnitudes.porcentaje(c, pos) else Valor.Escalar((c as Valor.Escalar).valor / 100.0)
        return combinar(r, listOf(v to 0.01), pos, "%")
    }

    /** `(x±u){unidad}`: el SI es (x + desplazamiento)·factor, así que la derivada se multiplica por el factor. */
    fun conUnidad(v: Valor.Incierto, u: UnidadLeida, pos: Int): Valor =
        combinar(Magnitudes.literal(v.central, u, pos), listOf(v to u.factor), pos, "{${u.texto}}")

    /** `v → {unidad}`: una magnitud conserva su SI; un número suelto que pasa a ángulo se multiplica por los radianes de la unidad del modo. */
    fun convertir(v: Valor.Incierto, u: UnidadLeida, pos: Int, modo: ModoAngulo): Valor {
        val r = Magnitudes.convertir(v.central, u, pos, modo)
        val k = if (v.central is Valor.Escalar && u.angulo && modo == ModoAngulo.GRADOS) RADIANES_POR_GRADO else 1.0
        return combinar(r, listOf(v to k), pos, "→")
    }

    /** Una función integrada con algún argumento incierto: el valor con los centrales y la derivada parcial respecto a cada argumento incierto. */
    fun funcion(nombre: String, f: Funcion, args: List<Valor>, pos: Int, aj: Ajustes): Valor {
        val centrales = args.map { central(it) }
        comprobarReales(centrales, pos, "usar en «$nombre»")
        if (nombre in DE_ENTEROS) falla(pos, "«$nombre» solo tiene sentido con números enteros: no admite valores con incertidumbre")
        if (nombre in FuncionesComaFlotante.NOMBRES) falla(pos, "«$nombre» habla del double guardado, no de un valor con incertidumbre: aplícala a su valor central") // fase 21D
        val r = evaluarCentral(nombre, f, centrales, pos, aj)
        if (!real(r)) falla(pos, "«$nombre» de un valor con incertidumbre debe dar un número real (da ${Tipos.nombre(r)})")
        val xs = DoubleArray(centrales.size) { si(centrales[it]) }
        val rv = si(r)
        val partes = args.indices.filter { args[it] is Valor.Incierto }.map { j -> args[j] to derivada(nombre, j, xs, rv, f, centrales, pos, aj) }
        return combinar(r, partes, pos, nombre)
    }

    private fun evaluarCentral(nombre: String, f: Funcion, centrales: List<Valor>, pos: Int, aj: Ajustes): Valor =
        if (centrales.any { it is Valor.Magnitud }) Magnitudes.funcion(nombre, centrales, pos) else f.cuerpo(centrales, pos, aj)

    /** ∂f/∂xⱼ en los valores [xs] (SI), con [rv] = f(xs). Las trigonométricas en grados llevan el factor de la regla de la cadena. */
    private fun derivada(nombre: String, j: Int, xs: DoubleArray, rv: Double, f: Funcion, centrales: List<Valor>, pos: Int, aj: Ajustes): Double {
        val grados = aj.modoAngulo == ModoAngulo.GRADOS
        val kIn = if (grados) RADIANES_POR_GRADO else 1.0
        val kOut = if (grados) GRADOS_POR_RADIAN else 1.0
        val x = xs[0]
        return when (nombre) {
            "sin" -> cos(x * kIn) * kIn
            "cos" -> -sin(x * kIn) * kIn
            "tan" -> cos(x * kIn).let { kIn / (it * it) }
            "asin" -> kOut / sqrt(1 - x * x)
            "acos" -> -kOut / sqrt(1 - x * x)
            "atan" -> kOut / (1 + x * x)
            "atan2" -> {
                val d = xs[0] * xs[0] + xs[1] * xs[1]
                if (j == 0) kOut * xs[1] / d else -kOut * xs[0] / d
            }
            "sinh" -> cosh(x)
            "cosh" -> sinh(x)
            "tanh" -> 1 - rv * rv
            "asinh" -> 1 / sqrt(x * x + 1)
            "acosh" -> 1 / sqrt(x * x - 1)
            "atanh" -> 1 / (1 - x * x)
            "exp" -> rv
            "ln" -> 1 / x
            "log" -> when {
                xs.size == 1 -> 1 / (x * ln(10.0))
                j == 0 -> 1 / (x * ln(xs[1]))
                else -> ln(xs[1]).let { lb -> -ln(x) / (xs[1] * lb * lb) }
            }
            "log2" -> 1 / (x * ln(2.0))
            "sqrt" -> 1 / (2 * rv)
            "cbrt" -> 1 / (3 * rv * rv)
            "root" -> if (j == 0) rv / (xs[1] * x) else -rv * ln(abs(x)) / (xs[1] * xs[1])
            "pow" -> if (j == 0) (if (xs[1] == 0.0) 0.0 else xs[1] * Math.pow(x, xs[1] - 1)) else derivadaExponente(x, xs[1], rv, centrales[0], pos)
            "abs" -> Math.signum(x)
            "sign", "floor", "ceil", "trunc", "round" -> 0.0
            "deg" -> GRADOS_POR_RADIAN
            "rad" -> RADIANES_POR_GRADO
            "hypot" -> xs[j] / rv
            "min", "max" -> if (j == xs.indexOfFirst { it == rv }) 1.0 else 0.0
            "mod" -> if (j == 0) 1.0 else -floor(xs[0] / xs[1])
            "rem" -> if (j == 0) 1.0 else -truncate(xs[0] / xs[1])
            "re", "conj" -> 1.0
            "im", "arg" -> 0.0
            else -> numerica(nombre, j, xs, f, centrales, pos, aj)
        }
    }

    /**
     * ∂f/∂xⱼ por diferencias centradas de 5 puntos, (−f(x+2h) + 8f(x+h) − 8f(x−h) + f(x−2h))/12h, con h = ε^(1/5)·máx(|x|, 1e-300): error
     * O(h⁴) + O(ε/h) ≈ 1e-12 relativo. Si f no está definida alrededor, es un error.
     */
    private fun numerica(nombre: String, j: Int, xs: DoubleArray, f: Funcion, centrales: List<Valor>, pos: Int, aj: Ajustes): Double {
        val x = xs[j]
        val h = 7e-4 * maxOf(abs(x), 1e-300)
        fun g(t: Double): Double {
            val args = centrales.toMutableList()
            args[j] = Valor.Escalar(t)
            val r = try {
                f.cuerpo(args, pos, aj)
            } catch (e: ErrorEvaluacion) {
                falla(pos, "«$nombre» no está definida alrededor de ${Mat.texto(x)}: no se puede propagar la incertidumbre")
            }
            return (r as? Valor.Escalar)?.valor ?: falla(pos, "«$nombre» no es real alrededor de ${Mat.texto(x)}: no se puede propagar la incertidumbre")
        }
        return (-g(x + 2 * h) + 8 * g(x + h) - 8 * g(x - h) + g(x - 2 * h)) / (12 * h)
    }

    /** El valor de [v] con sus entradas en los valores [muestra] (por id; las que faltan, en su valor), a primer orden: y + Σ ∂y/∂xᵢ·(xᵢ' − xᵢ). */
    fun enMuestra(v: Valor.Incierto, muestra: Map<Long, Double>): Valor {
        var y = v.valorSI
        for (i in v.fuentes.indices) {
            val f = v.fuentes[i]
            val m = muestra[f.id] ?: continue
            y += v.derivada(i) * (m - f.valor)
        }
        return when (val c = v.central) {
            is Valor.Magnitud -> c.copy(valor = y, enUnidad = null)
            else -> Valor.Escalar(y)
        }
    }
}

/**
 * **Monte Carlo** para comprobar una propagación lineal (fase 19G; JCGM 101:2008, el suplemento 1 de la GUM): se repite el cálculo [muestras] veces
 * con cada entrada muestreada de su normal N(xᵢ, u²(xᵢ)) (generador SplitMix64 con semilla fija: reproducible) y se comparan la media, la
 * desviación y el intervalo del 95 % (los cuantiles 2,5 % y 97,5 %) con los lineales y ± 1,96·u. Se avisa (JCGM 101, §8, con δ = 10 % del
 * semiancho) si un extremo se aparta más, o si alguna muestra no se pudo calcular (fuera del dominio).
 */
internal object MonteCarloIncertidumbre {
    const val MUESTRAS = 100_000
    const val MIN_MUESTRAS = 1000
    const val MAX_MUESTRAS = 1_000_000
    private const val SEMILLA = 20_190_007L

    fun comprobar(
        v: Valor.Incierto,
        muestras: Int,
        ctx: es.rafael.calcnumerica.core.common.ContextoCalculo,
        evaluar: (Map<Long, Double>) -> Valor,
    ): ResumenMonteCarlo {
        val rng = Rng(SEMILLA)
        val fuentes = v.fuentes
        val ys = DoubleArray(muestras)
        var validas = 0
        var primerError: ErrorEvaluacion? = null
        for (k in 0 until muestras) {
            val m = HashMap<Long, Double>(fuentes.size * 2)
            for (f in fuentes) m[f.id] = f.valor + f.incertidumbre * rng.siguienteNormal()
            try {
                val r = evaluar(m)
                val y = when (r) {
                    is Valor.Escalar -> r.valor
                    is Valor.Magnitud -> r.valor
                    is Valor.Incierto -> r.valorSI
                    else -> Double.NaN
                }
                if (y.isFinite()) ys[validas++] = y
            } catch (e: ErrorEvaluacion) {
                if (primerError == null) primerError = e
            }
            if (k % 2000 == 0) ctx.progreso(k.toDouble() / muestras, "Monte Carlo: $k de $muestras muestras")
        }
        if (validas == 0) throw primerError ?: ErrorEvaluacion(es.rafael.calcnumerica.core.common.ErrorNumerico.EvaluacionFallida(0, "«mc»: ninguna muestra da un número real"))
        var media = 0.0
        var m2 = 0.0
        for (k in 0 until validas) {
            val d = ys[k] - media
            media += d / (k + 1)
            m2 += d * (ys[k] - media)
        }
        val desviacion = if (validas > 1) sqrt(maxOf(m2, 0.0) / (validas - 1)) else 0.0
        val orden = ys.copyOf(validas)
        orden.sort()
        val inferior = cuantil(orden, 0.025)
        val superior = cuantil(orden, 0.975)
        val y0 = v.valorSI
        val semiancho = 1.96 * v.incertidumbre
        val delta = maxOf(abs(inferior - (y0 - semiancho)), abs(superior - (y0 + semiancho)))
        val aparta = validas < muestras || delta > 0.1 * semiancho + 1e-12 * maxOf(abs(y0), abs(media))
        return ResumenMonteCarlo(muestras, validas, media, desviacion, inferior, superior, aparta)
    }

    /** Cuantil p de una muestra ordenada, interpolando entre los dos órdenes vecinos de (n − 1)·p. */
    private fun cuantil(orden: DoubleArray, p: Double): Double {
        val t = (orden.size - 1) * p
        val i = floor(t).toInt()
        if (i >= orden.size - 1) return orden.last()
        return orden[i] + (t - i) * (orden[i + 1] - orden[i])
    }
}
