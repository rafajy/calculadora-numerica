package es.rafael.calcnumerica.nativa.ui.interpolacion

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import es.rafael.calcnumerica.nativa.sesion.numeroApertura
import es.rafael.calcnumerica.nativa.sesion.Apertura
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.nativa.ui.conSeparador
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.interp.AjusteBase
import es.rafael.calcnumerica.core.interp.AjusteNoLineal
import es.rafael.calcnumerica.core.interp.CombinacionBases
import es.rafael.calcnumerica.core.interp.FuncionBase
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.interp.ModeloParametrico
import es.rafael.calcnumerica.core.interp.OpcionesAjuste
import es.rafael.calcnumerica.core.interp.Perdida
import es.rafael.calcnumerica.core.interp.RegresionPolinomica
import es.rafael.calcnumerica.core.interp.RegresionRobusta
import es.rafael.calcnumerica.core.interp.ResultadoAjuste
import es.rafael.calcnumerica.core.interp.Hermite
import es.rafael.calcnumerica.core.interp.LagrangeBaricentrico
import es.rafael.calcnumerica.core.interp.Newton
import es.rafael.calcnumerica.core.interp.ResultadoInterpolacion
import es.rafael.calcnumerica.core.interp.SplineCubico
import es.rafael.calcnumerica.core.interp.SplineNatural
import es.rafael.calcnumerica.core.interp.ResultadoSuavizado
import es.rafael.calcnumerica.core.interp.Suavizado
import es.rafael.calcnumerica.core.plot.GraficosInterp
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

/** Los métodos del módulo en el orden del menú: interpolación (9A), ajuste (9B y 19M) y suavizado (19K). */
internal val METODOS_INTERPOLACION: List<MetodoId> = listOf(
    MetodoId.INTERP_NEWTON, MetodoId.INTERP_LAGRANGE, MetodoId.INTERP_HERMITE, MetodoId.INTERP_SPLINE,
    MetodoId.AJUSTE_POLINOMICO, MetodoId.AJUSTE_ROBUSTO, MetodoId.AJUSTE_BASES, MetodoId.AJUSTE_NO_LINEAL,
    MetodoId.SUAVIZADO_MEDIA_MOVIL, MetodoId.SUAVIZADO_SAVITZKY_GOLAY, MetodoId.SUAVIZADO_SPLINE,
)

/** Si el método es un suavizado (sección «Suavizado» del menú; no evalúa en puntos). */
internal fun MetodoId.esSuavizado(): Boolean = this == MetodoId.SUAVIZADO_MEDIA_MOVIL || this == MetodoId.SUAVIZADO_SAVITZKY_GOLAY || this == MetodoId.SUAVIZADO_SPLINE

/** Si el método es un ajuste (no pasa por los puntos; admite pesos). */
internal fun MetodoId.esAjuste(): Boolean = this == MetodoId.AJUSTE_POLINOMICO || this == MetodoId.AJUSTE_ROBUSTO || this == MetodoId.AJUSTE_NO_LINEAL || this == MetodoId.AJUSTE_BASES

/** Si el ajuste itera (IRLS o Levenberg-Marquardt) y usa tolerancia e iteraciones: el de funciones base solo si es robusto. */
internal fun EntradaInterp.iterativo(): Boolean = metodo == MetodoId.AJUSTE_ROBUSTO || metodo == MetodoId.AJUSTE_NO_LINEAL || (metodo == MetodoId.AJUSTE_BASES && robusta)

/** De dónde salen los puntos: escritos a mano o de una variable de la sesión (una tabla, un CSV importado, una matriz). */
enum class FuenteDatos { MANUAL, VARIABLE }

/** La copia a precisión completa de más caracteres no se ofrece (el portapapeles de Android no admite textos enormes). */
internal const val MAX_COPIA = 200_000

/** Los textos del formulario (se interpretan al calcular). */
data class EntradaInterp(
    val metodo: MetodoId = MetodoId.INTERP_NEWTON,
    val fuente: FuenteDatos = FuenteDatos.MANUAL,
    val puntos: String = "",
    val variable: String = "",
    val evaluar: String = "",
    /** Ajustes: la tercera columna de los datos son los pesos wᵢ. */
    val conPesos: Boolean = false,
    val grado: String = "1",
    val perdida: Perdida = Perdida.HUBER,
    val modelo: String = "",
    /** «a = 1, b = 0.1»: los nombres de los parámetros y sus valores iniciales. */
    val parametros: String = "",
    val tolerancia: String = "1e-10",
    val maxIteraciones: String = "200",
    /** Suavizado: los puntos (impares) de la ventana de la media móvil y de Savitzky–Golay. */
    val ventana: String = "5",
    /** Spline de suavizado: λ por validación cruzada generalizada (GCV) o el escrito en [lambda]. */
    val lambdaAuto: Boolean = true,
    val lambda: String = "",
    /** Ajuste con funciones base (19M): una base por línea, en x. */
    val bases: String = "",
    /** Ajuste con funciones base: robusto (IRLS con [perdida]) o por mínimos cuadrados. */
    val robusta: Boolean = false,
)

