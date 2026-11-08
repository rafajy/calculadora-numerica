package es.rafael.calcnumerica.nativa.ui.interpolacion

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.interp.Hermite
import es.rafael.calcnumerica.core.interp.LagrangeBaricentrico
import es.rafael.calcnumerica.core.interp.Newton
import es.rafael.calcnumerica.core.interp.ResultadoInterpolacion
import es.rafael.calcnumerica.core.interp.SplineCubico
import es.rafael.calcnumerica.core.interp.SplineNatural
import es.rafael.calcnumerica.core.plot.GraficosInterp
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

/** Los métodos de interpolación en el orden del menú. */
internal val METODOS_INTERPOLACION: List<MetodoId> = listOf(MetodoId.INTERP_NEWTON, MetodoId.INTERP_LAGRANGE, MetodoId.INTERP_HERMITE, MetodoId.INTERP_SPLINE)

/** De dónde salen los puntos: escritos a mano o de una variable de la sesión (una tabla, un CSV importado, una matriz). */
enum class FuenteDatos { MANUAL, VARIABLE }

/** La copia a precisión completa de más caracteres no se ofrece (el portapapeles de Android no admite textos enormes). */
internal const val MAX_COPIA = 200_000

/** Los textos del formulario (se interpretan al calcular). */
data class EntradaInterp(
    val metodo: MetodoId = MetodoId.INTERP_NEWTON,
    val fuente: FuenteDatos = FuenteDatos.MANUAL,
    val puntos: String = "",
    val variable: String = "",
    val evaluar: String = "",
)

enum class CampoInterp(@StringRes val nombre: Int) { PUNTOS(R.string.ip_campo_puntos), VARIABLE(R.string.ip_campo_variable), EVALUAR(R.string.ip_campo_evaluar) }

/** Lo que se muestra de un interpolante, preparado en segundo plano. */
class PresentacionInterp(
    val escena: PlotScene?,
    /** La fórmula término a término (con la coma decimal). */
    val formula: List<String>,
    /** La expresión a precisión completa para «Guardar como función» (`null` en el spline o si no cabe). */
    val expresion: String?,
    val motivoSinExpresion: String?,
    /** El texto que se copia al portapapeles, o `null` si es demasiado largo. */
    val copia: String?,
    val esSpline: Boolean,
    val funcionSpline: Valor.FuncionTabulada?,
    val tramos: Valor.Tabla?,
)

sealed interface SalidaInterp {
    data object Nada : SalidaInterp
    data class ErrorEntrada(val campo: CampoInterp, val motivo: Motivo) : SalidaInterp
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionInterp?) : SalidaInterp
}

data class EstadoInterp(val entrada: EntradaInterp = EntradaInterp(), val salida: SalidaInterp = SalidaInterp.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario. */
internal class PlanInterp(val metodo: MetodoId, val x: DoubleArray, val y: DoubleArray, val dy: DoubleArray?, val puntos: DoubleArray) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ResultadoInterpolacion> = when (metodo) {
        MetodoId.INTERP_NEWTON -> Newton.interpolar(x, y, puntos, ctx)
        MetodoId.INTERP_LAGRANGE -> LagrangeBaricentrico.interpolar(x, y, puntos, ctx)
        MetodoId.INTERP_HERMITE -> Hermite.interpolar(x, y, checkNotNull(dy), puntos, ctx)
        MetodoId.INTERP_SPLINE -> SplineNatural.interpolar(x, y, puntos, ctx)
        else -> throw IllegalArgumentException("$metodo no es un método de interpolación")
    }

    /** La fórmula, la gráfica y la copia (en el hilo del cálculo: con 10⁵ tramos no es instantáneo). */
    fun presentar(r: ResultadoInterpolacion, ctx: ContextoCalculo): PresentacionInterp {
        val i = r.interpolante
        ctx.punto()
        val escena = GraficosInterp.interpolante(i, x, y, r.puntos, r.valores)
        ctx.punto()
        val spline = i as? SplineCubico
        val copia = if (spline != null && spline.funcion.numPuntos > MAX_TRAMOS_COPIA) null else i.copiaCompleta().takeIf { it.length <= MAX_COPIA }
        return PresentacionInterp(
            escena, i.formulaLegible({ comaDecimal(it) }, MAX_LINEAS_FORMULA), i.expresion(), i.motivoSinExpresion(), copia,
            spline != null, spline?.funcion, spline?.tablaTramos(),
        )
    }

    companion object {
        const val MAX_LINEAS_FORMULA = 60
        const val MAX_TRAMOS_COPIA = 1500

        fun comaDecimal(v: Double): String = FormulaLegible.corto(v).replace('.', ',')
    }
}

