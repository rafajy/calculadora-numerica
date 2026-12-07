package es.rafael.calcnumerica.nativa.ui.programas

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
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.EjecucionPrograma
import es.rafael.calcnumerica.core.expr.Programas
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

val OPERACIONES_PROGRAMAS: List<MetodoId> = listOf(MetodoId.PROGRAMA)

private const val EJ_BISECCION = """programa biseccion(a, b, tol)
  # raíz de x^3 - 2x - 5 en [a, b]
  fa = a^3 - 2*a - 5
  mientras b - a > tol
    m = (a + b)/2
    fm = m^3 - 2*m - 5
    si fm*fa <= 0 entonces
      b = m
    sino
      a = m
      fa = fm
    fin
  fin
  devolver (a + b)/2
fin"""

private const val EJ_FACTORIAL = """programa factorial(n)
  si n <= 1
    devolver 1
  fin
  devolver n*factorial(n - 1)
fin"""

private const val EJ_SUMA = """programa armonica(n)
  s = 0
  para k = 1 hasta n
    s = s + 1/k
  fin
  devolver s
fin"""

private const val EJ_BUCLE = """programa eterno(x)
  mientras 1
    x = x + 1
  fin
  devolver x
fin"""

/** El formulario de «Programas» (fase 27J): la fuente del programa, los argumentos y si se quiere el paso a paso. [editando] es el nombre que tenía. */
data class EntradaProgramas(
    val fuente: String = EJ_BISECCION,
    val argumentos: String = "2, 3, 1e-10",
    val pasoAPaso: Boolean = false,
    val editando: String? = null,
)

enum class CampoProgramas(@StringRes val nombre: Int) { FUENTE(R.string.pg_fuente), ARGUMENTOS(R.string.pg_argumentos) }

private const val EJ_EUCLIDES = """programa mcd(a, b)
  mientras b > 0
    r = mod(a, b)
    a = b
    b = r
  fin
  devolver a
fin"""
private const val EJ_FIBONACCI = """programa fibonacci(n)
  a = 0
  b = 1
  para k = 1 hasta n
    c = a + b
    a = b
    b = c
  fin
  devolver a
fin"""

enum class EjemploProgramas(@StringRes val nombre: Int, val entrada: EntradaProgramas) {
    BISECCION(R.string.pg_ej_biseccion, EntradaProgramas()),
    FACTORIAL(R.string.pg_ej_factorial, EntradaProgramas(fuente = EJ_FACTORIAL, argumentos = "10")),
    ARMONICA(R.string.pg_ej_armonica, EntradaProgramas(fuente = EJ_SUMA, argumentos = "5", pasoAPaso = true)),
    BUCLE(R.string.pg_ej_bucle, EntradaProgramas(fuente = EJ_BUCLE, argumentos = "0")),
    EUCLIDES(R.string.pg_ej_euclides, EntradaProgramas(fuente = EJ_EUCLIDES, argumentos = "1071, 462")),
    FIBONACCI(R.string.pg_ej_fibonacci, EntradaProgramas(fuente = EJ_FIBONACCI, argumentos = "30")),
}

/** Fase 29D: qué muestra cada ejemplo (una línea bajo los ejemplos, al elegirlo). */
val EjemploProgramas.queMuestra: Int
    get() = when (this) {
    EjemploProgramas.BISECCION -> R.string.pg_qm_biseccion
    EjemploProgramas.FACTORIAL -> R.string.pg_qm_factorial
    EjemploProgramas.ARMONICA -> R.string.pg_qm_armonica
    EjemploProgramas.BUCLE -> R.string.pg_qm_bucle
    EjemploProgramas.EUCLIDES -> R.string.pg_qm_euclides
    EjemploProgramas.FIBONACCI -> R.string.pg_qm_fibonacci
    }


sealed interface SalidaProgramas {
    data object Nada : SalidaProgramas
    data class ErrorEntrada(val campo: CampoProgramas, val motivo: Motivo) : SalidaProgramas
    data class Terminada(val resultado: Resultado<ConSalidas>, val duracionMs: Long, val entrada: EntradaProgramas? = null) : SalidaProgramas
}

data class EstadoProgramas(val entrada: EntradaProgramas = EntradaProgramas(), val salida: SalidaProgramas = SalidaProgramas.Nada, val enCurso: Boolean = false, val guardado: String? = null)

