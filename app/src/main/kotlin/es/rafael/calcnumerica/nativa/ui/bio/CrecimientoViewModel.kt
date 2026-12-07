package es.rafael.calcnumerica.nativa.ui.bio

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.bio.ComparacionCrecimiento
import es.rafael.calcnumerica.core.bio.Crecimiento
import es.rafael.calcnumerica.core.bio.Leslie
import es.rafael.calcnumerica.core.bio.ModeloLeslie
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

/** Las operaciones del módulo: simular y ajustar los modelos continuos (24C) y la población por clases de edad de Leslie (26B). */
val OPERACIONES_CRECIMIENTO: List<MetodoId> = listOf(MetodoId.BIO_CRECIMIENTO_SIMULACION, MetodoId.BIO_CRECIMIENTO_AJUSTE, MetodoId.BIO_LESLIE)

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
    /** Leslie (26B): fecundidades por clase, supervivencias de cada clase a la siguiente, o una matriz de proyección (filas por línea o variable). */
    val fecundidades: String = "0, 1.5, 2, 1",
    val supervivencias: String = "0.6, 0.8, 0.5",
    val matrizLeslie: String = "",
    val poblacion: String = "100, 0, 0, 0",
    val generaciones: String = "40",
)

enum class CampoCrec(@StringRes val nombre: Int) {
    MODELOS(R.string.cr_campo_modelos), N0(R.string.cr_campo_n0), TASA(R.string.cr_campo_r), K(R.string.cr_campo_k), NU(R.string.cr_campo_nu),
    T_FINAL(R.string.cr_campo_t_final), PUNTOS(R.string.cr_campo_puntos), DATOS(R.string.cr_campo_datos), VARIABLE(R.string.cr_campo_variable), NIVEL(R.string.cr_campo_nivel),
    FECUNDIDADES(R.string.cr_campo_fecundidades), SUPERVIVENCIAS(R.string.cr_campo_supervivencias), MATRIZ_L(R.string.cr_campo_matriz_l), POBLACION(R.string.cr_campo_poblacion),
    GENERACIONES(R.string.cr_campo_generaciones),
}

/** Los ejemplos: la simulación de la validación (K = 10, r = 2, N₀ = 1), la levadura de Pearl, solo su fase inicial y un declive. */
enum class EjemploCrec(@StringRes val nombre: Int, val entrada: EntradaCrecimiento) {
    SIMULACION(R.string.cr_ej_simulacion, EntradaCrecimiento(richards = true)),
    LEVADURA(R.string.cr_ej_levadura, EntradaCrecimiento(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE, richards = true)),
    FASE_INICIAL(R.string.cr_ej_fase_inicial, EntradaCrecimiento(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE, gompertz = false, datos = DATOS_LEVADURA.lines().take(7).joinToString("\n"))),
    /** 26B: cuatro clases de edad (fecundidades 0; 1,5; 2; 1 y supervivencias 0,6; 0,8; 0,5) desde 100 recién nacidos. */
    LESLIE(R.string.cr_ej_leslie, EntradaCrecimiento(operacion = MetodoId.BIO_LESLIE)),
    /** 26B: la de dos clases del fichero, L = [[1, 2], [0,5, 0]], con λ = (1 + √5)/2. */
    LESLIE_AUREA(R.string.cr_ej_leslie_aurea, EntradaCrecimiento(operacion = MetodoId.BIO_LESLIE, fecundidades = "1, 2", supervivencias = "0.5", poblacion = "10, 0", generaciones = "30")),
    DECLIVE(R.string.cr_ej_declive, EntradaCrecimiento(operacion = MetodoId.BIO_CRECIMIENTO_AJUSTE, logistico = false, gompertz = false, datos = "0, 1000\n1, 742\n2, 548\n3, 410\n4, 301\n5, 222\n6, 165\n7, 122")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploCrec.queMuestra: Int
    get() = when (this) {
    EjemploCrec.SIMULACION -> R.string.cr_qm_simulacion
    EjemploCrec.LEVADURA -> R.string.cr_qm_levadura
    EjemploCrec.FASE_INICIAL -> R.string.cr_qm_fase_inicial
    EjemploCrec.LESLIE -> R.string.cr_qm_leslie
    EjemploCrec.LESLIE_AUREA -> R.string.cr_qm_leslie_aurea
    EjemploCrec.DECLIVE -> R.string.cr_qm_declive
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
    val leslie: Valor.Matriz? = null, val x0: DoubleArray = DoubleArray(0), val generaciones: Int = 1,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.BIO_CRECIMIENTO_AJUSTE -> Crecimiento.ajustar(t, n, modelos, nivel, ctx)
        MetodoId.BIO_LESLIE -> Leslie.analizar(leslie!!, x0, generaciones, ctx)
        else -> Crecimiento.simular(modelos, parametros!!, tFinal, puntos, ctx)
    }

    fun presentar(v: ConSalidas): PresentacionCrec? = when (v) {
        is SimulacionCrecimiento -> PresentacionCrec(GraficosBio.curvas(v), GraficosBio.tasas(v), null)
        is ComparacionCrecimiento -> PresentacionCrec(GraficosBio.ajuste(v), null, GraficosBio.residuos(v, v.mejor))
        is ModeloLeslie -> PresentacionCrec(GraficosBio.proporcionesLeslie(v), GraficosBio.distanciaLeslie(v), null)
        else -> null
    }
}

internal object InterpreteCrec {
    class Fallo(val campo: CampoCrec, val motivo: Motivo)

