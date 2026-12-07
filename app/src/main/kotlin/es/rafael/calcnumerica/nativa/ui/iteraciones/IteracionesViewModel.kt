package es.rafael.calcnumerica.nativa.ui.iteraciones

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ReferenciasExpresion
import es.rafael.calcnumerica.core.plot.GraficosIteraciones
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.series.Aplicacion
import es.rafael.calcnumerica.core.series.Bifurcacion
import es.rafael.calcnumerica.core.series.Iteraciones
import es.rafael.calcnumerica.core.series.Recurrencia
import es.rafael.calcnumerica.core.series.Recurrencias
import es.rafael.calcnumerica.core.series.Orbita
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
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
import kotlin.math.abs
import kotlin.math.floor

/** Lo que se calcula en el módulo Iteraciones (fase 19H): la órbita de un x₀ o el diagrama de bifurcación en r. */
enum class OperacionIteracion {
    ORBITA, BIFURCACION,

    /** Fase 28E: xₙ₊ₖ = c₁xₙ₊ₖ₋₁ + … + cₖxₙ y xₙ₊₁ = A·xₙ. */
    RECURRENCIA, RECURRENCIA_MATRICIAL,
}

enum class CampoIteracion(@StringRes val nombre: Int) {
    FUNCION(R.string.it_campo_funcion), PARAMETRO(R.string.it_campo_r), X0(R.string.it_campo_x0), N(R.string.it_campo_n), DESDE(R.string.it_campo_desde),
    HASTA(R.string.it_campo_hasta), R_DESDE(R.string.it_campo_r_desde), R_HASTA(R.string.it_campo_r_hasta), VALORES_R(R.string.it_campo_valores_r),
    TRANSITORIO(R.string.it_campo_transitorio), PUNTOS(R.string.it_campo_puntos),
    COEFICIENTES(R.string.it_campo_coeficientes), INICIALES(R.string.it_campo_iniciales), MATRIZ(R.string.it_campo_matriz), VECTOR_X0(R.string.it_campo_vector_x0),
}

fun OperacionIteracion.campos(): List<CampoIteracion> = when (this) {
    OperacionIteracion.ORBITA -> listOf(CampoIteracion.FUNCION, CampoIteracion.PARAMETRO, CampoIteracion.X0, CampoIteracion.N, CampoIteracion.DESDE, CampoIteracion.HASTA)
    OperacionIteracion.BIFURCACION -> listOf(
        CampoIteracion.FUNCION, CampoIteracion.X0, CampoIteracion.R_DESDE, CampoIteracion.R_HASTA, CampoIteracion.VALORES_R, CampoIteracion.TRANSITORIO, CampoIteracion.PUNTOS,
    )
    OperacionIteracion.RECURRENCIA -> listOf(CampoIteracion.COEFICIENTES, CampoIteracion.INICIALES, CampoIteracion.N)
    OperacionIteracion.RECURRENCIA_MATRICIAL -> listOf(CampoIteracion.MATRIZ, CampoIteracion.VECTOR_X0, CampoIteracion.N)
}

