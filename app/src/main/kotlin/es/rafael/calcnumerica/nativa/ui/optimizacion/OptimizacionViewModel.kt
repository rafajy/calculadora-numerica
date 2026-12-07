package es.rafael.calcnumerica.nativa.ui.optimizacion

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import es.rafael.calcnumerica.core.common.AreaAsistente
import es.rafael.calcnumerica.core.common.Asistente
import es.rafael.calcnumerica.core.common.Hallazgo
import es.rafael.calcnumerica.core.common.PreguntaAsistente
import es.rafael.calcnumerica.core.common.Respuesta
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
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
import es.rafael.calcnumerica.core.opt.OpcionesEnteras
import es.rafael.calcnumerica.core.opt.ProblemaLineal
import es.rafael.calcnumerica.core.opt.ProgramacionLineal
import es.rafael.calcnumerica.core.opt.RamificacionYPoda
import es.rafael.calcnumerica.core.opt.ResultadoEntero
import es.rafael.calcnumerica.core.opt.ResultadoLineal
import es.rafael.calcnumerica.core.opt.RestriccionLineal
import es.rafael.calcnumerica.core.opt.SentidoRestriccion
import es.rafael.calcnumerica.core.opt.BrentMin
import es.rafael.calcnumerica.core.opt.ClasificarEstacionario
import es.rafael.calcnumerica.core.opt.CompararOptimizacion
import es.rafael.calcnumerica.core.opt.FrenteDePareto
import es.rafael.calcnumerica.core.opt.FuncionParametrica
import es.rafael.calcnumerica.core.opt.Multinicio
import es.rafael.calcnumerica.core.opt.OpcionesMultinicio
import es.rafael.calcnumerica.core.opt.OpcionesPareto
import es.rafael.calcnumerica.core.opt.OpcionesSensibilidad
import es.rafael.calcnumerica.core.opt.Pareto
import es.rafael.calcnumerica.core.opt.ResultadoMultinicio
import es.rafael.calcnumerica.core.opt.ResultadoOptimizacion
import es.rafael.calcnumerica.core.opt.ResultadoRestringido
import es.rafael.calcnumerica.core.opt.ResultadoSensibilidad
import es.rafael.calcnumerica.core.opt.SensibilidadParametrica
import es.rafael.calcnumerica.core.plot.GraficosOpt
import es.rafael.calcnumerica.core.opt.Global
import es.rafael.calcnumerica.core.opt.MetodoGlobal
import es.rafael.calcnumerica.core.opt.OpcionesGlobal
import es.rafael.calcnumerica.core.opt.ResultadoGlobal
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.opt.CompararRestringida
import es.rafael.calcnumerica.core.opt.LBfgsB
import es.rafael.calcnumerica.core.opt.LagrangianoAumentado
import es.rafael.calcnumerica.core.opt.OpcionesRestringidas
import es.rafael.calcnumerica.core.opt.Penalizacion
import es.rafael.calcnumerica.core.opt.ProblemaRestringido
import es.rafael.calcnumerica.core.opt.RegionConfianza
import es.rafael.calcnumerica.core.opt.Sqp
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
    MetodoId.OPT_PENALIZACION, MetodoId.OPT_LAGRANGIANO, MetodoId.OPT_SQP, MetodoId.OPT_LBFGSB, MetodoId.OPT_REGION_CONFIANZA, MetodoId.OPT_COMPARAR_RESTRINGIDO,
    MetodoId.OPT_MULTINICIO, MetodoId.OPT_EVOLUCION_DIFERENCIAL, MetodoId.OPT_RECOCIDO, MetodoId.OPT_ENJAMBRE, MetodoId.OPT_PARETO_PONDERADA, MetodoId.OPT_PARETO_EPSILON, MetodoId.OPT_CLASIFICAR, MetodoId.OPT_SENSIBILIDAD,
    MetodoId.OPT_PROGRAMACION_LINEAL, MetodoId.OPT_PROGRAMACION_ENTERA,
)

/** ¿Es programación lineal (continua o entera)? Objetivo y restricciones lineales, sin punto inicial. */
fun esLineal(m: MetodoId): Boolean = m == MetodoId.OPT_PROGRAMACION_LINEAL || m == MetodoId.OPT_PROGRAMACION_ENTERA

/** ¿Es un método global heurístico en una caja (fase 27F)? */
fun esGlobal(m: MetodoId): Boolean = m == MetodoId.OPT_EVOLUCION_DIFERENCIAL || m == MetodoId.OPT_RECOCIDO || m == MetodoId.OPT_ENJAMBRE

/** ¿Trabaja en una caja sin punto inicial (multinicio y los globales)? */
fun enCaja(m: MetodoId): Boolean = m == MetodoId.OPT_MULTINICIO || esGlobal(m)

fun esPareto(m: MetodoId): Boolean = m == MetodoId.OPT_PARETO_PONDERADA || m == MetodoId.OPT_PARETO_EPSILON

