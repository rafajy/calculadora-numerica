package es.rafael.calcnumerica.nativa.ui.laplace

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analiticidad
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorComplejo
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosLaplace
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.transform.FuncionDeS
import es.rafael.calcnumerica.core.transform.Laplace
import es.rafael.calcnumerica.core.transform.TransformadaLaplace
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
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
import kotlin.math.abs
import kotlin.math.floor

/** Lo que se calcula en el módulo Transformada de Laplace (fase 19L): la inversa con Talbot o con Stehfest, o la directa. */
enum class OperacionLaplace(val metodo: MetodoId) {
    TALBOT(MetodoId.LAPLACE_TALBOT), STEHFEST(MetodoId.LAPLACE_STEHFEST), DIRECTA(MetodoId.LAPLACE_DIRECTA);

    val inversa: Boolean get() = this != DIRECTA
}

/** En un punto (el número) o en una malla de puntos (tabla y gráfica). */
enum class ModoLaplace { PUNTO, TABLA }

enum class CampoLaplace(@StringRes val nombre: Int) {
    FUNCION(R.string.lp_campo_funcion), PUNTO(R.string.lp_campo_punto), DESDE(R.string.lp_campo_desde), HASTA(R.string.lp_campo_hasta),
    PUNTOS(R.string.lp_campo_puntos), SIGMA(R.string.lp_campo_sigma), N(R.string.lp_campo_n),
}

data class EntradaLaplace(
    val operacion: OperacionLaplace = OperacionLaplace.TALBOT,
    val modo: ModoLaplace = ModoLaplace.PUNTO,
    /** F(s) en la inversa, f(t) en la directa. */
    val funcion: String = "",
    /** El t (inversa) o el s (directa) del modo «en un punto». */
    val punto: String = "1",
    val desde: String = "0.1",
    val hasta: String = "5",
    val puntos: String = "50",
    /** Desplazamiento σ del contorno de Talbot (para F con singularidades de parte real positiva). */
    val sigma: String = "0",
    /** Términos de Stehfest (par, ≤ 16). */
    val n: String = "14",
) {
    fun valor(c: CampoLaplace): String = when (c) {
        CampoLaplace.FUNCION -> funcion; CampoLaplace.PUNTO -> punto; CampoLaplace.DESDE -> desde; CampoLaplace.HASTA -> hasta
        CampoLaplace.PUNTOS -> puntos; CampoLaplace.SIGMA -> sigma; CampoLaplace.N -> n
    }

    /** Los campos que se usan con esta operación y este modo (para el informe y para saber qué validar). */
    fun campos(): List<CampoLaplace> = buildList {
        add(CampoLaplace.FUNCION)
        if (modo == ModoLaplace.PUNTO) add(CampoLaplace.PUNTO) else addAll(listOf(CampoLaplace.DESDE, CampoLaplace.HASTA, CampoLaplace.PUNTOS))
        if (operacion.inversa) addAll(listOf(CampoLaplace.SIGMA, CampoLaplace.N))
    }
}

