package es.rafael.calcnumerica.core.common

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.leerRecursoTexto
import java.lang.StackOverflowError
import es.rafael.calcnumerica.core.expr.Interprete
import kotlin.math.abs
import kotlin.math.max

/** El área de un caso de la batería (la app pone el nombre visible). */
enum class AreaReferencia { FUNCIONES, EXACTOS, INTEGRALES, IMPROPIAS, DERIVADAS, RAICES, ALGEBRA, SUMAS, FICHAS }

/** Cuánto puede separarse un resultado de su referencia. */
sealed interface ToleranciaCaso {
    /** A lo sumo [n] doubles de distancia (0 = el mismo double). */
    data class Ulps(val n: Long) : ToleranciaCaso

    /** |obtenido − esperado| ≤ [r]·max([suelo], |esperado|); con esperado = 0 y suelo 0, |obtenido| ≤ [r]. */
    data class Relativa(val r: Double, val suelo: Double = 0.0) : ToleranciaCaso
}

/** Lo que da un caso: sus números, o el mensaje del error. */
sealed interface Calculado {
    class Numeros(val valores: List<Double>) : Calculado
    class Error(val mensaje: String) : Calculado
}

/** Un caso de referencia: [descripcion] (la expresión, casi siempre), los números [esperado] y cómo calcularlos con un contexto de cálculo. */
class CasoReferencia(
    val area: AreaReferencia,
    val descripcion: String,
    val esperado: List<Double>,
    val tolerancia: ToleranciaCaso,
    val calcular: (ContextoCalculo) -> Calculado,
)

/** El resultado de un caso: lo [obtenido] (o el [error]), la mayor distancia en ulps y el mayor error relativo entre sus números. */
class ResultadoCaso(val caso: CasoReferencia, val obtenido: List<Double>?, val error: String?, val ulps: Long?, val errorRelativo: Double?, val correcto: Boolean)

/** La batería ejecutada: [resultados] en orden; [cancelada] si se paró antes del final (los resultados son los ya hechos). */
class InformeBateria(val resultados: List<ResultadoCaso>, val total: Int, val cancelada: Boolean, val duracionMs: Long) {
    val correctas: Int get() = resultados.count { it.correcto }
    val discrepancias: List<ResultadoCaso> get() = resultados.filter { !it.correcto }
}

/**
 * Autoverificación (fase 21E): las referencias independientes que las pruebas usan en la JVM y en ART, ejecutadas en el propio móvil.
 * Es la ÚNICA fuente: `CoreEnDispositivoTest` y la pantalla «Comprobar este móvil» corren estos mismos casos, así que el recuento coincide
 * por construcción. Contiene:
 *
 * - las funciones del lenguaje frente a mpmath (`referencias/funciones.csv`, de `tools/referencia/funciones.py`), a 0 ulps las exactas y a 4
 *   las demás;
 * - operaciones exactas del lenguaje (`2^3^2`, `nCr(60,30)`, `0.1+0.2`…) a 0 ulps;
 * - integrales propias e impropias (`integrales.csv`, `impropias.csv`) y derivadas de orden 1 a 4 (`derivadas.csv`), todas de mpmath, con
 *   `integral` y `deriv` de la calculadora;
 * - raíces, determinantes y condición de la bibliografía del plan, y la serie de Basilea (S(N) = ζ(2) − ψ₁(N+1), `tools/referencia/basilea.py`).
 *
 * Cada caso tiene su propio contexto con los [Limites] dados (un caso que se cuelgue no para la batería) y todos comparten la cancelación.
 */
object BateriaReferencias {
    /** Funciones cuyo resultado debe coincidir bit a bit con mpmath. */
    private val FUNCIONES_EXACTAS = setOf("round", "floor", "ceil", "trunc", "mod", "rem", "fact", "nCr", "nPr", "abs", "sign")

    /** Tolerancia en ulps de una función de `funciones.csv`: las del sistema aseguran 1 ulp; asinh/acosh/atanh y log(x,b) son propias. */
    fun ulpsFuncion(expresion: String): Long = if (expresion.substringBefore('(') in FUNCIONES_EXACTAS) 0L else 4L

    private fun lineas(recurso: String): List<List<String>> {
        val texto = leerRecursoTexto("/referencias/$recurso") ?: throw IllegalStateException("falta el recurso referencias/$recurso")
        return texto.lines().filter { it.isNotBlank() }.map { it.split(';') }
    }

    /** Pares (expresión, valor de mpmath) de `funciones.csv`. */
    fun leerFunciones(): List<Pair<String, Double>> = lineas("funciones.csv").map { it[0] to it[1].toDouble() }

