package es.rafael.calcnumerica.nativa.ui.fisica

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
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
import es.rafael.calcnumerica.core.physics.DoblePendulo
import es.rafael.calcnumerica.core.physics.Mecanica
import es.rafael.calcnumerica.core.physics.ParametrosDoblePendulo
import es.rafael.calcnumerica.core.physics.PenduloSimple
import es.rafael.calcnumerica.core.physics.Proyectil
import es.rafael.calcnumerica.core.physics.Rozamiento
import es.rafael.calcnumerica.core.plot.GraficosMecanica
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
import kotlin.math.PI

/** Las tres operaciones del módulo «Mecánica» (fase 26D). */
val OPERACIONES_MECANICA: List<MetodoId> = listOf(MetodoId.FIS_PENDULO, MetodoId.FIS_DOBLE_PENDULO, MetodoId.FIS_PROYECTIL)

/** El formulario de «Mecánica»; los ángulos en grados. */
data class EntradaMecanica(
    val operacion: MetodoId = MetodoId.FIS_PENDULO,
    val gravedad: String = "9.81",
    val longitud: String = "1",
    val amplitud: String = "90",
    val m1: String = "1",
    val m2: String = "1",
    val l1: String = "1",
    val l2: String = "1",
    val theta1: String = "120",
    val theta2: String = "-30",
    val omega1: String = "0",
    val omega2: String = "0",
    val tFinal: String = "20",
    val paso: String = "0.001",
    val delta: String = "1e-9",
    val v0: String = "20",
    val angulo: String = "45",
    val rozamiento: Rozamiento = Rozamiento.NINGUNO,
    val k: String = "0.1",
)

enum class CampoMec(@StringRes val nombre: Int) {
    GRAVEDAD(R.string.me_campo_g), LONGITUD(R.string.me_campo_longitud), AMPLITUD(R.string.me_campo_amplitud),
    M1(R.string.me_campo_m1), M2(R.string.me_campo_m2), L1(R.string.me_campo_l1), L2(R.string.me_campo_l2),
    THETA1(R.string.me_campo_theta1), THETA2(R.string.me_campo_theta2), OMEGA1(R.string.me_campo_omega1), OMEGA2(R.string.me_campo_omega2),
    T_FINAL(R.string.me_campo_t_final), PASO(R.string.me_campo_paso), DELTA(R.string.me_campo_delta),
    V0(R.string.me_campo_v0), ANGULO(R.string.me_campo_angulo), K(R.string.me_campo_k),
}

/** Los ejemplos: los de la validación del fichero y uno de cada caso. */
enum class EjemploMec(@StringRes val nombre: Int, val entrada: EntradaMecanica) {
    PENDULO_90(R.string.me_ej_pendulo_90, EntradaMecanica()),
    PENDULO_PEQUENO(R.string.me_ej_pendulo_pequeno, EntradaMecanica(amplitud = "5")),
    DOBLE_CAOTICO(R.string.me_ej_doble_caotico, EntradaMecanica(operacion = MetodoId.FIS_DOBLE_PENDULO)),
    DOBLE_REGULAR(R.string.me_ej_doble_regular, EntradaMecanica(operacion = MetodoId.FIS_DOBLE_PENDULO, theta1 = "10", theta2 = "14.142", tFinal = "20")),
    PROYECTIL_VACIO(R.string.me_ej_proyectil_vacio, EntradaMecanica(operacion = MetodoId.FIS_PROYECTIL)),
    PROYECTIL_LINEAL(R.string.me_ej_proyectil_lineal, EntradaMecanica(operacion = MetodoId.FIS_PROYECTIL, rozamiento = Rozamiento.LINEAL, k = "0.1")),
    PROYECTIL_CUADRATICO(R.string.me_ej_proyectil_cuadratico, EntradaMecanica(operacion = MetodoId.FIS_PROYECTIL, v0 = "40", rozamiento = Rozamiento.CUADRATICO, k = "0.005")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploMec.queMuestra: Int
    get() = when (this) {
    EjemploMec.PENDULO_90 -> R.string.me_qm_pendulo_90
    EjemploMec.PENDULO_PEQUENO -> R.string.me_qm_pendulo_pequeno
    EjemploMec.DOBLE_CAOTICO -> R.string.me_qm_doble_caotico
    EjemploMec.DOBLE_REGULAR -> R.string.me_qm_doble_regular
    EjemploMec.PROYECTIL_VACIO -> R.string.me_qm_proyectil_vacio
    EjemploMec.PROYECTIL_LINEAL -> R.string.me_qm_proyectil_lineal
    EjemploMec.PROYECTIL_CUADRATICO -> R.string.me_qm_proyectil_cuadratico
    }


/** Lo preparado en segundo plano: las escenas (el doble péndulo dibuja sus fotogramas en la pantalla). */
class PresentacionMec(val primera: PlotScene?, val segunda: PlotScene?)

sealed interface SalidaMec {
    data object Nada : SalidaMec
    data class ErrorEntrada(val campo: CampoMec, val motivo: Motivo) : SalidaMec
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionMec?, val entrada: EntradaMecanica? = null) : SalidaMec
}

data class EstadoMecanica(val entrada: EntradaMecanica = EntradaMecanica(), val salida: SalidaMec = SalidaMec.Nada, val enCurso: Boolean = false)

internal class PlanMec(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas, entrada: EntradaMecanica, contexto: Contexto): PresentacionMec? = when (v) {
        is PenduloSimple -> PresentacionMec(GraficosMecanica.periodoAmplitud(v, (InterpreteRaices.escalar(entrada.amplitud, contexto) ?: 0.0) * PI / 180), GraficosMecanica.angulo(v))
        is DoblePendulo -> PresentacionMec(GraficosMecanica.separacion(v), GraficosMecanica.energia(v))
        is Proyectil -> PresentacionMec(GraficosMecanica.trayectorias(v), GraficosMecanica.alcanceAngulo(v))
        else -> null
    }
}

