package es.rafael.calcnumerica.nativa.ui.caos

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.chaos.Caos
import es.rafael.calcnumerica.core.chaos.CuencasNewton
import es.rafael.calcnumerica.core.chaos.EspectroLyapunov
import es.rafael.calcnumerica.core.chaos.Fractales
import es.rafael.calcnumerica.core.chaos.ImagenFractal
import es.rafael.calcnumerica.core.chaos.OrbitaHenon
import es.rafael.calcnumerica.core.chaos.SeccionPoincare
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorComplejo
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.GraficosVectorial
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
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
import java.util.concurrent.atomic.AtomicReference

/** Las operaciones del módulo «Caos y fractales» (fase 25G). */
enum class OperacionCaos(@StringRes val nombre: Int, val metodo: MetodoId) {
    LYAPUNOV(R.string.ca2_op_lyapunov, MetodoId.CAOS_LYAPUNOV_EDO),
    POINCARE(R.string.ca2_op_poincare, MetodoId.CAOS_POINCARE),
    HENON(R.string.ca2_op_henon, MetodoId.CAOS_HENON),
    MANDELBROT(R.string.ca2_op_mandelbrot, MetodoId.FRACTAL_MANDELBROT),
    JULIA(R.string.ca2_op_julia, MetodoId.FRACTAL_JULIA),
    NEWTON(R.string.ca2_op_newton, MetodoId.FRACTAL_NEWTON);

    val usaEdo get() = this == LYAPUNOV || this == POINCARE
    val usaVentana get() = this == MANDELBROT || this == JULIA || this == NEWTON
}

val OPERACIONES_CAOS: List<MetodoId> = OperacionCaos.entries.map { it.metodo }

/** El formulario: un sistema de EDO (estados y derivadas separados por «;»), Hénon, o una ventana del plano complejo para los fractales. */
data class EntradaCaos(
    val operacion: OperacionCaos = OperacionCaos.LYAPUNOV,
    val estados: String = "x; y; z",
    val ecuaciones: String = "10*(y - x); x*(28 - z) - y; x*y - 8/3*z",
    val inicial: String = "1; 1; 1",
    val paso: String = "0.01",
    val transitorio: String = "20",
    val tiempo: String = "200",
    val plano: String = "z",
    val valorPlano: String = "27",
    val a: String = "1.4",
    val b: String = "0.3",
    val iteraciones: String = "100000",
    val x0: String = "-2", val x1: String = "1", val y0: String = "-1.5", val y1: String = "1.5",
    val resolucion: String = "200",
    val maxIter: String = "300",
    val c: String = "-0.8 + 0.156i",
    val polinomio: String = "1 0 0 -1",
)

enum class CampoCaos(@StringRes val nombre: Int) {
    ESTADOS(R.string.ca2_estados), ECUACIONES(R.string.ca2_ecuaciones), INICIAL(R.string.ca2_inicial), PASO(R.string.ca2_paso), TRANSITORIO(R.string.ca2_transitorio),
    TIEMPO(R.string.ca2_tiempo), PLANO(R.string.ca2_plano), VALOR_PLANO(R.string.ca2_valor_plano), A(R.string.ca2_a), B(R.string.ca2_b), ITERACIONES(R.string.ca2_iteraciones),
    VENTANA(R.string.ca2_ventana), RESOLUCION(R.string.ca2_resolucion), MAX_ITER(R.string.ca2_max_iter), C(R.string.ca2_c), POLINOMIO(R.string.ca2_polinomio),
}

enum class EjemploCaos(@StringRes val nombre: Int, val entrada: EntradaCaos) {
    LORENZ(R.string.ca2_ej_lorenz, EntradaCaos()),
    ROSSLER(R.string.ca2_ej_rossler, EntradaCaos(ecuaciones = "-y - z; x + 0.2*y; 0.2 + z*(x - 5.7)", inicial = "1; 1; 0", tiempo = "300")),
    SECCION(R.string.ca2_ej_seccion, EntradaCaos(operacion = OperacionCaos.POINCARE, tiempo = "100")),
    HENON(R.string.ca2_ej_henon, EntradaCaos(operacion = OperacionCaos.HENON)),
    MANDELBROT(R.string.ca2_ej_mandelbrot, EntradaCaos(operacion = OperacionCaos.MANDELBROT)),
    JULIA(R.string.ca2_ej_julia, EntradaCaos(operacion = OperacionCaos.JULIA, x0 = "-1.6", x1 = "1.6", y0 = "-1.2", y1 = "1.2")),
    NEWTON(R.string.ca2_ej_newton, EntradaCaos(operacion = OperacionCaos.NEWTON, x0 = "-2", x1 = "2", y0 = "-2", y1 = "2")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploCaos.queMuestra: Int
    get() = when (this) {
    EjemploCaos.LORENZ -> R.string.ca2_qm_lorenz
    EjemploCaos.ROSSLER -> R.string.ca2_qm_rossler
    EjemploCaos.SECCION -> R.string.ca2_qm_seccion
    EjemploCaos.HENON -> R.string.ca2_qm_henon
    EjemploCaos.MANDELBROT -> R.string.ca2_qm_mandelbrot
    EjemploCaos.JULIA -> R.string.ca2_qm_julia
    EjemploCaos.NEWTON -> R.string.ca2_qm_newton
    }


/** Los dibujos: el principal (atractor, sección, órbita o imagen) y, en Lyapunov, la convergencia de los exponentes. */
class DibujosCaos(val principal: PlotScene, val secundario: PlotScene?)

sealed interface SalidaCaos {
    data object Nada : SalidaCaos
    data class ErrorEntrada(val campo: CampoCaos, val motivo: Motivo) : SalidaCaos
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val dibujos: DibujosCaos?, val nombres: List<String>, val entrada: EntradaCaos? = null) : SalidaCaos
}

data class EstadoCaos(val entrada: EntradaCaos = EntradaCaos(), val salida: SalidaCaos = SalidaCaos.Nada, val enCurso: Boolean = false)

internal class PlanCaos(val metodo: MetodoId, val nombres: List<String>, private val calculo: (ContextoCalculo) -> Resultado<ConSalidas>, private val plano: Int) {
    fun ejecutar(ctx: ContextoCalculo) = calculo(ctx)