/** ¿Admite el método restricciones generales (igualdades y desigualdades)? */
fun conRestricciones(m: MetodoId): Boolean = m == MetodoId.OPT_PENALIZACION || m == MetodoId.OPT_LAGRANGIANO || m == MetodoId.OPT_SQP || m == MetodoId.OPT_COMPARAR_RESTRINGIDO || m == MetodoId.OPT_CLASIFICAR

/** ¿Admite cotas l ≤ x ≤ u? (los de restricciones generales y los dos de solo cotas). */
fun conCotas(m: MetodoId): Boolean = conRestricciones(m) || m == MetodoId.OPT_LBFGSB || m == MetodoId.OPT_REGION_CONFIANZA || enCaja(m)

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
    /** Las restricciones (igualdades y desigualdades), una por línea o separadas por «;». */
    val restricciones: String = "",
    /** Las cotas, una por variable separadas por comas (vacío, -inf o inf: sin cota). */
    val inferiores: String = "",
    val superiores: String = "",
    /** Pareto: la segunda función; multinicio: arranques y semilla; Pareto y sensibilidad: número de puntos; sensibilidad: parámetro y su intervalo. */
    val segundaFuncion: String = "",
    val arranques: String = "30",
    val semilla: String = "1",
    val puntos: String = "21",
    val parametro: String = "p",
    val p0: String = "-1",
    val p1: String = "1",
    /** Programación lineal: maximizar o minimizar, las variables libres (pueden ser negativas), las enteras (vacío = todas) y el máximo de nodos. */
    val maximizar: Boolean = true,
    val libres: String = "",
    val enteras: String = "",
    val maxNodos: String = "10000",
    /** Fase 22D: el gradiente y la hessiana EXACTOS del objetivo (derivadas simbólicas compiladas) en lugar de diferencias. */
    val derivadaAutomatica: Boolean = true,
)