internal object InterpreteMec {
    class Fallo(val campo: CampoMec, val motivo: Motivo)

    private class FalloCampo(val campo: CampoMec, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoMec, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun positivo(campo: CampoMec, texto: String, contexto: Contexto): Double =
        numero(campo, texto, contexto).also { if (!(it > 0)) throw FalloCampo(campo, Motivo.Texto("debe ser positivo")) }

    fun planear(e: EntradaMecanica, contexto: Contexto): Pair<PlanMec?, Fallo?> = try {
        val g = positivo(CampoMec.GRAVEDAD, e.gravedad, contexto)
        val plan = when (e.operacion) {
            MetodoId.FIS_PENDULO -> {
                val l = positivo(CampoMec.LONGITUD, e.longitud, contexto)
                val a = numero(CampoMec.AMPLITUD, e.amplitud, contexto)
                if (!(a > 0 && a < 180)) throw FalloCampo(CampoMec.AMPLITUD, Motivo.Texto("entre 0 y 180° (sin incluirlos)"))
                PlanMec(e.operacion) { ctx -> Mecanica.pendulo(l, g, a * PI / 180, ctx) }
            }
            MetodoId.FIS_DOBLE_PENDULO -> {
                val p = ParametrosDoblePendulo(
                    positivo(CampoMec.M1, e.m1, contexto), positivo(CampoMec.M2, e.m2, contexto),
                    positivo(CampoMec.L1, e.l1, contexto), positivo(CampoMec.L2, e.l2, contexto), g,
                )
                val th1 = numero(CampoMec.THETA1, e.theta1, contexto) * PI / 180
                val th2 = numero(CampoMec.THETA2, e.theta2, contexto) * PI / 180
                val w1 = numero(CampoMec.OMEGA1, e.omega1, contexto)
                val w2 = numero(CampoMec.OMEGA2, e.omega2, contexto)
                val tf = positivo(CampoMec.T_FINAL, e.tFinal, contexto)
                val h = positivo(CampoMec.PASO, e.paso, contexto)
                if (h > tf) throw FalloCampo(CampoMec.PASO, Motivo.Texto("menor que el tiempo final"))
                if (tf / h > Mecanica.MAX_PASOS) throw FalloCampo(CampoMec.PASO, Motivo.Texto("más de ${Mecanica.MAX_PASOS} pasos: aumente h o reduzca el tiempo"))
                val d = numero(CampoMec.DELTA, e.delta, contexto)
                if (!(d > 0 && d <= 0.1)) throw FalloCampo(CampoMec.DELTA, Motivo.Texto("entre 0 y 0,1"))
                PlanMec(e.operacion) { ctx -> Mecanica.doblePendulo(p, th1, th2, w1, w2, tf, h, d, ctx) }
            }
            else -> {
                val v0 = positivo(CampoMec.V0, e.v0, contexto)
                val a = numero(CampoMec.ANGULO, e.angulo, contexto)
                if (!(a > 0 && a < 90)) throw FalloCampo(CampoMec.ANGULO, Motivo.Texto("entre 0 y 90° (sin incluirlos)"))
                val k = if (e.rozamiento == Rozamiento.NINGUNO) 0.0 else numero(CampoMec.K, e.k, contexto).also { if (it < 0) throw FalloCampo(CampoMec.K, Motivo.Texto("debe ser ≥ 0")) }
                PlanMec(e.operacion) { ctx -> Mecanica.proyectil(v0, a * PI / 180, g, e.rozamiento, k, ctx) }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Mecánica» (fase 26D). */
class MecanicaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoMecanica())
    val estado: StateFlow<EstadoMecanica> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaMecanica) = _estado.update { it.copy(entrada = entrada) }

    /** Rellena el formulario con [ej] y, si así está en Ajustes (fase 29A), calcula. */
    fun ejemplo(ej: EjemploMec) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(base: String = "mec"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val contexto = sesion.interprete.contexto
        val (plan, fallo) = InterpreteMec.planear(entrada, contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaMec.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaMec.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionMec?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor, entrada, contexto))
                r
            },
            sesion.limites, largo = entrada.operacion == MetodoId.FIS_DOBLE_PENDULO,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaMec.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
