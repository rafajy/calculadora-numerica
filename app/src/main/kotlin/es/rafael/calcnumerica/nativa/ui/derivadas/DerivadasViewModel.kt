package es.rafael.calcnumerica.nativa.ui.derivadas

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.Math
import java.lang.System
import es.rafael.calcnumerica.core.formato.formatearRaiz
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.BarridoH
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.deriv.DerivadaDatos
import es.rafael.calcnumerica.core.deriv.Derivacion
import es.rafael.calcnumerica.core.deriv.DeteccionEsquinas
import es.rafael.calcnumerica.core.deriv.Esquema
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.deriv.Hessiana
import es.rafael.calcnumerica.core.deriv.InformeEsquina
import es.rafael.calcnumerica.core.deriv.Jacobiano
import es.rafael.calcnumerica.core.deriv.Parciales
import es.rafael.calcnumerica.core.deriv.ParametrosDerivada
import es.rafael.calcnumerica.core.deriv.PasoComplejo
import es.rafael.calcnumerica.core.deriv.Richardson
import es.rafael.calcnumerica.core.deriv.ResultadoBarrido
import es.rafael.calcnumerica.core.deriv.Stencils
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.plot.GraficosDeriv
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.roots.FuncionEscalar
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

/** Los métodos de derivación en el orden del menú. */
internal val METODOS_DERIVACION: List<MetodoId> = listOf(
    MetodoId.DERIV_DIFERENCIAS, MetodoId.DERIV_RICHARDSON, MetodoId.DERIV_PASO_COMPLEJO, MetodoId.DERIV_BARRIDO_H,
    MetodoId.DERIV_ESQUINAS, MetodoId.DERIV_DATOS, MetodoId.DERIV_JACOBIANO, MetodoId.DERIV_HESSIANA,
    MetodoId.DERIV_SIMBOLICA, // fase 22C
)

/** El nombre de la variable de la sesión con los datos de ejemplo de «Derivada de datos». */
internal const val DATOS_EJEMPLO = "datos_ejemplo"

/** Los textos del formulario (se interpretan al calcular). */
data class EntradaDeriv(
    val metodo: MetodoId = MetodoId.DERIV_DIFERENCIAS,
    val funcion: String = "",
    val variables: String = "x",
    val punto: String = "",
    val respecto: String = "",
    val orden: String = "1",
    val esquema: Esquema = Esquema.CENTRADA,
    val precision: String = "2",
    val h: String = "",
    val niveles: String = "10",
    val tabla: String = "",
    val grado: String = "2",
    val ventana: String = "5",
)

enum class CampoDeriv(@StringRes val nombre: Int) {
    FUNCION(R.string.dv_campo_funcion), VARIABLES(R.string.dv_campo_variables), PUNTO(R.string.dv_campo_punto), RESPECTO(R.string.dv_campo_respecto),
    ORDEN(R.string.dv_campo_orden), PRECISION(R.string.dv_campo_precision), H(R.string.dv_campo_h), NIVELES(R.string.dv_campo_niveles),
    TABLA(R.string.dv_campo_tabla), GRADO(R.string.dv_campo_grado), VENTANA(R.string.dv_campo_ventana),
}

