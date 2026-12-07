package es.rafael.calcnumerica.core.opt

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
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
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.ejecutarProtegido
import java.util.Locale
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round

/** Opciones de la ramificación y poda: el máximo de nodos (problemas lineales resueltos) y la tolerancia de integralidad (relativa a máx(1, |x|)). */
class OpcionesEnteras(val maxNodos: Int = 10_000, val tolEntero: Double = 1e-6) {
    init {
        require(maxNodos >= 1) { "maxNodos debe ser ≥ 1" }
        require(tolEntero > 0.0 && tolEntero < 0.5) { "tolEntero debe estar en (0; 0,5)" }
    }
}

/**
 * La mejor solución entera demostrada: x, z, las holguras de las restricciones, los [nodos] resueltos, el valor de la [relajacion] lineal (la cota inicial), la
 * [cota] final y la [diferencia] |cota − z| (0 cuando la búsqueda termina).
 */
class ResultadoEntero internal constructor(
    val nombres: List<String>,
    x: DoubleArray,
    val z: Double,
    val actividad: DoubleArray,
    val terminos: DoubleArray,
    val holguras: DoubleArray,
    val nodos: Int,
    val relajacion: Double,
    val cota: Double,
    val diferencia: Double,
) : ConSalidas {
    val x: DoubleArray = x.copyOf()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("x", Valor.Vector(x)))
        add(Salida("z", Valor.Escalar(z)))
        if (actividad.isNotEmpty()) add(Salida("restricciones", Valor.Tabla(listOf("a·x", "b", "holgura"), List(actividad.size) { doubleArrayOf(actividad[it], terminos[it], holguras[it]) })))
    }

    override fun toString() = "ResultadoEntero(z=$z, x=${x.joinToString()}, nodos=$nodos)"
}

/**
 * Programación entera o mixta por **ramificación y poda** (Land y Doig, 1960) sobre el símplex de [ProgramacionLineal]: se resuelve la relajación lineal, se ramifica
 * en la variable entera más fraccionaria (xⱼ ≤ ⌊v⌋ o xⱼ ≥ ⌈v⌉) y se explora primero el nodo de mejor cota; un nodo cuya cota no mejora la mejor solución entera se
 * poda. Termina cuando no queda ningún nodo que pueda mejorarla (la solución está demostrada) o al llegar a [OpcionesEnteras.maxNodos]: entonces es un fallo con la
 * mejor solución hallada y la diferencia con la cota a la vista.
 */
object RamificacionYPoda {
    private class Nodo(val extra: List<RestriccionLineal>, val cota: Double, val x: DoubleArray)

