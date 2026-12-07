package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.ParametrosTejido
import es.rafael.calcnumerica.core.bio.SimulacionTejido
import es.rafael.calcnumerica.core.bio.Tejido
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.grid.Automatas
import es.rafael.calcnumerica.core.grid.BordeRejilla
import es.rafael.calcnumerica.core.grid.EvolucionRejilla
import es.rafael.calcnumerica.core.grid.Rejilla
import es.rafael.calcnumerica.core.grid.Vecindad
import es.rafael.calcnumerica.core.plot.GraficosBio
import es.rafael.calcnumerica.core.plot.GraficosRejilla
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

/** El lado máximo de la rejilla en la pantalla (cada fotograma son filas × columnas rectángulos). */
const val MAX_LADO_PANTALLA = 200

/** Las dos operaciones: el tejido (24H) y el autómata B/S (24G). */
val OPERACIONES_TEJIDO: List<MetodoId> = listOf(MetodoId.BIO_TEJIDO, MetodoId.REJILLA_AUTOMATA)

/** El estado inicial del autómata: al azar o un patrón clásico centrado. */
enum class PatronVida(@StringRes val nombre: Int, val celdas: List<Pair<Int, Int>>) {
    ALEATORIO(R.string.te_patron_aleatorio, emptyList()),
    PLANEADOR(R.string.te_patron_planeador, listOf(0 to 1, 1 to 2, 2 to 0, 2 to 1, 2 to 2)),
    PARPADEADOR(R.string.te_patron_parpadeador, listOf(0 to 0, 0 to 1, 0 to 2)),
    R_PENTOMINO(R.string.te_patron_r_pentomino, listOf(0 to 1, 0 to 2, 1 to 0, 1 to 1, 2 to 1)),
}

/** El formulario de «Autómatas y tejidos» (fases 24G y 24H). */
data class EntradaTejido(
    val operacion: MetodoId = MetodoId.BIO_TEJIDO,
    val filas: String = "60",
    val columnas: String = "60",
    val pasos: String = "100",
    val semilla: String = "1",
    val periodico: Boolean = false,
    val divisionA: String = "0.3",
    val divisionB: String = "0.3",
    val muerteA: String = "0.02",
    val muerteB: String = "0.02",
    val migracion: String = "0.1",
    val fraccionB: String = "0",
    val radio: String = "5",
    val jAA: String = "1",
    val jBB: String = "1",
    val jAB: String = "1",
    val jMedio: String = "1",
    val temperatura: String = "1",
    val regla: String = "B3/S23",
    val densidad: String = "0.3",
    val patron: PatronVida = PatronVida.ALEATORIO,
    val vonNeumann: Boolean = false,
)

enum class CampoTej(@StringRes val nombre: Int) {
    FILAS(R.string.te_campo_filas), COLUMNAS(R.string.te_campo_columnas), PASOS(R.string.te_campo_pasos), SEMILLA(R.string.te_campo_semilla),
    DIVISION_A(R.string.te_campo_division_a), DIVISION_B(R.string.te_campo_division_b), MUERTE_A(R.string.te_campo_muerte_a), MUERTE_B(R.string.te_campo_muerte_b),
    MIGRACION(R.string.te_campo_migracion), FRACCION_B(R.string.te_campo_fraccion_b), RADIO(R.string.te_campo_radio),
    J_AA(R.string.te_campo_j_aa), J_BB(R.string.te_campo_j_bb), J_AB(R.string.te_campo_j_ab), J_MEDIO(R.string.te_campo_j_medio), TEMPERATURA(R.string.te_campo_temperatura),
    REGLA(R.string.te_campo_regla), DENSIDAD(R.string.te_campo_densidad),
}

