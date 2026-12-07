package es.rafael.calcnumerica.nativa.ui.integrales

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
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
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
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosInteg
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.quad.Acumulada
import es.rafael.calcnumerica.core.quad.Compuestas
import es.rafael.calcnumerica.core.quad.Filon
import es.rafael.calcnumerica.core.quad.FuncionAcumulada
import es.rafael.calcnumerica.core.quad.GaussKronrodAdaptativo
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.GaussPeso
import es.rafael.calcnumerica.core.quad.Integral
import es.rafael.calcnumerica.core.quad.LimitesInfinitos
import es.rafael.calcnumerica.core.quad.MonteCarlo
import es.rafael.calcnumerica.core.quad.Muestreo
import es.rafael.calcnumerica.core.quad.OpcionesMonteCarlo
import es.rafael.calcnumerica.core.quad.OscilatoriaInfinita
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.quad.PesoGauss
import es.rafael.calcnumerica.core.quad.PuntosEspeciales
import es.rafael.calcnumerica.core.quad.Romberg
import es.rafael.calcnumerica.core.quad.SimpsonAdaptativo
import es.rafael.calcnumerica.core.quad.TanhSinh
import es.rafael.calcnumerica.core.quad.ValorPrincipal
import es.rafael.calcnumerica.core.roots.FuncionEscalar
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

/** Los métodos de integración en el orden del menú: el adaptativo de Gauss-Kronrod primero (es el recomendado). */
internal val METODOS_INTEGRACION: List<MetodoId> = listOf(
    MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_ROMBERG,
    MetodoId.INTEG_GAUSS_LEGENDRE5, MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38, MetodoId.INTEG_TRAPECIO,
    MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO,
    MetodoId.INTEG_TANH_SINH, MetodoId.INTEG_INFINITOS, MetodoId.INTEG_FILON, MetodoId.INTEG_VALOR_PRINCIPAL, MetodoId.INTEG_ACUMULADA,
    MetodoId.INTEG_MONTE_CARLO, // fase 19F
    MetodoId.INTEG_GAUSS_PESO, MetodoId.INTEG_OSCILATORIA_INFINITA, // fase 28B y 28C
)

/** Las reglas de cuadratura de n paneles (SPEC §6): cada una puede usarse SIMPLE (un panel) o COMPUESTA (n subintervalos). */
internal val REGLAS_INTEGRACION: Set<MetodoId> = setOf(
    MetodoId.INTEG_RECT_IZQUIERDO, MetodoId.INTEG_RECT_DERECHO, MetodoId.INTEG_PUNTO_MEDIO, MetodoId.INTEG_TRAPECIO,
    MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_SIMPSON_38, MetodoId.INTEG_GAUSS_LEGENDRE5,
)

/** Subintervalos de la regla simple: uno, salvo Simpson 1/3 (dos, la parábola por tres puntos) y Simpson 3/8 (tres, la cúbica por cuatro). */
internal fun nReglaSimple(m: MetodoId): Int = when (m) {
    MetodoId.INTEG_SIMPSON_13 -> 2
    MetodoId.INTEG_SIMPSON_38 -> 3
    else -> 1
}

/** Cómo se agrupan los métodos en el menú (fase 16D). */
enum class GrupoInteg(@StringRes val titulo: Int) {
    REGLAS(R.string.ig_grupo_reglas), ADAPTATIVOS(R.string.ig_grupo_adaptativos), ESPECIALES(R.string.ig_grupo_especiales),
}

internal fun grupoDe(m: MetodoId): GrupoInteg = when (m) {
    in REGLAS_INTEGRACION -> GrupoInteg.REGLAS
    MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_ROMBERG -> GrupoInteg.ADAPTATIVOS
    else -> GrupoInteg.ESPECIALES
}

