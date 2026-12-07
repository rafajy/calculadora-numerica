package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/** Qué le pasa a f en un punto, vista desde sus derivadas laterales. */
enum class TipoPunto {
    /** Las dos derivadas laterales existen y coinciden. */
    DERIVABLE,

    /** Las dos derivadas laterales existen y son distintas: f es continua pero tiene un pico (|x| en 0). */
    ESQUINA,

    /** f no es continua en el punto (sign x, floor x). */
    SALTO,

    /** Una derivada lateral crece sin límite al acercarse (√|x|, ∛x en 0: tangente vertical o cúspide). */
    DERIVADA_INFINITA,

    /** f solo está definida a un lado (borde del dominio): solo hay derivada lateral. */
    INDEFINIDA_A_UN_LADO,

    /** El cociente incremental no tiene límite (oscila, como x·sin(1/x) en 0). */
    SIN_LIMITE,
}

/**
 * El análisis de un punto: su [tipo], las derivadas laterales finitas que se pudieron calcular (`null` si no existen o no son finitas) y,
 * si es un [TipoPunto.SALTO], su tamaño.
 */
class InformeEsquina(
    val x: Double,
    val tipo: TipoPunto,
    val derivadaDerecha: Double?,
    val derivadaIzquierda: Double?,
    val salto: Double?,
) : ConSalidas {
    /** `Punto` (siempre) y las derivadas laterales que existan. */
    override fun salidas(): List<Salida> = buildList {
        add(Salida("Punto", Valor.Escalar(x)))
        derivadaDerecha?.let { add(Salida("Derivada por la derecha", Valor.Escalar(it))) }
        derivadaIzquierda?.let { add(Salida("Derivada por la izquierda", Valor.Escalar(it))) }
    }

    override fun toString() = "InformeEsquina(x=$x, $tipo, D+=$derivadaDerecha, D-=$derivadaIzquierda)"
}

/**
 * **Detección de esquinas** (SPEC §5). Se estudian por separado los cocientes incrementales de cada lado,
 * `qⱼ = (f(x ± hⱼ) − f(x)) / (±hⱼ)` con hⱼ = h₀/2ʲ, comparando un paso grande (j = 8) con uno ≈ 2¹⁸ veces menor (j = 26):
 *
 *  - la diferencia `f(x ± h) − f(x)` NO se reduce → **salto**;
 *  - el cociente crece ≥ 10 veces → **derivada infinita**;
 *  - si no, el cociente converge: su límite es la derivada lateral, que se estima por extrapolación de Richardson (2qⱼ₊₁ − qⱼ, de error O(h²)),
 *    eligiendo el paso con menor error estimado (truncamiento + ε·|f|/h). Si no hay convergencia, no hay límite;
 *  - con las dos derivadas laterales finitas: iguales → **derivable**; distintas → **esquina**.
 *
 * Es un diagnóstico numérico: una cúspide muy suave, o una esquina con un salto de derivada del orden del redondeo, puede escaparse.
 */
object DeteccionEsquinas {
    private const val NIVELES = 36
    private const val NIVEL_GRANDE = 8
    private const val NIVEL_PEQUENO = 26

    private enum class Lado { FINITO, SALTO, INFINITO, SIN_LIMITE, INDEFINIDO }
    private class InfoLado(val tipo: Lado, val derivada: Double, val error: Double, val diferencia: Double)

