package es.rafael.calcnumerica.nativa.ui.estadistica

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
import es.rafael.calcnumerica.core.stats.CalculoDistribucion
import es.rafael.calcnumerica.core.stats.Descripcion
import es.rafael.calcnumerica.core.stats.Descriptiva
import es.rafael.calcnumerica.core.stats.EvaluacionDistribucion
import es.rafael.calcnumerica.core.stats.Inferencia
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
}

enum class CampoEstad(@StringRes val nombre: Int) {
    DATOS(R.string.st_campo_datos), DATOS2(R.string.st_campo_datos2), A(R.string.st_campo_a), B(R.string.st_campo_b), X(R.string.st_campo_x),
    P(R.string.st_campo_p), NIVEL(R.string.st_campo_nivel), MU0(R.string.st_campo_mu0), EXITOS(R.string.st_campo_exitos), N(R.string.st_campo_n),
    ESPERADOS(R.string.st_campo_esperados),
}

/** Los campos que usa cada operación (los demás no se muestran). */
fun OperacionEstad.campos(distribucion: TipoDistribucion): Set<CampoEstad> = when (this) {
    OperacionEstad.DESCRIPTIVA -> setOf(CampoEstad.DATOS)
    OperacionEstad.DISTRIBUCION -> setOfNotNull(CampoEstad.A, if (distribucion.numParametros == 2) CampoEstad.B else null, CampoEstad.X, CampoEstad.P)
    OperacionEstad.INTERVALO_MEDIA -> setOf(CampoEstad.DATOS, CampoEstad.NIVEL)
    OperacionEstad.INTERVALO_PROPORCION -> setOf(CampoEstad.EXITOS, CampoEstad.N, CampoEstad.NIVEL)
    OperacionEstad.T_UNA -> setOf(CampoEstad.DATOS, CampoEstad.MU0)
    OperacionEstad.T_DOS -> setOf(CampoEstad.DATOS, CampoEstad.DATOS2)
    OperacionEstad.CHI2 -> setOf(CampoEstad.DATOS, CampoEstad.ESPERADOS)
}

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
)

data class GraficoEstad(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaEstad {
    data object Nada : SalidaEstad
    data class ErrorEntrada(val campo: CampoEstad, val motivo: Motivo) : SalidaEstad
    data class Terminada(val operacion: OperacionEstad, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoEstad>, val entrada: EntradaEstad? = null) : SalidaEstad
}

data class EstadoEstad(val entrada: EntradaEstad = EntradaEstad(), val salida: SalidaEstad = SalidaEstad.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído. */
class PlanEstad(val operacion: OperacionEstad, private val calculo: () -> Resultado<ConSalidas>, val distribucion: TipoDistribucion, val a: Double, val b: Double, val x: Double?) {
    fun ejecutar(@Suppress("UNUSED_PARAMETER") ctx: ContextoCalculo): Resultado<ConSalidas> = calculo()
}

/** Lee el formulario de Estadística (los números admiten expresiones; las listas, variables y tablas importadas de CSV). */
object InterpreteEstad {
    class Fallo(val campo: CampoEstad, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEstad, val motivo: Motivo) : Exception()

    private fun calc(f: () -> Resultado<*>): () -> Resultado<*> = f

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
            val calculo: () -> Resultado<*> = when (e.operacion) {
                OperacionEstad.DESCRIPTIVA -> lista(CampoEstad.DATOS, e.datos).let { v -> calc { Descriptiva.de(v) } }
                OperacionEstad.DISTRIBUCION -> {
                    a = numero(CampoEstad.A, e.a)
                    b = if (d.numParametros == 2) numero(CampoEstad.B, e.b) else 0.0
                    CalculoDistribucion.motivoParametros(d, a, b)?.let { throw FalloCampo(if ("σ" in it || " p " in " $it") CampoEstad.B else CampoEstad.A, Motivo.Texto(it)) }
                    x = if (e.x.isBlank()) null else numero(CampoEstad.X, e.x)
                    val p = if (e.p.isBlank()) null else numero(CampoEstad.P, e.p)
                    if (x == null && p == null) throw FalloCampo(CampoEstad.X, Motivo.Texto("escribe x (para las probabilidades) o p (para el cuantil)"))
                    if (p != null && !(p > 0 && p < 1)) throw FalloCampo(CampoEstad.P, Motivo.Texto("debe estar entre 0 y 1 (sin incluirlos)"))
                    val aa = a
                    val bb = b
                    val xx = x
                    calc { CalculoDistribucion.evaluar(d, aa, bb, xx, p) }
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
            }
            return PlanEstad(e.operacion, calculo, d, a, b, x) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }
}

/** Módulo Estadística y probabilidad (fase 17C). */
class EstadisticaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEstad())
    val estado: StateFlow<EstadoEstad> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEstad) = _estado.update { it.copy(entrada = entrada) }

    /** Otra distribución, con unos parámetros típicos. */
    fun distribucion(t: TipoDistribucion) = cambiar(
        _estado.value.entrada.let { e ->
            when (t) {
                TipoDistribucion.NORMAL -> e.copy(distribucion = t, a = "0", b = "1")
                TipoDistribucion.T -> e.copy(distribucion = t, a = "10")
                TipoDistribucion.CHI2 -> e.copy(distribucion = t, a = "3")
                TipoDistribucion.BINOMIAL -> e.copy(distribucion = t, a = "10", b = "0.5")
                TipoDistribucion.POISSON -> e.copy(distribucion = t, a = "4")
            }
        },
    )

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
            },
        )
    }

    fun nombreSugerido(): String = sesion.nombreLibre("est")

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
            (v as? EvaluacionDistribucion)?.let { d -> GraficosEstad.distribucion(plan.distribucion, plan.a, plan.b, d.x, d.cuantil)?.let { GraficoEstad(R.string.st_grafica_distribucion, it, "st_grafica_distribucion") } },
        )
    }
}