data class GraficoLaplace(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaLaplace {
    data object Nada : SalidaLaplace
    data class ErrorEntrada(val campo: CampoLaplace, val motivo: Motivo) : SalidaLaplace
    data class Terminada(
        val operacion: OperacionLaplace,
        val resultado: Resultado<ConSalidas>,
        val duracionMs: Long,
        val graficos: List<GraficoLaplace>,
        /** La tabla de valores (solo con más de un punto): abscisa, valor, error estimado y la comparación. */
        val tabla: Traza?,
        val entrada: EntradaLaplace? = null,
    ) : SalidaLaplace
}

data class EstadoLaplace(val entrada: EntradaLaplace = EntradaLaplace(), val salida: SalidaLaplace = SalidaLaplace.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído. */
class PlanLaplace(val operacion: OperacionLaplace, private val calculo: (ContextoCalculo) -> Resultado<TransformadaLaplace>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = calculo(ctx)
}

/** Lee el formulario: F(s) se evalúa con el evaluador completo (s complejo, para Talbot) y f(t) se compila; los números admiten expresiones. */
object InterpreteLaplace {
    class Fallo(val campo: CampoLaplace, val motivo: Motivo)

    private class FalloCampo(val campo: CampoLaplace, val motivo: Motivo) : Exception()

    /** Como mucho estos puntos en la tabla (cada uno es una inversión completa). */
    const val MAX_PUNTOS = 500

    private fun sinPrefijo(texto: String, variable: Char): String {
        val t = texto.trim()
        val m = Regex("^[A-Za-z]\\s*\\(\\s*$variable\\s*\\)\\s*=").find(t) ?: return t
        return t.substring(m.range.last + 1).trim()
    }

    fun planear(e: EntradaLaplace, contexto: Contexto): Pair<PlanLaplace?, Fallo?> {
        try {
            fun numero(campo: CampoLaplace, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoLaplace, texto: String): Int {
                val v = numero(campo, texto)
                if (v != floor(v) || abs(v) > 1e9) throw FalloCampo(campo, Motivo.NoEsEntero)
                return v.toInt()
            }
            val inversa = e.operacion.inversa
            val fuente = sinPrefijo(e.funcion, if (inversa) 's' else 't')
            if (fuente.isEmpty()) throw FalloCampo(CampoLaplace.FUNCION, Motivo.Falta)
            val abscisas = when (e.modo) {
                ModoLaplace.PUNTO -> doubleArrayOf(numero(CampoLaplace.PUNTO, e.punto).also {
                    if (inversa && !(it > 0.0)) throw FalloCampo(CampoLaplace.PUNTO, Motivo.Texto("t debe ser mayor que 0"))
                })
                ModoLaplace.TABLA -> {
                    val a = numero(CampoLaplace.DESDE, e.desde)
                    val b = numero(CampoLaplace.HASTA, e.hasta)
                    if (inversa && !(a > 0.0)) throw FalloCampo(CampoLaplace.DESDE, Motivo.Texto("t debe ser mayor que 0"))
                    if (!(b > a)) throw FalloCampo(CampoLaplace.HASTA, Motivo.Texto("debe ser mayor que «desde»"))
                    val n = entero(CampoLaplace.PUNTOS, e.puntos)
                    if (n !in 2..MAX_PUNTOS) throw FalloCampo(CampoLaplace.PUNTOS, Motivo.Texto("de 2 a $MAX_PUNTOS"))
                    Laplace.abscisas(a, b, n)
                }
            }
            if (!inversa) {
                val f = when (val c = CompiladorReal.compilar(fuente, listOf("t"), contexto)) {
                    is Analizado.Error -> throw FalloCampo(CampoLaplace.FUNCION, Motivo.Texto(c.error.mensaje))
                    is Analizado.Ok -> c.valor
                }
                val g = FuncionEscalar { t -> f.evaluar(doubleArrayOf(t)) }
                return PlanLaplace(e.operacion) { ctx -> Laplace.directa(g, abscisas, ctx) } to null
            }
            val sigma = numero(CampoLaplace.SIGMA, e.sigma)
            val n = entero(CampoLaplace.N, e.n)
            if (n < 2 || n > Laplace.N_MAX_STEHFEST || n % 2 != 0) throw FalloCampo(CampoLaplace.N, Motivo.Texto("debe ser par, de 2 a ${Laplace.N_MAX_STEHFEST}"))
            val fc = when (val c = CompiladorComplejo.compilar(fuente, listOf("s"), contexto)) {
                is Analizado.Error -> throw FalloCampo(CampoLaplace.FUNCION, Motivo.Texto(c.error.mensaje))
                is Analizado.Ok -> c.valor
            }
            // Talbot evalúa F en s complejos: solo vale si F es analítica (sin abs, floor, max…)
            val noAnaliticas = (Analiticidad.analizar(fuente, listOf("s"), contexto) as? Analizado.Ok)?.valor?.noAnaliticas.orEmpty()
            val sinTalbot = if (noAnaliticas.isEmpty()) null else "F(s) usa ${noAnaliticas.joinToString(", ")}, que no es analítica: Talbot evalúa F en s complejos"
            if (sinTalbot != null && e.operacion == OperacionLaplace.TALBOT) throw FalloCampo(CampoLaplace.FUNCION, Motivo.Texto("$sinTalbot; usa Stehfest, que solo usa s reales"))
            val f = FuncionDeS { re, im -> fc.evaluar(doubleArrayOf(re), doubleArrayOf(im)) }
            return PlanLaplace(e.operacion) { ctx -> Laplace.inversa(f, abscisas, e.operacion.metodo, sigma, n, ctx, sinTalbot) } to null
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }

    /** La gráfica (con más de un punto). */
    fun graficos(operacion: OperacionLaplace, r: Resultado<ConSalidas>): List<GraficoLaplace> {
        val v = (r as? Resultado.Exito<*>)?.valor as? TransformadaLaplace ?: return emptyList()
        val escena = GraficosLaplace.transformada(v) ?: return emptyList()
        val titulo = when (operacion) {
            OperacionLaplace.TALBOT -> R.string.lp_grafica_talbot
            OperacionLaplace.STEHFEST -> R.string.lp_grafica_stehfest
            OperacionLaplace.DIRECTA -> R.string.lp_grafica_directa
        }
        return listOf(GraficoLaplace(titulo, escena, "lp_grafica"))
    }

    /** La tabla para la pantalla y el CSV: las filas con valor (los huecos los dice un aviso). */
    fun tabla(r: Resultado<ConSalidas>): Traza? {
        val v = (r as? Resultado.Exito<*>)?.valor as? TransformadaLaplace ?: return null
        if (v.abscisas.size < 2) return null
        val t = v.tabla()
        return Traza(t.columnas, (0 until t.numFilas).map { t.fila(it) })
    }
}

/** Módulo Transformada de Laplace (fase 19L). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploLaplaceNombrado(@StringRes val nombre: Int, val operacion: OperacionLaplace, val ajuste: (EntradaLaplace) -> EntradaLaplace = { it }) {
    SENO(R.string.lp_ej_seno, OperacionLaplace.TALBOT),
    TE(R.string.lp_ej_te, OperacionLaplace.STEHFEST),
    DIRECTA(R.string.lp_ej_directa, OperacionLaplace.DIRECTA),
    RAIZ(R.string.lp_ej_raiz, OperacionLaplace.TALBOT, { it.copy(funcion = "1/sqrt(s)") }),
    RETARDO(R.string.lp_ej_retardo, OperacionLaplace.TALBOT, { it.copy(funcion = "exp(-s)/s") }),
    POTENCIA(R.string.lp_ej_potencia, OperacionLaplace.DIRECTA, { it.copy(funcion = "t^2") }),
}

/** Qué muestra cada ejemplo. */
val EjemploLaplaceNombrado.queMuestra: Int
    get() = when (this) {
    EjemploLaplaceNombrado.SENO -> R.string.lp_qm_seno
    EjemploLaplaceNombrado.TE -> R.string.lp_qm_te
    EjemploLaplaceNombrado.DIRECTA -> R.string.lp_qm_directa
    EjemploLaplaceNombrado.RAIZ -> R.string.lp_qm_raiz
    EjemploLaplaceNombrado.RETARDO -> R.string.lp_qm_retardo
    EjemploLaplaceNombrado.POTENCIA -> R.string.lp_qm_potencia
    }

class LaplaceViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoLaplace())
    val estado: StateFlow<EstadoLaplace> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaLaplace) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.LAPLACE)?.let { m -> OperacionLaplace.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Talbot: 1/(s² + 1) → sin t; Stehfest: 1/(s + 1)² → t·e^(−t); directa: e^(−t)·cos 2t → (s + 1)/((s + 1)² + 4). En tabla. */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.operacion) {
                OperacionLaplace.TALBOT -> e.copy(funcion = "1/(s^2+1)", modo = ModoLaplace.TABLA, desde = "0.1", hasta = "8", puntos = "80", sigma = "0", n = "14")
                OperacionLaplace.STEHFEST -> e.copy(funcion = "1/(s+1)^2", modo = ModoLaplace.TABLA, desde = "0.1", hasta = "5", puntos = "50", sigma = "0", n = "14")
                OperacionLaplace.DIRECTA -> e.copy(funcion = "exp(-t)*cos(2t)", modo = ModoLaplace.TABLA, desde = "0.5", hasta = "5", puntos = "46")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploLaplaceNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(if (_estado.value.entrada.operacion.inversa) "ft" else "Fs")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteLaplace.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaLaplace.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaLaplace.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val (graficos, tabla) = withContext(Dispatchers.Default) { InterpreteLaplace.graficos(plan.operacion, fin.resultado) to InterpreteLaplace.tabla(fin.resultado) }
            _estado.update {
                it.copy(salida = SalidaLaplace.Terminada(plan.operacion, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, tabla, entrada), enCurso = false)
            }
        }
    }
}