/** Los textos del formulario (se interpretan al calcular). */
data class EntradaInteg(
    val metodo: MetodoId = MetodoId.INTEG_GK_ADAPTATIVO,
    val funcion: String = "",
    val a: String = "",
    val b: String = "",
    val n: String = "8",
    val tolAbs: String = "0",
    val tolRel: String = "1e-10",
    val maxSubdivisiones: String = "20000",
    val niveles: String = "15",
    /** Frecuencia ω de Filon. */
    val omega: String = "",
    /** `true`: el factor oscilante es sin(ωx); `false`: cos(ωx). */
    val seno: Boolean = true,
    /** El punto c de g(x)/(x − c) (valor principal). */
    val singular: String = "",
    /** Puntos especiales separados por comas (esquinas, saltos, singularidades interiores). */
    val puntosEspeciales: String = "",
    /** Puntos de la tabla de la función acumulada. */
    val puntosSalida: String = "101",
    /** En las reglas: `true` = regla simple (un panel, n no se usa); `false` = compuesta con n subintervalos. */
    val reglaSimple: Boolean = false,
    /** Monte Carlo (fase 19F): número de puntos, semilla y si los puntos son de Halton (si no, pseudoaleatorios con la semilla). */
    val muestras: String = "100000",
    val semilla: String = "1",
    val halton: Boolean = false,
    /** Gauss con peso (fase 28B): el peso, sus exponentes α y β y el número de nodos. */
    val peso: PesoGauss = PesoGauss.LAGUERRE,
    val alfa: String = "0",
    val beta: String = "0",
    val nodos: String = "20",
)

enum class CampoInteg(@StringRes val nombre: Int) {
    FUNCION(R.string.ig_campo_funcion), A(R.string.ig_campo_a), B(R.string.ig_campo_b), N(R.string.ig_campo_n),
    TOL_ABS(R.string.rz_campo_tol_abs), TOL_REL(R.string.rz_campo_tol_rel), MAX_SUB(R.string.ig_campo_max_sub), NIVELES(R.string.ig_campo_niveles),
    OMEGA(R.string.ig_campo_omega), SINGULAR(R.string.ig_campo_singular), PUNTOS_ESPECIALES(R.string.ig_campo_puntos_especiales), PUNTOS_SALIDA(R.string.ig_campo_puntos_salida),
    MUESTRAS(R.string.ig_campo_muestras), SEMILLA(R.string.ig_campo_semilla),
    ALFA(R.string.ig_campo_alfa), BETA(R.string.ig_campo_beta), NODOS(R.string.ig_campo_nodos),
}

class GraficoInteg(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaInteg {
    data object Nada : SalidaInteg
    data class ErrorEntrada(val campo: CampoInteg, val motivo: Motivo) : SalidaInteg
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoInteg>, val entrada: EntradaInteg? = null) : SalidaInteg
}

