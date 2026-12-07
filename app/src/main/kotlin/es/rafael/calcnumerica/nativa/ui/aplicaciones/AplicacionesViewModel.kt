package es.rafael.calcnumerica.nativa.ui.aplicaciones

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Primitiva
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Relleno
import es.rafael.calcnumerica.core.plot.SolidoRevolucion
import es.rafael.calcnumerica.core.plot.SumasRiemann
import es.rafael.calcnumerica.core.plot.TipoRiemann
import es.rafael.calcnumerica.core.quad.AplicacionesIntegral
import es.rafael.calcnumerica.core.quad.Curva
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Lo que calcula el módulo «Aplicaciones de la integral» (fase 21G). */
enum class OperacionIntegral { AREA, VOLUMEN, LONGITUD, CURVATURA, CENTROIDE, RIEMANN }

/** y = f(x), (x(t), y(t)) o r(t). */
enum class TipoCurva { CARTESIANA, PARAMETRICA, POLAR }

/** Discos o arandelas alrededor de un eje horizontal y = c; capas alrededor de un eje vertical x = c. */
enum class MetodoVolumen { DISCOS, CAPAS }

enum class CampoAplicacion(@StringRes val nombre: Int) {
    F(R.string.ai_campo_f), G(R.string.ai_campo_g), XT(R.string.ai_campo_xt), YT(R.string.ai_campo_yt), RADIO(R.string.ai_campo_r),
    A(R.string.ai_campo_a), B(R.string.ai_campo_b), C(R.string.ai_campo_c), T0(R.string.ai_campo_t0),
}

data class EntradaAplicacion(
    val operacion: OperacionIntegral = OperacionIntegral.AREA,
    val curva: TipoCurva = TipoCurva.CARTESIANA,
    val f: String = "x^2",
    val g: String = "x + 2",
    val xt: String = "cos(t)",
    val yt: String = "sin(t)",
    val r: String = "1 + cos(t)",
    val a: String = "-1",
    val b: String = "2",
    val metodo: MetodoVolumen = MetodoVolumen.DISCOS,
    val c: String = "0",
    val t0: String = "1",
    val n: Int = 10,
    val riemann: TipoRiemann = TipoRiemann.PUNTO_MEDIO,
) {
    fun valor(k: CampoAplicacion): String = when (k) {
        CampoAplicacion.F -> f; CampoAplicacion.G -> g; CampoAplicacion.XT -> xt; CampoAplicacion.YT -> yt; CampoAplicacion.RADIO -> r
        CampoAplicacion.A -> a; CampoAplicacion.B -> b; CampoAplicacion.C -> c; CampoAplicacion.T0 -> t0
    }

    fun con(k: CampoAplicacion, v: String): EntradaAplicacion = when (k) {
        CampoAplicacion.F -> copy(f = v); CampoAplicacion.G -> copy(g = v); CampoAplicacion.XT -> copy(xt = v); CampoAplicacion.YT -> copy(yt = v)
        CampoAplicacion.RADIO -> copy(r = v); CampoAplicacion.A -> copy(a = v); CampoAplicacion.B -> copy(b = v); CampoAplicacion.C -> copy(c = v)
        CampoAplicacion.T0 -> copy(t0 = v)
    }

    /** ¿La operación admite curvas paramétricas y polares? (área, longitud y curvatura) */
    val admiteCurvas: Boolean get() = operacion in listOf(OperacionIntegral.AREA, OperacionIntegral.LONGITUD, OperacionIntegral.CURVATURA)

    /** El tipo de curva que vale para la operación (cartesiana si no admite otras). */
    val curvaEfectiva: TipoCurva get() = if (admiteCurvas) curva else TipoCurva.CARTESIANA

    fun campos(): List<CampoAplicacion> {
        val curvaCampos = when (curvaEfectiva) {
            TipoCurva.CARTESIANA -> listOf(CampoAplicacion.F)
            TipoCurva.PARAMETRICA -> listOf(CampoAplicacion.XT, CampoAplicacion.YT)
            TipoCurva.POLAR -> listOf(CampoAplicacion.RADIO)
        }
        return when (operacion) {
            OperacionIntegral.AREA -> curvaCampos + (if (curvaEfectiva == TipoCurva.CARTESIANA) listOf(CampoAplicacion.G) else emptyList()) + listOf(CampoAplicacion.A, CampoAplicacion.B)
            OperacionIntegral.VOLUMEN -> listOf(CampoAplicacion.F, CampoAplicacion.G, CampoAplicacion.A, CampoAplicacion.B, CampoAplicacion.C)
            OperacionIntegral.LONGITUD -> curvaCampos + listOf(CampoAplicacion.A, CampoAplicacion.B)
            OperacionIntegral.CURVATURA -> curvaCampos + listOf(CampoAplicacion.T0)
            OperacionIntegral.CENTROIDE -> listOf(CampoAplicacion.F, CampoAplicacion.G, CampoAplicacion.A, CampoAplicacion.B)
            OperacionIntegral.RIEMANN -> listOf(CampoAplicacion.F, CampoAplicacion.A, CampoAplicacion.B)
        }
    }

    /** El ejemplo del plan de cada operación. */
    fun ejemplo(): EntradaAplicacion = when (operacion) {
        OperacionIntegral.AREA -> copy(curva = TipoCurva.CARTESIANA, f = "x^2", g = "x + 2", a = "-1", b = "2")
        OperacionIntegral.VOLUMEN -> copy(f = "sqrt(x)", g = "", a = "0", b = "1", c = "0", metodo = MetodoVolumen.DISCOS)
        OperacionIntegral.LONGITUD -> copy(curva = TipoCurva.CARTESIANA, f = "x^(3/2)", a = "0", b = "4")
        OperacionIntegral.CURVATURA -> copy(curva = TipoCurva.PARAMETRICA, xt = "2*cos(t)", yt = "2*sin(t)", t0 = "1")
        OperacionIntegral.CENTROIDE -> copy(f = "sqrt(1 - x^2)", g = "0", a = "-1", b = "1")
        OperacionIntegral.RIEMANN -> copy(f = "exp(x)", a = "0", b = "1", n = 10, riemann = TipoRiemann.PUNTO_MEDIO)
    }
}

