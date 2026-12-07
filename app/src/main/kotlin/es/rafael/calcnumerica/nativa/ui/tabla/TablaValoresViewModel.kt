package es.rafael.calcnumerica.nativa.ui.tabla

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Indefinicion
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.TablaDeValores
import es.rafael.calcnumerica.core.plot.TablaValores
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.sesion.SolicitudGrafica
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.floor

/** Las abscisas se dan con un paso h o con un número de puntos (fase 19C). */
enum class ModoPaso { PASO, PUNTOS }

enum class CampoTabla(@StringRes val nombre: Int) {
    FUNCION(R.string.tv_campo_funcion), DESDE(R.string.tv_campo_desde), HASTA(R.string.tv_campo_hasta), PASO(R.string.tv_campo_paso), PUNTOS(R.string.tv_campo_puntos),
}

data class EntradaTabla(
    /** De 1 a [TablaValores.MAX_FUNCIONES] expresiones en x; las vacías no cuentan. */
    val funciones: List<String> = listOf(""),
    val desde: String = "0",
    val hasta: String = "1",
    val modo: ModoPaso = ModoPaso.PASO,
    val paso: String = "0.1",
    val puntos: String = "11",
)

sealed interface SalidaTabla {
    data object Nada : SalidaTabla

    /** [indice] = la función culpable (en [CampoTabla.FUNCION]). */
    data class ErrorEntrada(val campo: CampoTabla, val motivo: Motivo, val indice: Int = 0) : SalidaTabla
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val escena: PlotScene?, val entrada: EntradaTabla? = null) : SalidaTabla
}

data class EstadoTabla(val entrada: EntradaTabla = EntradaTabla(), val salida: SalidaTabla = SalidaTabla.Nada, val enCurso: Boolean = false)

/** Lo que se va a tabular, ya leído: las funciones (su texto), sus columnas compiladas y las abscisas. */
class PlanTabla(val funciones: List<String>, val columnas: List<TablaValores.Columna>, val xs: DoubleArray)

/** Lee el formulario: las funciones se compilan con las variables y funciones de la sesión; los extremos y el paso admiten expresiones. */
object InterpreteTabla {
    class Fallo(val campo: CampoTabla, val motivo: Motivo, val indice: Int = 0)

    private class FalloCampo(val campo: CampoTabla, val motivo: Motivo, val indice: Int = 0) : Exception()

    fun planear(e: EntradaTabla, contexto: Contexto): Pair<PlanTabla?, Fallo?> {
        try {
            val escritas = e.funciones.withIndex().filter { it.value.isNotBlank() }
            if (escritas.isEmpty()) throw FalloCampo(CampoTabla.FUNCION, Motivo.Falta)
            if (escritas.size > TablaValores.MAX_FUNCIONES) throw FalloCampo(CampoTabla.FUNCION, Motivo.Texto("como mucho ${TablaValores.MAX_FUNCIONES}"), escritas.last().index)
            val columnas = escritas.map { (i, texto) ->
                val fuente = texto.trim()
                when (val r = CompiladorReal.compilar(fuente, listOf("x"), contexto)) {
                    is Analizado.Error -> throw FalloCampo(CampoTabla.FUNCION, Motivo.Texto(r.error.mensaje), i)
                    is Analizado.Ok -> TablaValores.Columna(fuente, { x -> r.valor.evaluar(x) }) { x -> Indefinicion.motivo(fuente, "x", x, contexto) }
                }
            }
            fun numero(campo: CampoTabla, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            val a = numero(CampoTabla.DESDE, e.desde)
            val b = numero(CampoTabla.HASTA, e.hasta)
            val paso = when (e.modo) {
                ModoPaso.PASO -> TablaValores.Paso.Fijo(numero(CampoTabla.PASO, e.paso))
                ModoPaso.PUNTOS -> {
                    val n = numero(CampoTabla.PUNTOS, e.puntos)
                    if (n != floor(n) || n > 1e9 || n < -1e9) throw FalloCampo(CampoTabla.PUNTOS, Motivo.NoEsEntero)
                    TablaValores.Paso.Puntos(n.toInt())
                }
            }
            val abs = TablaValores.abscisas(a, b, paso)
            abs.error?.let { err ->
                val campo = when (err.campo) {
                    TablaValores.CampoAbscisas.DESDE -> CampoTabla.DESDE
                    TablaValores.CampoAbscisas.HASTA -> CampoTabla.HASTA
                    TablaValores.CampoAbscisas.PASO -> CampoTabla.PASO
                    TablaValores.CampoAbscisas.PUNTOS -> CampoTabla.PUNTOS
                }
                throw FalloCampo(campo, Motivo.Texto(err.mensaje))
            }
            return PlanTabla(columnas.map { it.nombre }, columnas, abs.xs!!) to null
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo, x.indice)
        }
    }
}

