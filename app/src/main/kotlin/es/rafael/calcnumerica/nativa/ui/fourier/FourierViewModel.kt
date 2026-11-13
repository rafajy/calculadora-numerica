package es.rafael.calcnumerica.nativa.ui.fourier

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
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.plot.GraficosSenal
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.signal.Espectro
import es.rafael.calcnumerica.core.signal.Espectros
import es.rafael.calcnumerica.core.signal.Filtros
import es.rafael.calcnumerica.core.signal.Muestreo
import es.rafael.calcnumerica.core.signal.SenalFiltrada
import es.rafael.calcnumerica.core.signal.TipoFiltro
import es.rafael.calcnumerica.core.signal.TransformadaDiscreta
import es.rafael.calcnumerica.core.signal.Ventana
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.LecturaDatos
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Las tres operaciones del módulo Fourier y señales (fase 17F). */
enum class OperacionFourier(val metodo: MetodoId) { ESPECTRO(MetodoId.SENAL_ESPECTRO), FILTRO(MetodoId.SENAL_FILTRO), DFT(MetodoId.SENAL_DFT) }

/** De dónde salen las muestras. */
enum class FuenteSenal { FUNCION, DATOS }

enum class CampoFourier(@StringRes val nombre: Int) {
    FUNCION(R.string.fo_campo_funcion), T0(R.string.fo_campo_t0), FS(R.string.fo_campo_fs), N(R.string.fo_campo_n), DATOS(R.string.fo_campo_datos),
    FS_DATOS(R.string.fo_campo_fs), F1(R.string.fo_campo_f1), F2(R.string.fo_campo_f2),
}

data class EntradaFourier(
    val operacion: OperacionFourier = OperacionFourier.ESPECTRO,
    val fuente: FuenteSenal = FuenteSenal.FUNCION,
    /** La señal como función de t. */
    val funcion: String = "sin(2*pi*5*t)",
    val t0: String = "0",
    val fs: String = "100",
    val n: String = "200",
    /** Una lista, un vector o una variable (tabla o matriz de dos columnas t, y: entonces fs puede salir de los tiempos). */
    val datos: String = "",
    /** fs de los datos; vacía = la de la columna de tiempos. */
    val fsDatos: String = "",
    val ventana: Ventana = Ventana.HANN,
    val tipoFiltro: TipoFiltro = TipoFiltro.PASO_BAJO,
    val f1: String = "10",
    val f2: String = "",
)