data class EstadoInteg(val entrada: EntradaInteg = EntradaInteg(), val salida: SalidaInteg = SalidaInteg.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario. */
internal class PlanInteg(
    val metodo: MetodoId,
    val f: FuncionEscalar,
    val a: Double,
    val b: Double,
    val n: Int,
    val parametros: ParametrosIntegral,
    val omega: Double = 0.0,
    val seno: Boolean = true,
    val singular: Double = 0.0,
    val puntosEspeciales: DoubleArray = DoubleArray(0),
    val puntosSalida: Int = 0,
    val montecarlo: OpcionesMonteCarlo? = null,
    /** Fase 21A: los saltos que declara una función a trozos, si no se escribieron puntos especiales y el método parte solo en ellos. */
    val saltos: DoubleArray = DoubleArray(0),
    /** Gauss con peso (fase 28B). */
    val peso: PesoGauss = PesoGauss.LAGUERRE,
    val alfa: Double = 0.0,
    val beta: Double = 0.0,
    val nodos: Int = 0,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when {
        montecarlo != null -> MonteCarlo.integrar(f, a, b, montecarlo, ctx)
        metodo == MetodoId.INTEG_GAUSS_PESO -> GaussPeso.integrar(f, peso, nodos, alfa, beta, ctx)
        metodo == MetodoId.INTEG_OSCILATORIA_INFINITA -> OscilatoriaInfinita.integrar(f, a, omega, seno, parametros, ctx)
        metodo == MetodoId.INTEG_ACUMULADA -> FuncionAcumulada.calcular(f, a, b, puntosSalida, parametros, ctx)
        metodo == MetodoId.INTEG_INFINITOS -> LimitesInfinitos.integrar(f, a, b, parametros, ctx)
        metodo == MetodoId.INTEG_FILON -> Filon.integrar(f, a, b, omega, seno, n, parametros, ctx)
        metodo == MetodoId.INTEG_VALOR_PRINCIPAL -> ValorPrincipal.integrar(f, a, b, singular, parametros, ctx)
        puntosEspeciales.isNotEmpty() -> PuntosEspeciales.integrar(metodo, f, a, b, puntosEspeciales, parametros, n, ctx)
        saltos.isNotEmpty() -> PuntosEspeciales.integrarEnSaltos(metodo, f, a, b, saltos, parametros, n, ctx)
        else -> integrarSinPuntos(ctx)
    }

    private fun integrarSinPuntos(ctx: ContextoCalculo): Resultado<Integral> = when (metodo) {
        MetodoId.INTEG_SIMPSON_ADAPTATIVO -> SimpsonAdaptativo.integrar(f, a, b, parametros, ctx)
        MetodoId.INTEG_ROMBERG -> Romberg.integrar(f, a, b, parametros, ctx)
        MetodoId.INTEG_GK_ADAPTATIVO -> GaussKronrodAdaptativo.integrar(f, a, b, parametros, ctx)
        MetodoId.INTEG_GK_GLOBAL -> GaussKronrodGlobal.integrar(f, a, b, parametros, ctx)
        MetodoId.INTEG_TANH_SINH -> TanhSinh.integrar(f, a, b, parametros, ctx)
        else -> Compuestas.integrar(metodo, f, a, b, n, ctx)
    }
}

internal object InterpreteInteg {
    class Fallo(val campo: CampoInteg, val motivo: Motivo)

    private class FalloCampo(val campo: CampoInteg, val motivo: Motivo) : ExcepcionLigera(null)

    /** Un número, o ±∞ si se escribe «inf», «-inf», «∞»… (solo los límites infinitos los admiten). */
    internal fun limiteInfinito(texto: String): Double? = when (texto.trim().lowercase().replace('−', '-')) {
        "inf", "+inf", "∞", "+∞", "infinito", "+infinito" -> Double.POSITIVE_INFINITY
        "-inf", "-∞", "-infinito" -> Double.NEGATIVE_INFINITY
        else -> null
    }

    fun planear(e: EntradaInteg, contexto: Contexto): Pair<PlanInteg?, Fallo?> {
        try {
            val usa = e.metodo.parametros
            fun numero(campo: CampoInteg, texto: String): Double {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun limite(campo: CampoInteg, texto: String): Double {
                val inf = limiteInfinito(texto)
                // fase 28C: la oscilatoria va de a (finito) a +∞
                if (e.metodo == MetodoId.INTEG_OSCILATORIA_INFINITA) {
                    if (campo == CampoInteg.B) {
                        if (inf != Double.POSITIVE_INFINITY) throw FalloCampo(campo, Motivo.Texto("debe ser inf: este método integra hasta +∞ (en un intervalo finito, usa Filon)"))
                        return inf
                    }
                    if (inf != null) throw FalloCampo(campo, Motivo.Texto("debe ser un número finito"))
                }
                if (inf != null) {
                    if (e.metodo != MetodoId.INTEG_INFINITOS) throw FalloCampo(campo, Motivo.Texto("debe ser un número finito (para un límite infinito elige «Límites infinitos»)"))
                    return inf
                }
                return numero(campo, texto)
            }
            fun entero(campo: CampoInteg, texto: String): Int {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                return texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
            }
            if (e.funcion.isBlank()) throw FalloCampo(CampoInteg.FUNCION, Motivo.Falta)
            val f = InterpreteRaices.compilar(e.funcion, contexto) ?: throw FalloCampo(CampoInteg.FUNCION, InterpreteRaices.motivoDeCompilacion(e.funcion, contexto))
            // fase 28B: en Gauss con peso el intervalo lo fija el peso ([0, ∞), ℝ o [−1, 1])
            val conIntervalo = ParametroId.INTERVALO in usa
            val a = if (conIntervalo) limite(CampoInteg.A, e.a) else 0.0
            val b = if (conIntervalo) limite(CampoInteg.B, e.b) else 0.0
            if (conIntervalo && a == b) throw FalloCampo(CampoInteg.B, Motivo.Texto("debe ser distinto de a"))
            val n = if (e.reglaSimple && e.metodo in REGLAS_INTEGRACION) nReglaSimple(e.metodo) else if (ParametroId.NUM_SUBINTERVALOS in usa) {
                val n = entero(CampoInteg.N, e.n)
                if (n < 1) throw FalloCampo(CampoInteg.N, Motivo.Texto("debe ser al menos 1"))
                when (e.metodo) {
                    MetodoId.INTEG_SIMPSON_13 -> if (n % 2 != 0) throw FalloCampo(CampoInteg.N, Motivo.Texto("debe ser par (Simpson 1/3 toma los puntos de dos en dos subintervalos)"))
                    MetodoId.INTEG_SIMPSON_38 -> if (n % 3 != 0) throw FalloCampo(CampoInteg.N, Motivo.Texto("debe ser múltiplo de 3 (Simpson 3/8 toma los puntos de tres en tres subintervalos)"))
                    MetodoId.INTEG_FILON -> if (n > Filon.PANELES_MAXIMOS) throw FalloCampo(CampoInteg.N, Motivo.Texto("como máximo ${Filon.PANELES_MAXIMOS}"))
                    else -> if (n > Compuestas.N_MAXIMO) throw FalloCampo(CampoInteg.N, Motivo.Texto("como máximo ${Compuestas.N_MAXIMO}"))
                }
                n
            } else 1
            val tolerancias = ParametroId.TOLERANCIA_RELATIVA in usa
            val tolAbs = if (tolerancias) numero(CampoInteg.TOL_ABS, e.tolAbs) else 0.0
            val tolRel = if (tolerancias) numero(CampoInteg.TOL_REL, e.tolRel) else 1e-10
            val maxSub = if (ParametroId.MAX_SUBDIVISIONES in usa) entero(CampoInteg.MAX_SUB, e.maxSubdivisiones) else 20_000
            val niveles = if (ParametroId.NIVELES_RICHARDSON in usa) entero(CampoInteg.NIVELES, e.niveles) else 15
            val parametros = ParametrosIntegral(tolAbs, tolRel, maxSub, niveles)
            parametros.problema()?.let { throw FalloCampo(campoDe(it), Motivo.Texto(it.motivo)) }
            val omega = if (ParametroId.FRECUENCIA in usa) numero(CampoInteg.OMEGA, e.omega) else 0.0
            val singular = if (ParametroId.PUNTO_SINGULAR in usa) {
                numero(CampoInteg.SINGULAR, e.singular).also { c ->
                    if (!(c > minOf(a, b) && c < maxOf(a, b))) throw FalloCampo(CampoInteg.SINGULAR, Motivo.Texto("debe estar estrictamente dentro de (a, b)"))
                }
            } else 0.0
            val puntos = if (ParametroId.PUNTOS_ESPECIALES in usa && e.puntosEspeciales.isNotBlank()) {
                val trozos = e.puntosEspeciales.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                DoubleArray(trozos.size) { i ->
                    val x = InterpreteRaices.escalar(trozos[i], contexto) ?: throw FalloCampo(CampoInteg.PUNTOS_ESPECIALES, Motivo.Texto("«${trozos[i]}» no es un número"))
                    if (!(x > minOf(a, b) && x < maxOf(a, b))) throw FalloCampo(CampoInteg.PUNTOS_ESPECIALES, Motivo.Texto("$x no está estrictamente dentro de (a, b)"))
                    x
                }
            } else DoubleArray(0)
            val salida = if (ParametroId.NUM_PUNTOS_SALIDA in usa) {
                val k = entero(CampoInteg.PUNTOS_SALIDA, e.puntosSalida)
                if (k !in FuncionAcumulada.PUNTOS_MINIMOS..FuncionAcumulada.PUNTOS_MAXIMOS) throw FalloCampo(CampoInteg.PUNTOS_SALIDA, Motivo.Texto("debe estar entre ${FuncionAcumulada.PUNTOS_MINIMOS} y ${FuncionAcumulada.PUNTOS_MAXIMOS}"))
                if (a >= b) throw FalloCampo(CampoInteg.B, Motivo.Texto("debe ser mayor que a (la tabla va de a hacia b)"))
                k
            } else 0
            val montecarlo = if (ParametroId.NUM_MUESTRAS in usa) {
                val k = entero(CampoInteg.MUESTRAS, e.muestras)
                if (k !in OpcionesMonteCarlo.MIN_MUESTRAS..OpcionesMonteCarlo.MAX_MUESTRAS) {
                    throw FalloCampo(CampoInteg.MUESTRAS, Motivo.Texto("debe estar entre ${OpcionesMonteCarlo.MIN_MUESTRAS} y ${OpcionesMonteCarlo.MAX_MUESTRAS}"))
                }
                val semilla = if (e.halton) 1L else {
                    if (e.semilla.isBlank()) throw FalloCampo(CampoInteg.SEMILLA, Motivo.Falta)
                    e.semilla.trim().toLongOrNull() ?: throw FalloCampo(CampoInteg.SEMILLA, Motivo.NoEsEntero)
                }
                OpcionesMonteCarlo(k, semilla, if (e.halton) Muestreo.HALTON else Muestreo.ALEATORIO)
            } else null
            // fase 21A: una función a trozos declara sus saltos; los métodos adaptativos de regla abierta parten en ellos
            val saltos = if (puntos.isEmpty() && e.metodo in PuntosEspeciales.CON_SALTOS_AUTOMATICOS && a.isFinite() && b.isFinite()) {
                (CompiladorReal.compilar(e.funcion, listOf("x"), contexto) as? Analizado.Ok)?.valor?.saltos(minOf(a, b), maxOf(a, b)) ?: DoubleArray(0)
            } else DoubleArray(0)
            // fase 28B
            val conPeso = ParametroId.PESO_GAUSS in usa
            val alfa = if (conPeso && e.peso != PesoGauss.HERMITE) numero(CampoInteg.ALFA, e.alfa) else 0.0
            val beta = if (conPeso && e.peso == PesoGauss.JACOBI) numero(CampoInteg.BETA, e.beta) else 0.0
            if (conPeso) {
                GaussPeso.problema(e.peso, alfa, beta)?.let { throw FalloCampo(if (it.startsWith("β")) CampoInteg.BETA else CampoInteg.ALFA, Motivo.Texto(it.substringAfter("debe ").let { r -> "debe $r" })) }
            }
            val nodos = if (ParametroId.NUM_NODOS in usa) {
                entero(CampoInteg.NODOS, e.nodos).also { k ->
                    if (k !in 1..GaussPeso.N_MAXIMO) throw FalloCampo(CampoInteg.NODOS, Motivo.Texto("debe estar entre 1 y ${GaussPeso.N_MAXIMO}"))
                }
            } else 0
            return PlanInteg(e.metodo, f, a, b, n, parametros, omega, e.seno, singular, puntos, salida, montecarlo, saltos, e.peso, alfa, beta, nodos) to null
        } catch (x: FalloCampo) {
            return null to Fallo(x.campo, x.motivo)
        }
    }

    private fun campoDe(e: ErrorNumerico.ParametroInvalido) = when {
        "absoluta" in e.parametro -> CampoInteg.TOL_ABS
        "relativa" in e.parametro -> CampoInteg.TOL_REL
        "subdivisiones" in e.parametro -> CampoInteg.MAX_SUB
        else -> CampoInteg.NIVELES
    }
}

/** Módulo Integrales 1D (SPEC §6): valida el formulario, calcula en segundo plano (cancelable) y prepara las gráficas. */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploIntegralesNombrado(@StringRes val nombre: Int, val operacion: MetodoId, val ajuste: (EntradaInteg) -> EntradaInteg = { it }) {
    GAUSS_KRONROD(R.string.ig_ej_gauss_kronrod, MetodoId.INTEG_GK_ADAPTATIVO),
    SIMPSON(R.string.ig_ej_simpson, MetodoId.INTEG_SIMPSON_13),
    SINGULAR(R.string.ig_ej_singular, MetodoId.INTEG_TANH_SINH),
    RECTA(R.string.ig_ej_recta, MetodoId.INTEG_INFINITOS),
    OSCILATORIA(R.string.ig_ej_oscilatoria, MetodoId.INTEG_FILON),
    PRINCIPAL(R.string.ig_ej_principal, MetodoId.INTEG_VALOR_PRINCIPAL),
    ACUMULADA(R.string.ig_ej_acumulada, MetodoId.INTEG_ACUMULADA),
    MONTE_CARLO(R.string.ig_ej_monte_carlo, MetodoId.INTEG_MONTE_CARLO),
}

/** Qué muestra cada ejemplo. */
val EjemploIntegralesNombrado.queMuestra: Int
    get() = when (this) {
    EjemploIntegralesNombrado.GAUSS_KRONROD -> R.string.ig_qm_gauss_kronrod
    EjemploIntegralesNombrado.SIMPSON -> R.string.ig_qm_simpson
    EjemploIntegralesNombrado.SINGULAR -> R.string.ig_qm_singular
    EjemploIntegralesNombrado.RECTA -> R.string.ig_qm_recta
    EjemploIntegralesNombrado.OSCILATORIA -> R.string.ig_qm_oscilatoria
    EjemploIntegralesNombrado.PRINCIPAL -> R.string.ig_qm_principal
    EjemploIntegralesNombrado.ACUMULADA -> R.string.ig_qm_acumulada
    EjemploIntegralesNombrado.MONTE_CARLO -> R.string.ig_qm_monte_carlo
    }

class IntegralesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    /** Fase 30D: la minigráfica de f(x) con [a, b] marcado (solo si el método usa el intervalo). */
    fun preparaVista(e: EntradaInteg) = es.rafael.calcnumerica.nativa.dominio.VistaPreviaFuncion.preparar(
        e.funcion, "x", e.a.takeIf { ParametroId.INTERVALO in e.metodo.parametros }, e.b.takeIf { ParametroId.INTERVALO in e.metodo.parametros }, null, sesion.interprete.contexto,
    )

    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoInteg())
    val estado: StateFlow<EstadoInteg> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaInteg) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.INTEGRALES)?.let { m -> cambiar(_estado.value.entrada.copy(metodo = m)) }
    }

    /**
     * Fase 28G: lo que otro módulo dejó con «Abrir en…»: la función y su intervalo. Si el método elegido no integra en [a, b] (Gauss con peso, la
     * oscilatoria o los límites infinitos), se pasa al adaptativo de Gauss-Kronrod. Devuelve si había algo.
     */
    fun recibirApertura(): Boolean {
        val ap = sesion.tomarApertura(DestinoApertura.INTEGRALES) as? Apertura.Funcion ?: return false
        val e = _estado.value.entrada
        val enIntervalo = ParametroId.INTERVALO in e.metodo.parametros && e.metodo !in setOf(MetodoId.INTEG_OSCILATORIA_INFINITA, MetodoId.INTEG_INFINITOS)
        val nueva = e.copy(
            metodo = if (enIntervalo) e.metodo else MetodoId.INTEG_GK_ADAPTATIVO, funcion = ap.expresion,
            a = ap.a ?: e.a, b = ap.b ?: e.b, puntosEspeciales = "",
        )
        _estado.update { it.copy(entrada = nueva, salida = SalidaInteg.Nada) }
        return true
    }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Un ejemplo del método elegido (con n adecuado a la regla): la gaussiana, una singularidad, la recta real, una oscilación, un valor principal o la acumulada de cos. */
    fun ejemplo() {
        val e = _estado.value.entrada
        val n = if (e.metodo == MetodoId.INTEG_SIMPSON_38) "9" else "8"
        cambiar(
            when (e.metodo) {
                MetodoId.INTEG_TANH_SINH -> e.copy(funcion = "1/sqrt(x)", a = "0", b = "1", puntosEspeciales = "")
                MetodoId.INTEG_INFINITOS -> e.copy(funcion = "exp(-x^2)", a = "-inf", b = "inf")
                MetodoId.INTEG_FILON -> e.copy(funcion = "exp(x)", a = "0", b = "1", omega = "1000", seno = false, n = "16")
                MetodoId.INTEG_VALOR_PRINCIPAL -> e.copy(funcion = "exp(x)", a = "-1", b = "1", singular = "0")
                MetodoId.INTEG_ACUMULADA -> e.copy(funcion = "cos(x)", a = "0", b = "2*pi", puntosSalida = "101")
                MetodoId.INTEG_MONTE_CARLO -> e.copy(funcion = "exp(-x^2)", a = "0", b = "1", muestras = "100000", semilla = "1")
                // fase 28B: ∫ e^(−x²)·cos x = √π·e^(−1/4); 28C: ∫₀^∞ sin(x)/x = π/2
                MetodoId.INTEG_GAUSS_PESO -> e.copy(funcion = "cos(x)", peso = PesoGauss.HERMITE, nodos = "20")
                MetodoId.INTEG_OSCILATORIA_INFINITA -> e.copy(funcion = "1/x", a = "0", b = "inf", omega = "1", seno = true)
                else -> e.copy(funcion = "exp(-x^2)", a = "0", b = "1", n = n, puntosEspeciales = "")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploIntegralesNombrado) {
        cambiar(_estado.value.entrada.copy(metodo = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("integral")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    /** Fase 21L: el problema escrito para el asistente: f y [a, b] (con «inf» si es infinito). */
    fun problemaAsistente(): ProblemaAsistente {
        val e = _estado.value.entrada
        val contexto = sesion.interprete.contexto
        if (e.funcion.isBlank()) return ProblemaAsistente(AreaAsistente.INTEGRALES, null, "falta la función")
        val f = InterpreteRaices.compilar(e.funcion, contexto) ?: return ProblemaAsistente(AreaAsistente.INTEGRALES, null, "la función no se entiende")
        val a = InterpreteInteg.limiteInfinito(e.a) ?: InterpreteRaices.escalar(e.a, contexto) ?: return ProblemaAsistente(AreaAsistente.INTEGRALES, null, "falta el límite a")
        val b = InterpreteInteg.limiteInfinito(e.b) ?: InterpreteRaices.escalar(e.b, contexto) ?: return ProblemaAsistente(AreaAsistente.INTEGRALES, null, "falta el límite b")
        return ProblemaAsistente(AreaAsistente.INTEGRALES, { ctx -> Asistente.sondearIntegral(f, a, b, ctx) })
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteInteg.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaInteg.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaInteg.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { graficos(plan, fin.resultado) }
            _estado.update { it.copy(salida = SalidaInteg.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, entrada = entrada), enCurso = false) }
        }
    }

    private fun graficos(plan: PlanInteg, r: Resultado<ConSalidas>): List<GraficoInteg> {
        val exito = (r as? Resultado.Exito<*>)?.valor
        if (exito is Acumulada) {
            return listOfNotNull(GraficosInteg.acumulada(exito.x, exito.f, plan.f)?.let { GraficoInteg(R.string.ig_grafica_acumulada, it, "ig_grafica_acumulada") })
        }
        val integral = exito as? Integral
        // en una regla compuesta, la «partición» son sus n subintervalos (si caben)
        val bordes = integral?.bordes?.takeIf { it.isNotEmpty() }
            ?: if (integral != null && plan.n in 1..150 && plan.metodo in REGLAS_INTEGRACION) DoubleArray(plan.n + 1) { plan.a + (plan.b - plan.a) * it / plan.n } else DoubleArray(0)
        val finito = plan.a.isFinite() && plan.b.isFinite()
        return listOfNotNull(
            GraficosInteg.convergencia(plan.metodo, r.traza)?.takeIf { plan.puntosEspeciales.isEmpty() }?.let { GraficoInteg(R.string.ig_grafica_convergencia, it, "ig_grafica_convergencia") },
            if (finito) GraficosInteg.funcion(plan.f, plan.a, plan.b, bordes)?.let { GraficoInteg(R.string.ig_grafica_funcion, it, "ig_grafica_funcion") } else null,
        )
    }

}
