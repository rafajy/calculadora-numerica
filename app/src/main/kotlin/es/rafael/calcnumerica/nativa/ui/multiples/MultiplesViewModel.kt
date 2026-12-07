package es.rafael.calcnumerica.nativa.ui.multiples

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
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
import es.rafael.calcnumerica.core.multi.Coordenadas
import es.rafael.calcnumerica.core.multi.IntegralMultiple
import es.rafael.calcnumerica.core.multi.Limite
import es.rafael.calcnumerica.core.multi.MonteCarloMultiple
import es.rafael.calcnumerica.core.multi.OpcionesMultiple
import es.rafael.calcnumerica.core.multi.ResultadoMultiple
import es.rafael.calcnumerica.core.quad.Muestreo
import es.rafael.calcnumerica.core.quad.OpcionesMonteCarlo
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

/** Los sistemas de coordenadas de cada dimensión. */
internal fun coordenadasDe(dim: Int): List<Coordenadas> = Coordenadas.entries.filter { it.admite(dim) }

/** El nombre visible de una variable (theta → θ, phi → φ, rho → ρ). */
internal fun simbolo(v: String): String = when (v) { "theta" -> "θ"; "phi" -> "φ"; "rho" -> "ρ"; else -> v }

/** Los ejemplos del plan. */
enum class EjemploMultiple(@StringRes val nombre: Int, val dimension: Int, val coordenadas: Coordenadas, val integrando: String, val limites: List<Pair<String, String>>) {
    XY(R.string.mu_ej_xy, 2, Coordenadas.CARTESIANAS, "x*y", listOf("0" to "1", "0" to "1")),
    DISCO(R.string.mu_ej_disco, 2, Coordenadas.POLARES, "1", listOf("0" to "2*pi", "0" to "1")),
    PIRAMIDE(R.string.mu_ej_piramide, 3, Coordenadas.CARTESIANAS, "1", listOf("0" to "1", "0" to "x", "0" to "y")),
    CILINDRO(R.string.mu_ej_cilindro, 3, Coordenadas.CILINDRICAS, "1", listOf("0" to "2*pi", "0" to "1", "0" to "2")),
    BOLA(R.string.mu_ej_bola, 3, Coordenadas.ESFERICAS, "1", listOf("0" to "2*pi", "0" to "pi", "0" to "1")),
    GAUSSIANA(R.string.mu_ej_gaussiana, 2, Coordenadas.CARTESIANAS, "exp(-x^2-y^2)", listOf("-3" to "3", "-3" to "3")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploMultiple.queMuestra: Int
    get() = when (this) {
    EjemploMultiple.XY -> R.string.mu_qm_xy
    EjemploMultiple.DISCO -> R.string.mu_qm_disco
    EjemploMultiple.PIRAMIDE -> R.string.mu_qm_piramide
    EjemploMultiple.CILINDRO -> R.string.mu_qm_cilindro
    EjemploMultiple.BOLA -> R.string.mu_qm_bola
    EjemploMultiple.GAUSSIANA -> R.string.mu_qm_gaussiana
    }


/** Los textos del formulario: [limites] tiene siempre 3 pares (desde, hasta), de la variable exterior a la interior; se usan los de la dimensión. */
data class EntradaMultiple(
    val dimension: Int = 2,
    val coordenadas: Coordenadas = Coordenadas.CARTESIANAS,
    val integrando: String = "",
    val limites: List<Pair<String, String>> = List(3) { "" to "" },
    val puntos: Int = 5,
    val tolRel: String = "1e-10",
    /** Fase 19F: Monte Carlo (o Halton) en lugar de Gauss-Legendre, con N puntos y la semilla. */
    val montecarlo: Boolean = false,
    val muestras: String = "100000",
    val semilla: String = "1",
    val halton: Boolean = false,
)

/** El campo culpable de un error: el integrando, la tolerancia o un límite (variable [indice], inferior o superior). */
sealed interface CampoMultiple {
    data object Integrando : CampoMultiple
    data object Tolerancia : CampoMultiple
    data object Muestras : CampoMultiple
    data object Semilla : CampoMultiple
    data class LimiteDe(val indice: Int, val superior: Boolean) : CampoMultiple
}

sealed interface SalidaMultiple {
    data object Nada : SalidaMultiple
    data class ErrorEntrada(val campo: CampoMultiple, val motivo: Motivo) : SalidaMultiple
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaMultiple? = null) : SalidaMultiple
}

data class EstadoMultiple(val entrada: EntradaMultiple = EntradaMultiple(), val salida: SalidaMultiple = SalidaMultiple.Nada, val enCurso: Boolean = false)

internal class PlanMultiple(
    val integrando: FuncionMultivariable,
    val limites: List<Limite>,
    val coordenadas: Coordenadas,
    val opciones: OpcionesMultiple,
    val montecarlo: OpcionesMonteCarlo? = null,
) {
    val metodo: MetodoId get() = if (montecarlo != null) MetodoId.MULTI_MONTE_CARLO else if (limites.size == 2) MetodoId.MULTI_DOBLE else MetodoId.MULTI_TRIPLE
    fun ejecutar(ctx: ContextoCalculo): Resultado<ResultadoMultiple> =
        if (montecarlo != null) MonteCarloMultiple.integrar(integrando, limites, coordenadas, montecarlo, ctx)
        else IntegralMultiple.integrar(integrando, limites, coordenadas, opciones, ctx)
}

internal object InterpreteMultiple {
    class Fallo(val campo: CampoMultiple, val motivo: Motivo)

