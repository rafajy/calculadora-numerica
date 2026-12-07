package es.rafael.calcnumerica.core.reactions

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.interp.AjusteNoLineal
import es.rafael.calcnumerica.core.interp.DistribucionT
import es.rafael.calcnumerica.core.interp.ModeloParametrico
import es.rafael.calcnumerica.core.interp.OpcionesAjuste
import es.rafael.calcnumerica.core.ode.CampoEdo
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.ode.SolucionEdo
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** La aproximación de estado estacionario: las [intermedias], la trayectoria con ellas dadas por el álgebra y la [diferencia] con la completa. */
class AproximacionQSS internal constructor(val intermedias: List<String>, val t: DoubleArray, val y: List<DoubleArray>, val diferencia: Double)

/**
 * La simulación de un mecanismo: las concentraciones [y] de las [especies] en cada instante de [t], la mayor deriva relativa de las cantidades
 * conservadas, los pasos y, si se pidió, la aproximación de estado estacionario.
 */
class SimulacionCinetica internal constructor(
    val especies: List<String>,
    val t: DoubleArray,
    val y: List<DoubleArray>,
    val conservadas: List<IntArray>,
    val derivaConservadas: Double,
    val pasos: Long,
    val rechazados: Long,
    val aproximacion: AproximacionQSS?,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("estado final", Valor.Vector(y.last())))
        add(Salida("concentraciones", Valor.Tabla(listOf("t") + especies, t.indices.map { doubleArrayOf(t[it]) + y[it] })))
        aproximacion?.let { a -> add(Salida("estado estacionario", Valor.Tabla(listOf("t") + especies, a.t.indices.map { doubleArrayOf(a.t[it]) + a.y[it] }))) }
    }
}

/** El ajuste de constantes: los [nombres] ajustados con sus [parametros] e IC, y las curvas de las especies [observadas] en los tiempos [t]. */
class AjusteCinetica internal constructor(
    val nombres: List<String>,
    parametros: DoubleArray,
    val intervalos: List<Pair<Double, Double>>?,
    val nivel: Double,
    val sumaCuadrados: Double,
    val r2: Double?,
    val observadas: List<String>,
    t: DoubleArray,
    val datos: Array<DoubleArray>,
    val ajustados: Array<DoubleArray>,
    /** Todos los parámetros (los fijos y los ajustados) para volver a simular. */
    val todos: Map<String, Double>,
) : ConSalidas {
    private val p = parametros.copyOf()
    private val ts = t.copyOf()
    val parametros: DoubleArray get() = p.copyOf()
    val t: DoubleArray get() = ts.copyOf()

    override fun salidas(): List<Salida> = buildList {
        add(Salida("constantes (${nombres.joinToString(", ")})", Valor.Vector(p)))
        if (intervalos != null) add(Salida("IC ${(nivel * 100).toInt()} %", Valor.Tabla(listOf("parámetro", "valor", "inf", "sup"), p.indices.map { k -> doubleArrayOf(k + 1.0, p[k], intervalos[k].first, intervalos[k].second) })))
    }
}

/** La simulación estocástica (de la 24D) y la determinista en la misma rejilla ([determinista][k][especie], en moléculas). */
class ComparacionEstocastica internal constructor(val ensayo: EnsayoEstocastico, val determinista: Array<DoubleArray>) : ConSalidas {
    override fun salidas(): List<Salida> = ensayo.salidas() + Salida("determinista", Valor.Tabla(listOf("t") + ensayo.especies, ensayo.t.indices.map { doubleArrayOf(ensayo.t[it]) + determinista[it] }))
}

