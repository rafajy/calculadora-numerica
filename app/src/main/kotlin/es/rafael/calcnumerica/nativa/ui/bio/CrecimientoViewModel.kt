package es.rafael.calcnumerica.nativa.ui.bio

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.ComparacionCrecimiento
import es.rafael.calcnumerica.core.bio.Crecimiento
import es.rafael.calcnumerica.core.bio.ModeloCrecimiento
import es.rafael.calcnumerica.core.bio.ParametrosCrecimiento
import es.rafael.calcnumerica.core.bio.SimulacionCrecimiento
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosBio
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

/** Las dos operaciones del módulo. */
val OPERACIONES_CRECIMIENTO: List<MetodoId> = listOf(MetodoId.BIO_CRECIMIENTO_SIMULACION, MetodoId.BIO_CRECIMIENTO_AJUSTE)

/** Los datos de levadura de Carlson (1913) que ajustó Pearl (1927): biomasa frente a horas. */
internal const val DATOS_LEVADURA = "0, 9.6\n1, 18.3\n2, 29.0\n3, 47.2\n4, 71.1\n5, 119.1\n6, 174.6\n7, 257.3\n8, 350.7\n9, 441.0\n10, 513.3\n11, 559.7\n12, 594.8\n13, 629.4\n14, 640.8\n15, 651.1\n16, 655.9\n17, 659.6\n18, 661.8"

/** El formulario de «Crecimiento poblacional» (fase 24C). */
data class EntradaCrecimiento(
    val operacion: MetodoId = MetodoId.BIO_CRECIMIENTO_SIMULACION,
    val exponencial: Boolean = true,
    val logistico: Boolean = true,
    val gompertz: Boolean = true,
    val richards: Boolean = false,
    val n0: String = "1",
    val r: String = "2",
    val k: String = "10",
    val nu: String = "0.5",
    val tFinal: String = "5",
    val puntos: String = "201",
    /** Ajuste: los datos «t, N» por línea, o el nombre de una variable (tabla, matriz o función tabulada). */
    val datos: String = DATOS_LEVADURA,
    val variable: String = "",
    val nivel: String = "95",
)

enum class CampoCrec(@StringRes val nombre: Int) {
    MODELOS(R.string.cr_campo_modelos), N0(R.string.cr_campo_n0), TASA(R.string.cr_campo_r), K(R.string.cr_campo_k), NU(R.string.cr_campo_nu),
    T_FINAL(R.string.cr_campo_t_final), PUNTOS(R.string.cr_campo_puntos), DATOS(R.string.cr_campo_datos), VARIABLE(R.string.cr_campo_variable), NIVEL(R.string.cr_campo_nivel),
}

/** Los ejemplos: la simulación de la validación (K = 10, r = 2, N₀ = 1), la levadura de Pearl, solo su fase inicial y un declive. */
enum class EjemploCrec(@StringRes val nombre: Int, val entrada: EntradaCrecimiento) {
    SIMULACION(R.string.cr_ej_simulacion, EntradaCrecimiento(richards = true)),
    LEVADURA(R.string.cr_ej_levadura, EntradaCrecimiento(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE, richards = true)),
    FASE_INICIAL(R.string.cr_ej_fase_inicial, EntradaCrecimiento(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE, gompertz = false, datos = DATOS_LEVADURA.lines().take(7).joinToString("\n"))),
    DECLIVE(R.string.cr_ej_declive, EntradaCrecimiento(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE, logistico = false, gompertz = false, datos = "0, 1000\n1, 742\n2, 548\n3, 410\n4, 301\n5, 222\n6, 165\n7, 122")),
}

/** Lo preparado en segundo plano: las escenas. */
class PresentacionCrec(val curvas: PlotScene, val segunda: PlotScene?, val residuos: PlotScene?)

