package es.rafael.calcnumerica.core.reactions

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionComprobadaLigera
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FuncionReal
import es.rafael.calcnumerica.core.linalg.GaussJordanExacto
import es.rafael.calcnumerica.core.linalg.MatrizRacional
import es.rafael.calcnumerica.core.linalg.Racional
import es.rafael.calcnumerica.core.ode.JacobianoEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.symbolic.DerivadaAutomatica
import es.rafael.calcnumerica.core.symbolic.FuncionExacta
import java.math.BigInteger
import kotlin.math.pow

/**
 * Una reacción: los coeficientes de [reactivos] y [productos] por especie (en el orden de [RedReacciones.especies]) y su [velocidad] escrita.
 * [accionMasas]: la velocidad no contiene ninguna especie y es la constante k de la acción de masas (k·Πxᵢ^νᵢ); si no, es la velocidad completa.
 */
class Reaccion internal constructor(val reactivos: IntArray, val productos: IntArray, val velocidad: String, val accionMasas: Boolean, val linea: Int)

/** Una red de reacciones: sus [especies] (en el orden en que aparecen), sus [reacciones] y la matriz [estequiometria] neta (especies × reacciones). */
class RedReacciones internal constructor(val especies: List<String>, val reacciones: List<Reaccion>) : ConSalidas {
    val estequiometria: Array<IntArray> = Array(especies.size) { i -> IntArray(reacciones.size) { j -> reacciones[j].productos[i] - reacciones[j].reactivos[i] } }

    /** Alguna velocidad depende del tiempo. */
    val dependeDeT: Boolean get() = reacciones.any { Reacciones.contiene(it.velocidad, "t") }

    override fun salidas(): List<Salida> = listOf(
        Salida("matriz estequiométrica (especies × reacciones)", Valor.Matriz(especies.size, reacciones.size, DoubleArray(especies.size * reacciones.size) { estequiometria[it / reacciones.size][it % reacciones.size].toDouble() })),
    )
}

/**
 * Una red compilada con los valores de sus parámetros: el [sistema] de EDO (con el jacobiano analítico si todas las velocidades se pueden derivar:
 * [jacobianoAnalitico]), las velocidades deterministas y las propensiones estocásticas.
 */