    fun resolver(p: ProblemaLineal, op: OpcionesEnteras = OpcionesEnteras(), ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ResultadoEntero> =
        ejecutarProtegido(Trabajo { c -> resolverSinProteger(p, op, c) }, ctx)

    private fun f3(v: Double) = "%.6g".formatearRaiz(v)

    private fun resolverSinProteger(p: ProblemaLineal, op: OpcionesEnteras, ctx: ContextoCalculo): Resultado<ResultadoEntero> {
        ProgramacionLineal.validar(p)?.let { return Resultado.fallo(it) }
        val signo = if (p.maximizar) -1.0 else 1.0 // se minimiza signo·z
        var pivotes = 0
        var nodos = 0

        /** La relajación con las cotas extra: null si es infactible. */
        fun relajar(extra: List<RestriccionLineal>): Nodo? {
            ctx.punto()
            nodos++
            val q = if (extra.isEmpty()) p else p.conRestricciones(extra)
            return when (val r = ProgramacionLineal.simplex(q, ctx)) {
                is ProgramacionLineal.Simplex.Infactible -> { pivotes += r.pivotes; null }
                is ProgramacionLineal.Simplex.NoAcotado -> throw NoAcotadoInterno()
                is ProgramacionLineal.Simplex.Limite -> throw LimiteInterno()
                is ProgramacionLineal.Simplex.Optimo -> {
                    pivotes += r.pivotes
                    val xt = ProgramacionLineal.solucionEstandar(r)?.first ?: return null
                    val x = ProgramacionLineal.xUsuario(q, r.forma, xt)
                    Nodo(extra, signo * q.valor(x), x)
                }
            }
        }

        val raiz = try {
            relajar(emptyList())
        } catch (_: NoAcotadoInterno) {
            return Resultado.fallo(ErrorNumerico.NoAcotado("la relajación lineal no está acotada: el objetivo puede ${if (p.maximizar) "crecer" else "decrecer"} sin límite (con variables enteras el problema tampoco tiene un óptimo finito o no se puede demostrar)"), iteraciones = pivotes)
        } catch (_: LimiteInterno) {
            return Resultado.fallo(ErrorNumerico.NoConverge(pivotes, pivotes, "el símplex de la relajación no terminó"), iteraciones = pivotes)
        } ?: return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("es infactible: ninguna x cumple las restricciones (ya la relajación lineal, sin exigir valores enteros, lo es)"), iteraciones = pivotes)
        val relajacion = signo * raiz.cota
        val escalaZ = max(abs(raiz.cota), (0 until p.n).maxOfOrNull { abs(p.objetivo[it]) * max(1.0, abs(raiz.x[it])) } ?: 0.0)
        val tolPoda = 1e-9 * escalaZ
        fun fraccionaria(x: DoubleArray): Int {
            var mejor = -1
            var mejorF = 0.0
            for (j in p.enteras) {
                val fr = abs(x[j] - round(x[j]))
                if (fr > op.tolEntero * max(1.0, abs(x[j])) && fr > mejorF) { mejorF = fr; mejor = j }
            }
            return mejor
        }
        var incumbente: DoubleArray? = null
        var zInc = Double.POSITIVE_INFINITY
        val cola = PriorityQueue<Nodo>(compareBy { it.cota })
        cola.add(raiz)
        var limite = false
        try {
            while (cola.isNotEmpty()) {
                val nodo = cola.peek()!!
                if (nodo.cota >= zInc - tolPoda) { cola.clear(); break }
                cola.poll()
                val j = fraccionaria(nodo.x)
                if (j < 0) {
                    val xr = DoubleArray(p.n) { k -> if (k in p.enteras) round(nodo.x[k]) + 0.0 else nodo.x[k] }
                    val zr = signo * p.valor(xr)
                    if (zr < zInc) { zInc = zr; incumbente = xr }
                    continue
                }
                if (nodos + 2 > op.maxNodos) { cola.add(nodo); limite = true; break }
                val v = nodo.x[j]
                val e = DoubleArray(p.n).also { it[j] = 1.0 }
                for (rama in listOf(RestriccionLineal(e, SentidoRestriccion.MENOR_IGUAL, floor(v)), RestriccionLineal(e, SentidoRestriccion.MAYOR_IGUAL, ceil(v)))) {
                    val hijo = relajar(nodo.extra + rama) ?: continue
                    if (hijo.cota < zInc - tolPoda) cola.add(hijo)
                }
            }
        } catch (_: NoAcotadoInterno) {
            return Resultado.fallo(ErrorNumerico.NoAcotado("una rama de la relajación no está acotada"), iteraciones = pivotes)
        } catch (_: LimiteInterno) {
            return Resultado.fallo(ErrorNumerico.NoConverge(pivotes, pivotes, "el símplex de un nodo no terminó"), iteraciones = pivotes)
        }
        val mejorCota = cola.minOfOrNull { it.cota }
        val inc = incumbente
        if (limite && mejorCota != null && mejorCota < zInc - tolPoda) {
            val detalle = if (inc != null) {
                val diferencia = abs(signo * zInc - signo * mejorCota)
                "se alcanzó el límite de ${op.maxNodos} nodos sin demostrar el óptimo: la mejor solución entera hallada da z = ${f3(signo * zInc)}, la cota es ${f3(signo * mejorCota)} (diferencia ${f3(diferencia)})"
            } else {
                "se alcanzó el límite de ${op.maxNodos} nodos sin hallar ninguna solución entera (la cota es ${f3(signo * mejorCota)})"
            }
            return Resultado.fallo(ErrorNumerico.NoConverge(nodos, op.maxNodos, detalle), mejorParcial = inc?.let { Valor.Vector(it) }, iteraciones = nodos)
        }
        if (inc == null) {
            return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("no hay ninguna solución entera: la relajación lineal es factible, pero ninguna de sus ramas con valores enteros lo es"), iteraciones = nodos)
        }
        val z = p.valor(inc)
        val m = p.restricciones.size
        val actividad = DoubleArray(m) { i -> p.restricciones[i].coeficientes.indices.sumOf { j -> p.restricciones[i].coeficientes[j] * inc[j] } }
        val terminos = DoubleArray(m) { p.restricciones[it].termino }
        val holguras = DoubleArray(m) { i -> if (p.restricciones[i].sentido == SentidoRestriccion.MAYOR_IGUAL) actividad[i] - terminos[i] else terminos[i] - actividad[i] }
        var violacion = 0.0
        for (i in 0 until m) {
            val r = p.restricciones[i]
            var escala = abs(r.termino)
            for (j in 0 until p.n) escala += abs(r.coeficientes[j] * inc[j])
            val v = when (r.sentido) {
                SentidoRestriccion.MENOR_IGUAL -> max(0.0, actividad[i] - r.termino)
                SentidoRestriccion.MAYOR_IGUAL -> max(0.0, r.termino - actividad[i])
                SentidoRestriccion.IGUAL -> abs(actividad[i] - r.termino)
            }
            if (escala > 0.0) violacion = max(violacion, v / escala)
        }
        val superada = violacion <= 1e-9
        val avisos = buildList {
            add(Aviso(CodigoAviso.GENERAL, "Óptimo entero demostrado tras resolver $nodos problemas lineales (nodos); la relajación lineal daba z = ${f3(relajacion)}."))
            add(Aviso(CodigoAviso.GENERAL, "En un problema entero no hay precios sombra ni rangos de sensibilidad: el óptimo no cambia de forma continua con los datos."))
            if (!superada) add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Al redondear las variables enteras la solución viola alguna restricción en ${"%.2e".formatearRaiz(violacion)} (relativo)."))
        }
        return Resultado.exito(
            ResultadoEntero(p.nombres, inc, z, actividad, terminos, holguras, nodos, relajacion, z, 0.0),
            CriterioParada.MetodoDirecto, MetodoId.OPT_PROGRAMACION_ENTERA,
            residuo = Residuo(violacion, 1.0, "máxima violación relativa de las restricciones"),
            iteraciones = nodos, avisos = avisos,
            comprobacion = Comprobacion("factibilidad de la solución entera redondeada", superada, violacion),
        )
    }

    private class NoAcotadoInterno : ExcepcionLigera(null)
    private class LimiteInterno : ExcepcionLigera(null)
}
