package es.rafael.calcnumerica.nativa.ui.enteros

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.numtheory.Bases
import es.rafael.calcnumerica.core.numtheory.Convergente
import es.rafael.calcnumerica.core.numtheory.EnteroGrande
import es.rafael.calcnumerica.core.numtheory.Euclides
import es.rafael.calcnumerica.core.numtheory.FilaEuclides
import es.rafael.calcnumerica.core.numtheory.Fraccion
import es.rafael.calcnumerica.core.numtheory.FraccionContinua
import es.rafael.calcnumerica.core.numtheory.Factorizacion
import es.rafael.calcnumerica.core.numtheory.LecturaBase
import es.rafael.calcnumerica.core.numtheory.LecturaEntera
import es.rafael.calcnumerica.core.numtheory.PollardBrent
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigInteger
import java.util.concurrent.atomic.AtomicBoolean

/** Lo que hace el módulo «Números enteros» (fase 21C). */
enum class OperacionEnteros { FACTORIZAR, EUCLIDES, FRACCION, BASES }

enum class CampoEnteros(@StringRes val nombre: Int) {
    N(R.string.ne_campo_n), A(R.string.ne_campo_a), B(R.string.ne_campo_b), X(R.string.ne_campo_x), TERMINOS(R.string.ne_campo_terminos),
    NUMERO(R.string.ne_campo_numero), DE_BASE(R.string.ne_campo_de_base), A_BASE(R.string.ne_campo_a_base),
}

data class EntradaEnteros(
    val operacion: OperacionEnteros = OperacionEnteros.FACTORIZAR,
    /** El entero que se factoriza (admite `2^67 - 1`). */
    val n: String = "600851475143",
    val a: String = "240",
    val b: String = "46",
    /** El número de la fracción continua: `355/113`, un decimal o cualquier expresión de la calculadora (`pi`, `sqrt(2)`). */
    val x: String = "pi",
    val terminos: String = "20",
    val numero: String = "255",
    val deBase: String = "10",
    val aBase: String = "2",
) {
    fun valor(c: CampoEnteros): String = when (c) {
        CampoEnteros.N -> n; CampoEnteros.A -> a; CampoEnteros.B -> b; CampoEnteros.X -> x; CampoEnteros.TERMINOS -> terminos
        CampoEnteros.NUMERO -> numero; CampoEnteros.DE_BASE -> deBase; CampoEnteros.A_BASE -> aBase
    }

    fun con(c: CampoEnteros, v: String): EntradaEnteros = when (c) {
        CampoEnteros.N -> copy(n = v); CampoEnteros.A -> copy(a = v); CampoEnteros.B -> copy(b = v); CampoEnteros.X -> copy(x = v)
        CampoEnteros.TERMINOS -> copy(terminos = v); CampoEnteros.NUMERO -> copy(numero = v); CampoEnteros.DE_BASE -> copy(deBase = v)
        CampoEnteros.A_BASE -> copy(aBase = v)
    }

    /** Los campos que usa la operación elegida. */
    fun campos(): List<CampoEnteros> = when (operacion) {
        OperacionEnteros.FACTORIZAR -> listOf(CampoEnteros.N)
        OperacionEnteros.EUCLIDES -> listOf(CampoEnteros.A, CampoEnteros.B)
        OperacionEnteros.FRACCION -> listOf(CampoEnteros.X, CampoEnteros.TERMINOS)
        OperacionEnteros.BASES -> listOf(CampoEnteros.NUMERO, CampoEnteros.DE_BASE, CampoEnteros.A_BASE)
    }
}

sealed interface SalidaEnteros {
    data object Nada : SalidaEnteros
    data class ErrorEntrada(val campo: CampoEnteros, val motivo: Motivo) : SalidaEnteros

    /** El cálculo no terminó (cancelado, límite de tiempo): el mensaje del error tipado. */
    data class Interrumpido(val mensaje: String) : SalidaEnteros