enum class CampoInterp(@StringRes val nombre: Int) {
    PUNTOS(R.string.ip_campo_puntos), VARIABLE(R.string.ip_campo_variable), EVALUAR(R.string.ip_campo_evaluar), GRADO(R.string.ip_campo_grado),
    MODELO(R.string.ip_campo_modelo), PARAMETROS(R.string.ip_campo_parametros), TOLERANCIA(R.string.ip_campo_tolerancia), ITERACIONES(R.string.ip_campo_iteraciones),
    VENTANA(R.string.ip_campo_ventana), LAMBDA(R.string.ip_campo_lambda), BASES(R.string.ip_campo_bases),
}

/** Lo que se muestra de un interpolante o de un ajuste, preparado en segundo plano. */
class PresentacionInterp(
    val escena: PlotScene?,
    /** La fórmula término a término (con la coma decimal). */
    val formula: List<String>,
    /** La expresión a precisión completa para «Guardar como función» (`null` en el spline o si no cabe). */
    val expresion: String?,
    val motivoSinExpresion: String?,
    /** El texto que se copia al portapapeles, o `null` si es demasiado largo. */
    val copia: String?,
    val esSpline: Boolean,
    val funcionSpline: Valor.FuncionTabulada?,
    val tramos: Valor.Tabla?,
    /** Ajustes: cada parámetro con su valor, error estándar e IC 95 % («a = 1,9957 ± 0,0154  (IC 95 %: 1,96 … 2,03)»). */
    val parametros: List<String> = emptyList(),
    val tablaCoeficientes: Valor.Tabla? = null,
    val residuos: Valor.Tabla? = null,
    val escenaResiduos: PlotScene? = null,
    /** «σ = …   R² = …   n − p = …». */
    val estadisticos: String? = null,
    /** Suavizado: la tabla (x, y, suavizado, residuo[, derivada]); la función tabulada va en [funcionSpline]. */
    val esSuavizado: Boolean = false,
    val suavizado: Valor.Tabla? = null,
    /** Fase 28G: la función para «Abrir en…» (la expresión, o el spline como `piecewise` de sus tramos), con el intervalo de los datos. */
    val apertura: Apertura.Funcion? = null,
)

sealed interface SalidaInterp {
    data object Nada : SalidaInterp
    data class ErrorEntrada(val campo: CampoInterp, val motivo: Motivo) : SalidaInterp
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val presentacion: PresentacionInterp?, val entrada: EntradaInterp? = null) : SalidaInterp
}

data class EstadoInterp(val entrada: EntradaInterp = EntradaInterp(), val salida: SalidaInterp = SalidaInterp.Nada, val enCurso: Boolean = false)