    private class FalloCampo(val campo: CampoMultiple, val motivo: Motivo) : ExcepcionLigera(null)

    fun planear(e: EntradaMultiple, contexto: Contexto): Pair<PlanMultiple?, Fallo?> {
        try {
            val d = e.dimension
            val c = e.coordenadas
            val vars = c.variables(d)
            // el integrando en las variables del sistema y en x, y (, z)
            val cartesianas = listOf("x", "y", "z").take(d)
            val todas = (vars + cartesianas).distinct()
            if (e.integrando.isBlank()) throw FalloCampo(CampoMultiple.Integrando, Motivo.Falta)
            val g = when (val r = CompiladorReal.compilar(e.integrando, todas, contexto)) {
                is Analizado.Ok -> r.valor
                is Analizado.Error -> throw FalloCampo(CampoMultiple.Integrando, Motivo.Texto(r.error.mensaje))
            }
            val indices = todas.map { n -> vars.indexOf(n).takeIf { it >= 0 }?.let { it to false } ?: (cartesianas.indexOf(n) to true) }
            val f = FuncionMultivariable { v ->
                val xyz = c.aCartesianas(v)
                g.evaluar(DoubleArray(todas.size) { k -> val (i, cart) = indices[k]; if (cart) xyz[i] else v[i] })
            }
            val limites = (0 until d).map { j ->
                val exteriores = vars.take(j)
                fun limite(texto: String, superior: Boolean): FuncionMultivariable {
                    val campo = CampoMultiple.LimiteDe(j, superior)
                    if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                    val h = when (val r = CompiladorReal.compilar(texto, exteriores, contexto)) {
                        is Analizado.Ok -> r.valor
                        is Analizado.Error -> throw FalloCampo(campo, Motivo.Texto(r.error.mensaje))
                    }
                    return FuncionMultivariable { v -> h.evaluar(v) }
                }
                Limite(limite(e.limites[j].first, false), limite(e.limites[j].second, true))
            }
            if (e.montecarlo) {
                if (e.muestras.isBlank()) throw FalloCampo(CampoMultiple.Muestras, Motivo.Falta)
                val k = e.muestras.trim().toIntOrNull() ?: throw FalloCampo(CampoMultiple.Muestras, Motivo.NoEsEntero)
                if (k !in OpcionesMonteCarlo.MIN_MUESTRAS..OpcionesMonteCarlo.MAX_MUESTRAS) {
                    throw FalloCampo(CampoMultiple.Muestras, Motivo.Texto("debe estar entre ${OpcionesMonteCarlo.MIN_MUESTRAS} y ${OpcionesMonteCarlo.MAX_MUESTRAS}"))
                }
                val semilla = if (e.halton) 1L else {
                    if (e.semilla.isBlank()) throw FalloCampo(CampoMultiple.Semilla, Motivo.Falta)
                    e.semilla.trim().toLongOrNull() ?: throw FalloCampo(CampoMultiple.Semilla, Motivo.NoEsEntero)
                }
                return PlanMultiple(f, limites, c, OpcionesMultiple(), OpcionesMonteCarlo(k, semilla, if (e.halton) Muestreo.HALTON else Muestreo.ALEATORIO)) to null
            }
            val tol = InterpreteRaices.escalar(e.tolRel, contexto) ?: throw FalloCampo(CampoMultiple.Tolerancia, if (e.tolRel.isBlank()) Motivo.Falta else Motivo.NoEsNumero)
            if (!(tol >= 1e-15 && tol < 1)) throw FalloCampo(CampoMultiple.Tolerancia, Motivo.Texto("debe estar entre 1e-15 y 1"))
            return PlanMultiple(f, limites, c, OpcionesMultiple(puntos = e.puntos, tolRel = tol)) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }
}

/** Módulo Integrales múltiples (SPEC §7): valida, integra en segundo plano (cancelable, con progreso) y muestra el resultado y las mallas. */
class MultiplesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoMultiple())
    val estado: StateFlow<EstadoMultiple> = _estado
    private var observador: Job? = null

    /** Cambia la entrada; si la dimensión ya no admite el sistema de coordenadas, vuelve a cartesianas. */
    fun cambiar(entrada: EntradaMultiple) = _estado.update {
        it.copy(entrada = if (entrada.coordenadas.admite(entrada.dimension)) entrada else entrada.copy(coordenadas = Coordenadas.CARTESIANAS))
    }

    fun ejemplo(ej: EjemploMultiple) {
        val limites = ej.limites + List(3 - ej.limites.size) { "" to "" }
        cambiar(_estado.value.entrada.copy(dimension = ej.dimension, coordenadas = ej.coordenadas, integrando = ej.integrando, limites = limites))
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("I")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteMultiple.planear(entradaCalculo, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaMultiple.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaMultiple.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = plan.limites.size == 3 || plan.montecarlo != null)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaMultiple.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada = entradaCalculo), enCurso = false) }
        }
    }
}
