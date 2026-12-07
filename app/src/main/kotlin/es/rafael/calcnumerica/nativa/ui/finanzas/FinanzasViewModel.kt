package es.rafael.calcnumerica.nativa.ui.finanzas

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.finance.Amortizacion
import es.rafael.calcnumerica.core.finance.Bono
import es.rafael.calcnumerica.core.finance.Bonos
import es.rafael.calcnumerica.core.finance.Capitalizacion
import es.rafael.calcnumerica.core.finance.CuadroAmortizacion
import es.rafael.calcnumerica.core.finance.Regimen
import es.rafael.calcnumerica.core.finance.Rentas
import es.rafael.calcnumerica.core.finance.ResultadoTir
import es.rafael.calcnumerica.core.finance.SistemaAmortizacion
import es.rafael.calcnumerica.core.finance.VanTir
import es.rafael.calcnumerica.core.plot.GraficosFinanzas
import es.rafael.calcnumerica.core.plot.PlotScene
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

/** Lo que hace el módulo «Finanzas» (fase 21F). */
enum class OperacionFinanzas { PRESTAMO, TIPOS, CAPITAL, RENTA, VAN_TIR, BONO, OPCIONES }

enum class CampoFinanzas(@StringRes val nombre: Int) {
    CAPITAL(R.string.fi_campo_capital), TIPO(R.string.fi_campo_tipo), ANOS(R.string.fi_campo_anos), CUOTA(R.string.fi_campo_cuota),
    TERMINOS(R.string.fi_campo_terminos), FLUJOS(R.string.fi_campo_flujos), TASA(R.string.fi_campo_tasa), NOMINAL(R.string.fi_campo_nominal),
    CUPON(R.string.fi_campo_cupon), RENDIMIENTO(R.string.fi_campo_rendimiento), PRECIO(R.string.fi_campo_precio),
    SPOT(R.string.fi_campo_spot), STRIKE(R.string.fi_campo_strike), VOLATILIDAD(R.string.fi_campo_volatilidad), VENCIMIENTO(R.string.fi_campo_vencimiento),
    PASOS(R.string.fi_campo_pasos), SIMULACIONES(R.string.fi_campo_simulaciones), SEMILLA(R.string.fi_campo_semilla), PRECIO_MERCADO(R.string.fi_campo_precio_mercado),
}

/** Los pagos al año que se ofrecen (anual, semestral, trimestral, mensual). */
val PERIODICIDADES = listOf(1, 2, 4, 12)

/**
 * El formulario. Los tipos se escriben en tanto por ciento (3 = 3 %) y admiten expresiones; [tipoEsTae]: el tipo escrito es la TAE y no el
 * nominal anual (TIN). [periodos]: pagos (y capitalizaciones) al año. [centimos]: el cuadro redondeado al céntimo. [desdePrecio]: en un bono,
 * se da el precio y se calcula el rendimiento (si no, al revés).
 */
