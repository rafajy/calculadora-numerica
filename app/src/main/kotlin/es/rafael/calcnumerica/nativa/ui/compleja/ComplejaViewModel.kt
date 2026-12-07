package es.rafael.calcnumerica.nativa.ui.compleja

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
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
import es.rafael.calcnumerica.core.complex.CerosYPolos
import es.rafael.calcnumerica.core.complex.ContornoComplejo
import es.rafael.calcnumerica.core.complex.FuncionDeZ
import es.rafael.calcnumerica.core.complex.PuntoSingular
import es.rafael.calcnumerica.core.complex.VariableCompleja
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorComplejo
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Puntos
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

/** Las operaciones del módulo «Variable compleja» (fase 25C). */
enum class OperacionCompleja(@StringRes val nombre: Int, val metodo: MetodoId) {
    CONTORNO(R.string.vc_op_contorno, MetodoId.COMPLEJA_CONTORNO),
    RESIDUO(R.string.vc_op_residuo, MetodoId.COMPLEJA_RESIDUO),
    CEROS_POLOS(R.string.vc_op_ceros_polos, MetodoId.COMPLEJA_CEROS_POLOS),
    INTEGRAL_REAL(R.string.vc_op_integral_real, MetodoId.COMPLEJA_INTEGRAL_REAL);

    val usaContorno get() = this == CONTORNO || this == CEROS_POLOS
}

/** Los métodos del menú del módulo. */
val OPERACIONES_COMPLEJA: List<MetodoId> = OperacionCompleja.entries.map { it.metodo }

enum class TipoContorno(@StringRes val nombre: Int) { CIRCULO(R.string.vc_circulo), RECTANGULO(R.string.vc_rectangulo), PARAMETRICO(R.string.vc_parametrico) }

/** El formulario: f(z) en la variable z; el contorno; el punto del residuo; R de la integral real; la ventana del coloreado. */
data class EntradaCompleja(
    val operacion: OperacionCompleja = OperacionCompleja.CONTORNO,
    val funcion: String = "1/(z^2 + 1)",
    val tipo: TipoContorno = TipoContorno.CIRCULO,
    val centro: String = "i",
    val radio: String = "1",
    val x0: String = "-1", val x1: String = "1", val y0: String = "0.5", val y1: String = "2",
    val curva: String = "0.5*cos(t); 1 + 0.3*sin(t)",
    val tA: String = "0", val tB: String = "2*pi",
    val punto: String = "i",
    val r: String = "10",
    val vx0: String = "-2", val vx1: String = "2", val vy0: String = "-2", val vy1: String = "2",
)

enum class CampoCompleja(@StringRes val nombre: Int) {
    FUNCION(R.string.vc_funcion), CENTRO(R.string.vc_centro), RADIO(R.string.vc_radio), X0(R.string.vc_x0), X1(R.string.vc_x1), Y0(R.string.vc_y0), Y1(R.string.vc_y1),
    CURVA(R.string.vc_curva), T_A(R.string.vc_t_a), T_B(R.string.vc_t_b), PUNTO(R.string.vc_punto), BUSQUEDA(R.string.vc_r),
    VX0(R.string.vc_ventana), VX1(R.string.vc_ventana), VY0(R.string.vc_ventana), VY1(R.string.vc_ventana),
}