    fun analizar(f: FuncionEscalar, x: Double, ctx: ContextoCalculo): Resultado<InformeEsquina> {
        if (!x.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "debe ser un número finito"))
        val inicio = ctx.evaluaciones
        ctx.contarEvaluaciones(1)
        val f0 = f.evaluar(x)
        if (!f0.isFinite()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "f no está definida en el punto"), evaluaciones = ctx.evaluaciones - inicio)
        val h0 = Barrido.h0(x)
        val derecha = lado(f, x, f0, +1.0, h0, ctx)
        val izquierda = lado(f, x, f0, -1.0, h0, ctx)

        val dd = derecha.derivada.takeIf { derecha.tipo == Lado.FINITO }
        val di = izquierda.derivada.takeIf { izquierda.tipo == Lado.FINITO }
        var salto: Double? = null
        val tipo = when {
            derecha.tipo == Lado.INDEFINIDO && izquierda.tipo == Lado.INDEFINIDO ->
                return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "f solo está definida en el propio punto: no hay a qué acercarse"), evaluaciones = ctx.evaluaciones - inicio)
            derecha.tipo == Lado.INDEFINIDO || izquierda.tipo == Lado.INDEFINIDO -> TipoPunto.INDEFINIDA_A_UN_LADO
            derecha.tipo == Lado.SALTO || izquierda.tipo == Lado.SALTO -> {
                // los límites laterales de f son f(x) + diferencia de cada lado (0 si ese lado es continuo)
                val ld = if (derecha.tipo == Lado.SALTO) derecha.diferencia else 0.0
                val li = if (izquierda.tipo == Lado.SALTO) izquierda.diferencia else 0.0
                salto = abs(ld - li)
                TipoPunto.SALTO
            }
            derecha.tipo == Lado.INFINITO || izquierda.tipo == Lado.INFINITO -> TipoPunto.DERIVADA_INFINITA
            derecha.tipo == Lado.SIN_LIMITE || izquierda.tipo == Lado.SIN_LIMITE -> TipoPunto.SIN_LIMITE
            else -> {
                val tolerancia = 20.0 * (derecha.error + izquierda.error) + 1e-6 * max(abs(dd!!), abs(di!!))
                if (abs(dd - di) <= tolerancia) TipoPunto.DERIVABLE else TipoPunto.ESQUINA
            }
        }
        val avisos = ArrayList<Aviso>()
        fun g(v: Double?) = if (v == null) "no existe" else "%.8g".formatearRaiz(v)
        val mensaje = when (tipo) {
            TipoPunto.DERIVABLE -> null
            TipoPunto.ESQUINA -> "f tiene una esquina en x = $x: la derivada por la derecha es ≈ ${g(dd)} y por la izquierda ≈ ${g(di)}; no es derivable ahí."
            TipoPunto.SALTO -> "f tiene un salto en x = $x de tamaño ≈ ${g(salto)}: no es continua, no tiene derivada."
            TipoPunto.DERIVADA_INFINITA -> "La derivada de f crece sin límite al acercarse a x = $x (tangente vertical o cúspide): no tiene derivada finita."
            TipoPunto.INDEFINIDA_A_UN_LADO -> "f solo está definida a un lado de x = $x: solo hay derivada lateral (derecha ≈ ${g(dd)}, izquierda ≈ ${g(di)})."
            TipoPunto.SIN_LIMITE -> "El cociente incremental de f oscila al acercarse a x = $x: no tiene derivada."
        }
        mensaje?.let { avisos.add(Aviso(CodigoAviso.GENERAL, it)) }
        return Resultado.exito(
            InformeEsquina(x, tipo, dd, di, salto),
            CriterioParada.PasosFijos(2L * NIVELES),
            MetodoId.DERIV_ESQUINAS,
            iteraciones = 2 * NIVELES,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
        )
    }

    private fun lado(f: FuncionEscalar, x: Double, f0: Double, signo: Double, h0: Double, ctx: ContextoCalculo): InfoLado {
        val h = DoubleArray(NIVELES) { Barrido.pasoEfectivo(x, h0 / 2.0.pow(it)) }
        val d = DoubleArray(NIVELES)
        val q = DoubleArray(NIVELES)
        var escala = abs(f0)
        for (j in 0 until NIVELES) {
            ctx.punto()
            ctx.contarEvaluaciones(1)
            val v = f.evaluar(x + signo * h[j])
            d[j] = if (v.isFinite()) v - f0 else Double.NaN
            q[j] = d[j] / (signo * h[j])
            if (v.isFinite()) escala = max(escala, abs(v))
        }
        // ¿está definida f cerca? (los pasos grandes pueden salirse del dominio sin que importe)
        if ((NIVEL_GRANDE..NIVEL_PEQUENO).any { d[it].isNaN() }) return InfoLado(Lado.INDEFINIDO, Double.NaN, Double.NaN, Double.NaN)
        val dg = abs(d[NIVEL_GRANDE])
        val dp = abs(d[NIVEL_PEQUENO])
        if (dg > 1e-6 * max(escala, Double.MIN_VALUE) && dp >= 0.5 * dg) return InfoLado(Lado.SALTO, Double.NaN, Double.NaN, d[NIVEL_PEQUENO])
        if (abs(q[NIVEL_PEQUENO]) >= 10.0 * abs(q[NIVEL_GRANDE]) && abs(q[NIVEL_PEQUENO]) > 100.0) return InfoLado(Lado.INFINITO, Double.NaN, Double.NaN, 0.0)
        // límite del cociente: Richardson R_j = 2q_{j+1} − q_j (error O(h²)), el de menor error estimado
        var mejor = -1
        var mejorError = Double.POSITIVE_INFINITY
        var mejorValor = Double.NaN
        for (j in NIVEL_GRANDE until NIVEL_PEQUENO) {
            val r1 = 2.0 * q[j + 1] - q[j]
            val r2 = 2.0 * q[j + 2] - q[j + 1]
            val error = abs(r1 - r2) + 4.0 * Stencil.EPSILON * escala / h[j + 1]
            if (error < mejorError) {
                mejorError = error
                mejor = j
                mejorValor = r1
            }
        }
        if (mejor < 0 || !mejorValor.isFinite() || mejorError > 1e-3 * max(abs(mejorValor), escala / h0)) return InfoLado(Lado.SIN_LIMITE, Double.NaN, Double.NaN, 0.0)
        return InfoLado(Lado.FINITO, mejorValor, mejorError, 0.0)
    }
}