/**
 * **Cinética química** sobre el motor de reacciones de la 24D (fase 26O, PQ03; Atkins y de Paula, *Physical Chemistry*, 11.ª ed., 2018, cap.
 * 17–18; Hairer y Wanner, *Solving Ordinary Differential Equations II*, 2.ª ed., 1996, §IV.1 y IV.10):
 * - El mecanismo, con la sintaxis de la 24D (acción de masas o velocidad escrita), se integra con los implícitos adaptativos de la 10B (BDF2
 *   o trapecio) y el **jacobiano analítico** del motor: con él, Newton converge del todo y las cantidades conservadas (el núcleo izquierdo de la
 *   matriz estequiométrica) se mantienen a la precisión de la máquina (Robertson, de 0 a 1e11).
 * - **Estado estacionario** de las especies intermedias marcadas: en cada instante se resuelven por Newton sus ecuaciones dxᵢ/dt = 0 (con las
 *   cantidades conservadas que solo las contienen a ellas en lugar de las ecuaciones dependientes, como E + C = E₀ en Michaelis–Menten) y el
 *   resto se integra con Dormand–Prince; se compara con el mecanismo completo.
 * - **Ajuste** de las constantes a concentraciones medidas por Levenberg–Marquardt en escala logarítmica, con IC t de Student.
 * - **Estocástica**: el Gillespie de la 24D, con pocas moléculas, frente a la determinista.
 */
object Cinetica {
    const val MAX_PUNTOS = 2001
    val METODOS: List<MetodoId> = listOf(MetodoId.EDO_BDF2_ADAPTATIVO, MetodoId.EDO_TRAPECIO_ADAPTATIVO, MetodoId.EDO_RK45)

    private fun compilar(red: RedReacciones, parametros: Map<String, Double>, contexto: Contexto): Pair<ModeloReacciones?, ErrorNumerico?> =
        when (val m = Reacciones.compilar(red, parametros, contexto)) {
            is Analizado.Ok -> m.valor to null
            is Analizado.Error -> null to m.error
        }

    /** Integra [sistema] desde [x0] y devuelve el estado en cada instante de [ts] (crecientes, desde 0), con los pasos aceptados y rechazados. */
    private fun integrarEn(metodo: MetodoId, sistema: SistemaEdo, x0: DoubleArray, ts: DoubleArray, rtol: Double, atol: Double, ctx: ContextoCalculo): Triple<List<DoubleArray>?, Long, Long> {
        val salida = ArrayList<DoubleArray>()
        var x = x0.copyOf()
        var t = 0.0
        var pasos = 0L
        var rechazados = 0L
        for (tk in ts) {
            ctx.punto()
            if (tk > t) {
                val r = Integrador.resolver(metodo, sistema, t, tk, x, OpcionesEdo(rtol = rtol, atol = atol, puntosSalida = 2, comprobar = false, maxPasos = 5_000_000L), ctx)
                val s: SolucionEdo = (r as? Resultado.Exito)?.valor ?: return Triple(null, pasos, rechazados)
                x = s.final()
                pasos += s.pasosAceptados
                rechazados += s.pasosRechazados
                t = tk
            }
            salida.add(x.copyOf())
        }
        return Triple(salida, pasos, rechazados)
    }

    /** Un núcleo (base de las filas) de la matriz [a] (filas × columnas) por eliminación de Gauss con pivoteo parcial; devuelve vectores de tamaño filas. */
    private fun nucleoIzquierdo(a: Array<DoubleArray>, filas: Int, columnas: Int): List<DoubleArray> {
        // buscamos λ con λᵀA = 0, es decir Aᵀλ = 0: eliminación sobre Aᵀ (columnas × filas)
        val m = Array(columnas) { j -> DoubleArray(filas) { i -> a[i][j] } }
        val pivotes = ArrayList<Int>()
        var r = 0
        for (c in 0 until filas) {
            if (r >= columnas) break
            val p = (r until columnas).maxByOrNull { abs(m[it][c]) } ?: break
            if (abs(m[p][c]) < 1e-12) continue
            val tmp = m[p]; m[p] = m[r]; m[r] = tmp
            val piv = m[r][c]
            for (k in 0 until filas) m[r][k] /= piv
            for (i in 0 until columnas) if (i != r && m[i][c] != 0.0) { val f = m[i][c]; for (k in 0 until filas) m[i][k] -= f * m[r][k] }
            pivotes.add(c)
            r++
        }
        val libres = (0 until filas).filter { it !in pivotes }
        return libres.map { l ->
            val v = DoubleArray(filas)
            v[l] = 1.0
            for ((fila, c) in pivotes.withIndex()) v[c] = -m[fila][l]
            v
        }
    }