    fun dibujar(v: ConSalidas): DibujosCaos? = when (v) {
        is EspectroLyapunov -> {
            val principal = if (v.trayectoria.first().size >= 3) GraficosVectorial.espacio(null, v.trayectoria.map { it.copyOf(3) }, null)
            else PlotScene(listOf(Polilinea(DoubleArray(v.trayectoria.size) { v.trayectoria[it][0] }, DoubleArray(v.trayectoria.size) { v.trayectoria[it].getOrElse(1) { 0.0 } }, Graficos2D.color(0), 1f)), EjeSpec(nombres[0]), EjeSpec(nombres.getOrElse(1) { "" }))
            val n = v.exponentes.size
            val evol = PlotScene((0 until n).map { i -> Polilinea(v.tiempos, DoubleArray(v.tiempos.size) { v.evolucion[it][i] }, Graficos2D.color(i), 1.8f) }, EjeSpec("t"), EjeSpec("λ"))
            DibujosCaos(principal, evol)
        }
        is SeccionPoincare -> {
            val otros = nombres.indices.filter { it != plano }.take(2)
            val i = otros.getOrElse(0) { 0 }; val j = otros.getOrElse(1) { i }
            DibujosCaos(PlotScene(listOf(Puntos(DoubleArray(v.puntos.size) { v.puntos[it][i] }, DoubleArray(v.puntos.size) { v.puntos[it][j] }, Graficos2D.color(0), 2.5f)), EjeSpec(nombres[i]), EjeSpec(nombres[j])), null)
        }
        is OrbitaHenon -> DibujosCaos(PlotScene(listOf(Puntos(v.xs, v.ys, Graficos2D.color(0), 1f)), EjeSpec("x"), EjeSpec("y")), null)
        is ImagenFractal -> DibujosCaos(v.escena, null)
        is CuencasNewton -> DibujosCaos(v.escena, null)
        else -> null
    }
}

internal object InterpreteCaos {
    class Fallo(val campo: CampoCaos, val motivo: Motivo)

    private class FalloCampo(val campo: CampoCaos, val motivo: Motivo) : ExcepcionLigera(null)

    private fun partes(t: String) = t.split(';').map { it.trim() }

    private fun numero(campo: CampoCaos, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoCaos, texto: String): Int = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)

    @Suppress("UNCHECKED_CAST")
    private fun <V : ConSalidas> r(x: Resultado<V>): Resultado<ConSalidas> = x as Resultado<ConSalidas>

