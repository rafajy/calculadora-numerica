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
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.physics.ModosNormales
import es.rafael.calcnumerica.core.physics.Osciladores
import es.rafael.calcnumerica.core.physics.RespuestaFrecuencia
import es.rafael.calcnumerica.core.physics.RespuestaOsciladores
import es.rafael.calcnumerica.core.physics.SistemaOsciladores
import es.rafael.calcnumerica.core.plot.GraficosFisica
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

/** Las tres operaciones del módulo, en el orden del menú. */
val OPERACIONES_OSCILADORES: List<MetodoId> = listOf(MetodoId.FIS_MODOS_NORMALES, MetodoId.FIS_RESPUESTA_OSCILADORES, MetodoId.FIS_RESPUESTA_FRECUENCIA)

/** Cómo se da el sistema: una cadena de masas y resortes, o las matrices M, K y C. */
enum class TipoSistemaOsc { CADENA, MATRICES }

/** El formulario de «Osciladores acoplados» (fase 23E). */
data class EntradaOsciladores(
    val operacion: MetodoId = MetodoId.FIS_MODOS_NORMALES,
    val tipo: TipoSistemaOsc = TipoSistemaOsc.CADENA,
    val masas: String = "1, 1",
    val resortes: String = "1, 1, 1",
    val amortiguadores: String = "",
    val izquierdaFija: Boolean = true,
    val derechaFija: Boolean = true,
    val matrizM: String = "1, 0; 0, 1",
    val matrizK: String = "2, -1; -1, 2",
    val matrizC: String = "",
    val q0: String = "1, 0",
    val v0: String = "0, 0",
    /** Una fuerza F(t) por grado de libertad, separadas por «;» (vacío: sin fuerza). */
    val fuerzas: String = "",
    val t1: String = "50",
    val paso: String = "0.01",
    val f0: String = "1, 0",
    val wDesde: String = "0.1",
    val wHasta: String = "3",
    val puntos: String = "600",
)

enum class CampoOsc(@StringRes val nombre: Int) {
    MASAS(R.string.os_campo_masas), RESORTES(R.string.os_campo_resortes), AMORTIGUADORES(R.string.os_campo_amortiguadores),
    M(R.string.os_campo_m), K(R.string.os_campo_k), C(R.string.os_campo_c), Q0(R.string.os_campo_q0), V0(R.string.os_campo_v0), FUERZAS(R.string.os_campo_fuerzas),
    T1(R.string.os_campo_t1), PASO(R.string.os_campo_paso), F0(R.string.os_campo_f0), W_DESDE(R.string.os_campo_w_desde), W_HASTA(R.string.os_campo_w_hasta), PUNTOS(R.string.os_campo_puntos),
}

