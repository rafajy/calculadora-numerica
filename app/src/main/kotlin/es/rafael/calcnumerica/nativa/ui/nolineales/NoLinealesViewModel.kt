package es.rafael.calcnumerica.nativa.ui.nolineales

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.CampoVectorial
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.nonlinear.Broyden
import es.rafael.calcnumerica.core.nonlinear.CampoParametrico
import es.rafael.calcnumerica.core.nonlinear.CompararNoLineales
import es.rafael.calcnumerica.core.nonlinear.Continuacion
import es.rafael.calcnumerica.core.nonlinear.Dogleg
import es.rafael.calcnumerica.core.nonlinear.LevenbergMarquardt
import es.rafael.calcnumerica.core.nonlinear.NewtonAmortiguado
import es.rafael.calcnumerica.core.nonlinear.OpcionesContinuacion
import es.rafael.calcnumerica.core.nonlinear.OpcionesNoLineales
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Las operaciones de «Sistemas no lineales» (SPEC §10) en el orden del menú. */
val METODOS_NO_LINEALES_PUBLICOS: List<MetodoId> = listOf(
    MetodoId.NOLINEAL_NEWTON, MetodoId.NOLINEAL_BROYDEN, MetodoId.NOLINEAL_LM, MetodoId.NOLINEAL_DOGLEG, MetodoId.NOLINEAL_COMPARAR, MetodoId.NOLINEAL_CONTINUACION,
)

/** El formulario: todos los campos son textos tal como los escribe el usuario. */
data class EntradaNoLineal(
    val operacion: MetodoId = MetodoId.NOLINEAL_NEWTON,
    val ecuaciones: String = "x^2 + y^2 = 4; x = y",
    val variables: String = "x, y",
    val punto: String = "1, 0.5",
    val tolerancia: String = "1e-10",
    val maxIteraciones: String = "100",
    val parametro: String = "l",
    val lambda0: String = "1",
    val lambda1: String = "4",
    val pasos: String = "20",
    /** Fase 22D: el jacobiano EXACTO (derivadas simbólicas compiladas) en lugar del central. */
    val derivadaAutomatica: Boolean = true,
)