    data class Factores(val n: BigInteger, val factorizacion: Factorizacion, val duracionMs: Long) : SalidaEnteros
    data class Euclides(val a: BigInteger, val b: BigInteger, val filas: List<FilaEuclides>) : SalidaEnteros {
        val mcd: BigInteger get() = filas.lastOrNull()?.divisor ?: (a.abs().max(b.abs()))
        /** Los coeficientes de Bézout de la última fila (con 0 filas, b = 0: a = mcd·signo). */
        val s: BigInteger get() = filas.lastOrNull()?.s ?: BigInteger.valueOf(a.signum().toLong())
        val t: BigInteger get() = filas.lastOrNull()?.t ?: BigInteger.ZERO
    }

    /** [desdeDouble]: x no era una fracción exacta y se expandió el double guardado (los últimos términos dependen del redondeo). */
    data class FraccionContinua(val x: Fraccion, val desdeDouble: Boolean, val convergentes: List<Convergente>, val completa: Boolean) : SalidaEnteros

    data class EnBases(val valor: BigInteger, val deBase: Int, val aBase: Int, val texto: String) : SalidaEnteros {
        /** El número en las bases habituales (2, 8, 10, 16) y en la pedida. */
        val otras: List<Pair<Int, String>> get() = (listOf(2, 8, 10, 16) + aBase).distinct().sorted().map { it to Bases.escribir(valor, it) }
    }
}

data class EstadoEnteros(val entrada: EntradaEnteros = EntradaEnteros(), val salida: SalidaEnteros = SalidaEnteros.Nada, val enCurso: Boolean = false)

/**
 * La lógica del módulo, sin Android (se prueba en la JVM): lee el formulario y calcula. Los enteros son de cualquier tamaño (hasta 10 000
 * bits) y se escriben como expresión entera (`2^67 - 1`); la fracción continua admite además decimales, `p/q` y expresiones de la calculadora.
 */
object InterpreteEnteros {
    /** Tope de términos de la fracción continua. */
    const val MAX_TERMINOS = 200

    class FalloCampo(val campo: CampoEnteros, val motivo: Motivo) : Exception()

    private fun entero(campo: CampoEnteros, texto: String): BigInteger {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return when (val r = EnteroGrande.leer(texto)) {
            is LecturaEntera.Ok -> r.valor
            is LecturaEntera.Error -> throw FalloCampo(campo, Motivo.Texto("carácter ${r.posicion + 1}: ${r.mensaje}"))
        }
    }

    private fun pequeno(campo: CampoEnteros, texto: String, rango: IntRange): Int {
        val v = entero(campo, texto)
        if (v < BigInteger.valueOf(rango.first.toLong()) || v > BigInteger.valueOf(rango.last.toLong())) throw FalloCampo(campo, Motivo.Texto("debe estar entre ${rango.first} y ${rango.last}"))
        return v.toInt()
    }