class ModeloReacciones internal constructor(
    val red: RedReacciones,
    private val funciones: List<FuncionReal>,
    private val derivadas: List<FuncionExacta?>,
    private val constantes: DoubleArray?,
    private val nParametros: Int,
    private val valoresParametros: DoubleArray,
) {
    private val ns = red.especies.size
    private val nr = red.reacciones.size
    private val s = red.estequiometria

    /** Las velocidades se pueden derivar todas: los implícitos usan el jacobiano exacto. */
    val jacobianoAnalitico: Boolean = derivadas.withIndex().all { (j, d) -> red.reacciones[j].accionMasas || d != null }

    private fun argumentos(t: Double, x: DoubleArray): DoubleArray {
        val a = DoubleArray(ns + nParametros + 1)
        x.copyInto(a, 0, 0, ns)
        valoresParametros.copyInto(a, ns)
        a[ns + nParametros] = t
        return a
    }

    /** La constante de acción de masas de la reacción [j] en [t] (con los parámetros). */
    private fun constante(j: Int, t: Double, arg: DoubleArray): Double = constantes?.get(j)?.takeIf { !it.isNaN() } ?: funciones[j].evaluar(arg)

    /** Las velocidades deterministas r_j(t, x): k·Πxᵢ^νᵢ en la acción de masas, o la expresión escrita. */
    fun velocidades(t: Double, x: DoubleArray, out: DoubleArray) {
        val arg = argumentos(t, x)
        for (j in 0 until nr) {
            val r = red.reacciones[j]
            out[j] = if (r.accionMasas) {
                var v = constante(j, t, arg)
                for (i in 0 until ns) { val nu = r.reactivos[i]; if (nu == 1) v *= x[i] else if (nu > 1) v *= x[i].pow(nu) }
                v
            } else funciones[j].evaluar(arg)
        }
    }

    /**
     * Las propensiones de Gillespie con las cantidades [x] (números de individuos): acción de masas con el factorial descendente,
     * k·Π x(x − 1)…(x − ν + 1); la velocidad escrita, tal cual con x.
     */
    fun propensiones(t: Double, x: DoubleArray, out: DoubleArray) {
        val arg = argumentos(t, x)
        for (j in 0 until nr) {
            val r = red.reacciones[j]
            out[j] = if (r.accionMasas) {
                var v = constante(j, t, arg)
                for (i in 0 until ns) for (m in 0 until r.reactivos[i]) v *= (x[i] - m)
                if (v < 0 && v > -1e-300) 0.0 else v
            } else funciones[j].evaluar(arg)
        }
    }

    fun campo(t: Double, x: DoubleArray, dx: DoubleArray) {
        val r = DoubleArray(nr)
        velocidades(t, x, r)
        for (i in 0 until ns) { var v = 0.0; for (j in 0 until nr) if (s[i][j] != 0) v += s[i][j] * r[j]; dx[i] = v }
    }

    /** J = S·∂r/∂x. */
    fun jacobiano(t: Double, x: DoubleArray, jac: Array<DoubleArray>): Boolean {
        val arg = argumentos(t, x)
        for (fila in jac) fila.fill(0.0)
        val dr = DoubleArray(ns)
        for (j in 0 until nr) {
            val r = red.reacciones[j]
            if (r.accionMasas) {
                val k = constante(j, t, arg)
                for (c in 0 until ns) {
                    val nu = r.reactivos[c]
                    if (nu == 0) { dr[c] = 0.0; continue }
                    var v = k * nu * (if (nu == 1) 1.0 else x[c].pow(nu - 1))
                    for (i in 0 until ns) if (i != c) { val m = r.reactivos[i]; if (m == 1) v *= x[i] else if (m > 1) v *= x[i].pow(m) }
                    dr[c] = v
                }
            } else {
                val g = derivadas[j]?.gradiente(arg) ?: return false
                for (c in 0 until ns) dr[c] = g[c]
            }
            for (i in 0 until ns) { val sij = s[i][j]; if (sij != 0) for (c in 0 until ns) jac[i][c] += sij * dr[c] }
        }
        return jac.all { f -> f.all { it.isFinite() } }
    }

    val sistema: SistemaEdo = SistemaEdo(
        red.especies, autonomo = !red.dependeDeT,
        jacobiano = if (jacobianoAnalitico) JacobianoEdo { t, y, j -> jacobiano(t, y, j) } else null,
    ) { t, y, dy -> campo(t, y, dy) }
}

/**
 * **Motor de compartimentos y reacciones** (fase 24D, T6): una reacción por línea, «S + I -> 2 I : beta*S*I/N». Se construye la matriz
 * estequiométrica, la EDO por acción de masas (o con la velocidad escrita) con su **jacobiano analítico** (derivación simbólica de la 22),
 * las **cantidades conservadas** como el núcleo izquierdo exacto de la matriz (Gauss–Jordan racional de la PM07) y las propensiones para la
 * simulación estocástica ([Estocastico]). Feinberg, *Foundations of Chemical Reaction Network Theory* (2019), cap. 2 y 3.
 */
object Reacciones {
    const val MAX_ESPECIES = 50
    const val MAX_REACCIONES = 200

    private val NOMBRE = Regex("^[\\p{L}_][\\p{L}\\p{N}_]*$")
    private val TERMINO = Regex("^(\\d+)?\\s*\\*?\\s*([\\p{L}_][\\p{L}\\p{N}_]*)$")

    /** El [nombre] aparece en [texto] como identificador completo. */
    internal fun contiene(texto: String, nombre: String): Boolean = Regex("(?<![\\p{L}\\p{N}_])${Regex.escape(nombre)}(?![\\p{L}\\p{N}_(])").containsMatchIn(texto)

    private class ErrorLinea(val linea: Int, val motivo: String) : ExcepcionComprobadaLigera(null)

