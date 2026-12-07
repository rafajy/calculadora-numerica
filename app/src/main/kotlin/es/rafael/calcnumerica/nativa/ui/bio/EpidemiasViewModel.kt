package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.Math
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.EpidemiaEstocastica
import es.rafael.calcnumerica.core.bio.Epidemias
import es.rafael.calcnumerica.core.bio.Intervencion
import es.rafael.calcnumerica.core.bio.MedidaEpidemia
import es.rafael.calcnumerica.core.bio.ModeloEpidemia
import es.rafael.calcnumerica.core.bio.ProblemaEpidemia
import es.rafael.calcnumerica.core.bio.SimulacionEpidemia
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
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

/** Las cuatro operaciones del módulo: determinista, barrido y las dos estocásticas (el motor de la 24D). */
val OPERACIONES_EPIDEMIAS: List<MetodoId> = listOf(MetodoId.BIO_EPIDEMIA, MetodoId.BIO_EPIDEMIA_BARRIDO, MetodoId.REAC_GILLESPIE, MetodoId.REAC_TAU_LEAPING)

/** Los modelos del formulario. */
enum class TipoModeloEpi(@StringRes val nombre: Int, val modelo: ModeloEpidemia?, val parametros: String, val iniciales: String, val t1: String) {
    SIR(R.string.ep_sir, ModeloEpidemia.SIR, "beta = 0.3, gamma = 0.1", "999, 1, 0", "160"),
    SIS(R.string.ep_sis, ModeloEpidemia.SIS, "beta = 0.3, gamma = 0.1", "990, 10", "160"),
    SIRS(R.string.ep_sirs, ModeloEpidemia.SIRS, "beta = 0.3, gamma = 0.1, omega = 0.02", "999, 1, 0", "600"),
    SEIR(R.string.ep_seir, ModeloEpidemia.SEIR, "beta = 0.5, gamma = 0.1, sigma = 0.2", "999, 0, 1, 0", "200"),
    SIRD(R.string.ep_sird, ModeloEpidemia.SIRD, "beta = 0.3, gamma = 0.09, alfa = 0.01", "999, 1, 0, 0", "160"),
    ESCRITO(R.string.ep_escrito, null, "b = 0.3, g = 0.1", "999, 1, 0", "160"),
}

/** El formulario de «Epidemias» (fase 24F). */
data class EntradaEpidemia(
    val operacion: MetodoId = MetodoId.BIO_EPIDEMIA,
    val tipo: TipoModeloEpi = TipoModeloEpi.SIR,
    val vital: Boolean = false,
    val parametros: String = TipoModeloEpi.SIR.parametros,
    val n: String = "1000",
    val iniciales: String = TipoModeloEpi.SIR.iniciales,
    /** Una por línea: «desde, hasta, factor de β». */
    val intervenciones: String = "",
    val reacciones: String = "S + I -> 2 I : b*S*I/1000\nI -> R : g*I",
    val t1: String = "160",
    val realizaciones: String = "100",
    val semilla: String = "1",
    val parametroBarrido: String = "beta",
    val desde: String = "0.15",
    val hasta: String = "0.45",
    val puntos: String = "7",
    val medida: MedidaEpidemia = MedidaEpidemia.PICO,
)

enum class CampoEpi(@StringRes val nombre: Int) {
    PARAMETROS(R.string.ep_campo_parametros), N(R.string.ep_campo_n), INICIALES(R.string.ep_campo_iniciales), INTERVENCIONES(R.string.ep_campo_intervenciones),
    REACCIONES(R.string.ep_campo_reacciones), T1(R.string.ep_campo_t1), REALIZACIONES(R.string.ep_campo_realizaciones), SEMILLA(R.string.ep_campo_semilla),
    PARAMETRO_BARRIDO(R.string.ep_campo_parametro_barrido), DESDE(R.string.ep_campo_desde), HASTA(R.string.ep_campo_hasta), PUNTOS(R.string.ep_campo_puntos),
}

