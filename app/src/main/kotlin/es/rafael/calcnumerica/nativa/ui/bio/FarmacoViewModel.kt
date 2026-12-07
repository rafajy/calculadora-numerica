package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.AjustePK
import es.rafael.calcnumerica.core.bio.Farmacocinetica
import es.rafael.calcnumerica.core.bio.ModeloPK
import es.rafael.calcnumerica.core.bio.ParametrosPK
import es.rafael.calcnumerica.core.bio.PautaPK
import es.rafael.calcnumerica.core.bio.SimulacionPK
import es.rafael.calcnumerica.core.bio.ViaPK
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosFarmaco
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

/** Las dos operaciones del módulo «Farmacocinética» (fase 26A). */
val OPERACIONES_FARMACO: List<MetodoId> = listOf(MetodoId.BIO_FARMACO_SIMULACION, MetodoId.BIO_FARMACO_AJUSTE)

/** El nombre de cada vía y de cada modelo. */
val ViaPK.nombreRes: Int get() = when (this) { ViaPK.BOLO -> R.string.pk_via_bolo; ViaPK.INFUSION -> R.string.pk_via_infusion; ViaPK.ORAL -> R.string.pk_via_oral }
val ModeloPK.nombreRes: Int get() = when (this) { ModeloPK.UN_COMPARTIMENTO -> R.string.pk_modelo_uno; ModeloPK.DOS_COMPARTIMENTOS -> R.string.pk_modelo_dos }

/** Para el informe, fuera de este paquete. */
fun nombreViaPK(v: ViaPK): Int = v.nombreRes
fun nombreModeloPK(m: ModeloPK): Int = m.nombreRes

/** Concentraciones de un fármaco oral (ka ≈ 1,2/h, k ≈ 0,15/h, V ≈ 30 L, 200 mg) con un 5 % de ruido. */
private const val DATOS_ORAL = "0.25, 1.44\n0.5, 3.08\n1, 4.29\n1.5, 4.88\n2, 5.11\n3, 4.37\n4, 4.22\n6, 2.84\n8, 2.28\n12, 1.33\n16, 0.693\n24, 0.215"

/** Un bolo de 100 mg en dos compartimentos (k₁₀ 0,3, k₁₂ 0,5, k₂₁ 0,2, V₁ 10 L) con un 4 % de ruido. */
private const val DATOS_BOLO_2C = "0.1, 9.22\n0.25, 8.38\n0.5, 6.97\n1, 4.84\n2, 2.63\n3, 1.72\n4, 1.49\n6, 1.08\n8, 0.883\n12, 0.709\n16, 0.58\n24, 0.346\n36, 0.156"

/** El formulario de «Farmacocinética» (unidades libres pero coherentes: mg, L, h). */
data class EntradaFarmaco(
    val operacion: MetodoId = MetodoId.BIO_FARMACO_SIMULACION,
    val modelo: ModeloPK = ModeloPK.UN_COMPARTIMENTO,
    val via: ViaPK = ViaPK.BOLO,
    val cantidad: String = "500",
    val duracion: String = "1",
    val nDosis: String = "1",
    val intervalo: String = "8",
    val k10: String = "0.2",
    val v: String = "40",
    val k12: String = "0.5",
    val k21: String = "0.2",
    val ka: String = "1.2",
    val f: String = "1",
    val tFinal: String = "24",
    val datos: String = DATOS_ORAL,
    val nivel: String = "95",
)

enum class CampoPK(@StringRes val nombre: Int) {
    CANTIDAD(R.string.pk_campo_cantidad), DURACION(R.string.pk_campo_duracion), N_DOSIS(R.string.pk_campo_n_dosis), INTERVALO(R.string.pk_campo_intervalo),
    K10(R.string.pk_campo_k10), V(R.string.pk_campo_v), K12(R.string.pk_campo_k12), K21(R.string.pk_campo_k21), KA(R.string.pk_campo_ka), F(R.string.pk_campo_f),
    T_FINAL(R.string.pk_campo_t_final), DATOS(R.string.pk_campo_datos), NIVEL(R.string.pk_campo_nivel),
}