/** Los ejemplos de la pantalla (rellenan el formulario). */
enum class EjemploNoLineal(@StringRes val nombre: Int, val entrada: EntradaNoLineal) {
    CIRCULO(R.string.nl_ej_circulo, EntradaNoLineal()),
    ROSENBROCK(R.string.nl_ej_rosenbrock, EntradaNoLineal(ecuaciones = "10*(y - x^2); 1 - x", punto = "-1.2, 1")),
    DOBLE(R.string.nl_ej_doble, EntradaNoLineal(ecuaciones = "x^2; y^2", punto = "1, 1", maxIteraciones = "500")),
    SIN_RAIZ(R.string.nl_ej_sin_raiz, EntradaNoLineal(ecuaciones = "x^2 + 1", variables = "x", punto = "2")),
    CONTINUACION(R.string.nl_ej_continuacion, EntradaNoLineal(operacion = MetodoId.NOLINEAL_CONTINUACION, ecuaciones = "x^2 - l", variables = "x", punto = "1")),
    TRES(R.string.nl_ej_tres, EntradaNoLineal(ecuaciones = "x + y + z - 6; x*y*z - 6; x^2 + y^2 + z^2 - 14", variables = "x, y, z", punto = "0.8, 2.2, 3.1")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploNoLineal.queMuestra: Int
    get() = when (this) {
    EjemploNoLineal.CIRCULO -> R.string.nl_qm_circulo
    EjemploNoLineal.ROSENBROCK -> R.string.nl_qm_rosenbrock
    EjemploNoLineal.DOBLE -> R.string.nl_qm_doble
    EjemploNoLineal.SIN_RAIZ -> R.string.nl_qm_sin_raiz
    EjemploNoLineal.CONTINUACION -> R.string.nl_qm_continuacion
    EjemploNoLineal.TRES -> R.string.nl_qm_tres
    }


enum class CampoNoLineal(@StringRes val nombre: Int) {
    ECUACIONES(R.string.nl_campo_ecuaciones), VARIABLES(R.string.nl_campo_variables), PUNTO(R.string.nl_campo_punto), TOLERANCIA(R.string.nl_campo_tolerancia),
    MAX_ITER(R.string.nl_campo_max_iter), PARAMETRO(R.string.nl_campo_parametro), LAMBDA0(R.string.nl_campo_lambda0), LAMBDA1(R.string.nl_campo_lambda1), PASOS(R.string.nl_campo_pasos),
}

data class ErrorEntradaNoLineal(val campo: CampoNoLineal, val motivo: Motivo)

sealed interface SalidaNoLineal {
    data object Nada : SalidaNoLineal
    data class ErrorEntrada(val error: ErrorEntradaNoLineal) : SalidaNoLineal
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaNoLineal? = null) : SalidaNoLineal
}

data class EstadoNoLineales(val entrada: EntradaNoLineal = EntradaNoLineal(), val salida: SalidaNoLineal = SalidaNoLineal.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario. */
internal class PlanNoLineal(
    val metodo: MetodoId,
    val campo: CampoVectorial?,
    val parametrico: CampoParametrico?,
    val x0: DoubleArray,
    val opciones: OpcionesNoLineales,
    val lambda0: Double,
    val lambda1: Double,
    val pasos: Int,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.NOLINEAL_NEWTON -> NewtonAmortiguado.resolver(checkNotNull(campo), x0, opciones, ctx)
        MetodoId.NOLINEAL_BROYDEN -> Broyden.resolver(checkNotNull(campo), x0, opciones, ctx)
        MetodoId.NOLINEAL_LM -> LevenbergMarquardt.resolver(checkNotNull(campo), x0, opciones, ctx)
        MetodoId.NOLINEAL_DOGLEG -> Dogleg.resolver(checkNotNull(campo), x0, opciones, ctx)
        MetodoId.NOLINEAL_COMPARAR -> CompararNoLineales.de(checkNotNull(campo), x0, opciones, ctx)
        MetodoId.NOLINEAL_CONTINUACION -> Continuacion.seguir(checkNotNull(parametrico), x0, lambda0, lambda1, OpcionesContinuacion(opciones.tolerancia.coerceAtLeast(1e-14), pasos), ctx)
        else -> throw IllegalArgumentException("$metodo no es una operación de Sistemas no lineales")
    }
}

internal object InterpreteNoLineales {
    private class FalloCampo(val error: ErrorEntradaNoLineal) : ExcepcionLigera(null)

    private fun fallo(campo: CampoNoLineal, motivo: Motivo): Nothing = throw FalloCampo(ErrorEntradaNoLineal(campo, motivo))

    private fun numero(texto: String, campo: CampoNoLineal, contexto: Contexto): Double {
        if (texto.isBlank()) fallo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: fallo(campo, Motivo.NoEsNumero)
    }

    /** «lado = lado» pasa a «(lado) − (lado)»; una ecuación sin «=» ya es F(x) = 0. */
    internal fun comoResidual(ecuacion: String): String {
        val limpia = ecuacion.trim()
        val i = limpia.indexOf('=')
        if (i < 0) return limpia
        val izq = limpia.substring(0, i).trim()
        val der = limpia.substring(i + 1).trim()
        if (izq.isEmpty() || der.isEmpty() || der.contains('=')) return limpia
        return "($izq)-($der)"
    }