/** Los ejemplos de la pantalla (rellenan el formulario). */
enum class EjemploOptimizacion(@StringRes val nombre: Int, val entrada: EntradaOptimizacion) {
    ROSENBROCK(R.string.ot_ej_rosenbrock, EntradaOptimizacion()),
    MAL_CONDICIONADA(R.string.ot_ej_mal_condicionada, EntradaOptimizacion(funcion = "x^2 + 1000*y^2", punto = "1, 1")),
    DOS_POZOS(R.string.ot_ej_dos_pozos, EntradaOptimizacion(funcion = "(x^2 - 1)^2 + 0.3*x + y^2", punto = "1.2, 0.5")),
    SILLA(R.string.ot_ej_silla, EntradaOptimizacion(funcion = "x^2 - y^2", punto = "0, 0")),
    NO_ACOTADA(R.string.ot_ej_no_acotada, EntradaOptimizacion(funcion = "-(x^2 + y^2)", punto = "1, 1")),
    UNA_VARIABLE(R.string.ot_ej_una_variable, EntradaOptimizacion(operacion = MetodoId.OPT_BRENT_1D, funcion = "(x - 2)^2 + 1", variables = "x", a = "0", b = "5")),
    IGUALDAD(R.string.ot_ej_igualdad, EntradaOptimizacion(operacion = MetodoId.OPT_LAGRANGIANO, funcion = "x^2 + y^2", punto = "2, -1", restricciones = "x + y = 1", maxIteraciones = "200")),
    CAJA(R.string.ot_ej_caja, EntradaOptimizacion(operacion = MetodoId.OPT_LBFGSB, funcion = "(x - 3)^2 + (y + 1)^2", punto = "1, 1", inferiores = "0, 0", superiores = "2, 2", maxIteraciones = "200")),
    DESIGUALDAD(R.string.ot_ej_desigualdad, EntradaOptimizacion(operacion = MetodoId.OPT_SQP, funcion = "(x - 1)^2 + (y - 2)^2", punto = "0, 0", restricciones = "x + y <= 2", inferiores = "0, 0", superiores = "inf, inf", maxIteraciones = "200")),
    INFACTIBLE(R.string.ot_ej_infactible, EntradaOptimizacion(operacion = MetodoId.OPT_SQP, funcion = "x^2 + y^2", punto = "0.3, 0.2", restricciones = "x + y >= 3; x + y <= 1", maxIteraciones = "200")),
    RASTRIGIN(R.string.ot_ej_rastrigin, EntradaOptimizacion(operacion = MetodoId.OPT_EVOLUCION_DIFERENCIAL, funcion = "20 + x^2 - 10*cos(2*pi*x) + y^2 - 10*cos(2*pi*y)", inferiores = "-5.12, -5.12", superiores = "5.12, 5.12", semilla = "42")),
    HIMMELBLAU(R.string.ot_ej_himmelblau, EntradaOptimizacion(operacion = MetodoId.OPT_MULTINICIO, funcion = "(x^2 + y - 11)^2 + (x + y^2 - 7)^2", inferiores = "-5, -5", superiores = "5, 5", arranques = "30")),
    PARETO(R.string.ot_ej_pareto, EntradaOptimizacion(operacion = MetodoId.OPT_PARETO_EPSILON, funcion = "(x - 1)^2 + y^2", segundaFuncion = "(x + 1)^2 + y^2", punto = "0, 1", puntos = "11")),
    CLASIFICAR(R.string.ot_ej_clasificar, EntradaOptimizacion(operacion = MetodoId.OPT_CLASIFICAR, funcion = "x^2 - y^2", punto = "0, 0")),
    SENSIBILIDAD(R.string.ot_ej_sensibilidad, EntradaOptimizacion(operacion = MetodoId.OPT_SENSIBILIDAD, funcion = "(x - p)^2 + p^2", variables = "x", punto = "0", parametro = "p", p0 = "-1", p1 = "1", puntos = "21")),
    WYNDOR(R.string.ot_ej_wyndor, EntradaOptimizacion(operacion = MetodoId.OPT_PROGRAMACION_LINEAL, funcion = "3x + 5y", variables = "x, y", restricciones = "x <= 4\n2y <= 12\n3x + 2y <= 18", maximizar = true)),
    DIETA(R.string.ot_ej_dieta, EntradaOptimizacion(operacion = MetodoId.OPT_PROGRAMACION_LINEAL, funcion = "2x + 3y", variables = "x, y", restricciones = "x + y >= 4\nx - y = 1", maximizar = false)),
    ENTERA(R.string.ot_ej_entera, EntradaOptimizacion(operacion = MetodoId.OPT_PROGRAMACION_ENTERA, funcion = "5x + 8y", variables = "x, y", restricciones = "x + y <= 6\n5x + 9y <= 45", maximizar = true)),
    MOCHILA(R.string.ot_ej_mochila, EntradaOptimizacion(operacion = MetodoId.OPT_PROGRAMACION_ENTERA, funcion = "8a + 11b + 6c + 4d", variables = "a, b, c, d", restricciones = "5a + 7b + 4c + 3d <= 14\na <= 1; b <= 1; c <= 1; d <= 1", maximizar = true)),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploOptimizacion.queMuestra: Int
    get() = when (this) {
    EjemploOptimizacion.ROSENBROCK -> R.string.ot_qm_rosenbrock
    EjemploOptimizacion.MAL_CONDICIONADA -> R.string.ot_qm_mal_condicionada
    EjemploOptimizacion.DOS_POZOS -> R.string.ot_qm_dos_pozos
    EjemploOptimizacion.SILLA -> R.string.ot_qm_silla
    EjemploOptimizacion.NO_ACOTADA -> R.string.ot_qm_no_acotada
    EjemploOptimizacion.UNA_VARIABLE -> R.string.ot_qm_una_variable
    EjemploOptimizacion.IGUALDAD -> R.string.ot_qm_igualdad
    EjemploOptimizacion.CAJA -> R.string.ot_qm_caja
    EjemploOptimizacion.DESIGUALDAD -> R.string.ot_qm_desigualdad
    EjemploOptimizacion.INFACTIBLE -> R.string.ot_qm_infactible
    EjemploOptimizacion.RASTRIGIN -> R.string.ot_qm_rastrigin
    EjemploOptimizacion.HIMMELBLAU -> R.string.ot_qm_himmelblau
    EjemploOptimizacion.PARETO -> R.string.ot_qm_pareto
    EjemploOptimizacion.CLASIFICAR -> R.string.ot_qm_clasificar
    EjemploOptimizacion.SENSIBILIDAD -> R.string.ot_qm_sensibilidad
    EjemploOptimizacion.WYNDOR -> R.string.ot_qm_wyndor
    EjemploOptimizacion.DIETA -> R.string.ot_qm_dieta
    EjemploOptimizacion.ENTERA -> R.string.ot_qm_entera
    EjemploOptimizacion.MOCHILA -> R.string.ot_qm_mochila
    }


enum class CampoOptimizacion(@StringRes val nombre: Int) {
    FUNCION(R.string.ot_campo_funcion), VARIABLES(R.string.ot_campo_variables), PUNTO(R.string.ot_campo_punto), A(R.string.ot_campo_a), B(R.string.ot_campo_b),
    TOLERANCIA(R.string.ot_campo_tolerancia), MAX_ITER(R.string.ot_campo_max_iter), RESTRICCIONES(R.string.ot_campo_restricciones),
    INFERIORES(R.string.ot_campo_inferiores), SUPERIORES(R.string.ot_campo_superiores), FUNCION2(R.string.ot_campo_funcion2), ARRANQUES(R.string.ot_campo_arranques),
    SEMILLA(R.string.ot_campo_semilla), PUNTOS(R.string.ot_campo_puntos), PARAMETRO(R.string.ot_campo_parametro), P0(R.string.ot_campo_p0), P1(R.string.ot_campo_p1),
    LIBRES(R.string.ot_campo_libres), ENTERAS(R.string.ot_campo_enteras), MAX_NODOS(R.string.ot_campo_max_nodos),
}

data class ErrorEntradaOptimizacion(val campo: CampoOptimizacion, val motivo: Motivo)

sealed interface SalidaOptimizacion {
    data object Nada : SalidaOptimizacion
    data class ErrorEntrada(val error: ErrorEntradaOptimizacion) : SalidaOptimizacion
    /** [escena]: la gráfica del resultado (curvas de nivel con la trayectoria si hay dos variables, el frente de Pareto, f*(p)…), o `null`. */
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val escena: PlotScene? = null, val entrada: EntradaOptimizacion? = null) : SalidaOptimizacion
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
    val restringido: ProblemaRestringido? = null,
    val segunda: FuncionMultivariable? = null,
    val parametrica: FuncionParametrica? = null,
    val p0: Double = 0.0,
    val p1: Double = 1.0,
    val puntos: Int = 21,
    val arranques: Int = 30,
    val semilla: Long = 1L,
    /** f y las restricciones como funciones de (x, y) si hay exactamente dos variables (para las curvas de nivel). */
    val f2d: ((Double, Double) -> Double)? = null,
    val restricciones2d: List<(Double, Double) -> Double> = emptyList(),
    val nombres: List<String> = emptyList(),
    /** Programación lineal: el problema con sus coeficientes ya extraídos y el máximo de nodos de la ramificación y poda. */
    val lineal: ProblemaLineal? = null,
    val maxNodos: Int = 10_000,
) {
    /** El resultado y su gráfica (calculada aquí, en segundo plano). */
    fun ejecutarConEscena(ctx: ContextoCalculo, alEscena: (PlotScene) -> Unit): Resultado<ConSalidas> {
        val r = ejecutar(ctx)
        val valor = (r as? Resultado.Exito)?.valor ?: return r
        val etiquetaX = nombres.getOrElse(0) { "x₁" }
        val etiquetaY = nombres.getOrElse(1) { "x₂" }
        val escena = when {
            valor is ResultadoLineal && lineal != null -> GraficosOpt.programacionLineal(lineal, valor.x, valor.z)
            valor is ResultadoEntero && lineal != null -> GraficosOpt.programacionLineal(lineal, valor.x, valor.z)
            valor is ResultadoOptimizacion && f2d != null && valor.trayectoria.size >= 2 -> GraficosOpt.curvasConTrayectoria(f2d, valor.trayectoria, etiquetaX = etiquetaX, etiquetaY = etiquetaY)
            valor is ResultadoRestringido && f2d != null && valor.trayectoria.isNotEmpty() -> GraficosOpt.curvasConTrayectoria(f2d, valor.trayectoria, restricciones2d, etiquetaX = etiquetaX, etiquetaY = etiquetaY)
            valor is ResultadoMultinicio && f2d != null -> GraficosOpt.curvasConTrayectoria(f2d, emptyList(), marcas = valor.minimos.map { it.x }, etiquetaX = etiquetaX, etiquetaY = etiquetaY)
            valor is ResultadoGlobal -> GraficosOpt.serie(DoubleArray(valor.historia.size) { it.toDouble() }, valor.historia, "generación", "mejor f")
            valor is FrenteDePareto -> GraficosOpt.frentePareto(valor.puntos.map { it.f1 to it.f2 })
            valor is ResultadoSensibilidad -> GraficosOpt.serie(DoubleArray(valor.puntos.size) { valor.puntos[it].p }, DoubleArray(valor.puntos.size) { valor.puntos[it].fx }, "p", "f*(p)")
            else -> null
        }
        escena?.let(alEscena)
        return r
    }

    private fun opcionesR() = OpcionesRestringidas(tolerancia = opciones.tolerancia, maxIteraciones = opciones.maxIteraciones)

    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.OPT_SECCION_AUREA -> SeccionAurea.minimizar(checkNotNull(escalar), a, b, minimo1D, ctx)
        MetodoId.OPT_BRENT_1D -> BrentMin.minimizar(checkNotNull(escalar), a, b, minimo1D, ctx)
        MetodoId.OPT_GRADIENTE -> Gradiente.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_NEWTON -> NewtonHessiano.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_BFGS -> Bfgs.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_NELDER_MEAD -> NelderMead.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_COORDENADAS -> Coordenadas.minimizar(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_COMPARAR -> CompararOptimizacion.de(checkNotNull(multi), x0, opciones, ctx)
        MetodoId.OPT_PENALIZACION -> Penalizacion.minimizar(checkNotNull(restringido), x0, opcionesR(), ctx)
        MetodoId.OPT_LAGRANGIANO -> LagrangianoAumentado.minimizar(checkNotNull(restringido), x0, opcionesR(), ctx)
        MetodoId.OPT_SQP -> Sqp.minimizar(checkNotNull(restringido), x0, opcionesR(), ctx)
        MetodoId.OPT_LBFGSB -> LBfgsB.minimizar(checkNotNull(restringido), x0, opcionesR(), ctx)
        MetodoId.OPT_REGION_CONFIANZA -> RegionConfianza.minimizar(checkNotNull(restringido), x0, opcionesR(), ctx)
        MetodoId.OPT_COMPARAR_RESTRINGIDO -> CompararRestringida.de(checkNotNull(restringido), x0, opcionesR(), ctx)
        MetodoId.OPT_MULTINICIO -> checkNotNull(restringido).let { r -> Multinicio.minimizar(checkNotNull(multi), checkNotNull(r.inferior), checkNotNull(r.superior), OpcionesMultinicio(arranques, semilla, opciones), ctx) }
        MetodoId.OPT_EVOLUCION_DIFERENCIAL, MetodoId.OPT_RECOCIDO, MetodoId.OPT_ENJAMBRE -> checkNotNull(restringido).let { r ->
            val m = MetodoGlobal.entries.first { it.metodo == metodo }
            Global.minimizar(checkNotNull(multi), checkNotNull(r.inferior), checkNotNull(r.superior), m, OpcionesGlobal(semilla), ctx)
        }
        MetodoId.OPT_PARETO_PONDERADA -> Pareto.sumaPonderada(checkNotNull(multi), checkNotNull(segunda), x0, OpcionesPareto(puntos, opciones), ctx)
        MetodoId.OPT_PARETO_EPSILON -> Pareto.epsilonRestriccion(checkNotNull(multi), checkNotNull(segunda), x0, OpcionesPareto(puntos, opciones), ctx)
        MetodoId.OPT_CLASIFICAR -> restringido?.let { ClasificarEstacionario.conRestricciones(it, x0, ctx) } ?: ClasificarEstacionario.sinRestricciones(checkNotNull(multi), x0, ctx)
        MetodoId.OPT_SENSIBILIDAD -> SensibilidadParametrica.barrer(checkNotNull(parametrica), x0, p0, p1, OpcionesSensibilidad(puntos, opciones), ctx)
        MetodoId.OPT_PROGRAMACION_LINEAL -> ProgramacionLineal.resolver(checkNotNull(lineal), ctx)
        MetodoId.OPT_PROGRAMACION_ENTERA -> RamificacionYPoda.resolver(checkNotNull(lineal), OpcionesEnteras(maxNodos), ctx)
        else -> throw IllegalArgumentException("$metodo no es una operación de Optimización")
    }
}

