package es.rafael.calcnumerica.nativa.ui.grafos

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.graph.ArbolMinimo
import es.rafael.calcnumerica.core.graph.Arista
import es.rafael.calcnumerica.core.graph.CaminosMinimos
import es.rafael.calcnumerica.core.graph.FlujoMaximo
import es.rafael.calcnumerica.core.graph.Grafo
import es.rafael.calcnumerica.core.graph.Grafos
import es.rafael.calcnumerica.core.graph.Markov
import es.rafael.calcnumerica.core.graph.PageRank
import es.rafael.calcnumerica.core.graph.Estacionaria
import es.rafael.calcnumerica.core.plot.GraficosGrafo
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

/** Las operaciones del módulo «Grafos y Markov» (fase 25E). */
enum class OperacionGrafo(@StringRes val nombre: Int, val metodo: MetodoId) {
    DIJKSTRA(R.string.gr_op_dijkstra, MetodoId.GRAFO_DIJKSTRA),
    BELLMAN_FORD(R.string.gr_op_bellman_ford, MetodoId.GRAFO_BELLMAN_FORD),
    ARBOL_MINIMO(R.string.gr_op_arbol, MetodoId.GRAFO_ARBOL_MINIMO),
    FLUJO_MAXIMO(R.string.gr_op_flujo, MetodoId.GRAFO_FLUJO_MAXIMO),
    COMPONENTES(R.string.gr_op_componentes, MetodoId.GRAFO_COMPONENTES),
    PAGERANK(R.string.gr_op_pagerank, MetodoId.GRAFO_PAGERANK),
    LAPLACIANO(R.string.gr_op_laplaciano, MetodoId.GRAFO_LAPLACIANO),
    MARKOV_PASOS(R.string.gr_op_markov_pasos, MetodoId.MARKOV_PASOS),
    MARKOV_ESTACIONARIA(R.string.gr_op_markov_estacionaria, MetodoId.MARKOV_ESTACIONARIA),
    MARKOV_CLASIFICACION(R.string.gr_op_markov_clasificacion, MetodoId.MARKOV_CLASIFICACION),
    MARKOV_ABSORCION(R.string.gr_op_markov_absorcion, MetodoId.MARKOV_ABSORCION);

    val esMarkov get() = metodo.name.startsWith("MARKOV")
    val usaOrigen get() = this == DIJKSTRA || this == BELLMAN_FORD || this == FLUJO_MAXIMO
    val usaDestino get() = this == DIJKSTRA || this == BELLMAN_FORD || this == FLUJO_MAXIMO
}

val OPERACIONES_GRAFOS: List<MetodoId> = OperacionGrafo.entries.map { it.metodo }

/**
 * El formulario: las aristas, una por línea, «A B peso» (los nodos son nombres; sin peso vale 1) y si es dirigido; para Markov, la matriz P (una
 * fila por línea), la distribución inicial y los pasos.
 */
data class EntradaGrafo(
    val operacion: OperacionGrafo = OperacionGrafo.DIJKSTRA,
    val aristas: String = "s t 10\ns y 5\nt x 1\nt y 2\nx z 4\ny t 3\ny x 9\ny z 2\nz s 7\nz x 6",
    val dirigido: Boolean = true,
    val origen: String = "s",
    val destino: String = "x",
    val matriz: String = "0.7 0.3\n0.1 0.9",
    val inicial: String = "1 0",
    val pasos: String = "10",
)

enum class CampoGrafo(@StringRes val nombre: Int) {
    ARISTAS(R.string.gr_aristas), ORIGEN(R.string.gr_origen), DESTINO(R.string.gr_destino), MATRIZ(R.string.gr_matriz), INICIAL(R.string.gr_inicial), PASOS(R.string.gr_pasos),
}

