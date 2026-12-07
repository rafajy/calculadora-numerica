package es.rafael.calcnumerica.core.roots

import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/** Derivadas numéricas por diferencias centrales, con los pasos óptimos de la teoría (h ≈ ε^(1/3) para f′, ε^(1/4) para f″). */
internal object DerivadasNumericas {
    private val H1 = Math.cbrt(EPS)
    private val H2 = EPS.pow(0.25)

    /** f′(x) ≈ (f(x+h) − f(x−h)) / 2h con h = ε^(1/3)·max(|x|, 1): error de truncamiento y de redondeo del mismo orden (≈ ε^(2/3)). Dos evaluaciones. */
    fun primera(f: FuncionContada, x: Double): Double {
        val h = H1 * max(abs(x), 1.0)
        return (f.en(x + h) - f.en(x - h)) / (2.0 * h)
    }

    /** f″(x) ≈ (f(x+h) − 2f(x) + f(x−h)) / h² con h = ε^(1/4)·max(|x|, 1) (error ≈ ε^(1/2)). Dos evaluaciones más (fx ya se conoce). */
    fun segunda(f: FuncionContada, x: Double, fx: Double): Double {
        val h = H2 * max(abs(x), 1.0)
        return (f.en(x + h) - 2.0 * fx + f.en(x - h)) / (h * h)
    }
}

/**
 * Bucle común de los métodos de UN punto (Newton, Newton numérico, Halley, Newton modificado, punto fijo): en cada iteración
 * `x ← x − paso(x, f(x))`. Para cuando |paso| ≤ tolerancia (y la comprobación posterior da el visto bueno), o con f(x) = 0 exacto.
 * Detecta una convergencia LINEAL (raíz múltiple sospechada) mirando el cociente de los últimos pasos.
 */
internal fun bucleDeUnPunto(
    c: Corrida,
    p: ParametrosRaiz,
    x0: Double,
    pendienteConocida: ((Double) -> Double)? = null,
    detectarDivergencia: Boolean = false,
    paso: (x: Double, fx: Double) -> Double,
): Resultado<Raiz> {
    if (!x0.isFinite()) return c.fallo(ErrorNumerico.ParametroInvalido("x₀", "debe ser un número finito"))
    var x = x0
    var fx = c.f.en(x)
    c.fila(0, x, fx, 0.0)
    if (fx == 0.0) return c.cerrar(x, CriterioParada.Exacto, 0.0, OrigenError.PASO_SUCESIVO, abs(fx), p.tol(x))
    val pasos = ArrayList<Double>()
    var k = 0
    var pendiente = 0.0
    while (k < p.maxIter) {
        c.ctx.punto()
        k++
        val dx = paso(x, fx)
        val xn = x - dx
        if (!xn.isFinite() || abs(xn) > LIMITE_DIVERGENCIA) {
            return c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "las aproximaciones se van al infinito"), x)
        }
        val fn = c.f.en(xn)
        c.fila(k, xn, fn, abs(dx))
        pendiente = if (dx != 0.0) abs(fx - fn) / abs(dx) else pendiente
        x = xn
        fx = fn
        pasos.add(abs(dx))
        if (fx == 0.0) return c.cerrar(x, CriterioParada.Exacto, abs(dx), OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(x), pendiente)
        if (abs(dx) <= p.tol(x)) {
            avisarRaizMultiple(c, pasos)
            return c.cerrar(x, CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel), errorDePasoSucesivo(pasos), OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(x), pendienteConocida?.invoke(x) ?: pendiente)
        }
        if (detectarDivergencia && pasos.size >= 12) {
            val q = (pasos.last() / pasos[pasos.size - 6]).pow(1.0 / 5.0)
            if (q >= 1.0) return c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "los pasos no disminuyen: |g′(x)| ≥ 1 cerca de la solución, la iteración no es contractiva"), x)
        }
    }
    return c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "último paso ${pasos.lastOrNull()}"), x)
}

private const val LIMITE_DIVERGENCIA = 1e150

/** Error de x tras un paso de una iteración con razón q: |x* − x| ≲ q/(1−q)·|Δ| si q < 1 (contractiva); si no, el propio paso. */
private fun errorDePasoSucesivo(pasos: List<Double>): Double {
    val ultimo = pasos.last()
    if (pasos.size < 3) return ultimo
    val q = pasos.last() / pasos[pasos.size - 2]
    return if (q > 0.0 && q < 1.0) ultimo * q / (1.0 - q) else ultimo
}