/** Los ejemplos: bolo, oral, dosis repetidas, infusión, dos compartimentos, «flip-flop» y dos ajustes. */
enum class EjemploPK(@StringRes val nombre: Int, val entrada: EntradaFarmaco) {
    BOLO(R.string.pk_ej_bolo, EntradaFarmaco()),
    ORAL(R.string.pk_ej_oral, EntradaFarmaco(via = ViaPK.ORAL, cantidad = "200", k10 = "0.15", v = "30", ka = "1.2", f = "0.8")),
    REPETIDAS(R.string.pk_ej_repetidas, EntradaFarmaco(via = ViaPK.ORAL, cantidad = "200", k10 = "0.15", v = "30", ka = "1.2", f = "0.8", nDosis = "10", intervalo = "8", tFinal = "96")),
    INFUSION(R.string.pk_ej_infusion, EntradaFarmaco(via = ViaPK.INFUSION, cantidad = "1000", duracion = "2", nDosis = "4", intervalo = "12", k10 = "0.12", v = "50", tFinal = "60")),
    DOS(R.string.pk_ej_dos, EntradaFarmaco(modelo = ModeloPK.DOS_COMPARTIMENTOS, cantidad = "100", k10 = "0.3", v = "10", k12 = "0.5", k21 = "0.2", tFinal = "36")),
    FLIP_FLOP(R.string.pk_ej_flip_flop, EntradaFarmaco(via = ViaPK.ORAL, cantidad = "200", k10 = "0.3", v = "30", ka = "0.05", tFinal = "96")),
    AJUSTE_ORAL(R.string.pk_ej_ajuste_oral, EntradaFarmaco(operacion = MetodoId.BIO_FARMACO_AJUSTE, via = ViaPK.ORAL, cantidad = "200")),
    AJUSTE_DOS(R.string.pk_ej_ajuste_dos, EntradaFarmaco(operacion = MetodoId.BIO_FARMACO_AJUSTE, modelo = ModeloPK.DOS_COMPARTIMENTOS, cantidad = "100", datos = DATOS_BOLO_2C)),
}

/** Fase 29D: qué muestra cada ejemplo. */
val EjemploPK.queMuestra: Int
    get() = when (this) {
        EjemploPK.BOLO -> R.string.pk_qm_bolo
        EjemploPK.ORAL -> R.string.pk_qm_oral
        EjemploPK.REPETIDAS -> R.string.pk_qm_repetidas
        EjemploPK.INFUSION -> R.string.pk_qm_infusion
        EjemploPK.DOS -> R.string.pk_qm_dos
        EjemploPK.FLIP_FLOP -> R.string.pk_qm_flip_flop
        EjemploPK.AJUSTE_ORAL -> R.string.pk_qm_ajuste_oral
        EjemploPK.AJUSTE_DOS -> R.string.pk_qm_ajuste_dos
    }

class PresentacionPK(val primera: PlotScene?, val segunda: PlotScene?)

sealed interface SalidaPK {
    data object Nada : SalidaPK
    data class ErrorEntrada(val campo: CampoPK, val motivo: Motivo) : SalidaPK
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionPK?, val entrada: EntradaFarmaco? = null) : SalidaPK
}

data class EstadoFarmaco(val entrada: EntradaFarmaco = EntradaFarmaco(), val salida: SalidaPK = SalidaPK.Nada, val enCurso: Boolean = false)

internal class PlanPK(val metodo: MetodoId, private val pauta: PautaPK, private val correr: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = correr(ctx)

    fun presentar(v: ConSalidas): PresentacionPK? = when (v) {
        is SimulacionPK -> PresentacionPK(GraficosFarmaco.curva(v), GraficosFarmaco.curva(v, logaritmica = true))
        is AjustePK -> PresentacionPK(GraficosFarmaco.ajuste(v, pauta, false), GraficosFarmaco.ajuste(v, pauta, true))
        else -> null
    }
}

internal object InterpretePK {
    class Fallo(val campo: CampoPK, val motivo: Motivo)