    /** Operaciones que deben dar exactamente el double de referencia. */
    val EXACTOS: List<Pair<String, Double>> = listOf(
        "2^3^2" to 512.0, "-2^2" to -4.0, "5!" to 120.0, "200*10%" to 20.0, "mod(-7,3)" to 2.0, "rem(-7,3)" to -1.0,
        "log(8,2)" to 3.0, "root(27,3)" to 3.0, "nCr(60,30)" to 118264581564861424.0, "fact(170)" to 7.257415615307999E306,
        "round(-2.5)" to -3.0, "0.1+0.2" to 0.30000000000000004,
    )

    /** S(N) = Σ 1/k², k = 1…N, con mpmath (las del módulo Diagnóstico). */
    val BASILEA: List<Pair<Long, Double>> = listOf(1_000L to 1.64393456668156, 1_000_000L to 1.6449330668487265, 10_000_000L to 1.6449339668482315)

    /** Tolerancia de `deriv` según el orden (la de las pruebas de Richardson de la 4A), relativa con suelo 1. */
    fun toleranciaDerivada(orden: Int): ToleranciaCaso = ToleranciaCaso.Relativa(
        when (orden) { 1 -> 1e-8; 2 -> 1e-6; 3 -> 1e-4; else -> 1e-3 },
        suelo = 1.0,
    )

    /** Tolerancia de `integral`: relativa 1e-9 con suelo 1 (el método adaptativo pide 1e-10 relativo). */
    val TOLERANCIA_INTEGRAL: ToleranciaCaso = ToleranciaCaso.Relativa(1e-9, suelo = 1.0)

    private fun limite(t: String): String = when (t) { "inf" -> "inf"; "-inf" -> "-inf"; else -> t }

    /** Todos los casos de `:core`, en orden. */
    fun casos(): List<CasoReferencia> {
        val c = ArrayList<CasoReferencia>()
        for ((e, v) in leerFunciones()) c.add(expresion(AreaReferencia.FUNCIONES, e, v, ToleranciaCaso.Ulps(ulpsFuncion(e))))
        for ((e, v) in EXACTOS) c.add(expresion(AreaReferencia.EXACTOS, e, v, ToleranciaCaso.Ulps(0)))
        for (l in lineas("integrales.csv")) c.add(expresion(AreaReferencia.INTEGRALES, "integral(${l[0]}, x, ${l[1]}, ${l[2]})", l[3].toDouble(), TOLERANCIA_INTEGRAL))
        for (l in lineas("impropias.csv")) {
            c.add(expresion(AreaReferencia.IMPROPIAS, "integral(${l[0]}, x, ${limite(l[1])}, ${limite(l[2])})", l[3].toDouble(), TOLERANCIA_INTEGRAL))
        }
        for (l in lineas("derivadas.csv")) {
            val orden = l[2].toInt()
            c.add(expresion(AreaReferencia.DERIVADAS, "deriv(${l[0]}, x, ${l[1]}, $orden)", l[3].toDouble(), toleranciaDerivada(orden)))
        }
        val raiz = ToleranciaCaso.Relativa(1e-12)
        c.add(expresion(AreaReferencia.RAICES, "solve(x^3-2*x-5, x, 2, 3)", 2.0945514815423265, raiz))
        c.add(expresion(AreaReferencia.RAICES, "solve(cos(x)-x, x, 0, 1)", 0.7390851332151607, raiz))
        c.add(expresion(AreaReferencia.RAICES, "solve(x^2-2, x, 1)", 1.4142135623730951, raiz))
        c.add(expresion(AreaReferencia.ALGEBRA, "det([[1,2],[3,4]])", -2.0, ToleranciaCaso.Ulps(8)))
        c.add(expresion(AreaReferencia.ALGEBRA, "det([[2,1,-1],[-3,-1,2],[-2,1,2]])", -1.0, ToleranciaCaso.Ulps(8)))
        c.add(expresion(AreaReferencia.ALGEBRA, "cond([[1,2],[3,4]])", 14.933034373659268, ToleranciaCaso.Relativa(1e-12)))
        for ((n, v) in BASILEA) {
            c.add(CasoReferencia(AreaReferencia.SUMAS, "Σ 1/k², k = 1…$n", listOf(v), ToleranciaCaso.Relativa(4e-16)) { ctx ->
                when (val r = ejecutarProtegido(SumaCompensada.trabajoBasilea(n), ctx)) {
                    is Resultado.Exito -> Calculado.Numeros(listOf(r.valor.valor))
                    is Resultado.Fallo -> Calculado.Error(r.error.mensaje)
                }
            })
        }
        return c
    }

