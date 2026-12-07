package es.rafael.calcnumerica.nativa.ui.estadistica

import java.lang.Math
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
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.plot.GraficosEstad
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.stats.Anova
import es.rafael.calcnumerica.core.stats.CalculoDistribucion
import es.rafael.calcnumerica.core.stats.Correlacion
import es.rafael.calcnumerica.core.stats.Descripcion
import es.rafael.calcnumerica.core.stats.Descriptiva
import es.rafael.calcnumerica.core.stats.EvaluacionDistribucion
import es.rafael.calcnumerica.core.stats.Inferencia
import es.rafael.calcnumerica.core.stats.PuntosQQ
import es.rafael.calcnumerica.core.stats.NoParametricos
import es.rafael.calcnumerica.core.stats.IntervaloBootstrap
import es.rafael.calcnumerica.core.stats.GraficoQQ
import es.rafael.calcnumerica.core.stats.EstadisticoBootstrap
import es.rafael.calcnumerica.core.stats.ContrasteRangos
import es.rafael.calcnumerica.core.stats.Bootstrap
import es.rafael.calcnumerica.core.stats.ModeloLineal
import es.rafael.calcnumerica.core.stats.RegresionMultiple
import es.rafael.calcnumerica.core.stats.TablaAnova
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.LecturaDatos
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

/** Lo que se calcula en el módulo Estadística (fase 17C) y con qué método. */
enum class OperacionEstad(val metodo: MetodoId) {
    DESCRIPTIVA(MetodoId.ESTAD_DESCRIPTIVA),
    DISTRIBUCION(MetodoId.ESTAD_DISTRIBUCION),
    INTERVALO_MEDIA(MetodoId.ESTAD_INTERVALO),
    INTERVALO_PROPORCION(MetodoId.ESTAD_INTERVALO),
    T_UNA(MetodoId.ESTAD_CONTRASTE_T),
    T_DOS(MetodoId.ESTAD_CONTRASTE_T),
    CHI2(MetodoId.ESTAD_CHI2_BONDAD),
    // fase 21K
    MANN_WHITNEY(MetodoId.ESTAD_MANN_WHITNEY),
    WILCOXON(MetodoId.ESTAD_WILCOXON),
    BOOTSTRAP(MetodoId.ESTAD_BOOTSTRAP),
    QQ(MetodoId.ESTAD_QQ),

    // pestaña «Varias variables» (fase 21J)
    REGRESION(MetodoId.ESTAD_REGRESION_MULTIPLE),
    CORRELACION(MetodoId.ESTAD_CORRELACION),
    ANOVA(MetodoId.ESTAD_ANOVA),
    KRUSKAL_WALLIS(MetodoId.ESTAD_KRUSKAL_WALLIS),
    ;

    /** De la pestaña «Varias variables» (los datos son una tabla). */
    val varias: Boolean get() = this == REGRESION || this == CORRELACION || this == ANOVA || this == KRUSKAL_WALLIS
}

enum class CampoEstad(@StringRes val nombre: Int) {
    DATOS(R.string.st_campo_datos), DATOS2(R.string.st_campo_datos2), A(R.string.st_campo_a), B(R.string.st_campo_b), X(R.string.st_campo_x),
    P(R.string.st_campo_p), NIVEL(R.string.st_campo_nivel), MU0(R.string.st_campo_mu0), EXITOS(R.string.st_campo_exitos), N(R.string.st_campo_n),
    ESPERADOS(R.string.st_campo_esperados),
    C(R.string.st_campo_c), REPLICAS(R.string.st_campo_replicas), SEMILLA(R.string.st_campo_semilla),
    TABLA(R.string.st_campo_tabla), COLUMNA_Y(R.string.st_campo_columna_y), COLUMNAS_X(R.string.st_campo_columnas_x), GRUPOS(R.string.st_campo_grupos),
}

