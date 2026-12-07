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
import es.rafael.calcnumerica.core.physics.CalorFisico
import es.rafael.calcnumerica.core.physics.FronteraTermica
import es.rafael.calcnumerica.core.physics.ProblemaCalorFisico
import es.rafael.calcnumerica.core.physics.SolucionCalorFisico
import es.rafael.calcnumerica.core.physics.TipoFronteraTermica
import es.rafael.calcnumerica.core.plot.GraficosCalor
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

/** El formulario de «Calor físico» (fase 24B): la barra, su material, la temperatura inicial, la fuente y un extremo de cada tipo. */
data class EntradaCalor(
    val l: String = "0.5",
    val k: String = "60.5",
    val rho: String = "7854",
    val c: String = "434",
    val kelvin: Boolean = false,
    val inicial: String = "20",
    val fuente: String = "",
    val izqTipo: TipoFronteraTermica = TipoFronteraTermica.TEMPERATURA,
    val izqValor: String = "100",
    val izqH: String = "10",
    val izqTInf: String = "20",
    val izqEps: String = "0.9",
    val derTipo: TipoFronteraTermica = TipoFronteraTermica.CONVECCION,
    val derValor: String = "0",
    val derH: String = "25",
    val derTInf: String = "20",
    val derEps: String = "0.9",
    val tFinal: String = "3600",
    val nx: String = "50",
    val nt: String = "720",
    val crankNicolson: Boolean = true,
)

enum class CampoCalor(@StringRes val nombre: Int) {
    L(R.string.ca_campo_l), K(R.string.ca_campo_k), RHO(R.string.ca_campo_rho), C(R.string.ca_campo_c), INICIAL(R.string.ca_campo_inicial), FUENTE(R.string.ca_campo_fuente),
    IZQ_VALOR(R.string.ca_campo_izq_valor), IZQ_H(R.string.ca_campo_izq_h), IZQ_T_INF(R.string.ca_campo_izq_t_inf), IZQ_EPS(R.string.ca_campo_izq_eps),
    DER_VALOR(R.string.ca_campo_der_valor), DER_H(R.string.ca_campo_der_h), DER_T_INF(R.string.ca_campo_der_t_inf), DER_EPS(R.string.ca_campo_der_eps),
    T_FINAL(R.string.ca_campo_t_final), NX(R.string.ca_campo_nx), NT(R.string.ca_campo_nt),
}

