package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.core.plataforma.ExcepcionComprobadaLigera
import java.lang.Math
import java.lang.System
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** Los elementos admitidos: resistencia, bobina, condensador y fuentes independientes de tensión y de corriente. */
enum class TipoElemento { R, L, C, V, I }

/** Una fuente senoidal offset + amplitud·sin(2πf·t + fase) (convenio SPICE, fase en grados). */
class SenoFuente(val offset: Double, val amplitud: Double, val frecuencia: Double, val faseGrados: Double)

/**
 * El valor de una fuente: [dc] en continua (y para t ≥ 0 en el transitorio, si no es senoidal), la parte alterna [acAmplitud]∠[acFaseGrados]
 * (amplitud de pico, referencia coseno) para los análisis de alterna y de Bode, y la forma de onda [seno] del transitorio.
 */
class FuenteCircuito(val dc: Double, val acAmplitud: Double, val acFaseGrados: Double, val tieneAc: Boolean, val seno: SenoFuente?)

/**
 * Un elemento de la lista de conexiones: [nodoA] es el terminal + (la corriente de un elemento se mide de A a B por dentro de él; la de una fuente
 * de tensión, la que entrega por su terminal +). [a] y [b] son los índices de nodo (0 = tierra). [valor]: ohmios, henrios o faradios (en una
 * fuente, su valor de continua). [ic]: la condición inicial (tensión del condensador o corriente de la bobina).
 */
class ElementoCircuito internal constructor(
    val nombre: String,
    val tipo: TipoElemento,
    val nodoA: String,
    val nodoB: String,
    val a: Int,
    val b: Int,
    val valor: Double,
    val fuente: FuenteCircuito?,
    val ic: Double?,
    val linea: Int,
)

/** Un circuito leído: sus [nodos] sin la tierra (en el orden en que aparecen; el nodo i tiene índice i + 1) y sus [elementos]. */
class Circuito internal constructor(val nodos: List<String>, val elementos: List<ElementoCircuito>, val avisos: List<Aviso>) : ConSalidas {
    internal val porNombre: Map<String, ElementoCircuito> = elementos.associateBy { it.nombre.lowercase() }

    fun elemento(nombre: String): ElementoCircuito? = porNombre[nombre.lowercase()]

    /** El índice de un nodo (0 = tierra), o null si no existe. */
    fun indiceNodo(nombre: String): Int? = if (Circuitos.esTierra(nombre)) 0 else nodos.indexOf(nombre).takeIf { it >= 0 }?.plus(1)

    override fun salidas(): List<Salida> = listOf(Salida("valores de los elementos", Valor.Vector(DoubleArray(elementos.size) { elementos[it].valor })))
}

/** Punto de operación en continua: tensiones de nodo, y tensión, corriente y potencia ABSORBIDA de cada elemento. */
class SolucionContinua internal constructor(
    val circuito: Circuito,
    private val v: DoubleArray,
    private val vElem: DoubleArray,
    private val iElem: DoubleArray,
    private val pElem: DoubleArray,
) : ConSalidas {
    fun tension(nodo: String): Double? = circuito.indiceNodo(nodo)?.let { v[it] }

    /** La corriente de A a B por dentro del elemento; en una fuente de tensión, la que entrega por su terminal +. */
    fun corriente(nombre: String): Double? = indice(nombre)?.let { iElem[it] }
    fun tensionElemento(nombre: String): Double? = indice(nombre)?.let { vElem[it] }

    /** La potencia que absorbe (negativa si la entrega). */
    fun potencia(nombre: String): Double? = indice(nombre)?.let { pElem[it] }

    private fun indice(nombre: String): Int? = circuito.elemento(nombre)?.let { circuito.elementos.indexOf(it) }

    override fun salidas(): List<Salida> = listOf(
        Salida("tensiones de nodo", Valor.Vector(DoubleArray(circuito.nodos.size) { v[it + 1] })),
        Salida("elementos (V, I, P)", Valor.Tabla(listOf("V", "I", "P"), circuito.elementos.indices.map { doubleArrayOf(vElem[it], iElem[it], pElem[it]) })),
    )
}

/**
 * Régimen senoidal permanente a [frecuencia] (Hz): fasores de amplitud de pico. [impedanciaEntrada]: la que ve la primera fuente activa
 * ([fuenteEntrada]) con las demás anuladas. [potenciaActiva], [potenciaReactiva]: las que entregan todas las fuentes (½·Re y ½·Im de V·I*).
 */
class SolucionAlterna internal constructor(
    val circuito: Circuito,
    val frecuencia: Double,
    private val vRe: DoubleArray,
    private val vIm: DoubleArray,
    private val ieRe: DoubleArray,
    private val ieIm: DoubleArray,
    private val veRe: DoubleArray,
    private val veIm: DoubleArray,
    val impedanciaEntrada: Valor.Complejo?,
    val fuenteEntrada: String?,
    val potenciaActiva: Double,
    val potenciaReactiva: Double,
    val factorPotencia: Double?,
) : ConSalidas {
    fun tension(nodo: String): Valor.Complejo? = circuito.indiceNodo(nodo)?.let { Valor.Complejo(vRe[it], vIm[it]) }
    fun corriente(nombre: String): Valor.Complejo? = indice(nombre)?.let { Valor.Complejo(ieRe[it], ieIm[it]) }
    fun tensionElemento(nombre: String): Valor.Complejo? = indice(nombre)?.let { Valor.Complejo(veRe[it], veIm[it]) }

    /** S = ½·V·I* que absorbe el elemento (en una fuente, con la corriente que entrega cambiada de signo). */
    fun potenciaCompleja(nombre: String): Valor.Complejo? = indice(nombre)?.let {
        val e = circuito.elementos[it]
        val s = if (e.tipo == TipoElemento.V) -1.0 else 1.0
        Valor.Complejo(0.5 * s * (veRe[it] * ieRe[it] + veIm[it] * ieIm[it]), 0.5 * s * (veIm[it] * ieRe[it] - veRe[it] * ieIm[it]))
    }

    private fun indice(nombre: String): Int? = circuito.elemento(nombre)?.let { circuito.elementos.indexOf(it) }

    override fun salidas(): List<Salida> = listOf(
        Salida("fasores de tensión de nodo", Valor.VectorComplejo(DoubleArray(circuito.nodos.size) { vRe[it + 1] }, DoubleArray(circuito.nodos.size) { vIm[it + 1] })),
        Salida(
            "elementos (|V|, fase V, |I|, fase I)",
            Valor.Tabla(listOf("|V|", "fase V (°)", "|I|", "fase I (°)"), circuito.elementos.indices.map {
                doubleArrayOf(hypot(veRe[it], veIm[it]), grados(veRe[it], veIm[it]), hypot(ieRe[it], ieIm[it]), grados(ieRe[it], ieIm[it]))
            }),
        ),
    )

    private fun grados(re: Double, im: Double) = if (re == 0.0 && im == 0.0) 0.0 else atan2(im, re) * 180 / PI
}

/** El máximo interior de |H|: su frecuencia (Hz) y su valor en dB. */
class PicoBode(val frecuencia: Double, val db: Double)

/**
 * Diagrama de Bode de H(f) = [salida]/[entrada] (la entrada con amplitud 1 y las demás fuentes anuladas): [frecuencias] logarítmicas, [magnitudDb]
 * y [fase] (grados, desenrollada). [pico]: el máximo interior (resonancia), afinado donde d|H|²/df = 0. [cortes]: las frecuencias donde |H| cae a
 * 1/√2 del máximo (−3,0103 dB). [q] = f₀/(f₂ − f₁) si hay pico con un corte a cada lado.
 */