data class EntradaFinanzas(
    val operacion: OperacionFinanzas = OperacionFinanzas.PRESTAMO,
    val capital: String = "100000",
    val tipo: String = "3",
    val tipoEsTae: Boolean = false,
    val periodos: Int = 12,
    val anos: String = "30",
    val sistema: SistemaAmortizacion = SistemaAmortizacion.FRANCES,
    val centimos: Boolean = true,
    val cuota: String = "1000",
    val terminos: String = "10",
    val prepagable: Boolean = false,
    val flujos: String = "-100; 230; -132",
    val tasa: String = "5",
    val nominal: String = "1000",
    val cupon: String = "5",
    val rendimiento: String = "5",
    val precio: String = "1000",
    val desdePrecio: Boolean = false,
    /** Opciones (26P): S, K, σ (%), T (años), r en [tasa] (%); pasos del árbol, pares de Monte Carlo y su semilla; precio de mercado (opcional). */
    val spot: String = "100",
    val strike: String = "100",
    val volatilidad: String = "20",
    val vencimiento: String = "1",
    val pasos: String = "1000",
    val simulaciones: String = "100000",
    val semilla: String = "1",
    val precioMercado: String = "",
    val call: Boolean = true,
    val americana: Boolean = false,
) {
    fun valor(c: CampoFinanzas): String = when (c) {
        CampoFinanzas.CAPITAL -> capital; CampoFinanzas.TIPO -> tipo; CampoFinanzas.ANOS -> anos; CampoFinanzas.CUOTA -> cuota
        CampoFinanzas.TERMINOS -> terminos; CampoFinanzas.FLUJOS -> flujos; CampoFinanzas.TASA -> tasa; CampoFinanzas.NOMINAL -> nominal
        CampoFinanzas.CUPON -> cupon; CampoFinanzas.RENDIMIENTO -> rendimiento; CampoFinanzas.PRECIO -> precio
        CampoFinanzas.SPOT -> spot; CampoFinanzas.STRIKE -> strike; CampoFinanzas.VOLATILIDAD -> volatilidad; CampoFinanzas.VENCIMIENTO -> vencimiento
        CampoFinanzas.PASOS -> pasos; CampoFinanzas.SIMULACIONES -> simulaciones; CampoFinanzas.SEMILLA -> semilla; CampoFinanzas.PRECIO_MERCADO -> precioMercado
    }

    fun con(c: CampoFinanzas, v: String): EntradaFinanzas = when (c) {
        CampoFinanzas.CAPITAL -> copy(capital = v); CampoFinanzas.TIPO -> copy(tipo = v); CampoFinanzas.ANOS -> copy(anos = v)
        CampoFinanzas.CUOTA -> copy(cuota = v); CampoFinanzas.TERMINOS -> copy(terminos = v); CampoFinanzas.FLUJOS -> copy(flujos = v)
        CampoFinanzas.TASA -> copy(tasa = v); CampoFinanzas.NOMINAL -> copy(nominal = v); CampoFinanzas.CUPON -> copy(cupon = v)
        CampoFinanzas.RENDIMIENTO -> copy(rendimiento = v); CampoFinanzas.PRECIO -> copy(precio = v)
        CampoFinanzas.SPOT -> copy(spot = v); CampoFinanzas.STRIKE -> copy(strike = v); CampoFinanzas.VOLATILIDAD -> copy(volatilidad = v)
        CampoFinanzas.VENCIMIENTO -> copy(vencimiento = v); CampoFinanzas.PASOS -> copy(pasos = v); CampoFinanzas.SIMULACIONES -> copy(simulaciones = v)
        CampoFinanzas.SEMILLA -> copy(semilla = v); CampoFinanzas.PRECIO_MERCADO -> copy(precioMercado = v)
    }

    /** Los campos de texto que usa la operación elegida, en orden. */
    fun campos(): List<CampoFinanzas> = when (operacion) {
        OperacionFinanzas.PRESTAMO -> listOf(CampoFinanzas.CAPITAL, CampoFinanzas.TIPO, CampoFinanzas.ANOS)
        OperacionFinanzas.TIPOS -> listOf(CampoFinanzas.TIPO)
        OperacionFinanzas.CAPITAL -> listOf(CampoFinanzas.CAPITAL, CampoFinanzas.TIPO, CampoFinanzas.ANOS)
        OperacionFinanzas.RENTA -> listOf(CampoFinanzas.CUOTA, CampoFinanzas.TIPO, CampoFinanzas.TERMINOS)
        OperacionFinanzas.VAN_TIR -> listOf(CampoFinanzas.FLUJOS, CampoFinanzas.TASA)
        OperacionFinanzas.BONO -> listOf(CampoFinanzas.NOMINAL, CampoFinanzas.CUPON, CampoFinanzas.ANOS, if (desdePrecio) CampoFinanzas.PRECIO else CampoFinanzas.RENDIMIENTO)
        OperacionFinanzas.OPCIONES -> listOf(
            CampoFinanzas.SPOT, CampoFinanzas.STRIKE, CampoFinanzas.TASA, CampoFinanzas.VOLATILIDAD, CampoFinanzas.VENCIMIENTO, CampoFinanzas.PASOS,
            CampoFinanzas.SIMULACIONES, CampoFinanzas.SEMILLA, CampoFinanzas.PRECIO_MERCADO,
        )
    }
}

sealed interface SalidaFinanzas {
    data object Nada : SalidaFinanzas
    data class ErrorEntrada(val campo: CampoFinanzas, val motivo: Motivo) : SalidaFinanzas
    data class Interrumpido(val mensaje: String) : SalidaFinanzas

