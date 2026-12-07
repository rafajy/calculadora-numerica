package es.rafael.calcnumerica.nativa.ui.quimica

import es.rafael.calcnumerica.core.plataforma.toDouble
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.chem.AjusteReaccion
import es.rafael.calcnumerica.core.chem.Cantidad
import es.rafael.calcnumerica.core.chem.Estequiometria
import es.rafael.calcnumerica.core.chem.Formula
import es.rafael.calcnumerica.core.chem.FormulaInvalida
import es.rafael.calcnumerica.core.chem.Reaccion
import es.rafael.calcnumerica.core.chem.ReaccionAjustada
import es.rafael.calcnumerica.core.chem.ReaccionImposible
import es.rafael.calcnumerica.core.chem.ResultadoEstequiometria
import es.rafael.calcnumerica.core.chem.SinAjusteUnico
import es.rafael.calcnumerica.core.chem.TablaPeriodica
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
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

/** Lo que hace el módulo «Estequiometría» (fase 21I). */
enum class OperacionQuimica { AJUSTAR, MASA_MOLAR, CANTIDADES }

enum class CampoQuimica(@StringRes val nombre: Int) {
    REACCION(R.string.qu_campo_reaccion), FORMULA(R.string.qu_campo_formula), CANTIDADES(R.string.qu_campo_cantidades), RENDIMIENTO(R.string.qu_campo_rendimiento),
}

data class EntradaQuimica(
    val operacion: OperacionQuimica = OperacionQuimica.AJUSTAR,
    val reaccion: String = "C3H8 + O2 -> CO2 + H2O",
    val formula: String = "CuSO4·5H2O",
    /** Una por reactivo, en orden, separadas por «;»: «44 g; 128 g» o «1 mol; 4 mol» (sin unidad: gramos). */
    val cantidades: String = "44.097 g; 127.992 g",
    val rendimiento: String = "100",
) {
    fun valor(c: CampoQuimica) = when (c) {
        CampoQuimica.REACCION -> reaccion; CampoQuimica.FORMULA -> formula; CampoQuimica.CANTIDADES -> cantidades; CampoQuimica.RENDIMIENTO -> rendimiento
    }

    fun con(c: CampoQuimica, v: String) = when (c) {
        CampoQuimica.REACCION -> copy(reaccion = v); CampoQuimica.FORMULA -> copy(formula = v)
        CampoQuimica.CANTIDADES -> copy(cantidades = v); CampoQuimica.RENDIMIENTO -> copy(rendimiento = v)
    }

    fun campos(): List<CampoQuimica> = when (operacion) {
        OperacionQuimica.AJUSTAR -> listOf(CampoQuimica.REACCION)
        OperacionQuimica.MASA_MOLAR -> listOf(CampoQuimica.FORMULA)
        OperacionQuimica.CANTIDADES -> listOf(CampoQuimica.REACCION, CampoQuimica.CANTIDADES, CampoQuimica.RENDIMIENTO)
    }

    /** Los ejemplos del plan. */
    fun ejemplo(): EntradaQuimica = when (operacion) {
        OperacionQuimica.AJUSTAR -> copy(reaccion = "KMnO4 + HCl -> KCl + MnCl2 + H2O + Cl2")
        OperacionQuimica.MASA_MOLAR -> copy(formula = "H2O")
        OperacionQuimica.CANTIDADES -> copy(reaccion = "C3H8 + O2 -> CO2 + H2O", cantidades = "44.097 g; 127.992 g", rendimiento = "100")
    }
}

sealed interface SalidaQuimica {
    data object Nada : SalidaQuimica
    data class ErrorEntrada(val campo: CampoQuimica, val motivo: Motivo) : SalidaQuimica
    data class Interrumpido(val mensaje: String) : SalidaQuimica

    /** La reacción ajustada y, por elemento (y carga), cuántos hay a cada lado. */
    data class Ajuste(val r: ReaccionAjustada, val balance: List<Triple<String, Long, Long>>) : SalidaQuimica

    /** La masa molar y la composición: (elemento, átomos, g/mol que aporta, % en masa). */
    data class Masa(val f: Formula, val composicion: List<Composicion>) : SalidaQuimica
    data class Cantidades(val r: ReaccionAjustada, val e: ResultadoEstequiometria) : SalidaQuimica
}

data class Composicion(val elemento: String, val atomos: Int, val masa: Double, val porcentaje: Double)

data class EstadoQuimica(val entrada: EntradaQuimica = EntradaQuimica(), val salida: SalidaQuimica = SalidaQuimica.Nada, val enCurso: Boolean = false)

