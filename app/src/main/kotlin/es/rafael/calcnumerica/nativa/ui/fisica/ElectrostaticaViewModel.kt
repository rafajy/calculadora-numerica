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
import es.rafael.calcnumerica.core.physics.CampoPlano
import es.rafael.calcnumerica.core.physics.Conductor
import es.rafael.calcnumerica.core.physics.Electrostatica
import es.rafael.calcnumerica.core.physics.Fuente
import es.rafael.calcnumerica.core.plot.GraficosElectro
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Vista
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

/** Las tres operaciones del módulo «Electrostática» (fase 26E). */
val OPERACIONES_ELECTROSTATICA: List<MetodoId> = listOf(MetodoId.FIS_ELECTROSTATICA, MetodoId.FIS_MAGNETOSTATICA, MetodoId.FIS_CONDUCTORES)

/** El formulario de «Electrostática»: una fuente o un conductor por línea. */
data class EntradaElectrostatica(
    val operacion: MetodoId = MetodoId.FIS_ELECTROSTATICA,
    /** Cargas puntuales «x, y, q» (C). */
    val cargas: String = "-0.5, 0, 1e-9\n0.5, 0, -1e-9",
    /** Hilos con carga «x, y, λ» (C/m). */
    val hilos: String = "",
    /** Hilos con corriente «x, y, I» (A; positiva saliendo del plano). */
    val corrientes: String = "-0.5, 0, 10\n0.5, 0, -10",
    /** Conductores: «disco cx cy r V» o «rect x1 y1 x2 y2 V». */
    val conductores: String = "rect -1 0.25 1 0.25 1\nrect -1 -0.25 1 -0.25 0",
    val vista: String = "-2, 2, -2, 2",
    val punto: String = "1, 1",
    val circulo: String = "",
    val celdas: String = "160",
    val lineas: String = "12",
)

enum class CampoElec(@StringRes val nombre: Int) {
    CARGAS(R.string.el_campo_cargas), HILOS(R.string.el_campo_hilos), CORRIENTES(R.string.el_campo_corrientes), CONDUCTORES(R.string.el_campo_conductores),
    VISTA(R.string.el_campo_vista), PUNTO(R.string.el_campo_punto), CIRCULO(R.string.el_campo_circulo), CELDAS(R.string.el_campo_celdas), LINEAS(R.string.el_campo_lineas),
}

/** Los ejemplos: el dipolo, la ley de Gauss con hilos, dos corrientes y un condensador. */
enum class EjemploElec(@StringRes val nombre: Int, val entrada: EntradaElectrostatica) {
    DIPOLO(R.string.el_ej_dipolo, EntradaElectrostatica()),
    GAUSS(R.string.el_ej_gauss, EntradaElectrostatica(cargas = "", hilos = "0, 0, 2e-9\n0.6, 0.3, -1e-9\n1.4, -1.2, 3e-9", circulo = "0, 0, 1")),
    CORRIENTES(R.string.el_ej_corrientes, EntradaElectrostatica(operacion = MetodoId.FIS_MAGNETOSTATICA, circulo = "-0.5, 0, 0.6")),
    CONDENSADOR(R.string.el_ej_condensador, EntradaElectrostatica(operacion = MetodoId.FIS_CONDUCTORES, punto = "0, 0")),
    CILINDRO(R.string.el_ej_cilindro, EntradaElectrostatica(operacion = MetodoId.FIS_CONDUCTORES, conductores = "disco 0 0 0.5 1", punto = "1, 0")),
    CUADRUPOLO(R.string.el_ej_cuadrupolo, EntradaElectrostatica(cargas = "-0.5, -0.5, 1e-9\n0.5, 0.5, 1e-9\n-0.5, 0.5, -1e-9\n0.5, -0.5, -1e-9")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploElec.queMuestra: Int
    get() = when (this) {
    EjemploElec.DIPOLO -> R.string.el_qm_dipolo
    EjemploElec.GAUSS -> R.string.el_qm_gauss
    EjemploElec.CORRIENTES -> R.string.el_qm_corrientes
    EjemploElec.CONDENSADOR -> R.string.el_qm_condensador
    EjemploElec.CILINDRO -> R.string.el_qm_cilindro
    EjemploElec.CUADRUPOLO -> R.string.el_qm_cuadrupolo
    }


sealed interface SalidaElec {
    data object Nada : SalidaElec
    data class ErrorEntrada(val campo: CampoElec, val motivo: Motivo) : SalidaElec
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val mapa: PlotScene?, val entrada: EntradaElectrostatica? = null) : SalidaElec
}

data class EstadoElectrostatica(val entrada: EntradaElectrostatica = EntradaElectrostatica(), val salida: SalidaElec = SalidaElec.Nada, val enCurso: Boolean = false)

internal class PlanElec(val metodo: MetodoId, val circulo: DoubleArray?, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)
    fun presentar(v: ConSalidas): PlotScene? = (v as? CampoPlano)?.let { GraficosElectro.mapa(it, circulo) }
}

internal object InterpreteElec {
    class Fallo(val campo: CampoElec, val motivo: Motivo)

    private class FalloCampo(val campo: CampoElec, val motivo: Motivo) : ExcepcionLigera(null)