/** Lo ya interpretado del formulario. */
internal class PlanInterp(
    val metodo: MetodoId,
    val x: DoubleArray,
    val y: DoubleArray,
    val dy: DoubleArray?,
    val puntos: DoubleArray,
    val pesos: DoubleArray? = null,
    val grado: Int = 1,
    val perdida: Perdida = Perdida.HUBER,
    val fuenteModelo: String = "",
    val modelo: ModeloParametrico? = null,
    val nombres: List<String> = emptyList(),
    val iniciales: DoubleArray = DoubleArray(0),
    val opciones: OpcionesAjuste = OpcionesAjuste(),
    val ventana: Int = 5,
    /** `null`: por GCV. */
    val lambda: Double? = null,
    val bases: List<FuncionBase> = emptyList(),
    /** Ajuste con funciones base: la pérdida robusta, o `null` para mínimos cuadrados. */
    val perdidaBases: Perdida? = null,
) {
    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.INTERP_NEWTON -> Newton.interpolar(x, y, puntos, ctx)
        MetodoId.INTERP_LAGRANGE -> LagrangeBaricentrico.interpolar(x, y, puntos, ctx)
        MetodoId.INTERP_HERMITE -> Hermite.interpolar(x, y, checkNotNull(dy), puntos, ctx)
        MetodoId.INTERP_SPLINE -> SplineNatural.interpolar(x, y, puntos, ctx)
        MetodoId.AJUSTE_POLINOMICO -> RegresionPolinomica.ajustar(x, y, grado, pesos, puntos, ctx)
        MetodoId.AJUSTE_ROBUSTO -> RegresionRobusta.ajustar(x, y, grado, perdida, pesos, puntos, opciones, ctx)
        MetodoId.AJUSTE_BASES -> AjusteBase.ajustar(bases, x, y, pesos, perdidaBases, puntos, opciones, ctx)
        MetodoId.AJUSTE_NO_LINEAL -> AjusteNoLineal.ajustar(fuenteModelo, checkNotNull(modelo), nombres, iniciales, x, y, pesos, puntos, opciones, ctx)
        MetodoId.SUAVIZADO_MEDIA_MOVIL -> Suavizado.mediaMovil(x, y, ventana, ctx)
        MetodoId.SUAVIZADO_SAVITZKY_GOLAY -> Suavizado.savitzkyGolay(x, y, ventana, grado, ctx)
        MetodoId.SUAVIZADO_SPLINE -> Suavizado.splineSuavizado(x, y, lambda, ctx)
        else -> throw IllegalArgumentException("$metodo no es un método de interpolación ni de ajuste")
    }

    /** La fórmula, las gráficas y la copia (en el hilo del cálculo: con 10⁵ tramos no es instantáneo). */
    fun presentar(valor: ConSalidas, ctx: ContextoCalculo): PresentacionInterp? = when (valor) {
        is ResultadoInterpolacion -> presentarInterpolacion(valor, ctx)
        is ResultadoAjuste -> presentarAjuste(valor, ctx)
        is ResultadoSuavizado -> presentarSuavizado(valor, ctx)
        else -> null
    }

    private fun presentarSuavizado(r: ResultadoSuavizado, ctx: ContextoCalculo): PresentacionInterp {
        ctx.punto()
        val escena = GraficosInterp.suavizado(r)
        val escenaResiduos = GraficosInterp.residuos(r.x, r.residuos)
        val rms = kotlin.math.sqrt(r.residuos.sumOf { it * it } / r.residuos.size)
        val est = listOfNotNull(
            r.lambda?.let { "λ = ${comaDecimal(it)}" + if (r.porGcv) " (GCV)" else "" },
            r.gradosEfectivos?.let { "gl = ${FormulaLegible.corto(it).conSeparador()}" },
            "rms(y − s) = ${comaDecimal(rms)}",
        ).joinToString("    ")
        return PresentacionInterp(
            escena, emptyList(), null, null, null, false, r.funcion, null,
            escenaResiduos = escenaResiduos, estadisticos = est, esSuavizado = true, suavizado = r.tabla(),
        )
    }

    private fun presentarInterpolacion(r: ResultadoInterpolacion, ctx: ContextoCalculo): PresentacionInterp {
        val i = r.interpolante
        ctx.punto()
        val escena = GraficosInterp.interpolante(i, x, y, r.puntos, r.valores)
        ctx.punto()
        val spline = i as? SplineCubico
        val copia = if (spline != null && spline.funcion.numPuntos > MAX_TRAMOS_COPIA) null else i.copiaCompleta().takeIf { it.length <= MAX_COPIA }
        val paraAbrir = i.expresion() ?: spline?.tramos()?.takeIf { it.size <= MAX_TRAMOS_APERTURA }?.let { t ->
            // fase 28G: el spline como piecewise(x < x₁, S₁, x < x₂, S₂, …, Sₙ), a precisión completa
            if (t.size == 1) t[0].expresion() else "piecewise(" + t.dropLast(1).joinToString(", ") { "x < ${numeroApertura(it.x1)}, ${it.expresion()}" } + ", ${t.last().expresion()})"
        }
        return PresentacionInterp(
            escena, i.formulaLegible({ comaDecimal(it) }, MAX_LINEAS_FORMULA), i.expresion(), i.motivoSinExpresion(), copia,
            spline != null, spline?.funcion, spline?.tablaTramos(), apertura = paraAbrir?.let { aperturaEnLosDatos(it) },
        )
    }

    private fun presentarAjuste(r: ResultadoAjuste, ctx: ContextoCalculo): PresentacionInterp {
        val m = r.modelo
        ctx.punto()
        val escena = GraficosInterp.interpolante(m, x, y, r.puntos, r.valores)
        val escenaResiduos = GraficosInterp.residuos(x, r.residuos)
        val se = r.erroresEstandar
        val c = r.coeficientes
        val lineas = r.nombres.indices.map { k ->
            val base = "${r.nombres[k]}" + ((m as? CombinacionBases)?.let { " (${it.textos[k]})" } ?: "") + " = ${comaDecimal(c[k])}"
            if (se == null) base else {
                val ic = r.intervalo(k, 0.95)
                base + " ± ${comaDecimal(se[k])}" + (ic?.let { "  (IC 95 %: ${comaDecimal(it.first)} … ${comaDecimal(it.second)})" } ?: "")
            }
        }
        val est = listOfNotNull(r.sigma?.let { "σ = ${comaDecimal(it)}" }, r.r2?.let { "R² = ${FormulaLegible.corto(it).conSeparador()}" }, "n − p = ${r.gradosLibertad}").joinToString("    ")
        return PresentacionInterp(
            escena, m.formulaLegible({ comaDecimal(it) }, MAX_LINEAS_FORMULA), m.expresion(), m.motivoSinExpresion(), m.copiaCompleta().takeIf { it.length <= MAX_COPIA },
            false, null, null, lineas, r.tablaCoeficientes(), r.tablaResiduos(), escenaResiduos, est, apertura = m.expresion()?.let { aperturaEnLosDatos(it) },
        )
    }

    /** La función en el intervalo de los datos [mín x, máx x]. */
    private fun aperturaEnLosDatos(expresion: String) = Apertura.Funcion(expresion, numeroApertura(x.min()), numeroApertura(x.max()))

    companion object {
        const val MAX_LINEAS_FORMULA = 60

        /** Fase 28G: un spline de más tramos no se lleva a otro módulo (el `piecewise` sería enorme y lento de evaluar). */
        const val MAX_TRAMOS_APERTURA = 200
        const val MAX_TRAMOS_COPIA = 1500

        fun comaDecimal(v: Double): String = FormulaLegible.corto(v).conSeparador().let { if (it.startsWith("-")) "−" + it.substring(1) else it }
    }
}

