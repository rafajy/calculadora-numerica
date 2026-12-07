package es.rafael.calcnumerica.nativa.ui.comparaciones

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.Candidato
import es.rafael.calcnumerica.core.common.ComparacionMetodos
import es.rafael.calcnumerica.core.common.Comparador
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.AnalisisSensibilidad
import es.rafael.calcnumerica.core.common.LaboratorioConvergencia
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.common.primerEscalar
import es.rafael.calcnumerica.core.deriv.Derivacion
import es.rafael.calcnumerica.core.deriv.ParametrosDerivada
import es.rafael.calcnumerica.core.deriv.PasoComplejo
import es.rafael.calcnumerica.core.deriv.Richardson
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.ode.Comparativa
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.quad.Compuestas
import es.rafael.calcnumerica.core.quad.GaussKronrodAdaptativo
import es.rafael.calcnumerica.core.quad.GaussKronrodGlobal
import es.rafael.calcnumerica.core.quad.ParametrosIntegral
import es.rafael.calcnumerica.core.quad.Romberg
import es.rafael.calcnumerica.core.quad.SimpsonAdaptativo
import es.rafael.calcnumerica.core.quad.TanhSinh
import es.rafael.calcnumerica.core.roots.Brent
import es.rafael.calcnumerica.core.roots.ComparadorRaices
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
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
import kotlin.math.abs

/** Qué se hace con el problema. */
enum class Herramienta(@StringRes val nombre: Int) {
    COMPARAR(R.string.cp_comparar), SENSIBILIDAD(R.string.cp_sensibilidad), CONVERGENCIA(R.string.cp_convergencia)
}

/** De qué módulo es el problema. El laboratorio de convergencia no tiene raíces (su orden está en la comparación). */
enum class AreaCmp(@StringRes val nombre: Int) {
    RAICES(R.string.cp_area_raices), DERIVADAS(R.string.cp_area_derivadas), INTEGRALES(R.string.cp_area_integrales), EDO(R.string.cp_area_edo);

    fun admite(h: Herramienta) = !(this == RAICES && h == Herramienta.CONVERGENCIA)
}

/** Los métodos que se pueden estudiar en el laboratorio de convergencia, con su orden teórico. */
object MetodosLaboratorio {
    fun de(area: AreaCmp): List<MetodoId> = when (area) {
        AreaCmp.RAICES -> emptyList()
        AreaCmp.DERIVADAS -> listOf(MetodoId.DERIV_DIFERENCIAS)
        AreaCmp.INTEGRALES -> Compuestas.METODOS
        AreaCmp.EDO -> Integrador.METODOS.filter { !Integrador.esAdaptativo(it) }
    }

    fun orden(m: MetodoId, precision: Int): Int = when {
        m == MetodoId.DERIV_DIFERENCIAS -> precision
        m in Compuestas.METODOS -> Compuestas.orden(m)
        else -> Integrador.orden(m)
    }
}

/** El formulario (todo texto; se valida al calcular). */
data class EntradaCmp(
    val herramienta: Herramienta = Herramienta.COMPARAR,
    val area: AreaCmp = AreaCmp.RAICES,
    /** f(x) en raíces, derivadas e integrales. */
    val funcion: String = "x^3 - 2*x - 5",
    val a: String = "2",
    val b: String = "3",
    /** x₀ (raíces, opcional) o el punto donde se deriva. */
    val punto: String = "",
    val ecuacion: String = "y' = -2*t*y",
    val y0: String = "1",
    val t0: String = "0",
    val t1: String = "1",
    val h: String = "0.1",
    val parametro: String = "a",
    val desde: String = "1",
    val hasta: String = "2",
    val puntos: String = "11",
    val metodo: MetodoId = MetodoId.INTEG_TRAPECIO,
    val precision: String = "2",
    val niveles: String = "8",
    /** n inicial (integrales, EDO) o h inicial (derivadas). */
    val inicial: String = "2",
    val exacto: String = "",
)

