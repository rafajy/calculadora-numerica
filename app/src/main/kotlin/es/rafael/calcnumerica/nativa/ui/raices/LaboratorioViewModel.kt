package es.rafael.calcnumerica.nativa.ui.raices

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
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
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.roots.ComparacionRaices
import es.rafael.calcnumerica.core.roots.ComparadorRaices
import es.rafael.calcnumerica.core.roots.FuncionConParametro
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.Halley
import es.rafael.calcnumerica.core.roots.Newton
import es.rafael.calcnumerica.core.roots.NewtonModificado
import es.rafael.calcnumerica.core.roots.NewtonNumerico
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.RegionesAtraccion
import es.rafael.calcnumerica.core.roots.Secante
import es.rafael.calcnumerica.core.roots.SensibilidadParametro
import es.rafael.calcnumerica.core.roots.SensibilidadRaiz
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
import kotlin.math.abs

/** Qué hace el laboratorio de raíces (SPEC §4 y §15). */
enum class ModoLab(@StringRes val nombre: Int) {
    COMPARAR(R.string.lab_modo_comparar),
    REGIONES(R.string.lab_modo_regiones),
    SENSIBILIDAD(R.string.lab_modo_sensibilidad),
}

/** Los métodos que se pueden lanzar desde muchos puntos iniciales (los que parten de un punto). */
internal val METODOS_REGIONES: List<MetodoId> = listOf(MetodoId.NEWTON_NUMERICO, MetodoId.NEWTON, MetodoId.HALLEY, MetodoId.SECANTE, MetodoId.NEWTON_MODIFICADO)

/** Los textos del formulario del laboratorio (se interpretan al calcular). */
data class EntradaLab(
    val modo: ModoLab = ModoLab.COMPARAR,
    val funcion: String = "",
    val a: String = "",
    val b: String = "",
    val x0: String = "",
    // regiones de atracción
    val metodo: MetodoId = MetodoId.NEWTON_NUMERICO,
    val derivada: String = "",
    val puntos: String = "400",
    // sensibilidad a un parámetro
    val parametro: String = "a",
    val desde: String = "",
    val hasta: String = "",
    val pasos: String = "20",
    val tolAbs: String = "1e-12",
    val tolRel: String = "1e-12",
    val maxIter: String = "100",
)

enum class CampoLab(@StringRes val nombre: Int) {
    FUNCION(R.string.rz_campo_funcion), A(R.string.rz_campo_a), B(R.string.rz_campo_b), X0(R.string.rz_campo_x0), DERIVADA(R.string.rz_campo_derivada),
    PUNTOS(R.string.lab_campo_puntos), PARAMETRO(R.string.lab_campo_parametro), DESDE(R.string.lab_campo_desde), HASTA(R.string.lab_campo_hasta), PASOS(R.string.lab_campo_pasos),
    TOL_ABS(R.string.rz_campo_tol_abs), TOL_REL(R.string.rz_campo_tol_rel), MAX_ITER(R.string.rz_campo_max_iter),
}

/** Una gráfica del resultado con su título y su etiqueta de prueba. */
class GraficoLab(@StringRes val titulo: Int, val escena: PlotScene, val etiqueta: String)

sealed interface SalidaLab {
    data object Nada : SalidaLab
    data class ErrorEntrada(val campo: CampoLab, val motivo: Motivo) : SalidaLab
    data class Terminada(val modo: ModoLab, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val graficos: List<GraficoLab>, val entrada: EntradaLab? = null) : SalidaLab
}

