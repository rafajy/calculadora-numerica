package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.AnalisisSensibilidad
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Sensibilidad
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.ode.FuncionEvento
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.reactions.EnsayoEstocastico
import es.rafael.calcnumerica.core.reactions.Estocastico
import es.rafael.calcnumerica.core.reactions.ModeloReacciones
import es.rafael.calcnumerica.core.reactions.Reacciones
import es.rafael.calcnumerica.core.reactions.RedReacciones
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToLong

/** Los modelos predefinidos con sus compartimentos y sus parámetros (sin μ, que se añade con los nacimientos y muertes). */
enum class ModeloEpidemia(val compartimentos: List<String>, val parametros: List<String>) {
    SIR(listOf("S", "I", "R"), listOf("beta", "gamma")),
    SIS(listOf("S", "I"), listOf("beta", "gamma")),
    SIRS(listOf("S", "I", "R"), listOf("beta", "gamma", "omega")),
    SEIR(listOf("S", "E", "I", "R"), listOf("beta", "gamma", "sigma")),
    SIRD(listOf("S", "I", "R", "D"), listOf("beta", "gamma", "alfa")),
}

/** Una intervención: β se multiplica por [factor] para [desde] ≤ t < [hasta]. */
data class Intervencion(val desde: Double, val hasta: Double, val factor: Double)

/** Lo que mide un barrido. */
enum class MedidaEpidemia { PICO, T_PICO, TAMANO_FINAL }

/**
 * Un problema: el [modelo] predefinido (o null con [reaccionesPropias] escritas por el usuario), con nacimientos y muertes μ si [vital], los
 * [parametros], la población [n], las cantidades [iniciales] en el orden de los compartimentos y las [intervenciones].
 */
data class ProblemaEpidemia(
    val modelo: ModeloEpidemia?,
    val vital: Boolean,
    val parametros: Map<String, Double>,
    val n: Double,
    val iniciales: DoubleArray,
    val intervenciones: List<Intervencion>,
    val reaccionesPropias: String? = null,
)

/** El pico de I: instante, valor y estado completo. */
class PicoEpidemia internal constructor(val t: Double, val valor: Double, val estado: DoubleArray)

/**
 * La simulación determinista: la [solucion], los [compartimentos], [r0] (null en un modelo escrito), Rₜ = R₀·factor(t)·S/N ([rt]), la
 * [incidencia] βfSI/N (nuevas infecciones por unidad de tiempo), el [pico] de I, el [tamanoFinal] (N − S)/N al final, el de Kermack–McKendrick
 * ([tamanoFinalTeorico], si el modelo es cerrado y sin intervenciones), las cantidades [conservadas] y las [ecuaciones] legibles.
 */
class SimulacionEpidemia internal constructor(
    val compartimentos: List<String>,
    val solucion: SolucionEdo,
    val r0: Double?,
    val rt: DoubleArray?,
    val incidencia: DoubleArray,
    val pico: PicoEpidemia?,
    val tamanoFinal: Double,
    val tamanoFinalTeorico: Double?,
    val conservadas: List<IntArray>,
    val ecuaciones: List<String>,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("compartimentos (t, ${compartimentos.joinToString(", ")})", solucion.tabla()))
        add(Salida("estado final", Valor.Vector(solucion.final())))
        pico?.let { add(Salida("pico (t, I)", Valor.Vector(doubleArrayOf(it.t, it.valor)))) }
        add(Salida("tamaño final (fracción)", Valor.Escalar(tamanoFinal)))
        r0?.let { add(Salida("R₀", Valor.Escalar(it))) }
        if (incidencia.isNotEmpty()) add(Salida("incidencia (t, nuevas infecciones)", Valor.Tabla(listOf("t", "incidencia"), solucion.t.indices.map { doubleArrayOf(solucion.t[it], incidencia[it]) })))
    }
}

/**
 * La versión estocástica: el [ensayo] (media, bandas y trayectorias), la fracción de realizaciones [fraccionExtinguida] con I = 0 al final y, en
 * los modelos cerrados que agotan susceptibles (SIR, SEIR, SIRD), la [fraccionSinBrote] (menos del 10 % del tamaño final determinista) y el
 * [tamanoFinalMedioBrotes] de las demás.
 */
