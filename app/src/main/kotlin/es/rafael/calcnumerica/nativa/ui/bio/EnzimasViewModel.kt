package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.AjusteDosis
import es.rafael.calcnumerica.core.bio.AjusteEnzima
import es.rafael.calcnumerica.core.bio.Enzimas
import es.rafael.calcnumerica.core.bio.ModeloEnzima
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosEnzimas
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

/** Las dos operaciones del módulo «Cinética enzimática» (fase 26C). */
val OPERACIONES_ENZIMAS: List<MetodoId> = listOf(MetodoId.BIO_ENZIMA, MetodoId.BIO_DOSIS_RESPUESTA)

/** El nombre de cada modelo enzimático. */
val ModeloEnzima.nombreRes: Int
    get() = when (this) {
        ModeloEnzima.MICHAELIS_MENTEN -> R.string.en_modelo_mm
        ModeloEnzima.COMPETITIVA -> R.string.en_modelo_competitiva
        ModeloEnzima.NO_COMPETITIVA -> R.string.en_modelo_no_competitiva
        ModeloEnzima.ACOMPETITIVA -> R.string.en_modelo_acompetitiva
        ModeloEnzima.HILL -> R.string.en_modelo_hill
    }

/** Velocidades de una enzima frente al sustrato (Km ≈ 3,2; Vmax ≈ 48), con un 3 % de ruido. */
const val DATOS_ENZIMA_MM = "0.5, 6.48\n1, 11.2\n2, 18.7\n4, 27.7\n8, 36\n16, 40.7\n32, 43.7"

/** Una curva dosis-respuesta de un agonista (EC50 ≈ 0,12). */
const val DATOS_DOSIS_EC50 = "0.001, 3.73\n0.003, 6.47\n0.01, 9.27\n0.03, 15.8\n0.1, 44.7\n0.3, 69.9\n1, 86.8\n3, 92.4\n10, 96.6"

/** El formulario de «Cinética enzimática». */
data class EntradaEnzimas(
    val operacion: MetodoId = MetodoId.BIO_ENZIMA,
    val modelo: ModeloEnzima = ModeloEnzima.MICHAELIS_MENTEN,
    /** «S, v» por línea, o «S, I, v» con inhibidor. */
    val datos: String = DATOS_ENZIMA_MM,
    /** «dosis, respuesta» por línea. */
    val dosis: String = DATOS_DOSIS_EC50,
    /** El nivel de los intervalos, en %. */
    val nivel: String = "95",
)

enum class CampoEnz(@StringRes val nombre: Int) { DATOS(R.string.en_campo_datos), DOSIS(R.string.en_campo_dosis), NIVEL(R.string.en_campo_nivel) }

private fun inhibida(tabla: String) = tabla.replace("; ", "\n")