    /** Calcula la operación de [e]; [ctx] permite cancelar la factorización. */
    fun calcular(e: EntradaEnteros, contexto: Contexto, ctx: ContextoCalculo): SalidaEnteros = try {
        when (e.operacion) {
            OperacionEnteros.FACTORIZAR -> {
                val n = entero(CampoEnteros.N, e.n)
                if (n.signum() == 0) throw FalloCampo(CampoEnteros.N, Motivo.Texto("0 no tiene factorización (es múltiplo de todos los primos)"))
                val inicio = System.nanoTime()
                val f = PollardBrent.factorizar(n, ctx)
                SalidaEnteros.Factores(n, f, (System.nanoTime() - inicio) / 1_000_000L)
            }
            OperacionEnteros.EUCLIDES -> {
                val a = entero(CampoEnteros.A, e.a)
                val b = entero(CampoEnteros.B, e.b)
                if (a.signum() == 0 && b.signum() == 0) throw FalloCampo(CampoEnteros.B, Motivo.Texto("mcd(0, 0) no está definido como divisor: escribe algún número distinto de 0"))
                SalidaEnteros.Euclides(a, b, Euclides.filas(a, b))
            }
            OperacionEnteros.FRACCION -> {
                if (e.x.isBlank()) throw FalloCampo(CampoEnteros.X, Motivo.Falta)
                val terminos = pequeno(CampoEnteros.TERMINOS, e.terminos, 1..MAX_TERMINOS)
                val (x, desdeDouble) = when (val r = EnteroGrande.leerFraccion(e.x)) {
                    is LecturaEntera.Ok -> r.valor to false
                    is LecturaEntera.Error -> {
                        val v = InterpreteRaices.escalar(e.x, contexto) ?: throw FalloCampo(CampoEnteros.X, Motivo.NoEsNumero)
                        if (!v.isFinite()) throw FalloCampo(CampoEnteros.X, Motivo.NoEsNumero)
                        Fraccion.deDouble(v) to true
                    }
                }
                val c = FraccionContinua.convergentes(x, terminos + 1)
                SalidaEnteros.FraccionContinua(x, desdeDouble, c.take(terminos), c.size <= terminos)
            }
            OperacionEnteros.BASES -> {
                val de = pequeno(CampoEnteros.DE_BASE, e.deBase, Bases.MIN..Bases.MAX)
                val a = pequeno(CampoEnteros.A_BASE, e.aBase, Bases.MIN..Bases.MAX)
                if (e.numero.isBlank()) throw FalloCampo(CampoEnteros.NUMERO, Motivo.Falta)
                val v = when (val r = Bases.leer(e.numero, de)) {
                    is LecturaBase.Ok -> r.valor
                    is LecturaBase.Error -> throw FalloCampo(CampoEnteros.NUMERO, Motivo.Texto("carácter ${r.posicion + 1}: ${r.mensaje}"))
                }
                if (v.bitLength() > EnteroGrande.MAX_BITS) throw FalloCampo(CampoEnteros.NUMERO, Motivo.Texto("el número tiene más de ${EnteroGrande.MAX_BITS} bits"))
                SalidaEnteros.EnBases(v, de, a, Bases.escribir(v, a))
            }
        }
    } catch (x: FalloCampo) {
        SalidaEnteros.ErrorEntrada(x.campo, x.motivo)
    }

    private val MAX_DOUBLE: BigInteger = BigInteger.ONE.shiftLeft(53)

    private fun cabe(v: BigInteger) = v.abs() <= MAX_DOUBLE

    /**
     * El resultado como variable, o `null` si no cabe sin perder cifras en los doubles de la calculadora (enteros > 2⁵³): la factorización
     * como matriz [primo, exponente], Euclides como [g, s, t], la fracción continua como tabla (k, a, p, q) y el número de Bases como entero
     * exacto (hasta 2⁶³ − 1, con su etiqueta).
     */
    fun comoValor(s: SalidaEnteros): Valor? = when (s) {
        is SalidaEnteros.Factores -> {
            val f = s.factorizacion
            if (!f.completa || f.factores.isEmpty() || !f.factores.all { cabe(it.primo) }) null
            else {
                val filas = (if (f.signo < 0) listOf(doubleArrayOf(-1.0, 1.0)) else emptyList()) + f.factores.map { doubleArrayOf(it.primo.toDouble(), it.exponente.toDouble()) }
                Valor.Matriz(filas.size, 2, DoubleArray(filas.size * 2) { filas[it / 2][it % 2] })
            }
        }
        is SalidaEnteros.Euclides -> if (listOf(s.mcd, s.s, s.t).all(::cabe)) Valor.Vector(doubleArrayOf(s.mcd.toDouble(), s.s.toDouble(), s.t.toDouble())) else null
        is SalidaEnteros.FraccionContinua ->
            if (s.convergentes.all { cabe(it.termino) && cabe(it.p) && cabe(it.q) }) {
                Valor.Tabla(listOf("k", "a", "p", "q"), s.convergentes.map { doubleArrayOf(it.k.toDouble(), it.termino.toDouble(), it.p.toDouble(), it.q.toDouble()) })
            } else null
        is SalidaEnteros.EnBases -> if (s.valor.bitLength() <= 63) s.valor.toLong().let { Valor.Escalar(it.toDouble(), Exacto.Racional(it, 1)) } else null
        else -> null
    }

