package es.rafael.calcnumerica.nativa.ui.comaflotante

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.AnatomiaDouble
import es.rafael.calcnumerica.core.common.ComaFlotante
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.FilaFormulas
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.SumasComparadas
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.plot.GraficosComaFlotante
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.roots.FuncionEscalar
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
import kotlin.math.floor

/** Lo que hace el laboratorio de coma flotante (fase 21D). */
enum class OperacionComaFlotante { NUMERO, FORMULAS, SUMA }

/**
 * Las demostraciones del plan, que son los ejemplos del módulo en la línea «Ejemplos para probar» del armazón común (pedido tras los lotes 5 y 6:
 * al menos cinco; se añadieron [EPSILON] y [BASILEA]).
 */
enum class DemoComaFlotante {
    DECIMAL, CANCELACION, SUMA, SUBNORMALES, EPSILON, BASILEA;

    /** La etiqueta de prueba del ejemplo (`cf_demo_<nombre>`). */
    val etiqueta: String get() = "cf_demo_${name.lowercase()}"
}

enum class CampoComaFlotante(@StringRes val nombre: Int) {
    X(R.string.cf_campo_x), Y(R.string.cf_campo_y), F1(R.string.cf_campo_f1), F2(R.string.cf_campo_f2), REFERENCIA(R.string.cf_campo_referencia),
    PUNTO(R.string.cf_campo_punto), DESDE(R.string.cf_campo_desde), HASTA(R.string.cf_campo_hasta), PUNTOS(R.string.cf_campo_puntos),
    TERMINO(R.string.cf_campo_termino), N(R.string.cf_campo_n),
}

data class EntradaComaFlotante(
    val operacion: OperacionComaFlotante = OperacionComaFlotante.NUMERO,
    /** Un número o expresión (en IEEE puro: 0.1 + 0.2 es 0,30000000000000004) o 16 cifras hexadecimales (`0x3FB999999999999A`). */
    val x: String = "0.1 + 0.2",
    /** Opcional: otro número para comparar (la distancia en ulps). */
    val y: String = "0.3",
    val f1: String = "1 - cos(x)",
    val f2: String = "2*sin(x/2)^2",
    val referencia: String = "x^2/2 - x^4/24",
    val punto: String = "1e-8",
    val desde: String = "1e-10",
    val hasta: String = "1",
    val puntos: String = "81",
    val logaritmica: Boolean = true,
    /** El término k-ésimo de la suma (en k): `0.1`, `1/k^2`. */
    val termino: String = "0.1",
    val n: String = "1000000",
) {
    fun valor(c: CampoComaFlotante): String = when (c) {
        CampoComaFlotante.X -> x; CampoComaFlotante.Y -> y; CampoComaFlotante.F1 -> f1; CampoComaFlotante.F2 -> f2
        CampoComaFlotante.REFERENCIA -> referencia; CampoComaFlotante.PUNTO -> punto; CampoComaFlotante.DESDE -> desde
        CampoComaFlotante.HASTA -> hasta; CampoComaFlotante.PUNTOS -> puntos; CampoComaFlotante.TERMINO -> termino; CampoComaFlotante.N -> n
    }

    fun con(c: CampoComaFlotante, v: String): EntradaComaFlotante = when (c) {
        CampoComaFlotante.X -> copy(x = v); CampoComaFlotante.Y -> copy(y = v); CampoComaFlotante.F1 -> copy(f1 = v); CampoComaFlotante.F2 -> copy(f2 = v)
        CampoComaFlotante.REFERENCIA -> copy(referencia = v); CampoComaFlotante.PUNTO -> copy(punto = v); CampoComaFlotante.DESDE -> copy(desde = v)
        CampoComaFlotante.HASTA -> copy(hasta = v); CampoComaFlotante.PUNTOS -> copy(puntos = v); CampoComaFlotante.TERMINO -> copy(termino = v)
        CampoComaFlotante.N -> copy(n = v)
    }

    /** La entrada con una demostración ya puesta. */
    fun conDemo(d: DemoComaFlotante): EntradaComaFlotante = when (d) {
        DemoComaFlotante.DECIMAL -> copy(operacion = OperacionComaFlotante.NUMERO, x = "0.1 + 0.2", y = "0.3")
        DemoComaFlotante.CANCELACION -> copy(
            operacion = OperacionComaFlotante.FORMULAS, f1 = "1 - cos(x)", f2 = "2*sin(x/2)^2", referencia = "x^2/2 - x^4/24",
            punto = "1e-8", desde = "1e-10", hasta = "1", puntos = "81", logaritmica = true,
        )
        DemoComaFlotante.SUMA -> copy(operacion = OperacionComaFlotante.SUMA, termino = "0.1", n = "1000000")
        DemoComaFlotante.SUBNORMALES -> copy(operacion = OperacionComaFlotante.NUMERO, x = "2^-1022/3", y = "2^-1022")
        // la mitad de la épsilon de la máquina (2⁻⁵²) no cambia 1: se redondea al par más cercano (IEEE 754, §4.3.1)
        DemoComaFlotante.EPSILON -> copy(operacion = OperacionComaFlotante.NUMERO, x = "1 + 2^-53", y = "1")
        // Σ 1/k² → π²/6 (Euler); sumada de mayor a menor, la ingenua pierde las cifras de los términos pequeños (Higham, §4.2)
        DemoComaFlotante.BASILEA -> copy(operacion = OperacionComaFlotante.SUMA, termino = "1/k^2", n = "1000000")
    }
}