/** Los ejemplos. */
enum class EjemploEpi(@StringRes val nombre: Int, val entrada: EntradaEpidemia) {
    SIR(R.string.ep_ej_sir, EntradaEpidemia()),
    SUBCRITICO(R.string.ep_ej_subcritico, EntradaEpidemia(parametros = "beta = 0.08, gamma = 0.1", iniciales = "995, 5, 0", t1 = "100")),
    CONFINAMIENTO(R.string.ep_ej_confinamiento, EntradaEpidemia(intervenciones = "30, 60, 0.3", t1 = "250")),
    SEIR_ENDEMICO(R.string.ep_ej_seir_endemico, EntradaEpidemia(tipo = TipoModeloEpi.SEIR, vital = true, parametros = "beta = 0.5, gamma = 0.1, sigma = 0.2, mu = 0.05", iniciales = "990, 0, 10, 0", t1 = "800")),
    SIRD(R.string.ep_ej_sird, EntradaEpidemia(tipo = TipoModeloEpi.SIRD, parametros = TipoModeloEpi.SIRD.parametros, iniciales = TipoModeloEpi.SIRD.iniciales)),
    BROTE_MENOR(R.string.ep_ej_brote_menor, EntradaEpidemia(operacion = MetodoId.REAC_GILLESPIE, parametros = "beta = 0.2, gamma = 0.1", t1 = "300", realizaciones = "200")),
    BARRIDO(R.string.ep_ej_barrido, EntradaEpidemia(operacion = MetodoId.BIO_EPIDEMIA_BARRIDO, t1 = "300")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploEpi.queMuestra: Int
    get() = when (this) {
    EjemploEpi.SIR -> R.string.ep_qm_sir
    EjemploEpi.SUBCRITICO -> R.string.ep_qm_subcritico
    EjemploEpi.CONFINAMIENTO -> R.string.ep_qm_confinamiento
    EjemploEpi.SEIR_ENDEMICO -> R.string.ep_qm_seir_endemico
    EjemploEpi.SIRD -> R.string.ep_qm_sird
    EjemploEpi.BROTE_MENOR -> R.string.ep_qm_brote_menor
    EjemploEpi.BARRIDO -> R.string.ep_qm_barrido
    }


/** Lo preparado en segundo plano. */
class PresentacionEpi(val principal: PlotScene?, val incidencia: PlotScene?, val rt: PlotScene?, val susceptibles: PlotScene? = null)

sealed interface SalidaEpi {
    data object Nada : SalidaEpi
    data class ErrorEntrada(val campo: CampoEpi, val motivo: Motivo) : SalidaEpi
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionEpi?, val entrada: EntradaEpidemia? = null) : SalidaEpi
}

data class EstadoEpidemias(val entrada: EntradaEpidemia = EntradaEpidemia(), val salida: SalidaEpi = SalidaEpi.Nada, val enCurso: Boolean = false)

internal class PlanEpi(
    val metodo: MetodoId, val problema: ProblemaEpidemia, val t1: Double, val contexto: Contexto,
    val realizaciones: Int = 1, val semilla: Long = 1, val barrido: String = "", val desde: Double = 0.0, val hasta: Double = 1.0, val puntos: Int = 2, val medida: MedidaEpidemia = MedidaEpidemia.PICO,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.BIO_EPIDEMIA_BARRIDO -> Epidemias.barrer(problema, barrido, desde, hasta, puntos, medida, t1, contexto, ctx)
        MetodoId.REAC_GILLESPIE, MetodoId.REAC_TAU_LEAPING -> Epidemias.estocastico(problema, t1, realizaciones, semilla, metodo == MetodoId.REAC_TAU_LEAPING, contexto, ctx)
        else -> Epidemias.simular(problema, t1, contexto, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionEpi? = when (v) {
        is SimulacionEpidemia -> PresentacionEpi(GraficosBio.compartimentos(v), GraficosBio.incidencia(v), GraficosBio.rt(v))
        is EpidemiaEstocastica -> {
            val esp = v.ensayo.especies
            val i = esp.indexOf("I").takeIf { it >= 0 } ?: (esp.size - 1).coerceAtMost(1)
            PresentacionEpi(GraficosBio.estocastico(v.ensayo, i), null, null, esp.indexOf("S").takeIf { it >= 0 }?.let { GraficosBio.estocastico(v.ensayo, it) })
        }
        is Sensibilidad -> PresentacionEpi(GraficosLaboratorio.sensibilidad(v), null, null)
        else -> null
    }
}

internal object InterpreteEpi {
    class Fallo(val campo: CampoEpi, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEpi, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoEpi, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoEpi, texto: String): Long = texto.trim().toLongOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)

    private fun parametros(texto: String, contexto: Contexto): Map<String, Double> {
        val m = LinkedHashMap<String, Double>()
        for (parte in texto.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
            val i = parte.indexOf('=')
            if (i <= 0) throw FalloCampo(CampoEpi.PARAMETROS, Motivo.Texto("«$parte»: se espera «nombre = valor»"))
            val nombre = parte.substring(0, i).trim()
            m[nombre] = InterpreteRaices.escalar(parte.substring(i + 1).trim(), contexto) ?: throw FalloCampo(CampoEpi.PARAMETROS, Motivo.Texto("el valor de «$nombre» no es un número"))
        }
        return m
    }

    fun planear(e: EntradaEpidemia, contexto: Contexto): Pair<PlanEpi?, Fallo?> = try {
        val modelo = e.tipo.modelo
        val p = parametros(e.parametros, contexto)
        if (modelo != null) {
            val necesarios = modelo.parametros + (if (e.vital) listOf("mu") else emptyList())
            necesarios.firstOrNull { it !in p }?.let { throw FalloCampo(CampoEpi.PARAMETROS, Motivo.Texto("falta el valor de «$it» (${necesarios.joinToString(", ")})")) }
            p.entries.firstOrNull { it.value < 0 }?.let { throw FalloCampo(CampoEpi.PARAMETROS, Motivo.Texto("«${it.key}» debe ser ≥ 0")) }
        } else if (e.reacciones.isBlank()) throw FalloCampo(CampoEpi.REACCIONES, Motivo.Falta)
        val n = numero(CampoEpi.N, e.n, contexto).also { if (!(it > 0)) throw FalloCampo(CampoEpi.N, Motivo.Texto("debe ser positiva")) }
        val ini = e.iniciales.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: throw FalloCampo(CampoEpi.INICIALES, Motivo.Texto("«$it» no es un número")) }.toDoubleArray()
        if (ini.isEmpty()) throw FalloCampo(CampoEpi.INICIALES, Motivo.Falta)
        if (ini.any { it < 0 }) throw FalloCampo(CampoEpi.INICIALES, Motivo.Texto("deben ser ≥ 0"))
        if (modelo != null) {
            if (ini.size != modelo.compartimentos.size) throw FalloCampo(CampoEpi.INICIALES, Motivo.Texto("hacen falta ${modelo.compartimentos.size} (${modelo.compartimentos.joinToString(", ")})"))
            if (kotlin.math.abs(ini.sum() - n) > 1e-9 * n) throw FalloCampo(CampoEpi.INICIALES, Motivo.Texto("deben sumar N"))
        }
        val iv = e.intervenciones.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.mapIndexed { k, l ->
            val v = l.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            if (v.size != 3) throw FalloCampo(CampoEpi.INTERVENCIONES, Motivo.Texto("línea ${k + 1}: «desde, hasta, factor»"))
            val d = v.map { InterpreteRaices.escalar(it, contexto) ?: throw FalloCampo(CampoEpi.INTERVENCIONES, Motivo.Texto("línea ${k + 1}: «$it» no es un número")) }
            if (!(d[0] < d[1])) throw FalloCampo(CampoEpi.INTERVENCIONES, Motivo.Texto("línea ${k + 1}: el inicio debe ser anterior al final"))
            if (d[2] < 0) throw FalloCampo(CampoEpi.INTERVENCIONES, Motivo.Texto("línea ${k + 1}: el factor debe ser ≥ 0"))
            Intervencion(d[0], d[1], d[2])
        }
        if (modelo == null && iv.isNotEmpty()) throw FalloCampo(CampoEpi.INTERVENCIONES, Motivo.Texto("en un modelo escrito, póngalas en las velocidades (con if(t < …))"))
        val t1 = numero(CampoEpi.T1, e.t1, contexto).also { if (!(it > 0)) throw FalloCampo(CampoEpi.T1, Motivo.Texto("debe ser positivo")) }
        val problema = ProblemaEpidemia(modelo, e.vital && modelo != null, p, n, ini, iv, if (modelo == null) e.reacciones else null)
        when (e.operacion) {
            MetodoId.REAC_GILLESPIE, MetodoId.REAC_TAU_LEAPING -> {
                val r = entero(CampoEpi.REALIZACIONES, e.realizaciones).also { if (it !in 1..2000) throw FalloCampo(CampoEpi.REALIZACIONES, Motivo.Texto("entre 1 y 2000")) }
                val s = entero(CampoEpi.SEMILLA, e.semilla)
                if (n != Math.rint(n) || n > Epidemias.MAX_N_ESTOCASTICO) throw FalloCampo(CampoEpi.N, Motivo.Texto("en la versión estocástica, un número entero de individuos (hasta 10⁷)"))
                if (ini.any { it != Math.rint(it) }) throw FalloCampo(CampoEpi.INICIALES, Motivo.Texto("en la versión estocástica, números enteros"))
                PlanEpi(e.operacion, problema, t1, contexto, realizaciones = r.toInt(), semilla = s) to null
            }
            MetodoId.BIO_EPIDEMIA_BARRIDO -> {
                val nombre = e.parametroBarrido.trim()
                if (nombre !in p) throw FalloCampo(CampoEpi.PARAMETRO_BARRIDO, Motivo.Texto("debe ser uno de ${p.keys.joinToString(", ")}"))
                val a = numero(CampoEpi.DESDE, e.desde, contexto)
                val b = numero(CampoEpi.HASTA, e.hasta, contexto)
                if (a == b) throw FalloCampo(CampoEpi.HASTA, Motivo.Texto("debe ser distinto de «desde»"))
                val k = entero(CampoEpi.PUNTOS, e.puntos).also { if (it !in 2..41) throw FalloCampo(CampoEpi.PUNTOS, Motivo.Texto("entre 2 y 41")) }
                PlanEpi(e.operacion, problema, t1, contexto, barrido = nombre, desde = a, hasta = b, puntos = k.toInt(), medida = e.medida) to null
            }
            else -> PlanEpi(e.operacion, problema, t1, contexto) to null
        }
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Epidemias» (fase 24F). */
class EpidemiasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEpidemias())
    val estado: StateFlow<EstadoEpidemias> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEpidemia) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploEpi) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    /** Cambia de modelo con sus parámetros, cantidades y tiempo de ejemplo (y μ si hay nacimientos). */
    fun modelo(t: TipoModeloEpi) {
        val e = _estado.value.entrada
        cambiar(e.copy(tipo = t, parametros = t.parametros + if (e.vital && t.modelo != null) ", mu = 0.02" else "", iniciales = t.iniciales, t1 = t.t1))
    }

    /** Activa o quita los nacimientos y muertes, con μ en los parámetros. */
    fun vital(si: Boolean) {
        val e = _estado.value.entrada
        val sinMu = e.parametros.split(',').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("mu") }.joinToString(", ")
        cambiar(e.copy(vital = si, parametros = if (si) "$sinMu, mu = 0.02" else sinMu))
    }

    fun nombreSugerido(): String = sesion.nombreLibre("epi")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEpi.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEpi.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEpi.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionEpi?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = plan.metodo != MetodoId.BIO_EPIDEMIA,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaEpi.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
