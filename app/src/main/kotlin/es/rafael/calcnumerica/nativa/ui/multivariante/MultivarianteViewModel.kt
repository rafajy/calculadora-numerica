package es.rafael.calcnumerica.nativa.ui.multivariante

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
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import es.rafael.calcnumerica.core.plot.MallaSuperficie
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Superficie3D
import es.rafael.calcnumerica.core.plot.Texto
import es.rafael.calcnumerica.core.stats.Agrupamiento
import es.rafael.calcnumerica.core.stats.AnalisisComponentes
import es.rafael.calcnumerica.core.stats.InterpolacionPlano
import es.rafael.calcnumerica.core.stats.Multivariante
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

enum class OperacionMultivariante(@StringRes val nombre: Int, val metodo: MetodoId) {
    PCA(R.string.mv_op_pca, MetodoId.MULTI_PCA),
    KMEDIAS(R.string.mv_op_kmedias, MetodoId.MULTI_KMEDIAS),
    DELAUNAY(R.string.mv_op_delaunay, MetodoId.MULTI_DELAUNAY),
    RBF(R.string.mv_op_rbf, MetodoId.MULTI_RBF),
    REGRESION(R.string.mv_op_regresion, MetodoId.MULTI_REGRESION_2D);

    val enElPlano: Boolean get() = this == DELAUNAY || this == RBF || this == REGRESION
}

val OPERACIONES_MULTIVARIANTE: List<MetodoId> = OperacionMultivariante.entries.map { it.metodo }

private const val DATOS_PCA = "2.5 2.4 1.2\n0.5 0.7 0.3\n2.2 2.9 1.1\n1.9 2.2 0.8\n3.1 3.0 1.6\n2.3 2.7 1.0\n2.0 1.6 0.9\n1.0 1.1 0.4\n1.5 1.6 0.7\n1.1 0.9 0.5"
private const val DATOS_GRUPOS = "0.1 0.2\n-0.3 0.1\n0.2 -0.2\n0.0 0.4\n-0.1 -0.3\n5.1 0.2\n4.8 -0.1\n5.3 0.3\n4.9 0.4\n5.0 -0.3\n2.4 4.1\n2.6 3.8\n2.5 4.3\n2.2 4.0\n2.7 4.2"
private const val DATOS_PLANO = "0 0 1\n1 0 3\n0 1 0\n1 1 2\n0.5 0.5 1.5\n0.2 0.8 0.6\n0.8 0.3 2.3\n0.3 0.2 1.4\n0.7 0.9 1.5\n0.5 0 2"

/** El formulario de «Multivariante» (fase 27E): los datos (una fila por línea), y lo que use cada operación. */
data class EntradaMultivariante(
    val operacion: OperacionMultivariante = OperacionMultivariante.PCA,
    val datos: String = DATOS_PCA,
    val estandarizar: Boolean = false,
    val k: String = "3",
    val semilla: String = "1",
    val grado: String = "2",
)

enum class CampoMultivariante(@StringRes val nombre: Int) { DATOS(R.string.mv_datos), K(R.string.mv_k), SEMILLA(R.string.mv_semilla), GRADO(R.string.mv_grado) }

