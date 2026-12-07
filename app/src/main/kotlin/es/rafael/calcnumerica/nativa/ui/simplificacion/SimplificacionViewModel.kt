package es.rafael.calcnumerica.nativa.ui.simplificacion

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.core.symbolic.Formato
import es.rafael.calcnumerica.core.symbolic.ResultadoSimplificacion
import es.rafael.calcnumerica.core.symbolic.Simbolico
import es.rafael.calcnumerica.core.symbolic.Simplificador
import es.rafael.calcnumerica.core.symbolic.Supuestos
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

enum class CampoSimplificacion(@StringRes val nombre: Int) {
    EXPRESION(R.string.sp_campo_expresion), POSITIVAS(R.string.sp_campo_positivas), NO_NULAS(R.string.sp_campo_no_nulas),
}

/** El formulario del módulo «Simplificación» (fase 22B): la expresión, los supuestos por variable y el formato. */
data class EntradaSimplificacion(
    val expresion: String = "(x^2 - 1)/(x - 1)",
    /** Las variables positivas (x > 0), separadas por comas. */
    val positivas: String = "",
    /** Las variables no nulas (x ≠ 0), separadas por comas. */
    val noNulas: String = "",
    val formato: Formato = Formato.DESARROLLADO,
)

sealed interface SalidaSimplificacion {
    data object Nada : SalidaSimplificacion
    data class ErrorEntrada(val campo: CampoSimplificacion, val motivo: Motivo) : SalidaSimplificacion
    data class Terminada(val resultado: Resultado<ResultadoSimplificacion>, val duracionMs: Long, val entrada: EntradaSimplificacion) : SalidaSimplificacion
}

data class EstadoSimplificacion(val entrada: EntradaSimplificacion = EntradaSimplificacion(), val salida: SalidaSimplificacion = SalidaSimplificacion.Nada, val enCurso: Boolean = false)

/** Lee el formulario y simplifica. Las variables de la sesión se tratan como símbolos (no se sustituyen por su valor). */
object InterpreteSimplificacion {
    private val NOMBRE = Regex("[A-Za-z_][A-Za-z0-9_]*")

    private fun nombres(texto: String, campo: CampoSimplificacion): Set<String> {
        val r = texto.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        r.firstOrNull { !NOMBRE.matches(it) }?.let { throw FalloCampo(campo, Motivo.Texto("«$it» no es un nombre de variable")) }
        return r.toSet()
    }

    private class FalloCampo(val campo: CampoSimplificacion, val motivo: Motivo) : ExcepcionLigera(null)

    fun planear(e: EntradaSimplificacion, modo: ModoAngulo): Pair<((ContextoCalculo) -> Resultado<ResultadoSimplificacion>)?, SalidaSimplificacion.ErrorEntrada?> = try {
        if (e.expresion.isBlank()) throw FalloCampo(CampoSimplificacion.EXPRESION, Motivo.Falta)
        val expr = when (val r = Simbolico.leer(e.expresion)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> throw FalloCampo(CampoSimplificacion.EXPRESION, Motivo.Texto(r.error.mensaje))
        }
        val s = Supuestos(positivos = nombres(e.positivas, CampoSimplificacion.POSITIVAS), noNulos = nombres(e.noNulas, CampoSimplificacion.NO_NULAS))
        val formato = e.formato
        ({ ctx: ContextoCalculo -> ctx.punto(); Simplificador.simplificar(expr, s, formato, modo) }) to null
    } catch (f: FalloCampo) {
        null to SalidaSimplificacion.ErrorEntrada(f.campo, f.motivo)
    }

    /** Los símbolos del resultado, para «Guardar como función» (f(x, y) = …). */
    fun variables(r: ResultadoSimplificacion): List<String> = (Simbolico.simbolos(r.original) + Simbolico.simbolos(r.resultado)).toList()

    fun calcular(e: EntradaSimplificacion, contexto: Contexto, ctx: ContextoCalculo): SalidaSimplificacion {
        val (plan, fallo) = planear(e, contexto.modoAngulo)
        if (plan == null) return fallo!!
        val t0 = System.nanoTime()
        return SalidaSimplificacion.Terminada(plan(ctx), (System.nanoTime() - t0) / 1_000_000L, e)
    }
}