/** Los ejemplos: Michaelis–Menten, el engaño de Lineweaver–Burk, réplicas, las tres inhibiciones, Hill y dos curvas dosis-respuesta. */
enum class EjemploEnz(@StringRes val nombre: Int, val entrada: EntradaEnzimas) {
    MICHAELIS(R.string.en_ej_michaelis, EntradaEnzimas()),
    LINEWEAVER(R.string.en_ej_lineweaver, EntradaEnzimas(datos = "0.2, 0.822\n0.4, 1.52\n0.8, 2.53\n1.6, 3.95\n3.2, 5.59\n6.4, 7.93\n12.8, 8.62")),
    REPLICAS(R.string.en_ej_replicas, EntradaEnzimas(datos = inhibida("0.5, 6.74; 0.5, 6.55; 0.5, 6.5; 1, 11.2; 1, 10.9; 1, 12.8; 2, 18.8; 2, 16.3; 2, 18.6; 4, 25.7; 4, 25.3; 4, 26.2; 8, 34.8; 8, 36.1; 8, 33.9; 16, 39.6; 16, 41.1; 16, 35.3; 32, 40.1; 32, 40.4; 32, 45.9"))),
    COMPETITIVA(R.string.en_ej_competitiva, EntradaEnzimas(modelo = ModeloEnzima.COMPETITIVA, datos = inhibida("1, 0, 4.08; 2, 0, 6.47; 4, 0, 10; 8, 0, 13.3; 16, 0, 16.2; 32, 0, 17.7; 1, 2, 2.48; 2, 2, 4.43; 4, 2, 7.33; 8, 2, 10.1; 16, 2, 13.5; 32, 2, 16.8; 1, 6, 1.44; 2, 6, 2.59; 4, 6, 4.51; 8, 6, 7.59; 16, 6, 10.9; 32, 6, 14.1"))),
    NO_COMPETITIVA(R.string.en_ej_no_competitiva, EntradaEnzimas(modelo = ModeloEnzima.NO_COMPETITIVA, datos = inhibida("1, 0, 4.08; 2, 0, 6.7; 4, 0, 9.76; 8, 0, 13.7; 16, 0, 16.1; 32, 0, 17.8; 1, 2, 2.2; 2, 2, 3.69; 4, 2, 5.61; 8, 2, 7.06; 16, 2, 8.83; 32, 2, 9.63; 1, 6, 1.19; 2, 6, 1.97; 4, 6, 2.94; 8, 6, 3.95; 16, 6, 4.86; 32, 6, 5.43"))),
    ACOMPETITIVA(R.string.en_ej_acompetitiva, EntradaEnzimas(modelo = ModeloEnzima.ACOMPETITIVA, datos = inhibida("1, 0, 4.11; 2, 0, 6.68; 4, 0, 9.66; 8, 0, 13.1; 16, 0, 16.2; 32, 0, 17.5; 1, 2, 3.47; 2, 2, 5.21; 4, 2, 7.22; 8, 2, 8.61; 16, 2, 9.93; 32, 2, 10.3; 1, 6, 2.64; 2, 6, 3.74; 4, 6, 4.58; 8, 6, 5.14; 16, 6, 5.31; 32, 6, 5.62"))),
    HILL(R.string.en_ej_hill, EntradaEnzimas(modelo = ModeloEnzima.HILL, datos = inhibida("5, 0.147; 10, 8.47; 15, 18.6; 20, 31.6; 25, 48.4; 30, 58.9; 40, 75.7; 60, 91.3; 80, 95.3"))),
    EC50(R.string.en_ej_ec50, EntradaEnzimas(operacion = MetodoId.BIO_DOSIS_RESPUESTA)),
    IC50(R.string.en_ej_ic50, EntradaEnzimas(operacion = MetodoId.BIO_DOSIS_RESPUESTA, dosis = inhibida("0.001, 100; 0.003, 99.4; 0.01, 102; 0.03, 97.8; 0.1, 87.5; 0.3, 64; 1, 26.7; 3, 10.8; 10, 8.27"))),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploEnz.queMuestra: Int
    get() = when (this) {
        EjemploEnz.MICHAELIS -> R.string.en_qm_michaelis
        EjemploEnz.LINEWEAVER -> R.string.en_qm_lineweaver
        EjemploEnz.REPLICAS -> R.string.en_qm_replicas
        EjemploEnz.COMPETITIVA -> R.string.en_qm_competitiva
        EjemploEnz.NO_COMPETITIVA -> R.string.en_qm_no_competitiva
        EjemploEnz.ACOMPETITIVA -> R.string.en_qm_acompetitiva
        EjemploEnz.HILL -> R.string.en_qm_hill
        EjemploEnz.EC50 -> R.string.en_qm_ec50
        EjemploEnz.IC50 -> R.string.en_qm_ic50
    }

class PresentacionEnz(val primera: PlotScene?, val segunda: PlotScene?)

sealed interface SalidaEnz {
    data object Nada : SalidaEnz
    data class ErrorEntrada(val campo: CampoEnz, val motivo: Motivo) : SalidaEnz
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionEnz?, val entrada: EntradaEnzimas? = null) : SalidaEnz
}

data class EstadoEnzimas(val entrada: EntradaEnzimas = EntradaEnzimas(), val salida: SalidaEnz = SalidaEnz.Nada, val enCurso: Boolean = false)

