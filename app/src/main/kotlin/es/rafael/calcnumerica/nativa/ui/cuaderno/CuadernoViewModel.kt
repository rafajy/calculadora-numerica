package es.rafael.calcnumerica.nativa.ui.cuaderno

import es.rafael.calcnumerica.core.plataforma.Volatil
import es.rafael.calcnumerica.core.plataforma.toDouble
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.notebook.CeldaFuente
import es.rafael.calcnumerica.core.notebook.Cuaderno
import es.rafael.calcnumerica.core.notebook.EstadoCelda
import es.rafael.calcnumerica.core.notebook.TipoCelda
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.CeldaGuardada
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Una celda tal como se muestra: su texto y lo que ha dado (`null` si aún no se sabe). */
data class CeldaVista(val id: Long, val tipo: TipoCelda, val texto: String, val estado: EstadoCelda?)

/**
 * [editando]: la celda que se está escribiendo (su texto provisional es [borrador]; el cuaderno no cambia hasta
 * «Aplicar»). [recalculadas]: cuántas celdas calculó el último recálculo (solo las afectadas). [aviso]: un mensaje
 * (límite de celdas). [fallo]: por qué no terminó el último recálculo (cancelado, tiempo).
 */
data class EstadoCuaderno(
    val celdas: List<CeldaVista> = emptyList(),
    val editando: Long? = null,
    val borrador: String = "",
    val enCurso: Boolean = false,
    val recalculadas: Int? = null,
    @StringRes val aviso: Int? = null,
    val fallo: String? = null,
)