    /** Tipo de cada periodo [i], TIN y TAE equivalentes, la cuota sin redondear y el cuadro con su gráfica. */
    data class Prestamo(val cuadro: CuadroAmortizacion, val i: Double, val tin: Double, val tae: Double, val periodos: Int, val cuotaExacta: Double, val escena: PlotScene) : SalidaFinanzas

    data class Tipos(val tin: Double, val tae: Double, val i: Double, val continuo: Double, val periodos: Int) : SalidaFinanzas
    data class Capital(val capital: Double, val tipo: Double, val anos: Double, val simple: Double, val compuesta: Double, val continua: Double) : SalidaFinanzas

    /** [i]: el tipo de cada periodo (el escrito, sin convertir). */
    data class Renta(val cuota: Double, val i: Double, val n: Int, val prepagable: Boolean, val actual: Double, val final: Double) : SalidaFinanzas
    data class VanTir(val flujos: DoubleArray, val tasa: Double, val van: Double, val tir: ResultadoTir) : SalidaFinanzas
    data class Bono(val bono: es.rafael.calcnumerica.core.finance.Bono, val precio: Double, val rendimiento: Double, val macaulay: Double, val modificada: Double, val convexidad: Double, val desdePrecio: Boolean) : SalidaFinanzas

    /** Fase 26P: la opción valorada por los tres métodos, sus avisos y la gráfica de la convergencia del árbol. */
    data class Opciones(val v: es.rafael.calcnumerica.core.finance.ValoracionOpcion, val avisos: List<String>, val escena: PlotScene) : SalidaFinanzas
}

data class EstadoFinanzas(val entrada: EntradaFinanzas = EntradaFinanzas(), val salida: SalidaFinanzas = SalidaFinanzas.Nada, val enCurso: Boolean = false)

/** La lógica del módulo sin Android (se prueba en la JVM). */
object InterpreteFinanzas {
    class FalloCampo(val campo: CampoFinanzas, val motivo: Motivo) : Exception()

    private fun numero(c: CampoFinanzas, texto: String, contexto: Contexto): Double {
        if (texto.isBlank()) throw FalloCampo(c, Motivo.Falta)
        val t = texto.trim().let { if (Regex("""^[+\-−]?\d+,\d+$""").matches(it)) it.replace(',', '.') else it }
        return InterpreteRaices.escalar(t, contexto) ?: throw FalloCampo(c, Motivo.NoEsNumero)
    }

    private fun positivo(c: CampoFinanzas, texto: String, contexto: Contexto): Double =
        numero(c, texto, contexto).also { if (it <= 0.0) throw FalloCampo(c, Motivo.Texto("debe ser mayor que 0")) }

    /** Un tipo escrito en %: devuelve el tanto por uno, mayor que −100 %. */
    private fun porcentaje(c: CampoFinanzas, texto: String, contexto: Contexto): Double =
        (numero(c, texto, contexto) / 100).also { if (it <= -1.0) throw FalloCampo(c, Motivo.Texto("debe ser mayor que −100 %")) }

    private fun entero(c: CampoFinanzas, texto: String, contexto: Contexto, rango: IntRange): Int {
        val v = numero(c, texto, contexto)
        if (v != Math.rint(v)) throw FalloCampo(c, Motivo.NoEsEntero)
        if (v < rango.first || v > rango.last) throw FalloCampo(c, Motivo.Texto("debe estar entre ${rango.first} y ${rango.last}"))
        return v.toInt()
    }

    /** Los periodos de [anos] años con [m] pagos al año, si son un número entero. */
    private fun periodos(texto: String, m: Int, contexto: Contexto): Int {
        val anos = positivo(CampoFinanzas.ANOS, texto, contexto)
        val n = anos * m
        if (Math.abs(n - Math.rint(n)) > 1e-9) throw FalloCampo(CampoFinanzas.ANOS, Motivo.Texto("años × pagos al año debe ser un número entero de cuotas"))
        if (Math.rint(n) !in 1.0..Amortizacion.MAX_PERIODOS.toDouble()) throw FalloCampo(CampoFinanzas.ANOS, Motivo.Texto("como mucho ${Amortizacion.MAX_PERIODOS} cuotas"))
        return Math.rint(n).toInt()
    }

