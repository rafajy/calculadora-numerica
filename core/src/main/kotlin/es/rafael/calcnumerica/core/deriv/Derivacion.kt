package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * Qué derivada se pide: de [orden] 1 a 4, con el [esquema] y la [precision] (p: error O(hᵖ)) elegidos, y el paso [h] (`null` = automático).
 * La precisión de un esquema centrado es par.
 */
data class ParametrosDerivada(val orden: Int = 1, val esquema: Esquema = Esquema.CENTRADA, val precision: Int = 2, val h: Double? = null) {
    fun problema(): ErrorNumerico.ParametroInvalido? {
        Stencils.problema(orden, esquema, precision)?.let { return ErrorNumerico.ParametroInvalido("esquema", it) }
        if (h != null && (!h.isFinite() || h <= 0.0)) return ErrorNumerico.ParametroInvalido("paso h", "debe ser un número positivo")
        return null
    }
}

/** Una fila del barrido de h: el paso, la aproximación, cuánto cambia respecto al paso doble y el redondeo típico. */
class FilaH(val h: Double, val valor: Double, val discrepancia: Double, val redondeo: Double, private val precision: Int) {
    /**
     * El error estimado de [valor]: el truncamiento (la discrepancia con el paso doble, que es el error del paso doble, dividida entre
     * 2ᵖ − 1 para tener el del actual) más el redondeo. `NaN` si no hay discrepancia (la primera fila o una anterior sin valor).
     */
    val error: Double get() = if (discrepancia.isNaN() || redondeo.isNaN()) Double.NaN else discrepancia / (2.0.pow(precision) - 1.0) + redondeo
}

/**
 * El barrido de h de un esquema (SPEC §5): se parte de un paso grande h₀ y se divide entre 2 cada vez. Al principio manda el truncamiento
 * (el error baja como hᵖ) y después el redondeo (sube como ε/hᵈ): el error total tiene forma de V y el mejor paso está en su fondo.
 */
internal object Barrido {
    const val NIVELES = 40

    /** El paso de partida: una potencia de 2 (así x ± h se calcula sin error) del orden de max(|x|, 1)/4. */
    fun h0(x: Double): Double = 0.25 * 2.0.pow(ceil(ln(max(abs(x), 1.0)) / ln(2.0)))

    /** El paso realmente aplicado: (x + h) − x, que es lo que ven los nodos aunque h no sea representable respecto a x. */
    fun pasoEfectivo(x: Double, h: Double): Double {
        val e = (x + h) - x
        return if (e == 0.0 || !e.isFinite()) h else e
    }

    /** `NaN` en `valor` si la función no está definida en algún nodo del esquema con ese paso. */
    fun valorEn(f: FuncionContada, x: Double, s: Stencil, h: Double): Pair<Double, Double> {
        val hh = pasoEfectivo(x, h)
        val fs = DoubleArray(s.pesos.size)
        try {
            for (i in fs.indices) fs[i] = if (s.pesos[i] == 0.0) 0.0 else f.en(x + s.desplazamientos[i] * hh)
        } catch (e: FuncionIndefinida) {
            return Double.NaN to Double.NaN
        }
        var suma = 0.0
        for (i in fs.indices) suma += s.pesos[i] * fs[i]
        var hd = 1.0
        repeat(s.orden) { hd *= hh }
        return suma / hd to s.redondeo(fs, hh)
    }

    fun filas(f: FuncionContada, x: Double, s: Stencil, h0: Double, niveles: Int, ctx: ContextoCalculo): List<FilaH> {
        val r = ArrayList<FilaH>(niveles)
        var previo = Double.NaN
        for (j in 0 until niveles) {
            ctx.punto()
            val h = h0 / 2.0.pow(j)
            val (valor, redondeo) = valorEn(f, x, s, h)
            val disc = if (valor.isNaN() || previo.isNaN()) Double.NaN else abs(valor - previo)
            r.add(FilaH(pasoEfectivo(x, h), valor, disc, redondeo, s.precision))
            previo = valor
        }
        return r
    }