sealed interface SalidaAplicacion {
    data object Nada : SalidaAplicacion
    data class ErrorEntrada(val campo: CampoAplicacion, val motivo: Motivo) : SalidaAplicacion
    data class Interrumpido(val mensaje: String) : SalidaAplicacion

    /** Un valor (área, volumen o longitud) con su error, la integral planteada y la gráfica; [solido] en un volumen; [cortes] en un área. */
    data class Valor(
        val operacion: OperacionIntegral, val valor: Double, val error: Double?, val planteamiento: String, val escena: PlotScene,
        val cortes: List<Double> = emptyList(), val solido: SolidoRevolucion? = null,
    ) : SalidaAplicacion

    data class Curvatura(val c: es.rafael.calcnumerica.core.quad.Curvatura, val escena: PlotScene) : SalidaAplicacion
    data class Centroide(val c: es.rafael.calcnumerica.core.quad.Centroide, val planteamiento: String, val escena: PlotScene) : SalidaAplicacion
    data class Riemann(val suma: Double, val exacta: Double, val error: Double?, val n: Int, val tipo: TipoRiemann, val escena: PlotScene) : SalidaAplicacion
}

data class EstadoAplicacion(val entrada: EntradaAplicacion = EntradaAplicacion(), val salida: SalidaAplicacion = SalidaAplicacion.Nada, val enCurso: Boolean = false)

/** La lógica del módulo, sin Android. */
object InterpreteAplicaciones {
    class FalloCampo(val campo: CampoAplicacion, val motivo: Motivo) : Exception()

    private const val MUESTRAS = 400
    private const val COLOR_F = GraficosRaiz.COLOR_CURVA
    private const val COLOR_G = 0xFFE65100.toInt()
    private const val COLOR_REGION = 0x4D46A0E6
    private const val COLOR_PUNTO = 0xFFD32F2F.toInt()