/** Módulo Tabla de valores (fase 19C). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploTablaValoresNombrado(@StringRes val nombre: Int, val entrada: EntradaTabla) {
    CUADRADO_LN(R.string.tv_ej_cuadrado_ln, EntradaTabla(funciones = listOf("x^2", "ln(x)"), desde = "-1", hasta = "2", modo = ModoPaso.PASO, paso = "0.25", puntos = "13")),
    TRIGONOMETRICAS(R.string.tv_ej_trigonometricas, EntradaTabla(funciones = listOf("sin(x)", "cos(x)", "tan(x)"), desde = "0", hasta = "pi", modo = ModoPaso.PUNTOS, paso = "0.25", puntos = "13")),
    CRECIMIENTO(R.string.tv_ej_crecimiento, EntradaTabla(funciones = listOf("x^2", "2^x", "exp(x)"), desde = "0", hasta = "10", modo = ModoPaso.PASO, paso = "1", puntos = "11")),
    CAPITAL(R.string.tv_ej_capital, EntradaTabla(funciones = listOf("1000*1.05^x"), desde = "0", hasta = "10", modo = ModoPaso.PASO, paso = "1", puntos = "11")),
    TAYLOR(R.string.tv_ej_taylor, EntradaTabla(funciones = listOf("exp(x)", "1 + x + x^2/2 + x^3/6"), desde = "-2", hasta = "2", modo = ModoPaso.PASO, paso = "0.5", puntos = "9")),
    CANCELACION(R.string.tv_ej_cancelacion, EntradaTabla(funciones = listOf("(1 - cos(x))/x^2"), desde = "1e-8", hasta = "5e-8", modo = ModoPaso.PUNTOS, paso = "0.25", puntos = "5")),
}

/** Qué muestra cada ejemplo. */
val EjemploTablaValoresNombrado.queMuestra: Int
    get() = when (this) {
    EjemploTablaValoresNombrado.CUADRADO_LN -> R.string.tv_qm_cuadrado_ln
    EjemploTablaValoresNombrado.TRIGONOMETRICAS -> R.string.tv_qm_trigonometricas
    EjemploTablaValoresNombrado.CRECIMIENTO -> R.string.tv_qm_crecimiento
    EjemploTablaValoresNombrado.CAPITAL -> R.string.tv_qm_capital
    EjemploTablaValoresNombrado.TAYLOR -> R.string.tv_qm_taylor
    EjemploTablaValoresNombrado.CANCELACION -> R.string.tv_qm_cancelacion
    }

class TablaValoresViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoTabla())
    val estado: StateFlow<EstadoTabla> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaTabla) = _estado.update { it.copy(entrada = entrada) }

    fun anadirFuncion() = _estado.update { s ->
        if (s.entrada.funciones.size >= TablaValores.MAX_FUNCIONES) s else s.copy(entrada = s.entrada.copy(funciones = s.entrada.funciones + ""))
    }

    fun quitarFuncion(i: Int) = _estado.update { s ->
        val f = s.entrada.funciones
        if (f.size <= 1 || i !in f.indices) s else s.copy(entrada = s.entrada.copy(funciones = f.filterIndexed { k, _ -> k != i }))
    }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** x² y ln(x) de −1 a 2 con paso 0,25: ln no está definida de −1 a 0 (sale «—» con el motivo). */
    fun ejemplo() = cambiar(EntradaTabla(funciones = listOf("x^2", "ln(x)"), desde = "-1", hasta = "2", modo = ModoPaso.PASO, paso = "0.25", puntos = "13"))

    /** Fase 29D: un ejemplo con nombre; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploTablaValoresNombrado) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("tabla")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Abre el módulo Gráficos con las funciones escritas y el intervalo de la tabla (la pantalla navega después). */
    fun abrirEnGraficos() {
        val e = _estado.value.entrada
        val funciones = e.funciones.map { it.trim() }.filter { it.isNotEmpty() }
        if (funciones.isEmpty()) return
        val contexto = sesion.interprete.contexto
        val a = InterpreteRaices.escalar(e.desde, contexto)
        val b = InterpreteRaices.escalar(e.hasta, contexto)
        val intervalo = if (a != null && b != null && a != b) minOf(a, b) to maxOf(a, b) else null
        sesion.pedirGrafica(SolicitudGrafica(funciones.first(), otras = funciones.drop(1), intervalo = intervalo))
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteTabla.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaTabla.ErrorEntrada(fallo!!.campo, fallo.motivo, fallo.indice), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaTabla.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> TablaValores.tabular(plan.columnas, plan.xs, ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val escena = withContext(Dispatchers.Default) { ((fin.resultado as? Resultado.Exito<*>)?.valor as? TablaDeValores)?.let { TablaValores.escena(it) } }
            _estado.update { it.copy(salida = SalidaTabla.Terminada(fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, escena, entrada), enCurso = false) }
        }
    }
}
