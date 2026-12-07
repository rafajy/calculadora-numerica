package es.rafael.calcnumerica.nativa.ui.exacta

import es.rafael.calcnumerica.core.plataforma.toDouble
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.linalg.Espacios
import es.rafael.calcnumerica.core.linalg.GaussJordanExacto
import es.rafael.calcnumerica.core.linalg.GramSchmidtLab
import es.rafael.calcnumerica.core.linalg.MatrizRacional
import es.rafael.calcnumerica.core.linalg.OperacionElemental
import es.rafael.calcnumerica.core.linalg.Racional
import es.rafael.calcnumerica.core.linalg.Reduccion
import es.rafael.calcnumerica.core.linalg.ResultadoGramSchmidt
import es.rafael.calcnumerica.core.linalg.SolucionGeneral
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** Lo que hace el módulo «Álgebra exacta» (fase 21H). */
enum class OperacionExacta { ESCALONADA, ESPACIOS, INVERSA, SISTEMA, GRAM_SCHMIDT }

enum class CampoExacta(@StringRes val nombre: Int) { A(R.string.ex_campo_a), B(R.string.ex_campo_b) }

/** [a]: la matriz (texto con fracciones, o el nombre de una variable); [b]: el término independiente de un sistema; [pasos]: anotar cada operación. */
data class EntradaExacta(
    val operacion: OperacionExacta = OperacionExacta.ESCALONADA,
    val a: String = "2, 1, -1\n-3, -1, 2\n-2, 1, 2",
    val b: String = "8; -11; -3",
    val pasos: Boolean = true,
) {
    fun valor(c: CampoExacta) = when (c) { CampoExacta.A -> a; CampoExacta.B -> b }
    fun con(c: CampoExacta, v: String) = when (c) { CampoExacta.A -> copy(a = v); CampoExacta.B -> copy(b = v) }
    fun campos(): List<CampoExacta> = if (operacion == OperacionExacta.SISTEMA) listOf(CampoExacta.A, CampoExacta.B) else listOf(CampoExacta.A)

    /** Los ejemplos del plan: Hilbert 4 (inversa), el núcleo de 1…9, un sistema incompatible y la matriz de Läuchli. */
    fun ejemplo(): EntradaExacta = when (operacion) {
        OperacionExacta.ESCALONADA -> copy(a = "0, 2, 4\n1, 1, 1\n2, 4, 6")
        OperacionExacta.ESPACIOS -> copy(a = "1, 2, 3\n4, 5, 6\n7, 8, 9")
        OperacionExacta.INVERSA -> copy(a = "1, 1/2, 1/3, 1/4\n1/2, 1/3, 1/4, 1/5\n1/3, 1/4, 1/5, 1/6\n1/4, 1/5, 1/6, 1/7")
        OperacionExacta.SISTEMA -> copy(a = "1, 1\n1, 1", b = "1; 2")
        OperacionExacta.GRAM_SCHMIDT -> copy(a = "1, 1, 1\n1e-8, 0, 0\n0, 1e-8, 0\n0, 0, 1e-8")
    }
}

sealed interface SalidaExacta {
    data object Nada : SalidaExacta
    data class ErrorEntrada(val campo: CampoExacta, val motivo: Motivo) : SalidaExacta
    data class Interrumpido(val mensaje: String) : SalidaExacta
    data class Escalonada(val r: Reduccion) : SalidaExacta
    data class EspaciosA(val e: Espacios) : SalidaExacta

    /** [inversa] `null`: A es singular (con el rango que se halló). */
    data class Inversa(val r: Reduccion, val inversa: MatrizRacional?) : SalidaExacta
    data class Sistema(val s: SolucionGeneral) : SalidaExacta
    data class GramSchmidt(val clasico: ResultadoGramSchmidt, val modificado: ResultadoGramSchmidt) : SalidaExacta
}

data class EstadoExacta(
    val entrada: EntradaExacta = EntradaExacta(),
    val salida: SalidaExacta = SalidaExacta.Nada,
    val enCurso: Boolean = false,
    /** El paso que se ve (0: la matriz de partida). */
    val paso: Int = 0,
)

/** La lógica del módulo, sin Android. */
object InterpreteExacta {
    class FalloCampo(val campo: CampoExacta, val motivo: Motivo) : Exception()

    /** Una matriz del texto, o la variable con ese nombre (una matriz de Matrices guardada; sus doubles se leen como el decimal que se ve). */
    fun matriz(texto: String, contexto: Contexto, campo: CampoExacta = CampoExacta.A): MatrizRacional {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val t = texto.trim()
        if (Regex("""^[A-Za-z_][A-Za-z0-9_]*$""").matches(t)) {
            return when (val v = es.rafael.calcnumerica.core.expr.Interprete(contexto).valorDe(t)) {
                is Valor.Matriz -> if (v.esFinito()) MatrizRacional.deValor(v) else throw FalloCampo(campo, Motivo.Texto("la matriz «$t» tiene valores no finitos"))
                is Valor.Vector -> MatrizRacional.columna(v.aArray().map { Racional.deDouble(it) })
                is Valor.Escalar -> MatrizRacional(1, 1) { _, _ -> Racional.deDouble(v.valor) }
                null -> throw FalloCampo(campo, Motivo.Texto("no hay ninguna variable «$t»"))
                else -> throw FalloCampo(campo, Motivo.Texto("«$t» no es una matriz"))
            }
        }
        val (m, error) = MatrizRacional.analizar(t)
        return m ?: throw FalloCampo(campo, Motivo.Texto(error ?: ""))
    }