class DiagramaBode internal constructor(
    val entrada: String,
    val salida: String,
    val frecuencias: DoubleArray,
    val magnitudDb: DoubleArray,
    val fase: DoubleArray,
    val pico: PicoBode?,
    val cortes: List<Double>,
    val q: Double?,
    private val h: (Double) -> DoubleArray,
) : ConSalidas {
    /** H a la frecuencia [f] (Hz), evaluada de nuevo (no interpolada). */
    fun evaluar(f: Double): Valor.Complejo = h(f).let { Valor.Complejo(it[0], it[1]) }

    override fun salidas(): List<Salida> = listOf(
        Salida("Bode (f, dB, fase)", Valor.Tabla(listOf("f", "dB", "fase (°)"), frecuencias.indices.map { doubleArrayOf(frecuencias[it], magnitudDb[it], fase[it]) })),
        Salida("frecuencias de corte", Valor.Vector(cortes.toDoubleArray())),
    )
}

/** Cómo empieza el transitorio: desde el REPOSO (condensadores descargados y bobinas sin corriente, salvo IC=) o desde el punto de operación en CONTINUA. */
enum class InicioTransitorio { REPOSO, CONTINUA }

/**
 * El transitorio en los instantes guardados [t] (como mucho unos [Circuitos.MAX_SALIDA]): tensiones de nodo y corriente de cada elemento, y el
 * balance de energía: [energiaFuentes] (trabajo entregado desde t = 0), [energiaDisipada] (en las resistencias) y [energiaAlmacenada]
 * (½Li² + ½Cv²). [residuoBalance] = máx|W_fuentes − W_R − (E − E₀)| relativo a la mayor de las tres.
 */
class SolucionTransitoria internal constructor(
    val circuito: Circuito,
    val t: DoubleArray,
    private val v: List<DoubleArray>,
    private val i: List<DoubleArray>,
    val energiaFuentes: DoubleArray,
    val energiaDisipada: DoubleArray,
    val energiaAlmacenada: DoubleArray,
    val residuoBalance: Double,
    val pasos: Int,
    val paso: Double,
) : ConSalidas {
    fun tension(nodo: String, k: Int): Double? = circuito.indiceNodo(nodo)?.let { v[k][it] }

    /** La corriente de A a B por dentro del elemento; en una fuente de tensión, la que entrega por su terminal +. */
    fun corriente(nombre: String, k: Int): Double? = indice(nombre)?.let { e -> i[k][e].let { if (circuito.elementos[e].tipo == TipoElemento.V) -it else it } }
    fun tensionElemento(nombre: String, k: Int): Double? = indice(nombre)?.let { e -> circuito.elementos[e].let { v[k][it.a] - v[k][it.b] } }

    private fun indice(nombre: String): Int? = circuito.elemento(nombre)?.let { circuito.elementos.indexOf(it) }

    override fun salidas(): List<Salida> {
        val c = circuito
        val cols = listOf("t") + c.nodos.map { "V($it)" } + c.elementos.map { "I(${it.nombre})" }
        return listOf(
            Salida("transitorio", Valor.Tabla(cols, t.indices.map { k ->
                DoubleArray(cols.size) { col ->
                    when {
                        col == 0 -> t[k]
                        col <= c.nodos.size -> v[k][col]
                        else -> corriente(c.elementos[col - 1 - c.nodos.size].nombre, k)!!
                    }
                }
            })),
            Salida("energía (t, fuentes, disipada, almacenada)", Valor.Tabla(listOf("t", "W fuentes", "W R", "E"), t.indices.map { doubleArrayOf(t[it], energiaFuentes[it], energiaDisipada[it], energiaAlmacenada[it]) })),
        )
    }
}

/**
 * **Circuitos lineales** (fase 24A) por **análisis nodal modificado** (MNA; Ho, Ruehli y Brennan, «The modified nodal approach to network
 * analysis», 1975; Vlach y Singhal, *Computer Methods for Circuit Analysis and Design*, 1994): incógnitas = tensiones de nodo + la corriente de
 * cada fuente de tensión, bobina y condensador, con una ecuación de rama por elemento:
 * - **continua**: v = 0 en la bobina (cortocircuito), i = 0 en el condensador (abierto);
 * - **alterna** (fasores): v − iωL·i = 0, i − iωC·v = 0;
 * - **transitorio**: modelos compañeros del **trapecio** (como SPICE): v − (2L/h)·iₙ₊₁ = −(2L/h)·iₙ − vₙ y iₙ₊₁ − (2C/h)·vₙ₊₁ = −(2C/h)·vₙ − iₙ,
 *   con un **punto inicial consistente** en t = 0⁺ (el condensador como fuente de tensión v_C(0), la bobina como fuente de corriente i_L(0)).
 *   La energía se acumula con los valores medios de cada paso: con el trapecio, h·v̄·ī es exactamente ½C·Δ(v²) en un condensador y ½L·Δ(i²) en
 *   una bobina, y por el teorema de Tellegen el balance se cierra a la precisión de máquina.
 *
 * Antes de resolver se comprueba la estructura (un nodo sin camino a tierra; un lazo de fuentes de tensión, o de bobinas en continua o de
 * condensadores en t = 0⁺) para dar un mensaje que diga qué falla. El sistema complejo se equilibra por filas y columnas y se resuelve por LU con
 * pivoteo parcial.
 */
object Circuitos {
    const val MAX_ELEMENTOS = 1000
    const val MAX_PASOS = 1_000_000
    const val MAX_SALIDA = 2000
    const val MAX_PUNTOS_BODE = 20_000

    private const val EPS = 2.220446049250313e-16

    fun esTierra(nodo: String): Boolean = nodo == "0" || nodo.equals("gnd", ignoreCase = true) || nodo.equals("tierra", ignoreCase = true)

    // ---------------------------------------------------------------- lectura

    private val NUMERO = Regex("""^[+-]?(\d+(\.\d*)?|\.\d+)([eE][+-]?\d+)?""")

    private fun factor(c: Char): Double? = when (c) {
        'f', 'F' -> 1e-15
        'p', 'P' -> 1e-12
        'n', 'N' -> 1e-9
        'u', 'U', 'µ', 'μ' -> 1e-6
        'm', 'M' -> 1e-3
        'k', 'K' -> 1e3
        'g', 'G' -> 1e9
        't', 'T' -> 1e12
        else -> null
    }

    /**
     * Un valor con sufijo SPICE opcional (f p n u/µ m k meg g t, sin distinguir mayúsculas: «M» es mili, como en SPICE) y unidades que se ignoran
     * («10uF», «1kΩ», «5V»); null si no es un valor.
     */
    fun valor(texto: String): Double? {
        val m = NUMERO.find(texto) ?: return null
        val base = m.value.toDoubleOrNull() ?: return null
        var resto = texto.substring(m.value.length)
        var f = 1.0
        if (resto.lowercase().startsWith("meg")) {
            f = 1e6; resto = resto.substring(3)
        } else if (resto.isNotEmpty()) {
            factor(resto[0])?.let { f = it; resto = resto.substring(1) }
        }
        if (!resto.all { it.isLetter() }) return null
        val v = base * f
        return if (v.isFinite()) v else null
    }

    private class ErrorLectura(val linea: Int, val motivo: String) : ExcepcionComprobadaLigera(null)