    /**
     * Los flujos: separados por «;» o por líneas (cada uno, una expresión); un vector (`[−100, 110]` o una variable); o, si no hay «;» ni
     * líneas, separados por comas fuera de paréntesis (entonces el decimal es el punto).
     */
    fun leerFlujos(texto: String, contexto: Contexto): DoubleArray {
        val c = CampoFinanzas.FLUJOS
        if (texto.isBlank()) throw FalloCampo(c, Motivo.Falta)
        val t = texto.trim()
        val partes = when {
            t.contains(';') || t.contains('\n') -> t.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            t.startsWith("[") -> emptyList()
            else -> partirPorComas(t)
        }
        if (partes.size <= 1) {
            val r = Interprete(contexto).ejecutar(partes.singleOrNull() ?: t, enSesion = false)
            val v = (r as? Resultado.Exito)?.valor
            when (v) {
                is Valor.Vector -> return v.aArray().also { a -> if (a.size < 2 || !a.all { it.isFinite() }) throw FalloCampo(c, Motivo.Texto("hacen falta al menos dos flujos finitos")) }
                is Valor.Escalar -> throw FalloCampo(c, Motivo.Texto("hacen falta al menos dos flujos, separados por «;»"))
                else -> throw FalloCampo(c, (r as? Resultado.Fallo)?.let { Motivo.Texto(it.error.mensaje) } ?: Motivo.NoEsNumero)
            }
        }
        return DoubleArray(partes.size) { k ->
            val p = partes[k].let { if (Regex("""^[+\-−]?\d+,\d+$""").matches(it)) it.replace(',', '.') else it }
            InterpreteRaices.escalar(p, contexto) ?: throw FalloCampo(c, Motivo.Texto("el flujo ${k + 1} («${partes[k]}») no es un número"))
        }
    }

    private fun partirPorComas(t: String): List<String> {
        val partes = ArrayList<String>()
        var nivel = 0
        var inicio = 0
        for ((k, ch) in t.withIndex()) {
            when (ch) {
                '(', '[' -> nivel++
                ')', ']' -> nivel--
                ',' -> if (nivel == 0) { partes.add(t.substring(inicio, k).trim()); inicio = k + 1 }
            }
        }
        partes.add(t.substring(inicio).trim())
        return partes.filter { it.isNotEmpty() }
    }