/** Si los últimos pasos bajan solo linealmente (cociente 0,4…0,95), la raíz probablemente es múltiple: aviso con su multiplicidad estimada. */
internal fun avisarRaizMultiple(c: Corrida, pasos: List<Double>) {
    if (pasos.size < 5) return
    val q = (pasos.last() / pasos[pasos.size - 4]).pow(1.0 / 3.0)
    if (q in 0.4..0.95) {
        val m = 1.0 / (1.0 - q)
        c.avisos.add(
            Aviso(
                CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA,
                "La convergencia es lineal (cociente de pasos ≈ ${"%.2f".formatear(q)}): la raíz parece MÚLTIPLE (multiplicidad ≈ ${"%.1f".formatear(m)}). El Newton modificado converge cuadráticamente en ese caso.",
            ),
        )
    }
}

/**
 * **Newton–Raphson** (Burden y Faires, §2.3): x ← x − f(x)/f′(x) con la derivada escrita por el usuario. Converge cuadráticamente
 * cerca de una raíz simple y solo linealmente en una raíz múltiple (lo avisa). Falla con un error tipado si f′(x) = 0.
 */
object Newton {
    fun resolver(f: FuncionEscalar, derivada: FuncionEscalar, x0: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.NEWTON, ctx, f, listOf("|Δx|"))
        p.problema()?.let { return c.fallo(it) }
        val fp = FuncionContada(derivada, ctx)
        return c.proteger {
            bucleDeUnPunto(c, p, x0, pendienteConocida = { abs(fp.en(it)) }) { x, fx ->
                val d = fp.en(x)
                if (d == 0.0) throw RupturaInterna("la derivada es 0 en x = $x: la tangente es horizontal")
                fx / d
            }
        }
    }
}

/** **Newton con derivada numérica**: como [Newton] pero con f′ por diferencias centrales (2 evaluaciones más por iteración; orden ligeramente menor que 2). */
object NewtonNumerico {
    fun resolver(f: FuncionEscalar, x0: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.NEWTON_NUMERICO, ctx, f, listOf("|Δx|"))
        p.problema()?.let { return c.fallo(it) }
        return c.proteger {
            bucleDeUnPunto(c, p, x0) { x, fx ->
                val d = DerivadasNumericas.primera(c.f, x)
                if (d == 0.0) throw RupturaInterna("la derivada numérica es 0 en x = $x")
                fx / d
            }
        }
    }
}

/**
 * **Iteración de punto fijo** x ← g(x) (Burden y Faires, §2.2). Converge si |g′| < 1 cerca del punto fijo, con razón |g′|; si los pasos
 * no disminuyen lo detecta y da un fallo en vez de seguir. El «residuo» es g(x) − x. El error estimado es q/(1−q)·|Δx| (q = razón observada).
 */
object PuntoFijo {
    fun resolver(g: FuncionEscalar, x0: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val residuo = FuncionEscalar { x -> g.evaluar(x) - x }
        val c = Corrida(MetodoId.PUNTO_FIJO, ctx, residuo, listOf("|Δx|"))
        p.problema()?.let { return c.fallo(it) }
        return c.proteger { bucleDeUnPunto(c, p, x0, detectarDivergencia = true) { _, fx -> -fx } }
    }
}

/**
 * **Método de Halley** (Scavo y Thoo, 1995): x ← x − 2ff′ / (2f′² − ff″). Convergencia cúbica en raíces simples. Con f′ y f″ escritas
 * por el usuario, o numéricas (diferencias centrales) si faltan.
 */
object Halley {
    fun resolver(f: FuncionEscalar, derivada: FuncionEscalar?, segunda: FuncionEscalar?, x0: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.HALLEY, ctx, f, listOf("|Δx|"))
        p.problema()?.let { return c.fallo(it) }
        val fp = derivada?.let { FuncionContada(it, ctx) }
        val fpp = segunda?.let { FuncionContada(it, ctx) }
        return c.proteger {
            bucleDeUnPunto(c, p, x0) { x, fx ->
                val d = fp?.en(x) ?: DerivadasNumericas.primera(c.f, x)
                val dd = fpp?.en(x) ?: DerivadasNumericas.segunda(c.f, x, fx)
                val denominador = 2.0 * d * d - fx * dd
                if (denominador == 0.0) throw RupturaInterna("el denominador 2f′² − f·f″ es 0 en x = $x")
                2.0 * fx * d / denominador
            }
        }
    }
}

/**
 * **Newton modificado para raíces múltiples** (Ralston y Rabinowitz, 1978): x ← x − f·f′ / (f′² − f·f″) converge cuadráticamente aunque
 * la raíz sea múltiple, sin conocer su multiplicidad. Si se conoce la [multiplicidad] m se usa x ← x − m·f/f′ (también cuadrático). Avisa de la
 * multiplicidad estimada.
 */