internal object InterpreteOptimizacion {
    private class FalloCampo(val error: ErrorEntradaOptimizacion) : ExcepcionLigera(null)

    private fun fallo(campo: CampoOptimizacion, motivo: Motivo): Nothing = throw FalloCampo(ErrorEntradaOptimizacion(campo, motivo))

    private fun numero(texto: String, campo: CampoOptimizacion, contexto: Contexto): Double {
        if (texto.isBlank()) fallo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: fallo(campo, Motivo.NoEsNumero)
    }

    /**
     * Las restricciones: «a = b» es la igualdad (a) − (b) = 0; «a <= b» (o «≤», «<») la desigualdad (a) − (b) ≤ 0 y «a >= b» (o «≥», «>») la (b) − (a) ≤ 0. Una por
     * línea o separadas por «;».
     */
    internal fun restricciones(texto: String, variables: List<String>, contexto: Contexto): Pair<List<FuncionMultivariable>, List<FuncionMultivariable>> {
        val igualdades = ArrayList<FuncionMultivariable>()
        val desigualdades = ArrayList<FuncionMultivariable>()
        for (linea in texto.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            val ops = listOf("<=" to 'L', ">=" to 'G', "≤" to 'L', "≥" to 'G', "==" to 'E', "=" to 'E', "<" to 'L', ">" to 'G')
            val (op, tipo) = ops.firstOrNull { linea.contains(it.first) } ?: fallo(CampoOptimizacion.RESTRICCIONES, Motivo.Texto("«$linea» no es una restricción: falta «=», «<=» o «>=»"))
            val i = linea.indexOf(op)
            val izq = linea.substring(0, i).trim()
            val der = linea.substring(i + op.length).trim()
            if (izq.isEmpty() || der.isEmpty()) fallo(CampoOptimizacion.RESTRICCIONES, Motivo.Texto("«$linea»: falta un lado de la restricción"))
            val fuente = if (tipo == 'G') "($der)-($izq)" else "($izq)-($der)"
            val f = when (val r = CompiladorReal.compilar(fuente, variables, contexto)) {
                is Analizado.Ok -> r.valor
                is Analizado.Error -> fallo(CampoOptimizacion.RESTRICCIONES, Motivo.Texto("«$linea»: ${r.error.mensaje}"))
            }
            val c = FuncionMultivariable { v -> f.evaluar(v) }
            if (tipo == 'E') igualdades.add(c) else desigualdades.add(c)
        }
        return igualdades to desigualdades
    }

