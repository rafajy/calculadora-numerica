package es.rafael.calcnumerica.nativa.ui.docente

import java.lang.System
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.Area
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.nativa.dominio.EjecutorEjemplos
import es.rafael.calcnumerica.nativa.dominio.EjemploInvalido
import es.rafael.calcnumerica.nativa.dominio.Ficha
import es.rafael.calcnumerica.nativa.dominio.PasoAPaso
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** El ejemplo de la ficha abierta: en curso, o terminado con su resultado y su paso a paso (si el método tiene tabla de iteraciones). */
sealed interface EjecucionEjemplo {
    data object Nada : EjecucionEjemplo
    data object EnCurso : EjecucionEjemplo
    data class Terminado(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val pasos: PasoAPaso?) : EjecucionEjemplo
}

/**
 * El modo docente: la lista de fichas (filtrable por nombre) y la ficha abierta con su ejemplo. [nombres] da el nombre visible de cada método
 * (de `strings.xml`) para la búsqueda. [cargando] es `true` hasta que se leen las fichas; [errorCarga] solo si el archivo no se puede leer.
 */
data class EstadoDocente(
    val cargando: Boolean = true,
    val fichas: Map<MetodoId, Ficha> = emptyMap(),
    val busqueda: String = "",
    val abierta: MetodoId? = null,
    val ejecucion: EjecucionEjemplo = EjecucionEjemplo.Nada,
    val paso: Int = 0,
    val errorCarga: String? = null,
    /** Fase 20D: los módulos (áreas) abiertos en la lista; empiezan cerrados. Al buscar se ven abiertos todos los que coinciden. */
    val abiertas: Set<Area> = emptySet(),
)

/** El orden de las áreas en la lista (el del catálogo). */
val ORDEN_AREAS = listOf(
    Area.EXPR, Area.ROOTS, Area.DERIV, Area.QUAD, Area.MULTI, Area.LINALG, Area.SPARSE, Area.NONLINEAR, Area.OPT, Area.INTERP, Area.ODE, Area.BVP, Area.POLY, Area.STATS, Area.SERIES, Area.APPROX, Area.SIGNAL, Area.PDE, Area.PHYSICS, Area.FEM, Area.BIO, Area.COMPLEX, Area.GRAPH, Area.CHAOS, Area.UNITS, Area.COMUN,
)

/** Las fichas que pasan el filtro [busqueda] (por el nombre visible, sin distinguir mayúsculas ni tildes), agrupadas por área y en el orden de [MetodoId]. */
fun fichasFiltradas(fichas: Map<MetodoId, Ficha>, busqueda: String, nombre: (MetodoId) -> String): List<Pair<Area, List<MetodoId>>> {
    val q = sinTildes(busqueda.trim())
    return ORDEN_AREAS.mapNotNull { area ->
        val ids = MetodoId.entries.filter { it.area == area && it in fichas && (q.isEmpty() || q in sinTildes(nombre(it))) }
        if (ids.isEmpty()) null else area to ids
    }
}

private fun sinTildes(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

class DocenteViewModel(private val sesion: SesionCalculo, private val cargar: () -> Map<MetodoId, Ficha>) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoDocente())
    val estado: StateFlow<EstadoDocente> = _estado
    private var observador: Job? = null

    init {
        viewModelScope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { cargar() } }
            _estado.update { it.copy(cargando = false, fichas = r.getOrDefault(emptyMap()), errorCarga = r.exceptionOrNull()?.message) }
        }
    }

    fun buscar(texto: String) = _estado.update { it.copy(busqueda = texto) }

    /** Fase 20D: abre o cierra un módulo de la lista. */
    fun alternarArea(area: Area) = _estado.update { it.copy(abiertas = if (area in it.abiertas) it.abiertas - area else it.abiertas + area) }

    fun abrir(id: MetodoId) {
        cancelar()
        _estado.update { it.copy(abierta = id, ejecucion = EjecucionEjemplo.Nada, paso = 0) }
    }

    fun cerrar() {
        cancelar()
        _estado.update { it.copy(abierta = null, ejecucion = EjecucionEjemplo.Nada, paso = 0) }
    }

    fun cancelar() {
        observador?.cancel()
        ejecutor.cancelar()
        _estado.update { if (it.ejecucion is EjecucionEjemplo.EnCurso) it.copy(ejecucion = EjecucionEjemplo.Nada) else it }
    }

    /** Ejecuta el ejemplo de la ficha abierta en un contexto PROPIO (las variables del usuario no lo alteran ni se alteran). */
    fun ejecutarEjemplo() {
        val f = _estado.value.abierta?.let { _estado.value.fichas[it] } ?: return
        val ejemplo = f.ejemplo ?: return
        val inicio = System.nanoTime()
        _estado.update { it.copy(ejecucion = EjecucionEjemplo.EnCurso, paso = 0) }
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                try {
                    EjecutorEjemplos.ejecutar(f.metodo, ejemplo, Contexto(), ctx)
                } catch (e: EjemploInvalido) {
                    Resultado.fallo(ErrorNumerico.ParametroInvalido("ejemplo", e.message ?: ""))
                }
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val traza = fin.resultado.traza?.takeIf { it.filas.isNotEmpty() }
            _estado.update {
                if (it.abierta != f.metodo) it
                else it.copy(ejecucion = EjecucionEjemplo.Terminado(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, traza?.let { t -> PasoAPaso(t, f.plantilla) }))
            }
        }
    }

    fun irAPaso(k: Int) = _estado.update { e ->
        val total = (e.ejecucion as? EjecucionEjemplo.Terminado)?.pasos?.total ?: return@update e
        e.copy(paso = k.coerceIn(0, total - 1))
    }

    fun nombreSugerido(): String = sesion.nombreLibre("ej")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }
}