enum class EjemploMultivariante(@StringRes val nombre: Int, val entrada: EntradaMultivariante) {
    PCA(R.string.mv_ej_pca, EntradaMultivariante()),
    GRUPOS(R.string.mv_ej_grupos, EntradaMultivariante(operacion = OperacionMultivariante.KMEDIAS, datos = DATOS_GRUPOS)),
    DELAUNAY(R.string.mv_ej_delaunay, EntradaMultivariante(operacion = OperacionMultivariante.DELAUNAY, datos = DATOS_PLANO)),
    RBF(R.string.mv_ej_rbf, EntradaMultivariante(operacion = OperacionMultivariante.RBF, datos = DATOS_PLANO)),
    REGRESION(R.string.mv_ej_regresion, EntradaMultivariante(operacion = OperacionMultivariante.REGRESION, datos = DATOS_PLANO, grado = "1")),
    REGRESION_CUADRATICA(R.string.mv_ej_regresion_cuadratica, EntradaMultivariante(operacion = OperacionMultivariante.REGRESION, datos = DATOS_PLANO, grado = "2")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploMultivariante.queMuestra: Int
    get() = when (this) {
    EjemploMultivariante.PCA -> R.string.mv_qm_pca
    EjemploMultivariante.GRUPOS -> R.string.mv_qm_grupos
    EjemploMultivariante.DELAUNAY -> R.string.mv_qm_delaunay
    EjemploMultivariante.RBF -> R.string.mv_qm_rbf
    EjemploMultivariante.REGRESION -> R.string.mv_qm_regresion
    EjemploMultivariante.REGRESION_CUADRATICA -> R.string.mv_qm_regresion_cuadratica
    }


/** Lo que se dibuja: una escena 2D (biplot o grupos) o una superficie 3D. */
data class GraficaMultivariante(val escena: PlotScene?, val superficie: Superficie3D?)

sealed interface SalidaMultivariante {
    data object Nada : SalidaMultivariante
    data class ErrorEntrada(val campo: CampoMultivariante, val motivo: Motivo) : SalidaMultivariante
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val grafica: GraficaMultivariante?, val entrada: EntradaMultivariante? = null) : SalidaMultivariante
}

data class EstadoMultivariante(val entrada: EntradaMultivariante = EntradaMultivariante(), val salida: SalidaMultivariante = SalidaMultivariante.Nada, val enCurso: Boolean = false)

internal class PlanMultivariante(val op: OperacionMultivariante, val filas: List<DoubleArray>, val estandarizar: Boolean, val k: Int, val semilla: Long, val grado: Int) {
    private val xs get() = DoubleArray(filas.size) { filas[it][0] }
    private val ys get() = DoubleArray(filas.size) { filas[it][1] }
    private val zs get() = DoubleArray(filas.size) { filas[it][2] }

    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (op) {
        OperacionMultivariante.PCA -> Multivariante.componentesPrincipales(filas, estandarizar, ctx)
        OperacionMultivariante.KMEDIAS -> Multivariante.kMedias(filas, k, semilla, ctx)
        OperacionMultivariante.DELAUNAY -> Multivariante.delaunay(xs, ys, zs, ctx)
        OperacionMultivariante.RBF -> Multivariante.rbfPlacaDelgada(xs, ys, zs, ctx)
        OperacionMultivariante.REGRESION -> Multivariante.regresion2D(xs, ys, zs, grado, ctx)
    }

    fun grafica(v: ConSalidas, ctx: ContextoCalculo): GraficaMultivariante? = when (v) {
        is AnalisisComponentes -> GraficaMultivariante(biplot(v), null)
        is Agrupamiento -> GraficaMultivariante(grupos(v), null)
        is InterpolacionPlano -> {
            val x0 = xs.min(); val x1 = xs.max(); val y0 = ys.min(); val y1 = ys.max()
            val s = MallaSuperficie.muestrear(FuncionMultivariable { p -> v.evaluar(p[0], p[1]) ?: Double.NaN }, x0, x1, y0, y1, 40, ctx)
            GraficaMultivariante(null, (s as? Resultado.Exito)?.valor)
        }
        else -> null
    }

    /** Puntuaciones en (CP1, CP2) y las variables como flechas (componentes escaladas al mayor radio de las puntuaciones). */
    private fun biplot(a: AnalisisComponentes): PlotScene {
        val m = a.puntuaciones.filas
        val px = DoubleArray(m) { a.puntuaciones[it, 0] }; val py = DoubleArray(m) { if (a.puntuaciones.columnas > 1) a.puntuaciones[it, 1] else 0.0 }
        val radio = (0 until m).maxOf { kotlin.math.hypot(px[it], py[it]) }.takeIf { it > 0 } ?: 1.0
        val prims = ArrayList<es.rafael.calcnumerica.core.plot.Primitiva>()
        prims.add(Puntos(px, py, Graficos2D.color(0), 3.5f))
        for (j in 0 until a.componentes.filas) {
            val vx = a.componentes[j, 0] * radio; val vy = (if (a.componentes.columnas > 1) a.componentes[j, 1] else 0.0) * radio
            prims.add(Polilinea(doubleArrayOf(0.0, vx), doubleArrayOf(0.0, vy), Graficos2D.color(1), 2f))
            prims.add(Texto(vx, vy, "v${j + 1}", Graficos2D.color(1)))
        }
        return PlotScene(prims, EjeSpec("CP1"), EjeSpec("CP2"))
    }