    fun planear(e: EntradaNoLineal, contexto: Contexto): Pair<PlanNoLineal?, ErrorEntradaNoLineal?> {
        try {
            val continuacion = e.operacion == MetodoId.NOLINEAL_CONTINUACION
            val fuentes = e.ecuaciones.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (fuentes.isEmpty()) fallo(CampoNoLineal.ECUACIONES, Motivo.Falta)
            val variables = e.variables.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (variables.isEmpty()) fallo(CampoNoLineal.VARIABLES, Motivo.Falta)
            if (variables.toSet().size != variables.size) fallo(CampoNoLineal.VARIABLES, Motivo.Texto("hay nombres repetidos"))
            for (v in variables) contexto.motivoNombreInvalido(v)?.let { fallo(CampoNoLineal.VARIABLES, Motivo.Texto("«$v»: $it")) }
            var nombres = variables
            if (continuacion) {
                val p = e.parametro.trim()
                if (p.isEmpty()) fallo(CampoNoLineal.PARAMETRO, Motivo.Falta)
                contexto.motivoNombreInvalido(p)?.let { fallo(CampoNoLineal.PARAMETRO, Motivo.Texto("«$p»: $it")) }
                if (p in variables) fallo(CampoNoLineal.PARAMETRO, Motivo.Texto("«$p» ya es una incógnita"))
                nombres = variables + p
            }
            val funciones = fuentes.map { fuente ->
                when (val r = CompiladorReal.compilar(comoResidual(fuente), nombres, contexto)) {
                    is Analizado.Ok -> r.valor
                    is Analizado.Error -> fallo(CampoNoLineal.ECUACIONES, Motivo.Texto("«$fuente»: ${r.error.mensaje}"))
                }
            }
            val valores = e.punto.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (valores.isEmpty()) fallo(CampoNoLineal.PUNTO, Motivo.Falta)
            if (valores.size != variables.size) {
                fallo(CampoNoLineal.PUNTO, Motivo.Texto(if (variables.size == 1) "hace falta un valor, el de ${variables[0]}" else "hacen falta ${variables.size} valores, uno por incógnita (${variables.joinToString(", ")}), separados por comas"))
            }
            val x0 = DoubleArray(valores.size) { i -> InterpreteRaices.escalar(valores[i], contexto) ?: fallo(CampoNoLineal.PUNTO, Motivo.Texto("«${valores[i]}» no es un número")) }
            val tolerancia = numero(e.tolerancia, CampoNoLineal.TOLERANCIA, contexto)
            if (e.maxIteraciones.isBlank()) fallo(CampoNoLineal.MAX_ITER, Motivo.Falta)
            val maxIter = e.maxIteraciones.trim().toIntOrNull() ?: fallo(CampoNoLineal.MAX_ITER, Motivo.NoEsEntero)
            var l0 = 0.0
            var l1 = 0.0
            var pasos = 20
            if (continuacion) {
                l0 = numero(e.lambda0, CampoNoLineal.LAMBDA0, contexto)
                l1 = numero(e.lambda1, CampoNoLineal.LAMBDA1, contexto)
                if (e.pasos.isBlank()) fallo(CampoNoLineal.PASOS, Motivo.Falta)
                pasos = e.pasos.trim().toIntOrNull() ?: fallo(CampoNoLineal.PASOS, Motivo.NoEsEntero)
            }
            val exacto = if (!continuacion && e.derivadaAutomatica) {
                (es.rafael.calcnumerica.core.symbolic.DerivadaAutomatica.campo(fuentes.map { comoResidual(it) }, nombres, contexto) as? Analizado.Ok)?.valor
            } else null
            val campo = if (continuacion) null else exacto ?: CampoVectorial { v -> DoubleArray(funciones.size) { funciones[it].evaluar(v) } }
            val parametrico = if (continuacion) CampoParametrico { v, l -> val a = v + l; DoubleArray(funciones.size) { funciones[it].evaluar(a) } } else null
            return PlanNoLineal(e.operacion, campo, parametrico, x0, OpcionesNoLineales(tolerancia, maxIter), l0, l1, pasos) to null
        } catch (f: FalloCampo) {
            return null to f.error
        }
    }
}

/** Sistemas no lineales F(x) = 0 (SPEC §10): Newton, Broyden, Levenberg-Marquardt, dogleg, comparación y continuación, con cancelación y límites. */
class NoLinealesViewModel(private val sesion: SesionCalculo = SesionCalculo(), operacionInicial: MetodoId = MetodoId.NOLINEAL_NEWTON) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoNoLineales(EntradaNoLineal(operacion = operacionInicial)))
    val estado: StateFlow<EstadoNoLineales> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaNoLineal) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.SISTEMAS)?.let { m -> cambiar(_estado.value.entrada.copy(operacion = m)) }
    }

    fun cargarEjemplo(e: EjemploNoLineal) {
        _estado.update { it.copy(entrada = e.entrada, salida = SalidaNoLineal.Nada) }
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun cancelar() = ejecutor.cancelar()

    fun nombreSugerido(): String = sesion.nombreLibre("x")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteNoLineales.planear(entradaCalculo, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaNoLineal.ErrorEntrada(checkNotNull(fallo)), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaNoLineal.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaNoLineal.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada = entradaCalculo), enCurso = false) }
        }
    }
}
