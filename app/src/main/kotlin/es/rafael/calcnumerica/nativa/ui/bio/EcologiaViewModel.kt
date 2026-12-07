package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.Ecologia
import es.rafael.calcnumerica.core.bio.MedidaEcologica
import es.rafael.calcnumerica.core.bio.ModeloEcologico
import es.rafael.calcnumerica.core.bio.ProblemaEcologico
import es.rafael.calcnumerica.core.bio.SimulacionEcologica
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosBio
import es.rafael.calcnumerica.core.plot.GraficosLaboratorio
import es.rafael.calcnumerica.core.plot.PlotScene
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

/** Las dos operaciones del módulo. */
val OPERACIONES_ECOLOGIA: List<MetodoId> = listOf(MetodoId.BIO_ECOLOGIA, MetodoId.BIO_ECOLOGIA_BARRIDO)

/** Los modelos del formulario: los predefinidos y uno escrito a mano. */
enum class TipoModeloEco(@StringRes val nombre: Int, val modelo: ModeloEcologico?, val parametros: String, val x0: String, val t1: String) {
    LOTKA_VOLTERRA(R.string.ec_lotka_volterra, ModeloEcologico.LOTKA_VOLTERRA, "alfa = 1, beta = 0.5, gamma = 0.75, delta = 0.25", "4, 1", "40"),
    PRESA_LOGISTICA(R.string.ec_presa_logistica, ModeloEcologico.PRESA_LOGISTICA, "alfa = 1, beta = 0.5, gamma = 0.75, delta = 0.25, K = 20", "4, 1", "100"),
    HOLLING(R.string.ec_holling, ModeloEcologico.HOLLING, "r = 1, K = 10, a = 1, h = 1, e = 0.5, m = 0.2", "2, 1", "200"),
    COMPETENCIA(R.string.ec_competencia, ModeloEcologico.COMPETENCIA, "r1 = 1, r2 = 0.8, K1 = 100, K2 = 80, a12 = 0.5, a21 = 0.4", "10, 10", "60"),
    MUTUALISMO(R.string.ec_mutualismo, ModeloEcologico.MUTUALISMO, "r1 = 1, r2 = 1, K1 = 50, K2 = 40, b12 = 0.5, b21 = 0.25", "5, 5", "60"),
    ESCRITO(R.string.ec_escrito, null, "", "4, 1", "40"),
}

/** El formulario de «Ecología» (fase 24E). */
data class EntradaEcologia(
    val operacion: MetodoId = MetodoId.BIO_ECOLOGIA,
    val tipo: TipoModeloEco = TipoModeloEco.LOTKA_VOLTERRA,
    val parametros: String = TipoModeloEco.LOTKA_VOLTERRA.parametros,
    val ecuaciones: String = "x' = x - 0.5*x*y\ny' = 0.25*x*y - 0.75*y",
    val x0: String = "4, 1",
    val t1: String = "40",
    val parametroBarrido: String = "gamma",
    val desde: String = "0.5",
    val hasta: String = "1",
    val puntos: String = "11",
    val medida: MedidaEcologica = MedidaEcologica.PERIODO,
)

enum class CampoEco(@StringRes val nombre: Int) {
    PARAMETROS(R.string.ec_campo_parametros), ECUACIONES(R.string.ec_campo_ecuaciones), X0(R.string.ec_campo_x0), T1(R.string.ec_campo_t1),
    PARAMETRO_BARRIDO(R.string.ec_campo_parametro_barrido), DESDE(R.string.ec_campo_desde), HASTA(R.string.ec_campo_hasta), PUNTOS(R.string.ec_campo_puntos),
}