data class EntradaIteraciones(
    val operacion: OperacionIteracion = OperacionIteracion.ORBITA,
    /** g(x) o g(x, r): el parámetro se llama siempre r. */
    val funcion: String = "",
    val r: String = "3.2",
    val x0: String = "0.1",
    val n: String = "50",
    /** La ventana de la telaraña y de los puntos fijos; las dos vacías = automática. */
    val desde: String = "0",
    val hasta: String = "1",
    val rDesde: String = "2.5",
    val rHasta: String = "4",
    val valoresR: String = "400",
    val transitorio: String = "500",
    val puntos: String = "100",
    /** Fase 28E: c₁, …, cₖ y x₀, …, xₖ₋₁ (escalar); A (como [[…]] o «a, b; c, d») y x₀ (matricial). */
    val coeficientes: String = "1, 1",
    val iniciales: String = "0, 1",
    val matriz: String = "1, 1; 1, 0",
    val vectorX0: String = "1, 0",
) {
    fun valor(c: CampoIteracion): String = when (c) {
        CampoIteracion.FUNCION -> funcion; CampoIteracion.PARAMETRO -> r; CampoIteracion.X0 -> x0; CampoIteracion.N -> n; CampoIteracion.DESDE -> desde
        CampoIteracion.HASTA -> hasta; CampoIteracion.R_DESDE -> rDesde; CampoIteracion.R_HASTA -> rHasta; CampoIteracion.VALORES_R -> valoresR
        CampoIteracion.TRANSITORIO -> transitorio; CampoIteracion.PUNTOS -> puntos
        CampoIteracion.COEFICIENTES -> coeficientes; CampoIteracion.INICIALES -> iniciales; CampoIteracion.MATRIZ -> matriz; CampoIteracion.VECTOR_X0 -> vectorX0
    }
}

data class GraficoIteracion(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaIteraciones {
    data object Nada : SalidaIteraciones
    data class ErrorEntrada(val campo: CampoIteracion, val motivo: Motivo) : SalidaIteraciones
    data class Terminada(
        val operacion: OperacionIteracion,
        val resultado: Resultado<ConSalidas>,
        val duracionMs: Long,
        val graficos: List<GraficoIteracion>,
        val entrada: EntradaIteraciones? = null,
    ) : SalidaIteraciones
}

data class EstadoIteraciones(val entrada: EntradaIteraciones = EntradaIteraciones(), val salida: SalidaIteraciones = SalidaIteraciones.Nada, val enCurso: Boolean = false)

/** Lo que se va a calcular, ya leído: g compilada en (x, r) y el cálculo. [r] es el valor del parámetro de la órbita (para la telaraña). */
class PlanIteraciones(val operacion: OperacionIteracion, val g: Aplicacion, val r: Double, private val calculo: (ContextoCalculo) -> Resultado<ConSalidas>) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = calculo(ctx)
}

/** Lee el formulario: g se compila con las variables y funciones de la sesión (r tapa a una variable r); los números admiten expresiones. */
object InterpreteIteraciones {
    class Fallo(val campo: CampoIteracion, val motivo: Motivo)

    private class FalloCampo(val campo: CampoIteracion, val motivo: Motivo) : Exception()