internal class PlanEnz(val metodo: MetodoId, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionEnz? = when (v) {
        is AjusteEnzima -> PresentacionEnz(GraficosEnzimas.velocidad(v), GraficosEnzimas.dobleReciproca(v))
        is AjusteDosis -> PresentacionEnz(GraficosEnzimas.dosis(v), null)
        else -> null
    }
}

internal object InterpreteEnz {
    class Fallo(val campo: CampoEnz, val motivo: Motivo)

    private class FalloCampo(val campo: CampoEnz, val motivo: Motivo) : ExcepcionLigera(null)

    /** Las filas de números de [texto] (una por línea; vale «,», «;», tabulador o espacios; «#» comenta), cada una con [columnas] valores. */
    private fun filas(campo: CampoEnz, texto: String, columnas: Int, contexto: Contexto): List<DoubleArray> {
        val filas = ArrayList<DoubleArray>()
        texto.lines().forEachIndexed { k, bruta ->
            val linea = bruta.substringBefore('#').trim()
            if (linea.isEmpty()) return@forEachIndexed
            val partes = (if (linea.any { it == ',' || it == ';' || it == '\t' }) linea.split(',', ';', '\t') else linea.split(Regex("\\s+"))).map { it.trim() }.filter { it.isNotEmpty() }
            if (partes.size != columnas) throw FalloCampo(campo, Motivo.Texto("la línea ${k + 1} debe tener $columnas números y tiene ${partes.size}"))
            filas.add(DoubleArray(columnas) { InterpreteRaices.escalar(partes[it], contexto) ?: throw FalloCampo(campo, Motivo.Texto("línea ${k + 1}: «${partes[it]}» no es un número")) })
        }
        if (filas.isEmpty()) throw FalloCampo(campo, Motivo.Falta)
        if (filas.size > Enzimas.MAX_PUNTOS) throw FalloCampo(campo, Motivo.Texto("como mucho ${Enzimas.MAX_PUNTOS} puntos"))
        return filas
    }

    private fun nivel(texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(CampoEnz.NIVEL, Motivo.Falta)
        val n = InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(CampoEnz.NIVEL, Motivo.NoEsNumero)
        if (!(n >= 50 && n < 100)) throw FalloCampo(CampoEnz.NIVEL, Motivo.Texto("entre 50 y 99,9 (%)"))
        return n / 100
    }

    fun planear(e: EntradaEnzimas, contexto: Contexto): Pair<PlanEnz?, Fallo?> = try {
        val nivel = nivel(e.nivel, contexto)
        val plan = if (e.operacion == MetodoId.BIO_DOSIS_RESPUESTA) {
            val f = filas(CampoEnz.DOSIS, e.dosis, 2, contexto)
            val x = DoubleArray(f.size) { f[it][0] }
            val y = DoubleArray(f.size) { f[it][1] }
            PlanEnz(e.operacion) { ctx -> Enzimas.dosisRespuesta(x, y, nivel, ctx) }
        } else {
            val m = e.modelo
            val f = filas(CampoEnz.DATOS, e.datos, if (m.conInhibidor) 3 else 2, contexto)
            val s = DoubleArray(f.size) { f[it][0] }
            val v = DoubleArray(f.size) { f[it].last() }
            val i = if (m.conInhibidor) DoubleArray(f.size) { f[it][1] } else null
            PlanEnz(e.operacion) { ctx -> Enzimas.ajustar(m, s, v, i, nivel, ctx) }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Cinética enzimática» (fase 26C). */
class EnzimasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoEnzimas())
    val estado: StateFlow<EstadoEnzimas> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaEnzimas) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploEnz) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "enz"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteEnz.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaEnz.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaEnz.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionEnz?>(null)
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
                it.copy(salida = SalidaEnz.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}

/** El nombre del modelo [m] (para el informe, fuera de este paquete). */
fun nombreModeloEnzima(m: ModeloEnzima): Int = m.nombreRes