/** Los campos que usa cada operación (los demás no se muestran). */
fun OperacionEstad.campos(distribucion: TipoDistribucion): Set<CampoEstad> = when (this) {
    OperacionEstad.DESCRIPTIVA -> setOf(CampoEstad.DATOS)
    OperacionEstad.DISTRIBUCION -> parametros(distribucion) + setOf(CampoEstad.X, CampoEstad.P)
    OperacionEstad.INTERVALO_MEDIA -> setOf(CampoEstad.DATOS, CampoEstad.NIVEL)
    OperacionEstad.INTERVALO_PROPORCION -> setOf(CampoEstad.EXITOS, CampoEstad.N, CampoEstad.NIVEL)
    OperacionEstad.T_UNA -> setOf(CampoEstad.DATOS, CampoEstad.MU0)
    OperacionEstad.T_DOS -> setOf(CampoEstad.DATOS, CampoEstad.DATOS2)
    OperacionEstad.CHI2 -> setOf(CampoEstad.DATOS, CampoEstad.ESPERADOS)
    OperacionEstad.REGRESION, OperacionEstad.CORRELACION -> setOf(CampoEstad.TABLA, CampoEstad.COLUMNA_Y, CampoEstad.COLUMNAS_X)
    OperacionEstad.ANOVA, OperacionEstad.KRUSKAL_WALLIS -> setOf(CampoEstad.TABLA, CampoEstad.COLUMNA_Y, CampoEstad.GRUPOS)
    OperacionEstad.MANN_WHITNEY -> setOf(CampoEstad.DATOS, CampoEstad.DATOS2)
    OperacionEstad.WILCOXON -> setOf(CampoEstad.DATOS, CampoEstad.DATOS2, CampoEstad.MU0)
    OperacionEstad.BOOTSTRAP -> setOf(CampoEstad.DATOS, CampoEstad.NIVEL, CampoEstad.REPLICAS, CampoEstad.SEMILLA)
    OperacionEstad.QQ -> setOf(CampoEstad.DATOS) + parametros(distribucion)
}

/** Los campos de los parámetros de una distribución: a, b y c según cuántos tenga. */
private fun parametros(d: TipoDistribucion): Set<CampoEstad> = listOf(CampoEstad.A, CampoEstad.B, CampoEstad.C).take(d.numParametros).toSet()

data class EntradaEstad(
    val operacion: OperacionEstad = OperacionEstad.DESCRIPTIVA,
    val datos: String = "",
    val datos2: String = "",
    val distribucion: TipoDistribucion = TipoDistribucion.NORMAL,
    /** El primer parámetro de la distribución: μ, ν, k, n o λ. */
    val a: String = "0",
    /** El segundo: σ o p (la normal y la binomial). */
    val b: String = "1",
    val x: String = "",
    val p: String = "",
    val nivel: String = "0.95",
    val mu0: String = "0",
    val exitos: String = "",
    val n: String = "",
    /** Esperados del χ² (proporciones o cuentas); vacío = reparto uniforme. */
    val esperados: String = "",
    /** El tercer parámetro de la distribución (el n de la hipergeométrica). */
    val c: String = "",
    /** Bootstrap (fase 21K): qué se estima, cuántas réplicas y la semilla. */
    val estadistico: EstadisticoBootstrap = EstadisticoBootstrap.MEDIA,
    val replicas: String = "2000",
    val semilla: String = "1",
    /** Varias variables: la tabla (una variable o el texto de un CSV). */
    val tabla: String = "",
    /** La respuesta (regresión), la y (correlación) o los valores (ANOVA): número o nombre de columna; vacía = la primera libre. */
    val columnaY: String = "",
    /** Las predictoras (regresión, vacía = todas las demás) o la x (correlación). */
    val columnasX: String = "",
    /** La columna con el grupo de cada dato (ANOVA); vacía = cada columna es un grupo. */
    val grupos: String = "",
)