    fun planear(e: EntradaIteraciones, contexto: Contexto): Pair<PlanIteraciones?, Fallo?> {
        if (e.operacion == OperacionIteracion.RECURRENCIA || e.operacion == OperacionIteracion.RECURRENCIA_MATRICIAL) return planearRecurrencia(e, contexto)
        try {
            val fuente = e.funcion.trim().removePrefix("g(x) =").removePrefix("g(x)=").trim()
            if (fuente.isEmpty()) throw FalloCampo(CampoIteracion.FUNCION, Motivo.Falta)
            val f = when (val c = CompiladorReal.compilar(fuente, listOf("x", "r"), contexto)) {
                is Analizado.Error -> throw FalloCampo(CampoIteracion.FUNCION, Motivo.Texto(c.error.mensaje))
                is Analizado.Ok -> c.valor
            }
            val usaR = ReferenciasExpresion.usa(fuente, "r") == true
            val g = Aplicacion { x, r -> f.evaluar(doubleArrayOf(x, r)) }
            fun numero(campo: CampoIteracion, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoIteracion, texto: String): Int {
                val v = numero(campo, texto)
                if (v != floor(v) || abs(v) > 1e9) throw FalloCampo(campo, Motivo.NoEsEntero)
                return v.toInt()
            }
            val x0 = numero(CampoIteracion.X0, e.x0)
            return when (e.operacion) {
                OperacionIteracion.ORBITA -> {
                    val r = if (usaR) numero(CampoIteracion.PARAMETRO, e.r) else 0.0
                    val n = entero(CampoIteracion.N, e.n)
                    if (n !in 1..Iteraciones.MAX_ITERACIONES) throw FalloCampo(CampoIteracion.N, Motivo.Texto("de 1 a ${Iteraciones.MAX_ITERACIONES}"))
                    val (a, b) = when {
                        e.desde.isBlank() && e.hasta.isBlank() -> null to null
                        e.desde.isBlank() -> throw FalloCampo(CampoIteracion.DESDE, Motivo.Texto("falta (o deja vacíos los dos para una ventana automática)"))
                        e.hasta.isBlank() -> throw FalloCampo(CampoIteracion.HASTA, Motivo.Texto("falta (o deja vacíos los dos para una ventana automática)"))
                        else -> numero(CampoIteracion.DESDE, e.desde) to numero(CampoIteracion.HASTA, e.hasta)
                    }
                    if (a != null && a == b) throw FalloCampo(CampoIteracion.HASTA, Motivo.Texto("debe ser distinto de «desde»"))
                    PlanIteraciones(e.operacion, g, r) { ctx -> Iteraciones.orbita(g, r, x0, n, a, b, ctx) } to null
                }
                OperacionIteracion.BIFURCACION -> {
                    if (!usaR) throw FalloCampo(CampoIteracion.FUNCION, Motivo.Texto("g no usa el parámetro r, y el diagrama de bifurcación lo necesita (por ejemplo r*x*(1-x))"))
                    val ra = numero(CampoIteracion.R_DESDE, e.rDesde)
                    val rb = numero(CampoIteracion.R_HASTA, e.rHasta)
                    if (ra == rb) throw FalloCampo(CampoIteracion.R_HASTA, Motivo.Texto("debe ser distinto de «r desde»"))
                    val valores = entero(CampoIteracion.VALORES_R, e.valoresR)
                    if (valores !in 2..Iteraciones.MAX_VALORES_R) throw FalloCampo(CampoIteracion.VALORES_R, Motivo.Texto("de 2 a ${Iteraciones.MAX_VALORES_R}"))
                    val transitorio = entero(CampoIteracion.TRANSITORIO, e.transitorio)
                    if (transitorio !in 0..Iteraciones.MAX_TRANSITORIO) throw FalloCampo(CampoIteracion.TRANSITORIO, Motivo.Texto("de 0 a ${Iteraciones.MAX_TRANSITORIO}"))
                    val puntos = entero(CampoIteracion.PUNTOS, e.puntos)
                    if (puntos !in 1..Iteraciones.MAX_PUNTOS) throw FalloCampo(CampoIteracion.PUNTOS, Motivo.Texto("de 1 a ${Iteraciones.MAX_PUNTOS}"))
                    PlanIteraciones(e.operacion, g, ra) { ctx -> Iteraciones.bifurcacion(g, ra, rb, valores, x0, transitorio, puntos, ctx) } to null
                }
            }
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }

    /** Una lista de números separados por comas (o por espacios); cada uno puede ser una expresión. */
    private fun lista(campo: CampoIteracion, texto: String, contexto: Contexto): DoubleArray {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val trozos = texto.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return DoubleArray(trozos.size) { i -> InterpreteRaices.escalar(trozos[i], contexto) ?: throw FalloCampo(campo, Motivo.Texto("«${trozos[i]}» no es un número")) }
    }

    /** A escrita como en la calculadora ([[1, 1], [1, 0]] o el nombre de una variable) o por filas «1, 1; 1, 0». */
    private fun matriz(texto: String, contexto: Contexto): Valor.Matriz {
        val t = texto.trim()
        if (t.isEmpty()) throw FalloCampo(CampoIteracion.MATRIZ, Motivo.Falta)
        if (t.startsWith("[") || (!t.contains(',') && !t.contains(';'))) {
            val v = (es.rafael.calcnumerica.core.expr.Interprete(contexto).ejecutar(t, es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados), enSesion = false) as? Resultado.Exito)?.valor
            return when (v) {
                is Valor.Matriz -> v
                is Valor.Escalar -> Valor.Matriz(1, 1, doubleArrayOf(v.valor))
                else -> throw FalloCampo(CampoIteracion.MATRIZ, Motivo.Texto("no es una matriz"))
            }
        }
        val filas = t.split(';').map { f -> lista(CampoIteracion.MATRIZ, f, contexto) }
        if (filas.any { it.size != filas[0].size }) throw FalloCampo(CampoIteracion.MATRIZ, Motivo.Texto("todas las filas deben tener los mismos elementos"))
        return Valor.Matriz(filas.size, filas[0].size, filas.flatMap { it.toList() }.toDoubleArray())
    }