sealed interface SalidaComaFlotante {
    data object Nada : SalidaComaFlotante
    data class ErrorEntrada(val campo: CampoComaFlotante, val motivo: Motivo) : SalidaComaFlotante
    data class Interrumpido(val mensaje: String) : SalidaComaFlotante

    /** La anatomía de x (y de y si se dio) y la distancia en ulps entre ellos. */
    data class Numero(val x: AnatomiaDouble, val y: AnatomiaDouble?, val distanciaUlps: Long?) : SalidaComaFlotante

    /** Las fórmulas en el punto (con κ de la referencia) y en el barrido, con su gráfica. */
    data class Formulas(val enPunto: FilaFormulas, val kappa: Double?, val barrido: List<FilaFormulas>, val grafica: PlotScene?) : SalidaComaFlotante

    data class Suma(val sumas: SumasComparadas, val duracionMs: Long) : SalidaComaFlotante
}

data class EstadoComaFlotante(val entrada: EntradaComaFlotante = EntradaComaFlotante(), val salida: SalidaComaFlotante = SalidaComaFlotante.Nada, val enCurso: Boolean = false)

/** La lógica del laboratorio, sin Android (se prueba en la JVM). Las expresiones se compilan en IEEE puro, como los métodos. */
object InterpreteComaFlotante {
    const val MAX_PUNTOS = 2000

    class FalloCampo(val campo: CampoComaFlotante, val motivo: Motivo) : Exception()

    private fun funcion(campo: CampoComaFlotante, texto: String, variable: String, contexto: Contexto): FuncionReal {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return when (val c = CompiladorReal.compilar(texto, listOf(variable), contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(c.error.mensaje))
        }
    }