    private fun funcion(k: CampoAplicacion, texto: String, variable: String, contexto: Contexto): FuncionEscalar {
        if (texto.isBlank()) throw FalloCampo(k, Motivo.Falta)
        return when (val r = CompiladorReal.compilar(texto, listOf(variable), contexto)) {
            is Analizado.Ok -> FuncionEscalar { x -> r.valor.evaluar(x) }
            is Analizado.Error -> throw FalloCampo(k, Motivo.Texto(r.error.mensaje))
        }
    }

    private fun numero(k: CampoAplicacion, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(k, Motivo.Falta)
        val t = texto.trim().let { if (Regex("""^[+\-−]?\d+,\d+$""").matches(it)) it.replace(',', '.') else it }
        return InterpreteRaices.escalar(t, contexto) ?: throw FalloCampo(k, Motivo.NoEsNumero)
    }

    private fun intervalo(e: EntradaAplicacion, contexto: Contexto): Pair<Double, Double> {
        val a = numero(CampoAplicacion.A, e.a, contexto)
        val b = numero(CampoAplicacion.B, e.b, contexto)
        if (!(b > a)) throw FalloCampo(CampoAplicacion.B, Motivo.Texto("debe ser mayor que el extremo izquierdo"))
        return a to b
    }

    private fun muestras(a: Double, b: Double) = DoubleArray(MUESTRAS + 1) { a + (b - a) * it / MUESTRAS }

    private fun curva(e: EntradaAplicacion, contexto: Contexto): Curva = when (e.curvaEfectiva) {
        TipoCurva.CARTESIANA -> Curva.Cartesiana(funcion(CampoAplicacion.F, e.f, "x", contexto))
        TipoCurva.PARAMETRICA -> Curva.Parametrica(funcion(CampoAplicacion.XT, e.xt, "t", contexto), funcion(CampoAplicacion.YT, e.yt, "t", contexto))
        TipoCurva.POLAR -> Curva.Polar(funcion(CampoAplicacion.RADIO, e.r, "t", contexto))
    }

    private fun trazo(c: Curva, a: Double, b: Double, color: Int = COLOR_F): Polilinea {
        val ts = muestras(a, b)
        val ps = ts.map { c.punto(it) }
        return Polilinea(DoubleArray(ps.size) { ps[it].first }, DoubleArray(ps.size) { ps[it].second }, color, 2f)
    }

    /** La región entre f y g (g = 0 si es nula) como polígono: f de a a b y g de b a a. */
    private fun region(f: FuncionEscalar, g: FuncionEscalar, a: Double, b: Double): Relleno {
        val xs = muestras(a, b)
        return Relleno(DoubleArray(2 * xs.size) { if (it < xs.size) xs[it] else xs[2 * xs.size - 1 - it] }, DoubleArray(2 * xs.size) { if (it < xs.size) f.evaluar(xs[it]) else g.evaluar(xs[2 * xs.size - 1 - it]) }, COLOR_REGION)
    }

    private fun escena(vararg p: Primitiva) = PlotScene(p.toList(), EjeSpec("x"), EjeSpec("y"))

    private fun corto(t: String) = t.trim()

