package es.rafael.calcnumerica.core.bio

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
import es.rafael.calcnumerica.core.ode.CampoDirecciones
import es.rafael.calcnumerica.core.ode.FuncionEvento
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.ode.PlanoFases
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.ode.VentanaPlano
import es.rafael.calcnumerica.core.reactions.Reacciones
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

/**
 * Los modelos ecológicos de dos especies (x presa o especie 1, y depredador o especie 2), escritos como reacciones del motor de la 24D, con sus
 * [parametros] en orden.
 */
enum class ModeloEcologico(val reacciones: String, val parametros: List<String>) {
    /** x′ = αx − βxy, y′ = δxy − γy. */
    LOTKA_VOLTERRA("x -> 2 x : alfa*x\nx + y -> y : beta*x*y\ny -> 2 y : delta*x*y\ny -> : gamma*y", listOf("alfa", "beta", "gamma", "delta")),

    /** La presa crece logísticamente: x′ = αx(1 − x/K) − βxy. */
    PRESA_LOGISTICA("x -> 2 x : alfa*x\nx -> : alfa*x^2/K\nx + y -> y : beta*x*y\ny -> 2 y : delta*x*y\ny -> : gamma*y", listOf("alfa", "beta", "gamma", "delta", "K")),

    /** Rosenzweig–MacArthur: presa logística y respuesta funcional de Holling II, ax/(1 + ahx). */
    HOLLING("x -> 2 x : r*x\nx -> : r*x^2/K\nx + y -> y : a*x*y/(1 + a*h*x)\ny -> 2 y : e*a*x*y/(1 + a*h*x)\ny -> : m*y", listOf("r", "K", "a", "h", "e", "m")),

    /** Competencia de Lotka–Volterra: x′ = r₁x(1 − (x + a₁₂y)/K₁), y′ = r₂y(1 − (y + a₂₁x)/K₂). */
    COMPETENCIA("x -> 2 x : r1*x\nx -> : r1*x*(x + a12*y)/K1\ny -> 2 y : r2*y\ny -> : r2*y*(y + a21*x)/K2", listOf("r1", "r2", "K1", "K2", "a12", "a21")),

    /** Mutualismo: x′ = r₁x(1 − x/K₁ + b₁₂y/K₁), y′ = r₂y(1 − y/K₂ + b₂₁x/K₂). */
    MUTUALISMO("x -> 2 x : r1*x*(1 + b12*y/K1)\nx -> : r1*x^2/K1\ny -> 2 y : r2*y*(1 + b21*x/K2)\ny -> : r2*y^2/K2", listOf("r1", "r2", "K1", "K2", "b12", "b21")),
}

/** Lo que mide un barrido de parámetro. */
enum class MedidaEcologica { FINAL_PRIMERA, FINAL_SEGUNDA, MAXIMO_PRIMERA, PERIODO }

/** Un problema listo para simular: el sistema, sus ecuaciones legibles y (solo Lotka–Volterra) el invariante. */
class ProblemaEcologico internal constructor(val sistema: SistemaEdo, val ecuaciones: List<String>, val invariante: ((DoubleArray) -> Double)?)

/**
 * La simulación: la [solucion] (t, estados), los [maximos] (t, x) de la primera especie, el [periodo] medio entre máximos, si es [periodica]
 * (la amplitud no decae ni crece entre los dos últimos ciclos), la [derivaInvariante] relativa (Lotka–Volterra), el plano de fases con equilibrios
 * y nulclinas (dos especies) y el estado [final].
 */
class SimulacionEcologica internal constructor(
    val nombres: List<String>,
    val solucion: SolucionEdo,
    val ecuaciones: List<String>,
    val plano: PlanoFases?,
    val maximos: List<Pair<Double, Double>>,
    val periodo: Double?,
    val periodica: Boolean,
    val derivaInvariante: Double?,
    val invariante: DoubleArray?,
) : ConSalidas {
    val final: DoubleArray get() = solucion.final()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("poblaciones (t, ${nombres.joinToString(", ")})", solucion.tabla()))
        add(Salida("estado final", Valor.Vector(final)))
        plano?.salidas()?.firstOrNull()?.let { add(it) }
        if (maximos.isNotEmpty()) add(Salida("máximos de ${nombres[0]} (t, ${nombres[0]})", Valor.Tabla(listOf("t", nombres[0]), maximos.map { doubleArrayOf(it.first, it.second) })))
    }
}