    /** Fase 28E: las recurrencias lineales. */
    private fun planearRecurrencia(e: EntradaIteraciones, contexto: Contexto): Pair<PlanIteraciones?, Fallo?> {
        try {
            val nn = InterpreteRaices.escalar(e.n, contexto) ?: throw FalloCampo(CampoIteracion.N, if (e.n.isBlank()) Motivo.Falta else Motivo.NoEsNumero)
            if (nn != floor(nn)) throw FalloCampo(CampoIteracion.N, Motivo.NoEsEntero)
            if (nn < 1 || nn > Recurrencias.MAX_PASOS) throw FalloCampo(CampoIteracion.N, Motivo.Texto("de 1 a ${Recurrencias.MAX_PASOS}"))
            val n = nn.toInt()
            val nada = Aplicacion { _, _ -> 0.0 }
            return if (e.operacion == OperacionIteracion.RECURRENCIA) {
                val c = lista(CampoIteracion.COEFICIENTES, e.coeficientes, contexto)
                if (c.size > Recurrencias.MAX_DIMENSION) throw FalloCampo(CampoIteracion.COEFICIENTES, Motivo.Texto("como mucho ${Recurrencias.MAX_DIMENSION} (el orden)"))
                if (c.last() == 0.0) throw FalloCampo(CampoIteracion.COEFICIENTES, Motivo.Texto("el último, cₖ, no puede ser 0"))
                val x0 = lista(CampoIteracion.INICIALES, e.iniciales, contexto)
                if (x0.size != c.size) throw FalloCampo(CampoIteracion.INICIALES, Motivo.Texto("hacen falta ${c.size} (tantos como coeficientes)"))
                PlanIteraciones(e.operacion, nada, 0.0) { ctx -> Recurrencias.escalar(c, x0, n, ctx) } to null
            } else {
                val a = matriz(e.matriz, contexto)
                if (a.filas != a.columnas) throw FalloCampo(CampoIteracion.MATRIZ, Motivo.Texto("debe ser cuadrada (es ${a.filas}×${a.columnas})"))
                if (a.filas > Recurrencias.MAX_DIMENSION) throw FalloCampo(CampoIteracion.MATRIZ, Motivo.Texto("como mucho ${Recurrencias.MAX_DIMENSION}×${Recurrencias.MAX_DIMENSION}"))
                val x0 = lista(CampoIteracion.VECTOR_X0, e.vectorX0, contexto)
                if (x0.size != a.filas) throw FalloCampo(CampoIteracion.VECTOR_X0, Motivo.Texto("debe tener ${a.filas} componentes, como A"))
                PlanIteraciones(e.operacion, nada, 0.0) { ctx -> Recurrencias.matricial(a, x0, n, ctx) } to null
            }
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }

    /** Las gráficas de un resultado: telaraña y serie temporal (órbita); diagrama de bifurcación y λ(r). */
    fun graficos(plan: PlanIteraciones, r: Resultado<ConSalidas>): List<GraficoIteracion> {
        val v = (r as? Resultado.Exito<*>)?.valor ?: return emptyList()
        return when (v) {
            is Orbita -> listOf(
                GraficoIteracion(R.string.it_grafica_telarana, GraficosIteraciones.telarana({ x -> plan.g.en(x, plan.r) }, v), "it_grafica_telarana"),
                GraficoIteracion(R.string.it_grafica_serie, GraficosIteraciones.serieTemporal(v), "it_grafica_serie"),
            )
            is Recurrencia -> listOf(GraficoIteracion(R.string.it_grafica_recurrencia, GraficosIteraciones.recurrencia(v), "it_grafica_recurrencia"))
            is Bifurcacion -> listOfNotNull(
                GraficoIteracion(R.string.it_grafica_bifurcacion, GraficosIteraciones.bifurcacion(v), "it_grafica_bifurcacion"),
                GraficosIteraciones.lyapunov(v)?.let { GraficoIteracion(R.string.it_grafica_lyapunov, it, "it_grafica_lyapunov") },
            )
            else -> emptyList()
        }
    }
}

/** Módulo Iteraciones (fase 19H). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploIteracionesNombrado(@StringRes val nombre: Int, val operacion: OperacionIteracion, val ajuste: (EntradaIteraciones) -> EntradaIteraciones = { it }) {
    PERIODO2(R.string.it_ej_periodo2, OperacionIteracion.ORBITA),
    BIFURCACION(R.string.it_ej_bifurcacion, OperacionIteracion.BIFURCACION),
    FIBONACCI(R.string.it_ej_fibonacci, OperacionIteracion.RECURRENCIA),
    MATRICIAL(R.string.it_ej_matricial, OperacionIteracion.RECURRENCIA_MATRICIAL),
    CAOS(R.string.it_ej_caos, OperacionIteracion.ORBITA, { it.copy(r = "4") }),
    PERIODO3(R.string.it_ej_periodo3, OperacionIteracion.ORBITA, { it.copy(r = "3.83") }),
}

/** Qué muestra cada ejemplo. */
val EjemploIteracionesNombrado.queMuestra: Int
    get() = when (this) {
    EjemploIteracionesNombrado.PERIODO2 -> R.string.it_qm_periodo2
    EjemploIteracionesNombrado.BIFURCACION -> R.string.it_qm_bifurcacion
    EjemploIteracionesNombrado.FIBONACCI -> R.string.it_qm_fibonacci
    EjemploIteracionesNombrado.MATRICIAL -> R.string.it_qm_matricial
    EjemploIteracionesNombrado.CAOS -> R.string.it_qm_caos
    EjemploIteracionesNombrado.PERIODO3 -> R.string.it_qm_periodo3
    }

class IteracionesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoIteraciones())
    val estado: StateFlow<EstadoIteraciones> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaIteraciones) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** La logística r·x·(1 − x): la órbita con r = 3,2 (ciclo 2) o el diagrama de r = 2,5 a 4. */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.operacion) {
                OperacionIteracion.ORBITA -> e.copy(funcion = "r*x*(1-x)", r = "3.2", x0 = "0.1", n = "50", desde = "0", hasta = "1")
                OperacionIteracion.BIFURCACION -> e.copy(funcion = "r*x*(1-x)", x0 = "0.2", rDesde = "2.5", rHasta = "4", valoresR = "400", transitorio = "500", puntos = "100")
                // fase 28E: Fibonacci (Binet) y la misma con su matriz
                OperacionIteracion.RECURRENCIA -> e.copy(coeficientes = "1, 1", iniciales = "0, 1", n = "30")
                OperacionIteracion.RECURRENCIA_MATRICIAL -> e.copy(matriz = "0.5, 0.2; 0.1, 0.3", vectorX0 = "1, 1", n = "30")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploIteracionesNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(
        when (_estado.value.entrada.operacion) {
            OperacionIteracion.ORBITA -> "orbita"
            OperacionIteracion.BIFURCACION -> "bif"
            else -> "rec"
        },
    )

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteIteraciones.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaIteraciones.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaIteraciones.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            @Suppress("UNCHECKED_CAST")
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { InterpreteIteraciones.graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaIteraciones.Terminada(plan.operacion, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, entrada), enCurso = false) }
        }
    }
}