    fun calcular(e: EntradaFinanzas, contexto: Contexto, ctx: ContextoCalculo): SalidaFinanzas = try {
        when (e.operacion) {
            OperacionFinanzas.PRESTAMO -> {
                val capital = positivo(CampoFinanzas.CAPITAL, e.capital, contexto)
                val escrito = porcentaje(CampoFinanzas.TIPO, e.tipo, contexto)
                if (escrito < 0) throw FalloCampo(CampoFinanzas.TIPO, Motivo.Texto("un préstamo no tiene tipo negativo"))
                val m = e.periodos
                val tin = if (e.tipoEsTae) Capitalizacion.tinDeTae(escrito, m) else escrito
                val tae = if (e.tipoEsTae) escrito else Capitalizacion.taeDeTin(escrito, m)
                val n = periodos(e.anos, m, contexto)
                val i = tin / m
                if (e.centimos && capital < 0.01) throw FalloCampo(CampoFinanzas.CAPITAL, Motivo.Texto("es menor que un céntimo: quita «Al céntimo»"))
                val cuadro = Amortizacion.cuadro(capital, i, n, e.sistema, if (e.centimos) 2 else null)
                SalidaFinanzas.Prestamo(cuadro, i, tin, tae, m, Amortizacion.cuota(capital, i, n), GraficosFinanzas.pendiente(cuadro))
            }
            OperacionFinanzas.TIPOS -> {
                val escrito = porcentaje(CampoFinanzas.TIPO, e.tipo, contexto)
                val m = e.periodos
                if (!e.tipoEsTae && escrito / m <= -1.0) throw FalloCampo(CampoFinanzas.TIPO, Motivo.Texto("el tipo de cada periodo debe ser mayor que −100 %"))
                val tin = if (e.tipoEsTae) Capitalizacion.tinDeTae(escrito, m) else escrito
                val tae = if (e.tipoEsTae) escrito else Capitalizacion.taeDeTin(escrito, m)
                SalidaFinanzas.Tipos(tin, tae, tin / m, Math.log1p(tae), m)
            }
            OperacionFinanzas.CAPITAL -> {
                val c = numero(CampoFinanzas.CAPITAL, e.capital, contexto)
                val i = porcentaje(CampoFinanzas.TIPO, e.tipo, contexto)
                val t = numero(CampoFinanzas.ANOS, e.anos, contexto).also { if (it < 0) throw FalloCampo(CampoFinanzas.ANOS, Motivo.Texto("no puede ser negativo")) }
                SalidaFinanzas.Capital(c, i, t, Capitalizacion.montante(c, i, t, Regimen.SIMPLE), Capitalizacion.montante(c, i, t, Regimen.COMPUESTA), Capitalizacion.montante(c, i, t, Regimen.CONTINUA))
            }
            OperacionFinanzas.RENTA -> {
                val a = numero(CampoFinanzas.CUOTA, e.cuota, contexto)
                val i = porcentaje(CampoFinanzas.TIPO, e.tipo, contexto)
                val n = entero(CampoFinanzas.TERMINOS, e.terminos, contexto, 1..100_000)
                SalidaFinanzas.Renta(a, i, n, e.prepagable, Rentas.valorActual(a, i, n, e.prepagable), Rentas.valorFinal(a, i, n, e.prepagable))
            }
            OperacionFinanzas.VAN_TIR -> {
                val f = leerFlujos(e.flujos, contexto)
                if (f.size > 10_000) throw FalloCampo(CampoFinanzas.FLUJOS, Motivo.Texto("como mucho 10 000 flujos"))
                val tasa = porcentaje(CampoFinanzas.TASA, e.tasa, contexto)
                SalidaFinanzas.VanTir(f, tasa, VanTir.van(f, tasa), VanTir.tir(f, ctx))
            }
            OperacionFinanzas.BONO -> {
                val nominal = positivo(CampoFinanzas.NOMINAL, e.nominal, contexto)
                val cupon = porcentaje(CampoFinanzas.CUPON, e.cupon, contexto).also { if (it < 0) throw FalloCampo(CampoFinanzas.CUPON, Motivo.Texto("no puede ser negativo")) }
                val n = periodos(e.anos, e.periodos, contexto)
                val bono = Bono(nominal, cupon, n.toDouble() / e.periodos, e.periodos)
                val y = if (e.desdePrecio) {
                    val p = positivo(CampoFinanzas.PRECIO, e.precio, contexto)
                    try {
                        Bonos.rendimiento(bono, p, ctx)
                    } catch (x: IllegalArgumentException) {
                        throw FalloCampo(CampoFinanzas.PRECIO, Motivo.Texto(x.message ?: ""))
                    }
                } else {
                    porcentaje(CampoFinanzas.RENDIMIENTO, e.rendimiento, contexto).also { if (it / e.periodos <= -1.0) throw FalloCampo(CampoFinanzas.RENDIMIENTO, Motivo.Texto("debe ser mayor que −100 % por periodo")) }
                }
                SalidaFinanzas.Bono(bono, Bonos.precio(bono, y), y, Bonos.duracionMacaulay(bono, y), Bonos.duracionModificada(bono, y), Bonos.convexidad(bono, y), e.desdePrecio)
            }
            OperacionFinanzas.OPCIONES -> opciones(e, contexto, ctx)
        }
    } catch (x: FalloCampo) {
        SalidaFinanzas.ErrorEntrada(x.campo, x.motivo)
    } catch (x: IllegalArgumentException) {
        SalidaFinanzas.Interrumpido(x.message ?: x::class.simpleName.orEmpty())
    }