internal object InterpreteInterp {
    class Fallo(val campo: CampoInterp, val motivo: Motivo)

    private class FalloCampo(val campo: CampoInterp, val motivo: Motivo) : ExcepcionLigera(null)

    /** [valorDe] da el valor actual de una variable de la sesión (los datos importados de un CSV son una variable). */
    fun planear(e: EntradaInterp, contexto: Contexto, valorDe: (String) -> Valor? = { null }): Pair<PlanInterp?, Fallo?> {
        try {
            val hermite = e.metodo == MetodoId.INTERP_HERMITE
            val conPesos = e.metodo.esAjuste() && e.conPesos
            val columnas = if (hermite || conPesos) 3 else 2
            val nombres = if (hermite) "x, y, y′" else if (conPesos) "x, y, peso" else "x, y"
            val filas: List<DoubleArray> = if (e.fuente == FuenteDatos.MANUAL) manual(e.puntos, columnas, nombres, contexto) else deVariable(e.variable, columnas, nombres, valorDe)
            val x = DoubleArray(filas.size) { filas[it][0] }
            val y = DoubleArray(filas.size) { filas[it][1] }
            val dy = if (hermite) DoubleArray(filas.size) { filas[it][2] } else null
            val pesos = if (conPesos) DoubleArray(filas.size) { filas[it][2] } else null
            fun entero(campo: CampoInterp, texto: String, min: Int, max: Int): Int {
                if (texto.isBlank()) throw FalloCampo(campo, Motivo.Falta)
                val v = texto.trim().toIntOrNull() ?: throw FalloCampo(campo, Motivo.NoEsEntero)
                if (v !in min..max) throw FalloCampo(campo, Motivo.Texto("debe estar entre $min y $max"))
                return v
            }
            if (e.metodo.esSuavizado()) return planearSuavizado(e, x, y, contexto, ::entero) to null
            val textos = e.evaluar.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val puntos = DoubleArray(textos.size) { k ->
                InterpreteRaices.escalar(textos[k], contexto) ?: throw FalloCampo(CampoInterp.EVALUAR, Motivo.Texto("«${textos[k]}» no es un número"))
            }
            if (!e.metodo.esAjuste()) return PlanInterp(e.metodo, x, y, dy, puntos) to null
            val opciones = if (e.iterativo()) {
                if (e.tolerancia.isBlank()) throw FalloCampo(CampoInterp.TOLERANCIA, Motivo.Falta)
                val tol = InterpreteRaices.escalar(e.tolerancia, contexto) ?: throw FalloCampo(CampoInterp.TOLERANCIA, Motivo.NoEsNumero)
                if (!(tol > 0 && tol < 1)) throw FalloCampo(CampoInterp.TOLERANCIA, Motivo.Texto("debe estar entre 0 y 1"))
                OpcionesAjuste(tol, entero(CampoInterp.ITERACIONES, e.maxIteraciones, 1, 100_000))
            } else OpcionesAjuste()
            if (e.metodo == MetodoId.AJUSTE_BASES) {
                return PlanInterp(e.metodo, x, y, null, puntos, pesos, opciones = opciones, bases = bases(e.bases, contexto), perdidaBases = e.perdida.takeIf { e.robusta }) to null
            }
            if (e.metodo != MetodoId.AJUSTE_NO_LINEAL) {
                val grado = entero(CampoInterp.GRADO, e.grado, 0, RegresionPolinomica.MAX_GRADO)
                return PlanInterp(e.metodo, x, y, null, puntos, pesos, grado, e.perdida, opciones = opciones) to null
            }
            // ajuste no lineal: los parámetros «a = 1, b = 0.1» y el modelo en x y esos parámetros
            if (e.parametros.isBlank()) throw FalloCampo(CampoInterp.PARAMETROS, Motivo.Falta)
            val pares = e.parametros.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { par ->
                val i = par.indexOf('=')
                if (i <= 0) throw FalloCampo(CampoInterp.PARAMETROS, Motivo.Texto("«$par»: escribe nombre = valor inicial (a = 1)"))
                val nombre = par.substring(0, i).trim()
                contexto.motivoNombreInvalido(nombre)?.let { throw FalloCampo(CampoInterp.PARAMETROS, Motivo.Texto("«$nombre»: $it")) }
                if (nombre == "x") throw FalloCampo(CampoInterp.PARAMETROS, Motivo.Texto("«x» es la variable del modelo, no un parámetro"))
                val v = InterpreteRaices.escalar(par.substring(i + 1).trim(), contexto) ?: throw FalloCampo(CampoInterp.PARAMETROS, Motivo.Texto("el valor inicial de «$nombre» no es un número"))
                nombre to v
            }
            val nombresP = pares.map { it.first }
            if (nombresP.toSet().size != nombresP.size) throw FalloCampo(CampoInterp.PARAMETROS, Motivo.Texto("hay nombres repetidos"))
            val fuente = e.modelo.trim().removePrefix("y =").removePrefix("y=").trim()
            if (fuente.isEmpty()) throw FalloCampo(CampoInterp.MODELO, Motivo.Falta)
            val f = when (val c = CompiladorReal.compilar(fuente, listOf("x") + nombresP, contexto)) {
                is Analizado.Ok -> c.valor
                is Analizado.Error -> throw FalloCampo(CampoInterp.MODELO, Motivo.Texto(c.error.mensaje))
            }
            val modelo = ModeloParametrico { xv, p -> f.evaluar(doubleArrayOf(xv) + p) }
            return PlanInterp(e.metodo, x, y, null, puntos, pesos, fuenteModelo = fuente, modelo = modelo, nombres = nombresP, iniciales = pares.map { it.second }.toDoubleArray(), opciones = opciones) to null
        } catch (f: FalloCampo) {
            return null to Fallo(f.campo, f.motivo)
        }
    }