sealed interface SalidaCrec {
    data object Nada : SalidaCrec
    data class ErrorEntrada(val campo: CampoCrec, val motivo: Motivo) : SalidaCrec
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionCrec?, val entrada: EntradaCrecimiento? = null) : SalidaCrec
}

data class EstadoCrecimiento(val entrada: EntradaCrecimiento = EntradaCrecimiento(), val salida: SalidaCrec = SalidaCrec.Nada, val enCurso: Boolean = false)

internal class PlanCrec(
    val metodo: MetodoId, val modelos: List<ModeloCrecimiento>, val parametros: ParametrosCrecimiento? = null, val tFinal: Double = 1.0, val puntos: Int = 2,
    val t: DoubleArray = DoubleArray(0), val n: DoubleArray = DoubleArray(0), val nivel: Double = 0.95,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.BIO_CRECIMIENTO_AJUSTE -> Crecimiento.ajustar(t, n, modelos, nivel, ctx)
        else -> Crecimiento.simular(modelos, parametros!!, tFinal, puntos, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionCrec? = when (v) {
        is SimulacionCrecimiento -> PresentacionCrec(GraficosBio.curvas(v), GraficosBio.tasas(v), null)
        is ComparacionCrecimiento -> PresentacionCrec(GraficosBio.ajuste(v), null, GraficosBio.residuos(v, v.mejor))
        else -> null
    }
}

internal object InterpreteCrec {
    class Fallo(val campo: CampoCrec, val motivo: Motivo)

    private class FalloCampo(val campo: CampoCrec, val motivo: Motivo) : RuntimeException(null, null, false, false)

    private fun numero(campo: CampoCrec, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    fun modelos(e: EntradaCrecimiento): List<ModeloCrecimiento> = listOfNotNull(
        ModeloCrecimiento.EXPONENCIAL.takeIf { e.exponencial }, ModeloCrecimiento.LOGISTICO.takeIf { e.logistico },
        ModeloCrecimiento.GOMPERTZ.takeIf { e.gompertz }, ModeloCrecimiento.RICHARDS.takeIf { e.richards },
    )

    /** Los datos «t, N» escritos (una pareja por línea; vale «;», «,», tabulador o espacios) o los de una variable. */
    private fun datos(e: EntradaCrecimiento, contexto: Contexto, valorDe: (String) -> Valor?): List<DoubleArray> {
        val n = e.variable.trim()
        if (n.isNotEmpty()) {
            val v = valorDe(n) ?: throw FalloCampo(CampoCrec.VARIABLE, Motivo.Texto("no hay ninguna variable llamada «$n» (importa los datos con «Importar CSV»)"))
            return when (v) {
                is Valor.FuncionTabulada -> { val xs = v.xs(); val ys = v.ys(); List(xs.size) { doubleArrayOf(xs[it], ys[it]) } }
                is Valor.Tabla -> if (v.columnas.size < 2) throw FalloCampo(CampoCrec.VARIABLE, Motivo.Texto("necesita dos columnas (t, N)")) else List(v.numFilas) { doubleArrayOf(v[it, 0], v[it, 1]) }
                is Valor.Matriz -> if (v.columnas < 2) throw FalloCampo(CampoCrec.VARIABLE, Motivo.Texto("necesita dos columnas (t, N)")) else List(v.filas) { doubleArrayOf(v[it, 0], v[it, 1]) }
                else -> throw FalloCampo(CampoCrec.VARIABLE, Motivo.Texto("«$n» no es una tabla de datos"))
            }
        }
        val filas = ArrayList<DoubleArray>()
        e.datos.lines().forEachIndexed { k, bruta ->
            val linea = bruta.trim()
            if (linea.isEmpty() || linea.startsWith("#")) return@forEachIndexed
            val partes = (if (linea.any { it == ',' || it == ';' || it == '\t' }) linea.split(',', ';', '\t') else linea.split(Regex("\\s+"))).map { it.trim() }.filter { it.isNotEmpty() }
            if (partes.size != 2) throw FalloCampo(CampoCrec.DATOS, Motivo.Texto("línea ${k + 1}: se esperaban dos valores (t, N)"))
            filas.add(DoubleArray(2) { j -> InterpreteRaices.escalar(partes[j], contexto) ?: throw FalloCampo(CampoCrec.DATOS, Motivo.Texto("línea ${k + 1}: «${partes[j]}» no es un número")) })
        }
        if (filas.isEmpty()) throw FalloCampo(CampoCrec.DATOS, Motivo.Falta)
        return filas
    }

    fun planear(e: EntradaCrecimiento, contexto: Contexto, valorDe: (String) -> Valor? = { null }): Pair<PlanCrec?, Fallo?> = try {
        val ms = modelos(e)
        if (ms.isEmpty()) throw FalloCampo(CampoCrec.MODELOS, Motivo.Texto("elija al menos un modelo"))
        if (e.operacion == MetodoId.BIO_CRECIMIENTO_AJUSTE) {
            val filas = datos(e, contexto, valorDe)
            if (filas.size < 3) throw FalloCampo(if (e.variable.isBlank()) CampoCrec.DATOS else CampoCrec.VARIABLE, Motivo.Texto("hacen falta al menos 3 puntos"))
            val nivel = numero(CampoCrec.NIVEL, e.nivel, contexto).let { if (it > 1) it / 100 else it }
            if (!(nivel > 0 && nivel < 1)) throw FalloCampo(CampoCrec.NIVEL, Motivo.Texto("entre 0 y 100 %"))
            PlanCrec(e.operacion, ms, t = DoubleArray(filas.size) { filas[it][0] }, n = DoubleArray(filas.size) { filas[it][1] }, nivel = nivel) to null
        } else {
            val n0 = numero(CampoCrec.N0, e.n0, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCrec.N0, Motivo.Texto("debe ser positiva")) }
            val r = numero(CampoCrec.TASA, e.r, contexto)
            val satura = ms.any { it != ModeloCrecimiento.EXPONENCIAL }
            if (satura && !(r > 0)) throw FalloCampo(CampoCrec.TASA, Motivo.Texto("debe ser positiva en los modelos con capacidad de carga"))
            val k = if (satura) numero(CampoCrec.K, e.k, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCrec.K, Motivo.Texto("debe ser positiva")) } else null
            val nu = if (ModeloCrecimiento.RICHARDS in ms) numero(CampoCrec.NU, e.nu, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCrec.NU, Motivo.Texto("debe ser positiva")) } else null
            val tf = numero(CampoCrec.T_FINAL, e.tFinal, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCrec.T_FINAL, Motivo.Texto("debe ser positivo")) }
            val p = e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoCrec.PUNTOS, if (e.puntos.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
            if (p !in 2..Crecimiento.MAX_PUNTOS) throw FalloCampo(CampoCrec.PUNTOS, Motivo.Texto("entre 2 y ${Crecimiento.MAX_PUNTOS}"))
            PlanCrec(e.operacion, ms, ParametrosCrecimiento(n0, r, k, nu), tf, p) to null
        }
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Crecimiento poblacional» (fase 24C). */
class CrecimientoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCrecimiento())
    val estado: StateFlow<EstadoCrecimiento> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCrecimiento) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploCrec) = cambiar(ej.entrada)

    fun nombreSugerido(base: String = "crec"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Lo importado de un CSV se guarda como variable y pasa a ser la fuente de los datos. */
    fun guardarDatosImportados(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch {
            val error = sesion.guardarComoVariable(nombre, valor)
            if (error == null) cambiar(_estado.value.entrada.copy(variable = nombre.trim()))
            alTerminar(error)
        }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteCrec.planear(entrada, sesion.interprete.contexto, sesion.interprete::valorDe)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCrec.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCrec.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionCrec?>(null)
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
                it.copy(salida = SalidaCrec.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
