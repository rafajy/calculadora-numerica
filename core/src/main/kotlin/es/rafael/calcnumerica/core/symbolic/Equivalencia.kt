package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.ulp

/**
 * El resultado de comparar dos expresiones evaluándolas: [equivalentes] en los [puntos] comprobados (donde la primera está definida), [exacta] si la
 * comparación fue con racionales exactos, y un [contraejemplo] si no lo son.
 */
class ComprobacionEquivalencia(val equivalentes: Boolean, val exacta: Boolean, val puntos: Int, val contraejemplo: Map<String, Double>?)

/**
 * Comprobación de una simplificación por evaluación (fase 22A; la idea de Schwartz y Zippel: una identidad falsa falla en casi todos los puntos al
 * azar). 50 puntos con semilla dentro del dominio declarado: racionales k/8 con |k| ≤ 40 (positivos si la variable lo es; sin el 0 si es no nula).
 * Si las dos expresiones son RACIONALES (sumas, productos y potencias enteras), se evalúan exactas con `BigInteger`: la comparación no tiene
 * redondeo. Si no, en doubles con la calculadora, y la diferencia debe ser ≤ 8 ulp de la ESCALA (la suma de los valores absolutos de los términos de
 * cada lado), para no tomar la cancelación de una forma por un error. Solo cuentan los puntos donde la PRIMERA está definida: es su dominio.
 */
object Equivalencia {
    const val PUNTOS = 50

    fun comprobar(a: Expr, b: Expr, supuestos: Supuestos, semilla: Long = 22, modo: ModoAngulo = ModoAngulo.RADIANES): ComprobacionEquivalencia {
        val vars = (Simbolico.simbolos(a) + Simbolico.simbolos(b)).toList()
        val rng = Rng(semilla)
        val exacta = racional(a) && racional(b)
        val contexto = Contexto().also { it.modoAngulo = modo }
        fun compilar(e: Expr) = compilar(e, vars, contexto)
        val fa = if (exacta) null else compilar(a)
        val fb = if (exacta) null else compilar(b)
        // la escala del error de redondeo: la suma de |valor| de TODAS las subexpresiones (la cota de error «corrida» de Wilkinson): en sin(π) el π
        // cuenta, aunque el resultado sea 1e-16; y sigue siendo invariante de escala (1e-8·x y 1e8·x dan escalas 1e-8 y 1e8)
        val partes = if (exacta) emptyList() else (subexpresiones(a) + subexpresiones(b)).distinct().map { compilar(it) }
        var comprobados = 0
        repeat(PUNTOS * 4) {
            if (comprobados >= PUNTOS) return ComprobacionEquivalencia(true, exacta, comprobados, null)
            val punto = vars.associateWith { v ->
                var k: Int
                do { k = rng.siguienteInt(81) - 40 } while ((v in supuestos.positivos && k <= 0) || (v in supuestos.noNulos && k == 0))
                Racional(BigInteger.valueOf(k.toLong()), BigInteger.valueOf(8))
            }
            val dobles = punto.mapValues { it.value.aDouble() }
            if (exacta) {
                val va = evaluarRacional(a, punto) ?: return@repeat
                val vb = evaluarRacional(b, punto)
                comprobados++
                if (vb == null || va != vb) return ComprobacionEquivalencia(false, true, comprobados, dobles)
            } else {
                val x = DoubleArray(vars.size) { dobles.getValue(vars[it]) }
                val va = fa!!.evaluar(x)
                if (!va.isFinite()) return@repeat
                val vb = fb!!.evaluar(x)
                comprobados++
                val escala = max(max(abs(va), abs(vb)), partes.sumOf { f -> abs(f.evaluar(x)).takeIf { it.isFinite() } ?: 0.0 })
                if (!vb.isFinite() || abs(va - vb) > 8 * escala.ulp) return ComprobacionEquivalencia(false, false, comprobados, dobles)
            }
        }
        return ComprobacionEquivalencia(comprobados > 0, exacta, comprobados, null)
    }

    /** Todas las subexpresiones que no son números (π y e sí cuentan). */
    private fun subexpresiones(e: Expr): List<Expr> = (if (e is Expr.Num) emptyList() else listOf(e)) + Simbolico.reconstruirHijos(e).flatMap { subexpresiones(it) }

    private fun compilar(e: Expr, vars: List<String>, contexto: Contexto) = when (val r = CompiladorReal.compilar(Simbolico.aTexto(e), vars, contexto)) {
        is Analizado.Ok -> r.valor
        is Analizado.Error -> throw IllegalStateException("una expresión simbólica escrita no se vuelve a leer: ${r.error.mensaje}")
    }

    /** ¿Solo números, símbolos, sumas, productos y potencias enteras? */
    internal fun racional(e: Expr): Boolean = when (e) {
        is Expr.Num, is Expr.Sym -> true
        is Expr.Const, is Expr.Fun -> false
        is Expr.Suma -> e.terminos.all { racional(it) }
        is Expr.Prod -> e.factores.all { racional(it) }
        is Expr.Pot -> racional(e.base) && e.exp.let { x -> x is Expr.Num && x.v.esEntero && x.v.p.abs() <= BigInteger.valueOf(200) }
    }

    /** El valor exacto, o `null` si hay una división por cero. */
    internal fun evaluarRacional(e: Expr, punto: Map<String, Racional>): Racional? = when (e) {
        is Expr.Num -> e.v
        is Expr.Sym -> punto.getValue(e.nombre)
        is Expr.Suma -> e.terminos.fold<Expr, Racional?>(Racional.CERO) { acc, t -> acc?.let { s -> evaluarRacional(t, punto)?.let { s + it } } }
        is Expr.Prod -> e.factores.fold<Expr, Racional?>(Racional.UNO) { acc, t -> acc?.let { s -> evaluarRacional(t, punto)?.let { s * it } } }
        is Expr.Pot -> evaluarRacional(e.base, punto)?.let { b ->
            val n = (e.exp as Expr.Num).v.p.toInt()
            if (b.esCero && n < 0) null else {
                val k = kotlin.math.abs(n)
                val v = Racional(b.p.pow(k), b.q.pow(k))
                if (n < 0) Racional.UNO / v else v
            }
        }
        else -> throw IllegalArgumentException("no es racional")
    }
}