    private class FalloCampo(val campo: CampoPK, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoPK, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun positivo(campo: CampoPK, texto: String, contexto: Contexto) = numero(campo, texto, contexto).also { if (!(it > 0)) throw FalloCampo(campo, Motivo.Texto("debe ser positivo")) }

    private fun entero(campo: CampoPK, texto: String, rango: IntRange): Int {
        val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, if (texto.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (n !in rango) throw FalloCampo(campo, Motivo.Texto("entre ${rango.first} y ${rango.last}"))
        return n
    }

    private fun datos(texto: String, contexto: Contexto): Pair<DoubleArray, DoubleArray> {
        val t = ArrayList<Double>()
        val c = ArrayList<Double>()
        texto.lines().forEachIndexed { k, bruta ->
            val linea = bruta.substringBefore('#').trim()
            if (linea.isEmpty()) return@forEachIndexed
            val partes = (if (linea.any { it == ',' || it == ';' || it == '\t' }) linea.split(',', ';', '\t') else linea.split(Regex("\\s+"))).map { it.trim() }.filter { it.isNotEmpty() }
            if (partes.size != 2) throw FalloCampo(CampoPK.DATOS, Motivo.Texto("la línea ${k + 1} debe tener dos números (t, C)"))
            t.add(InterpreteRaices.escalar(partes[0], contexto) ?: throw FalloCampo(CampoPK.DATOS, Motivo.Texto("línea ${k + 1}: «${partes[0]}» no es un número")))
            c.add(InterpreteRaices.escalar(partes[1], contexto) ?: throw FalloCampo(CampoPK.DATOS, Motivo.Texto("línea ${k + 1}: «${partes[1]}» no es un número")))
        }
        if (t.isEmpty()) throw FalloCampo(CampoPK.DATOS, Motivo.Falta)
        return t.toDoubleArray() to c.toDoubleArray()
    }

    fun planear(e: EntradaFarmaco, contexto: Contexto): Pair<PlanPK?, Fallo?> = try {
        val cantidad = positivo(CampoPK.CANTIDAD, e.cantidad, contexto)
        val duracion = if (e.via == ViaPK.INFUSION) positivo(CampoPK.DURACION, e.duracion, contexto) else 0.0
        val ajuste = e.operacion == MetodoId.BIO_FARMACO_AJUSTE
        val n = if (ajuste) 1 else entero(CampoPK.N_DOSIS, e.nDosis, 1..Farmacocinetica.MAX_DOSIS)
        val tau = if (n > 1) positivo(CampoPK.INTERVALO, e.intervalo, contexto) else 0.0
        if (n > 1 && e.via == ViaPK.INFUSION && duracion > tau) throw FalloCampo(CampoPK.DURACION, Motivo.Texto("debe ser menor que el intervalo"))
        val pauta = PautaPK(e.via, cantidad, duracion, n, tau)
        val f = numero(CampoPK.F, e.f, contexto).also { if (!(it > 0 && it <= 1)) throw FalloCampo(CampoPK.F, Motivo.Texto("entre 0 y 1")) }
        val plan = if (ajuste) {
            val (t, c) = datos(e.datos, contexto)
            val nivel = numero(CampoPK.NIVEL, e.nivel, contexto).also { if (!(it >= 50 && it < 100)) throw FalloCampo(CampoPK.NIVEL, Motivo.Texto("entre 50 y 99,9 (%)")) } / 100
            PlanPK(e.operacion, pauta) { ctx -> Farmacocinetica.ajustar(e.modelo, pauta, f, t, c, nivel, ctx) }
        } else {
            val dos = e.modelo == ModeloPK.DOS_COMPARTIMENTOS
            val pk = ParametrosPK(
                k10 = positivo(CampoPK.K10, e.k10, contexto), v = positivo(CampoPK.V, e.v, contexto),
                k12 = if (dos) positivo(CampoPK.K12, e.k12, contexto) else 0.0, k21 = if (dos) positivo(CampoPK.K21, e.k21, contexto) else 0.0,
                ka = if (e.via == ViaPK.ORAL) positivo(CampoPK.KA, e.ka, contexto) else null, f = if (e.via == ViaPK.ORAL) f else 1.0,
            )
            val tFinal = positivo(CampoPK.T_FINAL, e.tFinal, contexto)
            PlanPK(e.operacion, pauta) { ctx -> Farmacocinetica.simular(pk, pauta, tFinal, 401, ctx) }
        }
        plan to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Farmacocinética» (fase 26A). */
class FarmacoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoFarmaco())
    val estado: StateFlow<EstadoFarmaco> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaFarmaco) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploPK) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(base: String = "pk"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpretePK.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaPK.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaPK.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionPK?>(null)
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
                it.copy(salida = SalidaPK.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