    /** El sistema algebraico del estado estacionario: las ecuaciones que se quedan y las cantidades conservadas que solo tocan intermedias. */
    private class SistemaQSS(val intermedias: IntArray, val lentas: IntArray, val ecuaciones: IntArray, val leyes: List<DoubleArray>, val totales: DoubleArray)

    private fun sistemaQSS(red: RedReacciones, intermedias: IntArray, x0: DoubleArray): SistemaQSS? {
        val ns = red.especies.size
        val lentas = (0 until ns).filter { it !in intermedias }.toIntArray()
        val base = Reacciones.conservadas(red).map { v -> DoubleArray(ns) { v[it].toDouble() } }
        // combinaciones de la base con componentes nulas fuera de las intermedias
        val leyes = if (base.isEmpty()) emptyList() else {
            val a = Array(base.size) { i -> DoubleArray(lentas.size) { base[i][lentas[it]] } }
            val comb = if (lentas.isEmpty()) List(base.size) { k -> DoubleArray(base.size) { if (it == k) 1.0 else 0.0 } } else nucleoIzquierdo(a, base.size, lentas.size)
            comb.map { l -> DoubleArray(ns) { i -> base.indices.sumOf { l[it] * base[it][i] } } }
        }
        // cada ley sustituye la ecuación de una de sus especies
        val quitadas = HashSet<Int>()
        for (ley in leyes) {
            val e = intermedias.firstOrNull { abs(ley[it]) > 1e-12 && it !in quitadas } ?: return null
            quitadas.add(e)
        }
        val ecuaciones = intermedias.filter { it !in quitadas }.toIntArray()
        val totales = DoubleArray(leyes.size) { k -> (0 until ns).sumOf { leyes[k][it] * x0[it] } }
        return SistemaQSS(intermedias, lentas, ecuaciones, leyes, totales)
    }

    /** Resuelve las intermedias de [x] (las lentas fijas) por Newton amortiguado desde su valor actual; false si no converge. */
    private fun resolverQSS(m: ModeloReacciones, q: SistemaQSS, t: Double, x: DoubleArray, escala: Double): Boolean {
        val ns = x.size
        val n = q.intermedias.size
        val f = DoubleArray(ns)
        val jac = Array(ns) { DoubleArray(ns) }
        fun residuo(out: DoubleArray) {
            m.campo(t, x, f)
            var k = 0
            for (i in q.ecuaciones) out[k++] = f[i]
            for ((l, ley) in q.leyes.withIndex()) out[k++] = (0 until ns).sumOf { ley[it] * x[it] } - q.totales[l]
        }
        val g = DoubleArray(n)
        residuo(g)
        for (iter in 0 until 100) {
            val norma = g.maxOf { abs(it) }
            if (!norma.isFinite()) return false
            if (!m.jacobiano(t, x, jac)) return false
            val a = Array(n) { DoubleArray(n) }
            var k = 0
            for (i in q.ecuaciones) { for ((c, j) in q.intermedias.withIndex()) a[k][c] = jac[i][j]; k++ }
            for (ley in q.leyes) { for ((c, j) in q.intermedias.withIndex()) a[k][c] = ley[j]; k++ }
            val d = resolverLineal(a, DoubleArray(n) { -g[it] }) ?: return false
            var paso = 1.0
            val viejo = DoubleArray(n) { x[q.intermedias[it]] }
            var mejor = false
            for (intento in 0 until 30) {
                for ((c, j) in q.intermedias.withIndex()) x[j] = viejo[c] + paso * d[c]
                residuo(g)
                if (g.maxOf { abs(it) } <= (1 - 1e-4 * paso) * norma || norma == 0.0) { mejor = true; break }
                paso /= 2
            }
            if (!mejor) return g.maxOf { abs(it) } <= 1e-13 * escala
            val cambio = (0 until n).maxOf { abs(paso * d[it]) }
            if (cambio <= 1e-15 * escala && g.maxOf { abs(it) } <= 1e-12 * escala) return true
            if (g.maxOf { abs(it) } == 0.0) return true
        }
        return g.maxOf { abs(it) } <= 1e-10 * escala
    }