data class EstadoLab(val entrada: EntradaLab = EntradaLab(), val salida: SalidaLab = SalidaLab.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario de un modo del laboratorio. */
internal sealed interface PlanLab {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas>

    class Comparar(val f: FuncionEscalar, val a: Double, val b: Double, val x0: Double?, val p: ParametrosRaiz) : PlanLab {
        override fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = ComparadorRaices.comparar(f, a, b, x0, p, ctx)
    }

    class Regiones(val metodo: MetodoId, val f: FuncionEscalar, val derivada: FuncionEscalar?, val a: Double, val b: Double, val puntos: Int, val p: ParametrosRaiz) : PlanLab {
        override fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> =
            RegionesAtraccion.calcular({ x0, c -> desde(x0, c) }, a, b, puntos, ctx, nombreEs(metodo))

        fun desde(x0: Double, c: ContextoCalculo) = when (metodo) {
            MetodoId.NEWTON -> if (derivada != null) Newton.resolver(f, derivada, x0, p, c) else NewtonNumerico.resolver(f, x0, p, c)
            MetodoId.HALLEY -> Halley.resolver(f, null, null, x0, p, c)
            MetodoId.SECANTE -> Secante.resolver(f, x0, x0 + PASO_SECANTE * (1.0 + abs(x0)), p, c)
            MetodoId.NEWTON_MODIFICADO -> NewtonModificado.resolver(f, null, null, null, x0, p, c)
            else -> NewtonNumerico.resolver(f, x0, p, c)
        }

        companion object {
            fun nombreEs(m: MetodoId) = when (m) {
                MetodoId.NEWTON_NUMERICO -> "Newton numérico"
                MetodoId.NEWTON -> "Newton"
                MetodoId.HALLEY -> "Halley"
                MetodoId.SECANTE -> "La secante"
                MetodoId.NEWTON_MODIFICADO -> "Newton modificado"
                else -> m.name
            }

            /** La secante necesita un segundo punto: x₁ = x₀ + 0,01·(1 + |x₀|). */
            const val PASO_SECANTE = 0.01
        }
    }

    class Sensibilidad(val g: FuncionConParametro, val desde: Double, val hasta: Double, val pasos: Int, val x0: Double, val p: ParametrosRaiz) : PlanLab {
        override fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = SensibilidadParametro.barrido(g, desde, hasta, pasos, x0, p, ctx)
    }
}

internal object InterpreteLab {
    class Fallo(val campo: CampoLab, val motivo: Motivo)

    private class FalloCampo(val campo: CampoLab, val motivo: Motivo) : ExcepcionLigera(null)

    fun planear(entrada: EntradaLab, contexto: Contexto): Pair<PlanLab?, Fallo?> {
        try {
            fun numero(campo: CampoLab, texto: String, obligatorio: Boolean = true): Double? {
                if (texto.isBlank()) return if (obligatorio) throw FalloCampo(campo, Motivo.Falta) else null
                return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
            }
            fun entero(campo: CampoLab, texto: String, minimo: Int, maximo: Int): Int {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val n = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
                if (n !in minimo..maximo) throw FalloCampo(campo, Motivo.Texto("debe estar entre $minimo y $maximo"))
                return n
            }
            if (entrada.funcion.isBlank()) throw FalloCampo(CampoLab.FUNCION, Motivo.Falta)
            val tolAbs = numero(CampoLab.TOL_ABS, entrada.tolAbs)!!
            val tolRel = numero(CampoLab.TOL_REL, entrada.tolRel)!!
            val maxIter = entrada.maxIter.trim().toIntOrNull() ?: throw FalloCampo(CampoLab.MAX_ITER, if (entrada.maxIter.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
            val parametros = ParametrosRaiz(tolAbs, tolRel, maxIter)
            parametros.problema()?.let { throw FalloCampo(campoDe(it), Motivo.Texto(it.mensaje)) }

            if (entrada.modo == ModoLab.SENSIBILIDAD) {
                val nombre = entrada.parametro.trim()
                if (nombre.isEmpty()) throw FalloCampo(CampoLab.PARAMETRO, Motivo.Falta)
                val invalido = if (nombre == "x") "x es la variable de la función" else contexto.motivoNombreInvalido(nombre)
                if (invalido != null) throw FalloCampo(CampoLab.PARAMETRO, Motivo.Texto(invalido))
                val compilada = when (val r = CompiladorReal.compilar(entrada.funcion, listOf("x", nombre), contexto)) {
                    is Analizado.Ok -> r.valor
                    is Analizado.Error -> throw FalloCampo(CampoLab.FUNCION, Motivo.Texto(r.error.mensaje))
                }
                val desde = numero(CampoLab.DESDE, entrada.desde)!!
                val hasta = numero(CampoLab.HASTA, entrada.hasta)!!
                if (desde == hasta) throw FalloCampo(CampoLab.HASTA, Motivo.Texto("debe ser distinto de «desde»"))
                val pasos = entero(CampoLab.PASOS, entrada.pasos, 1, SensibilidadParametro.PASOS_MAXIMOS)
                val x0 = numero(CampoLab.X0, entrada.x0)!!
                val g = FuncionConParametro { x, l -> compilada.evaluar(doubleArrayOf(x, l)) }
                return PlanLab.Sensibilidad(g, desde, hasta, pasos, x0, parametros) to null
            }

            val f = InterpreteRaices.compilar(entrada.funcion, contexto) ?: throw FalloCampo(CampoLab.FUNCION, InterpreteRaices.motivoDeCompilacion(entrada.funcion, contexto))
            val a = numero(CampoLab.A, entrada.a)!!
            val b = numero(CampoLab.B, entrada.b)!!
            if (a == b) throw FalloCampo(CampoLab.B, Motivo.Texto("debe ser distinto de a"))
            if (entrada.modo == ModoLab.COMPARAR) return PlanLab.Comparar(f, a, b, numero(CampoLab.X0, entrada.x0, obligatorio = false), parametros) to null

            val usaDerivada = entrada.metodo == MetodoId.NEWTON && entrada.derivada.isNotBlank()
            val derivada = if (usaDerivada) {
                InterpreteRaices.compilar(entrada.derivada, contexto) ?: throw FalloCampo(CampoLab.DERIVADA, InterpreteRaices.motivoDeCompilacion(entrada.derivada, contexto))
            } else null
            val puntos = entero(CampoLab.PUNTOS, entrada.puntos, RegionesAtraccion.PUNTOS_MINIMOS, RegionesAtraccion.PUNTOS_MAXIMOS)
            return PlanLab.Regiones(entrada.metodo, f, derivada, a, b, puntos, parametros) to null
        } catch (e: FalloCampo) {
            return null to Fallo(e.campo, e.motivo)
        }
    }

    private fun campoDe(e: ErrorNumerico.ParametroInvalido) = when {
        "absoluta" in e.parametro -> CampoLab.TOL_ABS
        "relativa" in e.parametro -> CampoLab.TOL_REL
        "iteraciones" in e.parametro -> CampoLab.MAX_ITER
        else -> CampoLab.TOL_ABS
    }
}

/** Laboratorio de raíces: comparar métodos, regiones de atracción y sensibilidad a un parámetro. */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploLaboratorioNombrado(@StringRes val nombre: Int, val operacion: ModoLab, val ajuste: (EntradaLab) -> EntradaLab = { it }) {
    COMPARAR(R.string.lab_ej_comparar, ModoLab.COMPARAR),
    REGIONES(R.string.lab_ej_regiones, ModoLab.REGIONES),
    SENSIBILIDAD(R.string.lab_ej_sensibilidad, ModoLab.SENSIBILIDAD),
    COSENO(R.string.lab_ej_coseno, ModoLab.COMPARAR, { it.copy(funcion = "cos(x) - x", a = "0", b = "1", x0 = "0.5") }),
    SECANTE(R.string.lab_ej_secante, ModoLab.REGIONES, { it.copy(metodo = MetodoId.SECANTE) }),
    CUBICA(R.string.lab_ej_cubica, ModoLab.SENSIBILIDAD, { it.copy(funcion = "x^3 - 2*x - a", desde = "1", hasta = "10", x0 = "2") }),
}

/** Qué muestra cada ejemplo. */
val EjemploLaboratorioNombrado.queMuestra: Int
    get() = when (this) {
    EjemploLaboratorioNombrado.COMPARAR -> R.string.lab_qm_comparar
    EjemploLaboratorioNombrado.REGIONES -> R.string.lab_qm_regiones
    EjemploLaboratorioNombrado.SENSIBILIDAD -> R.string.lab_qm_sensibilidad
    EjemploLaboratorioNombrado.COSENO -> R.string.lab_qm_coseno
    EjemploLaboratorioNombrado.SECANTE -> R.string.lab_qm_secante
    EjemploLaboratorioNombrado.CUBICA -> R.string.lab_qm_cubica
    }

class LaboratorioViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoLab())
    val estado: StateFlow<EstadoLab> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaLab) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Un ejemplo para el modo elegido: la cúbica de Burden y Faires, x³ − x con Newton (tres raíces) y x² − a (la raíz cuadrada). */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.modo) {
                ModoLab.COMPARAR -> e.copy(funcion = "x^3-2*x-5", a = "2", b = "3", x0 = "2.5")
                ModoLab.REGIONES -> e.copy(funcion = "x^3-x", a = "-2", b = "2", metodo = MetodoId.NEWTON_NUMERICO, puntos = "401")
                ModoLab.SENSIBILIDAD -> e.copy(funcion = "x^2-a", parametro = "a", desde = "1", hasta = "4", pasos = "12", x0 = "1")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploLaboratorioNombrado) {
        cambiar(_estado.value.entrada.copy(modo = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre("lab")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteLab.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaLab.ErrorEntrada(fallo!!.campo, fallo.motivo), enCurso = false) }
            return
        }
        val inicioNs = System.nanoTime()
        _estado.update { it.copy(salida = SalidaLab.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val graficos = withContext(Dispatchers.Default) { graficos(fin.resultado) }
            _estado.update { it.copy(salida = SalidaLab.Terminada(entrada.modo, fin.resultado, (System.nanoTime() - inicioNs) / 1_000_000L, graficos, entrada = entrada), enCurso = false) }
        }
    }

    private fun graficos(r: Resultado<ConSalidas>): List<GraficoLab> {
        val v = (r as? Resultado.Exito<*>)?.valor ?: return emptyList()
        return when (v) {
            is ComparacionRaices -> {
                val series = v.comparacion.filas.map { if (it.exito) (it.resultado.traza ?: Traza(emptyList(), emptyList())) else Traza(emptyList(), emptyList()) }
                listOfNotNull(GraficosRaiz.convergencia(series)?.let { GraficoLab(R.string.lab_grafica_convergencia, it, "lab_grafica_convergencia") })
            }
            is RegionesAtraccion -> listOfNotNull(GraficosRaiz.regiones(v)?.let { GraficoLab(R.string.lab_grafica_regiones, it, "lab_grafica_regiones") })
            is SensibilidadRaiz -> {
                val (raiz, condicion) = GraficosRaiz.sensibilidad(v)
                listOfNotNull(
                    raiz?.let { GraficoLab(R.string.lab_grafica_raiz, it, "lab_grafica_raiz") },
                    condicion?.let { GraficoLab(R.string.lab_grafica_condicion, it, "lab_grafica_condicion") },
                )
            }
            else -> emptyList()
        }
    }
}