internal class PlanProgramas(val fuente: String, val argumentos: List<Valor>, val pasoAPaso: Boolean, val contexto: Contexto) {
    /** Analiza, registra en [contexto] (para que el programa pueda llamarse a sí mismo) y ejecuta. */
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> {
        val p = when (val a = Programas.analizar(fuente)) {
            is es.rafael.calcnumerica.core.expr.Analizado.Ok -> a.valor
            is es.rafael.calcnumerica.core.expr.Analizado.Error -> return Resultado.fallo(a.error)
        }
        if (contexto.programa(p.nombre) == null) contexto.definirPrograma(p)?.let { return Resultado.fallo(it) }
        return Programas.ejecutar(p, argumentos, contexto, ctx, traza = pasoAPaso)
    }
}

internal object InterpreteProgramas {
    class Fallo(val campo: CampoProgramas, val motivo: Motivo)

    fun planear(e: EntradaProgramas, contexto: Contexto): Pair<PlanProgramas?, Fallo?> {
        if (e.fuente.isBlank()) return null to Fallo(CampoProgramas.FUENTE, Motivo.Falta)
        (Programas.analizar(e.fuente) as? es.rafael.calcnumerica.core.expr.Analizado.Error)?.let { return null to Fallo(CampoProgramas.FUENTE, Motivo.Texto(it.error.mensaje)) }
        val args = e.argumentos.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { InterpreteRaices.escalar(it, contexto) ?: return null to Fallo(CampoProgramas.ARGUMENTOS, Motivo.NoEsNumero) }
        return PlanProgramas(e.fuente, args.map { Valor.Escalar(it) }, e.pasoAPaso, contexto) to null
    }
}

/** Módulo «Programas» (fase 27J, nivel Avanzado): escribir, guardar en el proyecto y ejecutar programas, también paso a paso. */
class ProgramasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoProgramas())
    val estado: StateFlow<EstadoProgramas> = _estado
    /** Las fuentes guardadas en el proyecto. */
    val programas: StateFlow<List<String>> = sesion.programas
    private var observador: Job? = null

    fun cambiar(entrada: EntradaProgramas) = _estado.update { it.copy(entrada = entrada, guardado = null) }

    fun ejemplo(ej: EjemploProgramas) {
        cambiar(ej.entrada)
        if (sesion.ajustes.value.ejemploCalcula) calcular() // Ajustes → «Rellena y calcula»
    }

    fun nombreSugerido(): String = sesion.nombreLibre("p")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Abre un programa guardado en el editor. */
    fun abrir(fuente: String) {
        val nombre = (Programas.analizar(fuente) as? es.rafael.calcnumerica.core.expr.Analizado.Ok)?.valor?.nombre
        cambiar(_estado.value.entrada.copy(fuente = fuente, editando = nombre))
    }

    fun nuevo() = cambiar(EntradaProgramas(fuente = "programa nuevo(x)\n  devolver x\nfin", argumentos = "1"))

    /** Guarda el programa del editor en el proyecto: desde ese momento se llama como una función en la calculadora y en los módulos. */
    fun guardar() {
        val e = _estado.value.entrada
        viewModelScope.launch {
            val error = sesion.guardarPrograma(e.fuente, e.editando)
            if (error != null) _estado.update { it.copy(salida = SalidaProgramas.ErrorEntrada(CampoProgramas.FUENTE, Motivo.Texto(error.mensaje))) }
            else {
                val nombre = (Programas.analizar(e.fuente) as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor.firma
                _estado.update { it.copy(entrada = it.entrada.copy(editando = nombre.substringBefore('(')), guardado = nombre) }
            }
        }
    }

    fun eliminar(fuente: String) {
        val nombre = (Programas.analizar(fuente) as? es.rafael.calcnumerica.core.expr.Analizado.Ok)?.valor?.nombre ?: return
        viewModelScope.launch { sesion.eliminarPrograma(nombre) }
    }

    fun cancelar() = ejecutor.cancelar()

    /** Guarda el programa del editor (para que se llame a sí mismo con la versión que se ve) y lo ejecuta con los argumentos. */
    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteProgramas.planear(entrada, sesion.interprete.contexto)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaProgramas.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaProgramas.Nada, enCurso = true) }
        observador?.cancel()
        observador = viewModelScope.launch {
            sesion.guardarPrograma(entrada.fuente, entrada.editando)?.let { error ->
                _estado.update { it.copy(salida = SalidaProgramas.ErrorEntrada(CampoProgramas.FUENTE, Motivo.Texto(error.mensaje)), enCurso = false) }
                return@launch
            }
            val nombre = (Programas.analizar(entrada.fuente) as es.rafael.calcnumerica.core.expr.Analizado.Ok).valor.nombre
            _estado.update { it.copy(entrada = it.entrada.copy(editando = nombre)) }
            val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaProgramas.Terminada(fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, entrada.copy(editando = nombre)), enCurso = false) }
        }
    }
}