/** Los ejemplos. */
enum class EjemploTej(@StringRes val nombre: Int, val entrada: EntradaTejido) {
    CRECIMIENTO(R.string.te_ej_crecimiento, EntradaTejido(divisionA = "0.5", muerteA = "0", migracion = "0", pasos = "40")),
    EQUILIBRIO(R.string.te_ej_equilibrio, EntradaTejido(divisionA = "0.3", muerteA = "0.1", migracion = "0.1", pasos = "150")),
    COMPETENCIA(R.string.te_ej_competencia, EntradaTejido(divisionA = "0.3", divisionB = "0.45", muerteA = "0.02", muerteB = "0.02", fraccionB = "0.2", migracion = "0", pasos = "60")),
    CLASIFICACION(R.string.te_ej_clasificacion, EntradaTejido(filas = "40", columnas = "40", divisionA = "0", divisionB = "0", muerteA = "0", muerteB = "0", migracion = "1", fraccionB = "0.5", radio = "14", jAA = "1", jBB = "1", jAB = "4", jMedio = "3", pasos = "150")),
    VIDA(R.string.te_ej_vida, EntradaTejido(operacion = MetodoId.REJILLA_AUTOMATA, periodico = true, pasos = "200")),
    PLANEADOR(R.string.te_ej_planeador, EntradaTejido(operacion = MetodoId.REJILLA_AUTOMATA, filas = "20", columnas = "20", periodico = true, patron = PatronVida.PLANEADOR, pasos = "80")),
    R_PENTOMINO(R.string.te_ej_r_pentomino, EntradaTejido(operacion = MetodoId.REJILLA_AUTOMATA, filas = "100", columnas = "100", patron = PatronVida.R_PENTOMINO, pasos = "500")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploTej.queMuestra: Int
    get() = when (this) {
    EjemploTej.CRECIMIENTO -> R.string.te_qm_crecimiento
    EjemploTej.EQUILIBRIO -> R.string.te_qm_equilibrio
    EjemploTej.COMPETENCIA -> R.string.te_qm_competencia
    EjemploTej.CLASIFICACION -> R.string.te_qm_clasificacion
    EjemploTej.VIDA -> R.string.te_qm_vida
    EjemploTej.PLANEADOR -> R.string.te_qm_planeador
    EjemploTej.R_PENTOMINO -> R.string.te_qm_r_pentomino
    }


/** Lo preparado en segundo plano: la evolución (para animar) y las gráficas fijas. */
class PresentacionTej(val evolucion: EvolucionRejilla, val recuentos: PlotScene, val crecimiento: PlotScene?, val forma: PlotScene?, val grupos: PlotScene?)

sealed interface SalidaTej {
    data object Nada : SalidaTej
    data class ErrorEntrada(val campo: CampoTej, val motivo: Motivo) : SalidaTej
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionTej?, val entrada: EntradaTejido? = null) : SalidaTej
}

data class EstadoTejido(val entrada: EntradaTejido = EntradaTejido(), val salida: SalidaTej = SalidaTej.Nada, val enCurso: Boolean = false)

internal class PlanTej(val metodo: MetodoId, val tejido: ParametrosTejido? = null, val inicial: Rejilla? = null, val regla: es.rafael.calcnumerica.core.grid.ReglaVida? = null, val pasos: Int = 1, val borde: BordeRejilla = BordeRejilla.FIJO, val vecindad: Vecindad = Vecindad.MOORE) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.REJILLA_AUTOMATA -> Automatas.vida(inicial!!, regla!!, pasos, borde, vecindad, ctx = ctx)
        else -> Tejido.simular(tejido!!, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionTej? = when (v) {
        is SimulacionTejido -> PresentacionTej(v.evolucion, GraficosRejilla.recuentos(v.evolucion), GraficosBio.crecimientoTejido(v), GraficosBio.formaTejido(v), GraficosBio.gruposTejido(v))
        is EvolucionRejilla -> PresentacionTej(v, GraficosRejilla.recuentos(v), null, null, null)
        else -> null
    }
}

internal object InterpreteTej {
    class Fallo(val campo: CampoTej, val motivo: Motivo)