    /** Las cotas: vacío = ninguna; si no, una por variable separadas por comas (cada una vacía, «-inf»/«inf» o un número). */
    private fun cotas(texto: String, n: Int, campo: CampoOptimizacion, contexto: Contexto, sinCota: Double): DoubleArray? {
        if (texto.isBlank()) return null
        val partes = texto.split(',').map { it.trim() }
        if (partes.size != n) fallo(campo, Motivo.Texto("hacen falta $n valores, uno por variable (vacío, -inf o inf si no tiene cota)"))
        return DoubleArray(n) { k ->
            when (partes[k].lowercase()) {
                "" -> sinCota
                "inf", "+inf", "∞", "+∞" -> Double.POSITIVE_INFINITY
                "-inf", "-∞" -> Double.NEGATIVE_INFINITY
                else -> InterpreteRaices.escalar(partes[k], contexto) ?: fallo(campo, Motivo.Texto("«${partes[k]}» no es un número"))
            }
        }
    }

    /** Una lista de nombres separados por comas, cada uno de las [variables]: sus índices. */
    private fun indices(texto: String, variables: List<String>, campo: CampoOptimizacion): Set<Int> =
        texto.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { n ->
            variables.indexOf(n).takeIf { it >= 0 } ?: fallo(campo, Motivo.Texto("«$n» no es una de las variables (${variables.joinToString(", ")})"))
        }.toSet()