    fun calcular(e: EntradaAplicacion, contexto: Contexto, ctx: ContextoCalculo): SalidaAplicacion = try {
        when (e.operacion) {
            OperacionIntegral.AREA -> {
                val (a, b) = intervalo(e, contexto)
                when (val c = curva(e, contexto)) {
                    is Curva.Cartesiana -> {
                        val g = if (e.g.isBlank()) FuncionEscalar { 0.0 } else funcion(CampoAplicacion.G, e.g, "x", contexto)
                        val r = AplicacionesIntegral.areaEntre(c.f, g, a, b, ctx)
                        val gTexto = if (e.g.isBlank()) "0" else corto(e.g)
                        SalidaAplicacion.Valor(
                            OperacionIntegral.AREA, r.valor, r.error, "A = ∫[${corto(e.a)}; ${corto(e.b)}] |${corto(e.f)} − ($gTexto)| dx",
                            escena(region(c.f, g, a, b), trazo(c, a, b), trazo(Curva.Cartesiana(g), a, b, COLOR_G), Puntos(r.cortes.toDoubleArray(), DoubleArray(r.cortes.size) { c.f.evaluar(r.cortes[it]) }, COLOR_PUNTO)),
                            r.cortes,
                        )
                    }
                    is Curva.Parametrica -> {
                        val r = AplicacionesIntegral.areaParametrica(c.x, c.y, a, b, ctx)
                        val t = trazo(c, a, b)
                        SalidaAplicacion.Valor(OperacionIntegral.AREA, r.valor, r.error, "A = |∫[${corto(e.a)}; ${corto(e.b)}] (${corto(e.yt)})·x′(t) dt|", escena(Relleno(t.xs, t.ys, COLOR_REGION), t))
                    }
                    is Curva.Polar -> {
                        val r = AplicacionesIntegral.areaPolar(c.r, a, b, ctx)
                        val t = trazo(c, a, b)
                        // el sector: el origen y la curva
                        SalidaAplicacion.Valor(OperacionIntegral.AREA, r.valor, r.error, "A = ½ ∫[${corto(e.a)}; ${corto(e.b)}] (${corto(e.r)})² dt", escena(Relleno(doubleArrayOf(0.0) + t.xs, doubleArrayOf(0.0) + t.ys, COLOR_REGION), t))
                    }
                }
            }
            OperacionIntegral.VOLUMEN -> {
                val (a, b) = intervalo(e, contexto)
                val f = funcion(CampoAplicacion.F, e.f, "x", contexto)
                val g = if (e.g.isBlank()) null else funcion(CampoAplicacion.G, e.g, "x", contexto)
                val c = numero(CampoAplicacion.C, e.c, contexto)
                val cTexto = corto(e.c)
                val conEje = { t: String -> if (c == 0.0) "($t)" else "($t − ($cTexto))" }
                val r: es.rafael.calcnumerica.core.quad.ValorConError
                val plante: String
                val solido: SolidoRevolucion
                if (e.metodo == MetodoVolumen.DISCOS) {
                    r = AplicacionesIntegral.volumenDiscos(f, g, a, b, c, ctx)
                    plante = if (g == null) "V = π ∫[${corto(e.a)}; ${corto(e.b)}] ${conEje(corto(e.f))}² dx"
                    else "V = π ∫[${corto(e.a)}; ${corto(e.b)}] |${conEje(corto(e.f))}² − ${conEje(corto(e.g))}²| dx"
                    solido = SolidoRevolucion.discos(f, g, a, b, c)
                } else {
                    r = AplicacionesIntegral.volumenCapas(f, g, a, b, c, ctx)
                    val alto = if (g == null) corto(e.f) else "${corto(e.f)} − (${corto(e.g)})"
                    plante = "V = 2π ∫[${corto(e.a)}; ${corto(e.b)}] |x − ($cTexto)|·|$alto| dx"
                    solido = SolidoRevolucion.capas(f, g, a, b, c)
                }
                val gg = g ?: FuncionEscalar { if (e.metodo == MetodoVolumen.DISCOS) c else 0.0 }
                SalidaAplicacion.Valor(OperacionIntegral.VOLUMEN, r.valor, r.error, plante, escena(region(f, gg, a, b), trazo(Curva.Cartesiana(f), a, b)), solido = solido)
            }
            OperacionIntegral.LONGITUD -> {
                val (a, b) = intervalo(e, contexto)
                val c = curva(e, contexto)
                val r = AplicacionesIntegral.longitud(c, a, b, ctx)
                val plante = when (c) {
                    is Curva.Cartesiana -> "L = ∫[${corto(e.a)}; ${corto(e.b)}] √(1 + f′(x)²) dx"
                    is Curva.Parametrica -> "L = ∫[${corto(e.a)}; ${corto(e.b)}] √(x′(t)² + y′(t)²) dt"
                    is Curva.Polar -> "L = ∫[${corto(e.a)}; ${corto(e.b)}] √(r² + r′(t)²) dt"
                }
                SalidaAplicacion.Valor(OperacionIntegral.LONGITUD, r.valor, r.error, plante, escena(trazo(c, a, b)))
            }
            OperacionIntegral.CURVATURA -> {
                val c = curva(e, contexto)
                val t0 = numero(CampoAplicacion.T0, e.t0, contexto)
                val k = AplicacionesIntegral.curvatura(c, t0, ctx, escala = 1.0)
                // la curva alrededor del punto y el círculo osculador
                val ancho = if (k.radio.isFinite()) minOf(k.radio * 3, 10.0).coerceAtLeast(1e-6) else 2.0
                val curvaTrazo = when (c) {
                    is Curva.Cartesiana -> trazo(c, t0 - ancho, t0 + ancho)
                    else -> trazo(c, t0 - PI, t0 + PI)
                }
                val partes = mutableListOf<Primitiva>(curvaTrazo)
                if (k.radio.isFinite()) {
                    val n = 200
                    partes.add(Polilinea(DoubleArray(n + 1) { k.centroX + k.radio * cos(2 * PI * it / n) }, DoubleArray(n + 1) { k.centroY + k.radio * sin(2 * PI * it / n) }, COLOR_G, 1.5f, discontinua = true))
                    partes.add(Puntos(doubleArrayOf(k.centroX), doubleArrayOf(k.centroY), COLOR_G))
                }
                partes.add(Puntos(doubleArrayOf(k.x), doubleArrayOf(k.y), COLOR_PUNTO, 4f))
                SalidaAplicacion.Curvatura(k, PlotScene(partes, EjeSpec("x"), EjeSpec("y")))
            }
            OperacionIntegral.CENTROIDE -> {
                val (a, b) = intervalo(e, contexto)
                val f = funcion(CampoAplicacion.F, e.f, "x", contexto)
                val g = if (e.g.isBlank()) FuncionEscalar { 0.0 } else funcion(CampoAplicacion.G, e.g, "x", contexto)
                val c = AplicacionesIntegral.centroide(f, g, a, b, ctx)
                SalidaAplicacion.Centroide(
                    c, "x = ∫ x·|f − g| dx / A;  y = ∫ ½(f² − g²) dx / A",
                    escena(region(f, g, a, b), trazo(Curva.Cartesiana(f), a, b), trazo(Curva.Cartesiana(g), a, b, COLOR_G), Puntos(doubleArrayOf(c.x), doubleArrayOf(c.y), COLOR_PUNTO, 5f)),
                )
            }
            OperacionIntegral.RIEMANN -> {
                val (a, b) = intervalo(e, contexto)
                val f = funcion(CampoAplicacion.F, e.f, "x", contexto)
                val n = e.n.coerceIn(1, SumasRiemann.MAX_N)
                val s = SumasRiemann.suma(f, a, b, n, e.riemann)
                val exacta = AplicacionesIntegral.integrar(f, a, b, ctx)
                SalidaAplicacion.Riemann(s, exacta.valor, exacta.error, n, e.riemann, SumasRiemann.escena(f, a, b, n, e.riemann))
            }
        }
    } catch (x: FalloCampo) {
        SalidaAplicacion.ErrorEntrada(x.campo, x.motivo)
    } catch (x: IllegalArgumentException) {
        SalidaAplicacion.Interrumpido(x.message ?: x::class.simpleName.orEmpty())
    }