    private class FalloCampo(val campo: CampoTej, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoTej, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun probabilidad(campo: CampoTej, texto: String, contexto: Contexto): Double =
        numero(campo, texto, contexto).also { if (it !in 0.0..1.0) throw FalloCampo(campo, Motivo.Texto("entre 0 y 1")) }

    private fun entero(campo: CampoTej, texto: String, rango: IntRange): Int {
        val v = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (v !in rango) throw FalloCampo(campo, Motivo.Texto("entre ${rango.first} y ${rango.last}"))
        return v
    }

    fun planear(e: EntradaTejido, contexto: Contexto): Pair<PlanTej?, Fallo?> = try {
        val maxLado = MAX_LADO_PANTALLA
        val f = entero(CampoTej.FILAS, e.filas, 3..maxLado)
        val c = entero(CampoTej.COLUMNAS, e.columnas, 3..maxLado)
        val pasos = entero(CampoTej.PASOS, e.pasos, 1..100_000)
        val semilla = e.semilla.trim().toLongOrNull() ?: throw FalloCampo(CampoTej.SEMILLA, if (e.semilla.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        val borde = if (e.periodico) BordeRejilla.PERIODICO else BordeRejilla.FIJO
        if (e.operacion == MetodoId.REJILLA_AUTOMATA) {
            val regla = Automatas.leerRegla(e.regla) ?: throw FalloCampo(CampoTej.REGLA, Motivo.Texto("escriba una regla como B3/S23 (cifras de 0 a 8)"))
            if (e.vonNeumann && (regla.nacer + regla.sobrevivir).any { it > 4 }) throw FalloCampo(CampoTej.REGLA, Motivo.Texto("con la vecindad de von Neumann las cifras van de 0 a 4"))
            val inicial = if (e.patron == PatronVida.ALEATORIO) {
                val d = probabilidad(CampoTej.DENSIDAD, e.densidad, contexto)
                Automatas.aleatoria(f, c, doubleArrayOf(1 - d, d), Rng(semilla))
            } else {
                val r = Rejilla(f, c, 2)
                val alto = e.patron.celdas.maxOf { it.first } + 1
                val ancho = e.patron.celdas.maxOf { it.second } + 1
                val i0 = if (e.patron == PatronVida.PLANEADOR) 1 else (f - alto) / 2
                val j0 = if (e.patron == PatronVida.PLANEADOR) 1 else (c - ancho) / 2
                for ((i, j) in e.patron.celdas) r[i0 + i, j0 + j] = 1
                r
            }
            PlanTej(e.operacion, inicial = inicial, regla = regla, pasos = pasos, borde = borde, vecindad = if (e.vonNeumann) Vecindad.VON_NEUMANN else Vecindad.MOORE) to null
        } else {
            val p = ParametrosTejido(
                filas = f, columnas = c,
                division = doubleArrayOf(probabilidad(CampoTej.DIVISION_A, e.divisionA, contexto), probabilidad(CampoTej.DIVISION_B, e.divisionB, contexto)),
                muerte = doubleArrayOf(probabilidad(CampoTej.MUERTE_A, e.muerteA, contexto), probabilidad(CampoTej.MUERTE_B, e.muerteB, contexto)),
                migracion = probabilidad(CampoTej.MIGRACION, e.migracion, contexto),
                jAA = numero(CampoTej.J_AA, e.jAA, contexto), jBB = numero(CampoTej.J_BB, e.jBB, contexto), jAB = numero(CampoTej.J_AB, e.jAB, contexto), jMedio = numero(CampoTej.J_MEDIO, e.jMedio, contexto),
                temperatura = numero(CampoTej.TEMPERATURA, e.temperatura, contexto).also { if (!(it > 0)) throw FalloCampo(CampoTej.TEMPERATURA, Motivo.Texto("debe ser positiva")) },
                radioInicial = numero(CampoTej.RADIO, e.radio, contexto).also { if (it < 0.5) throw FalloCampo(CampoTej.RADIO, Motivo.Texto("al menos 0,5")) },
                fraccionB = probabilidad(CampoTej.FRACCION_B, e.fraccionB, contexto), barridos = pasos, semilla = semilla, borde = borde,
            )
            for (t in 0..1) if (p.division[t] + p.muerte[t] + p.migracion > 1 + 1e-12) throw FalloCampo(if (t == 0) CampoTej.DIVISION_A else CampoTej.DIVISION_B, Motivo.Texto("división + muerte + migración no puede pasar de 1"))
            PlanTej(e.operacion, tejido = p) to null
        }
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Autómatas y tejidos» (fases 24G y 24H). */
class TejidoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoTejido())
    val estado: StateFlow<EstadoTejido> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaTejido) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploTej) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("tejido")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteTej.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaTej.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaTej.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionTej?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = true,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaTej.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