    /** Una lista de números de una línea (separados por comas, «;» o espacios), cada uno una expresión. */
    private fun numeros(campo: CampoElec, linea: String, contexto: Contexto): DoubleArray {
        val partes = (if (linea.any { it == ',' || it == ';' }) linea.split(',', ';') else linea.trim().split(Regex("\\s+"))).map { it.trim() }.filter { it.isNotEmpty() }
        return DoubleArray(partes.size) { InterpreteRaices.escalar(partes[it], contexto) ?: throw FalloCampo(campo, Motivo.Texto("«${partes[it]}» no es un número")) }
    }

    private fun fuentes(campo: CampoElec, texto: String, contexto: Contexto): List<Fuente> =
        texto.lines().mapIndexedNotNull { k, l ->
            if (l.isBlank() || l.trim().startsWith("#")) return@mapIndexedNotNull null
            val v = numeros(campo, l, contexto)
            if (v.size != 3) throw FalloCampo(campo, Motivo.Texto("línea ${k + 1}: tres números (x, y, valor)"))
            Fuente(v[0], v[1], v[2])
        }

    private fun conductores(texto: String, contexto: Contexto): List<Conductor> =
        texto.lines().mapIndexedNotNull { k, l ->
            val t = l.trim()
            if (t.isEmpty() || t.startsWith("#")) return@mapIndexedNotNull null
            val tipo = t.substringBefore(' ').lowercase()
            val v = numeros(CampoElec.CONDUCTORES, t.substringAfter(' ', ""), contexto)
            when (tipo) {
                "disco" -> if (v.size == 4) Conductor(true, v[0], v[1], v[2], 0.0, v[3]) else throw FalloCampo(CampoElec.CONDUCTORES, Motivo.Texto("línea ${k + 1}: disco cx cy r V"))
                "rect" -> if (v.size == 5) Conductor(false, v[0], v[1], v[2], v[3], v[4]) else throw FalloCampo(CampoElec.CONDUCTORES, Motivo.Texto("línea ${k + 1}: rect x1 y1 x2 y2 V"))
                else -> throw FalloCampo(CampoElec.CONDUCTORES, Motivo.Texto("línea ${k + 1}: empieza por «disco» o «rect»"))
            }
        }

    private fun opcional(campo: CampoElec, texto: String, n: Int, contexto: Contexto): DoubleArray? {
        if (texto.isBlank()) return null
        val v = numeros(campo, texto, contexto)
        if (v.size != n) throw FalloCampo(campo, Motivo.Texto("$n números"))
        return v
    }

    private fun entero(campo: CampoElec, texto: String, rango: IntRange): Int {
        val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (n !in rango) throw FalloCampo(campo, Motivo.Texto("entre ${rango.first} y ${rango.last}"))
        return n
    }

    fun planear(e: EntradaElectrostatica, contexto: Contexto): Pair<PlanElec?, Fallo?> = try {
        val v = opcional(CampoElec.VISTA, e.vista, 4, contexto) ?: throw FalloCampo(CampoElec.VISTA, Motivo.Falta)
        if (!(v[1] > v[0] && v[3] > v[2])) throw FalloCampo(CampoElec.VISTA, Motivo.Texto("x mín, x máx, y mín, y máx con mín < máx"))
        val vista = Vista(v[0], v[1], v[2], v[3])
        val punto = opcional(CampoElec.PUNTO, e.punto, 2, contexto)
        val celdas = entero(CampoElec.CELDAS, e.celdas, 20..400)
        val lineas = entero(CampoElec.LINEAS, e.lineas, 0..64)
        val plan = when (e.operacion) {
            MetodoId.FIS_CONDUCTORES -> {
                val cs = conductores(e.conductores, contexto)
                if (cs.isEmpty()) throw FalloCampo(CampoElec.CONDUCTORES, Motivo.Falta)
                PlanElec(e.operacion, null) { ctx -> Electrostatica.conductores(cs, vista, celdas, lineas, punto, ctx) }
            }
            else -> {
                val circulo = opcional(CampoElec.CIRCULO, e.circulo, 3, contexto)?.also { if (!(it[2] > 0)) throw FalloCampo(CampoElec.CIRCULO, Motivo.Texto("el radio debe ser positivo")) }
                val magnetico = e.operacion == MetodoId.FIS_MAGNETOSTATICA
                val puntuales = if (magnetico) emptyList() else fuentes(CampoElec.CARGAS, e.cargas, contexto)
                val hilos = if (magnetico) fuentes(CampoElec.CORRIENTES, e.corrientes, contexto) else fuentes(CampoElec.HILOS, e.hilos, contexto)
                if (puntuales.isEmpty() && hilos.isEmpty()) throw FalloCampo(if (magnetico) CampoElec.CORRIENTES else CampoElec.CARGAS, Motivo.Falta)
                PlanElec(e.operacion, circulo) { ctx -> Electrostatica.campo(puntuales, hilos, magnetico, vista, celdas, lineas, punto, circulo, ctx) }
            }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Electrostática» (fase 26E). */
class ElectrostaticaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoElectrostatica())
    val estado: StateFlow<EstadoElectrostatica> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaElectrostatica) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploElec) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "campo"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteElec.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaElec.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaElec.Nada, enCurso = true) }
        val mapa = AtomicReference<PlotScene?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) mapa.set(plan.presentar(r.valor))
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaElec.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, mapa.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