/** Los ejemplos del plan. */
enum class EjemploCompleja(@StringRes val nombre: Int, val entrada: EntradaCompleja) {
    RESIDUO_I(R.string.vc_ej_residuo, EntradaCompleja(operacion = OperacionCompleja.RESIDUO)),
    CONTORNO_CERO(R.string.vc_ej_contorno_cero, EntradaCompleja(centro = "0", radio = "2")),
    CONTORNO_POLO(R.string.vc_ej_contorno_polo, EntradaCompleja()),
    ROUCHE(R.string.vc_ej_rouche, EntradaCompleja(operacion = OperacionCompleja.CEROS_POLOS, funcion = "z^5 + 3*z + 1", centro = "0", radio = "1")),
    CEROS_POLOS(R.string.vc_ej_ceros_polos, EntradaCompleja(operacion = OperacionCompleja.CEROS_POLOS, funcion = "(z - 0.5)^2/(z^2 + 1)", centro = "0", radio = "2")),
    INTEGRAL_REAL(R.string.vc_ej_integral_real, EntradaCompleja(operacion = OperacionCompleja.INTEGRAL_REAL, funcion = "1/(1 + z^4)")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploCompleja.queMuestra: Int
    get() = when (this) {
    EjemploCompleja.RESIDUO_I -> R.string.vc_qm_residuo_i
    EjemploCompleja.CONTORNO_CERO -> R.string.vc_qm_contorno_cero
    EjemploCompleja.CONTORNO_POLO -> R.string.vc_qm_contorno_polo
    EjemploCompleja.ROUCHE -> R.string.vc_qm_rouche
    EjemploCompleja.CEROS_POLOS -> R.string.vc_qm_ceros_polos
    EjemploCompleja.INTEGRAL_REAL -> R.string.vc_qm_integral_real
    }


/** Lo dibujado: el coloreado de dominio con el contorno y los puntos, y la imagen de la rejilla de la ventana. */
class DibujosCompleja(val coloreado: PlotScene, val imagen: PlotScene)

sealed interface SalidaCompleja {
    data object Nada : SalidaCompleja
    data class ErrorEntrada(val campo: CampoCompleja, val motivo: Motivo) : SalidaCompleja
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val dibujos: DibujosCompleja?, val entrada: EntradaCompleja? = null) : SalidaCompleja
}

data class EstadoCompleja(val entrada: EntradaCompleja = EntradaCompleja(), val salida: SalidaCompleja = SalidaCompleja.Nada, val enCurso: Boolean = false)

internal class PlanCompleja(val metodo: MetodoId, private val calculo: (ContextoCalculo) -> Resultado<ConSalidas>, private val dibujo: (ConSalidas) -> DibujosCompleja) {
    fun ejecutar(ctx: ContextoCalculo) = calculo(ctx)
    fun dibujar(v: ConSalidas) = dibujo(v)
}

internal object InterpreteCompleja {
    class Fallo(val campo: CampoCompleja, val motivo: Motivo)

    private class FalloCampo(val campo: CampoCompleja, val motivo: Motivo) : ExcepcionLigera(null)