    /** Lee una lista de conexiones (un elemento por línea; «*» o «#» empiezan un comentario; el nodo 0, «gnd» o «tierra» es la tierra). */
    fun leer(texto: String): Resultado<Circuito> {
        val elementos = ArrayList<ElementoCircuito>()
        val nodos = ArrayList<String>()
        val avisos = ArrayList<Aviso>()
        val nombres = HashSet<String>()
        try {
            texto.lines().forEachIndexed { k, cruda ->
                val linea = k + 1
                val sinComentario = cruda.substringBefore('#').trim()
                if (sinComentario.isEmpty() || sinComentario.startsWith("*")) return@forEachIndexed
                if (elementos.size >= MAX_ELEMENTOS) throw ErrorLectura(linea, "como mucho $MAX_ELEMENTOS elementos")
                val tok = sinComentario.split(Regex("\\s+"))
                if (tok.size < 4) throw ErrorLectura(linea, "faltan datos: se espera «nombre nodo nodo valor» (por ejemplo «R1 1 2 1k»)")
                val nombre = tok[0]
                val tipo = when (nombre[0].uppercaseChar()) {
                    'R' -> TipoElemento.R
                    'L' -> TipoElemento.L
                    'C' -> TipoElemento.C
                    'V' -> TipoElemento.V
                    'I' -> TipoElemento.I
                    else -> throw ErrorLectura(linea, "«$nombre»: el nombre de un elemento empieza por R, L, C, V o I")
                }
                if (!nombres.add(nombre.lowercase())) throw ErrorLectura(linea, "el nombre «$nombre» está repetido")
                val na = tok[1]
                val nb = tok[2]
                if (na == nb || (esTierra(na) && esTierra(nb))) throw ErrorLectura(linea, "«$nombre» tiene los dos terminales en el mismo nodo")
                fun indice(n: String): Int = if (esTierra(n)) 0 else (nodos.indexOf(n).takeIf { it >= 0 } ?: run { nodos.add(n); nodos.size - 1 }) + 1
                val ia = indice(na)
                val ib = indice(nb)
                when (tipo) {
                    TipoElemento.R, TipoElemento.L, TipoElemento.C -> {
                        val v = valor(tok[3]) ?: throw ErrorLectura(linea, "«${tok[3]}» no es un valor (un número con sufijo opcional: f p n u m k meg g t)")
                        if (!(v > 0)) throw ErrorLectura(linea, "el valor de «$nombre» debe ser positivo")
                        avisoSufijo(tok[3], linea, avisos)
                        var ic: Double? = null
                        for (extra in tok.drop(4)) {
                            if (tipo != TipoElemento.R && extra.uppercase().startsWith("IC=")) {
                                ic = valor(extra.substring(3)) ?: throw ErrorLectura(linea, "«$extra»: la condición inicial no es un número")
                            } else {
                                throw ErrorLectura(linea, "dato que sobra: «$extra»" + if (tipo != TipoElemento.R) " (¿IC=…?)" else "")
                            }
                        }
                        elementos.add(ElementoCircuito(nombre, tipo, na, nb, ia, ib, v, null, ic, linea))
                    }
                    TipoElemento.V, TipoElemento.I -> {
                        val f = leerFuente(tok.drop(3).joinToString(" "), linea, avisos)
                        elementos.add(ElementoCircuito(nombre, tipo, na, nb, ia, ib, f.dc, f, null, linea))
                    }
                }
            }
        } catch (e: ErrorLectura) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${e.linea}", e.motivo))
        }
        if (elementos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("circuito", "está vacío: escriba un elemento por línea, por ejemplo «V1 1 0 5»"))
        return Resultado.exito(Circuito(nodos, elementos, avisos), CriterioParada.Exacto, MetodoId.CIRC_CONTINUA, avisos = avisos)
    }

    private fun avisoSufijo(t: String, linea: Int, avisos: MutableList<Aviso>) {
        val m = NUMERO.find(t) ?: return
        val resto = t.substring(m.value.length)
        if (resto == "M") avisos.add(Aviso(CodigoAviso.GENERAL, "Línea $linea: «$t» se lee como mili (convenio SPICE); para mega escriba «meg»."))
        if (resto == "F") avisos.add(Aviso(CodigoAviso.GENERAL, "Línea $linea: «$t» se lee como femto (convenio SPICE); para faradios escriba el número solo."))
    }

    private val SENO = Regex("""(?i)SIN\s*\(([^)]*)\)""")

    private fun leerFuente(resto: String, linea: Int, avisos: MutableList<Aviso>): FuenteCircuito {
        var s = resto
        var seno: SenoFuente? = null
        SENO.find(s)?.let { m ->
            val args = m.groupValues[1].split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
            if (args.size !in 3..4) throw ErrorLectura(linea, "SIN necesita (offset amplitud frecuencia [fase en grados])")
            val v = args.map { valor(it) ?: throw ErrorLectura(linea, "«$it» no es un número en SIN(…)") }
            if (!(v[2] > 0)) throw ErrorLectura(linea, "la frecuencia de SIN debe ser positiva")
            seno = SenoFuente(v[0], v[1], v[2], v.getOrElse(3) { 0.0 })
            s = s.removeRange(m.range)
        }
        if (s.contains("SIN", ignoreCase = true)) throw ErrorLectura(linea, "SIN necesita (offset amplitud frecuencia [fase en grados])")
        val tok = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
        var dc: Double? = null
        var ac = 0.0
        var fase = 0.0
        var tieneAc = false
        var k = 0
        fun numero(i: Int, que: String): Double {
            val t = tok.getOrNull(i) ?: throw ErrorLectura(linea, "falta el valor después de $que")
            avisoSufijo(t, linea, avisos)
            return valor(t) ?: throw ErrorLectura(linea, "«$t» no es un número")
        }
        while (k < tok.size) {
            val t = tok[k]
            when {
                t.equals("DC", ignoreCase = true) -> { dc = numero(k + 1, "DC"); k += 2 }
                t.equals("AC", ignoreCase = true) -> {
                    ac = numero(k + 1, "AC"); tieneAc = true; k += 2
                    tok.getOrNull(k)?.let { valor(it) }?.let { fase = it; k++ }
                }
                k == 0 && valor(t) != null -> { avisoSufijo(t, linea, avisos); dc = valor(t); k++ }
                else -> throw ErrorLectura(linea, "dato no reconocido en la fuente: «$t» (se admite «5», «DC 5», «AC 1 [fase]» y «SIN(offset amplitud f [fase])»)")
            }
        }
        if (dc == null && !tieneAc && seno == null) throw ErrorLectura(linea, "falta el valor de la fuente")
        return FuenteCircuito(dc ?: seno?.offset ?: 0.0, ac, fase, tieneAc, seno)
    }

    // ---------------------------------------------------------------- estructura

    private enum class Modo { CONTINUA, ALTERNA, INICIAL, TRANSITORIO }

    private class UnionFind(n: Int) {
        val p = IntArray(n) { it }
        fun raiz(x: Int): Int { var r = x; while (p[r] != r) r = p[r]; var y = x; while (p[y] != r) { val s = p[y]; p[y] = r; y = s }; return r }
        fun unir(a: Int, b: Int): Boolean { val ra = raiz(a); val rb = raiz(b); if (ra == rb) return false; p[ra] = rb; return true }
    }

    private fun conduce(t: TipoElemento, modo: Modo): Boolean = when (t) {
        TipoElemento.R, TipoElemento.V -> true
        TipoElemento.L -> modo != Modo.INICIAL
        TipoElemento.C -> modo != Modo.CONTINUA
        TipoElemento.I -> false
    }

    private fun comoTension(t: TipoElemento, modo: Modo): Boolean = t == TipoElemento.V || (t == TipoElemento.L && modo == Modo.CONTINUA) || (t == TipoElemento.C && modo == Modo.INICIAL)

    /** Un nodo sin camino a tierra o un lazo de elementos que fijan la tensión: el error que lo explica, o null. */
    private fun estructura(c: Circuito, modo: Modo): ErrorNumerico? {
        val n = c.nodos.size + 1
        val lazo = UnionFind(n)
        for (e in c.elementos) {
            if (!comoTension(e.tipo, modo)) continue
            if (!lazo.unir(e.a, e.b)) {
                val r = lazo.raiz(e.a)
                val tipos = c.elementos.filter { comoTension(it.tipo, modo) && lazo.raiz(it.a) == r }.map { it.tipo }.toSet()
                val extra = buildString {
                    if (TipoElemento.L in tipos) append(" y bobinas (en continua una bobina es un cortocircuito)")
                    if (TipoElemento.C in tipos) append(" y condensadores (en t = 0⁺ un condensador no puede cambiar de tensión de golpe)")
                }
                return ErrorNumerico.ProblemaIncompatible("hay un lazo formado solo por fuentes de tensión$extra; lo cierra «${e.nombre}»")
            }
        }
        val uf = UnionFind(n)
        for (e in c.elementos) if (conduce(e.tipo, modo)) uf.unir(e.a, e.b)
        val aislados = (1 until n).filter { uf.raiz(it) != uf.raiz(0) }
        if (aislados.isEmpty()) return null
        val nodo = c.nodos[aislados[0] - 1]
        val todo = UnionFind(n)
        for (e in c.elementos) if (e.tipo != TipoElemento.I) todo.unir(e.a, e.b)
        val motivo = when {
            todo.raiz(aislados[0]) == todo.raiz(0) && modo == Modo.CONTINUA ->
                "el nodo «$nodo» solo se une al resto por condensadores o fuentes de corriente: en continua (condensador abierto) queda aislado y su tensión no está determinada"
            todo.raiz(aislados[0]) == todo.raiz(0) && modo == Modo.INICIAL ->
                "el nodo «$nodo» solo se une al resto por bobinas o fuentes de corriente: en t = 0⁺ su tensión no está determinada"
            else -> "el nodo «$nodo» no tiene ningún camino a tierra (nodo 0) a través de los elementos: su tensión no está determinada"
        }
        return ErrorNumerico.MatrizSingular(motivo)
    }

    // ---------------------------------------------------------------- sistema complejo

    /** LU con pivoteo parcial de un sistema complejo equilibrado por filas y columnas. */
    private class LuCompleja(val n: Int, val ar: DoubleArray, val ai: DoubleArray, val piv: IntArray, val fil: DoubleArray, val col: DoubleArray) {
        fun resolver(bRe: DoubleArray, bIm: DoubleArray): Pair<DoubleArray, DoubleArray> {
            val xr = DoubleArray(n) { bRe[it] * fil[it] }
            val xi = DoubleArray(n) { bIm[it] * fil[it] }
            // los intercambios se hicieron con filas enteras (también los multiplicadores): primero todos, después L (como dgetrs)
            for (k in 0 until n) {
                val p = piv[k]
                if (p != k) { var t = xr[k]; xr[k] = xr[p]; xr[p] = t; t = xi[k]; xi[k] = xi[p]; xi[p] = t }
            }
            for (k in 0 until n) {
                for (i in k + 1 until n) {
                    val lr = ar[i * n + k]; val li = ai[i * n + k]
                    if (lr == 0.0 && li == 0.0) continue
                    xr[i] -= lr * xr[k] - li * xi[k]
                    xi[i] -= lr * xi[k] + li * xr[k]
                }
            }
            for (k in n - 1 downTo 0) {
                var sr = xr[k]; var si = xi[k]
                for (j in k + 1 until n) {
                    val ur = ar[k * n + j]; val ui = ai[k * n + j]
                    sr -= ur * xr[j] - ui * xi[j]
                    si -= ur * xi[j] + ui * xr[j]
                }
                val dr = ar[k * n + k]; val di = ai[k * n + k]
                val d2 = dr * dr + di * di
                xr[k] = (sr * dr + si * di) / d2
                xi[k] = (si * dr - sr * di) / d2
            }
            for (j in 0 until n) { xr[j] *= col[j]; xi[j] *= col[j] }
            return xr to xi
        }
    }

    private fun factorizar(n: Int, ar0: DoubleArray, ai0: DoubleArray): LuCompleja? {
        val ar = ar0.copyOf()
        val ai = ai0.copyOf()
        val fil = DoubleArray(n)
        val col = DoubleArray(n)
        for (i in 0 until n) {
            var m = 0.0
            for (j in 0 until n) m = max(m, hypot(ar[i * n + j], ai[i * n + j]))
            if (m == 0.0) return null
            fil[i] = 1 / m
            for (j in 0 until n) { ar[i * n + j] *= fil[i]; ai[i * n + j] *= fil[i] }
        }
        for (j in 0 until n) {
            var m = 0.0
            for (i in 0 until n) m = max(m, hypot(ar[i * n + j], ai[i * n + j]))
            if (m == 0.0) return null
            col[j] = 1 / m
            for (i in 0 until n) { ar[i * n + j] *= col[j]; ai[i * n + j] *= col[j] }
        }
        val piv = IntArray(n)
        for (k in 0 until n) {
            var p = k
            var mejor = -1.0
            for (i in k until n) { val m = hypot(ar[i * n + k], ai[i * n + k]); if (m > mejor) { mejor = m; p = i } }
            if (!(mejor > 16 * n * EPS)) return null
            piv[k] = p
            if (p != k) for (j in 0 until n) {
                var t = ar[k * n + j]; ar[k * n + j] = ar[p * n + j]; ar[p * n + j] = t
                t = ai[k * n + j]; ai[k * n + j] = ai[p * n + j]; ai[p * n + j] = t
            }
            val dr = ar[k * n + k]; val di = ai[k * n + k]
            val d2 = dr * dr + di * di
            for (i in k + 1 until n) {
                val xr = ar[i * n + k]; val xi = ai[i * n + k]
                if (xr == 0.0 && xi == 0.0) continue
                val lr = (xr * dr + xi * di) / d2
                val li = (xi * dr - xr * di) / d2
                ar[i * n + k] = lr; ai[i * n + k] = li
                for (j in k + 1 until n) {
                    val ur = ar[k * n + j]; val ui = ai[k * n + j]
                    if (ur == 0.0 && ui == 0.0) continue
                    ar[i * n + j] -= lr * ur - li * ui
                    ai[i * n + j] -= lr * ui + li * ur
                }
            }
        }
        return LuCompleja(n, ar, ai, piv, fil, col)
    }

    /** Numeración de las incógnitas: el nodo k (1…N) es la k − 1; cada L, C y V tiene su corriente de rama (de A a B por dentro). */
    private class Indices(c: Circuito) {
        val nNodos = c.nodos.size
        val rama = IntArray(c.elementos.size) { -1 }
        val n: Int

        init {
            var k = nNodos
            c.elementos.forEachIndexed { i, e -> if (e.tipo != TipoElemento.R && e.tipo != TipoElemento.I) rama[i] = k++ }
            n = k
        }
    }

    /**
     * La matriz de MNA en un modo: [w] la frecuencia angular (alterna) y [h] el paso (transitorio). Las ecuaciones de nodo son «suma de corrientes
     * que salen = fuentes»; la de rama de cada L, C y V es la de su modelo en el modo.
     */
    private fun matriz(c: Circuito, ix: Indices, modo: Modo, w: Double, h: Double): Pair<DoubleArray, DoubleArray> {
        val n = ix.n
        val ar = DoubleArray(n * n)
        val ai = DoubleArray(n * n)
        fun suma(f: Int, col: Int, re: Double, im: Double = 0.0) { ar[f * n + col] += re; ai[f * n + col] += im }
        c.elementos.forEachIndexed { k, e ->
            val a = e.a - 1
            val b = e.b - 1
            when (e.tipo) {
                TipoElemento.R -> {
                    val g = 1 / e.valor
                    if (a >= 0) suma(a, a, g)
                    if (b >= 0) suma(b, b, g)
                    if (a >= 0 && b >= 0) { suma(a, b, -g); suma(b, a, -g) }
                }
                TipoElemento.I -> Unit
                else -> {
                    val r = ix.rama[k]
                    if (a >= 0) suma(a, r, 1.0)
                    if (b >= 0) suma(b, r, -1.0)
                    // ecuación de rama: α·(v_a − v_b) + β·i = …
                    var alfa = 0.0
                    var betaRe = 0.0
                    var betaIm = 0.0
                    when (e.tipo) {
                        TipoElemento.V -> alfa = 1.0
                        TipoElemento.L -> when (modo) {
                            Modo.CONTINUA -> alfa = 1.0
                            Modo.ALTERNA -> { alfa = 1.0; betaIm = -w * e.valor }
                            Modo.INICIAL -> betaRe = 1.0
                            Modo.TRANSITORIO -> { alfa = 1.0; betaRe = -2 * e.valor / h }
                        }
                        else -> when (modo) { // C
                            Modo.CONTINUA -> betaRe = 1.0
                            Modo.ALTERNA -> { betaRe = 1.0; alfa = Double.NaN } // α = −iωC (complejo): abajo
                            Modo.INICIAL -> alfa = 1.0
                            Modo.TRANSITORIO -> { betaRe = 1.0; alfa = -2 * e.valor / h }
                        }
                    }
                    if (alfa.isNaN()) {
                        if (a >= 0) suma(r, a, 0.0, -w * e.valor)
                        if (b >= 0) suma(r, b, 0.0, w * e.valor)
                    } else if (alfa != 0.0) {
                        if (a >= 0) suma(r, a, alfa)
                        if (b >= 0) suma(r, b, -alfa)
                    }
                    if (betaRe != 0.0 || betaIm != 0.0) suma(r, r, betaRe, betaIm)
                }
            }
        }
        return ar to ai
    }

    /** El lado derecho con el valor (complejo) de cada fuente y el término de rama de L y C (o null: 0). */
    private fun lado(c: Circuito, ix: Indices, fuente: (ElementoCircuito) -> DoubleArray?, rama: (Int, ElementoCircuito) -> Double): Pair<DoubleArray, DoubleArray> {
        val br = DoubleArray(ix.n)
        val bi = DoubleArray(ix.n)
        c.elementos.forEachIndexed { k, e ->
            when (e.tipo) {
                TipoElemento.V -> fuente(e)?.let { br[ix.rama[k]] = it[0]; bi[ix.rama[k]] = it[1] }
                TipoElemento.I -> fuente(e)?.let {
                    // corriente de A a B por dentro de la fuente: sale de A (resta) y entra en B (suma)
                    if (e.a > 0) { br[e.a - 1] -= it[0]; bi[e.a - 1] -= it[1] }
                    if (e.b > 0) { br[e.b - 1] += it[0]; bi[e.b - 1] += it[1] }
                }
                TipoElemento.L, TipoElemento.C -> br[ix.rama[k]] = rama(k, e)
                TipoElemento.R -> Unit
            }
        }
        return br to bi
    }

    private fun singular(c: Circuito, modo: Modo): ErrorNumerico =
        estructura(c, modo) ?: ErrorNumerico.MatrizSingular("el sistema del circuito no tiene solución única; revise los nodos y las fuentes")

    // ---------------------------------------------------------------- continua

    fun continua(c: Circuito, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SolucionContinua> {
        estructura(c, Modo.CONTINUA)?.let { return Resultado.fallo(it) }
        ctx.punto()
        val ix = Indices(c)
        ctx.reservarCeldas(4L * ix.n * ix.n)
        val (ar, ai) = matriz(c, ix, Modo.CONTINUA, 0.0, 0.0)
        val lu = factorizar(ix.n, ar, ai) ?: return Resultado.fallo(singular(c, Modo.CONTINUA))
        val (br, bi) = lado(c, ix, { doubleArrayOf(it.fuente!!.dc, 0.0) }) { _, _ -> 0.0 }
        val x = lu.resolver(br, bi).first
        val v = DoubleArray(c.nodos.size + 1) { if (it == 0) 0.0 else x[it - 1] }
        val ne = c.elementos.size
        val ve = DoubleArray(ne)
        val ie = DoubleArray(ne)
        val pe = DoubleArray(ne)
        c.elementos.forEachIndexed { k, e ->
            ve[k] = v[e.a] - v[e.b]
            val iab = when (e.tipo) {
                TipoElemento.R -> ve[k] / e.valor
                TipoElemento.I -> e.fuente!!.dc
                else -> x[ix.rama[k]]
            }
            pe[k] = ve[k] * iab
            ie[k] = if (e.tipo == TipoElemento.V) -iab else iab
        }
        val total = pe.sumOf { abs(it) }
        val discrepancia = if (total > 0) abs(pe.sum()) / total else 0.0
        return Resultado.exito(
            SolucionContinua(c, v, ve, ie, pe), CriterioParada.MetodoDirecto, MetodoId.CIRC_CONTINUA, avisos = c.avisos,
            comprobacion = Comprobacion("balance de potencias (Tellegen): Σ potencias absorbidas = 0", discrepancia < 1e-9, discrepancia),
        )
    }

    // ---------------------------------------------------------------- alterna

    /** El fasor (amplitud de pico, referencia coseno) de una fuente a la frecuencia [f], o null si no actúa a esa frecuencia. */
    private fun fasor(e: ElementoCircuito, f: Double): DoubleArray? {
        val fu = e.fuente ?: return null
        if (fu.tieneAc) return polar(fu.acAmplitud, fu.acFaseGrados)
        val s = fu.seno ?: return null
        return if (abs(s.frecuencia - f) <= 1e-12 * f) polar(s.amplitud, s.faseGrados - 90) else null
    }

    private fun polar(r: Double, grados: Double) = doubleArrayOf(r * cos(grados * PI / 180), r * sin(grados * PI / 180))

    /**
     * Régimen senoidal permanente a [frecuencia] Hz (si es null, la de la primera fuente senoidal). Cada fuente actúa con su parte AC o, si no la
     * tiene, con su SIN si es de esa frecuencia (SIN = amplitud∠(fase − 90°)).
     */
    fun alterna(c: Circuito, frecuencia: Double?, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SolucionAlterna> {
        val f = frecuencia ?: c.elementos.firstNotNullOfOrNull { it.fuente?.seno?.frecuencia }
            ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("frecuencia", "falta la frecuencia: ninguna fuente es senoidal (SIN)"))
        if (!(f > 0 && f.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("frecuencia", "debe ser positiva (para f = 0 use el análisis de continua)"))
        val avisos = ArrayList(c.avisos)
        val activas = c.elementos.filter { it.fuente != null && fasor(it, f)?.let { p -> p[0] != 0.0 || p[1] != 0.0 } == true }
        c.elementos.filter { it.fuente?.let { fu -> !fu.tieneAc && fu.seno != null } == true && fasor(it, f) == null }.forEach {
            avisos.add(Aviso(CodigoAviso.GENERAL, "La fuente «${it.nombre}» es senoidal de ${it.fuente!!.seno!!.frecuencia} Hz y no actúa a $f Hz: se toma como nula."))
        }
        if (activas.isEmpty()) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("ninguna fuente tiene parte alterna (AC) ni es senoidal (SIN) a $f Hz"))
        estructura(c, Modo.ALTERNA)?.let { return Resultado.fallo(it) }
        ctx.punto()
        val ix = Indices(c)
        ctx.reservarCeldas(4L * ix.n * ix.n)
        val w = 2 * PI * f
        val (ar, ai) = matriz(c, ix, Modo.ALTERNA, w, 0.0)
        val lu = factorizar(ix.n, ar, ai) ?: return Resultado.fallo(singular(c, Modo.ALTERNA))
        val (br, bi) = lado(c, ix, { fasor(it, f) }) { _, _ -> 0.0 }
        val (xr, xi) = lu.resolver(br, bi)
        val ne = c.elementos.size
        val vr = DoubleArray(c.nodos.size + 1) { if (it == 0) 0.0 else xr[it - 1] }
        val vi = DoubleArray(c.nodos.size + 1) { if (it == 0) 0.0 else xi[it - 1] }
        val ver = DoubleArray(ne)
        val vei = DoubleArray(ne)
        val ier = DoubleArray(ne)
        val iei = DoubleArray(ne)
        var p = 0.0
        var q = 0.0
        c.elementos.forEachIndexed { k, e ->
            ver[k] = vr[e.a] - vr[e.b]; vei[k] = vi[e.a] - vi[e.b]
            var ir: Double
            var ii: Double
            when (e.tipo) {
                TipoElemento.R -> { ir = ver[k] / e.valor; ii = vei[k] / e.valor }
                TipoElemento.I -> { val z = fasor(e, f) ?: doubleArrayOf(0.0, 0.0); ir = z[0]; ii = z[1] }
                else -> { ir = xr[ix.rama[k]]; ii = xi[ix.rama[k]] }
            }
            if (e.tipo == TipoElemento.V || e.tipo == TipoElemento.I) {
                // potencia entregada = −½·V·I* (con I de A a B por dentro)
                p -= 0.5 * (ver[k] * ir + vei[k] * ii)
                q -= 0.5 * (vei[k] * ir - ver[k] * ii)
            }
            if (e.tipo == TipoElemento.V) { ir = -ir; ii = -ii }
            ier[k] = ir; iei[k] = ii
        }
        // impedancia que ve la primera fuente activa, con las demás anuladas
        val ent = activas[0]
        val (b1r, b1i) = lado(c, ix, { if (it === ent) doubleArrayOf(1.0, 0.0) else null }) { _, _ -> 0.0 }
        val (yr, yi) = lu.resolver(b1r, b1i)
        val z: Valor.Complejo? = if (ent.tipo == TipoElemento.V) {
            val r = ix.rama[c.elementos.indexOf(ent)]
            val ir = -yr[r]
            val ii = -yi[r]
            val d = ir * ir + ii * ii
            if (d > 0) Valor.Complejo(ir / d, -ii / d) else null.also { avisos.add(Aviso(CodigoAviso.GENERAL, "La fuente «${ent.nombre}» no entrega corriente: su impedancia de carga es infinita.")) }
        } else {
            fun nodo(i: Int, arr: DoubleArray) = if (i == 0) 0.0 else arr[i - 1]
            Valor.Complejo(nodo(ent.b, yr) - nodo(ent.a, yr), nodo(ent.b, yi) - nodo(ent.a, yi))
        }
        val s = hypot(p, q)
        return Resultado.exito(
            SolucionAlterna(c, f, vr, vi, ier, iei, ver, vei, z, ent.nombre, p, q, if (s > 0) p / s else null),
            CriterioParada.MetodoDirecto, MetodoId.CIRC_ALTERNA, avisos = avisos,
        )
    }

    // ---------------------------------------------------------------- Bode

    /** Lo que mide la salida: H = Σ coef·x (más nada: las salidas admitidas son lineales en las incógnitas). */
    private class SalidaBode(val texto: String, val coef: Map<Int, Double>)

    private val SALIDA = Regex("""^\s*([VvIi])\s*\(\s*([^,()\s]+)\s*(?:,\s*([^,()\s]+)\s*)?\)\s*$""")

    private fun leerSalida(c: Circuito, ix: Indices, texto: String): SalidaBode? {
        val m = SALIDA.matchEntire(texto) ?: return null
        val tipo = m.groupValues[1].uppercase()
        val a = m.groupValues[2]
        val b = m.groupValues[3]
        val coef = HashMap<Int, Double>()
        if (tipo == "V") {
            val ia = c.indiceNodo(a) ?: throw IllegalArgumentException("el nodo «$a» no existe")
            val ib = if (b.isEmpty()) 0 else c.indiceNodo(b) ?: throw IllegalArgumentException("el nodo «$b» no existe")
            if (ia > 0) coef[ia - 1] = (coef[ia - 1] ?: 0.0) + 1
            if (ib > 0) coef[ib - 1] = (coef[ib - 1] ?: 0.0) - 1
        } else {
            if (b.isNotEmpty()) return null
            val e = c.elemento(a) ?: throw IllegalArgumentException("el elemento «$a» no existe")
            when (e.tipo) {
                TipoElemento.R -> { if (e.a > 0) coef[e.a - 1] = 1 / e.valor; if (e.b > 0) coef[e.b - 1] = (coef[e.b - 1] ?: 0.0) - 1 / e.valor }
                TipoElemento.I -> throw IllegalArgumentException("la corriente de una fuente de corriente es su propio valor")
                TipoElemento.V -> coef[ix.rama[c.elementos.indexOf(e)]] = -1.0
                else -> coef[ix.rama[c.elementos.indexOf(e)]] = 1.0
            }
        }
        return SalidaBode(texto.trim(), coef)
    }

    /**
     * Diagrama de Bode de [salida] («V(n)», «V(a,b)» o «I(elemento)») respecto a la fuente [entrada] (null: la primera de tensión) entre [fMin] y
     * [fMax] Hz con [puntosPorDecada]. El pico se afina con la derivada exacta de |H|² (dx/dω = −A⁻¹·(dA/dω)·x) y los cortes por bisección.
     */
    fun bode(
        c: Circuito,
        entrada: String?,
        salida: String,
        fMin: Double,
        fMax: Double,
        puntosPorDecada: Int,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<DiagramaBode> {
        val ent = if (entrada.isNullOrBlank()) {
            c.elementos.firstOrNull { it.tipo == TipoElemento.V } ?: c.elementos.firstOrNull { it.tipo == TipoElemento.I }
                ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("entrada", "el circuito no tiene fuentes"))
        } else {
            c.elemento(entrada.trim())?.takeIf { it.fuente != null }
                ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("entrada", "«${entrada.trim()}» no es una fuente (V o I) del circuito"))
        }
        if (!(fMin > 0 && fMax > fMin && fMax.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("frecuencias", "hace falta 0 < f mínima < f máxima"))
        if (puntosPorDecada !in 2..1000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos por década", "entre 2 y 1000"))
        val ix = Indices(c)
        val sal = try {
            leerSalida(c, ix, salida) ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("salida", "«$salida» no se entiende: escriba V(nodo), V(nodo,nodo) o I(elemento)"))
        } catch (e: IllegalArgumentException) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("salida", e.message ?: "no válida"))
        }
        val decadas = log10(fMax / fMin)
        val np = ceil(decadas * puntosPorDecada).toInt() + 1
        if (np > MAX_PUNTOS_BODE) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "como mucho $MAX_PUNTOS_BODE frecuencias"))
        estructura(c, Modo.ALTERNA)?.let { return Resultado.fallo(it) }
        ctx.reservarCeldas(4L * ix.n * ix.n + 4L * np)
        val (br, bi) = lado(c, ix, { if (it === ent) doubleArrayOf(1.0, 0.0) else null }) { _, _ -> 0.0 }

        class Evaluado(val hr: Double, val hi: Double, val gr: Double)

        /** H(f) y g = Re(H*·dH/dω) (∝ d|H|²/dω); null si el sistema es singular a esa frecuencia. */
        fun evaluar(f: Double, derivada: Boolean): Evaluado? {
            ctx.punto()
            val w = 2 * PI * f
            val (ar, ai) = matriz(c, ix, Modo.ALTERNA, w, 0.0)
            val lu = factorizar(ix.n, ar, ai) ?: return null
            val (xr, xi) = lu.resolver(br, bi)
            var hr = 0.0
            var hi = 0.0
            for ((k, v) in sal.coef) { hr += v * xr[k]; hi += v * xi[k] }
            if (!derivada) return Evaluado(hr, hi, 0.0)
            // dA/dω·x: en la fila de L, −iL·i; en la de C, −iC·(v_a − v_b)
            val dr = DoubleArray(ix.n)
            val di = DoubleArray(ix.n)
            c.elementos.forEachIndexed { k, e ->
                if (e.tipo != TipoElemento.L && e.tipo != TipoElemento.C) return@forEachIndexed
                val r = ix.rama[k]
                val (ur, ui) = if (e.tipo == TipoElemento.L) xr[r] to xi[r] else {
                    fun nodo(i: Int, arr: DoubleArray) = if (i == 0) 0.0 else arr[i - 1]
                    (nodo(e.a, xr) - nodo(e.b, xr)) to (nodo(e.a, xi) - nodo(e.b, xi))
                }
                // −i·valor·u  →  −dA·x en el lado derecho: +i·valor·u
                dr[r] = -e.valor * ui
                di[r] = e.valor * ur
            }
            val (yr, yi) = lu.resolver(dr, di)
            var dhr = 0.0
            var dhi = 0.0
            for ((k, v) in sal.coef) { dhr += v * yr[k]; dhi += v * yi[k] }
            return Evaluado(hr, hi, hr * dhr + hi * dhi)
        }

        val fs = DoubleArray(np) { if (it == np - 1) fMax else fMin * Math.pow(10.0, decadas * it / (np - 1)) }
        val mod = DoubleArray(np)
        val fase = DoubleArray(np)
        for (k in 0 until np) {
            if (k and 31 == 0) ctx.progreso(k.toDouble() / np, null)
            val e = evaluar(fs[k], false) ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("a f = ${fs[k]} Hz el sistema del circuito es singular"))
            mod[k] = hypot(e.hr, e.hi)
            if (mod[k] == 0.0) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("la salida ${sal.texto} es nula a f = ${fs[k]} Hz: la entrada no la afecta"))
            val a = atan2(e.hi, e.hr) * 180 / PI
            fase[k] = if (k == 0) a else {
                var d = a - fase[k - 1]
                while (d > 180) d -= 360
                while (d < -180) d += 360
                fase[k - 1] + d
            }
        }
        val avisos = ArrayList(c.avisos)
        // pico interior afinado donde g(ω) = 0
        val kMax = mod.indices.maxBy { mod[it] }
        var pico: PicoBode? = null
        var referencia = mod[kMax]
        if (kMax in 1 until np - 1) {
            var lo = ln(fs[kMax - 1])
            var hi = ln(fs[kMax + 1])
            val gLo = evaluar(exp(lo), true)?.gr
            val gHi = evaluar(exp(hi), true)?.gr
            if (gLo != null && gHi != null && gLo > 0 && gHi < 0) {
                repeat(200) {
                    if (hi - lo <= 4 * EPS * max(abs(lo), abs(hi))) return@repeat
                    val m = 0.5 * (lo + hi)
                    val g = evaluar(exp(m), true)?.gr ?: return@repeat
                    if (g > 0) lo = m else hi = m
                }
                val f0 = exp(0.5 * (lo + hi))
                val e = evaluar(f0, false)
                if (e != null) {
                    referencia = max(referencia, hypot(e.hr, e.hi))
                    pico = PicoBode(f0, 20 * log10(hypot(e.hr, e.hi)))
                }
            } else {
                pico = PicoBode(fs[kMax], 20 * log10(mod[kMax]))
                avisos.add(Aviso(CodigoAviso.GENERAL, "El pico no se ha podido afinar: se da la frecuencia de la muestra mayor."))
            }
        }
        // cortes a −3 dB del máximo
        val objetivo = referencia / sqrt(2.0)
        val cortes = ArrayList<Double>()
        for (k in 0 until np - 1) {
            val s0 = mod[k] - objetivo
            val s1 = mod[k + 1] - objetivo
            if (s0 == 0.0) { cortes.add(fs[k]); continue }
            if (s0 * s1 >= 0) continue
            var lo = ln(fs[k])
            var hi = ln(fs[k + 1])
            repeat(200) {
                if (hi - lo <= 4 * EPS * max(abs(lo), abs(hi))) return@repeat
                val m = 0.5 * (lo + hi)
                val e = evaluar(exp(m), false) ?: return@repeat
                if ((hypot(e.hr, e.hi) - objetivo) * s0 > 0) lo = m else hi = m
            }
            cortes.add(exp(0.5 * (lo + hi)))
        }
        if (mod[np - 1] - objetivo == 0.0) cortes.add(fs[np - 1])
        val q = pico?.let { p ->
            val f1 = cortes.lastOrNull { it < p.frecuencia }
            val f2 = cortes.firstOrNull { it > p.frecuencia }
            if (f1 != null && f2 != null) p.frecuencia / (f2 - f1) else null
        }
        if (kMax == 0 || kMax == np - 1) avisos.add(Aviso(CodigoAviso.GENERAL, "El máximo de |H| está en un extremo del barrido: no hay resonancia en [$fMin, $fMax] Hz y los cortes se miden respecto a ese extremo."))
        val db = DoubleArray(np) { 20 * log10(mod[it]) }
        val hFun: (Double) -> DoubleArray = { f -> evaluar(f, false)?.let { doubleArrayOf(it.hr, it.hi) } ?: doubleArrayOf(0.0, 0.0) }
        return Resultado.exito(
            DiagramaBode(ent.nombre, sal.texto, fs, db, fase, pico, cortes, q, hFun),
            CriterioParada.MetodoDirecto, MetodoId.CIRC_BODE, avisos = avisos,
        )
    }

    // ---------------------------------------------------------------- transitorio

    private fun valorEn(e: ElementoCircuito, t: Double): Double {
        val fu = e.fuente!!
        val s = fu.seno ?: return fu.dc
        return s.offset + s.amplitud * sin(2 * PI * s.frecuencia * t + s.faseGrados * PI / 180)
    }

    private class Integracion(
        val tiempos: DoubleArray,
        val v: List<DoubleArray>,
        val i: List<DoubleArray>,
        val wFuentes: DoubleArray,
        val wR: DoubleArray,
        val e: DoubleArray,
    )

    /**
     * El transitorio de 0 a [tFinal] con paso [paso] (se ajusta a un número entero de pasos) por el trapecio con modelos compañeros. Error estimado
     * repitiendo con h/2 (Richardson con orden 2).
     */
    fun transitorio(
        c: Circuito,
        tFinal: Double,
        paso: Double,
        inicio: InicioTransitorio = InicioTransitorio.REPOSO,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SolucionTransitoria> {
        if (!(tFinal > 0 && tFinal.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo"))
        if (!(paso > 0 && paso.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "debe ser positivo"))
        val nReal = ceil(tFinal / paso - 1e-9)
        if (nReal > MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso", "son ${nReal.roundToLong()} pasos; como mucho $MAX_PASOS (aumente h o reduzca el tiempo final)"))
        val n = max(1, nReal.toInt())
        val h = tFinal / n
        val avisos = ArrayList(c.avisos)
        if (abs(h - paso) > 1e-9 * paso) avisos.add(Aviso(CodigoAviso.GENERAL, "El paso se ajusta a h = $h para dar $n pasos enteros."))
        estructura(c, Modo.INICIAL)?.let { return Resultado.fallo(it) }
        estructura(c, Modo.TRANSITORIO)?.let { return Resultado.fallo(it) }
        val ix = Indices(c)
        ctx.reservarCeldas(8L * ix.n * ix.n + 4L * MAX_SALIDA * (ix.n + c.elementos.size))
        // estado inicial de condensadores y bobinas
        val x0 = DoubleArray(c.elementos.size) // v_C(0) o i_L(0)
        if (inicio == InicioTransitorio.CONTINUA) {
            val dc = when (val r = continua(c, ctx)) {
                is Resultado.Exito -> r.valor
                is Resultado.Fallo -> return Resultado.fallo(r.error)
            }
            c.elementos.forEachIndexed { k, e ->
                if (e.tipo == TipoElemento.C) x0[k] = dc.tensionElemento(e.nombre)!!
                if (e.tipo == TipoElemento.L) x0[k] = dc.corriente(e.nombre)!!
            }
        }
        c.elementos.forEachIndexed { k, e -> e.ic?.let { x0[k] = it } }
        val principal = integrar(c, ix, h, n, 1, x0, ctx) ?: return Resultado.fallo(singular(c, Modo.TRANSITORIO))
        // error estimado con h/2 en los mismos instantes
        var errorEst: ErrorEstimado? = null
        val salto = max(1, ceil(n.toDouble() / MAX_SALIDA).toInt())
        if (2L * n <= 2L * MAX_PASOS) {
            val fina = integrar(c, ix, h / 2, 2 * n, 2, x0, ctx)
            if (fina != null) {
                var d = 0.0
                var escala = 0.0
                for (k in principal.tiempos.indices) for (j in principal.v[k].indices) {
                    d = max(d, abs(principal.v[k][j] - fina.v[k][j]))
                    escala = max(escala, abs(principal.v[k][j]))
                }
                val est = d * 4 / 3
                errorEst = ErrorEstimado(est, if (escala > 0) est / escala else null, OrigenError.DIFERENCIA_ENTRE_MALLAS)
            }
        }
        val m = principal.tiempos.size
        var residuo = 0.0
        var escala = 0.0
        for (k in 0 until m) {
            residuo = max(residuo, abs(principal.wFuentes[k] - principal.wR[k] - (principal.e[k] - principal.e[0])))
            escala = max(escala, max(abs(principal.wFuentes[k]), max(abs(principal.wR[k]), abs(principal.e[k]))))
        }
        val rel = if (escala > 0) residuo / escala else 0.0
        if (salto > 1) avisos.add(Aviso(CodigoAviso.GENERAL, "Se guardan ${principal.tiempos.size} de los ${n + 1} instantes (uno de cada $salto)."))
        return Resultado.exito(
            SolucionTransitoria(c, principal.tiempos, principal.v, principal.i, principal.wFuentes, principal.wR, principal.e, rel, n, h),
            CriterioParada.PasosFijos(n.toLong()), MetodoId.CIRC_TRANSITORIO,
            errorEstimado = errorEst, iteraciones = n, avisos = avisos,
            comprobacion = Comprobacion("balance de energía: W fuentes = W disipada + ΔE almacenada", rel < 1e-9, rel),
        )
    }

    /**
     * Integra [n] pasos de [h]; guarda los instantes múltiplos de salto·[factor] (salto = ⌈n/factor / MAX_SALIDA⌉) y el último. [x0]: v_C(0) o
     * i_L(0) por elemento. Devuelve null si un sistema es singular.
     */
    private fun integrar(c: Circuito, ix: Indices, h: Double, n: Int, factor: Int, x0: DoubleArray, ctx: ContextoCalculo): Integracion? {
        val ne = c.elementos.size
        val nn = c.nodos.size
        // punto inicial consistente en t = 0⁺
        val (a0r, a0i) = matriz(c, ix, Modo.INICIAL, 0.0, h)
        val lu0 = factorizar(ix.n, a0r, a0i) ?: return null
        val (b0r, b0i) = lado(c, ix, { doubleArrayOf(valorEn(it, 0.0), 0.0) }) { k, _ -> x0[k] }
        var x = lu0.resolver(b0r, b0i).first
        val (atr, ati) = matriz(c, ix, Modo.TRANSITORIO, 0.0, h)
        val lu = factorizar(ix.n, atr, ati) ?: return null
        val salto = max(1, ceil((n / factor).toDouble() / MAX_SALIDA).toInt()) * factor
        val tiempos = ArrayList<Double>()
        val vs = ArrayList<DoubleArray>()
        val ies = ArrayList<DoubleArray>()
        val wfs = ArrayList<Double>()
        val wrs = ArrayList<Double>()
        val es = ArrayList<Double>()
        val vNodo = DoubleArray(nn + 1)
        val vEl = DoubleArray(ne)
        val iEl = DoubleArray(ne)
        val vElAnt = DoubleArray(ne)
        val iElAnt = DoubleArray(ne)
        fun estado(t: Double) {
            for (j in 1..nn) vNodo[j] = x[j - 1]
            c.elementos.forEachIndexed { k, e ->
                vEl[k] = vNodo[e.a] - vNodo[e.b]
                iEl[k] = when (e.tipo) {
                    TipoElemento.R -> vEl[k] / e.valor
                    TipoElemento.I -> valorEn(e, t)
                    else -> x[ix.rama[k]]
                }
            }
        }
        fun energia(): Double {
            var s = 0.0
            c.elementos.forEachIndexed { k, e ->
                if (e.tipo == TipoElemento.C) s += 0.5 * e.valor * vEl[k] * vEl[k]
                if (e.tipo == TipoElemento.L) s += 0.5 * e.valor * iEl[k] * iEl[k]
            }
            return s
        }
        estado(0.0)
        var wF = 0.0
        var wR = 0.0
        fun guardar(t: Double) {
            tiempos.add(t); vs.add(vNodo.copyOf()); ies.add(iEl.copyOf()); wfs.add(wF); wrs.add(wR); es.add(energia())
        }
        guardar(0.0)
        for (paso in 1..n) {
            if (paso and 255 == 0) { ctx.punto(); ctx.progreso(paso.toDouble() / n, null) }
            val t = if (paso == n) n * h else paso * h
            System.arraycopy(vEl, 0, vElAnt, 0, ne)
            System.arraycopy(iEl, 0, iElAnt, 0, ne)
            val (br, bi) = lado(c, ix, { doubleArrayOf(valorEn(it, t), 0.0) }) { k, e ->
                if (e.tipo == TipoElemento.L) -2 * e.valor / h * iElAnt[k] - vElAnt[k] else -2 * e.valor / h * vElAnt[k] - iElAnt[k]
            }
            x = lu.resolver(br, bi).first
            estado(t)
            // energía con los valores medios del paso (exacta para el trapecio)
            c.elementos.forEachIndexed { k, e ->
                val p = h * 0.25 * (vEl[k] + vElAnt[k]) * (iEl[k] + iElAnt[k])
                when (e.tipo) {
                    TipoElemento.R -> wR += p
                    TipoElemento.V, TipoElemento.I -> wF -= p
                    else -> Unit
                }
            }
            if (paso % salto == 0 || paso == n) guardar(t)
            if (!vNodo.all { it.isFinite() }) return null
        }
        return Integracion(tiempos.toDoubleArray(), vs, ies, wfs.toDoubleArray(), wrs.toDoubleArray(), es.toDoubleArray())
    }
}