    /** Fase 26P: la valoración de una opción (r y σ escritos en %). */
    private fun opciones(e: EntradaFinanzas, contexto: Contexto, ctx: ContextoCalculo): SalidaFinanzas {
        val s = positivo(CampoFinanzas.SPOT, e.spot, contexto)
        val k = positivo(CampoFinanzas.STRIKE, e.strike, contexto)
        val r = numero(CampoFinanzas.TASA, e.tasa, contexto) / 100
        if (kotlin.math.abs(r) > 1) throw FalloCampo(CampoFinanzas.TASA, Motivo.Texto("entre −100 % y 100 %"))
        val sigma = positivo(CampoFinanzas.VOLATILIDAD, e.volatilidad, contexto) / 100
        if (sigma > 5) throw FalloCampo(CampoFinanzas.VOLATILIDAD, Motivo.Texto("como mucho 500 %"))
        val t = positivo(CampoFinanzas.VENCIMIENTO, e.vencimiento, contexto)
        if (t > 100) throw FalloCampo(CampoFinanzas.VENCIMIENTO, Motivo.Texto("como mucho 100 años"))
        val n = entero(CampoFinanzas.PASOS, e.pasos, contexto, 1..es.rafael.calcnumerica.core.finance.Opciones.MAX_PASOS)
        val m = entero(CampoFinanzas.SIMULACIONES, e.simulaciones, contexto, 0..es.rafael.calcnumerica.core.finance.Opciones.MAX_SIMULACIONES)
        val semilla = e.semilla.trim().toLongOrNull() ?: throw FalloCampo(CampoFinanzas.SEMILLA, if (e.semilla.isBlank()) Motivo.Falta else Motivo.NoEsEntero)
        val mercado = if (e.precioMercado.isBlank()) null else positivo(CampoFinanzas.PRECIO_MERCADO, e.precioMercado, contexto)
        val o = es.rafael.calcnumerica.core.finance.Opcion(s, k, r, sigma, t, e.call, e.americana)
        return when (val res = es.rafael.calcnumerica.core.finance.Opciones.valorar(o, n, m, semilla, mercado, ctx)) {
            is es.rafael.calcnumerica.core.common.Resultado.Exito -> SalidaFinanzas.Opciones(res.valor, res.avisos.map { it.mensaje }, GraficosFinanzas.convergenciaArbol(res.valor))
            is es.rafael.calcnumerica.core.common.Resultado.Fallo -> SalidaFinanzas.Interrumpido(res.error.mensaje)
        }
    }

    /**
     * El resultado como variable: el cuadro como tabla (periodo, cuota, interés, amortización, pendiente); [TIN, TAE]; los tres montantes; [VA, VF];
     * [VAN, TIR₁, TIR₂…]; y [precio, rendimiento, Macaulay, modificada, convexidad].
     */
    fun comoValor(s: SalidaFinanzas): Valor? = when (s) {
        is SalidaFinanzas.Prestamo -> Valor.Tabla(
            listOf("periodo", "cuota", "interes", "amortizacion", "pendiente"),
            s.cuadro.filas.map { doubleArrayOf(it.periodo.toDouble(), it.cuota.toDouble(), it.interes.toDouble(), it.amortizacion.toDouble(), it.pendiente.toDouble()) },
        )
        is SalidaFinanzas.Tipos -> Valor.Vector(doubleArrayOf(s.tin, s.tae))
        is SalidaFinanzas.Capital -> Valor.Vector(doubleArrayOf(s.simple, s.compuesta, s.continua))
        is SalidaFinanzas.Renta -> Valor.Vector(doubleArrayOf(s.actual, s.final))
        is SalidaFinanzas.VanTir -> Valor.Vector((listOf(s.van) + s.tir.tirs).toDoubleArray())
        is SalidaFinanzas.Bono -> Valor.Vector(doubleArrayOf(s.precio, s.rendimiento, s.macaulay, s.modificada, s.convexidad))
        is SalidaFinanzas.Opciones -> Valor.Vector(doubleArrayOf(s.v.precio, s.v.griegas.delta, s.v.griegas.gamma, s.v.griegas.vega, s.v.griegas.theta, s.v.griegas.rho))
        else -> null
    }

    fun nombreBase(s: SalidaFinanzas): String = when (s) {
        is SalidaFinanzas.Prestamo -> "cuadro"
        is SalidaFinanzas.Tipos -> "tipos"
        is SalidaFinanzas.Capital -> "montantes"
        is SalidaFinanzas.Renta -> "renta"
        is SalidaFinanzas.VanTir -> "vantir"
        is SalidaFinanzas.Bono -> "bono"
        is SalidaFinanzas.Opciones -> "opcion"
        else -> "r"
    }
}