    private fun lado(texto: String, linea: Int): List<Pair<String, Int>> {
        val t = texto.trim()
        if (t.isEmpty() || t == "0" || t == "∅") return emptyList()
        return t.split('+').map { parte ->
            val p = parte.trim()
            if (p.isEmpty()) throw ErrorLinea(linea, "falta una especie junto a un «+»")
            val m = TERMINO.matchEntire(p) ?: throw ErrorLinea(linea, "«$p» no es una especie con un coeficiente entero (por ejemplo «2 I» o «S»)")
            val nombre = m.groupValues[2]
            if (nombre == "t") throw ErrorLinea(linea, "«t» es el tiempo; no puede ser una especie")
            val coef = m.groupValues[1].ifEmpty { "1" }.toIntOrNull() ?: throw ErrorLinea(linea, "el coeficiente de «$nombre» es demasiado grande")
            if (coef < 1 || coef > 10) throw ErrorLinea(linea, "el coeficiente de «$nombre» debe estar entre 1 y 10")
            nombre to coef
        }
    }

    /** Lee una red: «reactivos -> productos : velocidad» por línea; «->» o «→»; un lado vacío, «0» o «∅» es fuente o sumidero; «#» comenta. */
    fun leer(texto: String): Resultado<RedReacciones> {
        val especies = ArrayList<String>()
        val crudas = ArrayList<Triple<List<Pair<String, Int>>, List<Pair<String, Int>>, Pair<String, Int>>>()
        try {
            texto.lines().forEachIndexed { k, cruda ->
                val linea = k + 1
                val l = cruda.substringBefore('#').trim()
                if (l.isEmpty()) return@forEachIndexed
                val dosPuntos = l.indexOf(':')
                if (dosPuntos < 0) throw ErrorLinea(linea, "falta la velocidad: «reactivos -> productos : velocidad»")
                val reaccion = l.substring(0, dosPuntos)
                val velocidad = l.substring(dosPuntos + 1).trim()
                if (velocidad.isEmpty()) throw ErrorLinea(linea, "falta la velocidad después de «:»")
                val partes = reaccion.split("->", "→")
                if (partes.size != 2) throw ErrorLinea(linea, "hace falta una flecha «->» entre reactivos y productos")
                val izq = lado(partes[0], linea)
                val der = lado(partes[1], linea)
                if (izq.isEmpty() && der.isEmpty()) throw ErrorLinea(linea, "la reacción no transforma nada (los dos lados están vacíos)")
                for ((n, _) in izq + der) if (n !in especies) especies.add(n)
                if (crudas.size >= MAX_REACCIONES) throw ErrorLinea(linea, "como mucho $MAX_REACCIONES reacciones")
                crudas.add(Triple(izq, der, velocidad to linea))
            }
        } catch (e: ErrorLinea) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("línea ${e.linea}", e.motivo))
        }
        if (crudas.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("reacciones", "la lista está vacía: escriba una reacción por línea, por ejemplo «I -> R : gamma*I»"))
        if (especies.size > MAX_ESPECIES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("especies", "como mucho $MAX_ESPECIES"))
        val reacciones = crudas.map { (izq, der, v) ->
            val re = IntArray(especies.size)
            val pr = IntArray(especies.size)
            for ((n, c) in izq) re[especies.indexOf(n)] += c
            for ((n, c) in der) pr[especies.indexOf(n)] += c
            Reaccion(re, pr, v.first, especies.none { contiene(v.first, it) }, v.second)
        }
        val red = RedReacciones(especies, reacciones)
        return Resultado.exito(red, CriterioParada.Exacto, MetodoId.REAC_GILLESPIE)
    }

    /** Las cantidades conservadas: una base entera del núcleo izquierdo de la matriz estequiométrica (cᵀ·S = 0), cada vector con mcd 1 y positivo si se puede. */
    fun conservadas(red: RedReacciones): List<IntArray> {
        val ns = red.especies.size
        val nr = red.reacciones.size
        val st = MatrizRacional(nr, ns) { j, i -> Racional.de(red.estequiometria[i][j].toLong()) }
        val nucleo = GaussJordanExacto.espacios(st, ContextoLimitado(Limites.Predeterminados), anotar = false).nucleo
        return nucleo.map { v ->
            var mcm = BigInteger.ONE
            for (r in v) mcm = mcm / mcm.gcd(r.q) * r.q
            var enteros = v.map { (it.p * (mcm / it.q)) }
            var g = BigInteger.ZERO
            for (e in enteros) g = g.gcd(e)
            if (g.signum() != 0) enteros = enteros.map { it / g }
            if (enteros.all { it.signum() <= 0 }) enteros = enteros.map { it.negate() }
            IntArray(ns) { enteros[it].toInt() }
        }
    }

    /** El texto de la velocidad de una reacción: la escrita, o k·Πxᵢ^νᵢ en la acción de masas. */
    fun textoVelocidad(red: RedReacciones, r: Reaccion): String {
        if (!r.accionMasas) return r.velocidad
        val k = if (simple(r.velocidad)) r.velocidad else "(${r.velocidad})"
        val factores = red.especies.indices.filter { r.reactivos[it] > 0 }.map { i -> if (r.reactivos[i] == 1) red.especies[i] else "${red.especies[i]}^${r.reactivos[i]}" }
        return (listOf(k) + factores).joinToString("*")
    }

    /** Sin sumas ni restas en el nivel superior (no hace falta paréntesis para multiplicarla). */
    private fun simple(t: String): Boolean {
        var nivel = 0
        for ((i, c) in t.withIndex()) {
            when (c) {
                '(' -> nivel++
                ')' -> nivel--
                '+', '-', '−' -> if (nivel == 0 && i > 0 && t[i - 1] != 'e' && t[i - 1] != 'E') return false
            }
        }
        return true
    }

    /** Las EDO legibles, «dS/dt = −beta*S*I/N», una por especie. */
    fun ecuaciones(red: RedReacciones): List<String> = red.especies.indices.map { i ->
        val partes = StringBuilder()
        for ((j, r) in red.reacciones.withIndex()) {
            val c = red.estequiometria[i][j]
            if (c == 0) continue
            val v = textoVelocidad(red, r)
            val cuerpo = if (simple(v)) v else "($v)"
            val magnitud = if (kotlin.math.abs(c) == 1) cuerpo else "${kotlin.math.abs(c)}·$cuerpo"
            if (partes.isEmpty()) partes.append(if (c < 0) "−$magnitud" else magnitud) else partes.append(if (c < 0) " − $magnitud" else " + $magnitud")
        }
        "d${red.especies[i]}/dt = " + (if (partes.isEmpty()) "0" else partes.toString())
    }

    /**
     * Compila la red con los valores de sus [parametros] (los demás nombres se buscan en el [contexto] de la sesión). Las velocidades escritas se
     * derivan simbólicamente para el jacobiano; si alguna no se puede derivar, el sistema queda sin jacobiano analítico (los implícitos usarán
     * diferencias).
     */
    fun compilar(red: RedReacciones, parametros: Map<String, Double>, contexto: Contexto): Analizado<ModeloReacciones> {
        val nombresP = parametros.keys.toList()
        for (n in nombresP) {
            if (n in red.especies) return Analizado.Error(ErrorNumerico.ParametroInvalido(n, "es a la vez especie y parámetro"))
            if (!NOMBRE.matches(n) || n == "t") return Analizado.Error(ErrorNumerico.ParametroInvalido(n, "no es un nombre de parámetro válido"))
        }
        val variables = red.especies + nombresP + "t"
        val valores = DoubleArray(nombresP.size) { parametros.getValue(nombresP[it]) }
        val funciones = ArrayList<FuncionReal>()
        val derivadas = ArrayList<FuncionExacta?>()
        val constantes = DoubleArray(red.reacciones.size) { Double.NaN }
        for ((j, r) in red.reacciones.withIndex()) {
            val f = when (val c = CompiladorReal.compilar(r.velocidad, variables, contexto)) {
                is Analizado.Ok -> c.valor
                is Analizado.Error -> return Analizado.Error(ErrorNumerico.ParametroInvalido("velocidad de la línea ${r.linea}", c.error.mensaje))
            }
            funciones.add(f)
            derivadas.add(if (r.accionMasas) null else (DerivadaAutomatica.funcion(r.velocidad, variables, contexto) as? Analizado.Ok)?.valor)
            if (r.accionMasas && !contiene(r.velocidad, "t")) {
                val arg = DoubleArray(variables.size).also { valores.copyInto(it, red.especies.size) }
                val k = f.evaluar(arg)
                if (!k.isFinite()) return Analizado.Error(ErrorNumerico.ParametroInvalido("velocidad de la línea ${r.linea}", "la constante no es un número finito"))
                constantes[j] = k
            }
        }
        return Analizado.Ok(ModeloReacciones(red, funciones, derivadas, constantes, nombresP.size, valores))
    }
}