/** Los ejemplos: una barra con un extremo caliente, la aislada (energía constante), el enfriamiento newtoniano, la radiación, una fuente y una pared. */
enum class EjemploCalor(@StringRes val nombre: Int, val entrada: EntradaCalor) {
    BARRA(R.string.ca_ej_barra, EntradaCalor()),
    AISLADA(R.string.ca_ej_aislada, EntradaCalor(l = "0.2", k = "401", rho = "8933", c = "385", inicial = "if(x < 0.1, 80, 20)", izqTipo = TipoFronteraTermica.AISLADO, derTipo = TipoFronteraTermica.AISLADO, tFinal = "600", nx = "100", nt = "600", crankNicolson = false)),
    ENFRIAMIENTO(R.string.ca_ej_enfriamiento, EntradaCalor(l = "0.01", k = "401", rho = "8933", c = "385", inicial = "100", izqTipo = TipoFronteraTermica.CONVECCION, izqH = "10", izqTInf = "20", derTipo = TipoFronteraTermica.CONVECCION, derH = "10", derTInf = "20", tFinal = "3600", nx = "20", nt = "720")),
    RADIACION(R.string.ca_ej_radiacion, EntradaCalor(l = "0.1", k = "14.9", rho = "7900", c = "477", inicial = "20", izqTipo = TipoFronteraTermica.TEMPERATURA, izqValor = "500", derTipo = TipoFronteraTermica.RADIACION, derTInf = "20", derEps = "0.8", tFinal = "20000", nx = "40", nt = "400", crankNicolson = false)),
    FUENTE(R.string.ca_ej_fuente, EntradaCalor(l = "0.05", k = "14.9", rho = "7900", c = "477", inicial = "20", fuente = "2e6", izqTipo = TipoFronteraTermica.CONVECCION, izqH = "100", izqTInf = "20", derTipo = TipoFronteraTermica.CONVECCION, derH = "100", derTInf = "20", tFinal = "3000", nx = "50", nt = "600")),
    PARED(R.string.ca_ej_pared, EntradaCalor(l = "0.2", k = "0.72", rho = "1920", c = "835", inicial = "20", izqTipo = TipoFronteraTermica.TEMPERATURA, izqValor = "20", derTipo = TipoFronteraTermica.CONVECCION, derH = "25", derTInf = "-5", tFinal = "172800", nx = "40", nt = "960", crankNicolson = false)),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploCalor.queMuestra: Int
    get() = when (this) {
    EjemploCalor.BARRA -> R.string.ca_qm_barra
    EjemploCalor.AISLADA -> R.string.ca_qm_aislada
    EjemploCalor.ENFRIAMIENTO -> R.string.ca_qm_enfriamiento
    EjemploCalor.RADIACION -> R.string.ca_qm_radiacion
    EjemploCalor.FUENTE -> R.string.ca_qm_fuente
    EjemploCalor.PARED -> R.string.ca_qm_pared
    }


/** Lo preparado en segundo plano: la ventana de la animación y las escenas de energía, flujos y flujo final. */
class PresentacionCalor(val ventana: Pair<Double, Double>, val energia: PlotScene?, val flujos: PlotScene?, val flujoFinal: PlotScene)

sealed interface SalidaCalor {
    data object Nada : SalidaCalor
    data class ErrorEntrada(val campo: CampoCalor, val motivo: Motivo) : SalidaCalor
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionCalor?, val entrada: EntradaCalor? = null) : SalidaCalor
}

data class EstadoCalor(val entrada: EntradaCalor = EntradaCalor(), val salida: SalidaCalor = SalidaCalor.Nada, val enCurso: Boolean = false)

internal class PlanCalor(val problema: ProblemaCalorFisico, val nx: Int, val nt: Int, val crankNicolson: Boolean) {
    val metodo = MetodoId.FIS_CALOR_CONDUCCION

    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = CalorFisico.resolver(problema, nx, nt, crankNicolson, ctx)

    fun presentar(v: ConSalidas): PresentacionCalor? = (v as? SolucionCalorFisico)?.let {
        PresentacionCalor(GraficosCalor.ventana(it), GraficosCalor.energia(it), GraficosCalor.flujos(it), GraficosCalor.flujoFinal(it))
    }
}

internal object InterpreteCalor {
    class Fallo(val campo: CampoCalor, val motivo: Motivo)

    private class FalloCampo(val campo: CampoCalor, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoCalor, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun entero(campo: CampoCalor, texto: String): Int = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)

    private fun frontera(tipo: TipoFronteraTermica, valor: String, h: String, tInf: String, eps: String, izquierda: Boolean, contexto: Contexto): FronteraTermica {
        val cv = if (izquierda) CampoCalor.IZQ_VALOR else CampoCalor.DER_VALOR
        val ch = if (izquierda) CampoCalor.IZQ_H else CampoCalor.DER_H
        val ct = if (izquierda) CampoCalor.IZQ_T_INF else CampoCalor.DER_T_INF
        val ce = if (izquierda) CampoCalor.IZQ_EPS else CampoCalor.DER_EPS
        return when (tipo) {
            TipoFronteraTermica.TEMPERATURA, TipoFronteraTermica.FLUJO -> FronteraTermica(tipo, valor = numero(cv, valor, contexto))
            TipoFronteraTermica.AISLADO -> FronteraTermica(tipo)
            TipoFronteraTermica.CONVECCION -> FronteraTermica(tipo, h = numero(ch, h, contexto).also { if (!(it >= 0)) throw FalloCampo(ch, Motivo.Texto("debe ser ≥ 0")) }, tInf = numero(ct, tInf, contexto))
            TipoFronteraTermica.RADIACION -> FronteraTermica(tipo, tInf = numero(ct, tInf, contexto), emisividad = numero(ce, eps, contexto).also { if (it !in 0.0..1.0) throw FalloCampo(ce, Motivo.Texto("debe estar entre 0 y 1")) })
            TipoFronteraTermica.CONVECCION_RADIACION -> FronteraTermica(
                tipo, h = numero(ch, h, contexto).also { if (!(it >= 0)) throw FalloCampo(ch, Motivo.Texto("debe ser ≥ 0")) }, tInf = numero(ct, tInf, contexto),
                emisividad = numero(ce, eps, contexto).also { if (it !in 0.0..1.0) throw FalloCampo(ce, Motivo.Texto("debe estar entre 0 y 1")) },
            )
        }
    }