/** Módulo «Finanzas» (fase 21F). */
/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploFinanzasNombrado(@StringRes val nombre: Int, val operacion: OperacionFinanzas, val ajuste: (EntradaFinanzas) -> EntradaFinanzas = { it }) {
    HIPOTECA(R.string.fi_ej_hipoteca, OperacionFinanzas.PRESTAMO),
    TAE(R.string.fi_ej_tae, OperacionFinanzas.TIPOS),
    COMPUESTO(R.string.fi_ej_compuesto, OperacionFinanzas.CAPITAL),
    RENTA(R.string.fi_ej_renta, OperacionFinanzas.RENTA),
    DOS_TIR(R.string.fi_ej_dos_tir, OperacionFinanzas.VAN_TIR),
    BONO(R.string.fi_ej_bono, OperacionFinanzas.BONO),
    OPCION(R.string.fi_ej_opcion, OperacionFinanzas.OPCIONES),
}

/** Qué muestra cada ejemplo. */
val EjemploFinanzasNombrado.queMuestra: Int
    get() = when (this) {
    EjemploFinanzasNombrado.HIPOTECA -> R.string.fi_qm_hipoteca
    EjemploFinanzasNombrado.TAE -> R.string.fi_qm_tae
    EjemploFinanzasNombrado.COMPUESTO -> R.string.fi_qm_compuesto
    EjemploFinanzasNombrado.RENTA -> R.string.fi_qm_renta
    EjemploFinanzasNombrado.DOS_TIR -> R.string.fi_qm_dos_tir
    EjemploFinanzasNombrado.BONO -> R.string.fi_qm_bono
    EjemploFinanzasNombrado.OPCION -> R.string.fi_qm_opcion
    }

class FinanzasViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoFinanzas())
    val estado: StateFlow<EstadoFinanzas> = _estado
    private var trabajo: Job? = null
    private var cancelado: AtomicBoolean? = null

    fun cambiar(entrada: EntradaFinanzas) = _estado.update { it.copy(entrada = entrada) }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Rellena la operación con el ejemplo del plan: la hipoteca de 100 000 € a 30 años al 3 %, (−100, 230, −132), un bono a la par… */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.operacion) {
                OperacionFinanzas.PRESTAMO -> e.copy(capital = "100000", tipo = "3", tipoEsTae = false, periodos = 12, anos = "30", sistema = SistemaAmortizacion.FRANCES, centimos = true)
                OperacionFinanzas.TIPOS -> e.copy(tipo = "3", tipoEsTae = false, periodos = 12)
                OperacionFinanzas.CAPITAL -> e.copy(capital = "1000", tipo = "5", anos = "3")
                OperacionFinanzas.RENTA -> e.copy(cuota = "1000", tipo = "5", terminos = "10", prepagable = false)
                OperacionFinanzas.VAN_TIR -> e.copy(flujos = "-100; 230; -132", tasa = "5")
                OperacionFinanzas.BONO -> e.copy(nominal = "1000", cupon = "5", anos = "10", periodos = 2, rendimiento = "5", desdePrecio = false)
                OperacionFinanzas.OPCIONES -> e.copy(spot = "100", strike = "100", tasa = "5", volatilidad = "20", vencimiento = "1", pasos = "1000", simulaciones = "100000", semilla = "1", precioMercado = "", call = true, americana = false)
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploFinanzasNombrado) {
        cambiar(_estado.value.entrada.copy(operacion = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(): String = sesion.nombreLibre(InterpreteFinanzas.nombreBase(_estado.value.salida))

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
        _estado.update { it.copy(salida = SalidaFinanzas.Nada, enCurso = true) }
        trabajo = viewModelScope.launch {
            val salida = withContext(Dispatchers.Default) {
                val ctx = ContextoLimitado(limites, cancelado = { bandera.get() })
                try {
                    InterpreteFinanzas.calcular(entrada, sesion.interprete.contexto, ctx)
                } catch (e: InterrupcionCalculo) {
                    SalidaFinanzas.Interrumpido(e.error.mensaje)
                }
            }
            if (!bandera.get() || salida is SalidaFinanzas.Interrumpido) _estado.update { it.copy(salida = salida, enCurso = false) }
        }
    }
}