/** Los ejemplos del plan. */
enum class EjemploGrafo(@StringRes val nombre: Int, val entrada: EntradaGrafo) {
    DIJKSTRA(R.string.gr_ej_dijkstra, EntradaGrafo()),
    CICLO_NEGATIVO(R.string.gr_ej_ciclo_negativo, EntradaGrafo(operacion = OperacionGrafo.BELLMAN_FORD, aristas = "a b 1\nb c -1\nc d -1\nd b 1", origen = "a", destino = "d")),
    ARBOL(R.string.gr_ej_arbol, EntradaGrafo(operacion = OperacionGrafo.ARBOL_MINIMO, dirigido = false, aristas = "a b 4\na h 8\nb c 8\nb h 11\nc d 7\nc i 2\nc f 4\nd e 9\nd f 14\ne f 10\nf g 2\ng h 1\ng i 6\nh i 7")),
    FLUJO(R.string.gr_ej_flujo, EntradaGrafo(operacion = OperacionGrafo.FLUJO_MAXIMO, aristas = "s v1 16\ns v2 13\nv1 v3 12\nv2 v1 4\nv2 v4 14\nv3 v2 9\nv3 t 20\nv4 v3 7\nv4 t 4", origen = "s", destino = "t")),
    PAGERANK(R.string.gr_ej_pagerank, EntradaGrafo(operacion = OperacionGrafo.PAGERANK, aristas = "A B\nB C\nC A\nD C")),
    DOS_ESTADOS(R.string.gr_ej_dos_estados, EntradaGrafo(operacion = OperacionGrafo.MARKOV_ESTACIONARIA)),
    RUINA(R.string.gr_ej_ruina, EntradaGrafo(operacion = OperacionGrafo.MARKOV_ABSORCION, matriz = "1 0 0 0 0 0\n0.5 0 0.5 0 0 0\n0 0.5 0 0.5 0 0\n0 0 0.5 0 0.5 0\n0 0 0 0.5 0 0.5\n0 0 0 0 0 1")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploGrafo.queMuestra: Int
    get() = when (this) {
    EjemploGrafo.DIJKSTRA -> R.string.gr_qm_dijkstra
    EjemploGrafo.CICLO_NEGATIVO -> R.string.gr_qm_ciclo_negativo
    EjemploGrafo.ARBOL -> R.string.gr_qm_arbol
    EjemploGrafo.FLUJO -> R.string.gr_qm_flujo
    EjemploGrafo.PAGERANK -> R.string.gr_qm_pagerank
    EjemploGrafo.DOS_ESTADOS -> R.string.gr_qm_dos_estados
    EjemploGrafo.RUINA -> R.string.gr_qm_ruina
    }


sealed interface SalidaGrafo {
    data object Nada : SalidaGrafo
    data class ErrorEntrada(val campo: CampoGrafo, val motivo: Motivo) : SalidaGrafo
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val dibujo: PlotScene?, val nombres: List<String>, val entrada: EntradaGrafo? = null) : SalidaGrafo
}

data class EstadoGrafo(val entrada: EntradaGrafo = EntradaGrafo(), val salida: SalidaGrafo = SalidaGrafo.Nada, val enCurso: Boolean = false)

internal class PlanGrafo(val metodo: MetodoId, val nombres: List<String>, private val calculo: () -> Resultado<ConSalidas>, private val dibujo: (ConSalidas) -> PlotScene) {
    fun ejecutar(): Resultado<ConSalidas> = calculo()
    fun dibujar(v: ConSalidas) = dibujo(v)
}

internal object InterpreteGrafo {
    class Fallo(val campo: CampoGrafo, val motivo: Motivo)

    private class FalloCampo(val campo: CampoGrafo, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numeros(campo: CampoGrafo, linea: String, contexto: Contexto): DoubleArray =
        linea.trim().split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: throw FalloCampo(campo, Motivo.Texto("«$it» no es un número")) }.toDoubleArray()

    /** El grafo de las aristas escritas y los nombres de sus nodos (en orden de aparición). */
    private fun grafo(e: EntradaGrafo, contexto: Contexto): Pair<Grafo, List<String>> {
        val lineas = e.aristas.lines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        if (lineas.isEmpty()) throw FalloCampo(CampoGrafo.ARISTAS, Motivo.Falta)
        val nombres = ArrayList<String>()
        val indice = HashMap<String, Int>()
        fun nodo(t: String) = indice.getOrPut(t) { nombres.add(t); nombres.size - 1 }
        val aristas = lineas.mapIndexed { i, l ->
            val t = l.split(Regex("\\s+"))
            if (t.size !in 1..3) throw FalloCampo(CampoGrafo.ARISTAS, Motivo.Texto("línea ${i + 1}: «origen destino [peso]»"))
            if (t.size == 1) { nodo(t[0]); null } // un nodo suelto
            else {
                val w = if (t.size == 3) InterpreteRaices.escalar(t[2], contexto) ?: throw FalloCampo(CampoGrafo.ARISTAS, Motivo.Texto("línea ${i + 1}: «${t[2]}» no es un número")) else 1.0
                Arista(nodo(t[0]), nodo(t[1]), w)
            }
        }.filterNotNull()
        if (nombres.size > Grafos.MAX_NODOS) throw FalloCampo(CampoGrafo.ARISTAS, Motivo.Texto("como mucho ${Grafos.MAX_NODOS} nodos"))
        return Grafo(nombres.size, aristas, e.dirigido) to nombres
    }

    private fun nodo(campo: CampoGrafo, texto: String, nombres: List<String>): Int {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val i = nombres.indexOf(texto.trim())
        if (i < 0) throw FalloCampo(campo, Motivo.Texto("«${texto.trim()}» no es un nodo del grafo"))
        return i
    }