/** Módulo «Simplificación» (fase 22B). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploSimplificacionNombrado(@StringRes val nombre: Int, val entrada: EntradaSimplificacion) {
    CANCELAR(R.string.sp_ej_cancelar, SimplificacionViewModel.EJEMPLOS[0]),
    RAIZ(R.string.sp_ej_raiz, SimplificacionViewModel.EJEMPLOS[1]),
    RAIZ_POSITIVA(R.string.sp_ej_raiz_positiva, SimplificacionViewModel.EJEMPLOS[2]),
    TRIGONOMETRICA(R.string.sp_ej_trigonometrica, SimplificacionViewModel.EJEMPLOS[3]),
    FACTORIZAR(R.string.sp_ej_factorizar, SimplificacionViewModel.EJEMPLOS[4]),
    LOGARITMOS(R.string.sp_ej_logaritmos, SimplificacionViewModel.EJEMPLOS[5]),
    FRACCIONES(R.string.sp_ej_fracciones, SimplificacionViewModel.EJEMPLOS[6]),
}

/** Qué muestra cada ejemplo. */
val EjemploSimplificacionNombrado.queMuestra: Int
    get() = when (this) {
    EjemploSimplificacionNombrado.CANCELAR -> R.string.sp_qm_cancelar
    EjemploSimplificacionNombrado.RAIZ -> R.string.sp_qm_raiz
    EjemploSimplificacionNombrado.RAIZ_POSITIVA -> R.string.sp_qm_raiz_positiva
    EjemploSimplificacionNombrado.TRIGONOMETRICA -> R.string.sp_qm_trigonometrica
    EjemploSimplificacionNombrado.FACTORIZAR -> R.string.sp_qm_factorizar
    EjemploSimplificacionNombrado.LOGARITMOS -> R.string.sp_qm_logaritmos
    EjemploSimplificacionNombrado.FRACCIONES -> R.string.sp_qm_fracciones
    }

class SimplificacionViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoSimplificacion())
    val estado: StateFlow<EstadoSimplificacion> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null
    private var ejemplo = 0

    fun cambiar(entrada: EntradaSimplificacion) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Cada pulsación, el siguiente ejemplo. */
    fun ejemplo() {
        val ej = EJEMPLOS[ejemplo % EJEMPLOS.size]
        ejemplo++
        cambiar(ej)
    }

    /** Fase 29D: un ejemplo con nombre; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploSimplificacionNombrado) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("s")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** f(variables) = resultado, en la sesión. */
    fun guardarComoFuncion(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val r = ((_estado.value.salida as? SalidaSimplificacion.Terminada)?.resultado as? Resultado.Exito)?.valor
            ?: return alTerminar(ErrorNumerico.ParametroInvalido("función", "no hay ninguna simplificación calculada"))
        val n = nombre.trim()
        if (!Regex("[A-Za-z_][A-Za-z0-9_]*").matches(n)) return alTerminar(ErrorNumerico.ExpresionInvalida(0, "«$n» no es un nombre válido"))
        val vars = InterpreteSimplificacion.variables(r).ifEmpty { listOf("x") }
        viewModelScope.launch { alTerminar(sesion.definir("$n(${vars.joinToString(", ")}) = ${r.texto}")) }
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
        val contexto = sesion.interprete.contexto
        _estado.update { it.copy(salida = SalidaSimplificacion.Nada, enCurso = true) }
        trabajo = viewModelScope.launch {
            val salida = withContext(Dispatchers.Default) {
                val ctx = ContextoLimitado(limites, cancelado = { bandera.get() })
                try {
                    InterpreteSimplificacion.calcular(entrada, contexto, ctx)
                } catch (e: InterrupcionCalculo) {
                    SalidaSimplificacion.Terminada(Resultado.fallo(e.error), 0, entrada)
                }
            }
            if (!bandera.get()) _estado.update { it.copy(salida = salida, enCurso = false) } else _estado.update { it.copy(enCurso = false) }
        }
    }

    companion object {
        /** Los ejemplos del fichero y algunos más: la fracción con su condición, √(x²) con y sin supuesto, la identidad pitagórica, factorizar. */
        val EJEMPLOS = listOf(
            EntradaSimplificacion("(x^2 - 1)/(x - 1)"),
            EntradaSimplificacion("sqrt(x^2)"),
            EntradaSimplificacion("sqrt(x^2)", positivas = "x"),
            EntradaSimplificacion("3sin(2t)^2 + 3cos(2t)^2"),
            EntradaSimplificacion("x^4 - 1", formato = Formato.FACTORIZADO),
            EntradaSimplificacion("ln(x*y) - ln(x)", positivas = "x, y"),
            EntradaSimplificacion("1/x + 1/(x + 1)", formato = Formato.FACTORIZADO),
        )
    }
}
