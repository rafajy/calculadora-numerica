package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import es.rafael.calcnumerica.nativa.sesion.DestinoApertura
import es.rafael.calcnumerica.nativa.sesion.Apertura
import es.rafael.calcnumerica.core.common.AreaAsistente
import es.rafael.calcnumerica.core.common.Asistente
import es.rafael.calcnumerica.core.common.Hallazgo
import es.rafael.calcnumerica.core.common.PreguntaAsistente
import es.rafael.calcnumerica.core.common.Respuesta
import es.rafael.calcnumerica.nativa.ui.componentes.ProblemaAsistente
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.roots.Automatico
import es.rafael.calcnumerica.core.roots.Biseccion
import es.rafael.calcnumerica.core.roots.Brent
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.Halley
import es.rafael.calcnumerica.core.roots.Illinois
import es.rafael.calcnumerica.core.roots.Newton
import es.rafael.calcnumerica.core.roots.NewtonModificado
import es.rafael.calcnumerica.core.roots.NewtonNumerico
import es.rafael.calcnumerica.core.roots.OrdenConvergencia
import es.rafael.calcnumerica.core.roots.OrdenObservado
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.PuntoFijo
import es.rafael.calcnumerica.core.roots.Raiz
import es.rafael.calcnumerica.core.roots.Secante
import es.rafael.calcnumerica.core.roots.ListaRaices
import es.rafael.calcnumerica.core.roots.TodasLasRaices
import es.rafael.calcnumerica.core.roots.Toms748
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Los textos del formulario de raíces (se guardan como se escriben; se interpretan al calcular). */
data class EntradaRaices(
    val funcion: String = "",
    val metodo: MetodoId = MetodoId.RAICES_AUTOMATICO,
    val a: String = "",
    val b: String = "",
    val x0: String = "",
    val x1: String = "",
    val derivada: String = "",
    val segunda: String = "",
    val multiplicidad: String = "",
    val tolAbs: String = "1e-12",
    val tolRel: String = "1e-12",
    val maxIter: String = "100",
    /** Fase 22D: sin derivada escrita, Newton y Halley usan la derivada EXACTA (simbólica compilada) en lugar de diferencias. */
    val derivadaAutomatica: Boolean = true,
    /** Fase 30D: con el método automático, si se busca entre dos valores o cerca de uno ([BuscarRaiz.DEDUCIR]: según lo escrito). */
    val buscar: BuscarRaiz = BuscarRaiz.DEDUCIR,
)

/**
 * Fase 30D (usabilidad, U3): la alternativa del método automático, elegida y no adivinada: «Buscar la raíz: ◉ entre dos valores ○ cerca de un
 * valor». [DEDUCIR] (lo que hay al empezar, o tras un ejemplo) la toma de lo escrito: cerca si solo está x₀, entre dos valores si no.
 */
enum class BuscarRaiz { DEDUCIR, ENTRE, CERCA }

/** La alternativa en vigor de estos datos ([BuscarRaiz.ENTRE] o [BuscarRaiz.CERCA]). */
fun EntradaRaices.buscarEfectivo(): BuscarRaiz = when (buscar) {
    BuscarRaiz.DEDUCIR -> if (x0.isNotBlank() && a.isBlank() && b.isBlank()) BuscarRaiz.CERCA else BuscarRaiz.ENTRE
    else -> buscar
}

/**
 * Los datos que se usan de verdad: los del método y, en el automático, solo los de la alternativa elegida (el intervalo o el punto inicial; el
 * otro queda en «Otros datos», con su valor guardado).
 */
fun EntradaRaices.usa(): Set<ParametroId> {
    val p = metodo.parametros
    if (metodo != MetodoId.RAICES_AUTOMATICO) return p
    return if (buscarEfectivo() == BuscarRaiz.CERCA) p - ParametroId.INTERVALO else p - ParametroId.PUNTO_INICIAL
}