    /**
     * ¿Hay una esquina (o un salto) en [x]? Las derivadas lateral derecha e izquierda de orden 1 con pasos h y h/2: en una función
     * derivable su diferencia es ≈ h·f″ y se reduce a la mitad al partir h; en una esquina no baja (vale el salto de la derivada). Devuelve
     * `(derecha, izquierda)` si la sospecha se cumple, o `null`. Se descarta cuando la diferencia está dentro del redondeo.
     */
    fun sospechaDeEsquina(f: FuncionContada, x: Double, h: Double): Pair<Double, Double>? {
        val hh = pasoEfectivo(x, h)
        val fx: Double
        val a: Double
        val b: Double
        val a2: Double
        val b2: Double
        try {
            fx = f.en(x); a = f.en(x + hh); b = f.en(x - hh); a2 = f.en(x + hh / 2); b2 = f.en(x - hh / 2)
        } catch (e: FuncionIndefinida) {
            return null
        }
        val dp1 = (a - fx) / hh
        val dm1 = (fx - b) / hh
        val dp2 = (a2 - fx) / (hh / 2)
        val dm2 = (fx - b2) / (hh / 2)
        val j1 = abs(dp1 - dm1)
        val j2 = abs(dp2 - dm2)
        val ruido = 50.0 * Stencil.EPSILON * maxOf(abs(fx), abs(a), abs(b)) / hh
        return if (j1 > ruido && j2 >= 0.7 * j1) dp2 to dm2 else null
    }

    /** El fondo de la V: la fila de menor error estimado (a igualdad, la de paso mayor); `-1` si ninguna tiene error. */
    fun mejor(filas: List<FilaH>): Int {
        var mejor = -1
        for (j in filas.indices) {
            val e = filas[j].error
            if (e.isNaN() || !filas[j].valor.isFinite()) continue
            if (mejor < 0 || e < filas[mejor].error) mejor = j
        }
        return mejor
    }
}

/** La derivada y de dónde sale, como resultado de un barrido de h. */
class ResultadoBarrido(
    val x: Double,
    val orden: Int,
    val esquema: Esquema,
    val precision: Int,
    val filas: List<FilaH>,
    val mejor: Int,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("Derivada con el mejor paso", Valor.Escalar(filas[mejor].valor)),
        Salida("Mejor paso h", Valor.Escalar(filas[mejor].h)),
    )

    override fun toString() = "ResultadoBarrido(f^($orden)($x) ≈ ${filas[mejor].valor}, h = ${filas[mejor].h})"
}

/** **Barrido de h** (SPEC §5): la tabla (h, aproximación, discrepancia, redondeo) y su mejor paso. */
object BarridoH {
    fun barrer(f: FuncionEscalar, x: Double, p: ParametrosDerivada, ctx: ContextoCalculo, niveles: Int = Barrido.NIVELES): Resultado<ResultadoBarrido> {
        if (!x.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "debe ser un número finito"))
        p.problema()?.let { return Resultado.fallo(it) }
        if (niveles !in 3..80) return Resultado.fallo(ErrorNumerico.ParametroInvalido("niveles", "deben estar entre 3 y 80"))
        val inicio = ctx.evaluaciones
        val s = Stencils.de(p.orden, p.esquema, p.precision)
        val c = FuncionContada(f, ctx)
        val h0 = p.h ?: Barrido.h0(x)
        val filas = Barrido.filas(c, x, s, h0, niveles, ctx)
        val mejor = Barrido.mejor(filas)
        if (mejor < 0) {
            return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "f no está definida en los nodos del esquema para ningún paso del barrido"), evaluaciones = ctx.evaluaciones - inicio)
        }
        val traza = Traza(listOf("h", "D(h)", "discrepancia", "redondeo", "error"), filas.map { doubleArrayOf(it.h, it.valor, it.discrepancia, it.redondeo, it.error) })
        val b = filas[mejor]
        return Resultado.exito(
            ResultadoBarrido(x, p.orden, p.esquema, p.precision, filas, mejor),
            CriterioParada.PasosFijos(niveles.toLong()),
            MetodoId.DERIV_BARRIDO_H,
            errorEstimado = ErrorEstimado(b.error, if (b.valor != 0.0) b.error / abs(b.valor) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            iteraciones = niveles,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = listOf(Aviso(CodigoAviso.GENERAL, "El mejor paso es h = ${b.h}: más pequeño, el redondeo (ε/hᵈ) domina; más grande, el truncamiento (hᵖ).")),
            traza = traza,
        )
    }
}

/**
 * **Derivación por diferencias finitas** con paso manual o automático (SPEC §5).
 *
 * - Con [ParametrosDerivada.h] se usa ese paso. El error se estima con h/2: el truncamiento de D(h) es ≈ |D(h) − D(h/2)|·2ᵖ/(2ᵖ − 1), más el
 *   redondeo ε·Σ|wᵢfᵢ|/hᵈ.
 * - Sin h, se hace el barrido de h ([BarridoH]) y se toma el fondo de la V de errores estimados: no depende de conocer f″ ni f‴ (Press et al.,
 *   *Numerical Recipes*, §5.7, dan h ≈ ε^(1/3)·x solo para una f «bien escalada»).
 *
 * La comprobación posterior recalcula con otro paso (h/2). Un resultado cuyo error estimado supera 1e-4 × max(|D|, 10·redondeo) NO se da por
 * comprobado (puede ser una función no derivable en x, o ruido): lleva un aviso y `comprobacion.superada = false`.
 */