    /** El nombre que se sugiere al guardar. */
    fun nombreBase(s: SalidaEnteros): String = when (s) {
        is SalidaEnteros.Factores -> "F"
        is SalidaEnteros.Euclides -> "bezout"
        is SalidaEnteros.FraccionContinua -> "fc"
        is SalidaEnteros.EnBases -> "n"
        else -> "r"
    }
}

/** Módulo «Números enteros» (fase 21C): factorización paso a paso, Euclides fila a fila, convergentes y bases de 2 a 36. */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploEnterosNombrado(@StringRes val nombre: Int, val operacion: OperacionEnteros, val ajuste: (EntradaEnteros) -> EntradaEnteros = { it }) {
    MERSENNE(R.string.ent_ej_mersenne, OperacionEnteros.FACTORIZAR),
    EUCLIDES(R.string.ent_ej_euclides, OperacionEnteros.EUCLIDES),
    PI(R.string.ent_ej_pi, OperacionEnteros.FRACCION),
    BINARIO(R.string.ent_ej_binario, OperacionEnteros.BASES),
    PRIMO(R.string.ent_ej_primo, OperacionEnteros.FACTORIZAR, { it.copy(n = "2^61 - 1") }),
    RAIZ2(R.string.ent_ej_raiz2, OperacionEnteros.FRACCION, { it.copy(x = "sqrt(2)") }),
    HEXADECIMAL(R.string.ent_ej_hexadecimal, OperacionEnteros.BASES, { it.copy(numero = "48879", aBase = "16") }),
}

/** Qué muestra cada ejemplo. */
val EjemploEnterosNombrado.queMuestra: Int
    get() = when (this) {
    EjemploEnterosNombrado.MERSENNE -> R.string.ent_qm_mersenne
    EjemploEnterosNombrado.EUCLIDES -> R.string.ent_qm_euclides
    EjemploEnterosNombrado.PI -> R.string.ent_qm_pi
    EjemploEnterosNombrado.BINARIO -> R.string.ent_qm_binario
    EjemploEnterosNombrado.PRIMO -> R.string.ent_qm_primo
    EjemploEnterosNombrado.RAIZ2 -> R.string.ent_qm_raiz2
    EjemploEnterosNombrado.HEXADECIMAL -> R.string.ent_qm_hexadecimal
    }

class EnterosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoEnteros())
    val estado: StateFlow<EstadoEnteros> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null

    fun cambiar(entrada: EntradaEnteros) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Rellena la operación con su ejemplo del plan: 2⁶⁷ − 1 (Cole), Euclides de 240 y 46, π y 255 en binario. */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.operacion) {
                OperacionEnteros.FACTORIZAR -> e.copy(n = "2^67 - 1")
                OperacionEnteros.EUCLIDES -> e.copy(a = "240", b = "46")
                OperacionEnteros.FRACCION -> e.copy(x = "pi", terminos = "10")
                OperacionEnteros.BASES -> e.copy(numero = "255", deBase = "10", aBase = "2")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploEnterosNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(InterpreteEnteros.nombreBase(_estado.value.salida))

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() {
        cancelado?.set(true)
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        cancelar()
        trabajo?.cancel()
        val bandera = AtomicBoolean(false)
        cancelado = bandera
        val limites: Limites = sesion.limites
        _estado.update { it.copy(salida = SalidaEnteros.Nada, enCurso = true) }
        trabajo = viewModelScope.launch {
            val salida = withContext(Dispatchers.Default) {
                val ctx = ContextoLimitado(limites, cancelado = { bandera.get() })
                try {
                    InterpreteEnteros.calcular(entrada, sesion.interprete.contexto, ctx)
                } catch (e: InterrupcionCalculo) {
                    SalidaEnteros.Interrumpido(e.error.mensaje)
                }
            }
            if (!bandera.get() || salida is SalidaEnteros.Interrumpido) _estado.update { it.copy(salida = salida, enCurso = false) }
        }
    }
}