/** Los ejemplos de la validación y los fenómenos clásicos. */
enum class EjemploEco(@StringRes val nombre: Int, val entrada: EntradaEcologia) {
    LOTKA_VOLTERRA(R.string.ec_ej_lotka_volterra, EntradaEcologia()),
    PRESA_LOGISTICA(R.string.ec_ej_presa_logistica, EntradaEcologia(tipo = TipoModeloEco.PRESA_LOGISTICA, parametros = TipoModeloEco.PRESA_LOGISTICA.parametros, x0 = "4, 1", t1 = "100")),
    ENRIQUECIMIENTO(R.string.ec_ej_enriquecimiento, EntradaEcologia(tipo = TipoModeloEco.HOLLING, parametros = TipoModeloEco.HOLLING.parametros, x0 = "2, 1", t1 = "200")),
    COEXISTENCIA(R.string.ec_ej_coexistencia, EntradaEcologia(tipo = TipoModeloEco.COMPETENCIA, parametros = TipoModeloEco.COMPETENCIA.parametros, x0 = "10, 10", t1 = "60")),
    EXCLUSION(R.string.ec_ej_exclusion, EntradaEcologia(tipo = TipoModeloEco.COMPETENCIA, parametros = "r1 = 1, r2 = 1, K1 = 100, K2 = 100, a12 = 1.5, a21 = 0.5", x0 = "50, 50", t1 = "60")),
    MUTUALISMO(R.string.ec_ej_mutualismo, EntradaEcologia(tipo = TipoModeloEco.MUTUALISMO, parametros = TipoModeloEco.MUTUALISMO.parametros, x0 = "5, 5", t1 = "60")),
    BARRIDO(R.string.ec_ej_barrido, EntradaEcologia(operacion = MetodoId.BIO_ECOLOGIA_BARRIDO, x0 = "", t1 = "60")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploEco.queMuestra: Int
    get() = when (this) {
    EjemploEco.LOTKA_VOLTERRA -> R.string.ec_qm_lotka_volterra
    EjemploEco.PRESA_LOGISTICA -> R.string.ec_qm_presa_logistica
    EjemploEco.ENRIQUECIMIENTO -> R.string.ec_qm_enriquecimiento
    EjemploEco.COEXISTENCIA -> R.string.ec_qm_coexistencia
    EjemploEco.EXCLUSION -> R.string.ec_qm_exclusion
    EjemploEco.MUTUALISMO -> R.string.ec_qm_mutualismo
    EjemploEco.BARRIDO -> R.string.ec_qm_barrido
    }


/** Lo preparado en segundo plano. */
class PresentacionEco(val series: PlotScene?, val fases: PlotScene?, val invariante: PlotScene?, val barrido: PlotScene?)

sealed interface SalidaEco {
    data object Nada : SalidaEco
    data class ErrorEntrada(val campo: CampoEco, val motivo: Motivo) : SalidaEco
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionEco?, val entrada: EntradaEcologia? = null) : SalidaEco
}

data class EstadoEcologia(val entrada: EntradaEcologia = EntradaEcologia(), val salida: SalidaEco = SalidaEco.Nada, val enCurso: Boolean = false)

internal class PlanEco(
    val metodo: MetodoId, val problema: ProblemaEcologico?, val x0: DoubleArray?, val t1: Double,
    val modelo: ModeloEcologico? = null, val parametros: Map<String, Double> = emptyMap(), val barrido: String = "", val desde: Double = 0.0, val hasta: Double = 1.0,
    val puntos: Int = 2, val medida: MedidaEcologica = MedidaEcologica.PERIODO, val contexto: Contexto = Contexto(),
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.BIO_ECOLOGIA_BARRIDO -> Ecologia.barrer(modelo!!, parametros, barrido, desde, hasta, puntos, medida, x0, t1, contexto, ctx)
        else -> Ecologia.simular(problema!!, x0!!, t1, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionEco? = when (v) {
        is SimulacionEcologica -> PresentacionEco(GraficosBio.series(v), GraficosBio.fases(v), GraficosBio.invariante(v), null)
        is Sensibilidad -> PresentacionEco(null, null, null, GraficosLaboratorio.sensibilidad(v))
        else -> null
    }
}

internal object InterpreteEco {
    class Fallo(val campo: CampoEco, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEco, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoEco, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    /** «alfa = 1, beta = 0.5» (o con «;» o saltos de línea). */
    fun parametros(texto: String, contexto: Contexto): Map<String, Double> {
        val m = LinkedHashMap<String, Double>()
        for (parte in texto.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            val i = parte.indexOf('=')
            if (i <= 0) throw FalloCampo(CampoEco.PARAMETROS, Motivo.Texto("«$parte»: se espera «nombre = valor»"))
            val nombre = parte.substring(0, i).trim()
            val valor = InterpreteRaices.escalar(parte.substring(i + 1).trim(), contexto) ?: throw FalloCampo(CampoEco.PARAMETROS, Motivo.Texto("el valor de «$nombre» no es un número"))
            m[nombre] = valor
        }
        return m
    }

    fun planear(e: EntradaEcologia, contexto: Contexto): Pair<PlanEco?, Fallo?> = try {
        val x0 = e.x0.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: throw FalloCampo(CampoEco.X0, Motivo.Texto("«$it» no es un número")) }.toDoubleArray()
        val barridoLvSinX0 = e.operacion == MetodoId.BIO_ECOLOGIA_BARRIDO && e.tipo == TipoModeloEco.LOTKA_VOLTERRA && x0.isEmpty()
        if (x0.isEmpty() && !barridoLvSinX0) throw FalloCampo(CampoEco.X0, Motivo.Falta)
        if (x0.any { it < 0 }) throw FalloCampo(CampoEco.X0, Motivo.Texto("las poblaciones deben ser ≥ 0"))
        val t1 = numero(CampoEco.T1, e.t1, contexto).also { if (!(it > 0)) throw FalloCampo(CampoEco.T1, Motivo.Texto("debe ser positivo")) }
        val modelo = e.tipo.modelo
        val p = if (modelo != null) parametros(e.parametros, contexto).also { m ->
            modelo.parametros.firstOrNull { it !in m }?.let { throw FalloCampo(CampoEco.PARAMETROS, Motivo.Texto("falta el valor de «$it» (${modelo.parametros.joinToString(", ")})")) }
        } else emptyMap()
        if (e.operacion == MetodoId.BIO_ECOLOGIA_BARRIDO) {
            if (modelo == null) throw FalloCampo(CampoEco.PARAMETRO_BARRIDO, Motivo.Texto("el barrido es para los modelos predefinidos"))
            val nombre = e.parametroBarrido.trim()
            if (nombre !in modelo.parametros) throw FalloCampo(CampoEco.PARAMETRO_BARRIDO, Motivo.Texto("debe ser uno de ${modelo.parametros.joinToString(", ")}"))
            val a = numero(CampoEco.DESDE, e.desde, contexto)
            val b = numero(CampoEco.HASTA, e.hasta, contexto)
            if (a == b) throw FalloCampo(CampoEco.HASTA, Motivo.Texto("debe ser distinto de «desde»"))
            val n = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoEco.PUNTOS, if (e.puntos.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
            if (n !in 2..41) throw FalloCampo(CampoEco.PUNTOS, Motivo.Texto("entre 2 y 41"))
            if (!barridoLvSinX0 && x0.size != 2) throw FalloCampo(CampoEco.X0, Motivo.Texto("hacen falta las dos poblaciones"))
            PlanEco(e.operacion, null, x0.takeIf { !barridoLvSinX0 }, t1, modelo, p, nombre, a, b, n, e.medida, contexto) to null
        } else {
            val pr = if (modelo != null) Ecologia.preparar(modelo, p, contexto) else {
                if (e.ecuaciones.isBlank()) throw FalloCampo(CampoEco.ECUACIONES, Motivo.Falta)
                Ecologia.escrito(e.ecuaciones, contexto)
            }
            val problema = when (pr) {
                is Analizado.Ok -> pr.valor
                is Analizado.Error -> throw FalloCampo(if (modelo != null) CampoEco.PARAMETROS else CampoEco.ECUACIONES, Motivo.Texto(pr.error.mensaje))
            }
            if (x0.size != problema.sistema.dimension) throw FalloCampo(CampoEco.X0, Motivo.Texto("hacen falta ${problema.sistema.dimension} valores (${problema.sistema.nombres.joinToString(", ")})"))
            PlanEco(e.operacion, problema, x0, t1) to null
        }
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Ecología» (fase 24E). */
class EcologiaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEcologia())
    val estado: StateFlow<EstadoEcologia> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEcologia) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploEco) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    /** Cambia de modelo con sus parámetros, poblaciones y tiempo de ejemplo. */
    fun modelo(t: TipoModeloEco) {
        val e = _estado.value.entrada
        cambiar(e.copy(tipo = t, parametros = t.parametros, x0 = t.x0, t1 = t.t1, parametroBarrido = t.modelo?.parametros?.firstOrNull { it == e.parametroBarrido } ?: t.modelo?.parametros?.firstOrNull().orEmpty()))
    }

    fun nombreSugerido(): String = sesion.nombreLibre("eco")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEco.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEco.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEco.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionEco?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = plan.metodo == MetodoId.BIO_ECOLOGIA_BARRIDO,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaEco.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