object Derivacion {
    private const val PRECISION_ACEPTABLE = 1e-4

    fun derivar(f: FuncionEscalar, x: Double, p: ParametrosDerivada, ctx: ContextoCalculo): Resultado<Valor.Escalar> {
        if (!x.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "debe ser un número finito"))
        p.problema()?.let { return Resultado.fallo(it) }
        val inicio = ctx.evaluaciones
        val s = Stencils.de(p.orden, p.esquema, p.precision)
        val c = FuncionContada(f, ctx)
        val avisos = ArrayList<Aviso>()
        val valor: Double
        val h: Double
        val truncamiento: Double
        val redondeo: Double
        val otro: Double // el valor con otro paso (h/2), para la comprobación
        var iteraciones = 0
        if (p.h == null) {
            val filas = Barrido.filas(c, x, s, Barrido.h0(x), Barrido.NIVELES, ctx)
            val mejor = Barrido.mejor(filas)
            if (mejor < 0) {
                return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "f no está definida en los nodos del esquema para ningún paso"), evaluaciones = ctx.evaluaciones - inicio)
            }
            val b = filas[mejor]
            valor = b.valor
            h = b.h
            redondeo = b.redondeo
            truncamiento = b.discrepancia / (2.0.pow(p.precision) - 1.0)
            otro = if (mejor + 1 < filas.size && filas[mejor + 1].valor.isFinite()) filas[mejor + 1].valor else Barrido.valorEn(c, x, s, h / 2).first
            iteraciones = Barrido.NIVELES
            avisos.add(Aviso(CodigoAviso.GENERAL, "Paso automático h = $h (el que minimiza el error estimado en un barrido de ${Barrido.NIVELES} pasos)."))
        } else {
            val (v, r) = Barrido.valorEn(c, x, s, p.h)
            if (v.isNaN()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "f no está definida en los nodos del esquema con h = ${p.h}"), evaluaciones = ctx.evaluaciones - inicio)
            val (v2, _) = Barrido.valorEn(c, x, s, p.h / 2)
            valor = v
            h = Barrido.pasoEfectivo(x, p.h)
            redondeo = r
            otro = v2
            truncamiento = if (v2.isNaN()) Double.NaN else abs(v - v2) * 2.0.pow(p.precision) / (2.0.pow(p.precision) - 1.0)
            if (v2.isNaN()) avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo estimar el error: f no está definida con h/2."))
        }
        if (!valor.isFinite()) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la derivada no es finita"), evaluaciones = ctx.evaluaciones - inicio)
        val error = (if (truncamiento.isNaN()) 0.0 else truncamiento) + redondeo
        val discrepancia = if (otro.isNaN()) Double.NaN else abs(valor - otro)
        // precisión relativa buena, o una derivada que vale 0 «dentro del ruido» (y cuyo truncamiento es despreciable frente a él)
        val relativa = !truncamiento.isNaN() && error <= PRECISION_ACEPTABLE * abs(valor)
        val cero = !truncamiento.isNaN() && abs(valor) <= 10.0 * error && truncamiento <= redondeo
        val esquina = if (p.orden == 1) Barrido.sospechaDeEsquina(c, x, h) else null
        val superada = (relativa || cero) && esquina == null
        if (esquina != null) {
            avisos.add(
                Aviso(
                    CodigoAviso.PRECISION_LIMITADA,
                    "f parece tener una esquina o un salto en x: la derivada por la derecha sale ≈ ${"%.6g".formatearRaiz(esquina.first)} y por la izquierda ≈ " +
                        "${"%.6g".formatearRaiz(esquina.second)}. No es derivable ahí (usa «Detección de esquinas»).",
                ),
            )
        } else if (!superada) {
            avisos.add(
                Aviso(
                    CodigoAviso.PRECISION_LIMITADA,
                    "La derivada no se pudo comprobar con otro paso (error estimado ${"%.1e".formatear(error)} frente a |D| = ${"%.1e".formatear(abs(valor))}): " +
                        "f puede no ser derivable en x (prueba «Detección de esquinas»), o estar muy afectada por el redondeo.",
                ),
            )
        }
        return Resultado.exito(
            Valor.Escalar(valor),
            CriterioParada.PasosFijos(1),
            MetodoId.DERIV_DIFERENCIAS,
            errorEstimado = ErrorEstimado(error, if (valor != 0.0) error / abs(valor) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            iteraciones = iteraciones,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = Comprobacion("Otro paso (h/2 = ${h / 2})", superada, if (discrepancia.isNaN()) 0.0 else discrepancia),
        )
    }
}
