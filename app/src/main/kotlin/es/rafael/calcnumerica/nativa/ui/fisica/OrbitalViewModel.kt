package es.rafael.calcnumerica.nativa.ui.fisica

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
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.physics.Cuerpo
import es.rafael.calcnumerica.core.physics.NCuerpos
import es.rafael.calcnumerica.core.physics.OrbitasNCuerpos
import es.rafael.calcnumerica.core.physics.ProblemaNCuerpos
import es.rafael.calcnumerica.core.plot.GraficosFisica
import es.rafael.calcnumerica.core.plot.Orbitas3D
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

/** Los integradores que ofrece el módulo. */
val METODOS_ORBITAL: List<MetodoId> = listOf(MetodoId.EDO_RK45, MetodoId.EDO_VERLET, MetodoId.EDO_YOSHIDA4)

/** El formulario de «Mecánica orbital» (fase 23F): los cuerpos (uno por línea), G, el suavizado, el integrador y el tiempo. */
data class EntradaOrbital(
    val dimension: Int = 2,
    /** «m, x, y, vx, vy[, R]» (o «m, x, y, z, vx, vy, vz[, R]» en 3D), uno por línea. */
    val cuerpos: String = "1, 0, 0, 0, 0\n1e-6, 1, 0, 0, 1",
    val g: String = "1",
    val suavizado: String = "0",
    val metodo: MetodoId = MetodoId.EDO_RK45,
    val t1: String = "2*pi",
    val paso: String = "0.001",
    val rtol: String = "1e-10",
    val puntos: String = "2001",
)

enum class CampoOrbital(@StringRes val nombre: Int) {
    CUERPOS(R.string.ob_campo_cuerpos), G(R.string.ob_campo_g), SUAVIZADO(R.string.ob_campo_suavizado), T1(R.string.ob_campo_t1), PASO(R.string.ob_campo_paso),
    RTOL(R.string.ob_campo_rtol), PUNTOS(R.string.ob_campo_puntos),
}

/** Los ejemplos del fichero y algunos clásicos. */
enum class EjemploOrbital(@StringRes val nombre: Int, val entrada: EntradaOrbital) {
    KEPLER(R.string.ob_ej_kepler, EntradaOrbital()),
    ELIPTICA(R.string.ob_ej_eliptica, EntradaOrbital(cuerpos = "1, 0, 0, 0, 0\n1e-6, 1, 0, 0, sqrt(1.5)", t1 = "40")),
    SOL_TIERRA_LUNA(R.string.ob_ej_sol_tierra_luna, EntradaOrbital(cuerpos = "1, 0, 0, 0, 0\n3.003e-6, 1, 0, 0, 2*pi\n3.69e-8, 1.00257, 0, 0, 2*pi + 0.21477", g = "4*pi^2", t1 = "1", rtol = "1e-11", puntos = "4001")),
    OCHO(R.string.ob_ej_ocho, EntradaOrbital(cuerpos = "1, 0.97000436, -0.24308753, 0.466203685, 0.43236573\n1, -0.97000436, 0.24308753, 0.466203685, 0.43236573\n1, 0, 0, -0.93240737, -0.86473146", metodo = MetodoId.EDO_YOSHIDA4, t1 = "6.32591398", paso = "0.0005")),
    COLISION(R.string.ob_ej_colision, EntradaOrbital(cuerpos = "1, -5, 0, 0, 0, 0.5\n1, 5, 0, 0, 0, 0.5", t1 = "40")),
    INCLINADA(R.string.ob_ej_inclinada, EntradaOrbital(dimension = 3, cuerpos = "1, 0, 0, 0, 0, 0, 0\n1e-6, 1, 0, 0, 0, 0.6, 0.8", t1 = "2*pi")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploOrbital.queMuestra: Int
    get() = when (this) {
    EjemploOrbital.KEPLER -> R.string.ob_qm_kepler
    EjemploOrbital.ELIPTICA -> R.string.ob_qm_eliptica
    EjemploOrbital.SOL_TIERRA_LUNA -> R.string.ob_qm_sol_tierra_luna
    EjemploOrbital.OCHO -> R.string.ob_qm_ocho
    EjemploOrbital.COLISION -> R.string.ob_qm_colision
    EjemploOrbital.INCLINADA -> R.string.ob_qm_inclinada
    }


class PresentacionOrbital(val orbitas: PlotScene?, val conservacion: PlotScene?, val tresD: Orbitas3D?)

sealed interface SalidaOrbital {
    data object Nada : SalidaOrbital
    data class ErrorEntrada(val campo: CampoOrbital, val motivo: Motivo) : SalidaOrbital
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionOrbital?, val entrada: EntradaOrbital? = null) : SalidaOrbital
}

data class EstadoOrbital(val entrada: EntradaOrbital = EntradaOrbital(), val salida: SalidaOrbital = SalidaOrbital.Nada, val enCurso: Boolean = false)

internal class PlanOrbital(val problema: ProblemaNCuerpos, val metodo: MetodoId, val t1: Double, val paso: Double, val rtol: Double, val puntos: Int) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<OrbitasNCuerpos> = NCuerpos.integrar(problema, metodo, t1, paso, rtol, puntos, ctx)
    fun presentar(o: OrbitasNCuerpos) = PresentacionOrbital(GraficosFisica.orbitas(o), GraficosFisica.conservacion(o), if (o.dimension == 3) Orbitas3D(o) else null)
}