data class GraficoEstad(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaEstad {
    data object Nada : SalidaEstad
    data class ErrorEntrada(val campo: CampoEstad, val motivo: Motivo) : SalidaEstad
    data class Terminada(val operacion: OperacionEstad, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoEstad>, val entrada: EntradaEstad? = null) : SalidaEstad
}

data class EstadoEstad(val entrada: EntradaEstad = EntradaEstad(), val salida: SalidaEstad = SalidaEstad.Nada, val enCurso: Boolean = false)

/** Los datos de las gráficas de «Varias variables»: la x y la y de la correlación, o los grupos del ANOVA. */
class DatosVarias(val nombreX: String = "", val nombreY: String = "", val x: DoubleArray? = null, val y: DoubleArray? = null, val grupos: List<DoubleArray>? = null)

/** Lo que se va a calcular, ya leído. */
class PlanEstad(
    val operacion: OperacionEstad, private val calculo: (ContextoCalculo) -> Resultado<ConSalidas>, val distribucion: TipoDistribucion, val a: Double, val b: Double, val x: Double?,
    val varias: DatosVarias? = null,
    val c: Double = 0.0,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = calculo(ctx)
}

/** Lee el formulario de Estadística (los números admiten expresiones; las listas, variables y tablas importadas de CSV). */
object InterpreteEstad {
    class Fallo(val campo: CampoEstad, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEstad, val motivo: Motivo) : Exception()

    private fun calc(f: (ContextoCalculo) -> Resultado<*>): (ContextoCalculo) -> Resultado<*> = f

    /** Una columna de [t] por su número (desde 1) o su nombre (sin distinguir mayúsculas). */
    private fun columna(t: Valor.Tabla, texto: String, campo: CampoEstad): Int {
        val s = texto.trim()
        s.toIntOrNull()?.let { k ->
            if (k in 1..t.columnas.size) return k - 1
            throw FalloCampo(campo, Motivo.Texto("la tabla tiene ${t.columnas.size} columnas: no hay columna $k"))
        }
        val i = t.columnas.indexOfFirst { it.trim().equals(s, ignoreCase = true) }
        if (i < 0) throw FalloCampo(campo, Motivo.Texto("no hay ninguna columna «$s»; las columnas son: ${t.columnas.joinToString(", ")}"))
        return i
    }

    /** Varias columnas separadas por comas o punto y coma, sin repetir. */
    private fun columnas(t: Valor.Tabla, texto: String, campo: CampoEstad): List<Int> {
        val r = texto.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { columna(t, it, campo) }
        if (r.isEmpty()) throw FalloCampo(campo, Motivo.Falta)
        if (r.toSet().size != r.size) throw FalloCampo(campo, Motivo.Texto("hay una columna repetida"))
        return r
    }

    fun planear(e: EntradaEstad, interprete: Interprete): Pair<PlanEstad?, Fallo?> {
        try {
            fun lista(campo: CampoEstad, texto: String): DoubleArray = LecturaDatos.vector(texto, interprete).let { (v, m) -> v ?: throw FalloCampo(campo, m!!) }
            fun numero(campo: CampoEstad, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, interprete.contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoEstad, texto: String): Int = numero(campo, texto).let { if (it != floor(it) || it > Int.MAX_VALUE) throw FalloCampo(campo, Motivo.NoEsEntero) else it.toInt() }
            fun nivel(): Double = numero(CampoEstad.NIVEL, e.nivel).let { if (it > 0 && it < 1) it else throw FalloCampo(CampoEstad.NIVEL, Motivo.Texto("debe estar entre 0 y 1 (0.95 = 95 %)")) }
            val d = e.distribucion
            var a = 0.0
            var b = 0.0
            var x: Double? = null
            var varias: DatosVarias? = null
            var c = 0.0
            /** Los parámetros de la distribución elegida, cada uno señalado en su campo si no vale. */
            fun leerParametros() {
                val campos = listOf(CampoEstad.A, CampoEstad.B, CampoEstad.C)
                val textos = listOf(e.a, e.b, e.c)
                val v = DoubleArray(3) { if (it < d.numParametros) numero(campos[it], textos[it]) else 0.0 }
                CalculoDistribucion.parametroInvalido(d, v[0], v[1], v[2])?.let { (i, m) -> throw FalloCampo(campos[i], Motivo.Texto(m)) }
                a = v[0]; b = v[1]; c = v[2]
            }
            /** Los grupos de una tabla: con columna de grupos (formato largo) o una columna por grupo. */
            fun gruposDeTabla(t: Valor.Tabla): Pair<List<DoubleArray>, List<String>> {
                val col = { j: Int -> DoubleArray(t.numFilas) { t[it, j] } }
                if (e.grupos.isBlank()) {
                    if (t.columnas.size < 2) throw FalloCampo(CampoEstad.GRUPOS, Motivo.Texto("con una sola columna hay que decir cuál tiene el grupo de cada dato"))
                    return t.columnas.indices.map(col) to t.columnas
                }
                val ig = columna(t, e.grupos, CampoEstad.GRUPOS)
                val iv = if (e.columnaY.isBlank()) t.columnas.indices.firstOrNull { it != ig } ?: throw FalloCampo(CampoEstad.TABLA, Motivo.Texto("falta la columna de los valores"))
                else columna(t, e.columnaY, CampoEstad.COLUMNA_Y)
                if (iv == ig) throw FalloCampo(CampoEstad.COLUMNA_Y, Motivo.Texto("los valores y los grupos son la misma columna"))
                val v = col(iv)
                val g = col(ig)
                val etiquetas = g.distinct().sorted()
                return etiquetas.map { et -> v.indices.filter { g[it] == et }.map { v[it] }.toDoubleArray() } to
                    etiquetas.map { et -> if (et == Math.rint(et) && kotlin.math.abs(et) < 1e15) et.toLong().toString() else et.toString() }
            }
            val calculo: (ContextoCalculo) -> Resultado<*> = when (e.operacion) {
                OperacionEstad.DESCRIPTIVA -> lista(CampoEstad.DATOS, e.datos).let { v -> calc { Descriptiva.de(v) } }
                OperacionEstad.DISTRIBUCION -> {
                    leerParametros()
                    x = if (e.x.isBlank()) null else numero(CampoEstad.X, e.x)
                    val p = if (e.p.isBlank()) null else numero(CampoEstad.P, e.p)
                    if (x == null && p == null) throw FalloCampo(CampoEstad.X, Motivo.Texto("escribe x (para las probabilidades) o p (para el cuantil)"))
                    if (p != null && !(p > 0 && p < 1)) throw FalloCampo(CampoEstad.P, Motivo.Texto("debe estar entre 0 y 1 (sin incluirlos)"))
                    val aa = a
                    val bb = b
                    val cc = c
                    val xx = x
                    calc { CalculoDistribucion.evaluar(d, aa, bb, xx, p, cc) }
                }
                OperacionEstad.INTERVALO_MEDIA -> { val v = lista(CampoEstad.DATOS, e.datos); val nv = nivel(); calc { Inferencia.intervaloMedia(v, nv) } }
                OperacionEstad.INTERVALO_PROPORCION -> {
                    val k = entero(CampoEstad.EXITOS, e.exitos)
                    val n = entero(CampoEstad.N, e.n)
                    if (n < 1) throw FalloCampo(CampoEstad.N, Motivo.Texto("debe ser al menos 1"))
                    if (k < 0 || k > n) throw FalloCampo(CampoEstad.EXITOS, Motivo.Texto("deben estar entre 0 y n"))
                    val nv = nivel()
                    calc { Inferencia.intervaloProporcion(k, n, nv) }
                }
                OperacionEstad.T_UNA -> { val v = lista(CampoEstad.DATOS, e.datos); val m = numero(CampoEstad.MU0, e.mu0); calc { Inferencia.tUnaMuestra(v, m) } }
                OperacionEstad.T_DOS -> { val v = lista(CampoEstad.DATOS, e.datos); val w = lista(CampoEstad.DATOS2, e.datos2); calc { Inferencia.tWelch(v, w) } }
                OperacionEstad.CHI2 -> {
                    val o = lista(CampoEstad.DATOS, e.datos)
                    val esp = if (e.esperados.isBlank()) null else lista(CampoEstad.ESPERADOS, e.esperados)
                    if (esp != null && esp.size != o.size) throw FalloCampo(CampoEstad.ESPERADOS, Motivo.Texto("debe haber tantos como observados (${o.size})"))
                    calc { Inferencia.chiBondad(o, esp) }
                }
                OperacionEstad.MANN_WHITNEY -> { val v = lista(CampoEstad.DATOS, e.datos); val w = lista(CampoEstad.DATOS2, e.datos2); calc { NoParametricos.mannWhitney(v, w, it) } }
                OperacionEstad.WILCOXON -> {
                    val v = lista(CampoEstad.DATOS, e.datos)
                    val w = if (e.datos2.isBlank()) null else lista(CampoEstad.DATOS2, e.datos2)
                    if (w != null && w.size != v.size) throw FalloCampo(CampoEstad.DATOS2, Motivo.Texto("pareada: debe tener tantos datos como la primera (${v.size})"))
                    val m = if (w == null) numero(CampoEstad.MU0, e.mu0) else 0.0
                    calc { NoParametricos.wilcoxon(v, w, m, it) }
                }
                OperacionEstad.BOOTSTRAP -> {
                    val v = lista(CampoEstad.DATOS, e.datos)
                    val nv = nivel()
                    val reps = entero(CampoEstad.REPLICAS, e.replicas)
                    if (reps !in Bootstrap.MIN_REPLICAS..Bootstrap.MAX_REPLICAS) throw FalloCampo(CampoEstad.REPLICAS, Motivo.Texto("deben estar entre ${Bootstrap.MIN_REPLICAS} y ${Bootstrap.MAX_REPLICAS}"))
                    val sem = numero(CampoEstad.SEMILLA, e.semilla).let { if (it != floor(it) || kotlin.math.abs(it) > 9e15) throw FalloCampo(CampoEstad.SEMILLA, Motivo.NoEsEntero) else it.toLong() }
                    val est = e.estadistico
                    calc { Bootstrap.intervalo(v, est, nv, reps, sem, it) }
                }
                OperacionEstad.QQ -> {
                    val v = lista(CampoEstad.DATOS, e.datos)
                    leerParametros()
                    val dist = d.crear(a, b, c)
                    calc { GraficoQQ.calcular(v, dist) }
                }
                OperacionEstad.KRUSKAL_WALLIS -> {
                    val t = LecturaDatos.tabla(e.tabla, interprete).let { (v, m) -> v ?: throw FalloCampo(CampoEstad.TABLA, m!!) }
                    val (gs, _) = gruposDeTabla(t)
                    varias = DatosVarias(grupos = gs)
                    calc { NoParametricos.kruskalWallis(gs, it) }
                }
                OperacionEstad.REGRESION, OperacionEstad.CORRELACION, OperacionEstad.ANOVA -> {
                    val t = LecturaDatos.tabla(e.tabla, interprete).let { (v, m) -> v ?: throw FalloCampo(CampoEstad.TABLA, m!!) }
                    val col = { j: Int -> DoubleArray(t.numFilas) { t[it, j] } }
                    when (e.operacion) {
                        OperacionEstad.REGRESION -> {
                            if (t.columnas.size < 2) throw FalloCampo(CampoEstad.TABLA, Motivo.Texto("hacen falta al menos 2 columnas: la respuesta y una predictora"))
                            val iy = if (e.columnaY.isBlank()) 0 else columna(t, e.columnaY, CampoEstad.COLUMNA_Y)
                            val ix = if (e.columnasX.isBlank()) t.columnas.indices.filter { it != iy } else columnas(t, e.columnasX, CampoEstad.COLUMNAS_X)
                            if (iy in ix) throw FalloCampo(CampoEstad.COLUMNAS_X, Motivo.Texto("«${t.columnas[iy]}» es la respuesta: no puede ser también predictora"))
                            val y = col(iy)
                            val xs = ix.map(col)
                            val nombres = ix.map { t.columnas[it] }
                            calc { RegresionMultiple.ajustar(y, xs, nombres, it) }
                        }
                        OperacionEstad.CORRELACION -> {
                            if (t.columnas.size < 2) throw FalloCampo(CampoEstad.TABLA, Motivo.Texto("hacen falta al menos 2 columnas"))
                            val ixDada = if (e.columnasX.isBlank()) null else columnas(t, e.columnasX, CampoEstad.COLUMNAS_X).also {
                                if (it.size != 1) throw FalloCampo(CampoEstad.COLUMNAS_X, Motivo.Texto("en la correlación es una sola columna"))
                            }.first()
                            val iyDada = if (e.columnaY.isBlank()) null else columna(t, e.columnaY, CampoEstad.COLUMNA_Y)
                            val ix = ixDada ?: t.columnas.indices.first { it != iyDada }
                            val iy = iyDada ?: t.columnas.indices.first { it != ix }
                            if (ix == iy) throw FalloCampo(CampoEstad.COLUMNA_Y, Motivo.Texto("la x y la y son la misma columna"))
                            val xv = col(ix)
                            val yv = col(iy)
                            varias = DatosVarias(t.columnas[ix], t.columnas[iy], xv, yv)
                            calc { Correlacion.calcular(xv, yv, it) }
                        }
                        else -> {
                            val (gs, nombres) = gruposDeTabla(t)
                            varias = DatosVarias(grupos = gs)
                            calc { Anova.unFactor(gs, it, nombres) }
                        }
                    }
                }
            }
            return PlanEstad(e.operacion, calculo, d, a, b, x, varias, c) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }
}

/** Módulo Estadística y probabilidad (fase 17C). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploEstadisticaNombrado(@StringRes val nombre: Int, val operacion: OperacionEstad, val ajuste: (EntradaEstad) -> EntradaEstad = { it }) {
    DESCRIPTIVA(R.string.st_ej_descriptiva, OperacionEstad.DESCRIPTIVA),
    NORMAL(R.string.st_ej_normal, OperacionEstad.DISTRIBUCION),
    INTERVALO(R.string.st_ej_intervalo, OperacionEstad.INTERVALO_MEDIA),
    DOS_MUESTRAS(R.string.st_ej_dos_muestras, OperacionEstad.T_DOS),
    DADO(R.string.st_ej_dado, OperacionEstad.CHI2),
    LONGLEY(R.string.st_ej_longley, OperacionEstad.REGRESION),
    ANOVA(R.string.st_ej_anova, OperacionEstad.ANOVA),
    BOOTSTRAP(R.string.st_ej_bootstrap, OperacionEstad.BOOTSTRAP),
}

/** Qué muestra cada ejemplo. */
val EjemploEstadisticaNombrado.queMuestra: Int
    get() = when (this) {
    EjemploEstadisticaNombrado.DESCRIPTIVA -> R.string.st_qm_descriptiva
    EjemploEstadisticaNombrado.NORMAL -> R.string.st_qm_normal
    EjemploEstadisticaNombrado.INTERVALO -> R.string.st_qm_intervalo
    EjemploEstadisticaNombrado.DOS_MUESTRAS -> R.string.st_qm_dos_muestras
    EjemploEstadisticaNombrado.DADO -> R.string.st_qm_dado
    EjemploEstadisticaNombrado.LONGLEY -> R.string.st_qm_longley
    EjemploEstadisticaNombrado.ANOVA -> R.string.st_qm_anova
    EjemploEstadisticaNombrado.BOOTSTRAP -> R.string.st_qm_bootstrap
    }

class EstadisticaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEstad())
    val estado: StateFlow<EstadoEstad> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEstad) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.ESTADISTICA)?.let { m -> OperacionEstad.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    /** Otra distribución, con unos parámetros típicos. */
    fun distribucion(t: TipoDistribucion) = cambiar(
        _estado.value.entrada.let { e ->
            val (a, b, c) = when (t) {
                TipoDistribucion.NORMAL -> Triple("0", "1", "")
                TipoDistribucion.T -> Triple("10", "", "")
                TipoDistribucion.CHI2 -> Triple("3", "", "")
                TipoDistribucion.BINOMIAL -> Triple("10", "0.5", "")
                TipoDistribucion.POISSON -> Triple("4", "", "")
                TipoDistribucion.UNIFORME -> Triple("0", "1", "")
                TipoDistribucion.EXPONENCIAL -> Triple("1", "", "")
                TipoDistribucion.GAMMA -> Triple("2", "1", "")
                TipoDistribucion.BETA -> Triple("2", "5", "")
                TipoDistribucion.F -> Triple("3", "10", "")
                TipoDistribucion.LOGNORMAL -> Triple("0", "1", "")
                TipoDistribucion.WEIBULL -> Triple("1.5", "1", "")
                TipoDistribucion.GEOMETRICA -> Triple("0.3", "", "")
                TipoDistribucion.HIPERGEOMETRICA -> Triple("50", "12", "10")
                TipoDistribucion.BINOMIAL_NEGATIVA -> Triple("3", "0.4", "")
            }
            e.copy(distribucion = t, a = a, b = b.ifEmpty { e.b }, c = c.ifEmpty { e.c })
        },
    )

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() {
        val e = _estado.value.entrada
        val muestra = "2.5, 3.1, 4.7, 1.8, 3.3, 5.2, 2.9, 4.1, 3.8, 6.0, 2.2, 3.6"
        cambiar(
            when (e.operacion) {
                OperacionEstad.DESCRIPTIVA -> e.copy(datos = muestra)
                OperacionEstad.DISTRIBUCION -> e.copy(distribucion = TipoDistribucion.NORMAL, a = "0", b = "1", x = "1.96", p = "0.975")
                OperacionEstad.INTERVALO_MEDIA -> e.copy(datos = muestra, nivel = "0.95")
                OperacionEstad.INTERVALO_PROPORCION -> e.copy(exitos = "37", n = "50", nivel = "0.95")
                OperacionEstad.T_UNA -> e.copy(datos = muestra, mu0 = "3")
                OperacionEstad.T_DOS -> e.copy(datos = muestra, datos2 = "4.1, 5.0, 3.9, 6.2, 5.5, 4.8, 5.9, 4.4")
                OperacionEstad.CHI2 -> e.copy(datos = "25, 17, 15, 23, 24, 16", esperados = "")
                OperacionEstad.MANN_WHITNEY -> e.copy(datos = "8.50, 9.48, 8.65, 8.16, 8.83, 7.76, 8.63", datos2 = "8.27, 8.20, 8.25, 8.14, 9.00, 8.10, 7.20, 8.32, 7.70")
                OperacionEstad.WILCOXON -> e.copy(datos = "1.83, 0.50, 1.62, 2.48, 1.68, 1.88, 1.55, 3.06, 1.30", datos2 = "0.878, 0.647, 0.598, 2.05, 1.06, 1.29, 1.06, 3.14, 1.29")
                OperacionEstad.BOOTSTRAP -> e.copy(datos = muestra, nivel = "0.95", replicas = "2000", semilla = "1", estadistico = EstadisticoBootstrap.MEDIANA)
                OperacionEstad.QQ -> e.copy(datos = muestra, distribucion = TipoDistribucion.NORMAL, a = "3.6", b = "1.2")
                OperacionEstad.KRUSKAL_WALLIS -> e.copy(tabla = EJEMPLO_KRUSKAL, columnaY = "cosecha", grupos = "metodo")
                OperacionEstad.REGRESION -> e.copy(tabla = EJEMPLO_LONGLEY, columnaY = "y", columnasX = "")
                OperacionEstad.CORRELACION -> e.copy(tabla = EJEMPLO_CORRELACION, columnasX = "x", columnaY = "y")
                OperacionEstad.ANOVA -> e.copy(tabla = EJEMPLO_ANOVA, columnaY = "resistencia", grupos = "instrumento")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploEstadisticaNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(base: String = "est"): String = sesion.nombreLibre(base)

    /** Un CSV importado: se guarda como variable y pasa a ser la tabla de «Varias variables». */
    fun guardarDatosImportados(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch {
            val error = sesion.guardarComoVariable(nombre, valor)
            if (error == null) cambiar(_estado.value.entrada.copy(tabla = nombre.trim()))
            alTerminar(error)
        }
    }

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEstad.planear(entrada, sesion.interprete)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaEstad.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEstad.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaEstad.Terminada(plan.operacion, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, entrada), enCurso = false) }
        }
    }

    private fun graficos(plan: PlanEstad, r: Resultado<ConSalidas>): List<GraficoEstad> {
        val v = (r as? Resultado.Exito<*>)?.valor ?: return emptyList()
        return listOfNotNull(
            (v as? Descripcion)?.let { d -> GraficosEstad.histograma(d.histograma)?.let { GraficoEstad(R.string.st_grafica_histograma, it, "st_grafica_histograma") } },
            (v as? EvaluacionDistribucion)?.let { d -> GraficosEstad.distribucion(plan.distribucion, plan.a, plan.b, d.x, d.cuantil, plan.c)?.let { GraficoEstad(R.string.st_grafica_distribucion, it, "st_grafica_distribucion") } },
            (v as? ModeloLineal)?.let { m -> GraficosEstad.residuos(m.ajustados, m.residuos)?.let { GraficoEstad(R.string.st_grafica_residuos, it, "st_grafica_residuos") } },
            plan.varias?.takeIf { plan.operacion == OperacionEstad.CORRELACION }?.let { d ->
                GraficosEstad.dispersion(d.x!!, d.y!!, d.nombreX, d.nombreY)?.let { GraficoEstad(R.string.st_grafica_dispersion, it, "st_grafica_dispersion") }
            },
            (v as? TablaAnova)?.let { a -> plan.varias?.grupos?.let { g -> GraficosEstad.grupos(g, a.medias)?.let { GraficoEstad(R.string.st_grafica_grupos, it, "st_grafica_grupos") } } },
            (v as? ContrasteRangos)?.takeIf { plan.operacion == OperacionEstad.KRUSKAL_WALLIS }?.let { _ ->
                plan.varias?.grupos?.let { g -> GraficosEstad.grupos(g, DoubleArray(g.size) { Descriptiva.mediana(g[it]) })?.let { GraficoEstad(R.string.st_grafica_grupos_mediana, it, "st_grafica_grupos") } }
            },
            (v as? IntervaloBootstrap)?.let { b -> GraficosEstad.bootstrap(b)?.let { GraficoEstad(R.string.st_grafica_bootstrap, it, "st_grafica_bootstrap") } },
            (v as? PuntosQQ)?.let { q -> GraficoEstad(R.string.st_grafica_qq, q.escena(), "st_grafica_qq") },
        )
    }
}