/**
 * **Ecología de dos especies** (fase 24E): Lotka–Volterra, presa logística, Rosenzweig–MacArthur (Holling II), competencia y mutualismo, escritos
 * como reacciones del motor de la 24D (EDO legibles y jacobiano analítico), o ecuaciones escritas a mano. Series con RK45 (rtol 1e-10), máximos de
 * la primera especie por eventos x′ = 0 (salida densa + TOMS 748), su periodo, el invariante de Lotka–Volterra V = δx − γ·ln x + βy − α·ln y, y el
 * plano de fases con equilibrios, nulclinas y su clasificación de la 19I. Murray, *Mathematical Biology I* (2002), cap. 3; Strogatz (2015), §6.4–6.5;
 * Rosenzweig, Science 171 (1971).
 */
object Ecologia {
    const val PUNTOS = 2001

    /** Prepara un modelo predefinido con los valores de sus parámetros (los que falten se buscan en el contexto de la sesión). */
    fun preparar(m: ModeloEcologico, parametros: Map<String, Double>, contexto: Contexto): Analizado<ProblemaEcologico> {
        val red = (Reacciones.leer(m.reacciones) as Resultado.Exito).valor
        val modelo = when (val c = Reacciones.compilar(red, parametros.filterKeys { it in m.parametros }, contexto)) {
            is Analizado.Ok -> c.valor
            is Analizado.Error -> return c
        }
        val inv: ((DoubleArray) -> Double)? = if (m == ModeloEcologico.LOTKA_VOLTERRA) {
            val a = parametros.getValue("alfa")
            val b = parametros.getValue("beta")
            val g = parametros.getValue("gamma")
            val d = parametros.getValue("delta")
            ({ y: DoubleArray -> d * y[0] - g * ln(y[0]) + b * y[1] - a * ln(y[1]) })
        } else null
        return Analizado.Ok(ProblemaEcologico(modelo.sistema, Reacciones.ecuaciones(red), inv))
    }