    private fun grupos(g: Agrupamiento): PlotScene {
        val prims = ArrayList<es.rafael.calcnumerica.core.plot.Primitiva>()
        val dos = filas[0].size >= 2
        for (c in g.centros.indices) {
            val idx = filas.indices.filter { g.grupos[it] == c }
            prims.add(Puntos(DoubleArray(idx.size) { filas[idx[it]][0] }, DoubleArray(idx.size) { if (dos) filas[idx[it]][1] else 0.0 }, Graficos2D.color(c), 3.5f))
            prims.add(Puntos(doubleArrayOf(g.centros[c][0]), doubleArrayOf(if (dos) g.centros[c][1] else 0.0), Graficos2D.color(c), 8f))
        }
        return PlotScene(prims, EjeSpec("columna 1"), EjeSpec(if (dos) "columna 2" else ""))
    }
}

internal object InterpreteMultivariante {
    class Fallo(val campo: CampoMultivariante, val motivo: Motivo)

    /** Una fila por línea; los valores separados por espacios, comas, «;» o tabuladores (cada uno puede ser una expresión). */
    fun leerFilas(texto: String, contexto: Contexto): List<DoubleArray>? = texto.lines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.map { linea ->
        linea.split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: return null }.toDoubleArray()
    }

    fun planear(e: EntradaMultivariante, contexto: Contexto): Pair<PlanMultivariante?, Fallo?> {
        if (e.datos.isBlank()) return null to Fallo(CampoMultivariante.DATOS, Motivo.Falta)
        val filas = leerFilas(e.datos, contexto) ?: return null to Fallo(CampoMultivariante.DATOS, Motivo.NoEsNumero)
        if (filas.isEmpty()) return null to Fallo(CampoMultivariante.DATOS, Motivo.Falta)
        val p = filas[0].size
        if (filas.any { it.size != p }) return null to Fallo(CampoMultivariante.DATOS, Motivo.Texto("todas las filas con el mismo número de columnas"))
        if (e.operacion.enElPlano && p != 3) return null to Fallo(CampoMultivariante.DATOS, Motivo.Texto("tres columnas: x y z"))
        if (e.operacion == OperacionMultivariante.PCA && p < 2) return null to Fallo(CampoMultivariante.DATOS, Motivo.Texto("al menos dos columnas"))
        val k = if (e.operacion != OperacionMultivariante.KMEDIAS) 3 else e.k.trim().toIntOrNull()?.takeIf { it in 1..50 } ?: return null to Fallo(CampoMultivariante.K, Motivo.Texto("un entero entre 1 y 50"))
        val semilla = if (e.operacion != OperacionMultivariante.KMEDIAS) 1L else e.semilla.trim().toLongOrNull() ?: return null to Fallo(CampoMultivariante.SEMILLA, Motivo.NoEsEntero)
        val grado = if (e.operacion != OperacionMultivariante.REGRESION) 2 else e.grado.trim().toIntOrNull()?.takeIf { it in 1..6 } ?: return null to Fallo(CampoMultivariante.GRADO, Motivo.Texto("un entero entre 1 y 6"))
        return PlanMultivariante(e.operacion, filas, e.estandarizar, k, semilla, grado) to null
    }
}

/** Módulo «Multivariante» (fase 27E, nivel Avanzado). */
class MultivarianteViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoMultivariante())
    val estado: StateFlow<EstadoMultivariante> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaMultivariante) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploMultivariante) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("m")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteMultivariante.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaMultivariante.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaMultivariante.Nada, enCurso = true) }
        val grafica = AtomicReference<GraficaMultivariante?>(null)
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx).also { r -> if (r is Resultado.Exito) grafica.set(plan.grafica(r.valor, ctx)) } }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaMultivariante.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, grafica.get(), entrada), enCurso = false) }
        }
    }
}