class EpidemiaEstocastica internal constructor(
    val ensayo: EnsayoEstocastico,
    val fraccionExtinguida: Double,
    val fraccionSinBrote: Double,
    val tamanoFinalMedioBrotes: Double,
    val conBrotes: Boolean,
) : ConSalidas {
    override fun salidas(): List<Salida> = ensayo.salidas() + Salida("fracción extinguida al final", Valor.Escalar(fraccionExtinguida))
}

/**
 * **Modelos epidemiológicos de compartimentos** (fase 24F) sobre el motor de reacciones de la 24D: SIR (Kermack y McKendrick, 1927), SIS, SIRS,
 * SEIR y SIRD, con nacimientos y muertes μ opcionales, intervenciones que multiplican β en intervalos de tiempo, o un modelo escrito como
 * reacciones. RK45 (rtol 1e-10); el pico por eventos dI/dt = 0; R₀ por la matriz de la siguiente generación en los modelos predefinidos
 * (Diekmann, Heesterbeek y Metz, 1990; van den Driessche y Watmough, 2002); el tamaño final por s∞ = s₀·exp(−R₀(1 − s∞ − r₀)). Opción
 * estocástica con Gillespie o tau-leaping. **Modelo didáctico: no es una herramienta clínica ni de predicción.**
 */
object Epidemias {
    const val MAX_N_ESTOCASTICO = 10_000_000.0
    const val PUNTOS = 1001
    private const val AVISO = "Modelo didáctico con hipótesis simplificadas (población homogénea y bien mezclada, parámetros constantes): no es una herramienta clínica ni de predicción."

    private fun lit(v: Double) = FormulaLegible.literal(v)

    /** El factor de β en el tiempo como expresión del lenguaje (intervalos ordenados, sin solaparse). */
    private fun factorTexto(iv: List<Intervencion>): String {
        if (iv.isEmpty()) return "1"
        var expr = "1"
        // de atrás adelante: antes de cada intervalo vale 1, dentro su factor y después lo que digan los siguientes
        for (i in iv.sortedBy { it.desde }.reversed()) expr = "if(t < ${lit(i.desde)}, 1, if(t < ${lit(i.hasta)}, ${lit(i.factor)}, $expr))"
        return expr
    }

    /** El factor de β en [t]. */
    fun factor(iv: List<Intervencion>, t: Double): Double = iv.firstOrNull { t >= it.desde && t < it.hasta }?.factor ?: 1.0

    /** Las reacciones de un modelo predefinido. */
    fun reacciones(m: ModeloEpidemia, vital: Boolean, iv: List<Intervencion>): String {
        val f = factorTexto(iv)
        val beta = if (f == "1") "beta" else "beta*$f"
        val lineas = ArrayList<String>()
        lineas += if (m == ModeloEpidemia.SEIR) "S + I -> E + I : $beta*S*I/N" else "S + I -> 2 I : $beta*S*I/N"
        when (m) {
            ModeloEpidemia.SIR -> lineas += "I -> R : gamma*I"
            ModeloEpidemia.SIS -> lineas += "I -> S : gamma*I"
            ModeloEpidemia.SIRS -> { lineas += "I -> R : gamma*I"; lineas += "R -> S : omega*R" }
            ModeloEpidemia.SEIR -> { lineas += "E -> I : sigma*E"; lineas += "I -> R : gamma*I" }
            ModeloEpidemia.SIRD -> { lineas += "I -> R : gamma*I"; lineas += "I -> D : alfa*I" }
        }
        if (vital) {
            lineas += "-> S : mu*N"
            for (c in m.compartimentos) if (c != "D") lineas += "$c -> : mu*$c"
        }
        return lineas.joinToString("\n")
    }

    /** R₀ de un modelo predefinido (siguiente generación); null en uno escrito. */
    fun r0(p: ProblemaEpidemia): Double? {
        val m = p.modelo ?: return null
        val q = p.parametros
        val mu = if (p.vital) q.getValue("mu") else 0.0
        val b = q.getValue("beta")
        val g = q.getValue("gamma")
        return when (m) {
            ModeloEpidemia.SIR, ModeloEpidemia.SIS, ModeloEpidemia.SIRS -> b / (g + mu)
            ModeloEpidemia.SEIR -> { val s = q.getValue("sigma"); b * s / ((s + mu) * (g + mu)) }
            ModeloEpidemia.SIRD -> b / (g + q.getValue("alfa") + mu)
        }
    }