/** La lógica del módulo, sin Android. */
object InterpreteQuimica {
    class FalloCampo(val campo: CampoQuimica, val motivo: Motivo) : Exception()

    private fun motivo(e: FormulaInvalida) = Motivo.Texto("carácter ${e.posicion + 1}: ${e.message}")

    private fun ajustar(texto: String, ctx: ContextoCalculo): ReaccionAjustada {
        if (texto.isBlank()) throw FalloCampo(CampoQuimica.REACCION, Motivo.Falta)
        val r = try {
            Reaccion.leer(texto)
        } catch (e: FormulaInvalida) {
            throw FalloCampo(CampoQuimica.REACCION, motivo(e))
        }
        return try {
            AjusteReaccion.ajustar(r, ctx)
        } catch (e: SinAjusteUnico) {
            throw FalloCampo(CampoQuimica.REACCION, Motivo.Texto(e.message ?: ""))
        } catch (e: ReaccionImposible) {
            throw FalloCampo(CampoQuimica.REACCION, Motivo.Texto(e.message ?: ""))
        }
    }

    /** «44 g; 128 g», «1 mol; 4 mol» o «44; 128» (gramos); cada número admite expresiones. */
    fun leerCantidades(texto: String, n: Int, contexto: Contexto): List<Cantidad> {
        val c = CampoQuimica.CANTIDADES
        if (texto.isBlank()) throw FalloCampo(c, Motivo.Falta)
        val partes = texto.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (partes.size != n) throw FalloCampo(c, Motivo.Texto("hacen falta $n cantidades, una por reactivo y en su orden, separadas por «;»"))
        return partes.mapIndexed { k, p ->
            val m = Regex("""^(.*?)\s*(mol|g)$""").matchEntire(p)
            val (numero, unidad) = if (m != null) m.groupValues[1] to m.groupValues[2] else p to "g"
            val t = numero.trim().let { if (Regex("""^[+\-−]?\d+,\d+$""").matches(it)) it.replace(',', '.') else it }
            val v = InterpreteRaices.escalar(t, contexto) ?: throw FalloCampo(c, Motivo.Texto("la cantidad ${k + 1} («$p») no es un número"))
            if (v < 0) throw FalloCampo(c, Motivo.Texto("la cantidad ${k + 1} es negativa"))
            if (unidad == "mol") Cantidad.Moles(v) else Cantidad.Gramos(v)
        }
    }

    fun calcular(e: EntradaQuimica, contexto: Contexto, ctx: ContextoCalculo): SalidaQuimica = try {
        when (e.operacion) {
            OperacionQuimica.AJUSTAR -> {
                val r = ajustar(e.reaccion, ctx)
                val n = r.reaccion.reactivos.size
                val claves = LinkedHashSet<String>()
                for (f in r.reaccion.especies) claves.addAll(f.atomos.keys)
                val conCarga = r.reaccion.especies.any { it.carga != 0 }
                fun suma(desde: Int, hasta: Int, clave: String?) = (desde until hasta).sumOf { k ->
                    val f = r.reaccion.especies[k]
                    r.coeficientes[k].toLong() * (if (clave == null) f.carga else f.atomos[clave] ?: 0).toLong()
                }
                val total = r.reaccion.especies.size
                val balance = claves.map { Triple(it, suma(0, n, it), suma(n, total, it)) } + (if (conCarga) listOf(Triple("carga", suma(0, n, null), suma(n, total, null))) else emptyList())
                SalidaQuimica.Ajuste(r, balance)
            }
            OperacionQuimica.MASA_MOLAR -> {
                if (e.formula.isBlank()) throw FalloCampo(CampoQuimica.FORMULA, Motivo.Falta)
                val f = try {
                    Formula.leer(e.formula)
                } catch (x: FormulaInvalida) {
                    throw FalloCampo(CampoQuimica.FORMULA, motivo(x))
                }
                val m = f.masaMolar
                SalidaQuimica.Masa(f, f.atomos.map { (el, k) -> val aporta = TablaPeriodica.masa(el) * k; Composicion(el, k, aporta, if (m > 0) 100 * aporta / m else 0.0) })
            }
            OperacionQuimica.CANTIDADES -> {
                val r = ajustar(e.reaccion, ctx)
                val cantidades = leerCantidades(e.cantidades, r.reaccion.reactivos.size, contexto)
                val rendimiento = (InterpreteRaices.escalar(e.rendimiento.trim().replace(',', '.'), contexto) ?: throw FalloCampo(CampoQuimica.RENDIMIENTO, Motivo.NoEsNumero)) / 100
                if (!(rendimiento > 0 && rendimiento <= 1)) throw FalloCampo(CampoQuimica.RENDIMIENTO, Motivo.Texto("debe estar entre 0 y 100 %"))
                SalidaQuimica.Cantidades(r, Estequiometria.calcular(r, cantidades, rendimiento))
            }
        }
    } catch (x: FalloCampo) {
        SalidaQuimica.ErrorEntrada(x.campo, x.motivo)
    } catch (x: IllegalArgumentException) {
        SalidaQuimica.Interrumpido(x.message ?: x::class.simpleName.orEmpty())
    }