class GraficoDeriv(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaDeriv {
    data object Nada : SalidaDeriv
    data class ErrorEntrada(val campo: CampoDeriv, val motivo: Motivo) : SalidaDeriv
    data class Terminada(
        val metodo: MetodoId,
        val resultado: Resultado<ConSalidas>,
        val duracionMs: Long,
        val graficos: List<GraficoDeriv>,
        /** Nombres de las columnas (variables) para mostrar un jacobiano o una hessiana. */
        val variables: List<String> = emptyList(),
        /** La entrada con que se calculó (para el informe PDF: el formulario puede haber cambiado después). */
        val entrada: EntradaDeriv? = null,
    ) : SalidaDeriv
}

data class EstadoDeriv(val entrada: EntradaDeriv = EntradaDeriv(), val salida: SalidaDeriv = SalidaDeriv.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario. */
internal class PlanDeriv(
    val metodo: MetodoId,
    val fuente: String,
    val variables: List<String>,
    val funciones: List<FuncionReal>,
    val punto: DoubleArray,
    val indice: Int,
    val parametros: ParametrosDerivada,
    val niveles: Int,
    val h: Double?,
    val x: DoubleArray,
    val y: DoubleArray,
    val orden: Int,
    val grado: Int,
    val ventana: Int,
    val contexto: Contexto,
) {
    private val f: FuncionMultivariable? get() = funciones.firstOrNull()?.let { fr -> FuncionMultivariable { fr.evaluar(it) } }

    /** La función de UNA variable que resulta de fijar las demás (la que derivan los métodos). */
    val parcial: FuncionEscalar? get() = f?.let { Parciales.parcial(it, punto, indice) }

    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.DERIV_DIFERENCIAS -> Derivacion.derivar(parcial!!, punto[indice], parametros, ctx)
        MetodoId.DERIV_RICHARDSON -> Richardson.derivar(parcial!!, punto[indice], parametros.orden, h, niveles, ctx)
        MetodoId.DERIV_PASO_COMPLEJO -> PasoComplejo.derivar(fuente, variables, punto, indice, contexto, ctx)
        MetodoId.DERIV_BARRIDO_H -> BarridoH.barrer(parcial!!, punto[indice], parametros, ctx)
        MetodoId.DERIV_ESQUINAS -> DeteccionEsquinas.analizar(parcial!!, punto[indice], ctx)
        MetodoId.DERIV_DATOS -> DerivadaDatos.derivar(x, y, orden, grado, ventana, ctx)
        MetodoId.DERIV_JACOBIANO -> Jacobiano.calcular(CampoVectorial { v -> DoubleArray(funciones.size) { funciones[it].evaluar(v) } }, punto, h, ctx)
        MetodoId.DERIV_HESSIANA -> Hessiana.calcular(f!!, punto, h, ctx)
        MetodoId.DERIV_SIMBOLICA -> es.rafael.calcnumerica.core.symbolic.Derivar.calcularEnPunto(fuente, variables, punto, indice, parametros.orden, es.rafael.calcnumerica.core.symbolic.Supuestos(), contexto, ctx)
        else -> throw IllegalArgumentException("$metodo no es un método de derivación")
    }
}

internal object InterpreteDeriv {
    class Fallo(val campo: CampoDeriv, val motivo: Motivo)

    private class FalloCampo(val campo: CampoDeriv, val motivo: Motivo) : ExcepcionLigera(null)

    /** [valorDe] da el valor actual de una variable de la sesión (los datos de «Derivada de datos» son una variable). */
    fun planear(e: EntradaDeriv, contexto: Contexto, valorDe: (String) -> Valor? = { null }): Pair<PlanDeriv?, Fallo?> {
        try {
            val usa = e.metodo.parametros
            fun numero(campo: CampoDeriv, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoDeriv, texto: String, minimo: Int, maximo: Int): Int {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
                if (n !in minimo..maximo) throw FalloCampo(campo, Motivo.Texto("debe estar entre $minimo y $maximo"))
                return n
            }
            val h = if (ParametroId.PASO_H in usa && e.h.isNotBlank()) {
                numero(CampoDeriv.H, e.h).also { if (it <= 0.0) throw FalloCampo(CampoDeriv.H, Motivo.Texto("debe ser positivo")) }
            } else null

            if (e.metodo == MetodoId.DERIV_DATOS) {
                val nombre = e.tabla.trim()
                if (nombre.isEmpty()) throw FalloCampo(CampoDeriv.TABLA, Motivo.Falta)
                val (xs, ys) = datosDe(nombre, valorDe)
                val orden = entero(CampoDeriv.ORDEN, e.orden, 1, Stencils.ORDEN_MAXIMO)
                val grado = entero(CampoDeriv.GRADO, e.grado, 1, 8)
                val ventana = entero(CampoDeriv.VENTANA, e.ventana, 2, 10_000)
                return PlanDeriv(e.metodo, "", emptyList(), emptyList(), DoubleArray(0), 0, ParametrosDerivada(), 0, null, xs, ys, orden, grado, ventana, contexto) to null
            }

            if (e.funcion.isBlank()) throw FalloCampo(CampoDeriv.FUNCION, Motivo.Falta)
            val variables = e.variables.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (variables.isEmpty()) throw FalloCampo(CampoDeriv.VARIABLES, Motivo.Falta)
            if (variables.toSet().size != variables.size) throw FalloCampo(CampoDeriv.VARIABLES, Motivo.Texto("hay nombres repetidos"))
            for (v in variables) contexto.motivoNombreInvalido(v)?.let { throw FalloCampo(CampoDeriv.VARIABLES, Motivo.Texto("«$v»: $it")) }
            val fuentes = if (e.metodo == MetodoId.DERIV_JACOBIANO) e.funcion.split(';').map { it.trim() }.filter { it.isNotEmpty() } else listOf(e.funcion.trim())
            if (fuentes.isEmpty()) throw FalloCampo(CampoDeriv.FUNCION, Motivo.Falta)
            val funciones = fuentes.map { fuente ->
                when (val r = CompiladorReal.compilar(fuente, variables, contexto)) {
                    is Analizado.Ok -> r.valor
                    is Analizado.Error -> throw FalloCampo(CampoDeriv.FUNCION, Motivo.Texto(r.error.mensaje))
                }
            }
            val valores = e.punto.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (valores.isEmpty()) throw FalloCampo(CampoDeriv.PUNTO, Motivo.Falta)
            if (valores.size != variables.size) throw FalloCampo(
                CampoDeriv.PUNTO,
                Motivo.Texto(if (variables.size == 1) "hace falta un valor, el de ${variables[0]}" else "hacen falta ${variables.size} valores, uno por variable (${variables.joinToString(", ")}), separados por comas"),
            )
            val punto = DoubleArray(valores.size) { i -> InterpreteRaices.escalar(valores[i], contexto) ?: throw FalloCampo(CampoDeriv.PUNTO, Motivo.Texto("«${valores[i]}» no es un número")) }
            var indice = 0
            if (ParametroId.VARIABLE_PARCIAL in usa && e.respecto.isNotBlank()) {
                indice = variables.indexOf(e.respecto.trim())
                if (indice < 0) throw FalloCampo(CampoDeriv.RESPECTO, Motivo.Texto("no es una de las variables (${variables.joinToString(", ")})"))
            }
            val orden = if (ParametroId.ORDEN_DERIVADA in usa) entero(CampoDeriv.ORDEN, e.orden, 1, Stencils.ORDEN_MAXIMO) else 1
            val precision = if (ParametroId.ORDEN_PRECISION in usa) entero(CampoDeriv.PRECISION, e.precision, 1, Stencils.MAX_PRECISION) else 2
            val parametros = ParametrosDerivada(orden, if (ParametroId.ESQUEMA_DIFERENCIAS in usa) e.esquema else Esquema.CENTRADA, precision, h)
            if (ParametroId.ORDEN_PRECISION in usa) {
                Stencils.problema(orden, parametros.esquema, precision)?.let { throw FalloCampo(CampoDeriv.PRECISION, Motivo.Texto(it)) }
            }
            val niveles = if (ParametroId.NIVELES_RICHARDSON in usa) entero(CampoDeriv.NIVELES, e.niveles, 2, 20) else 10
            return PlanDeriv(e.metodo, e.funcion.trim(), variables, funciones, punto, indice, parametros, niveles, h, DoubleArray(0), DoubleArray(0), orden, 2, 5, contexto) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }

    /** Los datos (x, y) de una variable de la sesión: una tabla, una función tabulada o una matriz con dos columnas. */
    private fun datosDe(nombre: String, valorDe: (String) -> Valor?): Pair<DoubleArray, DoubleArray> {
        val valor = valorDe(nombre) ?: throw FalloCampo(CampoDeriv.TABLA, Motivo.Texto("no hay ninguna variable llamada «$nombre» (impórtala desde Variables y funciones → Importar CSV)"))
        return when (valor) {
            is Valor.FuncionTabulada -> valor.xs() to valor.ys()
            is Valor.Tabla -> if (valor.columnas.size < 2) throw FalloCampo(CampoDeriv.TABLA, Motivo.Texto("«$nombre» necesita al menos dos columnas (x, y)")) else DoubleArray(valor.numFilas) { valor[it, 0] } to DoubleArray(valor.numFilas) { valor[it, 1] }
            is Valor.Matriz -> if (valor.columnas < 2) throw FalloCampo(CampoDeriv.TABLA, Motivo.Texto("«$nombre» necesita al menos dos columnas (x, y)")) else DoubleArray(valor.filas) { valor[it, 0] } to DoubleArray(valor.filas) { valor[it, 1] }
            else -> throw FalloCampo(CampoDeriv.TABLA, Motivo.Texto("«$nombre» no es una tabla de datos (es un número, un vector…)"))
        }
    }
}

/** Módulo Derivadas (SPEC §5): valida el formulario, calcula en segundo plano (cancelable) y prepara las gráficas. */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploDerivadasNombrado(@StringRes val nombre: Int, val operacion: MetodoId, val ajuste: (EntradaDeriv) -> EntradaDeriv = { it }) {
    DIFERENCIAS(R.string.dv_ej_diferencias, MetodoId.DERIV_DIFERENCIAS),
    RICHARDSON(R.string.dv_ej_richardson, MetodoId.DERIV_RICHARDSON),
    PASO_COMPLEJO(R.string.dv_ej_paso_complejo, MetodoId.DERIV_PASO_COMPLEJO),
    BARRIDO(R.string.dv_ej_barrido, MetodoId.DERIV_BARRIDO_H),
    ESQUINA(R.string.dv_ej_esquina, MetodoId.DERIV_ESQUINAS),
    JACOBIANO(R.string.dv_ej_jacobiano, MetodoId.DERIV_JACOBIANO),
    HESSIANA(R.string.dv_ej_hessiana, MetodoId.DERIV_HESSIANA),
    SIMBOLICA(R.string.dv_ej_simbolica, MetodoId.DERIV_SIMBOLICA),
}

/** Qué muestra cada ejemplo. */
val EjemploDerivadasNombrado.queMuestra: Int
    get() = when (this) {
    EjemploDerivadasNombrado.DIFERENCIAS -> R.string.dv_qm_diferencias
    EjemploDerivadasNombrado.RICHARDSON -> R.string.dv_qm_richardson
    EjemploDerivadasNombrado.PASO_COMPLEJO -> R.string.dv_qm_paso_complejo
    EjemploDerivadasNombrado.BARRIDO -> R.string.dv_qm_barrido
    EjemploDerivadasNombrado.ESQUINA -> R.string.dv_qm_esquina
    EjemploDerivadasNombrado.JACOBIANO -> R.string.dv_qm_jacobiano
    EjemploDerivadasNombrado.HESSIANA -> R.string.dv_qm_hessiana
    EjemploDerivadasNombrado.SIMBOLICA -> R.string.dv_qm_simbolica
    }

class DerivadasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    /** Fase 30D: la minigráfica de f con el punto marcado (solo con una variable; con varias o con una tabla, nada). */
    fun preparaVista(e: EntradaDeriv): (() -> es.rafael.calcnumerica.core.plot.PlotScene)? {
        val v = e.variables.trim()
        if (v.isEmpty() || ',' in v) return null
        return es.rafael.calcnumerica.nativa.dominio.VistaPreviaFuncion.preparar(e.funcion, v, null, null, e.punto.takeIf { ',' !in it }, sesion.interprete.contexto)
    }

    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoDeriv())
    val estado: StateFlow<EstadoDeriv> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaDeriv) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.DERIVADAS)?.let { m -> cambiar(_estado.value.entrada.copy(metodo = m)) }
    }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Un ejemplo del método elegido; el de los datos define antes la variable [DATOS_EJEMPLO] (21 puntos de sin x con un ruido fijo). */
    fun ejemplo() {
        val e = _estado.value.entrada
        when (e.metodo) {
            MetodoId.DERIV_DIFERENCIAS -> cambiar(e.copy(funcion = "sin(x)", variables = "x", punto = "1", respecto = "", orden = "1", esquema = Esquema.CENTRADA, precision = "2", h = ""))
            MetodoId.DERIV_RICHARDSON -> cambiar(e.copy(funcion = "exp(-x^2)", variables = "x", punto = "0.5", orden = "1", h = "", niveles = "10"))
            MetodoId.DERIV_PASO_COMPLEJO -> cambiar(e.copy(funcion = "exp(x)/sqrt(sin(x)^3+cos(x)^3)", variables = "x", punto = "1.5", respecto = ""))
            MetodoId.DERIV_BARRIDO_H -> cambiar(e.copy(funcion = "sin(x)", variables = "x", punto = "1", orden = "1", esquema = Esquema.CENTRADA, precision = "2"))
            MetodoId.DERIV_ESQUINAS -> cambiar(e.copy(funcion = "abs(x)", variables = "x", punto = "0", respecto = ""))
            MetodoId.DERIV_JACOBIANO -> cambiar(e.copy(funcion = "x^2*y; 5*x+sin(y)", variables = "x, y", punto = "1, 2", h = ""))
            MetodoId.DERIV_HESSIANA -> cambiar(e.copy(funcion = "x^2*y+sin(y*z)+exp(z)", variables = "x, y, z", punto = "1, 2, 0.5", h = ""))
            MetodoId.DERIV_SIMBOLICA -> cambiar(e.copy(funcion = "sin(x^2)", variables = "x", punto = "1", respecto = "", orden = "1"))
            MetodoId.DERIV_DATOS -> {
                val filas = (0..20).joinToString(", ") { k ->
                    val x = k * 0.25
                    val ruido = 0.02 * Math.sin(37.0 * k) // «ruido» determinista: siempre el mismo ejemplo
                    "[${"%.2f".formatearRaiz(x)}, ${"%.5f".formatearRaiz(Math.sin(x) + ruido)}]"
                }
                viewModelScope.launch {
                    sesion.definir("$DATOS_EJEMPLO = [$filas]")
                    cambiar(_estado.value.entrada.copy(tabla = DATOS_EJEMPLO, orden = "1", grado = "3", ventana = "7"))
                }
            }
            else -> Unit
        }
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploDerivadasNombrado) {
        cambiar(_estado.value.entrada.copy(metodo = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("deriv")

    /** Fase 22C: la derivada simbólica calculada como función de la sesión, df(variables) = fórmula. */
    fun guardarComoFuncion(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val s = _estado.value.salida as? SalidaDeriv.Terminada
        val d = (s?.resultado as? Resultado.Exito<*>)?.valor as? es.rafael.calcnumerica.core.symbolic.DerivadaSimbolica
            ?: return alTerminar(ErrorNumerico.ParametroInvalido("función", "no hay ninguna derivada simbólica calculada"))
        val n = nombre.trim()
        if (!Regex("[A-Za-z_][A-Za-z0-9_]*").matches(n)) return alTerminar(ErrorNumerico.ExpresionInvalida(0, "«$n» no es un nombre válido"))
        val vars = s.variables.ifEmpty { listOf(d.variable) }
        viewModelScope.launch { alTerminar(sesion.definir("$n(${vars.joinToString(", ")}) = ${d.texto}")) }
    }

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteDeriv.planear(entrada, sesion.interprete.contexto, sesion.interprete::valorDe)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaDeriv.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaDeriv.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update {
                it.copy(salida = SalidaDeriv.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, plan.variables, entrada = entrada), enCurso = false)
            }
        }
    }

    private fun graficos(plan: PlanDeriv, r: Resultado<ConSalidas>): List<GraficoDeriv> {
        val v = (r as? Resultado.Exito<*>)?.valor ?: return emptyList()
        val x = plan.punto.getOrNull(plan.indice)
        return when (plan.metodo) {
            MetodoId.DERIV_DIFERENCIAS, MetodoId.DERIV_RICHARDSON, MetodoId.DERIV_PASO_COMPLEJO -> {
                val d = (v as? Valor.Escalar)?.valor
                // la tangente solo tiene sentido para la derivada primera (el paso complejo siempre lo es)
                val primera = plan.metodo == MetodoId.DERIV_PASO_COMPLEJO || plan.parametros.orden == 1
                val g = if (d != null && x != null && primera) plan.parcial?.let { GraficosDeriv.tangente(it, x, d) } else null
                listOfNotNull(g?.let { GraficoDeriv(R.string.dv_grafica_tangente, it, "dv_grafica_tangente") })
            }
            MetodoId.DERIV_BARRIDO_H -> listOfNotNull((v as? ResultadoBarrido)?.let { GraficosDeriv.barrido(it) }?.let { GraficoDeriv(R.string.dv_grafica_barrido, it, "dv_grafica_barrido") })
            MetodoId.DERIV_ESQUINAS -> listOfNotNull((v as? InformeEsquina)?.let { i -> plan.parcial?.let { GraficosDeriv.esquina(it, i) } }?.let { GraficoDeriv(R.string.dv_grafica_esquina, it, "dv_grafica_esquina") })
            MetodoId.DERIV_SIMBOLICA -> {
                val d = v as? es.rafael.calcnumerica.core.symbolic.DerivadaSimbolica
                val df = d?.let { (CompiladorReal.compilar(it.texto, plan.variables, plan.contexto) as? Analizado.Ok)?.valor }
                val g = if (d != null && df != null && x != null) plan.parcial?.let { pf ->
                    GraficosDeriv.funcionYDerivada(pf, es.rafael.calcnumerica.core.deriv.Parciales.parcial({ p -> df.evaluar(p) }, plan.punto, plan.indice), x)
                } else null
                listOfNotNull(g?.let { GraficoDeriv(R.string.dv_grafica_simbolica, it, "dv_grafica_simbolica") })
            }
            MetodoId.DERIV_DATOS -> {
                val t = v as? Valor.Tabla
                if (t == null) emptyList() else listOfNotNull(
                    GraficosDeriv.datos(plan.x, plan.y, "datos")?.let { GraficoDeriv(R.string.dv_grafica_datos, it, "dv_grafica_datos") },
                    GraficosDeriv.datos(DoubleArray(t.numFilas) { t[it, 0] }, DoubleArray(t.numFilas) { t[it, 1] }, "derivada")?.let { GraficoDeriv(R.string.dv_grafica_derivada, it, "dv_grafica_derivada") },
                )
            }
            else -> emptyList()
        }
    }
}