    /** Un caso que evalúa [texto] en un intérprete nuevo (sin variables del usuario, en radianes) y espera un escalar. */
    fun expresion(area: AreaReferencia, texto: String, esperado: Double, tolerancia: ToleranciaCaso): CasoReferencia =
        CasoReferencia(area, texto, listOf(esperado), tolerancia) { ctx ->
            when (val r = Interprete().ejecutar(texto, ctx)) {
                is Resultado.Exito -> (r.valor as? Valor.Escalar)?.let { Calculado.Numeros(listOf(it.valor)) } ?: Calculado.Error("el resultado no es un número")
                is Resultado.Fallo -> Calculado.Error(r.error.mensaje)
            }
        }

    /** ¿Está [obtenido] dentro de [tolerancia] de [esperado]? */
    fun dentro(obtenido: Double, esperado: Double, tolerancia: ToleranciaCaso): Boolean {
        if (obtenido.isNaN() || esperado.isNaN()) return false
        return when (tolerancia) {
            is ToleranciaCaso.Ulps -> ComaFlotante.distanciaUlps(esperado, obtenido)?.let { abs(it) <= tolerancia.n } ?: (obtenido == esperado)
            is ToleranciaCaso.Relativa -> {
                val cota = tolerancia.r * max(tolerancia.suelo, abs(esperado))
                abs(obtenido - esperado) <= (if (cota == 0.0) tolerancia.r else cota)
            }
        }
    }

    /** Ejecuta un caso con su propio [ctx]; una cancelación o un límite cuentan como discrepancia con su mensaje. */
    fun comprobar(caso: CasoReferencia, ctx: ContextoCalculo): ResultadoCaso {
        val calculado = try {
            caso.calcular(ctx)
        } catch (e: InterrupcionCalculo) {
            Calculado.Error(e.error.mensaje)
        } catch (e: RuntimeException) {
            Calculado.Error(e.message ?: e::class.simpleName.orEmpty())
        } catch (e: StackOverflowError) {
            Calculado.Error("desbordamiento de pila")
        }
        return when (calculado) {
            is Calculado.Error -> ResultadoCaso(caso, null, calculado.mensaje, null, null, false)
            is Calculado.Numeros -> {
                val o = calculado.valores
                val e = caso.esperado
                val mismaForma = o.size == e.size
                val ulps = if (mismaForma) o.indices.mapNotNull { ComaFlotante.distanciaUlps(e[it], o[it])?.let(::abs) }.maxOrNull() else null
                val rel = if (mismaForma) o.indices.maxOfOrNull { ComaFlotante.errorRelativo(o[it], e[it]) } else null
                val ok = mismaForma && o.indices.all { dentro(o[it], e[it], caso.tolerancia) }
                ResultadoCaso(caso, o, if (mismaForma) null else "da ${o.size} números y la referencia tiene ${e.size}", ulps, rel, ok)
            }
        }
    }

    /**
     * Ejecuta [casos] en orden. Cada uno con un contexto propio de [limites] (el tiempo cuenta por caso) que comparte [cancelado]; entre caso y
     * caso se avisa del avance con [alProgreso] (fracción hecha y el caso que empieza). Si [cancelado] se activa, termina enseguida con
     * [InformeBateria.cancelada] y los resultados hechos hasta entonces.
     */
    fun ejecutar(
        casos: List<CasoReferencia>,
        limites: Limites = Limites.Predeterminados,
        cancelado: () -> Boolean = { false },
        alProgreso: (Double, String) -> Unit = { _, _ -> },
        reloj: Reloj = Reloj.Sistema,
    ): InformeBateria {
        val inicio = reloj.nanos()
        val hechos = ArrayList<ResultadoCaso>(casos.size)
        for ((i, caso) in casos.withIndex()) {
            if (cancelado()) return InformeBateria(hechos, casos.size, true, (reloj.nanos() - inicio) / 1_000_000L)
            alProgreso(i.toDouble() / casos.size, caso.descripcion)
            val r = comprobar(caso, ContextoLimitado(limites, reloj, cancelado))
            // un caso cortado por la cancelación no es una discrepancia: no se cuenta
            if (cancelado()) return InformeBateria(hechos, casos.size, true, (reloj.nanos() - inicio) / 1_000_000L)
            hechos.add(r)
        }
        alProgreso(1.0, "")
        return InformeBateria(hechos, casos.size, false, (reloj.nanos() - inicio) / 1_000_000L)
    }
}