    /** Los coeficientes; la masa molar; la tabla (coeficiente, M, moles iniciales, moles finales, gramos finales). */
    fun comoValor(s: SalidaQuimica): Valor? = when (s) {
        is SalidaQuimica.Ajuste -> Valor.Vector(DoubleArray(s.r.coeficientes.size) { s.r.coeficientes[it].toDouble() })
        is SalidaQuimica.Masa -> Valor.Escalar(s.f.masaMolar)
        is SalidaQuimica.Cantidades -> Valor.Tabla(
            listOf("coeficiente", "masa_molar", "moles_iniciales", "moles_finales", "gramos_finales"),
            s.e.filas.map { doubleArrayOf(it.coeficiente.toDouble(), it.masaMolar, it.molesIniciales, it.molesFinales, it.gramosFinales) },
        )
        else -> null
    }

    fun nombreBase(s: SalidaQuimica): String = when (s) {
        is SalidaQuimica.Ajuste -> "coeficientes"
        is SalidaQuimica.Masa -> "M"
        is SalidaQuimica.Cantidades -> "tabla"
        else -> "r"
    }
}

/** Módulo «Estequiometría» (fase 21I). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploQuimicaNombrado(@StringRes val nombre: Int, val operacion: OperacionQuimica, val ajuste: (EntradaQuimica) -> EntradaQuimica = { it }) {
    PERMANGANATO(R.string.qu_ej_permanganato, OperacionQuimica.AJUSTAR),
    AGUA(R.string.qu_ej_agua, OperacionQuimica.MASA_MOLAR),
    PROPANO(R.string.qu_ej_propano, OperacionQuimica.CANTIDADES),
    FOTOSINTESIS(R.string.qu_ej_fotosintesis, OperacionQuimica.AJUSTAR, { it.copy(reaccion = "CO2 + H2O -> C6H12O6 + O2") }),
    HIDROXIDO(R.string.qu_ej_hidroxido, OperacionQuimica.MASA_MOLAR, { it.copy(formula = "Ca(OH)2") }),
    HABER(R.string.qu_ej_haber, OperacionQuimica.CANTIDADES, { it.copy(reaccion = "N2 + H2 -> NH3", cantidades = "28 g; 10 g", rendimiento = "80") }),
}

/** Qué muestra cada ejemplo. */
val EjemploQuimicaNombrado.queMuestra: Int
    get() = when (this) {
    EjemploQuimicaNombrado.PERMANGANATO -> R.string.qu_qm_permanganato
    EjemploQuimicaNombrado.AGUA -> R.string.qu_qm_agua
    EjemploQuimicaNombrado.PROPANO -> R.string.qu_qm_propano
    EjemploQuimicaNombrado.FOTOSINTESIS -> R.string.qu_qm_fotosintesis
    EjemploQuimicaNombrado.HIDROXIDO -> R.string.qu_qm_hidroxido
    EjemploQuimicaNombrado.HABER -> R.string.qu_qm_haber
    }

class QuimicaViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoQuimica())
    val estado: StateFlow<EstadoQuimica> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null

    fun cambiar(entrada: EntradaQuimica) = _estado.update { it.copy(entrada = entrada) }
    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun ejemplo() = cambiar(_estado.value.entrada.ejemplo())

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploQuimicaNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }
    fun nombreSugerido(): String = sesion.nombreLibre(InterpreteQuimica.nombreBase(_estado.value.salida))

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
        _estado.update { it.copy(salida = SalidaQuimica.Nada, enCurso = true) }
        trabajo = viewModelScope.launch {
            val salida = withContext(Dispatchers.Default) {
                val ctx = ContextoLimitado(limites, cancelado = { bandera.get() })
                try {
                    InterpreteQuimica.calcular(entrada, sesion.interprete.contexto, ctx)
                } catch (e: InterrupcionCalculo) {
                    SalidaQuimica.Interrumpido(e.error.mensaje)
                }
            }
            if (!bandera.get() || salida is SalidaQuimica.Interrumpido) _estado.update { it.copy(salida = salida, enCurso = false) }
        }
    }
}