    /** Los coeficientes de una expresión lineal en las [variables], o el fallo en [campo] con [que] si no lo es. */
    private fun lineal(fuente: String, variables: List<String>, contexto: Contexto, campo: CampoOptimizacion, que: String): es.rafael.calcnumerica.core.opt.CoeficientesLineales {
        val f = when (val r = CompiladorReal.compilar(fuente, variables, contexto)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> fallo(campo, Motivo.Texto("$que: ${r.error.mensaje}"))
        }
        return ProgramacionLineal.coeficientes(FuncionMultivariable { v -> f.evaluar(v) }, variables.size)
            ?: fallo(campo, Motivo.Texto("$que no es lineal en ${variables.joinToString(", ")} (solo se admiten sumas de constantes por variables)"))
    }

    /** La programación lineal: objetivo, restricciones «a <= b», «a >= b» o «a = b» (una por línea o con «;»), libres y enteras. */
    private fun planearLineal(e: EntradaOptimizacion, variables: List<String>, contexto: Contexto): PlanOptimizacion {
        val objetivo = lineal(e.funcion.trim(), variables, contexto, CampoOptimizacion.FUNCION, "la función objetivo")
        val filas = ArrayList<RestriccionLineal>()
        for (linea in e.restricciones.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            val ops = listOf("<=" to SentidoRestriccion.MENOR_IGUAL, ">=" to SentidoRestriccion.MAYOR_IGUAL, "≤" to SentidoRestriccion.MENOR_IGUAL, "≥" to SentidoRestriccion.MAYOR_IGUAL,
                "==" to SentidoRestriccion.IGUAL, "=" to SentidoRestriccion.IGUAL, "<" to SentidoRestriccion.MENOR_IGUAL, ">" to SentidoRestriccion.MAYOR_IGUAL)
            val (op, sentido) = ops.firstOrNull { linea.contains(it.first) } ?: fallo(CampoOptimizacion.RESTRICCIONES, Motivo.Texto("«$linea» no es una restricción: falta «<=», «>=» o «="))
            val i = linea.indexOf(op)
            val izq = linea.substring(0, i).trim()
            val der = linea.substring(i + op.length).trim()
            if (izq.isEmpty() || der.isEmpty()) fallo(CampoOptimizacion.RESTRICCIONES, Motivo.Texto("«$linea»: falta un lado de la restricción"))
            val c = lineal("($izq)-($der)", variables, contexto, CampoOptimizacion.RESTRICCIONES, "«$linea»")
            if (c.coeficientes.all { it == 0.0 }) fallo(CampoOptimizacion.RESTRICCIONES, Motivo.Texto("«$linea» no depende de ninguna variable"))
            filas.add(RestriccionLineal(c.coeficientes, sentido, -c.constante))
        }
        val libres = indices(e.libres, variables, CampoOptimizacion.LIBRES)
        val entera = e.operacion == MetodoId.OPT_PROGRAMACION_ENTERA
        val enteras = if (!entera) emptySet() else indices(e.enteras, variables, CampoOptimizacion.ENTERAS).ifEmpty { variables.indices.toSet() }
        val maxNodos = if (!entera) 10_000 else {
            if (e.maxNodos.isBlank()) fallo(CampoOptimizacion.MAX_NODOS, Motivo.Falta)
            (e.maxNodos.trim().toIntOrNull() ?: fallo(CampoOptimizacion.MAX_NODOS, Motivo.NoEsEntero)).also { if (it < 1) fallo(CampoOptimizacion.MAX_NODOS, Motivo.Texto("debe ser al menos 1")) }
        }
        val problema = ProblemaLineal(variables, objetivo.coeficientes, e.maximizar, filas, objetivo.constante, libres, enteras)
        return PlanOptimizacion(e.operacion, null, null, DoubleArray(0), 0.0, 0.0, OpcionesOptimizacion(), ParametrosMinimo(), nombres = variables, lineal = problema, maxNodos = maxNodos)
    }