    private fun numero(campo: CampoCompleja, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    /** Un número complejo escrito como expresión (i, 1 + 2i, e^(i*pi/4)). */
    private fun complejo(campo: CampoCompleja, texto: String, contexto: Contexto): DoubleArray {
        if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
        val f = (CompiladorComplejo.compilar(texto, emptyList(), contexto) as? Analizado.Ok)?.valor ?: throw FalloCampo(campo, Motivo.NoEsNumero)
        return f.evaluar(DoubleArray(0), DoubleArray(0)) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
    }

    private fun funcion(e: EntradaCompleja, contexto: Contexto): FuncionDeZ {
        if (e.funcion.isBlank()) throw FalloCampo(CampoCompleja.FUNCION, Motivo.Falta)
        val f = when (val r = CompiladorComplejo.compilar(e.funcion, listOf("z"), contexto)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> throw FalloCampo(CampoCompleja.FUNCION, Motivo.Texto(r.error.mensaje))
        }
        return FuncionDeZ { x, y -> f.evaluar(doubleArrayOf(x), doubleArrayOf(y)) }
    }

    private fun contorno(e: EntradaCompleja, contexto: Contexto): ContornoComplejo = when (e.tipo) {
        TipoContorno.CIRCULO -> {
            val c = complejo(CampoCompleja.CENTRO, e.centro, contexto)
            val r = numero(CampoCompleja.RADIO, e.radio, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCompleja.RADIO, Motivo.Texto("debe ser positivo")) }
            ContornoComplejo.Circulo(c[0], c[1], r)
        }
        TipoContorno.RECTANGULO -> {
            val x0 = numero(CampoCompleja.X0, e.x0, contexto); val x1 = numero(CampoCompleja.X1, e.x1, contexto)
            val y0 = numero(CampoCompleja.Y0, e.y0, contexto); val y1 = numero(CampoCompleja.Y1, e.y1, contexto)
            if (x1 <= x0) throw FalloCampo(CampoCompleja.X1, Motivo.Texto("debe ser mayor que el mínimo"))
            if (y1 <= y0) throw FalloCampo(CampoCompleja.Y1, Motivo.Texto("debe ser mayor que el mínimo"))
            ContornoComplejo.Rectangulo(x0, x1, y0, y1)
        }
        TipoContorno.PARAMETRICO -> {
            val partes = e.curva.split(';').map { it.trim() }
            if (e.curva.isBlank()) throw FalloCampo(CampoCompleja.CURVA, Motivo.Falta)
            if (partes.size != 2) throw FalloCampo(CampoCompleja.CURVA, Motivo.Texto("x(t); y(t): dos componentes separadas por «;»"))
            val fs = partes.map { p ->
                when (val r = es.rafael.calcnumerica.core.expr.CompiladorReal.compilar(p, listOf("t"), contexto)) {
                    is Analizado.Ok -> r.valor
                    is Analizado.Error -> throw FalloCampo(CampoCompleja.CURVA, Motivo.Texto(r.error.mensaje))
                }
            }
            val a = numero(CampoCompleja.T_A, e.tA, contexto); val b = numero(CampoCompleja.T_B, e.tB, contexto)
            ContornoComplejo.Parametrico({ t -> val v = doubleArrayOf(t); doubleArrayOf(fs[0].evaluar(v), fs[1].evaluar(v)) }, a, b)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <V : ConSalidas> r(x: Resultado<V>): Resultado<ConSalidas> = x as Resultado<ConSalidas>

    fun planear(e: EntradaCompleja, contexto: Contexto): Pair<PlanCompleja?, Fallo?> = try {
        val f = funcion(e, contexto)
        val vx0 = numero(CampoCompleja.VX0, e.vx0, contexto); val vx1 = numero(CampoCompleja.VX1, e.vx1, contexto)
        val vy0 = numero(CampoCompleja.VY0, e.vy0, contexto); val vy1 = numero(CampoCompleja.VY1, e.vy1, contexto)
        if (vx1 <= vx0) throw FalloCampo(CampoCompleja.VX1, Motivo.Texto("la ventana debe tener x mínimo < x máximo"))
        if (vy1 <= vy0) throw FalloCampo(CampoCompleja.VY1, Motivo.Texto("la ventana debe tener y mínimo < y máximo"))
        val op = e.operacion
        val c = if (op.usaContorno) contorno(e, contexto) else null
        val z0 = if (op == OperacionCompleja.RESIDUO) complejo(CampoCompleja.PUNTO, e.punto, contexto) else null
        val R = if (op == OperacionCompleja.INTEGRAL_REAL) numero(CampoCompleja.BUSQUEDA, e.r, contexto).also { if (!(it > 0)) throw FalloCampo(CampoCompleja.BUSQUEDA, Motivo.Texto("debe ser positivo")) } else null
        val calculo: (ContextoCalculo) -> Resultado<ConSalidas> = { ctx ->
            when (op) {
                OperacionCompleja.CONTORNO -> r(VariableCompleja.integral(f, c!!, ctx = ctx))
                OperacionCompleja.RESIDUO -> r(VariableCompleja.residuo(f, z0!![0], z0[1]))
                OperacionCompleja.CEROS_POLOS -> r(VariableCompleja.cerosYPolos(f, c!!, ctx = ctx))
                OperacionCompleja.INTEGRAL_REAL -> r(VariableCompleja.integralReal(f, R!!, ctx))
            }
        }
        val plan = PlanCompleja(op.metodo, calculo) { v ->
            val marcas: List<PuntoSingular> = (v as? CerosYPolos)?.puntos.orEmpty()
            val base = VariableCompleja.coloreado(f, vx0, vx1, vy0, vy1, 120, marcas)
            val extra = listOfNotNull(c?.let { VariableCompleja.polilineaContorno(it) }, z0?.let { Puntos(doubleArrayOf(it[0]), doubleArrayOf(it[1]), 0xFFFFFFFF.toInt(), 5f) })
            DibujosCompleja(PlotScene(base.primitivas + extra, base.ejeX, base.ejeY), VariableCompleja.imagenRejilla(f, vx0, vx1, vy0, vy1, 10))
        }
        plan to null
    } catch (x: FalloCampo) {
        null to Fallo(x.campo, x.motivo)
    }
}

/** Módulo «Variable compleja» (fase 25C, nivel Avanzado). */
class ComplejaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoCompleja())
    val estado: StateFlow<EstadoCompleja> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaCompleja) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.COMPLEJA)?.let { m -> OperacionCompleja.entries.firstOrNull { it.metodo == m }?.let { op -> cambiar(_estado.value.entrada.copy(operacion = op)) } }
    }

    fun ejemplo(ej: EjemploCompleja) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("cz")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteCompleja.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaCompleja.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaCompleja.Nada, enCurso = true) }
        val dibujos = AtomicReference<DibujosCompleja?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) dibujos.set(plan.dibujar(r.valor))
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaCompleja.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, dibujos.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
