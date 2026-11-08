package es.rafael.calcnumerica.nativa.ui.optimizacion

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
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.opt.Bfgs
import es.rafael.calcnumerica.core.opt.BrentMin
import es.rafael.calcnumerica.core.opt.CompararOptimizacion
import es.rafael.calcnumerica.core.opt.Coordenadas
import es.rafael.calcnumerica.core.opt.Gradiente
import es.rafael.calcnumerica.core.opt.NelderMead
import es.rafael.calcnumerica.core.opt.NewtonHessiano
import es.rafael.calcnumerica.core.opt.OpcionesOptimizacion
import es.rafael.calcnumerica.core.opt.ParametrosMinimo
import es.rafael.calcnumerica.core.opt.SeccionAurea
import es.rafael.calcnumerica.core.roots.FuncionEscalar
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

/** Las operaciones de «Optimización» (SPEC §11, sin restricciones) en el orden del menú: dos de una variable y seis de varias. */
val METODOS_OPTIMIZACION_PUBLICOS: List<MetodoId> = listOf(
    MetodoId.OPT_SECCION_AUREA, MetodoId.OPT_BRENT_1D, MetodoId.OPT_GRADIENTE, MetodoId.OPT_NEWTON, MetodoId.OPT_BFGS, MetodoId.OPT_NELDER_MEAD, MetodoId.OPT_COORDENADAS, MetodoId.OPT_COMPARAR,
)

/** ¿Es un método de UNA variable en un intervalo [a, b]? */
fun esUnaVariable(m: MetodoId): Boolean = m == MetodoId.OPT_SECCION_AUREA || m == MetodoId.OPT_BRENT_1D

/** El formulario: todos los campos son textos tal como los escribe el usuario. */
data class EntradaOptimizacion(
    val operacion: MetodoId = MetodoId.OPT_BFGS,
    val funcion: String = "100*(y - x^2)^2 + (1 - x)^2",
    val variables: String = "x, y",
    val punto: String = "-1.2, 1",
    val a: String = "0",
    val b: String = "5",
    val tolerancia: String = "1e-8",
    val maxIteraciones: String = "1000",
)

/** Los ejemplos de la pantalla (rellenan el formulario). */
enum class EjemploOptimizacion(@StringRes val nombre: Int, val entrada: EntradaOptimizacion) {
    ROSENBROCK(R.string.ot_ej_rosenbrock, EntradaOptimizacion()),
    MAL_CONDICIONADA(R.string.ot_ej_mal_condicionada, EntradaOptimizacion(funcion = "x^2 + 1000*y^2", punto = "1, 1")),
    DOS_POZOS(R.string.ot_ej_dos_pozos, EntradaOptimizacion(funcion = "(x^2 - 1)^2 + 0.3*x + y^2", punto = "1.2, 0.5")),
    SILLA(R.string.ot_ej_silla, EntradaOptimizacion(funcion = "x^2 - y^2", punto = "0, 0")),
    NO_ACOTADA(R.string.ot_ej_no_acotada, EntradaOptimizacion(funcion = "-(x^2 + y^2)", punto = "1, 1")),
    UNA_VARIABLE(R.string.ot_ej_una_variable, EntradaOptimizacion(operacion = MetodoId.OPT_BRENT_1D, funcion = "(x - 2)^2 + 1", variables = "x", a = "0", b = "5")),
}

enum class CampoOptimizacion(@StringRes val nombre: Int) {
    FUNCION(R.string.ot_campo_funcion), VARIABLES(R.string.ot_campo_variables), PUNTO(R.string.ot_campo_punto), A(R.string.ot_campo_a), B(R.string.ot_campo_b),
    TOLERANCIA(R.string.ot_campo_tolerancia), MAX_ITER(R.string.ot_campo_max_iter),
}

data class ErrorEntradaOptimizacion(val campo: CampoOptimizacion, val motivo: Motivo)

sealed interface SalidaOptimizacion {
    data object Nada : SalidaOptimizacion
    data class ErrorEntrada(val error: ErrorEntradaOptimizacion) : SalidaOptimizacion
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long) : SalidaOptimizacion
}

data class EstadoOptimizacion(val entrada: EntradaOptimizacion = EntradaOptimizacion(), val salida: SalidaOptimizacion = SalidaOptimizacion.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario. */
internal class PlanOptimizacion(
    val metodo: MetodoId,
    val multi: FuncionMultivariable?,
    val escalar: FuncionEscalar?,
    val x0: DoubleArray,
    val a: Double,
    val b: Double,
    val opciones: OpcionesOptimizacion,
    val minimo1D: ParametrosMinimo,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.OPT_SECCION_AUREA -> SeccionAurea.minimizar(checkNotNull(escalar), a, b, minimo1D, ctx)
        MetodoId.OPT_BRENT_1D -> BrentMin.minimizar(checkNotNull(escalar), a, b, minimo1D, ctx)
        MetodoId.OPT_GRADIENTE -> Gradiente.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_NEWTON -> NewtonHessiano.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_BFGS -> Bfgs.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_NELDER_MEAD -> NelderMead.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_COORDENADAS -> Coordenadas.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_COMPARAR -> CompararOptimizacion.de(checkNotNull(multi), x0, opciones, ctx)
        else -> throw IllegalArgumentException("$metodo no es una operación de Optimización")
    }
}