    private class FalloCampo(val campo: CampoCrec, val motivo: Motivo) : ExcepcionLigera(null)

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

    /** Una lista de números separados por comas, «;», tabuladores o espacios (cada uno puede ser una expresión). */
    private fun lista(campo: CampoCrec, texto: String, contexto: Contexto): DoubleArray {
        val t = texto.trim().removePrefix("[").removeSuffix("]")
        if (t.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val partes = (if (t.any { it == ',' || it == ';' || it == '\t' }) t.split(',', ';', '\t') else t.split(Regex("\\s+"))).map { it.trim() }.filter { it.isNotEmpty() }
        return DoubleArray(partes.size) { InterpreteRaices.escalar(partes[it], contexto) ?: throw FalloCampo(campo, Motivo.Texto("«${partes[it]}» no es un número")) }
    }

    /** La matriz de proyección: el nombre de una variable (matriz) o una fila por línea. */
    private fun matrizLeslie(texto: String, contexto: Contexto, valorDe: (String) -> Valor?): Valor.Matriz {
        val t = texto.trim()
        if (Regex("[A-Za-z_][A-Za-z0-9_]*").matches(t)) {
            return when (val v = valorDe(t)) {
                is Valor.Matriz -> v
                null -> throw FalloCampo(CampoCrec.MATRIZ_L, Motivo.Texto("no hay ninguna variable llamada «$t»"))
                else -> throw FalloCampo(CampoCrec.MATRIZ_L, Motivo.Texto("«$t» no es una matriz"))
            }
        }
        val filas = t.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { lista(CampoCrec.MATRIZ_L, it, contexto) }
        val n = filas.size
        if (filas.any { it.size != n }) throw FalloCampo(CampoCrec.MATRIZ_L, Motivo.Texto("debe ser cuadrada: $n filas de $n números"))
        return Valor.Matriz(n, n, DoubleArray(n * n) { filas[it / n][it % n] })
    }

    private fun planearLeslie(e: EntradaCrecimiento, contexto: Contexto, valorDe: (String) -> Valor?): PlanCrec {
        val l = if (e.matrizLeslie.isNotBlank()) {
            matrizLeslie(e.matrizLeslie, contexto, valorDe)
        } else {
            val f = lista(CampoCrec.FECUNDIDADES, e.fecundidades, contexto)
            val s = lista(CampoCrec.SUPERVIVENCIAS, e.supervivencias, contexto)
            if (s.size != f.size - 1) throw FalloCampo(CampoCrec.SUPERVIVENCIAS, Motivo.Texto("con ${f.size} clases hacen falta ${f.size - 1} supervivencias"))
            when (val r = Leslie.matriz(f, s)) {
                is Resultado.Exito -> r.valor
                is Resultado.Fallo -> throw FalloCampo(if ("superviv" in r.error.mensaje) CampoCrec.SUPERVIVENCIAS else CampoCrec.FECUNDIDADES, Motivo.Texto(r.error.mensaje))
            }
        }
        if (l.filas !in 2..Leslie.MAX_CLASES) throw FalloCampo(if (e.matrizLeslie.isNotBlank()) CampoCrec.MATRIZ_L else CampoCrec.FECUNDIDADES, Motivo.Texto("entre 2 y ${Leslie.MAX_CLASES} clases"))
        val x0 = lista(CampoCrec.POBLACION, e.poblacion, contexto)
        if (x0.size != l.filas) throw FalloCampo(CampoCrec.POBLACION, Motivo.Texto("una por clase: ${l.filas} números"))
        if (x0.any { it < 0 }) throw FalloCampo(CampoCrec.POBLACION, Motivo.Texto("no puede haber poblaciones negativas"))
        val g = e.generaciones.trim().toIntOrNull() ?: throw FalloCampo(CampoCrec.GENERACIONES, if (e.generaciones.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        if (g !in 1..Leslie.MAX_GENERACIONES) throw FalloCampo(CampoCrec.GENERACIONES, Motivo.Texto("entre 1 y ${Leslie.MAX_GENERACIONES}"))
        return PlanCrec(MetodoId.BIO_LESLIE, emptyList(), leslie = l, x0 = x0, generaciones = g)
    }

    fun planear(e: EntradaCrecimiento, contexto: Contexto, valorDe: (String) -> Valor? = { null }): Pair<PlanCrec?, Fallo?> = try {
        if (e.operacion == MetodoId.BIO_LESLIE) planearLeslie(e, contexto, valorDe) to null else planearContinuo(e, contexto, valorDe)
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }

    private fun planearContinuo(e: EntradaCrecimiento, contexto: Contexto, valorDe: (String) -> Valor?): Pair<PlanCrec?, Fallo?> {
        val ms = modelos(e)
        if (ms.isEmpty()) throw FalloCampo(CampoCrec.MODELOS, Motivo.Texto("elija al menos un modelo"))
        return if (e.operacion == MetodoId.BIO_CRECIMIENTO_AJUSTE) {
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
    }
}

/** Módulo «Crecimiento poblacional» (fase 24C). */
class CrecimientoViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCrecimiento())
    val estado: StateFlow<EstadoCrecimiento> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCrecimiento) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploCrec) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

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