enum class CampoCmp(@StringRes val nombre: Int) {
    FUNCION(R.string.cp_funcion), A(R.string.cp_a), B(R.string.cp_b), PUNTO(R.string.cp_punto), ECUACION(R.string.cp_ecuacion), Y0(R.string.cp_y0),
    T0(R.string.cp_t0), T1(R.string.cp_t1), H(R.string.cp_h), PARAMETRO(R.string.cp_parametro), DESDE(R.string.cp_desde), HASTA(R.string.cp_hasta),
    PUNTOS(R.string.cp_puntos), PRECISION(R.string.cp_precision), NIVELES(R.string.cp_niveles), INICIAL(R.string.cp_inicial), EXACTO(R.string.cp_exacto),
}

sealed interface SalidaCmp {
    data object Nada : SalidaCmp
    data class ErrorEntrada(val campo: CampoCmp, val motivo: Motivo) : SalidaCmp
    data class Terminada(val herramienta: Herramienta, val area: AreaCmp, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaCmp? = null) : SalidaCmp
}

data class EstadoCmp(val entrada: EntradaCmp = EntradaCmp(), val salida: SalidaCmp = SalidaCmp.Nada, val enCurso: Boolean = false)

internal fun interface PlanCmp {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas>
}

/** Valida el formulario y prepara el cálculo con LOS MISMOS métodos y datos que usan los módulos. */
internal object InterpreteCmp {
    private class FalloCampo(val campo: CampoCmp, val motivo: Motivo) : ExcepcionLigera(null)

    /** Métodos de integración que se comparan (con los datos por omisión de su módulo). */
    val INTEGRALES = listOf(
        MetodoId.INTEG_SIMPSON_13, MetodoId.INTEG_GAUSS_LEGENDRE5, MetodoId.INTEG_SIMPSON_ADAPTATIVO, MetodoId.INTEG_ROMBERG,
        MetodoId.INTEG_GK_ADAPTATIVO, MetodoId.INTEG_GK_GLOBAL, MetodoId.INTEG_TANH_SINH,
    )

    /** Esquemas de EDO que se comparan (la comparativa admite de 2 a 4). */
    val EDO = listOf(MetodoId.EDO_EULER, MetodoId.EDO_RK4, MetodoId.EDO_AB4_AM4, MetodoId.EDO_RK45)

    val DERIVADAS = listOf(MetodoId.DERIV_DIFERENCIAS, MetodoId.DERIV_RICHARDSON, MetodoId.DERIV_PASO_COMPLEJO)

    /** Una integral con el método [m] y los parámetros de su módulo (n = 100 en las reglas compuestas; GL5, 10 paneles). */
    fun integrar(m: MetodoId, f: FuncionEscalar, a: Double, b: Double, ctx: ContextoCalculo): Resultado<ConSalidas> {
        val p = ParametrosIntegral()
        return when (m) {
            MetodoId.INTEG_SIMPSON_13 -> Compuestas.integrar(m, f, a, b, 100, ctx)
            MetodoId.INTEG_GAUSS_LEGENDRE5 -> Compuestas.integrar(m, f, a, b, 10, ctx)
            MetodoId.INTEG_SIMPSON_ADAPTATIVO -> SimpsonAdaptativo.integrar(f, a, b, p, ctx)
            MetodoId.INTEG_ROMBERG -> Romberg.integrar(f, a, b, p, ctx)
            MetodoId.INTEG_GK_ADAPTATIVO -> GaussKronrodAdaptativo.integrar(f, a, b, p, ctx)
            MetodoId.INTEG_GK_GLOBAL -> GaussKronrodGlobal.integrar(f, a, b, p, ctx)
            MetodoId.INTEG_TANH_SINH -> TanhSinh.integrar(f, a, b, p, ctx)
            else -> error("$m no se compara")
        }
    }

    fun planear(e: EntradaCmp, contexto: Contexto): Pair<PlanCmp?, Pair<CampoCmp, Motivo>?> = try {
        planearOLanzar(e, contexto) to null
    } catch (f: FalloCampo) {
        null to (f.campo to f.motivo)
    }