/**
 * El cuaderno (SPEC §15) del proyecto abierto. El texto de las celdas se guarda con el proyecto en cada cambio; el
 * cálculo lo hace [Cuaderno] (`:core`) en segundo plano, SIEMPRE en el mismo hilo (un despachador de paralelismo 1:
 * un recálculo nuevo cancela el anterior y espera a que suelte el cuaderno). Lo que el recálculo cancelado no llegó a
 * hacer queda pendiente y lo hace el siguiente.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CuadernoViewModel(
    private val sesion: SesionCalculo = SesionCalculo(),
    despachador: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) : ViewModel() {
    @Volatil
    private var motor = Cuaderno()
    private val ejecutor = EjecutorCalculos(viewModelScope, despachador, alIniciarLargo = { sesion.hacerCopiaDeRecuperacion() })
    private val _estado = MutableStateFlow(EstadoCuaderno())
    val estado: StateFlow<EstadoCuaderno> = _estado
    private var fuentes: List<CeldaFuente> = emptyList()
    private var siguienteId = 1L
    private var ultimoGuardado: List<CeldaGuardada>? = null
    private var observador: Job? = null

    init {
        viewModelScope.launch {
            sesion.esperarCarga()
            // otro proyecto, una importación o unas definiciones del proyecto nuevas: se recalcula (solo lo afectado)
            // (el eco de lo que guarda este mismo ViewModel no cuenta: ese cambio ya lanzó su recálculo)
            var definiciones: Any? = null
            var modo: Any? = null
            combine(sesion.cuaderno, sesion.definiciones, sesion.proyectoActivo) { c, d, p -> Triple(c, d, p.modoAngulo) }.collect { (c, d, m) ->
                val externo = c != ultimoGuardado || d != definiciones || m != modo
                definiciones = d
                modo = m
                if (c != ultimoGuardado) cargar(c)
                if (externo) recalcular()
            }
        }
    }

    private fun cargar(c: List<CeldaGuardada>) {
        fuentes = c.map { CeldaFuente(siguienteId++, it.tipo, it.texto) }
        ultimoGuardado = c
        _estado.update { it.copy(editando = null, borrador = "", aviso = null) }
        publicar()
    }

    private fun vistas(): List<CeldaVista> {
        val estados = motor.estados
        return fuentes.map { CeldaVista(it.id, it.tipo, it.texto, estados[it.id]) }
    }

    private fun publicar() = _estado.update { it.copy(celdas = vistas()) }

    /** Cambia las celdas, las guarda con el proyecto y recalcula lo afectado. */
    private fun aplicarCambio(nuevas: List<CeldaFuente>) {
        fuentes = nuevas
        publicar()
        val guardadas = nuevas.map { CeldaGuardada(it.tipo, it.texto) }
        ultimoGuardado = guardadas
        viewModelScope.launch { sesion.guardarCuaderno(guardadas) }
        recalcular()
    }

    /** Empieza a escribir en la celda [id] (lo que se estuviera escribiendo en otra se aplica). */
    fun editar(id: Long) {
        if (_estado.value.editando == id) return
        aplicar()
        val c = fuentes.firstOrNull { it.id == id } ?: return
        _estado.update { it.copy(editando = id, borrador = c.texto, aviso = null) }
    }

    fun cambiarBorrador(texto: String) = _estado.update { it.copy(borrador = texto) }

    /** Lo escrito pasa a la celda (y se recalcula lo que depende de ella). */
    fun aplicar() {
        val id = _estado.value.editando ?: return
        val texto = _estado.value.borrador
        _estado.update { it.copy(editando = null, borrador = "") }
        val c = fuentes.firstOrNull { it.id == id } ?: return
        if (c.texto != texto) aplicarCambio(fuentes.map { if (it.id == id) it.copy(texto = texto) else it })
    }

    /** Deja de escribir sin cambiar la celda. */
    fun descartarEdicion() = _estado.update { it.copy(editando = null, borrador = "") }

    /** Una celda nueva al final (o justo detrás de [despuesDe]), ya en edición. */
    fun anadir(tipo: TipoCelda, despuesDe: Long? = null) {
        aplicar()
        if (fuentes.size >= Cuaderno.MAX_CELDAS) {
            _estado.update { it.copy(aviso = R.string.cu_limite) }
            return
        }
        val nueva = CeldaFuente(siguienteId++, tipo, "")
        val k = despuesDe?.let { id -> fuentes.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }?.plus(1) ?: fuentes.size
        aplicarCambio(fuentes.toMutableList().also { it.add(k, nueva) })
        _estado.update { it.copy(editando = nueva.id, borrador = "", aviso = null) }
    }

    fun eliminar(id: Long) {
        if (_estado.value.editando == id) descartarEdicion()
        aplicarCambio(fuentes.filter { it.id != id })
        _estado.update { it.copy(aviso = null) }
    }

    /** Sube ([delta] = −1) o baja (+1) la celda; el orden de cálculo no cambia (es el de las dependencias). */
    fun mover(id: Long, delta: Int) {
        aplicar()
        val k = fuentes.indexOfFirst { it.id == id }
        val destino = k + delta
        if (k < 0 || destino !in fuentes.indices) return
        aplicarCambio(fuentes.toMutableList().also { val c = it.removeAt(k); it.add(destino, c) })
    }

    /** Expresión ↔ nota. */
    fun cambiarTipo(id: Long) {
        aplicar()
        aplicarCambio(fuentes.map { if (it.id == id) it.copy(tipo = if (it.tipo == TipoCelda.NOTA) TipoCelda.EXPRESION else TipoCelda.NOTA) else it })
    }

    /** Recalcula TODAS las celdas desde cero (cálculo largo: antes se guarda una copia de recuperación). */
    fun recalcularTodo() {
        aplicar()
        recalcular(desdeCero = true)
    }

    fun cancelar() = ejecutor.cancelar()

    fun nombreSugerido(): String = sesion.nombreLibre("celda")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    private fun recalcular(desdeCero: Boolean = false) {
        val lista = fuentes
        _estado.update { it.copy(enCurso = true, fallo = null) }
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                if (desdeCero) motor = Cuaderno()
                val c = sesion.interprete.contexto
                motor.sincronizar(lista, c.exportarDefiniciones(), c.modoAngulo)
                val hechas = motor.recalcular(ctx)
                Resultado.exito(Valor.Escalar(hechas.size.toDouble()), CriterioParada.MetodoDirecto, MetodoId.CUADERNO)
            },
            LIMITES,
            largo = desdeCero,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val r = fin.resultado
            // todo de una vez: nadie ve el recuento nuevo con los valores viejos
            _estado.update {
                it.copy(
                    celdas = vistas(),
                    enCurso = false,
                    recalculadas = ((r as? Resultado.Exito)?.valor as? Valor.Escalar)?.valor?.toInt(),
                    fallo = (r as? Resultado.Fallo)?.error?.mensaje,
                )
            }
        }
    }

    private companion object {
        /** El recálculo entero (cada celda tiene además los límites por defecto: 30 s y 10⁷ evaluaciones). */
        val LIMITES = Limites(maxEvaluaciones = Long.MAX_VALUE, maxTiempoMs = 600_000L, maxCeldas = Limites.Predeterminados.maxCeldas)
    }
}