    private class Preparado(val red: RedReacciones, val modelo: ModeloReacciones, val infectado: Int, val susceptible: Int?)

    private fun validar(p: ProblemaEpidemia, t1: Double): ErrorNumerico? {
        if (!(p.n > 0 && p.n.isFinite())) return ErrorNumerico.ParametroInvalido("N", "la población debe ser positiva")
        if (!(t1 > 0 && t1.isFinite())) return ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo")
        val m = p.modelo
        if (m != null) {
            val necesarios = m.parametros + (if (p.vital) listOf("mu") else emptyList())
            for (n in necesarios) {
                val v = p.parametros[n] ?: return ErrorNumerico.ParametroInvalido(n, "falta su valor (${necesarios.joinToString(", ")})")
                if (!(v >= 0 && v.isFinite())) return ErrorNumerico.ParametroInvalido(n, "debe ser ≥ 0")
            }
            if (!(p.parametros.getValue("gamma") + (if (p.vital) p.parametros.getValue("mu") else 0.0) > 0)) return ErrorNumerico.ParametroInvalido("gamma", "debe ser positiva")
            if (p.iniciales.size != m.compartimentos.size) return ErrorNumerico.ParametroInvalido("cantidades iniciales", "hacen falta ${m.compartimentos.size} (${m.compartimentos.joinToString(", ")}) y hay ${p.iniciales.size}")
            if (abs(p.iniciales.sum() - p.n) > 1e-9 * p.n) return ErrorNumerico.ParametroInvalido("cantidades iniciales", "deben sumar N = ${FormulaLegible.corto(p.n)} (suman ${FormulaLegible.corto(p.iniciales.sum())})")
        }
        if (p.iniciales.any { !(it >= 0 && it.isFinite()) }) return ErrorNumerico.ParametroInvalido("cantidades iniciales", "deben ser ≥ 0")
        val ord = p.intervenciones.sortedBy { it.desde }
        for ((k, i) in ord.withIndex()) {
            if (!(i.desde < i.hasta)) return ErrorNumerico.ParametroInvalido("intervención", "el inicio (${i.desde}) debe ser anterior al final (${i.hasta})")
            if (!(i.factor >= 0 && i.factor.isFinite())) return ErrorNumerico.ParametroInvalido("intervención", "el factor de β debe ser ≥ 0")
            if (k > 0 && i.desde < ord[k - 1].hasta) return ErrorNumerico.ParametroInvalido("intervención", "los intervalos no pueden solaparse")
        }
        return null
    }