    private fun numero(campo: CampoCmp, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun opcional(campo: CampoCmp, texto: String, contexto: Contexto): Double? = if (texto.isBlank()) null else numero(campo, texto, contexto)

    private fun entero(campo: CampoCmp, texto: String, min: Int, max: Int): Int {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val v = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
        if (v !in min..max) throw FalloCampo(campo, Motivo.Texto("debe estar entre $min y $max"))
        return v
    }

    /** f compilada en las variables [variables] (x, y el parámetro si lo hay). */
    private fun compilar(texto: String, variables: List<String>, contexto: Contexto) = when (val r = if (texto.isBlank()) throw FalloCampo(CampoCmp.FUNCION, Motivo.Falta) else CompiladorReal.compilar(texto.trim().removePrefix("f(x) =").removePrefix("y =").trim(), variables, contexto)) {
        is Analizado.Ok -> r.valor
        is Analizado.Error -> throw FalloCampo(CampoCmp.FUNCION, Motivo.Texto(r.error.mensaje))
    }

    /** El sistema de la EDO; con [parametro] = valor, en una copia del contexto donde el parámetro es una constante. */
    private fun sistema(texto: String, contexto: Contexto, parametro: Pair<String, Double>? = null): SistemaEdo {
        if (texto.isBlank()) throw FalloCampo(CampoCmp.ECUACION, Motivo.Falta)
        val c = if (parametro == null) contexto else Contexto().also {
            it.modoAngulo = contexto.modoAngulo
            Interprete(it).restaurar(contexto.exportarDefiniciones())
            it.definirConstante(parametro.first, Valor.Escalar(parametro.second))
        }
        return when (val r = ParserSistema.analizar(texto, c)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> throw FalloCampo(CampoCmp.ECUACION, Motivo.Texto(r.error.mensaje))
        }
    }

    private fun estadoInicial(e: EntradaCmp, s: SistemaEdo, contexto: Contexto): DoubleArray {
        val partes = e.y0.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (partes.size != s.dimension) throw FalloCampo(CampoCmp.Y0, Motivo.Texto("hacen falta ${s.dimension} valores (${s.nombres.joinToString(", ")})"))
        return DoubleArray(partes.size) { numero(CampoCmp.Y0, partes[it], contexto) }
    }

    private fun parametroValido(e: EntradaCmp, contexto: Contexto, reservados: Set<String>): String {
        val p = e.parametro.trim()
        if (p.isEmpty()) throw FalloCampo(CampoCmp.PARAMETRO, Motivo.Falta)
        contexto.motivoNombreInvalido(p)?.let { throw FalloCampo(CampoCmp.PARAMETRO, Motivo.Texto(it)) }
        if (p in reservados) throw FalloCampo(CampoCmp.PARAMETRO, Motivo.Texto("«$p» ya es la variable del problema"))
        return p
    }

    private fun planearOLanzar(e: EntradaCmp, contexto: Contexto): PlanCmp {
        if (!e.area.admite(e.herramienta)) throw FalloCampo(CampoCmp.FUNCION, Motivo.Texto("el laboratorio de convergencia no está para raíces: el orden de cada método sale en «Comparar métodos»"))
        return when (e.herramienta) {
            Herramienta.COMPARAR -> comparar(e, contexto)
            Herramienta.SENSIBILIDAD -> sensibilidad(e, contexto)
            Herramienta.CONVERGENCIA -> convergencia(e, contexto)
        }
    }

    private fun intervalo(e: EntradaCmp, contexto: Contexto): Pair<Double, Double> {
        val a = numero(CampoCmp.A, e.a, contexto)
        val b = numero(CampoCmp.B, e.b, contexto)
        if (!(b > a)) throw FalloCampo(CampoCmp.B, Motivo.Texto("debe ser mayor que a"))
        return a to b
    }

    private fun tiempos(e: EntradaCmp, contexto: Contexto): Pair<Double, Double> {
        val t0 = numero(CampoCmp.T0, e.t0, contexto)
        val t1 = numero(CampoCmp.T1, e.t1, contexto)
        if (t0 == t1) throw FalloCampo(CampoCmp.T1, Motivo.Texto("debe ser distinto de t₀"))
        return t0 to t1
    }

    private fun comparar(e: EntradaCmp, contexto: Contexto): PlanCmp = when (e.area) {
        AreaCmp.RAICES -> {
            val f = compilar(e.funcion, listOf("x"), contexto)
            val (a, b) = intervalo(e, contexto)
            val x0 = opcional(CampoCmp.PUNTO, e.punto, contexto)
            PlanCmp { ctx -> ComparadorRaices.comparar(FuncionEscalar { f.evaluar(doubleArrayOf(it)) }, a, b, x0, ParametrosRaiz(), ctx) }
        }
        AreaCmp.DERIVADAS -> {
            val fuente = e.funcion.trim()
            val f = compilar(fuente, listOf("x"), contexto)
            val x = numero(CampoCmp.PUNTO, e.punto, contexto)
            val fe = FuncionEscalar { f.evaluar(doubleArrayOf(it)) }
            PlanCmp { ctx ->
                val candidatos = DERIVADAS.map { m ->
                    Candidato<ConSalidas>(m, Trabajo { c ->
                        when (m) {
                            MetodoId.DERIV_DIFERENCIAS -> Derivacion.derivar(fe, x, ParametrosDerivada(), c)
                            MetodoId.DERIV_RICHARDSON -> Richardson.derivar(fe, x, 1, null, 10, c)
                            else -> PasoComplejo.derivar(fuente, listOf("x"), doubleArrayOf(x), 0, contexto, c)
                        }
                    })
                }
                Resultado.exito(ComparacionMetodos(Comparador.comparar(candidatos, ctx, Comparador.POR_ERROR_ESTIMADO, ::distanciaEscalar)), CriterioParada.MetodoDirecto, MetodoId.COMPARACION_METODOS)
            }
        }
        AreaCmp.INTEGRALES -> {
            val f = compilar(e.funcion, listOf("x"), contexto)
            val (a, b) = intervalo(e, contexto)
            val fe = FuncionEscalar { f.evaluar(doubleArrayOf(it)) }
            PlanCmp { ctx ->
                val candidatos = INTEGRALES.map { m -> Candidato<ConSalidas>(m, Trabajo { c -> integrar(m, fe, a, b, c) }) }
                Resultado.exito(ComparacionMetodos(Comparador.comparar(candidatos, ctx, Comparador.POR_ERROR_ESTIMADO, ::distanciaEscalar)), CriterioParada.MetodoDirecto, MetodoId.COMPARACION_METODOS)
            }
        }
        AreaCmp.EDO -> {
            val s = sistema(e.ecuacion, contexto)
            val y0 = estadoInicial(e, s, contexto)
            val (t0, t1) = tiempos(e, contexto)
            val h = numero(CampoCmp.H, e.h, contexto)
            if (!(h > 0)) throw FalloCampo(CampoCmp.H, Motivo.Texto("debe ser positivo"))
            PlanCmp { ctx -> Comparativa.comparar(EDO, s, t0, t1, y0, OpcionesEdo(paso = h), ctx) }
        }
    }

    private fun sensibilidad(e: EntradaCmp, contexto: Contexto): PlanCmp {
        val desde = numero(CampoCmp.DESDE, e.desde, contexto)
        val hasta = numero(CampoCmp.HASTA, e.hasta, contexto)
        val n = entero(CampoCmp.PUNTOS, e.puntos, 1, AnalisisSensibilidad.MAX_PUNTOS)
        if (n > 1 && !(hasta > desde)) throw FalloCampo(CampoCmp.HASTA, Motivo.Texto("debe ser mayor que el inicio"))
        return when (e.area) {
            AreaCmp.RAICES, AreaCmp.DERIVADAS, AreaCmp.INTEGRALES -> {
                val p = parametroValido(e, contexto, setOf("x"))
                val f = compilar(e.funcion, listOf("x", p), contexto)
                fun fp(v: Double) = FuncionEscalar { f.evaluar(doubleArrayOf(it, v)) }
                when (e.area) {
                    AreaCmp.RAICES -> {
                        val (a, b) = intervalo(e, contexto)
                        PlanCmp { ctx -> AnalisisSensibilidad.barrer(p, desde, hasta, n, MetodoId.BRENT, { v -> Trabajo { c -> Brent.resolver(fp(v), a, b, ParametrosRaiz(), c) } }, ctx = ctx) }
                    }
                    AreaCmp.DERIVADAS -> {
                        val x = numero(CampoCmp.PUNTO, e.punto, contexto)
                        PlanCmp { ctx -> AnalisisSensibilidad.barrer(p, desde, hasta, n, MetodoId.DERIV_DIFERENCIAS, { v -> Trabajo { c -> Derivacion.derivar(fp(v), x, ParametrosDerivada(), c) } }, ctx = ctx) }
                    }
                    else -> {
                        val (a, b) = intervalo(e, contexto)
                        PlanCmp { ctx -> AnalisisSensibilidad.barrer(p, desde, hasta, n, MetodoId.INTEG_GK_GLOBAL, { v -> Trabajo { c -> GaussKronrodGlobal.integrar(fp(v), a, b, ParametrosIntegral(), c) } }, ctx = ctx) }
                    }
                }
            }
            AreaCmp.EDO -> {
                val s0 = sistema(e.ecuacion, contexto, (e.parametro.trim().ifEmpty { "a" }) to desde)
                val p = parametroValido(e, contexto, s0.nombres.toSet() + "t")
                val y0 = estadoInicial(e, s0, contexto)
                val (t0, t1) = tiempos(e, contexto)
                PlanCmp { ctx ->
                    AnalisisSensibilidad.barrer(
                        p, desde, hasta, n, MetodoId.EDO_RK45,
                        { v -> Trabajo { c -> Integrador.resolver(MetodoId.EDO_RK45, sistema(e.ecuacion, contexto, p to v), t0, t1, y0, OpcionesEdo(comprobar = false), c) } },
                        valor = { (it as SolucionEdo).final()[0] },
                        ctx = ctx,
                    )
                }
            }
        }
    }

    private fun convergencia(e: EntradaCmp, contexto: Contexto): PlanCmp {
        val niveles = entero(CampoCmp.NIVELES, e.niveles, 2, LaboratorioConvergencia.MAX_NIVELES)
        val exacto = opcional(CampoCmp.EXACTO, e.exacto, contexto)
        val metodos = MetodosLaboratorio.de(e.area)
        val m = e.metodo.takeIf { it in metodos } ?: metodos.first()
        return when (e.area) {
            AreaCmp.DERIVADAS -> {
                val f = compilar(e.funcion, listOf("x"), contexto)
                val x = numero(CampoCmp.PUNTO, e.punto, contexto)
                val p = entero(CampoCmp.PRECISION, e.precision, 2, 8)
                if (p % 2 != 0) throw FalloCampo(CampoCmp.PRECISION, Motivo.Texto("en la diferencia centrada debe ser par (2, 4, 6 u 8)"))
                val h0 = numero(CampoCmp.INICIAL, e.inicial, contexto)
                if (!(h0 > 0)) throw FalloCampo(CampoCmp.INICIAL, Motivo.Texto("el paso inicial debe ser positivo"))
                val fe = FuncionEscalar { f.evaluar(doubleArrayOf(it)) }
                PlanCmp { ctx ->
                    LaboratorioConvergencia.estudiar(
                        m, p, niveles, paso = { k -> h0 / (1L shl k) to null },
                        aproximar = { h, _ -> Trabajo { c -> Derivacion.derivar(fe, x, ParametrosDerivada(precision = p, h = h), c) } },
                        referencia = exacto, ctx = ctx,
                    )
                }
            }
            AreaCmp.INTEGRALES -> {
                val f = compilar(e.funcion, listOf("x"), contexto)
                val (a, b) = intervalo(e, contexto)
                val n0 = entero(CampoCmp.INICIAL, e.inicial, 1, 100_000)
                if (n0 % Compuestas.multiplo(m) != 0) throw FalloCampo(CampoCmp.INICIAL, Motivo.Texto("con esta regla, n debe ser múltiplo de ${Compuestas.multiplo(m)}"))
                if ((n0.toLong() shl (niveles - 1)) > Compuestas.N_MAXIMO) throw FalloCampo(CampoCmp.NIVELES, Motivo.Texto("el último nivel pasaría de ${Compuestas.N_MAXIMO} subintervalos"))
                val fe = FuncionEscalar { f.evaluar(doubleArrayOf(it)) }
                PlanCmp { ctx ->
                    LaboratorioConvergencia.estudiar(
                        m, Compuestas.orden(m), niveles, paso = { k -> val n = n0.toLong() shl k; (b - a) / n to n },
                        aproximar = { _, n -> Trabajo { c -> Compuestas.integrar(m, fe, a, b, n!!.toInt(), c) } },
                        referencia = exacto, ctx = ctx,
                    )
                }
            }
            else -> {
                val s = sistema(e.ecuacion, contexto)
                val y0 = estadoInicial(e, s, contexto)
                val (t0, t1) = tiempos(e, contexto)
                val n0 = entero(CampoCmp.INICIAL, e.inicial, 1, 100_000)
                if ((n0.toLong() shl (niveles - 1)) > 1_000_000L) throw FalloCampo(CampoCmp.NIVELES, Motivo.Texto("el último nivel pasaría de 10⁶ pasos"))
                PlanCmp { ctx ->
                    LaboratorioConvergencia.estudiar(
                        m, Integrador.orden(m), niveles, paso = { k -> val n = n0.toLong() shl k; abs(t1 - t0) / n to n },
                        aproximar = { h, _ -> Trabajo { c -> Integrador.resolver(m, s, t0, t1, y0, OpcionesEdo(paso = h, comprobar = false), c) } },
                        referencia = exacto, valor = { (it as SolucionEdo).final()[0] }, ctx = ctx,
                    )
                }
            }
        }
    }

    private fun distanciaEscalar(a: ConSalidas, b: ConSalidas): Double {
        val x = primerEscalar(a) ?: return Double.NaN
        val y = primerEscalar(b) ?: return Double.NaN
        return abs(x - y)
    }
}

/** Ejemplos que rellenan el formulario para cada herramienta y área. */
internal object EjemplosCmp {
    fun aplicar(e: EntradaCmp): EntradaCmp = when (e.herramienta) {
        Herramienta.COMPARAR -> when (e.area) {
            AreaCmp.RAICES -> e.copy(funcion = "x^3 - 2*x - 5", a = "2", b = "3", punto = "")
            AreaCmp.DERIVADAS -> e.copy(funcion = "sin(x)*exp(x)", punto = "1")
            AreaCmp.INTEGRALES -> e.copy(funcion = "exp(-x^2)", a = "0", b = "1")
            AreaCmp.EDO -> e.copy(ecuacion = "y' = -2*t*y", y0 = "1", t0 = "0", t1 = "1", h = "0.1")
        }
        Herramienta.SENSIBILIDAD -> when (e.area) {
            AreaCmp.RAICES -> e.copy(funcion = "x^2 - a", a = "0", b = "10", parametro = "a", desde = "1", hasta = "9", puntos = "9")
            AreaCmp.DERIVADAS -> e.copy(funcion = "sin(a*x)", punto = "1", parametro = "a", desde = "0.5", hasta = "2", puntos = "7")
            AreaCmp.INTEGRALES -> e.copy(funcion = "exp(a*x)", a = "0", b = "1", parametro = "a", desde = "0.5", hasta = "2", puntos = "7")
            AreaCmp.EDO -> e.copy(ecuacion = "y' = -k*y", y0 = "1", t0 = "0", t1 = "1", parametro = "k", desde = "0.5", hasta = "2", puntos = "7")
        }
        Herramienta.CONVERGENCIA -> when (e.area) {
            AreaCmp.RAICES -> e
            AreaCmp.DERIVADAS -> e.copy(funcion = "sin(x)", punto = "1", metodo = MetodoId.DERIV_DIFERENCIAS, precision = "2", inicial = "0.1", niveles = "20", exacto = "cos(1)")
            AreaCmp.INTEGRALES -> e.copy(funcion = "exp(x)", a = "0", b = "1", metodo = MetodoId.INTEG_TRAPECIO, inicial = "2", niveles = "8", exacto = "e - 1")
            AreaCmp.EDO -> e.copy(ecuacion = "y' = y", y0 = "1", t0 = "0", t1 = "1", metodo = MetodoId.EDO_RK4, inicial = "10", niveles = "6", exacto = "e")
        }
    }
}

/** Módulo Comparaciones (SPEC §15): comparar métodos, sensibilidad y laboratorio de convergencia, con tablas exportables. */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploComparacionesNombrado(@StringRes val nombre: Int, val herramienta: Herramienta, val area: AreaCmp) {
    RAICES(R.string.cp_ej_raices, Herramienta.COMPARAR, AreaCmp.RAICES),
    DERIVADAS(R.string.cp_ej_derivadas, Herramienta.COMPARAR, AreaCmp.DERIVADAS),
    INTEGRALES(R.string.cp_ej_integrales, Herramienta.COMPARAR, AreaCmp.INTEGRALES),
    EDO(R.string.cp_ej_edo, Herramienta.COMPARAR, AreaCmp.EDO),
    SENSIBILIDAD(R.string.cp_ej_sensibilidad, Herramienta.SENSIBILIDAD, AreaCmp.RAICES),
    ORDEN_TRAPECIO(R.string.cp_ej_orden_trapecio, Herramienta.CONVERGENCIA, AreaCmp.INTEGRALES),
    ORDEN_RK4(R.string.cp_ej_orden_rk4, Herramienta.CONVERGENCIA, AreaCmp.EDO),
}

/** Qué muestra cada ejemplo. */
val EjemploComparacionesNombrado.queMuestra: Int
    get() = when (this) {
    EjemploComparacionesNombrado.RAICES -> R.string.cp_qm_raices
    EjemploComparacionesNombrado.DERIVADAS -> R.string.cp_qm_derivadas
    EjemploComparacionesNombrado.INTEGRALES -> R.string.cp_qm_integrales
    EjemploComparacionesNombrado.EDO -> R.string.cp_qm_edo
    EjemploComparacionesNombrado.SENSIBILIDAD -> R.string.cp_qm_sensibilidad
    EjemploComparacionesNombrado.ORDEN_TRAPECIO -> R.string.cp_qm_orden_trapecio
    EjemploComparacionesNombrado.ORDEN_RK4 -> R.string.cp_qm_orden_rk4
    }

class ComparacionesViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope, alIniciarLargo = { sesion.hacerCopiaDeRecuperacion() })
    private val _estado = MutableStateFlow(EstadoCmp())
    val estado: StateFlow<EstadoCmp> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCmp) = _estado.update { it.copy(entrada = entrada) }

    /** Otra herramienta o área: se carga su ejemplo (y, en el laboratorio, su primer método). */
    fun elegir(herramienta: Herramienta = _estado.value.entrada.herramienta, area: AreaCmp = _estado.value.entrada.area) {
        val a = if (area.admite(herramienta)) area else AreaCmp.INTEGRALES
        val base = _estado.value.entrada.copy(herramienta = herramienta, area = a, exacto = "")
        val metodo = MetodosLaboratorio.de(a).firstOrNull() ?: base.metodo
        _estado.update { it.copy(entrada = EjemplosCmp.aplicar(base.copy(metodo = metodo)), salida = SalidaCmp.Nada) }
    }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() = _estado.update { it.copy(entrada = EjemplosCmp.aplicar(it.entrada)) }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploComparacionesNombrado) {
        cambiar(_estado.value.entrada.copy(herramienta = ej.herramienta, area = ej.area))
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("cmp")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val e = _estado.value.entrada
        val (plan, fallo) = InterpreteCmp.planear(e, sesion.interprete.contexto)
        if (plan == null) {
            val (campo, motivo) = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCmp.ErrorEntrada(campo, motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCmp.Nada, enCurso = true) }
        // comparar y barrer hacen muchos cálculos: es un cálculo largo (copia de recuperación antes)
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = true)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaCmp.Terminada(e.herramienta, e.area, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada = e), enCurso = false) }
        }
    }
}

/** Para las pruebas de diseño en dispositivo: el ejemplo de cada herramienta y área, y su resultado calculado sin ViewModel. */
object ResultadosDePrueba {
    fun ejemplo(e: EntradaCmp): EntradaCmp = EjemplosCmp.aplicar(e.copy(metodo = MetodosLaboratorio.de(e.area).firstOrNull() ?: e.metodo))

    fun calcular(e: EntradaCmp, contexto: Contexto, ctx: ContextoCalculo): Resultado<ConSalidas> =
        InterpreteCmp.planear(e, contexto).first?.ejecutar(ctx) ?: Resultado.fallo(ErrorNumerico.ParametroInvalido("entrada", "no válida"))
}