    private fun matriz(e: EntradaGrafo, contexto: Contexto): Array<DoubleArray> {
        val filas = e.matriz.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (filas.isEmpty()) throw FalloCampo(CampoGrafo.MATRIZ, Motivo.Falta)
        return filas.map { numeros(CampoGrafo.MATRIZ, it, contexto) }.toTypedArray()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <V : ConSalidas> r(x: Resultado<V>): Resultado<ConSalidas> = x as Resultado<ConSalidas>

    fun planear(e: EntradaGrafo, contexto: Contexto): Pair<PlanGrafo?, Fallo?> = try {
        val op = e.operacion
        val plan = if (op.esMarkov) {
            val p = matriz(e, contexto)
            val nombres = p.indices.map { "${it + 1}" }
            val g = Grafo(p.size, p.indices.flatMap { i -> p[i].indices.filter { j -> p[i][j] > 0 }.map { j -> Arista(i, j, p[i][j]) } }, dirigido = true)
            val pi0 = if (op == OperacionGrafo.MARKOV_PASOS) {
                if (e.inicial.isBlank()) throw FalloCampo(CampoGrafo.INICIAL, Motivo.Falta)
                numeros(CampoGrafo.INICIAL, e.inicial, contexto)
            } else null
            val npasos = if (op == OperacionGrafo.MARKOV_PASOS) e.pasos.trim().toIntOrNull() ?: throw FalloCampo(CampoGrafo.PASOS, if (e.pasos.isBlank()) Motivo.Falta else Motivo.NoEsEntero) else 0
            val calculo: () -> Resultado<ConSalidas> = {
                when (op) {
                    OperacionGrafo.MARKOV_PASOS -> r(Markov.pasos(p, pi0!!, npasos))
                    OperacionGrafo.MARKOV_ESTACIONARIA -> r(Markov.estacionaria(p))
                    OperacionGrafo.MARKOV_CLASIFICACION -> r(Markov.clasificar(p))
                    else -> r(Markov.absorcion(p))
                }
            }
            PlanGrafo(op.metodo, nombres, calculo) { v ->
                val valores = (v as? Estacionaria)?.pi ?: (v as? es.rafael.calcnumerica.core.graph.PasosMarkov)?.distribucion
                GraficosGrafo.dibujo(g, nombres, valores = valores)
            }
        } else {
            val (g, nombres) = grafo(e, contexto)
            val s = if (op.usaOrigen) nodo(CampoGrafo.ORIGEN, e.origen, nombres) else 0
            val t = if (op.usaDestino) nodo(CampoGrafo.DESTINO, e.destino, nombres) else 0
            val calculo: () -> Resultado<ConSalidas> = {
                when (op) {
                    OperacionGrafo.DIJKSTRA -> r(Grafos.dijkstra(g, s))
                    OperacionGrafo.BELLMAN_FORD -> r(Grafos.bellmanFord(g, s))
                    OperacionGrafo.ARBOL_MINIMO -> r(Grafos.arbolMinimo(g))
                    OperacionGrafo.FLUJO_MAXIMO -> r(Grafos.flujoMaximo(g, s, t))
                    OperacionGrafo.COMPONENTES -> r(Grafos.componentes(g))
                    OperacionGrafo.PAGERANK -> r(Grafos.pageRank(g))
                    else -> r(Grafos.laplaciano(g))
                }
            }
            PlanGrafo(op.metodo, nombres, calculo) { v ->
                when (v) {
                    is CaminosMinimos -> {
                        // el camino al destino resaltado
                        val camino = v.camino(t)
                        val resaltadas = camino?.drop(1)?.map { v.aristaPrevia[it] }?.toSet().orEmpty()
                        GraficosGrafo.dibujo(g, nombres, resaltadas, v.distancias, camino?.toSet().orEmpty())
                    }
                    is ArbolMinimo -> GraficosGrafo.dibujo(g, nombres, v.aristas.toSet())
                    is FlujoMaximo -> GraficosGrafo.dibujo(g, nombres, v.corte.toSet(), null, v.ladoFuente)
                    is PageRank -> GraficosGrafo.dibujo(g, nombres, valores = v.rangos)
                    else -> GraficosGrafo.dibujo(g, nombres)
                }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Grafos y Markov» (fase 25E, nivel Intermedio). */
class GrafosViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoGrafo())
    val estado: StateFlow<EstadoGrafo> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaGrafo) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploGrafo) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("g")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteGrafo.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaGrafo.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaGrafo.Nada, enCurso = true) }
        val dibujo = AtomicReference<PlotScene?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { _ ->
                val r = plan.ejecutar()
                if (r is Resultado.Exito) dibujo.set(plan.dibujar(r.valor))
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaGrafo.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, dibujo.get().takeIf { fin.resultado is Resultado.Exito }, plan.nombres, entrada), enCurso = false)
            }
        }
    }
}