    fun planear(e: EntradaOptimizacion, contexto: Contexto): Pair<PlanOptimizacion?, ErrorEntradaOptimizacion?> {
        try {
            val una = esUnaVariable(e.operacion)
            if (e.funcion.isBlank()) fallo(CampoOptimizacion.FUNCION, Motivo.Falta)
            val variables = if (una) listOf("x") else e.variables.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (variables.isEmpty()) fallo(CampoOptimizacion.VARIABLES, Motivo.Falta)
            if (variables.toSet().size != variables.size) fallo(CampoOptimizacion.VARIABLES, Motivo.Texto("hay nombres repetidos"))
            for (v in variables) contexto.motivoNombreInvalido(v)?.let { fallo(CampoOptimizacion.VARIABLES, Motivo.Texto("«$v»: $it")) }
            if (esLineal(e.operacion)) return planearLineal(e, variables, contexto) to null
            val sensibilidad = e.operacion == MetodoId.OPT_SENSIBILIDAD
            var nombres = variables
            if (sensibilidad) {
                val p = e.parametro.trim()
                if (p.isEmpty()) fallo(CampoOptimizacion.PARAMETRO, Motivo.Falta)
                contexto.motivoNombreInvalido(p)?.let { fallo(CampoOptimizacion.PARAMETRO, Motivo.Texto("«$p»: $it")) }
                if (p in variables) fallo(CampoOptimizacion.PARAMETRO, Motivo.Texto("«$p» ya es una variable"))
                nombres = variables + p
            }
            val funcion = when (val r = CompiladorReal.compilar(e.funcion.trim(), nombres, contexto)) {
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
            val multinicio = enCaja(e.operacion)
            val x0 = if (multinicio) DoubleArray(variables.size) else {
                val valores = e.punto.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (valores.isEmpty()) fallo(CampoOptimizacion.PUNTO, Motivo.Falta)
                if (valores.size != variables.size) {
                    fallo(CampoOptimizacion.PUNTO, Motivo.Texto(if (variables.size == 1) "hace falta un valor, el de ${variables[0]}" else "hacen falta ${variables.size} valores, uno por variable (${variables.joinToString(", ")}), separados por comas"))
                }
                DoubleArray(valores.size) { i -> InterpreteRaices.escalar(valores[i], contexto) ?: fallo(CampoOptimizacion.PUNTO, Motivo.Texto("«${valores[i]}» no es un número")) }
            }
            val exacta = if (!sensibilidad && e.derivadaAutomatica) {
                (es.rafael.calcnumerica.core.symbolic.DerivadaAutomatica.funcion(e.funcion.trim(), variables, contexto) as? Analizado.Ok)?.valor
            } else null
            val multi = if (sensibilidad) null else exacta ?: FuncionMultivariable { v -> funcion.evaluar(v) }
            var restricciones2d: List<(Double, Double) -> Double> = emptyList()
            val restringido = if (conCotas(e.operacion) && multi != null) {
                val (igualdades, desigualdades) = if (conRestricciones(e.operacion)) restricciones(e.restricciones, variables, contexto) else emptyList<FuncionMultivariable>() to emptyList()
                restricciones2d = (igualdades + desigualdades).map { c -> { x: Double, y: Double -> c.evaluar(doubleArrayOf(x, y)) } }
                val inf = cotas(e.inferiores, variables.size, CampoOptimizacion.INFERIORES, contexto, Double.NEGATIVE_INFINITY)
                val sup = cotas(e.superiores, variables.size, CampoOptimizacion.SUPERIORES, contexto, Double.POSITIVE_INFINITY)
                if (multinicio && inf == null) fallo(CampoOptimizacion.INFERIORES, Motivo.Falta)
                if (multinicio && sup == null) fallo(CampoOptimizacion.SUPERIORES, Motivo.Falta)
                val nada = igualdades.isEmpty() && desigualdades.isEmpty() && inf == null && sup == null
                if (e.operacion == MetodoId.OPT_CLASIFICAR && nada) null else ProblemaRestringido(multi, igualdades, desigualdades, inf, sup)
            } else {
                null
            }
            fun entero(texto: String, campo: CampoOptimizacion): Int {
                if (texto.isBlank()) fallo(campo, Motivo.Falta)
                return texto.trim().toIntOrNull() ?: fallo(campo, Motivo.NoEsEntero)
            }
            var segunda: FuncionMultivariable? = null
            if (esPareto(e.operacion)) {
                if (e.segundaFuncion.isBlank()) fallo(CampoOptimizacion.FUNCION2, Motivo.Falta)
                val f2 = when (val r = CompiladorReal.compilar(e.segundaFuncion.trim(), variables, contexto)) {
                    is Analizado.Ok -> r.valor
                    is Analizado.Error -> fallo(CampoOptimizacion.FUNCION2, Motivo.Texto(r.error.mensaje))
                }
                segunda = FuncionMultivariable { v -> f2.evaluar(v) }
            }
            val puntos = if (esPareto(e.operacion) || sensibilidad) entero(e.puntos, CampoOptimizacion.PUNTOS) else 21
            val arranques = if (e.operacion == MetodoId.OPT_MULTINICIO) entero(e.arranques, CampoOptimizacion.ARRANQUES) else 30
            val semilla = if (multinicio) {
                if (e.semilla.isBlank()) fallo(CampoOptimizacion.SEMILLA, Motivo.Falta)
                e.semilla.trim().toLongOrNull() ?: fallo(CampoOptimizacion.SEMILLA, Motivo.NoEsEntero)
            } else 1L
            val p0 = if (sensibilidad) numero(e.p0, CampoOptimizacion.P0, contexto) else 0.0
            val p1 = if (sensibilidad) numero(e.p1, CampoOptimizacion.P1, contexto) else 1.0
            val parametrica = if (sensibilidad) FuncionParametrica { v, p -> funcion.evaluar(v + p) } else null
            val f2d = if (variables.size == 2 && !sensibilidad) { x: Double, y: Double -> funcion.evaluar(doubleArrayOf(x, y)) } else null
            return PlanOptimizacion(
                e.operacion, multi, null, x0, 0.0, 0.0, OpcionesOptimizacion(tolerancia, maxIter), ParametrosMinimo(), restringido,
                segunda, parametrica, p0, p1, puntos, arranques, semilla, f2d, restricciones2d, variables,
            ) to null
        } catch (f: FalloCampo) {
            return null to f.error
        }
    }
}

/** Optimización sin restricciones (SPEC §11): de una variable (sección áurea, Brent) y de varias (gradiente, Newton, BFGS, Nelder-Mead, coordenadas), con comparación. */
class OptimizacionViewModel(private val sesion: SesionCalculo = SesionCalculo(), operacionInicial: MetodoId = MetodoId.OPT_BFGS) : ViewModel() {
    /** Fase 30D: la minigráfica de f(x) con [a, b] marcado, en los métodos de una variable (en los demás, nada). */
    fun preparaVista(e: EntradaOptimizacion) =
        if (!esUnaVariable(e.operacion)) null else es.rafael.calcnumerica.nativa.dominio.VistaPreviaFuncion.preparar(e.funcion, "x", e.a, e.b, null, sesion.interprete.contexto)

    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoOptimizacion(EntradaOptimizacion(operacion = operacionInicial)))
    val estado: StateFlow<EstadoOptimizacion> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaOptimizacion) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.OPTIMIZACION)?.let { m -> cambiar(_estado.value.entrada.copy(operacion = m)) }
    }

    fun cargarEjemplo(e: EjemploOptimizacion) {
        _estado.update { it.copy(entrada = e.entrada, salida = SalidaOptimizacion.Nada) }
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun cancelar() = ejecutor.cancelar()

    fun nombreSugerido(): String = sesion.nombreLibre("x")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Fase 21L: el problema escrito para el asistente: f, el punto inicial y si hay restricciones o cotas escritas. */
    fun problemaAsistente(): ProblemaAsistente {
        val e = _estado.value.entrada
        val contexto = sesion.interprete.contexto
        val variables = e.variables.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (e.funcion.isBlank() || variables.isEmpty()) return ProblemaAsistente(AreaAsistente.OPTIMIZACION, null, "faltan la función o las variables")
        val f = (es.rafael.calcnumerica.core.expr.CompiladorReal.compilar(e.funcion.trim(), variables, contexto) as? es.rafael.calcnumerica.core.expr.Analizado.Ok)?.valor
            ?: return ProblemaAsistente(AreaAsistente.OPTIMIZACION, null, "la función no se entiende")
        val valores = e.punto.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val x0 = if (valores.size == variables.size) valores.map { InterpreteRaices.escalar(it, contexto) } else null
        val restricciones = e.restricciones.isNotBlank()
        val cotas = e.inferiores.isNotBlank() || e.superiores.isNotBlank()
        if (x0 == null || x0.any { it == null }) {
            // sin punto inicial: lo que se sabe del formulario
            return ProblemaAsistente(
                AreaAsistente.OPTIMIZACION, null, "el punto inicial no está completo",
                listOf(
                    Hallazgo(PreguntaAsistente.OPT_UNA_VARIABLE, if (variables.size == 1) Respuesta.SI else Respuesta.NO, "hay ${variables.size} variables"),
                    Hallazgo(PreguntaAsistente.OPT_RESTRICCIONES, if (restricciones) Respuesta.SI else Respuesta.NO, if (restricciones) "hay restricciones escritas" else "no hay restricciones escritas"),
                    Hallazgo(PreguntaAsistente.OPT_COTAS, if (cotas) Respuesta.SI else Respuesta.NO, if (cotas) "hay cotas escritas" else "no hay cotas escritas"),
                ),
            )
        }
        val punto = DoubleArray(x0.size) { x0[it]!! }
        return ProblemaAsistente(AreaAsistente.OPTIMIZACION, { ctx -> Asistente.sondearOptimizacion({ v -> f.evaluar(v) }, punto, restricciones, cotas, ctx) })
    }

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteOptimizacion.planear(entradaCalculo, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaOptimizacion.ErrorEntrada(checkNotNull(fallo)), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaOptimizacion.Nada, enCurso = true) }
        val escena = java.util.concurrent.atomic.AtomicReference<PlotScene?>(null)
        val largo = enCaja(plan.metodo)
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutarConEscena(ctx) { escena.set(it) } }, sesion.limites, largo = largo)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaOptimizacion.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, escena.get(), entrada = entradaCalculo), enCurso = false) }
        }
    }
}