    /** Las funciones base, una por línea (las vacías y las que empiezan por `#` no cuentan; «φ =» o «y =» delante se aceptan), compiladas en x. */
    private fun bases(texto: String, contexto: Contexto): List<FuncionBase> {
        val lista = ArrayList<FuncionBase>()
        texto.lines().forEachIndexed { k, bruta ->
            var linea = bruta.trim()
            if (linea.isEmpty() || linea.startsWith("#")) return@forEachIndexed
            Regex("^[A-Za-zφ_][A-Za-z0-9_₀-₉]*\\s*=(?!=)").find(linea)?.let { linea = linea.substring(it.range.last + 1).trim() }
            if (linea.isEmpty()) throw FalloCampo(CampoInterp.BASES, Motivo.Texto("línea ${k + 1}: falta la función"))
            val f = when (val c = CompiladorReal.compilar(linea, listOf("x"), contexto)) {
                is Analizado.Ok -> c.valor
                is Analizado.Error -> throw FalloCampo(CampoInterp.BASES, Motivo.Texto("línea ${k + 1} («$linea»): ${c.error.mensaje}"))
            }
            lista.add(FuncionBase(linea, FuncionEscalar { v -> f.evaluar(doubleArrayOf(v)) }))
        }
        if (lista.isEmpty()) throw FalloCampo(CampoInterp.BASES, Motivo.Falta)
        if (lista.size > AjusteBase.MAX_BASES) throw FalloCampo(CampoInterp.BASES, Motivo.Texto("como mucho ${AjusteBase.MAX_BASES} funciones base y hay ${lista.size}"))
        return lista
    }

    /** El suavizado: la ventana (media móvil, Savitzky–Golay), el grado (Savitzky–Golay) y λ (spline; vacío = GCV). Sin puntos de evaluación. */
    private fun planearSuavizado(e: EntradaInterp, x: DoubleArray, y: DoubleArray, contexto: Contexto, entero: (CampoInterp, String, Int, Int) -> Int): PlanInterp {
        val sinPuntos = DoubleArray(0)
        return when (e.metodo) {
            MetodoId.SUAVIZADO_SPLINE -> {
                val lambda = if (e.lambdaAuto) null else {
                    if (e.lambda.isBlank()) throw FalloCampo(CampoInterp.LAMBDA, Motivo.Falta)
                    val l = InterpreteRaices.escalar(e.lambda, contexto) ?: throw FalloCampo(CampoInterp.LAMBDA, Motivo.NoEsNumero)
                    if (!(l >= 0.0)) throw FalloCampo(CampoInterp.LAMBDA, Motivo.Texto("debe ser ≥ 0"))
                    l
                }
                PlanInterp(e.metodo, x, y, null, sinPuntos, lambda = lambda)
            }
            else -> {
                val ventana = entero(CampoInterp.VENTANA, e.ventana, 3, Suavizado.MAX_VENTANA)
                val grado = if (e.metodo == MetodoId.SUAVIZADO_SAVITZKY_GOLAY) entero(CampoInterp.GRADO, e.grado, 0, Suavizado.MAX_GRADO) else 0
                PlanInterp(e.metodo, x, y, null, sinPuntos, grado = grado, ventana = ventana)
            }
        }
    }