/** Longley (1967), del NIST StRD: empleo total frente a seis indicadores económicos de EE. UU., 1947–1962. Sus coeficientes están certificados. */
internal const val EJEMPLO_LONGLEY = "y,x1,x2,x3,x4,x5,x6\n60323,83.0,234289,2356,1590,107608,1947\n61122,88.5,259426,2325,1456,108632,1948\n" +
    "60171,88.2,258054,3682,1616,109773,1949\n61187,89.5,284599,3351,1650,110929,1950\n63221,96.2,328975,2099,3099,112075,1951\n" +
    "63639,98.1,346999,1932,3594,113270,1952\n64989,99.0,365385,1870,3547,115094,1953\n63761,100.0,363112,3578,3350,116219,1954\n" +
    "66019,101.2,397469,2904,3048,117388,1955\n67857,104.6,419180,2822,2857,118734,1956\n68169,108.4,442769,2936,2798,120445,1957\n" +
    "66513,110.8,444546,4681,2637,121950,1958\n68655,112.6,482704,3813,2552,123366,1959\n69564,114.2,502601,3931,2514,125368,1960\n" +
    "69331,115.7,518173,4806,2572,127852,1961\n70551,116.9,554894,4007,2827,130081,1962"

/** Ocho pares sin empates: con tan pocos datos las p de Spearman y Kendall son las exactas de la permutación. */
internal const val EJEMPLO_CORRELACION = "x,y\n7.1,2.1\n6.4,1.9\n8.0,2.8\n5.2,1.5\n9.3,3.1\n6.9,2.4\n7.7,2.0\n8.4,2.9"