    private fun resolverLineal(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { a[it].copyOf() }
        val x = b.copyOf()
        for (c in 0 until n) {
            val p = (c until n).maxBy { abs(m[it][c]) }
            if (abs(m[p][c]) < 1e-300) return null
            val t = m[p]; m[p] = m[c]; m[c] = t
            val tb = x[p]; x[p] = x[c]; x[c] = tb
            for (i in c + 1 until n) { val f = m[i][c] / m[c][c]; for (k in c until n) m[i][k] -= f * m[c][k]; x[i] -= f * x[c] }
        }
        for (i in n - 1 downTo 0) { var s = x[i]; for (k in i + 1 until n) s -= m[i][k] * x[k]; x[i] = s / m[i][i] }
        return x.takeIf { v -> v.all { it.isFinite() } }
    }

    /** La rejilla de salida: uniforme, o logarítmica de t₁·1e-9 a t₁ (con el 0 delante). */
    private fun rejilla(t1: Double, puntos: Int, logaritmico: Boolean): DoubleArray =
        if (!logaritmico) DoubleArray(puntos) { t1 * it / (puntos - 1) }
        else DoubleArray(puntos) { if (it == 0) 0.0 else t1 * 10.0.pow(-9.0 * (1 - (it - 1).toDouble() / (puntos - 2))) }