    fun planear(e: EntradaCalor, contexto: Contexto): Pair<PlanCalor?, Fallo?> = try {
        val l = numero(CampoCalor.L, e.l, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCalor.L, Motivo.Texto("debe ser positiva")) }
        val k = numero(CampoCalor.K, e.k, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCalor.K, Motivo.Texto("debe ser positiva")) }
        val rho = numero(CampoCalor.RHO, e.rho, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCalor.RHO, Motivo.Texto("debe ser positiva")) }
        val c = numero(CampoCalor.C, e.c, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCalor.C, Motivo.Texto("debe ser positivo")) }
        if (e.inicial.isBlank()) throw FalloCampo(CampoCalor.INICIAL, Motivo.Falta)
        val ini = when (val r = CompiladorReal.compilar(e.inicial, listOf("x"), contexto)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> throw FalloCampo(CampoCalor.INICIAL, Motivo.Texto(r.error.mensaje))
        }
        val fuente: ((Double, Double) -> Double)? = if (e.fuente.isBlank()) null else when (val r = CompiladorReal.compilar(e.fuente, listOf("x", "t"), contexto)) {
            is Analizado.Ok -> { val f = r.valor; val arg = DoubleArray(2); { x: Double, t: Double -> arg[0] = x; arg[1] = t; f.evaluar(arg) } }
            is Analizado.Error -> throw FalloCampo(CampoCalor.FUENTE, Motivo.Texto(r.error.mensaje))
        }
        val izq = frontera(e.izqTipo, e.izqValor, e.izqH, e.izqTInf, e.izqEps, true, contexto)
        val der = frontera(e.derTipo, e.derValor, e.derH, e.derTInf, e.derEps, false, contexto)
        val tf = numero(CampoCalor.T_FINAL, e.tFinal, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCalor.T_FINAL, Motivo.Texto("debe ser positivo")) }
        val nx = entero(CampoCalor.NX, e.nx).also { if (it !in 2..100_000) throw FalloCampo(CampoCalor.NX, Motivo.Texto("entre 2 y 100000")) }
        val nt = entero(CampoCalor.NT, e.nt).also { if (it !in 1..10_000_000) throw FalloCampo(CampoCalor.NT, Motivo.Texto("entre 1 y 10⁷")) }
        if ((nx + 1L) * nt > CalorFisico.MAX_TRABAJO) throw FalloCampo(CampoCalor.NT, Motivo.Texto("(intervalos + 1) × pasos no puede pasar de ${CalorFisico.MAX_TRABAJO}"))
        PlanCalor(ProblemaCalorFisico(l, k, rho, c, { ini.evaluar(it) }, izq, der, fuente, tf, e.kelvin), nx, nt, e.crankNicolson) to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Calor físico» (fase 24B). */
class CalorFisicoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCalor())
    val estado: StateFlow<EstadoCalor> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCalor) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploCalor) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    /** Rellena k, ρ y c con los de un material de [CalorFisico.MATERIALES]. */
    fun material(nombre: String) {
        val m = CalorFisico.MATERIALES.firstOrNull { it.nombre == nombre } ?: return
        cambiar(_estado.value.entrada.copy(k = m.k.toString(), rho = m.rho.toString(), c = m.c.toString()))
    }

    fun nombreSugerido(): String = sesion.nombreLibre("calor")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteCalor.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCalor.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCalor.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionCalor?>(null)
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
                it.copy(salida = SalidaCalor.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