    private fun limite(m: MatrizRacional, pasos: Boolean) {
        val max = if (pasos) GaussJordanExacto.MAX_CON_PASOS else GaussJordanExacto.MAX_SIN_PASOS
        if (m.filas > max || m.columnas > max) {
            throw FalloCampo(CampoExacta.A, Motivo.Texto(if (pasos) "con pasos, como mucho $max×$max (sin pasos, hasta ${GaussJordanExacto.MAX_SIN_PASOS}×${GaussJordanExacto.MAX_SIN_PASOS})" else "como mucho $max×$max"))
        }
    }

    fun calcular(e: EntradaExacta, contexto: Contexto, ctx: ContextoCalculo): SalidaExacta = try {
        val a = matriz(e.a, contexto)
        limite(a, e.pasos)
        when (e.operacion) {
            OperacionExacta.ESCALONADA -> SalidaExacta.Escalonada(GaussJordanExacto.reducir(a, ctx, e.pasos))
            OperacionExacta.ESPACIOS -> SalidaExacta.EspaciosA(GaussJordanExacto.espacios(a, ctx, e.pasos))
            OperacionExacta.INVERSA -> {
                if (a.filas != a.columnas) throw FalloCampo(CampoExacta.A, Motivo.Texto("la inversa necesita una matriz cuadrada"))
                val (r, inv) = GaussJordanExacto.inversaConPasos(a, ctx, e.pasos)!!
                SalidaExacta.Inversa(r, inv)
            }
            OperacionExacta.SISTEMA -> {
                val b = matriz(e.b, contexto, CampoExacta.B)
                val v = when {
                    b.columnas == 1 -> List(b.filas) { b[it, 0] }
                    b.filas == 1 -> b.fila(0)
                    else -> throw FalloCampo(CampoExacta.B, Motivo.Texto("b es un vector: una fila o una columna"))
                }
                if (v.size != a.filas) throw FalloCampo(CampoExacta.B, Motivo.Texto("b debe tener ${a.filas} números, uno por fila de A"))
                SalidaExacta.Sistema(GaussJordanExacto.resolver(a, v, ctx, e.pasos))
            }
            OperacionExacta.GRAM_SCHMIDT -> {
                if (a.columnas > a.filas) throw FalloCampo(CampoExacta.A, Motivo.Texto("hacen falta al menos tantas filas como columnas"))
                val d = a.aValor()
                SalidaExacta.GramSchmidt(GramSchmidtLab.ortogonalizar(d, false), GramSchmidtLab.ortogonalizar(d, true))
            }
        }
    } catch (x: FalloCampo) {
        SalidaExacta.ErrorEntrada(x.campo, x.motivo)
    } catch (x: IllegalArgumentException) {
        SalidaExacta.Interrumpido(x.message ?: x::class.simpleName.orEmpty())
    }

    /** La reducción con pasos de la salida, si la tiene. */
    fun reduccion(s: SalidaExacta): Reduccion? = when (s) {
        is SalidaExacta.Escalonada -> s.r
        is SalidaExacta.EspaciosA -> s.e.reduccion
        is SalidaExacta.Inversa -> s.r
        is SalidaExacta.Sistema -> s.s.reduccion
        else -> null
    }

    /** Fᵢ con el índice desde 1; los factores como fracciones. */
    fun texto(op: OperacionElemental): String = when (op) {
        is OperacionElemental.Intercambio -> "F${op.i + 1} ↔ F${op.j + 1}"
        is OperacionElemental.Escalar -> "F${op.i + 1} ← ${factor(op.k)}·F${op.i + 1}"
        is OperacionElemental.Combinar -> if (op.k.signo < 0) "F${op.i + 1} ← F${op.i + 1} + ${factor(-op.k)}·F${op.j + 1}" else "F${op.i + 1} ← F${op.i + 1} − ${factor(op.k)}·F${op.j + 1}"
    }

    private fun factor(k: Racional) = if (k.esEntero) numero(k) else "(${numero(k)})"

    /** Un racional como se escribe, con «−» y abreviado si pasa de [MAX_CIFRAS] cifras: «1234…6789 (57 cifras)». */
    fun numero(x: Racional): String {
        fun abreviar(s: String) = if (s.length > MAX_CIFRAS) s.take(12) + "…" + s.takeLast(8) else s
        val p = x.p.abs().toString()
        val q = x.q.toString()
        val cuerpo = abreviar(p) + if (x.esEntero) "" else "/" + abreviar(q)
        return (if (x.signo < 0) "−" else "") + cuerpo
    }