/** Los campos del formulario (para señalar cuál falla). */
enum class CampoRaices(@StringRes val nombre: Int) {
    FUNCION(R.string.rz_campo_funcion), A(R.string.rz_campo_a), B(R.string.rz_campo_b), X0(R.string.rz_campo_x0), X1(R.string.rz_campo_x1),
    DERIVADA(R.string.rz_campo_derivada), SEGUNDA(R.string.rz_campo_segunda), MULTIPLICIDAD(R.string.rz_campo_multiplicidad),
    TOL_ABS(R.string.rz_campo_tol_abs), TOL_REL(R.string.rz_campo_tol_rel), MAX_ITER(R.string.rz_campo_max_iter),
}

/** Por qué un campo no vale: el texto viene del analizador (ya en español) o es uno de los motivos fijos. */
sealed interface Motivo {
    data object Falta : Motivo
    data object NoEsNumero : Motivo
    data object NoEsEntero : Motivo
    data class Texto(val mensaje: String) : Motivo
}

/** Lo que la pantalla enseña tras calcular. */
sealed interface SalidaRaices {
    data object Nada : SalidaRaices
    data class ErrorEntrada(val campo: CampoRaices, val motivo: Motivo) : SalidaRaices
    data class Terminada(
        val resultado: Resultado<ConSalidas>,
        val metodo: MetodoId,
        val duracionMs: Long,
        val graficoResiduo: PlotScene?,
        val graficoFuncion: PlotScene?,
        /** El orden de convergencia observado (solo métodos iterativos de una raíz con suficientes iterados). */
        val orden: OrdenObservado? = null,
        /** La entrada con que se calculó (para el informe PDF: el formulario puede haber cambiado después). */
        val entrada: EntradaRaices? = null,
    ) : SalidaRaices
}

/**
 * Fase 29A: los ejemplos de Raíces, cada uno con lo que enseña: el clásico (con el método que esté elegido, para comparar métodos), una aplicación
 * real (Kepler, un tipo de interés), métodos concretos (punto fijo, Newton modificado, todas las raíces) y dos fallos instructivos (un polo que no
 * es raíz y un intervalo sin cambio de signo).
 */
enum class EjemploRaices(@StringRes val nombre: Int, val entrada: EntradaRaices) {
    /** Con el método elegido (el botón «Ejemplo» de siempre): solo cambia la función y los puntos. */
    CUBICA(R.string.rz_ej_cubica, EntradaRaices(funcion = "x^3-2*x-5", a = "2", b = "3", x0 = "2", x1 = "3")),
    KEPLER(R.string.rz_ej_kepler, EntradaRaices(funcion = "x-0.3*sin(x)-1", metodo = MetodoId.NEWTON, x0 = "1", derivada = "1-0.3*cos(x)")),
    INTERES(R.string.rz_ej_interes, EntradaRaices(funcion = "(1+x)^10-2", metodo = MetodoId.BRENT, a = "0", b = "1")),
    PUNTO_FIJO(R.string.rz_ej_punto_fijo, EntradaRaices(funcion = "cos(x)", metodo = MetodoId.PUNTO_FIJO, x0 = "1")),
    TRIPLE(R.string.rz_ej_triple, EntradaRaices(funcion = "(x-1)^3*exp(x)", metodo = MetodoId.NEWTON_MODIFICADO, x0 = "2", multiplicidad = "3")),
    TODAS(R.string.rz_ej_todas, EntradaRaices(funcion = "sin(x)", metodo = MetodoId.TODAS_LAS_RAICES, a = "0", b = "10")),
    POLO(R.string.rz_ej_polo, EntradaRaices(funcion = "tan(x)", metodo = MetodoId.BRENT, a = "1", b = "2")),
    SIN_SIGNO(R.string.rz_ej_sin_signo, EntradaRaices(funcion = "x^2+1", metodo = MetodoId.BISECCION, a = "-1", b = "1")),
    ;