    fun comoValor(s: SalidaAplicacion): Valor? = when (s) {
        is SalidaAplicacion.Valor -> Valor.Escalar(s.valor)
        // una recta (κ = 0) no tiene radio ni centro: solo se guarda κ
        is SalidaAplicacion.Curvatura -> if (s.c.radio.isFinite()) Valor.Vector(doubleArrayOf(s.c.kappa, s.c.radio, s.c.centroX, s.c.centroY)) else Valor.Escalar(s.c.kappa)
        is SalidaAplicacion.Centroide -> Valor.Vector(doubleArrayOf(s.c.area, s.c.x, s.c.y))
        is SalidaAplicacion.Riemann -> Valor.Vector(doubleArrayOf(s.suma, s.exacta))
        else -> null
    }?.takeIf { it.esFinito() }

    fun nombreBase(s: SalidaAplicacion): String = when (s) {
        is SalidaAplicacion.Valor -> when (s.operacion) { OperacionIntegral.VOLUMEN -> "V"; OperacionIntegral.LONGITUD -> "L"; else -> "A" }
        is SalidaAplicacion.Curvatura -> "kappa"
        is SalidaAplicacion.Centroide -> "centroide"
        is SalidaAplicacion.Riemann -> "riemann"
        else -> "r"
    }
}