/** Los ejemplos: el del fichero (dos masas), una cadena, pulsaciones, resonancia y un forzado amortiguado. */
enum class EjemploOsc(@StringRes val nombre: Int, val entrada: EntradaOsciladores) {
    DOS_MASAS(R.string.os_ej_dos_masas, EntradaOsciladores()),
    CADENA(R.string.os_ej_cadena, EntradaOsciladores(masas = "1, 1, 1, 1, 1, 1, 1, 1", resortes = "1, 1, 1, 1, 1, 1, 1, 1, 1")),
    PULSACIONES(R.string.os_ej_pulsaciones, EntradaOsciladores(operacion = MetodoId.FIS_RESPUESTA_OSCILADORES, resortes = "1, 0.05, 1", q0 = "1, 0", v0 = "0, 0", t1 = "150", paso = "0.02")),
    RESONANCIA(R.string.os_ej_resonancia, EntradaOsciladores(operacion = MetodoId.FIS_RESPUESTA_FRECUENCIA, amortiguadores = "0.02, 0.02, 0.02", f0 = "1, 0", wDesde = "0.2", wHasta = "2.5", puntos = "1000")),
    FORZADO(R.string.os_ej_forzado, EntradaOsciladores(operacion = MetodoId.FIS_RESPUESTA_OSCILADORES, masas = "2", resortes = "8", amortiguadores = "0.4", derechaFija = false, q0 = "0", v0 = "0", fuerzas = "3*cos(1.7*t)", t1 = "30")),
    TRES_MASAS(R.string.os_ej_tres_masas, EntradaOsciladores(masas = "1, 2, 1", resortes = "1, 1, 1, 1")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploOsc.queMuestra: Int
    get() = when (this) {
    EjemploOsc.DOS_MASAS -> R.string.os_qm_dos_masas
    EjemploOsc.CADENA -> R.string.os_qm_cadena
    EjemploOsc.PULSACIONES -> R.string.os_qm_pulsaciones
    EjemploOsc.RESONANCIA -> R.string.os_qm_resonancia
    EjemploOsc.FORZADO -> R.string.os_qm_forzado
    EjemploOsc.TRES_MASAS -> R.string.os_qm_tres_masas
    }


/** Lo preparado en segundo plano: las escenas y lo necesario para la tabla. */
class PresentacionOsc(val escena: PlotScene?, val escenaEnergia: PlotScene? = null)

sealed interface SalidaOsc {
    data object Nada : SalidaOsc
    data class ErrorEntrada(val campo: CampoOsc, val motivo: Motivo) : SalidaOsc
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionOsc?, val entrada: EntradaOsciladores? = null) : SalidaOsc
}

data class EstadoOsciladores(val entrada: EntradaOsciladores = EntradaOsciladores(), val salida: SalidaOsc = SalidaOsc.Nada, val enCurso: Boolean = false)

internal class PlanOsc(
    val metodo: MetodoId, val sistema: SistemaOsciladores, val izquierdaFija: Boolean, val derechaFija: Boolean,
    val q0: DoubleArray = DoubleArray(0), val v0: DoubleArray = DoubleArray(0), val fuerza: ((Double, DoubleArray) -> Unit)? = null, val t1: Double = 1.0, val paso: Double = 0.01,
    val f0: DoubleArray = DoubleArray(0), val wDesde: Double = 0.0, val wHasta: Double = 1.0, val puntos: Int = 2,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.FIS_RESPUESTA_OSCILADORES -> Osciladores.respuesta(sistema.m, sistema.k, sistema.c, fuerza, q0, v0, t1, paso, ctx)
        MetodoId.FIS_RESPUESTA_FRECUENCIA -> Osciladores.frecuencia(sistema.m, sistema.k, sistema.c, f0, wDesde, wHasta, puntos, ctx)
        else -> Osciladores.modos(sistema.m, sistema.k, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionOsc? = when (v) {
        is ModosNormales -> PresentacionOsc(GraficosFisica.formasModales(v, izquierdaFija, derechaFija))
        is RespuestaOsciladores -> PresentacionOsc(GraficosFisica.desplazamientos(v), GraficosFisica.energia(v))
        is RespuestaFrecuencia -> PresentacionOsc(GraficosFisica.resonancia(v))
        else -> null
    }
}

internal object InterpreteOsc {
    class Fallo(val campo: CampoOsc, val motivo: Motivo)

    private class FalloCampo(val campo: CampoOsc, val motivo: Motivo) : ExcepcionLigera(null)

    private fun lista(texto: String, campo: CampoOsc, contexto: Contexto, vacioVale: Boolean = false): DoubleArray {
        val partes = texto.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (partes.isEmpty() && !vacioVale) throw FalloCampo(campo, Motivo.Falta)
        return DoubleArray(partes.size) { InterpreteRaices.escalar(partes[it], contexto) ?: throw FalloCampo(campo, Motivo.Texto("«${partes[it]}» no es un número")) }
    }

    /** Una matriz «1, 0; 0, 1» (filas separadas por «;»). */
    private fun matriz(texto: String, campo: CampoOsc, contexto: Contexto): Valor.Matriz {
        val filas = texto.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (filas.isEmpty()) throw FalloCampo(campo, Motivo.Falta)
        val datos = filas.map { f -> f.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: throw FalloCampo(campo, Motivo.Texto("«$it» no es un número")) } }
        val n = datos.size
        if (datos.any { it.size != n }) throw FalloCampo(campo, Motivo.Texto("debe ser cuadrada: $n filas de $n números"))
        if (n > 20) throw FalloCampo(campo, Motivo.Texto("como mucho 20×20"))
        return Valor.Matriz(n, n, datos.flatten().toDoubleArray())
    }

    fun planear(e: EntradaOsciladores, contexto: Contexto): Pair<PlanOsc?, Fallo?> = try {
        val sistema = when (e.tipo) {
            TipoSistemaOsc.CADENA -> {
                val masas = lista(e.masas, CampoOsc.MASAS, contexto)
                if (masas.size > 200) throw FalloCampo(CampoOsc.MASAS, Motivo.Texto("como mucho 200 masas"))
                val resortes = lista(e.resortes, CampoOsc.RESORTES, contexto)
                val amort = lista(e.amortiguadores, CampoOsc.AMORTIGUADORES, contexto, vacioVale = true).takeIf { it.isNotEmpty() }
                val c = Osciladores.cadena(masas, resortes, amort, e.izquierdaFija, e.derechaFija)
                c.sistema ?: throw FalloCampo(
                    when (c.culpable) {
                        es.rafael.calcnumerica.core.physics.DatoCadena.MASAS -> CampoOsc.MASAS
                        es.rafael.calcnumerica.core.physics.DatoCadena.AMORTIGUADORES -> CampoOsc.AMORTIGUADORES
                        else -> CampoOsc.RESORTES
                    },
                    Motivo.Texto(c.error ?: "datos no válidos"),
                )
            }
            TipoSistemaOsc.MATRICES -> {
                val m = matriz(e.matrizM, CampoOsc.M, contexto)
                val k = matriz(e.matrizK, CampoOsc.K, contexto)
                if (k.filas != m.filas) throw FalloCampo(CampoOsc.K, Motivo.Texto("debe tener el tamaño de M (${m.filas}×${m.filas})"))
                val c = if (e.matrizC.isBlank()) null else matriz(e.matrizC, CampoOsc.C, contexto).also { if (it.filas != m.filas) throw FalloCampo(CampoOsc.C, Motivo.Texto("debe tener el tamaño de M (${m.filas}×${m.filas})")) }
                SistemaOsciladores(m, k, c)
            }
        }
        val n = sistema.m.filas
        val bordes = e.tipo == TipoSistemaOsc.CADENA
        fun numero(campo: CampoOsc, texto: String): Double {
            if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
            return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
        }
        when (e.operacion) {
            MetodoId.FIS_RESPUESTA_OSCILADORES -> {
                val q0 = lista(e.q0, CampoOsc.Q0, contexto)
                if (q0.size != n) throw FalloCampo(CampoOsc.Q0, Motivo.Texto("hacen falta $n desplazamientos (hay ${q0.size})"))
                val v0 = lista(e.v0, CampoOsc.V0, contexto)
                if (v0.size != n) throw FalloCampo(CampoOsc.V0, Motivo.Texto("hacen falta $n velocidades (hay ${v0.size})"))
                val textos = e.fuerzas.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                val fuerza: ((Double, DoubleArray) -> Unit)? = if (textos.isEmpty()) null else {
                    if (textos.size != n) throw FalloCampo(CampoOsc.FUERZAS, Motivo.Texto("hacen falta $n fuerzas separadas por «;», una por masa (hay ${textos.size})"))
                    val fs = textos.map { tx ->
                        when (val c = CompiladorReal.compilar(tx, listOf("t"), contexto)) {
                            is Analizado.Ok -> c.valor
                            is Analizado.Error -> throw FalloCampo(CampoOsc.FUERZAS, Motivo.Texto(c.error.mensaje))
                        }
                    }
                    val f: (Double, DoubleArray) -> Unit = { t, out -> for (i in 0 until n) out[i] = fs[i].evaluar(t) }
                    f
                }
                val t1 = numero(CampoOsc.T1, e.t1)
                if (!(t1 > 0)) throw FalloCampo(CampoOsc.T1, Motivo.Texto("debe ser positivo"))
                val amortiguado = sistema.c != null
                val paso = if (amortiguado) 0.01 else numero(CampoOsc.PASO, e.paso).also { if (!(it > 0)) throw FalloCampo(CampoOsc.PASO, Motivo.Texto("debe ser positivo")) }
                PlanOsc(e.operacion, sistema, e.izquierdaFija || !bordes, e.derechaFija || !bordes, q0, v0, fuerza, t1, paso) to null
            }
            MetodoId.FIS_RESPUESTA_FRECUENCIA -> {
                val f0 = lista(e.f0, CampoOsc.F0, contexto)
                if (f0.size != n) throw FalloCampo(CampoOsc.F0, Motivo.Texto("hacen falta $n amplitudes (hay ${f0.size})"))
                val a = numero(CampoOsc.W_DESDE, e.wDesde)
                val b = numero(CampoOsc.W_HASTA, e.wHasta)
                if (!(a >= 0)) throw FalloCampo(CampoOsc.W_DESDE, Motivo.Texto("debe ser ≥ 0"))
                if (!(b > a)) throw FalloCampo(CampoOsc.W_HASTA, Motivo.Texto("debe ser mayor que «desde»"))
                val p = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoOsc.PUNTOS, if (e.puntos.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
                if (p !in 2..20_000) throw FalloCampo(CampoOsc.PUNTOS, Motivo.Texto("entre 2 y 20000"))
                PlanOsc(e.operacion, sistema, e.izquierdaFija, e.derechaFija, f0 = f0, wDesde = a, wHasta = b, puntos = p) to null
            }
            else -> PlanOsc(e.operacion, sistema, e.izquierdaFija && bordes, e.derechaFija && bordes) to null
        }
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Osciladores acoplados» (fase 23E). */
class OsciladoresViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoOsciladores())
    val estado: StateFlow<EstadoOsciladores> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaOsciladores) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploOsc) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("osc")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteOsc.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaOsc.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaOsc.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionOsc?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaOsc.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