data class GraficoFourier(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

/** Un pico del espectro (un máximo local de la amplitud). */
class PicoEspectro(val f: Double, val amplitud: Double, val fase: Double)

sealed interface SalidaFourier {
    data object Nada : SalidaFourier
    data class ErrorEntrada(val campo: CampoFourier, val motivo: Motivo) : SalidaFourier
    data class Terminada(
        val operacion: OperacionFourier, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoFourier>,
        val picos: List<PicoEspectro>, val entrada: EntradaFourier? = null,
    ) : SalidaFourier
}

data class EstadoFourier(val entrada: EntradaFourier = EntradaFourier(), val salida: SalidaFourier = SalidaFourier.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído: las muestras [y] (datos) o la función [f] con [n] muestras. */
class PlanFourier(
    val operacion: OperacionFourier, val y: DoubleArray?, val f: ((Double) -> Double)?, val n: Int, val t0: Double, val fs: Double,
    val ventana: Ventana, val tipo: TipoFiltro, val f1: Double, val f2: Double?,
) {
    /** Las muestras usadas en el último cálculo (para las gráficas). */
    @Volatile var muestras: DoubleArray? = y
        private set

    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> {
        val datos = y ?: when (val m = Muestreo.funcion(f!!, t0, fs, n, ctx)) {
            is Resultado.Fallo -> return m
            is Resultado.Exito -> m.valor.y
        }
        muestras = datos
        return when (operacion) {
            OperacionFourier.ESPECTRO -> Espectros.calcular(datos, fs, ventana, ctx)
            OperacionFourier.FILTRO -> Filtros.filtrar(datos, fs, tipo, f1, f2, t0, ctx)
            OperacionFourier.DFT -> Espectros.dft(datos, ctx)
        }
    }
}

/** Lee el formulario de Fourier. */
object InterpreteFourier {
    class Fallo(val campo: CampoFourier, val motivo: Motivo)

    private class FalloCampo(val campo: CampoFourier, val motivo: Motivo) : Exception()

    private val NOMBRE = Regex("[A-Za-z_][A-Za-z0-9_]*")

    fun planear(e: EntradaFourier, interprete: Interprete): Pair<PlanFourier?, Fallo?> {
        val contexto = interprete.contexto
        try {
            fun numero(campo: CampoFourier, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun positivo(campo: CampoFourier, texto: String): Double = numero(campo, texto).also { if (!(it > 0)) throw FalloCampo(campo, Motivo.Texto("debe ser positiva")) }
            var y: DoubleArray? = null
            var f: ((Double) -> Double)? = null
            var n = 0
            var t0 = 0.0
            val fs: Double
            when (e.fuente) {
                FuenteSenal.FUNCION -> {
                    if (e.funcion.isBlank()) throw FalloCampo(CampoFourier.FUNCION, Motivo.Falta)
                    val fr = when (val r = CompiladorReal.compilar(e.funcion, listOf("t"), contexto)) {
                        is Analizado.Error -> throw FalloCampo(CampoFourier.FUNCION, Motivo.Texto(r.error.mensaje))
                        is Analizado.Ok -> r.valor
                    }
                    f = { t: Double -> fr.evaluar(doubleArrayOf(t)) }
                    t0 = numero(CampoFourier.T0, e.t0)
                    fs = positivo(CampoFourier.FS, e.fs)
                    val nv = numero(CampoFourier.N, e.n)
                    if (nv != kotlin.math.floor(nv)) throw FalloCampo(CampoFourier.N, Motivo.NoEsEntero)
                    if (nv < 2 || nv > Muestreo.MAX_MUESTRAS) throw FalloCampo(CampoFourier.N, Motivo.Texto("debe estar entre 2 y ${Muestreo.MAX_MUESTRAS}"))
                    n = nv.toInt()
                }
                FuenteSenal.DATOS -> {
                    if (e.datos.isBlank()) throw FalloCampo(CampoFourier.DATOS, Motivo.Falta)
                    // una tabla o una matriz de dos columnas son (t, y)
                    val columnas = if (NOMBRE.matches(e.datos.trim()) || e.datos.trim().startsWith("[")) {
                        when (val v = (interprete.evaluar(e.datos.trim()) as? Resultado.Exito)?.valor) {
                            is Valor.Tabla -> if (v.columnas.size >= 2 && v.numFilas >= 2) DoubleArray(v.numFilas) { v[it, 0] } to DoubleArray(v.numFilas) { v[it, 1] } else null
                            is Valor.Matriz -> if (v.columnas == 2 && v.filas >= 2) DoubleArray(v.filas) { v[it, 0] } to DoubleArray(v.filas) { v[it, 1] } else null
                            else -> null
                        }
                    } else {
                        null
                    }
                    if (columnas != null) {
                        y = columnas.second
                        t0 = columnas.first[0]
                        fs = if (e.fsDatos.isBlank()) {
                            when (val r = Muestreo.frecuenciaDeTiempos(columnas.first)) {
                                is Resultado.Fallo -> throw FalloCampo(CampoFourier.DATOS, Motivo.Texto(r.error.mensaje))
                                is Resultado.Exito -> r.valor.valor
                            }
                        } else {
                            positivo(CampoFourier.FS_DATOS, e.fsDatos)
                        }
                    } else {
                        val (v, motivo) = LecturaDatos.vector(e.datos, interprete)
                        y = v ?: throw FalloCampo(CampoFourier.DATOS, motivo!!)
                        fs = positivo(CampoFourier.FS_DATOS, e.fsDatos)
                    }
                    if (y.size < 2) throw FalloCampo(CampoFourier.DATOS, Motivo.Texto("hacen falta al menos 2 muestras"))
                    if (y.size > Muestreo.MAX_MUESTRAS) throw FalloCampo(CampoFourier.DATOS, Motivo.Texto("como mucho ${Muestreo.MAX_MUESTRAS} muestras"))
                    n = y.size
                }
            }
            var f1 = 0.0
            var f2: Double? = null
            if (e.operacion == OperacionFourier.FILTRO) {
                f1 = positivo(CampoFourier.F1, e.f1)
                if (e.tipoFiltro == TipoFiltro.PASO_BANDA) f2 = positivo(CampoFourier.F2, e.f2)
            }
            return PlanFourier(e.operacion, y, f, n, t0, fs, e.ventana, e.tipoFiltro, f1, f2) to null
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }
}

/** Módulo Fourier y señales (fase 17F). */
class FourierViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoFourier())
    val estado: StateFlow<EstadoFourier> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaFourier) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.operacion) {
                OperacionFourier.ESPECTRO -> e.copy(fuente = FuenteSenal.FUNCION, funcion = "sin(2*pi*5*t) + 0.5*sin(2*pi*12*t)", t0 = "0", fs = "100", n = "200", ventana = Ventana.HANN)
                OperacionFourier.FILTRO -> e.copy(fuente = FuenteSenal.FUNCION, funcion = "sin(2*pi*5*t) + 0.5*sin(2*pi*30*t)", t0 = "0", fs = "100", n = "200", tipoFiltro = TipoFiltro.PASO_BAJO, f1 = "10", f2 = "")
                OperacionFourier.DFT -> e.copy(fuente = FuenteSenal.DATOS, datos = "1, 2, 3, 4", fsDatos = "1")
            },
        )
    }

    fun nombreSugerido(base: String = "senal"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Guarda un CSV importado como variable y lo toma como datos (fs de la columna de tiempos si tiene dos). */
    fun guardarDatosImportados(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch {
            val error = sesion.guardarComoVariable(nombre, valor)
            if (error == null) cambiar(_estado.value.entrada.copy(fuente = FuenteSenal.DATOS, datos = nombre.trim(), fsDatos = ""))
            alTerminar(error)
        }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteFourier.planear(entrada, sesion.interprete)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaFourier.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaFourier.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = plan.n > 100_000)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val (graficos, picos) = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaFourier.Terminada(plan.operacion, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, picos, entrada), enCurso = false) }
        }
    }

    private fun graficos(plan: PlanFourier, r: Resultado<ConSalidas>): Pair<List<GraficoFourier>, List<PicoEspectro>> {
        val v = (r as? Resultado.Exito<*>)?.valor ?: return emptyList<GraficoFourier>() to emptyList()
        val y = plan.muestras ?: return emptyList<GraficoFourier>() to emptyList()
        return when (v) {
            is Espectro -> listOfNotNull(
                GraficoFourier(R.string.fo_grafica_espectro, GraficosSenal.espectro(v), "fo_grafica_espectro"),
                GraficosSenal.senal(plan.t0, plan.fs, y)?.let { GraficoFourier(R.string.fo_grafica_senal, it, "fo_grafica_senal") },
            ) to picos(v)
            is SenalFiltrada -> {
                val antes = (Espectros.calcular(y, plan.fs, Ventana.RECTANGULAR) as? Resultado.Exito)?.valor
                val despues = (Espectros.calcular(v.filtrada, plan.fs, Ventana.RECTANGULAR) as? Resultado.Exito)?.valor
                listOfNotNull(
                    GraficosSenal.senal(plan.t0, plan.fs, y, v.filtrada)?.let { GraficoFourier(R.string.fo_grafica_filtrada, it, "fo_grafica_filtrada") },
                    if (antes != null && despues != null) GraficoFourier(R.string.fo_grafica_espectros, GraficosSenal.espectros(antes, despues), "fo_grafica_espectros") else null,
                ) to emptyList()
            }
            is TransformadaDiscreta -> listOfNotNull(
                GraficosSenal.moduloDft(v.re, v.im)?.let { GraficoFourier(R.string.fo_grafica_dft, it, "fo_grafica_dft") },
            ) to emptyList()
            else -> emptyList<GraficoFourier>() to emptyList()
        }
    }

    /** Los máximos locales más altos del espectro (sin la continua), de mayor a menor; los de menos de 1e-6 del mayor son ruido. */
    private fun picos(e: Espectro): List<PicoEspectro> {
        val a = e.amplitud
        val maximo = (1 until a.size).maxOfOrNull { a[it] } ?: return emptyList()
        if (maximo <= 0) return emptyList()
        return (1 until a.size).filter { k -> a[k] >= 1e-6 * maximo && (k == 1 || a[k] >= a[k - 1]) && (k == a.size - 1 || a[k] > a[k + 1]) }
            .sortedByDescending { a[it] }.take(MAX_PICOS).map { PicoEspectro(e.frecuencias[it], a[it], e.fase[it]) }
    }

    companion object {
        const val MAX_PICOS = 8
    }
}