    /**
     * Simula el mecanismo [red] con los [parametros] desde [x0] hasta [t1] por el [metodo] (BDF2 o trapecio adaptativos, o RK45), en [puntos]
     * instantes (uniformes o, con [logaritmico], en escala logarítmica) o en los [tiempos] dados. Con [intermedias], también por estado
     * estacionario.
     */
    fun simular(
        red: RedReacciones, parametros: Map<String, Double>, x0: DoubleArray, t1: Double, contexto: Contexto,
        metodo: MetodoId = MetodoId.EDO_BDF2_ADAPTATIVO, rtol: Double = 1e-10, puntos: Int = 201, logaritmico: Boolean = false,
        intermedias: List<String> = emptyList(), tiempos: DoubleArray? = null, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<SimulacionCinetica> {
        val ns = red.especies.size
        if (metodo !in METODOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("método", "BDF2 o trapecio adaptativos, o RK45"))
        if (x0.size != ns) return Resultado.fallo(ErrorNumerico.ParametroInvalido("concentraciones iniciales", "hacen falta $ns (${red.especies.joinToString(", ")}) y hay ${x0.size}"))
        x0.indexOfFirst { !(it >= 0 && it.isFinite()) }.takeIf { it >= 0 }?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("concentraciones iniciales", "la de ${red.especies[it]} debe ser ≥ 0")) }
        if (!(t1 > 0 && t1.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo"))
        if (puntos !in 3..MAX_PUNTOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 3 y $MAX_PUNTOS"))
        if (!(rtol >= 1e-13 && rtol <= 1e-3)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tolerancia", "entre 1e-13 y 1e-3"))
        val marcadas = intermedias.map { n -> red.especies.indexOf(n).also { if (it < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intermedias", "«$n» no es una especie del mecanismo")) } }.distinct().toIntArray()
        if (marcadas.size >= ns) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intermedias", "debe quedar al menos una especie sin aproximar"))
        val (m, e) = compilar(red, parametros, contexto)
        if (m == null) return Resultado.fallo(checkNotNull(e))
        val ts = tiempos?.let { t ->
            if (t.isEmpty() || t.any { !(it >= 0 && it.isFinite()) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempos", "deben ser ≥ 0"))
            for (i in 1 until t.size) if (!(t[i] > t[i - 1])) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempos", "deben ser crecientes"))
            t.copyOf()
        } ?: rejilla(t1, puntos, logaritmico)
        val escala = max(x0.maxOf { abs(it) }, Double.MIN_VALUE)
        val atol = 1e-8 * rtol * escala
        val (y, pasos, rechazados) = integrarEn(metodo, m.sistema, x0, ts, rtol, atol, ctx)
        if (y == null) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "la integración del mecanismo no llegó al final: prueba un método implícito o una tolerancia mayor"))
        // la deriva de cada cantidad conservada, relativa a su escala
        val leyes = Reacciones.conservadas(red)
        var deriva = 0.0
        for (ley in leyes) {
            val c0 = (0 until ns).sumOf { ley[it] * x0[it] }
            val esc = max((0 until ns).sumOf { abs(ley[it] * x0[it]) }, Double.MIN_VALUE)
            for (x in y) deriva = max(deriva, abs((0 until ns).sumOf { ley[it] * x[it] } - c0) / esc)
        }
        val avisos = ArrayList<Aviso>()
        if (metodo == MetodoId.EDO_RK45 && rechazados > pasos / 2 && pasos > 1000) avisos.add(Aviso(CodigoAviso.RIGIDEZ, "Dormand–Prince rechaza muchos pasos: el problema parece rígido; usa BDF2 o el trapecio adaptativo"))
        if (!m.jacobianoAnalitico && metodo != MetodoId.EDO_RK45) avisos.add(Aviso(CodigoAviso.GENERAL, "alguna velocidad no se pudo derivar: el Newton del implícito usa diferencias y la conservación de la masa puede empeorar"))
        // estado estacionario
        var aproximacion: AproximacionQSS? = null
        if (marcadas.isNotEmpty()) {
            val q = sistemaQSS(red, marcadas, x0) ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("intermedias", "las cantidades conservadas de las intermedias no dejan un sistema resoluble"))
            val estado = x0.copyOf()
            if (!resolverQSS(m, q, 0.0, estado, escala)) return Resultado.fallo(ErrorNumerico.NoConverge(100, 100, "el estado estacionario de las intermedias no tiene solución en t = 0"))
            val f = DoubleArray(ns)
            val lentas = q.lentas
            val reducido = SistemaEdo(lentas.map { red.especies[it] }, campo = CampoEdo { t, z, dz ->
                for ((k, i) in lentas.withIndex()) estado[i] = z[k]
                if (!resolverQSS(m, q, t, estado, escala)) { dz.fill(Double.NaN); return@CampoEdo }
                m.campo(t, estado, f)
                for ((k, i) in lentas.withIndex()) dz[k] = f[i]
            })
            val z0 = DoubleArray(lentas.size) { estado[lentas[it]] }
            val (yz, _, _) = integrarEn(MetodoId.EDO_RK45, reducido, z0, ts, max(rtol, 1e-11), 1e-8 * max(rtol, 1e-11) * escala, ctx)
            if (yz == null) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "la aproximación de estado estacionario no se pudo integrar hasta el final"))
            } else {
                val completo = yz.map { z ->
                    val x = estado.copyOf()
                    for ((k, i) in lentas.withIndex()) x[i] = z[k]
                    resolverQSS(m, q, 0.0, x, escala)
                    x
                }
                val escLentas = max(lentas.maxOf { i -> y.maxOf { abs(it[i]) } }, Double.MIN_VALUE)
                var dif = 0.0
                for (k in ts.indices) for (i in lentas) dif = max(dif, abs(completo[k][i] - y[k][i]) / escLentas)
                aproximacion = AproximacionQSS(marcadas.map { red.especies[it] }, ts, completo, dif)
            }
        }
        return Resultado.exito(
            SimulacionCinetica(red.especies, ts, y, leyes, deriva, pasos, rechazados, aproximacion),
            CriterioParada.ToleranciaRelativa(rtol), MetodoId.REAC_CINETICA, avisos = avisos,
            comprobacion = if (leyes.isEmpty()) null else Comprobacion("las cantidades conservadas (núcleo izquierdo de la matriz estequiométrica) no cambian", deriva <= 1e-9, deriva),
        )
    }

    /**
     * Ajusta las constantes [ajustar] (de [parametros], que da los valores iniciales de todas) a las concentraciones [datos][tiempo][especie] de
     * las [observadas] medidas en [t], desde [x0]. Las constantes deben ser positivas: se ajustan en escala logarítmica.
     */
    fun ajustar(
        red: RedReacciones, parametros: Map<String, Double>, ajustar: List<String>, x0: DoubleArray, t: DoubleArray, observadas: List<String>,
        datos: Array<DoubleArray>, contexto: Contexto, metodo: MetodoId = MetodoId.EDO_BDF2_ADAPTATIVO, nivel: Double = 0.95,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<AjusteCinetica> {
        if (ajustar.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("constantes", "elige al menos una constante que ajustar"))
        for (n in ajustar) {
            val v = parametros[n] ?: return Resultado.fallo(ErrorNumerico.ParametroInvalido("constantes", "«$n» no es un parámetro con valor inicial"))
            if (!(v > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido(n, "el valor inicial debe ser positivo"))
        }
        val obs = observadas.map { n -> red.especies.indexOf(n).also { if (it < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("observadas", "«$n» no es una especie del mecanismo")) } }
        if (obs.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("observadas", "hace falta al menos una especie medida"))
        if (datos.size != t.size || datos.any { it.size != obs.size }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hace falta una fila por tiempo con ${obs.size} valores"))
        if (t.size * obs.size < ajustar.size + 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta más medidas que constantes"))
        if (!(nivel > 0 && nivel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "entre 0 y 1"))
        if (datos.any { f -> f.any { !it.isFinite() } }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay valores que no son números"))
        val nObs = obs.size
        val y = DoubleArray(t.size * nObs) { datos[it / nObs][it % nObs] }
        var ultimo: DoubleArray? = null
        var trayectoria: List<DoubleArray>? = null
        val tiempos = t.copyOf()
        fun simularCon(q: DoubleArray): List<DoubleArray>? {
            if (ultimo?.contentEquals(q) == true) return trayectoria
            val p = parametros.toMutableMap()
            for ((k, n) in ajustar.withIndex()) p[n] = exp(q[k])
            val r = simular(red, p, x0, tiempos.max(), contexto, metodo, 1e-10, tiempos = tiempos, ctx = ctx)
            ultimo = q.copyOf()
            trayectoria = (r as? Resultado.Exito)?.valor?.y
            return trayectoria
        }
        val modelo = ModeloParametrico { i, q ->
            val k = i.toInt()
            simularCon(q)?.get(k / nObs)?.get(obs[k % nObs]) ?: Double.NaN
        }
        val q0 = DoubleArray(ajustar.size) { ln(parametros.getValue(ajustar[it])) }
        val arranques = listOf(q0, DoubleArray(q0.size) { q0[it] + ln(3.0) }, DoubleArray(q0.size) { q0[it] - ln(3.0) })
        var mejor: es.rafael.calcnumerica.core.interp.ResultadoAjuste? = null
        var mejorRss = Double.POSITIVE_INFINITY
        var motivo: String? = null
        val x = DoubleArray(y.size) { it.toDouble() }
        for (a0 in arranques) {
            ctx.punto()
            when (val r = AjusteNoLineal.ajustar("C", modelo, ajustar.map { "ln$it" }, a0, x, y, opciones = OpcionesAjuste(1e-10, 200), ctx = ctx)) {
                is Resultado.Exito -> {
                    val rss = r.valor.residuos.sumOf { it * it }
                    if (rss < mejorRss) { mejorRss = rss; mejor = r.valor }
                    if (rss <= 1e-24 * y.sumOf { it * it }) break
                }
                is Resultado.Fallo -> motivo = r.error.mensaje
            }
        }
        val a = mejor ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudieron ajustar las constantes: ${motivo ?: "sin convergencia"}"))
        val q = a.coeficientes
        val p = DoubleArray(q.size) { exp(q[it]) }
        val se = a.erroresEstandar
        val ic = if (se != null && a.gradosLibertad > 0) {
            val tq = DistribucionT.cuantil(0.5 + nivel / 2, a.gradosLibertad.toDouble())
            List(q.size) { exp(q[it] - tq * se[it]) to exp(q[it] + tq * se[it]) }.takeIf { l -> l.all { it.first.isFinite() && it.second.isFinite() } }
        } else null
        val todos = parametros.toMutableMap()
        for ((k, n) in ajustar.withIndex()) todos[n] = p[k]
        val ajust = a.ajustados
        val ajustados = Array(t.size) { i -> DoubleArray(nObs) { ajust[i * nObs + it] } }
        val avisos = arrayListOf(Aviso(CodigoAviso.MINIMO_LOCAL_CANDIDATO, "el ajuste es un mínimo local de la suma de cuadrados desde varios arranques"))
        if (ic == null) avisos.add(Aviso(CodigoAviso.GENERAL, "sin grados de libertad o con constantes no determinadas por los datos, no hay intervalos de confianza"))
        return Resultado.exito(
            AjusteCinetica(ajustar, p, ic, nivel, mejorRss, a.r2, observadas, t, datos.map { it.copyOf() }.toTypedArray(), ajustados, todos),
            CriterioParada.ToleranciaRelativa(1e-10), MetodoId.REAC_AJUSTE_K, iteraciones = a.iteraciones, avisos = avisos,
        )
    }

    /** La simulación estocástica (Gillespie, 24D) con [x0] moléculas y la determinista en las mismas unidades. */
    fun estocastico(
        red: RedReacciones, parametros: Map<String, Double>, x0: LongArray, t1: Double, realizaciones: Int, semilla: Long, puntos: Int,
        contexto: Contexto, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<ComparacionEstocastica> {
        if (x0.size != red.especies.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("moléculas iniciales", "hacen falta ${red.especies.size} (${red.especies.joinToString(", ")})"))
        if (x0.any { it < 0 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("moléculas iniciales", "deben ser enteros ≥ 0"))
        val (m, e) = compilar(red, parametros, contexto)
        if (m == null) return Resultado.fallo(checkNotNull(e))
        val ensayo = when (val r = Estocastico.gillespie(m, x0, t1, realizaciones, semilla, puntos, ctx)) {
            is Resultado.Exito -> r.valor
            is Resultado.Fallo -> return r
        }
        val x = DoubleArray(x0.size) { x0[it].toDouble() }
        val escala = max(x.maxOf { abs(it) }, 1.0)
        val (y, _, _) = integrarEn(MetodoId.EDO_BDF2_ADAPTATIVO, m.sistema, x, ensayo.t, 1e-10, 1e-18 * escala, ctx)
        if (y == null) return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "la versión determinista no se pudo integrar"))
        return Resultado.exito(ComparacionEstocastica(ensayo, y.toTypedArray()), CriterioParada.MetodoDirecto, MetodoId.REAC_CINETICA_ESTOCASTICA)
    }

    /** Las décadas de una rejilla logarítmica (para las etiquetas). */
    fun decadas(t: DoubleArray): Double = if (t.size > 2 && t[1] > 0) log10(t.last() / t[1]) else 0.0
}