    private fun preparar(p: ProblemaEpidemia, contexto: Contexto): Pair<Preparado?, ErrorNumerico?> {
        val texto = p.modelo?.let { reacciones(it, p.vital, p.intervenciones) } ?: p.reaccionesPropias
            ?: return null to ErrorNumerico.ParametroInvalido("modelo", "elija un modelo o escriba sus reacciones")
        val red = when (val r = Reacciones.leer(texto)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return null to r.error
        }
        if (p.iniciales.size != red.especies.size) return null to ErrorNumerico.ParametroInvalido("cantidades iniciales", "hacen falta ${red.especies.size} (${red.especies.joinToString(", ")}) y hay ${p.iniciales.size}")
        val params = if (p.modelo != null) p.parametros + ("N" to p.n) else p.parametros
        val modelo = when (val c = Reacciones.compilar(red, params, contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> return null to c.error
        }
        val i = red.especies.indexOf("I").takeIf { it >= 0 } ?: red.especies.size.coerceAtMost(2) - 1
        return Preparado(red, modelo, i, red.especies.indexOf("S").takeIf { it >= 0 }) to null
    }

    fun simular(p: ProblemaEpidemia, t1: Double, contexto: Contexto, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionEpidemia> {
        validar(p, t1)?.let { return Resultado.fallo(it) }
        val (pr, err) = preparar(p, contexto)
        if (pr == null) return Resultado.fallo(err!!)
        val s = pr.modelo.sistema
        val ns = s.dimension
        val dy = DoubleArray(ns)
        val ii = pr.infectado
        val evento = FuncionEvento { t, y -> s.campo.evaluar(t, y, dy); dy[ii] }
        val sol = when (val r = Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, t1, p.iniciales, OpcionesEdo(rtol = 1e-10, puntosSalida = PUNTOS, comprobar = false, evento = evento), ctx)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return Resultado.fallo(r.error)
        }
        // el pico: el mayor de los máximos interiores de I
        var pico: PicoEpidemia? = null
        val f = DoubleArray(ns)
        val g = DoubleArray(ns)
        for (e in sol.eventos) {
            val y = e.y
            s.campo.evaluar(e.t, y, f)
            val normaF = f.maxOf { abs(it) }.let { if (it > 0) it else 1.0 }
            val h = 1e-6 * max(y.maxOf { abs(it) }, 1e-300) / normaF
            s.campo.evaluar(e.t, DoubleArray(ns) { y[it] + h * f[it] }, g)
            val mas = g[ii]
            s.campo.evaluar(e.t, DoubleArray(ns) { y[it] - h * f[it] }, g)
            if ((mas - g[ii]) / (2 * h) < 0 && (pico == null || y[ii] > pico.valor)) pico = PicoEpidemia(e.t, y[ii], y.copyOf())
        }
        val r0 = r0(p)
        val ys = sol.y
        val ts = sol.t
        val si = pr.susceptible
        val rt = if (r0 != null && si != null) DoubleArray(ts.size) { r0 * factor(p.intervenciones, ts[it]) * ys[it][si] / p.n } else null
        val incidencia = if (p.modelo != null && si != null) {
            val b = p.parametros.getValue("beta")
            val iIdx = pr.red.especies.indexOf("I")
            DoubleArray(ts.size) { b * factor(p.intervenciones, ts[it]) * ys[it][si] * ys[it][iIdx] / p.n }
        } else DoubleArray(0)
        val total = p.iniciales.sum()
        val tamano = if (si != null && total > 0) (total - sol.final()[si]) / total else 0.0
        // Kermack–McKendrick: modelos cerrados que agotan susceptibles, sin intervenciones
        val teorico = if (r0 != null && !p.vital && p.intervenciones.isEmpty() && p.modelo in setOf(ModeloEpidemia.SIR, ModeloEpidemia.SEIR, ModeloEpidemia.SIRD)) {
            val s0 = p.iniciales[0] / p.n
            val retirados = (pr.red.especies.indices.filter { pr.red.especies[it] == "R" || pr.red.especies[it] == "D" }.sumOf { p.iniciales[it] }) / p.n
            var a = 0.0
            var b = s0
            repeat(200) { val mm = 0.5 * (a + b); if (mm - s0 * exp(-r0 * (1 - mm - retirados)) > 0) b = mm else a = mm }
            1 - 0.5 * (a + b) // la fracción que no es susceptible al final, como el tamaño simulado
        } else null
        val conservadas = Reacciones.conservadas(pr.red)
        val avisos = arrayListOf(Aviso(CodigoAviso.GENERAL, AVISO))
        if (pico == null) avisos.add(Aviso(CodigoAviso.GENERAL, "I no tiene un máximo interior en [0, $t1]: decrece desde el principio o sigue creciendo al final."))
        var discrepancia = 0.0
        val cerrado = !p.vital && conservadas.any { c -> c.all { it == 1 } }
        if (cerrado) for (y in ys) discrepancia = max(discrepancia, abs(y.sum() - total) / max(total, 1e-300))
        teorico?.let { discrepancia = max(discrepancia, abs(it - tamano)) }
        return Resultado.exito(
            SimulacionEpidemia(pr.red.especies, sol, r0, rt, incidencia, pico, tamano, teorico, conservadas, Reacciones.ecuaciones(pr.red)),
            CriterioParada.ToleranciaRelativa(1e-10), MetodoId.BIO_EPIDEMIA, avisos = avisos,
            comprobacion = if (cerrado || teorico != null) Comprobacion("población total constante" + if (teorico != null) " y tamaño final de Kermack–McKendrick" else "", discrepancia < 1e-6, discrepancia) else null,
        )
    }

    /** La versión estocástica con [realizaciones] (Gillespie o tau-leaping); N y las cantidades iniciales deben ser enteros. */
    fun estocastico(p: ProblemaEpidemia, t1: Double, realizaciones: Int, semilla: Long, tauLeaping: Boolean, ctx: Contexto, calc: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EpidemiaEstocastica> {
        validar(p, t1)?.let { return Resultado.fallo(it) }
        if (p.n != Math.rint(p.n) || p.n > MAX_N_ESTOCASTICO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("N", "en la versión estocástica debe ser un número entero de individuos (hasta 10⁷)"))
        if (p.iniciales.any { it != Math.rint(it) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("cantidades iniciales", "en la versión estocástica deben ser números enteros de individuos"))
        val (pr, err) = preparar(p, ctx)
        if (pr == null) return Resultado.fallo(err!!)
        val x0 = LongArray(p.iniciales.size) { p.iniciales[it].roundToLong() }
        val r = if (tauLeaping) Estocastico.tauLeaping(pr.modelo, x0, t1, realizaciones, semilla, 201, calc) else Estocastico.gillespie(pr.modelo, x0, t1, realizaciones, semilla, 201, calc)
        val e = when (r) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return Resultado.fallo(r.error)
        }
        val ii = pr.infectado
        val extinguida = e.finales.count { it[ii] == 0.0 }.toDouble() / e.finales.size
        val conBrotes = !p.vital && p.modelo in setOf(ModeloEpidemia.SIR, ModeloEpidemia.SEIR, ModeloEpidemia.SIRD) && p.intervenciones.isEmpty() && pr.susceptible != null
        var sinBrote = 0.0
        var tamanoBrotes = 0.0
        if (conBrotes) {
            val det = when (val d = simular(p, t1, ctx, calc)) {
                is Resultado.Exito -> d.valor.tamanoFinal
                is Resultado.Fallo -> return Resultado.fallo(d.error)
            }
            val umbral = 0.1 * max(det, 0.01) * p.n
            val si = pr.susceptible
            val nuevos = e.finales.map { p.iniciales[si] - it[si] }
            sinBrote = nuevos.count { it < umbral }.toDouble() / nuevos.size
            val grandes = nuevos.filter { it >= umbral }
            tamanoBrotes = if (grandes.isEmpty()) 0.0 else grandes.average() / p.n
        }
        val avisos = ArrayList(r.avisos)
        avisos.add(0, Aviso(CodigoAviso.GENERAL, AVISO))
        return Resultado.exito(EpidemiaEstocastica(e, extinguida, sinBrote, tamanoBrotes, conBrotes), r.criterioParada, r.metodo, iteraciones = r.iteraciones, avisos = avisos)
    }

    /** Barre el parámetro [nombre] y mide el pico, su instante o el tamaño final (sensibilidad de la 13B). */
    fun barrer(p: ProblemaEpidemia, nombre: String, desde: Double, hasta: Double, puntos: Int, medida: MedidaEpidemia, t1: Double, contexto: Contexto, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<Sensibilidad> {
        if (nombre !in p.parametros) return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetro", "«$nombre» no es un parámetro del modelo (${p.parametros.keys.joinToString(", ")})"))
        val r = AnalisisSensibilidad.barrer(nombre, desde, hasta, puntos, MetodoId.BIO_EPIDEMIA_BARRIDO, { v ->
            Trabajo<ConSalidas> { c -> simular(p.copy(parametros = p.parametros + (nombre to v)), t1, contexto, c) }
        }, { v ->
            val s = v as SimulacionEpidemia
            when (medida) {
                MedidaEpidemia.PICO -> s.pico?.valor
                MedidaEpidemia.T_PICO -> s.pico?.t
                MedidaEpidemia.TAMANO_FINAL -> s.tamanoFinal
            }
        }, ctx)
        return if (r is Resultado.Exito) Resultado.exito(r.valor, r.criterioParada, MetodoId.BIO_EPIDEMIA_BARRIDO, avisos = r.avisos + Aviso(CodigoAviso.GENERAL, AVISO), evaluaciones = r.evaluaciones) else r
    }
}