internal object InterpreteOptimizacion {
    private class FalloCampo(val error: ErrorEntradaOptimizacion) : RuntimeException(null, null, false, false)

    private fun fallo(campo: CampoOptimizacion, motivo: Motivo): Nothing = throw FalloCampo(ErrorEntradaOptimizacion(campo, motivo))

    private fun numero(texto: String, campo: CampoOptimizacion, contexto: Contexto): Double {
        if (texto.isBlank()) fallo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: fallo(campo, Motivo.NoEsNumero)
    }

    fun planear(e: EntradaOptimizacion, contexto: Contexto): Pair<PlanOptimizacion?, ErrorEntradaOptimizacion?> {
        try {
            val una = esUnaVariable(e.operacion)
            if (e.funcion.isBlank()) fallo(CampoOptimizacion.FUNCION, Motivo.Falta)
            val variables = if (una) listOf("x") else e.variables.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (variables.isEmpty()) fallo(CampoOptimizacion.VARIABLES, Motivo.Falta)
            if (variables.toSet().size != variables.size) fallo(CampoOptimizacion.VARIABLES, Motivo.Texto("hay nombres repetidos"))
            for (v in variables) contexto.motivoNombreInvalido(v)?.let { fallo(CampoOptimizacion.VARIABLES, Motivo.Texto("«$v»: $it")) }
            val funcion = when (val r = CompiladorReal.compilar(e.funcion.trim(), variables, contexto)) {
                is Analizado.Ok -> r.valor
                is Analizado.Error -> fallo(CampoOptimizacion.FUNCION, Motivo.Texto(r.error.mensaje))
            }
            val tolerancia = numero(e.tolerancia, CampoOptimizacion.TOLERANCIA, contexto)
            if (e.maxIteraciones.isBlank()) fallo(CampoOptimizacion.MAX_ITER, Motivo.Falta)
            val maxIter = e.maxIteraciones.trim().toIntOrNull() ?: fallo(CampoOptimizacion.MAX_ITER, Motivo.NoEsEntero)
            if (una) {
                val a = numero(e.a, CampoOptimizacion.A, contexto)
                val b = numero(e.b, CampoOptimizacion.B, contexto)
                val f = FuncionEscalar { t -> funcion.evaluar(doubleArrayOf(t)) }
                return PlanOptimizacion(e.operacion, null, f, DoubleArray(0), a, b, OpcionesOptimizacion(), ParametrosMinimo(tolRel = tolerancia, maxIter = maxIter)) to null
            }
            val valores = e.punto.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (valores.isEmpty()) fallo(CampoOptimizacion.PUNTO, Motivo.Falta)
            if (valores.size != variables.size) {
                fallo(CampoOptimizacion.PUNTO, Motivo.Texto(if (variables.size == 1) "hace falta un valor, el de ${variables[0]}" else "hacen falta ${variables.size} valores, uno por variable (${variables.joinToString(", ")}), separados por comas"))
            }
            val x0 = DoubleArray(valores.size) { i -> InterpreteRaices.escalar(valores[i], contexto) ?: fallo(CampoOptimizacion.PUNTO, Motivo.Texto("«${valores[i]}» no es un número")) }
            val multi = FuncionMultivariable { v -> funcion.evaluar(v) }
            return PlanOptimizacion(e.operacion, multi, null, x0, 0.0, 0.0, OpcionesOptimizacion(tolerancia, maxIter), ParametrosMinimo()) to null
        } catch (f: FalloCampo) {
            return null to f.error
        }
    }
}

/** Optimización sin restricciones (SPEC §11): de una variable (sección áurea, Brent) y de varias (gradiente, Newton, BFGS, Nelder-Mead, coordenadas), con comparación. */
class OptimizacionViewModel(private val sesion: SesionCalculo = SesionCalculo(), operacionInicial: MetodoId = MetodoId.OPT_BFGS) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoOptimizacion(EntradaOptimizacion(operacion = operacionInicial)))
    val estado: StateFlow<EstadoOptimizacion> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaOptimizacion) = _estado.update { it.copy(entrada = entrada) }

    fun cargarEjemplo(e: EjemploOptimizacion) = _estado.update { it.copy(entrada = e.entrada, salida = SalidaOptimizacion.Nada) }

    fun cancelar() = ejecutor.cancelar()

    fun nombreSugerido(): String = sesion.nombreLibre("x")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val (plan, fallo) = InterpreteOptimizacion.planear(_estado.value.entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaOptimizacion.ErrorEntrada(checkNotNull(fallo)), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaOptimizacion.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, Limites.Predeterminados, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaOptimizacion.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L), enCurso = false) }
        }
    }
}