    /** Un número: 16 cifras hexadecimales (los bits, también ±∞ y NaN) o una expresión evaluada en IEEE puro. */
    private fun numero(campo: CampoComaFlotante, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        if (texto.trim().startsWith("0x", ignoreCase = true)) return ComaFlotante.deHex(texto) ?: throw FalloCampo(campo, Motivo.Texto("tras 0x van 16 cifras hexadecimales (los 64 bits)"))
        val v = when (val c = CompiladorReal.compilar(texto, emptyList(), contexto)) {
            is Analizado.Ok -> c.valor.evaluar(DoubleArray(0))
            is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(c.error.mensaje))
        }
        if (v.isNaN()) throw FalloCampo(campo, Motivo.NoEsNumero)
        return v
    }

    private fun entero(campo: CampoComaFlotante, texto: String, rango: LongRange, contexto: Contexto): Long {
        val v = numero(campo, texto, contexto)
        if (v != floor(v) || v < rango.first || v > rango.last) throw FalloCampo(campo, Motivo.Texto("un entero de ${rango.first} a ${rango.last}"))
        return v.toLong()
    }

    private fun FuncionReal.escalar(): FuncionEscalar = FuncionEscalar { x -> evaluar(doubleArrayOf(x)) }

    fun calcular(e: EntradaComaFlotante, contexto: Contexto, ctx: ContextoCalculo): SalidaComaFlotante = try {
        when (e.operacion) {
            OperacionComaFlotante.NUMERO -> {
                val x = numero(CampoComaFlotante.X, e.x, contexto)
                val y = if (e.y.isBlank()) null else numero(CampoComaFlotante.Y, e.y, contexto)
                SalidaComaFlotante.Numero(ComaFlotante.anatomia(x), y?.let(ComaFlotante::anatomia), y?.let { ComaFlotante.distanciaUlps(x, it) })
            }
            OperacionComaFlotante.FORMULAS -> {
                val f1 = funcion(CampoComaFlotante.F1, e.f1, "x", contexto).escalar()
                val f2 = funcion(CampoComaFlotante.F2, e.f2, "x", contexto).escalar()
                val ref = funcion(CampoComaFlotante.REFERENCIA, e.referencia, "x", contexto).escalar()
                val x0 = numero(CampoComaFlotante.PUNTO, e.punto, contexto)
                if (!x0.isFinite()) throw FalloCampo(CampoComaFlotante.PUNTO, Motivo.NoEsNumero)
                val a = numero(CampoComaFlotante.DESDE, e.desde, contexto)
                val b = numero(CampoComaFlotante.HASTA, e.hasta, contexto)
                if (e.logaritmica && !(a > 0.0)) throw FalloCampo(CampoComaFlotante.DESDE, Motivo.Texto("con escala logarítmica debe ser mayor que 0"))
                if (!(b > a) || !b.isFinite()) throw FalloCampo(CampoComaFlotante.HASTA, Motivo.Texto("debe ser mayor que «desde»"))
                val n = entero(CampoComaFlotante.PUNTOS, e.puntos, 2L..MAX_PUNTOS.toLong(), contexto).toInt()
                val xs = if (e.logaritmica) ComaFlotante.barridoLogaritmico(a, b, n) else DoubleArray(n) { i -> if (i == n - 1) b else a + (b - a) * i / (n - 1) }
                val enPunto = ComaFlotante.comparar(f1, f2, ref, doubleArrayOf(x0), ctx).single()
                val barrido = ComaFlotante.comparar(f1, f2, ref, xs, ctx)
                SalidaComaFlotante.Formulas(enPunto, ComaFlotante.condicion(ref, x0, ctx), barrido, GraficosComaFlotante.errores(barrido, e.logaritmica))
            }
            OperacionComaFlotante.SUMA -> {
                val t = funcion(CampoComaFlotante.TERMINO, e.termino, "k", contexto)
                val n = entero(CampoComaFlotante.N, e.n, 1L..ComaFlotante.MAX_TERMINOS, contexto)
                val arg = DoubleArray(1)
                val inicio = System.nanoTime()
                val s = ComaFlotante.sumar({ k -> arg[0] = k.toDouble(); t.evaluar(arg) }, n, ctx)
                SalidaComaFlotante.Suma(s, (System.nanoTime() - inicio) / 1_000_000L)
            }
        }
    } catch (x: FalloCampo) {
        SalidaComaFlotante.ErrorEntrada(x.campo, x.motivo)
    }

    /** Lo que se guarda en una variable: x (el double tal cual), la tabla del barrido (x, f₁, f₂, ref, errores) o las tres sumas. */
    fun comoValor(s: SalidaComaFlotante): Valor? = when (s) {
        is SalidaComaFlotante.Numero -> s.x.x.takeIf { it.isFinite() }?.let { Valor.Escalar(it) }
        is SalidaComaFlotante.Formulas -> Valor.Tabla(
            listOf("x", "f1", "f2", "ref", "error1", "error2"),
            s.barrido.map { doubleArrayOf(it.x, it.f1, it.f2, it.referencia, it.error1, it.error2) }.filter { f -> f.all { it.isFinite() } },
        ).takeIf { it.numFilas > 0 }
        is SalidaComaFlotante.Suma -> Valor.Vector(doubleArrayOf(s.sumas.ingenua, s.sumas.kahan, s.sumas.neumaier, s.sumas.exactaRedondeada))
        else -> null
    }
}

/** Módulo «Coma flotante» (fase 21D). */
class ComaFlotanteViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoComaFlotante())
    val estado: StateFlow<EstadoComaFlotante> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null

    fun cambiar(entrada: EntradaComaFlotante) = _estado.update { it.copy(entrada = entrada) }

    /** Pone una demostración (un ejemplo); la calcula también si así se pide en Ajustes («Rellena y calcula»), como en los demás módulos. */
    fun ejemplo(d: DemoComaFlotante) {
        cambiar(_estado.value.entrada.conDemo(d))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(
        when (_estado.value.salida) {
            is SalidaComaFlotante.Formulas -> "errores"
            is SalidaComaFlotante.Suma -> "sumas"
            else -> "x"
        },
    )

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
        _estado.update { it.copy(salida = SalidaComaFlotante.Nada, enCurso = true) }
        trabajo = viewModelScope.launch {
            val salida = withContext(Dispatchers.Default) {
                val ctx = ContextoLimitado(limites, cancelado = { bandera.get() })
                try {
                    InterpreteComaFlotante.calcular(entrada, sesion.interprete.contexto, ctx)
                } catch (e: InterrupcionCalculo) {
                    SalidaComaFlotante.Interrumpido(e.error.mensaje)
                }
            }
            if (!bandera.get() || salida is SalidaComaFlotante.Interrumpido) _estado.update { it.copy(salida = salida, enCurso = false) }
        }
    }
}