    fun planear(e: EntradaCaos, contexto: Contexto): Pair<PlanCaos?, Fallo?> = try {
        val op = e.operacion
        val plan = when {
            op.usaEdo -> {
                val nombres = partes(e.estados).filter { it.isNotEmpty() }
                if (nombres.isEmpty()) throw FalloCampo(CampoCaos.ESTADOS, Motivo.Falta)
                val n = nombres.size
                val eqs = partes(e.ecuaciones)
                if (e.ecuaciones.isBlank()) throw FalloCampo(CampoCaos.ECUACIONES, Motivo.Falta)
                if (eqs.size != n) throw FalloCampo(CampoCaos.ECUACIONES, Motivo.Texto("una derivada por estado ($n), separadas por «;»"))
                val vars = listOf("t") + nombres
                val fs = eqs.map { q -> when (val c = CompiladorReal.compilar(q, vars, contexto)) { is Analizado.Ok -> c.valor; is Analizado.Error -> throw FalloCampo(CampoCaos.ECUACIONES, Motivo.Texto(c.error.mensaje)) } }
                val y0 = partes(e.inicial).map { numero(CampoCaos.INICIAL, it, contexto) }
                if (y0.size != n) throw FalloCampo(CampoCaos.INICIAL, Motivo.Texto("un valor por estado ($n)"))
                val paso = numero(CampoCaos.PASO, e.paso, contexto)
                val tiempo = numero(CampoCaos.TIEMPO, e.tiempo, contexto)
                val f = { t: Double, y: DoubleArray -> val arg = DoubleArray(n + 1); arg[0] = t; for (i in 0 until n) arg[1 + i] = y[i]; DoubleArray(n) { fs[it].evaluar(arg) } }
                if (op == OperacionCaos.LYAPUNOV) {
                    val tr = numero(CampoCaos.TRANSITORIO, e.transitorio, contexto)
                    PlanCaos(op.metodo, nombres, { ctx -> r(Caos.lyapunov(f, y0.toDoubleArray(), paso, tr, tiempo, ctx)) }, -1)
                } else {
                    val pl = nombres.indexOf(e.plano.trim()).also { if (it < 0) throw FalloCampo(CampoCaos.PLANO, Motivo.Texto("debe ser uno de los estados (${nombres.joinToString(", ")})")) }
                    val v = numero(CampoCaos.VALOR_PLANO, e.valorPlano, contexto)
                    PlanCaos(op.metodo, nombres, { ctx -> r(Caos.poincare(f, y0.toDoubleArray(), pl, v, paso, tiempo, ctx)) }, pl)
                }
            }
            op == OperacionCaos.HENON -> {
                val a = numero(CampoCaos.A, e.a, contexto); val b = numero(CampoCaos.B, e.b, contexto)
                val it = entero(CampoCaos.ITERACIONES, e.iteraciones)
                PlanCaos(op.metodo, listOf("x", "y"), { _ -> r(Caos.henon(a, b, it)) }, -1)
            }
            else -> {
                val x0 = numero(CampoCaos.VENTANA, e.x0, contexto); val x1 = numero(CampoCaos.VENTANA, e.x1, contexto)
                val y0 = numero(CampoCaos.VENTANA, e.y0, contexto); val y1 = numero(CampoCaos.VENTANA, e.y1, contexto)
                if (x1 <= x0 || y1 <= y0) throw FalloCampo(CampoCaos.VENTANA, Motivo.Texto("x mín < x máx e y mín < y máx"))
                val res = entero(CampoCaos.RESOLUCION, e.resolucion).also { if (it !in 10..400) throw FalloCampo(CampoCaos.RESOLUCION, Motivo.Texto("entre 10 y 400")) }
                // píxeles cuadrados: la resolución es la del lado mayor
                val col = if (x1 - x0 >= y1 - y0) res else maxOf(2, (res * (x1 - x0) / (y1 - y0)).toInt())
                val fil = if (y1 - y0 >= x1 - x0) res else maxOf(2, (res * (y1 - y0) / (x1 - x0)).toInt())
                when (op) {
                    OperacionCaos.NEWTON -> {
                        val coef = e.polinomio.trim().split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: throw FalloCampo(CampoCaos.POLINOMIO, Motivo.Texto("«$it» no es un número")) }
                        if (coef.size < 2) throw FalloCampo(CampoCaos.POLINOMIO, Motivo.Texto("los coeficientes de mayor a menor grado, al menos dos"))
                        PlanCaos(op.metodo, emptyList(), { ctx -> r(Fractales.newton(coef.reversed(), x0, x1, y0, y1, col, fil, ctx)) }, -1)
                    }
                    else -> {
                        val mx = entero(CampoCaos.MAX_ITER, e.maxIter).also { if (it !in 10..100_000) throw FalloCampo(CampoCaos.MAX_ITER, Motivo.Texto("entre 10 y 100000")) }
                        if (op == OperacionCaos.MANDELBROT) PlanCaos(op.metodo, emptyList(), { ctx -> r(Fractales.mandelbrot(x0, x1, y0, y1, col, fil, mx, ctx)) }, -1)
                        else {
                            if (e.c.isBlank()) throw FalloCampo(CampoCaos.C, Motivo.Falta)
                            val cf = (CompiladorComplejo.compilar(e.c, emptyList(), contexto) as? Analizado.Ok)?.valor?.evaluar(DoubleArray(0), DoubleArray(0)) ?: throw FalloCampo(CampoCaos.C, Motivo.NoEsNumero)
                            PlanCaos(op.metodo, emptyList(), { ctx -> r(Fractales.julia(cf[0], cf[1], x0, x1, y0, y1, col, fil, mx, ctx)) }, -1)
                        }
                    }
                }
            }
        }
        plan to null
    } catch (x: FalloCampo) {
        null to Fallo(x.campo, x.motivo)
    }
}

/** Módulo «Caos y fractales» (fase 25G, nivel Avanzado). */
class CaosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCaos())
    val estado: StateFlow<EstadoCaos> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCaos) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.CAOS)?.let { m -> OperacionCaos.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    fun ejemplo(ej: EjemploCaos) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("caos")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteCaos.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCaos.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCaos.Nada, enCurso = true) }
        val dibujos = AtomicReference<DibujosCaos?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) dibujos.set(plan.dibujar(r.valor))
                r
            },
            sesion.limites, largo = true,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaCaos.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, dibujos.get().takeIf { fin.resultado is Resultado.Exito }, plan.nombres, entrada), enCurso = false)
            }
        }
    }
}