/** SiRstv, del NIST StRD: la resistividad de una oblea de silicio medida con 5 instrumentos, 5 veces cada uno. F certificada = 1,18046237440255. */
internal const val EJEMPLO_ANOVA = "instrumento,resistencia\n1,196.3052\n1,196.1240\n1,196.1890\n1,196.2569\n1,196.3403\n" +
    "2,196.3042\n2,196.3825\n2,196.1669\n2,196.3257\n2,196.0422\n3,196.1303\n3,196.2005\n3,196.2889\n3,196.0343\n3,196.1811\n" +
    "4,196.2795\n4,196.1748\n4,196.1494\n4,196.1485\n4,195.9885\n5,196.2119\n5,196.1051\n5,196.1850\n5,196.0052\n5,196.2090"

/** Cuatro grupos con empates: cosechas con cuatro métodos de cultivo (los datos del ejemplo del maíz de Conover, tal como se recuerdan; sin cotejar con el libro). */
internal const val EJEMPLO_KRUSKAL = "metodo,cosecha\n1,83\n1,91\n1,94\n1,89\n1,89\n1,96\n1,91\n1,92\n1,90\n" +
    "2,91\n2,90\n2,81\n2,83\n2,84\n2,83\n2,88\n2,91\n2,89\n2,84\n3,101\n3,100\n3,91\n3,93\n3,96\n3,95\n3,94\n" +
    "4,78\n4,82\n4,81\n4,77\n4,79\n4,81\n4,80\n4,81"