    /**
     * Una fila por línea: los valores separados por comas, punto y coma o tabuladores (o, si no hay ninguno, por espacios); cada valor puede
     * ser una expresión (`pi/2`). Las líneas vacías y las que empiezan por `#` no cuentan.
     */
    private fun manual(texto: String, columnas: Int, nombres: String, contexto: Contexto): List<DoubleArray> {
        val filas = ArrayList<DoubleArray>()
        texto.lines().forEachIndexed { k, bruta ->
            val linea = bruta.trim()
            if (linea.isEmpty() || linea.startsWith("#")) return@forEachIndexed
            val partes = (if (linea.any { it == ',' || it == ';' || it == '\t' }) linea.split(',', ';', '\t') else linea.split(Regex("\\s+"))).map { it.trim() }
            if (partes.size != columnas || partes.any { it.isEmpty() }) {
                throw FalloCampo(CampoInterp.PUNTOS, Motivo.Texto("línea ${k + 1}: se esperaban $columnas valores ($nombres) separados por comas y hay ${partes.count { it.isNotEmpty() }}"))
            }
            filas.add(DoubleArray(columnas) { j -> InterpreteRaices.escalar(partes[j], contexto) ?: throw FalloCampo(CampoInterp.PUNTOS, Motivo.Texto("línea ${k + 1}: «${partes[j]}» no es un número")) })
        }
        if (filas.isEmpty()) throw FalloCampo(CampoInterp.PUNTOS, Motivo.Falta)
        return filas
    }

    /** Los datos de una variable: una tabla o una matriz con 2 columnas (3 en Hermite o con pesos) o una función tabulada. */
    private fun deVariable(nombre: String, columnas: Int, nombres: String, valorDe: (String) -> Valor?): List<DoubleArray> {
        val n = nombre.trim()
        if (n.isEmpty()) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Falta)
        val valor = valorDe(n) ?: throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto("no hay ninguna variable llamada «$n» (importa los datos con «Importar CSV»)"))
        val faltan = "«$n» necesita al menos $columnas columnas ($nombres)"
        return when (valor) {
            is Valor.FuncionTabulada -> if (columnas == 3) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto("$faltan; una función tabulada solo tiene x e y")) else {
                val xs = valor.xs()
                val ys = valor.ys()
                List(xs.size) { doubleArrayOf(xs[it], ys[it]) }
            }
            is Valor.Tabla -> if (valor.columnas.size < columnas) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto(faltan)) else List(valor.numFilas) { i -> DoubleArray(columnas) { j -> valor[i, j] } }
            is Valor.Matriz -> if (valor.columnas < columnas) throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto(faltan)) else List(valor.filas) { i -> DoubleArray(columnas) { j -> valor[i, j] } }
            else -> throw FalloCampo(CampoInterp.VARIABLE, Motivo.Texto("«$n» no es una tabla de datos (es un número, un vector…)"))
        }
    }
}

/** Módulo Interpolación (SPEC §12): valida el formulario, interpola en segundo plano (cancelable) y prepara fórmula, gráfica y copia. */
/** La recta de las referencias (mpmath): a₀ = 1,0733…, a₁ = 1,9939… */
internal const val EJEMPLO_RECTA = "1, 2.9\n2, 5.2\n3, 6.8\n4, 9.4\n5, 11.1\n6, 12.8\n7, 15.3\n8, 16.9\n9, 19.2\n10, 20.8"

/** y ≈ 2 + 3x con tres valores atípicos (los puntos 4, 9 y 13). */
internal const val EJEMPLO_ATIPICOS = "0, 2.0\n1, 5.1\n2, 7.9\n3, 41.0\n4, 14.1\n5, 16.9\n6, 20.0\n7, 23.1\n8, -1.0\n9, 29.0\n10, 32.1\n11, 34.9\n12, 70.0\n13, 41.1\n14, 43.9"