internal object InterpreteInterp {
    class Fallo(val campo: CampoInterp, val motivo: Motivo)

    private class FalloCampo(val campo: CampoInterp, val motivo: Motivo) : RuntimeException(null, null, false, false)

    /** [valorDe] da el valor actual de una variable de la sesión (los datos importados de un CSV son una variable). */
    fun planear(e: EntradaInterp, contexto: Contexto, valorDe: (String) -> Valor? = { null }): Pair<PlanInterp?, Fallo?> {
        try {
            val hermite = e.metodo == MetodoId.INTERP_HERMITE
            val columnas = if (hermite) 3 else 2
            val filas: List<DoubleArray> = if (e.fuente == FuenteDatos.MANUAL) manual(e.puntos, columnas, contexto) else deVariable(e.variable, columnas, valorDe)
            val x = DoubleArray(filas.size) { filas[it][0] }
            val y = DoubleArray(filas.size) { filas[it][1] }
            val dy = if (hermite) DoubleArray(filas.size) { filas[it][2] } else null
            val textos = e.evaluar.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val puntos = DoubleArray(textos.size) { k ->
                InterpreteRaices.escalar(textos[k], contexto) ?: throw FalloCampo(CampoInterp.EVALUAR, Motivo.Texto("«${textos[k]}» no es un número"))
            }
            return PlanInterp(e.metodo, x, y, dy, puntos) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }

    /**
     * Una fila por línea: los valores separados por comas, punto y coma o tabuladores (o, si no hay ninguno, por espacios); cada valor puede
     * ser una expresión (`pi/2`). Las líneas vacías y las que empiezan por `#` no cuentan.
     */
    private fun manual(texto: String, columnas: Int, contexto: Contexto): List<DoubleArray> {
        val filas = ArrayList<DoubleArray>()
        texto.lines().forEachIndexed { k, bruta ->
            val linea = bruta.trim()
            if (linea.isEmpty() || linea.startsWith("#")) return@forEachIndexed
            val partes = (if (linea.any { it == ',' || it == ';' || it == '\t' }) linea.split(',', ';', '\t') else linea.split(Regex("\\s+"))).map { it.trim() }
            if (partes.size != columnas || partes.any { it.isEmpty() }) {
                throw FalloCampo(CampoInterp.PUNTOS, Motivo.Texto("línea ${k + 1}: se esperaban $columnas valores (${if (columnas == 3) "x, y, y′" else "x, y"}) separados por comas y hay ${partes.count { it.isNotEmpty() }}"))
            }
            filas.add(DoubleArray(columnas) { j -> InterpreteRaices.escalar(partes[j], contexto) ?: throw FalloCampo(CampoInterp.PUNTOS, Motivo.Texto("línea ${k + 1}: «${partes[j]}» no es un número")) })
        }
        if (filas.isEmpty()) throw FalloCampo(CampoInterp.PUNTOS, Motivo.Falta)
        return filas
    }

    /** Los datos de una variable: una tabla o una matriz con 2 columnas (3 en Hermite: x, y, y′) o una función tabulada. */
    private fun deVariable(nombre: String, columnas: Int, valorDe: (String) -> Valor?): List<DoubleArray> {
        val n = nombre.trim()
        if (n.isEmpty()) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Falta)
        val valor = valorDe(n) ?: throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto("no hay ninguna variable llamada «$n» (importa los datos con «Importar CSV»)"))
        val faltan = "«$n» necesita al menos $columnas columnas (${if (columnas == 3) "x, y, y′" else "x, y"})"
        return when (valor) {
            is Valor.FuncionTabulada -> if (columnas == 3) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto("$faltan; una función tabulada solo tiene x e y")) else {
                val xs = valor.xs()
                val ys = valor.ys()
                List(xs.size) { doubleArrayOf(xs[it], ys[it]) }
            }
            is Valor.Tabla -> if (valor.columnas.size < columnas) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto(faltan)) else List(valor.numFilas) { i -> DoubleArray(columnas) { j -> valor[i, j] } }
            is Valor.Matriz -> if (valor.columnas < columnas) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto(faltan)) else List(valor.filas) { i -> DoubleArray(columnas) { j -> valor[i, j] } }
            else -> throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto("«$n» no es una tabla de datos (es un número, un vector…)"))
        }
    }
}