internal object InterpreteOrbital {
    class Fallo(val campo: CampoOrbital, val motivo: Motivo)

    private class FalloCampo(val campo: CampoOrbital, val motivo: Motivo) : ExcepcionLigera(null)

    fun planear(e: EntradaOrbital, contexto: Contexto): Pair<PlanOrbital?, Fallo?> = try {
        fun numero(campo: CampoOrbital, texto: String): Double {
            if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
            return InterpreteRaices.escalar(texto, contexto) ?: throw FalloCampo(campo, Motivo.NoEsNumero)
        }
        val d = e.dimension
        val lineas = e.cuerpos.lines().map { it.substringBefore('#').trim() }.withIndex().filter { it.value.isNotEmpty() }
        if (lineas.isEmpty()) throw FalloCampo(CampoOrbital.CUERPOS, Motivo.Falta)
        val cuerpos = lineas.map { (i, l) ->
            val partes = l.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            val sinRadio = 1 + 2 * d
            if (partes.size != sinRadio && partes.size != sinRadio + 1) {
                throw FalloCampo(CampoOrbital.CUERPOS, Motivo.Texto("línea ${i + 1}: hacen falta ${sinRadio} números (m, ${if (d == 2) "x, y, vx, vy" else "x, y, z, vx, vy, vz"}) y, si se quiere, el radio; hay ${partes.size}"))
            }
            val v = partes.map { p -> InterpreteRaices.escalar(p, contexto) ?: throw FalloCampo(CampoOrbital.CUERPOS, Motivo.Texto("línea ${i + 1}: «$p» no es un número")) }
            Cuerpo(v[0], DoubleArray(d) { v[1 + it] }, DoubleArray(d) { v[1 + d + it] }, if (v.size > sinRadio) v[sinRadio] else 0.0)
        }
        if (cuerpos.size < 2) throw FalloCampo(CampoOrbital.CUERPOS, Motivo.Texto("hacen falta al menos 2 cuerpos"))
        if (cuerpos.size > NCuerpos.MAX_CUERPOS) throw FalloCampo(CampoOrbital.CUERPOS, Motivo.Texto("como mucho ${NCuerpos.MAX_CUERPOS} cuerpos"))
        val g = numero(CampoOrbital.G, e.g)
        if (!(g > 0)) throw FalloCampo(CampoOrbital.G, Motivo.Texto("debe ser positiva"))
        val eps = numero(CampoOrbital.SUAVIZADO, e.suavizado)
        if (!(eps >= 0)) throw FalloCampo(CampoOrbital.SUAVIZADO, Motivo.Texto("debe ser ≥ 0"))
        val t1 = numero(CampoOrbital.T1, e.t1)
        if (!(t1 > 0)) throw FalloCampo(CampoOrbital.T1, Motivo.Texto("debe ser positivo"))
        val rk = e.metodo == MetodoId.EDO_RK45
        val paso = if (rk) 0.01 else numero(CampoOrbital.PASO, e.paso).also { if (!(it > 0)) throw FalloCampo(CampoOrbital.PASO, Motivo.Texto("debe ser positivo")) }
        val rtol = if (!rk) 1e-10 else numero(CampoOrbital.RTOL, e.rtol).also { if (!(it >= 1e-14 && it < 1)) throw FalloCampo(CampoOrbital.RTOL, Motivo.Texto("debe estar entre 1e-14 y 1")) }
        val puntos = if (!rk) 2001 else (e.puntos.trim().toIntOrNull() ?: throw FalloCampo(CampoOrbital.PUNTOS, if (e.puntos.isBlank()) Motivo.Falta else Motivo.NoEsEntero)).also {
            if (it !in 2..20_000) throw FalloCampo(CampoOrbital.PUNTOS, Motivo.Texto("entre 2 y 20000"))
        }
        // los errores del motor sobre los cuerpos (masas, solapes) se ven al calcular; aquí solo los de formato
        PlanOrbital(ProblemaNCuerpos(cuerpos, d, g, eps), e.metodo, t1, paso, rtol, puntos) to null
    } catch (f: FalloCampo) {
        null to Fallo(f.campo, f.motivo)
    }
}

/** Módulo «Mecánica orbital» (fase 23F). */
class OrbitalViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoOrbital())
    val estado: StateFlow<EstadoOrbital> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaOrbital) = _estado.update { it.copy(entrada = entrada) }

    fun ejemplo(ej: EjemploOrbital) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("orb")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteOrbital.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaOrbital.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaOrbital.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionOrbital?>(null)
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
                it.copy(salida = SalidaOrbital.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada), enCurso = false)
            }
        }
    }
}