    /** ¿Debe fallar? (lo comprueba la prueba que ejecuta todos los ejemplos). */
    val falloEsperado: Boolean get() = this == POLO || this == SIN_SIGNO
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploRaices.queMuestra: Int
    get() = when (this) {
    EjemploRaices.CUBICA -> R.string.rz_qm_cubica
    EjemploRaices.KEPLER -> R.string.rz_qm_kepler
    EjemploRaices.INTERES -> R.string.rz_qm_interes
    EjemploRaices.PUNTO_FIJO -> R.string.rz_qm_punto_fijo
    EjemploRaices.TRIPLE -> R.string.rz_qm_triple
    EjemploRaices.TODAS -> R.string.rz_qm_todas
    EjemploRaices.POLO -> R.string.rz_qm_polo
    EjemploRaices.SIN_SIGNO -> R.string.rz_qm_sin_signo
    }


data class EstadoRaices(val entrada: EntradaRaices = EntradaRaices(), val salida: SalidaRaices = SalidaRaices.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado de un formulario: todo lo necesario para llamar al método. */
internal class PlanRaiz(
    val metodo: MetodoId,
    val f: FuncionEscalar,
    val derivada: FuncionEscalar?,
    val segunda: FuncionEscalar?,
    val a: Double?,
    val b: Double?,
    val x0: Double?,
    val x1: Double?,
    val multiplicidad: Int?,
    val parametros: ParametrosRaiz,
) {
    fun resolver(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.BISECCION -> Biseccion.resolver(f, a!!, b!!, parametros, ctx)
        MetodoId.ILLINOIS -> Illinois.resolver(f, a!!, b!!, parametros, ctx)
        MetodoId.BRENT -> Brent.resolver(f, a!!, b!!, parametros, ctx)
        MetodoId.TOMS748 -> Toms748.resolver(f, a!!, b!!, parametros, ctx)
        MetodoId.SECANTE -> Secante.resolver(f, x0!!, x1!!, parametros, ctx)
        MetodoId.NEWTON ->
            if (derivada != null) Newton.resolver(f, derivada, x0!!, parametros, ctx) else NewtonNumerico.resolver(f, x0!!, parametros, ctx)
        MetodoId.NEWTON_NUMERICO -> NewtonNumerico.resolver(f, x0!!, parametros, ctx)
        MetodoId.PUNTO_FIJO -> PuntoFijo.resolver(f, x0!!, parametros, ctx)
        MetodoId.HALLEY -> Halley.resolver(f, derivada, segunda, x0!!, parametros, ctx)
        MetodoId.NEWTON_MODIFICADO -> NewtonModificado.resolver(f, derivada, segunda, multiplicidad, x0!!, parametros, ctx)
        MetodoId.RAICES_AUTOMATICO -> Automatico.resolver(f, a, b, x0, parametros, ctx)
        MetodoId.TODAS_LAS_RAICES -> TodasLasRaices.buscar(f, a!!, b!!, parametros, ctx)
        else -> throw IllegalArgumentException("$metodo no es un método de raíces")
    }
}

/**
 * Interpreta el formulario con el motor de expresiones: las funciones se compilan con `CompiladorReal` (con las variables y funciones de la
 * sesión y la unidad de ángulo vigente) y los números pueden ser expresiones (`pi/2`, `1e-6`, `a+1`). Solo se leen los campos que el método USA.
 */
internal object InterpreteRaices {
    class Fallo(val campo: CampoRaices, val motivo: Motivo)

    fun planear(entrada: EntradaRaices, contexto: Contexto): Pair<PlanRaiz?, Fallo?> {
        val usa = entrada.usa()
        fun fallo(campo: CampoRaices, motivo: Motivo) = null to Fallo(campo, motivo)

        if (entrada.funcion.isBlank()) return fallo(CampoRaices.FUNCION, Motivo.Falta)
        val f = compilar(entrada.funcion, contexto) ?: return fallo(CampoRaices.FUNCION, motivoDeCompilacion(entrada.funcion, contexto))
        fun numero(campo: CampoRaices, texto: String, obligatorio: Boolean): Double? {
            if (texto.isBlank()) return if (obligatorio) throw FalloCampo(campo, Motivo.Falta) else null
            return escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
        }
        try {
            val bracket = ParametroId.INTERVALO in usa && entrada.metodo != MetodoId.RAICES_AUTOMATICO
            val a = if (ParametroId.INTERVALO in usa) numero(CampoRaices.A, entrada.a, bracket) else null
            val b = if (ParametroId.INTERVALO in usa) numero(CampoRaices.B, entrada.b, bracket) else null
            val abierto = ParametroId.PUNTO_INICIAL in usa && ParametroId.INTERVALO !in usa
            val x0 = if (ParametroId.PUNTO_INICIAL in usa) numero(CampoRaices.X0, entrada.x0, abierto) else null
            val x1 = if (ParametroId.SEGUNDO_PUNTO in usa) numero(CampoRaices.X1, entrada.x1, true) else null
            if (entrada.metodo == MetodoId.RAICES_AUTOMATICO && x0 == null && (a == null || b == null)) {
                // fase 30D: «cerca de un valor» sin x₀ señala x₀
                if (ParametroId.INTERVALO !in usa) throw FalloCampo(CampoRaices.X0, Motivo.Falta)
                throw FalloCampo(if (a == null) CampoRaices.A else CampoRaices.B, Motivo.Falta)
            }
            // fase 22D: la derivada automática (exacta) cuando no está escrita; si la función no se puede derivar, las diferencias de siempre
            val exacta = if (entrada.derivadaAutomatica && (ParametroId.DERIVADA in usa || ParametroId.SEGUNDA_DERIVADA in usa)) {
                (es.rafael.calcnumerica.core.symbolic.DerivadaAutomatica.funcion(entrada.funcion, listOf("x"), contexto) as? Analizado.Ok)?.valor
            } else null
            val derivada = if (ParametroId.DERIVADA in usa && entrada.derivada.isNotBlank()) {
                compilar(entrada.derivada, contexto) ?: throw FalloCampo(CampoRaices.DERIVADA, motivoDeCompilacion(entrada.derivada, contexto))
            } else if (ParametroId.DERIVADA in usa) exacta?.derivada(0) else null
            val segunda = if (ParametroId.SEGUNDA_DERIVADA in usa && entrada.segunda.isNotBlank()) {
                compilar(entrada.segunda, contexto) ?: throw FalloCampo(CampoRaices.SEGUNDA, motivoDeCompilacion(entrada.segunda, contexto))
            } else if (ParametroId.SEGUNDA_DERIVADA in usa) exacta?.let { e -> FuncionEscalar { t -> e.hessiana(doubleArrayOf(t))?.get(0) ?: Double.NaN } } else null
            val multiplicidad = if (ParametroId.MULTIPLICIDAD in usa && entrada.multiplicidad.isNotBlank()) {
                entrada.multiplicidad.trim().toIntOrNull() ?: throw FalloCampo(CampoRaices.MULTIPLICIDAD, Motivo.NoEsEntero)
            } else null
            val tolAbs = numero(CampoRaices.TOL_ABS, entrada.tolAbs, true)!!
            val tolRel = numero(CampoRaices.TOL_REL, entrada.tolRel, true)!!
            val maxIter = entrada.maxIter.trim().toIntOrNull() ?: throw FalloCampo(CampoRaices.MAX_ITER, if (entrada.maxIter.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
            val parametros = ParametrosRaiz(tolAbs, tolRel, maxIter)
            parametros.problema()?.let { throw FalloCampo(campoDe(it), Motivo.Texto(it.mensaje)) }
            return PlanRaiz(entrada.metodo, f, derivada, segunda, a, b, x0, x1, multiplicidad, parametros) to null
        } catch (e: FalloCampo) {
            return fallo(e.campo, e.motivo)
        }
    }

    private class FalloCampo(val campo: CampoRaices, val motivo: Motivo) : ExcepcionLigera(null)

    private fun campoDe(e: ErrorNumerico.ParametroInvalido) = when {
        "absoluta" in e.parametro -> CampoRaices.TOL_ABS
        "relativa" in e.parametro -> CampoRaices.TOL_REL
        "iteraciones" in e.parametro -> CampoRaices.MAX_ITER
        else -> CampoRaices.TOL_ABS
    }

    /**
     * Fase 30A (decisión 8): la minigráfica de f(x) mientras se escribe. Compila aquí (en el hilo de quien llama, con el contexto de la sesión) y
     * devuelve el dibujo por hacer, para muestrear f en segundo plano; `null` si la función está vacía o no se entiende. Los datos que no son un
     * número se ignoran (la ventana se elige con los que valen: ver `GraficosRaiz.vistaPrevia`).
     */
    fun preparaVista(entrada: EntradaRaices, contexto: Contexto): (() -> es.rafael.calcnumerica.core.plot.PlotScene)? {
        if (entrada.funcion.isBlank()) return null
        val f = compilar(entrada.funcion, contexto) ?: return null
        val usa = entrada.usa()
        val num = { t: String -> t.takeIf { it.isNotBlank() }?.let { escalar(it, contexto) } }
        val a = if (ParametroId.INTERVALO in usa) num(entrada.a) else null
        val b = if (ParametroId.INTERVALO in usa) num(entrada.b) else null
        val x0 = if (ParametroId.PUNTO_INICIAL in usa) num(entrada.x0) else null
        return { es.rafael.calcnumerica.core.plot.GraficosRaiz.vistaPrevia(f, a, b, x0) }
    }

    internal fun compilar(texto: String, contexto: Contexto): FuncionEscalar? =
        (CompiladorReal.compilar(texto, listOf("x"), contexto) as? Analizado.Ok)?.valor?.let { fr -> FuncionEscalar { fr.evaluar(it) } }

    internal fun motivoDeCompilacion(texto: String, contexto: Contexto): Motivo =
        Motivo.Texto((CompiladorReal.compilar(texto, listOf("x"), contexto) as Analizado.Error).error.mensaje)

    /** Un número escrito como expresión (`2`, `pi/2`, `1e-6`, `a+1`); `null` si no es un número real finito. */
    internal fun escalar(texto: String, contexto: Contexto): Double? {
        val r = (CompiladorReal.compilar(texto, emptyList(), contexto) as? Analizado.Ok)?.valor ?: return null
        return r.evaluar(DoubleArray(0)).takeIf { it.isFinite() }
    }
}

/** Módulo Raíces: valida el formulario, calcula en segundo plano (cancelable) y prepara las gráficas. */
class RaicesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoRaices())
    val estado: StateFlow<EstadoRaices> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaRaices) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.RAICES)?.let { m -> cambiar(_estado.value.entrada.copy(metodo = m)) }
    }

    /** Fase 28G: la función que otro módulo dejó con «Abrir en…», con su intervalo como encierro (y su centro como x₀). */
    fun recibirApertura(): Boolean {
        val ap = sesion.tomarApertura(DestinoApertura.RAICES) as? Apertura.Funcion ?: return false
        val e = _estado.value.entrada
        val medio = if (ap.a != null && ap.b != null) "(${ap.a} + ${ap.b})/2" else null
        val nueva = e.copy(funcion = ap.expresion, a = ap.a ?: e.a, b = ap.b ?: e.b, x0 = medio ?: e.x0, x1 = ap.b ?: e.x1, derivada = "", segunda = "")
        _estado.update { it.copy(entrada = nueva, salida = SalidaRaices.Nada) }
        return true
    }

    /** Un problema de ejemplo (Burden y Faires): x³ − 2x − 5 en [2, 3]. */
    fun ejemplo() = cambiar(_estado.value.entrada.copy(funcion = "x^3-2*x-5", a = "2", b = "3", x0 = "2", x1 = "3"))

    /**
     * Fase 29A: rellena el formulario con [ej] (el clásico conserva el método elegido; los demás traen el suyo y vacían lo que no usan) y, si así
     * está en Ajustes, calcula.
     */
    fun ejemplo(ej: EjemploRaices) {
        if (ej == EjemploRaices.CUBICA) ejemplo() else cambiar(ej.entrada.copy(derivadaAutomatica = _estado.value.entrada.derivadaAutomatica))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("raiz")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    /** Fase 21L: el problema escrito para el asistente: f, el intervalo (si lo hay) y si hay derivada escrita. */
    fun problemaAsistente(): ProblemaAsistente {
        val e = _estado.value.entrada
        val contexto = sesion.interprete.contexto
        val delFormulario = listOf(
            if (e.derivada.isNotBlank()) Hallazgo(PreguntaAsistente.RZ_DERIVADA, Respuesta.SI, "hay una derivada escrita") else Hallazgo(PreguntaAsistente.RZ_DERIVADA, Respuesta.NO, "no hay derivada escrita"),
        )
        if (e.funcion.isBlank()) return ProblemaAsistente(AreaAsistente.RAICES, null, "falta la función", delFormulario)
        val f = InterpreteRaices.compilar(e.funcion, contexto) ?: return ProblemaAsistente(AreaAsistente.RAICES, null, "la función no se entiende", delFormulario)
        val a = InterpreteRaices.escalar(e.a, contexto)
        val b = InterpreteRaices.escalar(e.b, contexto)
        return ProblemaAsistente(AreaAsistente.RAICES, { ctx -> Asistente.sondearRaices(f, a, b, ctx) }, null, delFormulario)
    }

    /** Fase 30A: la minigráfica de f(x) de [entrada], por hacer (se compila aquí; se dibuja donde se pida). */
    fun preparaVista(entrada: EntradaRaices) = InterpreteRaices.preparaVista(entrada, sesion.interprete.contexto)

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteRaices.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaRaices.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaRaices.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.resolver(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val extras = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update {
                it.copy(
                    salida = SalidaRaices.Terminada(fin.resultado, plan.metodo, (System.nanoTime() - inicioNs) / 1_000_000L, extras.residuo, extras.funcion, extras.orden, entrada = entrada),
                    enCurso = false,
                )
            }
        }
    }

    private class Extras(val residuo: PlotScene?, val funcion: PlotScene?, val orden: OrdenObservado?)

    private fun graficos(plan: PlanRaiz, r: Resultado<ConSalidas>): Extras {
        val intervalo = if (plan.a != null && plan.b != null) minOf(plan.a, plan.b) to maxOf(plan.a, plan.b) else null
        if (plan.metodo == MetodoId.TODAS_LAS_RAICES) {
            // aquí no hay una sola raíz: se dibuja f en [a, b] con todas marcadas, y no hay gráfica del residuo
            val lista = (r as? Resultado.Exito<*>)?.valor as? ListaRaices
            return Extras(null, intervalo?.let { GraficosRaiz.todas(plan.f, it.first, it.second, lista) }, null)
        }
        val traza = r.traza
        val residuo = traza?.let { GraficosRaiz.residuo(it) }
        val raiz = ((r as? Resultado.Exito<*>)?.valor as? Raiz)?.x
        val (lo, hi) = GraficosRaiz.ventana(traza, raiz, intervalo)
        val funcion = if (hi > lo) GraficosRaiz.funcion(if (plan.metodo == MetodoId.PUNTO_FIJO) FuncionEscalar { plan.f.evaluar(it) - it } else plan.f, lo, hi, traza, raiz) else null
        val orden = if (traza != null && raiz != null) OrdenConvergencia.desdeTraza(traza, raiz).takeIf { it.orden != null } else null
        return Extras(residuo, funcion, orden)
    }
}