    /** Un sistema escrito a mano, una ecuación por especie («x' = x - 0.5*x*y»). */
    fun escrito(texto: String, contexto: Contexto): Analizado<ProblemaEcologico> {
        val s = when (val r = ParserSistema.analizar(texto, contexto)) {
            is Analizado.Ok -> r.valor
            is Analizado.Error -> return r
        }
        val lineas = texto.split('\n', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { l ->
            val i = l.indexOf('=')
            if (i < 0) l else l.substring(0, i).trim().replace("'", "′") + " = " + l.substring(i + 1).trim()
        }
        return Analizado.Ok(ProblemaEcologico(s, lineas, null))
    }

    fun simular(p: ProblemaEcologico, x0: DoubleArray, t1: Double, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionEcologica> {
        val s = p.sistema
        val n = s.dimension
        if (x0.size != n) return Resultado.fallo(ErrorNumerico.ParametroInvalido("poblaciones iniciales", "hacen falta $n (${s.nombres.joinToString(", ")}) y hay ${x0.size}"))
        x0.indexOfFirst { !(it >= 0 && it.isFinite()) }.takeIf { it >= 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("poblaciones iniciales", "la de ${s.nombres[it]} debe ser ≥ 0")) }
        if (!(t1 > 0 && t1.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo"))
        val dy = DoubleArray(n)
        val derivada = FuncionEvento { t, y -> s.campo.evaluar(t, y, dy); dy[0] }
        val sol = when (val r = Integrador.resolver(MetodoId.EDO_RK45, s, 0.0, t1, x0, OpcionesEdo(rtol = 1e-10, puntosSalida = PUNTOS, comprobar = false, evento = derivada), ctx)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return Resultado.fallo(r.error)
        }
        // máximos y mínimos de la primera especie: el signo de d/dt(x′) = ∇f₁·f por diferencias en la dirección del campo
        val maximos = ArrayList<Pair<Double, Double>>()
        val minimos = ArrayList<Pair<Double, Double>>()
        val f = DoubleArray(n)
        val g = DoubleArray(n)
        for (e in sol.eventos) {
            val y = e.y
            s.campo.evaluar(e.t, y, f)
            val escala = y.maxOf { abs(it) }.let { if (it > 0) it else 1.0 }
            val normaF = f.maxOf { abs(it) }.let { if (it > 0) it else 1.0 }
            val h = 1e-6 * escala / normaF
            s.campo.evaluar(e.t, DoubleArray(n) { y[it] + h * f[it] }, g)
            val mas = g[0]
            s.campo.evaluar(e.t, DoubleArray(n) { y[it] - h * f[it] }, g)
            val segunda = (mas - g[0]) / (2 * h)
            if (segunda < 0) maximos.add(e.t to y[0]) else if (segunda > 0) minimos.add(e.t to y[0])
        }
        val periodo = if (maximos.size >= 2) (maximos.last().first - maximos.first().first) / (maximos.size - 1) else null
        // amplitudes de los dos últimos ciclos (máximo menos el mínimo que le sigue)
        val amplitudes = maximos.mapNotNull { (tm, xm) -> minimos.firstOrNull { it.first > tm }?.let { xm - it.second } }
        val periodica = amplitudes.size >= 2 && run {
            val a1 = amplitudes[amplitudes.size - 2]
            val a2 = amplitudes.last()
            a1 > 1e-9 * abs(maximos.last().second) && abs(a2 / a1 - 1) < 1e-2
        }
        var deriva: Double? = null
        var valoresInv: DoubleArray? = null
        p.invariante?.let { inv ->
            val ys = sol.y
            val v = DoubleArray(ys.size) { inv(ys[it]) }
            val escala = max(abs(v[0]), 1.0)
            deriva = v.maxOf { abs(it - v[0]) } / escala
            valoresInv = v
        }
        var plano: PlanoFases? = null
        val avisos = ArrayList<Aviso>()
        if (n == 2 && s.autonomo) {
            val ys = sol.y
            var mx = 0.0
            var my = 0.0
            for (y in ys) { mx = max(mx, y[0]); my = max(my, y[1]) }
            if (mx <= 0) mx = 1.0
            if (my <= 0) my = 1.0
            val w = VentanaPlano(-0.05 * mx, 1.15 * mx, -0.05 * my, 1.15 * my)
            when (val r = CampoDirecciones.fases(s, w, 20, ctx)) {
                is Resultado.Exito -> { plano = r.valor; avisos.addAll(r.avisos) }
                is Resultado.Fallo -> avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo dibujar el plano de fases: ${r.error.mensaje}"))
            }
        }
        if (maximos.size < 2) avisos.add(Aviso(CodigoAviso.GENERAL, "Menos de dos máximos de ${s.nombres[0]} en [0, $t1]: no hay periodo (alargue el tiempo si oscila)."))
        val rel = deriva
        return Resultado.exito(
            SimulacionEcologica(s.nombres, sol, p.ecuaciones, plano, maximos, periodo, periodica, deriva, valoresInv),
            CriterioParada.ToleranciaRelativa(1e-10), MetodoId.BIO_ECOLOGIA, avisos = avisos,
            comprobacion = rel?.let { Comprobacion("invariante de Lotka–Volterra V = δx − γ·ln x + βy − α·ln y constante", it < 1e-6, it) },
        )
    }

    /**
     * Barre el parámetro [nombre] del modelo [m] de [desde] a [hasta] y mide [medida] (con la sensibilidad de la 13B). [x0] null: solo en
     * Lotka–Volterra, el equilibrio (γ/δ, α/β) con la presa desplazada un 0,1 % (órbitas pequeñas).
     */
    fun barrer(
        m: ModeloEcologico, parametros: Map<String, Double>, nombre: String, desde: Double, hasta: Double, puntos: Int, medida: MedidaEcologica,
        x0: DoubleArray?, t1: Double, contexto: Contexto, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<Sensibilidad> {
        if (nombre !in m.parametros) return Resultado.fallo(ErrorNumerico.ParametroInvalido("parámetro", "«$nombre» no es un parámetro del modelo (${m.parametros.joinToString(", ")})"))
        if (x0 == null && m != ModeloEcologico.LOTKA_VOLTERRA) return Resultado.fallo(ErrorNumerico.ParametroInvalido("poblaciones iniciales", "hacen falta en este modelo"))
        return AnalisisSensibilidad.barrer(nombre, desde, hasta, puntos, MetodoId.BIO_ECOLOGIA_BARRIDO, { valor ->
            Trabajo<ConSalidas> { c ->
                val q = parametros + (nombre to valor)
                val y0 = x0 ?: doubleArrayOf(q.getValue("gamma") / q.getValue("delta") * 1.001, q.getValue("alfa") / q.getValue("beta"))
                when (val pr = preparar(m, q, contexto)) {
                    is Analizado.Ok -> simular(pr.valor, y0, t1, c)
                    is Analizado.Error -> Resultado.fallo(pr.error)
                }
            }
        }, { v ->
            val s = v as SimulacionEcologica
            when (medida) {
                MedidaEcologica.FINAL_PRIMERA -> s.final[0]
                MedidaEcologica.FINAL_SEGUNDA -> s.final.getOrNull(1)
                MedidaEcologica.MAXIMO_PRIMERA -> s.solucion.y.maxOf { it[0] }
                MedidaEcologica.PERIODO -> s.periodo
            }
        }, ctx).let { r -> if (r is Resultado.Exito) Resultado.exito(r.valor, r.criterioParada, MetodoId.BIO_ECOLOGIA_BARRIDO, avisos = r.avisos, evaluaciones = r.evaluaciones) else r }
    }
}