/** sin x con ruido gaussiano (σ = 0,15, semilla fija) en 41 puntos de [0, 10]: el ejemplo del suavizado. */
internal const val EJEMPLO_RUIDO = "0, -0.116\n0.25, 0.012\n0.5, 0.301\n0.75, 0.659\n1, 0.442\n1.25, 1.264\n1.5, 0.977\n1.75, 1.066\n2, 0.901\n2.25, 0.894\n2.5, 0.543\n2.75, 0.486\n3, 0.245\n3.25, -0.025\n3.5, -0.424\n3.75, -0.391\n4, -0.740\n4.25, -0.840\n4.5, -0.922\n4.75, -0.820\n5, -1.145\n5.25, -0.702\n5.5, -0.655\n5.75, -0.655\n6, -0.083\n6.25, 0.108\n6.5, 0.220\n6.75, 0.299\n7, 0.588\n7.25, 0.717\n7.5, 1.183\n7.75, 0.850\n8, 1.086\n8.25, 0.563\n8.5, 0.819\n8.75, 0.812\n9, 0.381\n9.25, -0.094\n9.5, -0.138\n9.75, -0.267\n10, -0.593"

/** y ≈ 2·sin x + 0,5·eˣ − 1 con ruido gaussiano (σ = 0,05, semilla fija): el ejemplo de las funciones base. */
internal const val EJEMPLO_BASES = "0, -0.539\n0.25, 0.058\n0.5, 0.724\n0.75, 1.414\n1, 1.909\n1.25, 2.748\n1.5, 3.229\n1.75, 3.873\n2, 4.510\n2.25, 5.339\n2.5, 6.270\n2.75, 7.620\n3, 9.360\n3.25, 11.707\n3.5, 14.832\n3.75, 19.178\n4, 24.791"

/** y ≈ 2·e^(0,5x) con ruido (la referencia exponencial de mpmath). */
internal const val EJEMPLO_EXPONENCIAL = "0, 2.05\n0.5, 2.53\n1, 3.31\n1.5, 4.18\n2, 5.39\n2.5, 7.04\n3, 8.92\n3.5, 11.63\n4, 14.71\n4.5, 19.05\n5, 24.41"

/** Fase 29D: los ejemplos con nombre del módulo. */
enum class EjemploInterpolacionNombrado(@StringRes val nombre: Int, val operacion: MetodoId, val ajuste: (EntradaInterp) -> EntradaInterp = { it }) {
    NEWTON(R.string.ip_ej_newton, MetodoId.INTERP_NEWTON),
    HERMITE(R.string.ip_ej_hermite, MetodoId.INTERP_HERMITE),
    SPLINE(R.string.ip_ej_spline, MetodoId.INTERP_SPLINE),
    RECTA(R.string.ip_ej_recta, MetodoId.AJUSTE_POLINOMICO),
    ATIPICOS(R.string.ip_ej_atipicos, MetodoId.AJUSTE_ROBUSTO),
    EXPONENCIAL(R.string.ip_ej_exponencial, MetodoId.AJUSTE_NO_LINEAL),
    BASES(R.string.ip_ej_bases, MetodoId.AJUSTE_BASES),
    SUAVIZAR(R.string.ip_ej_suavizar, MetodoId.SUAVIZADO_SAVITZKY_GOLAY),
}

/** Qué muestra cada ejemplo. */
val EjemploInterpolacionNombrado.queMuestra: Int
    get() = when (this) {
    EjemploInterpolacionNombrado.NEWTON -> R.string.ip_qm_newton
    EjemploInterpolacionNombrado.HERMITE -> R.string.ip_qm_hermite
    EjemploInterpolacionNombrado.SPLINE -> R.string.ip_qm_spline
    EjemploInterpolacionNombrado.RECTA -> R.string.ip_qm_recta
    EjemploInterpolacionNombrado.ATIPICOS -> R.string.ip_qm_atipicos
    EjemploInterpolacionNombrado.EXPONENCIAL -> R.string.ip_qm_exponencial
    EjemploInterpolacionNombrado.BASES -> R.string.ip_qm_bases
    EjemploInterpolacionNombrado.SUAVIZAR -> R.string.ip_qm_suavizar
    }

class InterpolacionViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoInterp())
    val estado: StateFlow<EstadoInterp> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaInterp) = _estado.update { it.copy(entrada = entrada) }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.INTERPOLACION)?.let { m -> cambiar(_estado.value.entrada.copy(metodo = m)) }
    }

    /** «Ejemplo del método actual» tocado en la tarjeta: lo rellena y, con Ajustes → «Rellena y calcula», calcula. */
    fun ejemploActual() {
        ejemplo()
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Un ejemplo del método elegido (los datos escritos a mano). */
    fun ejemplo() {
        val e = _estado.value.entrada
        cambiar(
            when (e.metodo) {
                MetodoId.INTERP_HERMITE -> e.copy(fuente = FuenteDatos.MANUAL, puntos = "0, 0, 0\n1, 1, 3", evaluar = "0.5")
                MetodoId.INTERP_SPLINE -> e.copy(fuente = FuenteDatos.MANUAL, puntos = "0, 0\n1, 0.8415\n2, 0.9093\n3, 0.1411\n4, -0.7568\n5, -0.9589", evaluar = "2.5")
                MetodoId.AJUSTE_POLINOMICO -> e.copy(fuente = FuenteDatos.MANUAL, conPesos = false, grado = "1", puntos = EJEMPLO_RECTA, evaluar = "11")
                MetodoId.AJUSTE_ROBUSTO -> e.copy(fuente = FuenteDatos.MANUAL, conPesos = false, grado = "1", perdida = Perdida.HUBER, puntos = EJEMPLO_ATIPICOS, evaluar = "")
                MetodoId.AJUSTE_BASES -> e.copy(fuente = FuenteDatos.MANUAL, conPesos = false, robusta = false, bases = "sin(x)\nexp(x)\n1", puntos = EJEMPLO_BASES, evaluar = "2.5")
                MetodoId.AJUSTE_NO_LINEAL -> e.copy(fuente = FuenteDatos.MANUAL, conPesos = false, modelo = "a*exp(b*x)", parametros = "a = 1, b = 1", puntos = EJEMPLO_EXPONENCIAL, evaluar = "6")
                MetodoId.SUAVIZADO_MEDIA_MOVIL -> e.copy(fuente = FuenteDatos.MANUAL, ventana = "5", puntos = EJEMPLO_RUIDO)
                MetodoId.SUAVIZADO_SAVITZKY_GOLAY -> e.copy(fuente = FuenteDatos.MANUAL, ventana = "9", grado = "2", puntos = EJEMPLO_RUIDO)
                MetodoId.SUAVIZADO_SPLINE -> e.copy(fuente = FuenteDatos.MANUAL, lambdaAuto = true, puntos = EJEMPLO_RUIDO)
                else -> e.copy(fuente = FuenteDatos.MANUAL, puntos = "0, 1\n1, 3\n2, 7", evaluar = "1.5")
            },
        )
    }

    /** Fase 29D: un ejemplo con nombre: elige su operación, carga su ejemplo de siempre y lo ajusta; con «Rellena y calcula», calcula. */
    fun ejemplo(ej: EjemploInterpolacionNombrado) {
        cambiar(_estado.value.entrada.copy(metodo = ej.operacion))
        ejemplo()
        cambiar(ej.ajuste(_estado.value.entrada))
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    fun nombreSugerido(base: String = "datos"): String = sesion.nombreLibre(base)

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Guarda los datos de un CSV importado y los toma como fuente de los puntos. */
    fun guardarDatosImportados(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch {
            val error = sesion.guardarComoVariable(nombre, valor)
            if (error == null) cambiar(_estado.value.entrada.copy(fuente = FuenteDatos.VARIABLE, variable = nombre.trim()))
            alTerminar(error)
        }
    }

    /**
     * «Guardar como función»: un polinomio se define como `nombre(x) = <expresión a precisión completa>`; el spline y lo suavizado se guardan
     * como función tabulada (spline o lineal por tramos), que se llama igual, `nombre(x)`.
     */
    fun guardarComoFuncion(nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val p = (_estado.value.salida as? SalidaInterp.Terminada)?.presentacion ?: return alTerminar(ErrorNumerico.ParametroInvalido("función", "no hay ningún interpolante calculado"))
        val n = nombre.trim()
        viewModelScope.launch {
            val spline = p.funcionSpline
            when {
                spline != null -> alTerminar(sesion.guardarComoVariable(n, spline))
                p.expresion != null -> {
                    if (!Regex("[A-Za-z_][A-Za-z0-9_]*").matches(n)) alTerminar(ErrorNumerico.ExpresionInvalida(0, "«$n» no es un nombre válido"))
                    else alTerminar(sesion.definir("$n(x) = ${p.expresion}"))
                }
                else -> alTerminar(ErrorNumerico.ParametroInvalido("función", p.motivoSinExpresion ?: "no se puede guardar"))
            }
        }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entradaCalculo = _estado.value.entrada
        val (plan, fallo) = InterpreteInterp.planear(entradaCalculo, sesion.interprete.contexto, sesion.interprete::valorDe)
        if (plan == null) {
            val f = checkNotNull(fallo)
            _estado.update { it.copy(salida = SalidaInterp.ErrorEntrada(f.campo, f.motivo), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaInterp.Nada, enCurso = true) }
        val presentacion = AtomicReference<PresentacionInterp?>(null)
        val flujo = ejecutor.lanzar(
            Trabajo<ConSalidas> { ctx ->
                val r = plan.ejecutar(ctx)
                if (r is Resultado.Exito) presentacion.set(plan.presentar(r.valor, ctx))
                r
            },
            sesion.limites, largo = false,
        )
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update {
                it.copy(salida = SalidaInterp.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, presentacion.get().takeIf { fin.resultado is Resultado.Exito }, entrada = entradaCalculo), enCurso = false)
            }
        }
    }
}