    const val MAX_CIFRAS = 40

    /** El resultado como variable (en doubles): la escalonada, [rango] o la base del núcleo en columnas, la inversa, la solución particular, Q. */
    fun comoValor(s: SalidaExacta): Valor? = when (s) {
        is SalidaExacta.Escalonada -> s.r.escalonada.aValor()
        is SalidaExacta.EspaciosA -> if (s.e.nucleo.isEmpty()) Valor.Escalar(s.e.rango.toDouble())
        else MatrizRacional(s.e.nucleo.first().size, s.e.nucleo.size) { i, j -> s.e.nucleo[j][i] }.aValor()
        is SalidaExacta.Inversa -> s.inversa?.aValor()
        is SalidaExacta.Sistema -> s.s.particular?.let { x -> Valor.Vector(DoubleArray(x.size) { x[it].aDouble() }) }
        is SalidaExacta.GramSchmidt -> s.modificado.q
        else -> null
    }?.takeIf { it.esFinito() }

    fun nombreBase(s: SalidaExacta): String = when (s) {
        is SalidaExacta.Escalonada -> "R"
        is SalidaExacta.EspaciosA -> "N"
        is SalidaExacta.Inversa -> "Ainv"
        is SalidaExacta.Sistema -> "x"
        is SalidaExacta.GramSchmidt -> "Q"
        else -> "r"
    }
}

/** Módulo «Álgebra exacta» (fase 21H). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploExactaNombrado(@StringRes val nombre: Int, val operacion: OperacionExacta, val ajuste: (EntradaExacta) -> EntradaExacta = { it }) {
    ESCALONADA(R.string.ex_ej_escalonada, OperacionExacta.ESCALONADA),
    ESPACIOS(R.string.ex_ej_espacios, OperacionExacta.ESPACIOS),
    HILBERT(R.string.ex_ej_hilbert, OperacionExacta.INVERSA),
    INCOMPATIBLE(R.string.ex_ej_incompatible, OperacionExacta.SISTEMA),
    GRAM_SCHMIDT(R.string.ex_ej_gram_schmidt, OperacionExacta.GRAM_SCHMIDT),
    COMPATIBLE(R.string.ex_ej_compatible, OperacionExacta.SISTEMA, { it.copy(a = "2, 1, -1\n-3, -1, 2\n-2, 1, 2", b = "8; -11; -3") }),
}

/** Qué muestra cada ejemplo. */
val EjemploExactaNombrado.queMuestra: Int
    get() = when (this) {
    EjemploExactaNombrado.ESCALONADA -> R.string.ex_qm_escalonada
    EjemploExactaNombrado.ESPACIOS -> R.string.ex_qm_espacios
    EjemploExactaNombrado.HILBERT -> R.string.ex_qm_hilbert
    EjemploExactaNombrado.INCOMPATIBLE -> R.string.ex_qm_incompatible
    EjemploExactaNombrado.GRAM_SCHMIDT -> R.string.ex_qm_gram_schmidt
    EjemploExactaNombrado.COMPATIBLE -> R.string.ex_qm_compatible
    }

class ExactaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoExacta())
    val estado: StateFlow<EstadoExacta> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null

    /** Las matrices guardadas en la sesión (las de Matrices): se pueden usar escribiendo su nombre. */
    val matricesGuardadas: List<String>
        get() = sesion.definiciones.value.variables.filter { it.valor is Valor.Matriz }.map { it.nombre }

    fun cambiar(entrada: EntradaExacta) = _estado.update { it.copy(entrada = entrada) }
    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() = cambiar(_estado.value.entrada.ejemplo())

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploExactaNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Ir al paso [k] (0 = la matriz de partida), sin salirse. */
    fun irAPaso(k: Int) {
        val total = InterpreteExacta.reduccion(_estado.value.salida)?.pasos?.size ?: 0
        _estado.update { it.copy(paso = k.coerceIn(0, total)) }
    }

    fun nombreSugerido(): String = sesion.nombreLibre(InterpreteExacta.nombreBase(_estado.value.salida))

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
        val limites = sesion.limites
        _estado.update { it.copy(salida = SalidaExacta.Nada, enCurso = true, paso = 0) }
        trabajo = viewModelScope.launch {
            val salida = withContext(Dispatchers.Default) {
                val ctx = ContextoLimitado(limites, cancelado = { bandera.get() })
                try {
                    InterpreteExacta.calcular(entrada, sesion.interprete.contexto, ctx)
                } catch (e: InterrupcionCalculo) {
                    SalidaExacta.Interrumpido(e.error.mensaje)
                }
            }
            // se empieza viendo el último paso (el resultado)
            val ultimo = InterpreteExacta.reduccion(salida)?.pasos?.size ?: 0
            if (!bandera.get() || salida is SalidaExacta.Interrumpido) _estado.update { it.copy(salida = salida, enCurso = false, paso = ultimo) }
        }
    }
}