object NewtonModificado {
    fun resolver(f: FuncionEscalar, derivada: FuncionEscalar?, segunda: FuncionEscalar?, multiplicidad: Int?, x0: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.NEWTON_MODIFICADO, ctx, f, listOf("|Δx|"))
        p.problema()?.let { return c.fallo(it) }
        if (multiplicidad != null && multiplicidad < 1) return c.fallo(ErrorNumerico.ParametroInvalido("multiplicidad", "debe ser un entero ≥ 1"))
        val fp = derivada?.let { FuncionContada(it, ctx) }
        val fpp = segunda?.let { FuncionContada(it, ctx) }
        var razon = Double.NaN
        return c.proteger {
            val r = bucleDeUnPunto(c, p, x0) { x, fx ->
                val d = fp?.en(x) ?: DerivadasNumericas.primera(c.f, x)
                if (multiplicidad != null) {
                    if (d == 0.0) throw RupturaInterna("la derivada es 0 en x = $x")
                    multiplicidad * fx / d
                } else {
                    val dd = fpp?.en(x) ?: DerivadasNumericas.segunda(c.f, x, fx)
                    val denominador = d * d - fx * dd
                    if (denominador == 0.0) throw RupturaInterna("el denominador f′² − f·f″ es 0 en x = $x")
                    if (fx != 0.0 && d != 0.0) razon = 1.0 / (1.0 - fx * dd / (d * d)) // multiplicidad aproximada m ≈ 1/(1 − f·f″/f′²)
                    fx * d / denominador
                }
            }
            if (razon.isFinite() && razon in 1.5..1000.0 && r is Resultado.Exito<Raiz>) {
                c.avisos.add(Aviso(CodigoAviso.RAIZ_MULTIPLE_SOSPECHADA, "Multiplicidad estimada de la raíz: ≈ ${"%.1f".formatear(razon)}."))
            }
            r
        }
    }
}

/**
 * **Secante** (Burden y Faires, §2.3): como Newton pero con la pendiente de la recta por los dos últimos puntos (no necesita f′; orden
 * (1+√5)/2 ≈ 1,618). No tiene encierro: puede divergir; falla con un error tipado si f(xₖ) = f(xₖ₋₁) (recta horizontal).
 */
object Secante {
    fun resolver(f: FuncionEscalar, x0: Double, x1: Double, p: ParametrosRaiz, ctx: ContextoCalculo): Resultado<Raiz> {
        val c = Corrida(MetodoId.SECANTE, ctx, f, listOf("|Δx|"))
        p.problema()?.let { return c.fallo(it) }
        if (!x0.isFinite() || !x1.isFinite()) return c.fallo(ErrorNumerico.ParametroInvalido("puntos iniciales", "deben ser números finitos"))
        if (x0 == x1) return c.fallo(ErrorNumerico.ParametroInvalido("puntos iniciales", "x₀ y x₁ deben ser distintos"))
        return c.proteger {
            var anterior = x0
            var fAnterior = c.f.en(anterior)
            var actual = x1
            var fActual = c.f.en(actual)
            c.fila(0, anterior, fAnterior, 0.0)
            c.fila(1, actual, fActual, abs(actual - anterior))
            if (fAnterior == 0.0) return@proteger c.cerrar(anterior, CriterioParada.Exacto, 0.0, OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(anterior))
            if (fActual == 0.0) return@proteger c.cerrar(actual, CriterioParada.Exacto, 0.0, OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(actual))
            val pasos = ArrayList<Double>()
            var k = 1
            while (k < p.maxIter + 1) {
                c.ctx.punto()
                if (fActual == fAnterior) throw RupturaInterna("f(xₖ) = f(xₖ₋₁): la secante es horizontal y no corta el eje")
                val dx = fActual * (actual - anterior) / (fActual - fAnterior)
                val siguiente = actual - dx
                if (!siguiente.isFinite() || abs(siguiente) > LIMITE_DIVERGENCIA) {
                    return@proteger c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "las aproximaciones se van al infinito"), actual)
                }
                k++
                val fSiguiente = c.f.en(siguiente)
                c.fila(k, siguiente, fSiguiente, abs(dx))
                pasos.add(abs(dx))
                val pendiente = abs((fSiguiente - fActual) / (siguiente - actual))
                anterior = actual
                fAnterior = fActual
                actual = siguiente
                fActual = fSiguiente
                if (fActual == 0.0) return@proteger c.cerrar(actual, CriterioParada.Exacto, abs(dx), OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(actual), pendiente)
                if (abs(dx) <= p.tol(actual)) {
                    avisarRaizMultiple(c, pasos)
                    return@proteger c.cerrar(actual, CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel), abs(dx), OrigenError.PASO_SUCESIVO, c.mayorResiduo, p.tol(actual), pendiente)
                }
            }
            c.fallo(ErrorNumerico.NoConverge(k, p.maxIter, "último paso ${pasos.lastOrNull()}"), actual)
        }
    }
}