/** Módulo Interpolación (SPEC §12): valida el formulario, interpola en segundo plano (cancelable) y prepara fórmula, gráfica y copia. */
class InterpolacionViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoInterp())
    val estado: StateFlow<EstadoInterp> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaInterp) = _estado.update { it.copy(entrada = entrada) }

    /** Un ejemplo del método elegido (los datos escritos a mano). */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.metodo) {
                MetodoId.INTERP_HERMITE -> e.copy(fuente = FuenteDatos.MANUAL, puntos = "0, 0, 0\n1, 1, 3", evaluar = "0.5")
                MetodoId.INTERP_SPLINE -> e.copy(fuente = FuenteDatos.MANUAL, puntos = "0, 0\n1, 0.8415\n2, 0.9093\n3, 0.1411\n4, -0.7568\n5, -0.9589", evaluar = "2.5")
                else -> e.copy(fuente = FuenteDatos.MANUAL, puntos = "0, 1\n1, 3\n2, 7", evaluar = "1.5")
            },
        )
    }

    fun nombreSugerido(base: String = "datos"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Guarda los datos de un CSV importado y los toma como fuente de los puntos. */
    fun guardarDatosImportados(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch {
            val error = sesion.guardarComoVariable(nombre, valor)
            if (error == null) cambiar(_estado.value.entrada.copy(fuente = FuenteDatos.VARIABLE, variable = nombre.trim()))
            alTerminar(error)
        }
    }

    /**
     * «Guardar como función»: un polinomio se define como `nombre(x) = <expresión a precisión completa>`; el spline se guarda como función
     * tabulada (spline), que se llama igual, `nombre(x)`.
     */
    fun guardarComoFuncion(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val p = (_estado.value.salida as? SalidaInterp.Terminada)?.presentacion ?: return alTerminar(ErrorNumerico.ParametroInvalido("función", "no hay ningún interpolante calculado"))
        val n = nombre.trim()
        viewModelScope.launch {
            val spline = p.funcionSpline
            when {
                spline != null -> alTerminar(sesion.guardarComoVariable(n, spline))
                p.expresion != null -> {
                    if (!Regex("[A-Za-z_][A-Za-z0-9_]*").matches(n)) alTerminar(ErrorNumerico.ExpresionInvalida(0, "«$n» no es un nombre válido"))
                    else alTerminar(sesion.definir("$n(x) = ${p.expresion}"))
                }
                else -> alTerminar(ErrorNumerico.ParametroInvalido("función", p.motivoSinExpresion ?: "no se puede guardar"))
            }
        }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val (plan, fallo) = InterpreteInterp.planear(_estado.value.entrada, sesion.interprete.contexto, sesion.interprete::valorDe)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaInterp.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaInterp.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionInterp?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor, ctx))
                r
            },
            Limites.Predeterminados, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaInterp.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }), enCurso = false)
            }
        }
    }
}