/** Módulo «Aplicaciones de la integral» (fase 21G). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploAplicacionesNombrado(@StringRes val nombre: Int, val operacion: OperacionIntegral, val ajuste: (EntradaAplicacion) -> EntradaAplicacion = { it }) {
    AREA(R.string.ai_ej_area, OperacionIntegral.AREA),
    VOLUMEN(R.string.ai_ej_volumen, OperacionIntegral.VOLUMEN),
    LONGITUD(R.string.ai_ej_longitud, OperacionIntegral.LONGITUD),
    CURVATURA(R.string.ai_ej_curvatura, OperacionIntegral.CURVATURA),
    CENTROIDE(R.string.ai_ej_centroide, OperacionIntegral.CENTROIDE),
    RIEMANN(R.string.ai_ej_riemann, OperacionIntegral.RIEMANN),
}

/** Qué muestra cada ejemplo. */
val EjemploAplicacionesNombrado.queMuestra: Int
    get() = when (this) {
    EjemploAplicacionesNombrado.AREA -> R.string.ai_qm_area
    EjemploAplicacionesNombrado.VOLUMEN -> R.string.ai_qm_volumen
    EjemploAplicacionesNombrado.LONGITUD -> R.string.ai_qm_longitud
    EjemploAplicacionesNombrado.CURVATURA -> R.string.ai_qm_curvatura
    EjemploAplicacionesNombrado.CENTROIDE -> R.string.ai_qm_centroide
    EjemploAplicacionesNombrado.RIEMANN -> R.string.ai_qm_riemann
    }

class AplicacionesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoAplicacion())
    val estado: StateFlow<EstadoAplicacion> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null

    fun cambiar(entrada: EntradaAplicacion) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() = cambiar(_estado.value.entrada.ejemplo())

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploAplicacionesNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** El deslizador de las sumas de Riemann: cambia n y, si ya hay una suma calculada, la rehace al momento. */
    fun cambiarN(n: Int) {
        cambiar(_estado.value.entrada.copy(n = n))
        if (_estado.value.salida is SalidaAplicacion.Riemann) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(InterpreteAplicaciones.nombreBase(_estado.value.salida))

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() {
        cancelado?.set(true)
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        cancelar()
        trabajo?.cancel()
        val bandera = AtomicBoolean(false)
        cancelado = bandera
        val limites = sesion.limites
        // al mover el deslizador no se borra la gráfica anterior: se sustituye al terminar
        _estado.update { it.copy(salida = if (it.salida is SalidaAplicacion.Riemann) it.salida else SalidaAplicacion.Nada, enCurso = true) }
        trabajo = viewModelScope.launch {
            val salida = withContext(Dispatchers.Default) {
                val ctx = ContextoLimitado(limites, cancelado = { bandera.get() })
                try {
                    InterpreteAplicaciones.calcular(entrada, sesion.interprete.contexto, ctx)
                } catch (e: InterrupcionCalculo) {
                    SalidaAplicacion.Interrumpido(e.error.mensaje)
                }
            }
            if (!bandera.get() || salida is SalidaAplicacion.Interrumpido) _estado.update { it.copy(salida = salida, enCurso = false) }
        }
    }
}