/**
 * Fase 30A (usabilidad): los datos opcionales del formulario (intervalo, puntos iniciales, derivadas y multiplicidad) que usa [metodo] y los que no.
 * Los que no usa van plegados en «Otros datos de otros métodos», con su «no se usa» y su porqué.
 */
fun camposOpcionalesRaices(metodo: MetodoId): Pair<Set<CampoRaices>, Set<CampoRaices>> = camposOpcionales(metodo.parametros)

/** Fase 30D: los datos opcionales a la vista y los plegados según [e] (en el automático, según la alternativa elegida). */
fun camposOpcionalesRaices(e: EntradaRaices): Pair<Set<CampoRaices>, Set<CampoRaices>> = camposOpcionales(e.usa())

private fun camposOpcionales(usa: Set<ParametroId>): Pair<Set<CampoRaices>, Set<CampoRaices>> {
    val usados = buildSet {
        if (ParametroId.INTERVALO in usa) { add(CampoRaices.A); add(CampoRaices.B) }
        if (ParametroId.PUNTO_INICIAL in usa) add(CampoRaices.X0)
        if (ParametroId.SEGUNDO_PUNTO in usa) add(CampoRaices.X1)
        if (ParametroId.DERIVADA in usa) add(CampoRaices.DERIVADA)
        if (ParametroId.SEGUNDA_DERIVADA in usa) add(CampoRaices.SEGUNDA)
        if (ParametroId.MULTIPLICIDAD in usa) add(CampoRaices.MULTIPLICIDAD)
    }
    val todos = setOf(CampoRaices.A, CampoRaices.B, CampoRaices.X0, CampoRaices.X1, CampoRaices.DERIVADA, CampoRaices.SEGUNDA, CampoRaices.MULTIPLICIDAD)
    return usados to (todos - usados)
}
