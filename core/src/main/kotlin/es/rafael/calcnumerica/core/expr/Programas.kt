package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.ThreadLocal
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor

/** Una instrucción de un programa; [linea] es su línea en la fuente (desde 1). */
internal sealed interface Instr {
    val linea: Int
}

internal class Asignar(override val linea: Int, val nombre: String, val expr: Nodo) : Instr
internal class Si(override val linea: Int, val ramas: List<Pair<Nodo, List<Instr>>>, val sino: List<Instr>?) : Instr
internal class Mientras(override val linea: Int, val cond: Nodo, val cuerpo: List<Instr>) : Instr
internal class Para(override val linea: Int, val variable: String, val desde: Nodo, val hasta: Nodo, val paso: Nodo?, val cuerpo: List<Instr>) : Instr
internal class Devolver(override val linea: Int, val expr: Nodo) : Instr

/** Un programa ya analizado: `programa nombre(p1, p2) … fin`. */
class Programa internal constructor(val nombre: String, val parametros: List<String>, val fuente: String, internal val cuerpo: List<Instr>) {
    val firma: String get() = "$nombre(${parametros.joinToString(", ")})"
}

/** Un paso de la ejecución paso a paso: la línea que se acaba de ejecutar y las variables locales tras ella. */
class PasoPrograma(val linea: Int, val texto: String, val variables: Map<String, Valor>)

/** El resultado de ejecutar un programa: el [valor] devuelto, los [pasos] (las instrucciones ejecutadas) y la traza paso a paso (si se pidió). */
class EjecucionPrograma internal constructor(val valor: Valor, val pasos: Long, val traza: List<PasoPrograma>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("valor devuelto", valor), Salida("pasos", Valor.Escalar(pasos.toDouble())))
}

/**
 * **Programas sencillos** (fase 27J, PH10): funciones de varias líneas con variables locales, `si`/`sino si`/`sino`, `mientras`, `para … hasta …
 * [paso …]` y `devolver`, sobre el MISMO árbol de expresiones de la calculadora (prohibido cualquier motor de scripting). Palabras en español o en
 * inglés (`if/else/while/for … to … step/return/end`, `function`); `#` empieza un comentario. Cada instrucción ejecutada es un paso: hay un punto
 * de cancelación por paso y un límite de pasos (un bucle infinito se corta con un error tipado, no cuelga la app). Un programa registrado en el
 * [Contexto] se llama como una función en la calculadora, en las demás funciones y en los módulos (también compilado, 1B).
 */
object Programas {
    const val MAX_PASOS = 1_000_000L
    const val MAX_PROFUNDIDAD = 50
    const val MAX_TRAZA = 2000

    private val CABECERA = Regex("^(?:programa|program|function|funcion|función)\\s+([A-Za-z][A-Za-z0-9_]*)\\s*\\(([^)]*)\\)\\s*$")
    private val ASIGNACION = Regex("^([A-Za-z][A-Za-z0-9_]*)\\s*=(?!=)\\s*(.+)$")
    private val PARA = Regex("^(?:para|for)\\s+([A-Za-z][A-Za-z0-9_]*)\\s*=\\s*(.+?)\\s+(?:hasta|to)\\s+(.+?)(?:\\s+(?:paso|step)\\s+(.+?))?(?:\\s+(?:hacer|do))?$")
    private val NOMBRE = Regex("[A-Za-z][A-Za-z0-9_]*")

    private class Linea(val numero: Int, val texto: String)

    private class ErrorPrograma(val linea: Int, val detalle: String) : ExcepcionLigera(null)

    private fun error(linea: Int, detalle: String): Nothing = throw ErrorPrograma(linea, detalle)

    /** Analiza [fuente]. No consulta el contexto: los nombres se resuelven al ejecutar. */
    fun analizar(fuente: String): Analizado<Programa> = try {
        val lineas = fuente.lines().mapIndexed { i, l -> Linea(i + 1, l.substringBefore('#').trim()) }.filter { it.texto.isNotEmpty() }
        if (lineas.isEmpty()) error(1, "el programa está vacío: empiece con «programa nombre(parámetros)»")
        val cab = CABECERA.matchEntire(lineas[0].texto) ?: error(lineas[0].numero, "la primera línea debe ser «programa nombre(p1, p2)»")
        val nombre = cab.groupValues[1]
        val params = cab.groupValues[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }
        for (p in params) if (!NOMBRE.matches(p)) error(lineas[0].numero, "«$p» no es un nombre de parámetro")
        if (params.toSet().size != params.size) error(lineas[0].numero, "hay parámetros repetidos")
        Nombres.motivoReservado(nombre)?.let { error(lineas[0].numero, "«$nombre»: $it") }
        val lector = Lector(lineas, 1)
        val cuerpo = lector.bloque(setOf("fin"))
        if (lector.pos >= lineas.size || !esFin(lineas[lector.pos].texto)) error(lineas.last().numero, "falta el «fin» del programa")
        if (lector.pos != lineas.size - 1) error(lineas[lector.pos + 1].numero, "hay instrucciones después del «fin» del programa")
        if (!devuelve(cuerpo)) error(lineas.last().numero, "el programa no tiene ningún «devolver»")
        Analizado.Ok(Programa(nombre, params, fuente, cuerpo))
    } catch (e: ErrorPrograma) {
        Analizado.Error(ErrorNumerico.ExpresionInvalida(0, "línea ${e.linea}: ${e.detalle}"))
    }

    private fun devuelve(b: List<Instr>): Boolean = b.any { i ->
        when (i) { is Devolver -> true; is Si -> i.ramas.any { devuelve(it.second) } || (i.sino?.let(::devuelve) ?: false); is Mientras -> devuelve(i.cuerpo); is Para -> devuelve(i.cuerpo); else -> false }
    }

    private fun palabra(t: String) = t.substringBefore(' ').lowercase()
    private fun esFin(t: String) = t.lowercase() in setOf("fin", "end", "fin si", "fin mientras", "fin para", "end if", "end while", "end for")
    private fun esSino(t: String) = t.lowercase() == "sino" || t.lowercase() == "else"
    private fun esSinoSi(t: String) = t.lowercase().let { it.startsWith("sino si ") || it.startsWith("else if ") }

    private fun expresion(texto: String, linea: Int): Nodo {
        val p = Parser.parsear(texto)
        if (p is Parseo.Error) error(linea, p.error.mensaje)
        val s = (p as Parseo.Ok).sentencias.singleOrNull() as? SentenciaExpresion ?: error(linea, "«$texto» no es una expresión")
        return s.nodo
    }

    private fun quitarFinal(t: String, palabras: List<String>): String {
        var r = t
        for (w in palabras) if (r.lowercase().endsWith(" $w")) r = r.dropLast(w.length + 1).trim()
        return r
    }

    private class Lector(val lineas: List<Linea>, var pos: Int) {
        /** Lee instrucciones hasta una línea de cierre («fin», «sino»…), que NO consume. */
        fun bloque(cierres: Set<String>): List<Instr> {
            val r = ArrayList<Instr>()
            while (pos < lineas.size) {
                val l = lineas[pos]
                val t = l.texto
                if (esFin(t) || esSino(t) || esSinoSi(t)) return r
                r.add(instruccion(l))
            }
            return r
        }

        private fun cerrar(abierta: Linea, que: String) {
            if (pos >= lineas.size || !esFin(lineas[pos].texto)) error(abierta.numero, "falta el «fin» de este «$que»")
            pos++
        }

        fun instruccion(l: Linea): Instr {
            val t = l.texto
            when (palabra(t)) {
                "si", "if" -> {
                    val ramas = ArrayList<Pair<Nodo, List<Instr>>>()
                    var cond = quitarFinal(t.substringAfter(' ').trim(), listOf("entonces", "then"))
                    pos++
                    var sino: List<Instr>? = null
                    while (true) {
                        val c = expresion(cond, l.numero)
                        ramas.add(c to bloque(emptySet()))
                        if (pos >= lineas.size) error(l.numero, "falta el «fin» de este «si»")
                        val sig = lineas[pos].texto
                        if (esSinoSi(sig)) {
                            cond = quitarFinal(sig.substringAfter(' ').substringAfter(' ').trim(), listOf("entonces", "then")); pos++; continue
                        }
                        if (esSino(sig)) { pos++; sino = bloque(emptySet()) }
                        break
                    }
                    cerrar(l, "si")
                    return Si(l.numero, ramas, sino)
                }
                "mientras", "while" -> {
                    val c = expresion(quitarFinal(t.substringAfter(' ').trim(), listOf("hacer", "do")), l.numero)
                    pos++
                    val cuerpo = bloque(emptySet())
                    cerrar(l, "mientras")
                    return Mientras(l.numero, c, cuerpo)
                }
                "para", "for" -> {
                    val m = PARA.matchEntire(t) ?: error(l.numero, "escriba «para i = a hasta b» (o «… paso s»)")
                    val paso = m.groupValues[4].takeIf { it.isNotBlank() }?.let { expresion(it, l.numero) }
                    pos++
                    val cuerpo = bloque(emptySet())
                    cerrar(l, "para")
                    return Para(l.numero, m.groupValues[1], expresion(m.groupValues[2], l.numero), expresion(m.groupValues[3], l.numero), paso, cuerpo)
                }
                "devolver", "return" -> {
                    pos++
                    return Devolver(l.numero, expresion(t.substringAfter(' ').trim().ifEmpty { error(l.numero, "«devolver» necesita un valor") }, l.numero))
                }
            }
            val a = ASIGNACION.matchEntire(t) ?: error(l.numero, "no se entiende «$t»: se espera «nombre = expresión», si, mientras, para o devolver")
            pos++
            return Asignar(l.numero, a.groupValues[1], expresion(a.groupValues[2], l.numero))
        }
    }

    // ---------- ejecución ----------

    private class Devuelto(val valor: Valor) : ExcepcionLigera(null)

    private class Ejecutor(val contexto: Contexto, val ctx: ContextoCalculo, val maxPasos: Long, val traza: ArrayList<PasoPrograma>?, val lineas: List<String>, val profundidad: Int) {
        var pasos = 0L
        val locales = LinkedHashMap<String, Valor>()
        private val evaluador = Evaluador(contexto, ctx)

        fun valor(n: Nodo, linea: Int): Valor = try {
            evaluador.evaluarConLocales(n, locales.toMap())
        } catch (e: ErrorEvaluacion) {
            throw ErrorPrograma(linea, e.error.mensaje)
        }

        fun numero(n: Nodo, linea: Int, que: String): Double {
            val v = valor(n, linea)
            return (v as? Valor.Escalar)?.valor ?: error(linea, "$que debe ser un número real")
        }

        fun cierto(n: Nodo, linea: Int): Boolean {
            val x = numero(n, linea, "la condición")
            if (x.isNaN()) error(linea, "la condición no está definida (NaN)")
            return x != 0.0
        }

        fun paso(linea: Int) {
            pasos++
            ctx.punto()
            if (pasos > maxPasos) throw ErrorPrograma(-1, "")
            if (traza != null && traza.size < MAX_TRAZA) traza.add(PasoPrograma(linea, lineas.getOrElse(linea - 1) { "" }.trim(), LinkedHashMap(locales)))
        }

        fun bloque(b: List<Instr>) { for (i in b) instr(i) }

        fun instr(i: Instr) {
            when (i) {
                is Asignar -> { locales[i.nombre] = valor(i.expr, i.linea); paso(i.linea) }
                is Devolver -> { val v = valor(i.expr, i.linea); paso(i.linea); throw Devuelto(v) }
                is Si -> {
                    paso(i.linea)
                    for ((c, cuerpo) in i.ramas) if (cierto(c, i.linea)) { bloque(cuerpo); return }
                    i.sino?.let { bloque(it) }
                }
                is Mientras -> while (true) { paso(i.linea); if (!cierto(i.cond, i.linea)) break; bloque(i.cuerpo) }
                is Para -> {
                    val a = numero(i.desde, i.linea, "el inicio del «para»"); val b = numero(i.hasta, i.linea, "el final del «para»")
                    val s = i.paso?.let { numero(it, i.linea, "el paso del «para»") } ?: 1.0
                    if (s == 0.0 || !s.isFinite() || !a.isFinite() || !b.isFinite()) error(i.linea, "el «para» necesita inicio, final y paso finitos (paso ≠ 0)")
                    var k = 0L
                    while (true) {
                        val x = a + k * s
                        if (if (s > 0) x > b + 1e-12 * maxOf(1.0, kotlin.math.abs(b)) else x < b - 1e-12 * maxOf(1.0, kotlin.math.abs(b))) break
                        locales[i.variable] = Valor.Escalar(x)
                        paso(i.linea)
                        bloque(i.cuerpo)
                        k++
                    }
                }
            }
        }
    }

    /** Ejecuta [p] con [args]; con [traza] guarda hasta [MAX_TRAZA] pasos con las variables. */
    fun ejecutar(p: Programa, args: List<Valor>, contexto: Contexto, ctx: ContextoCalculo, maxPasos: Long = MAX_PASOS, traza: Boolean = false): Resultado<EjecucionPrograma> =
        ejecutarEn(p, args, contexto, ctx, maxPasos, traza, 0)

    /** La profundidad de llamadas entre programas en este hilo (un programa que se llama a sí mismo). */
    private val anidamiento = ThreadLocal.withInitial { 0 }

    internal fun ejecutarEn(p: Programa, args: List<Valor>, contexto: Contexto, ctx: ContextoCalculo, maxPasos: Long, traza: Boolean, @Suppress("UNUSED_PARAMETER") profundidadPedida: Int): Resultado<EjecucionPrograma> {
        val profundidad = anidamiento.get()
        anidamiento.set(profundidad + 1)
        try {
            return ejecutarSinContar(p, args, contexto, ctx, maxPasos, traza, profundidad)
        } finally {
            anidamiento.set(profundidad)
        }
    }

    private fun ejecutarSinContar(p: Programa, args: List<Valor>, contexto: Contexto, ctx: ContextoCalculo, maxPasos: Long, traza: Boolean, profundidad: Int): Resultado<EjecucionPrograma> {
        if (args.size != p.parametros.size) return Resultado.fallo(ErrorNumerico.ParametroInvalido("argumentos", "${p.nombre} espera ${p.parametros.size} y recibió ${args.size}"))
        if (profundidad > MAX_PROFUNDIDAD) return Resultado.fallo(ErrorNumerico.EvaluacionFallida(0, "«${p.nombre}»: las llamadas anidadas superan $MAX_PROFUNDIDAD niveles (¿recursión sin final?)"))
        val e = Ejecutor(contexto, ctx, maxPasos, if (traza) ArrayList() else null, p.fuente.lines(), profundidad)
        for ((k, nombre) in p.parametros.withIndex()) e.locales[nombre] = args[k]
        return try {
            e.bloque(p.cuerpo)
            Resultado.fallo(ErrorNumerico.EvaluacionFallida(0, "«${p.nombre}» terminó sin llegar a ningún «devolver»"))
        } catch (d: Devuelto) {
            val tz = e.traza.orEmpty()
            Resultado.exito(EjecucionPrograma(d.valor, e.pasos, tz), CriterioParada.PasosFijos(e.pasos), MetodoId.PROGRAMA, iteraciones = e.pasos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                traza = if (tz.isEmpty()) null else Traza(listOf("línea"), tz.map { doubleArrayOf(it.linea.toDouble()) }))
        } catch (x: ErrorPrograma) {
            if (x.linea == -1) Resultado.fallo(ErrorNumerico.LimiteEvaluaciones(maxPasos))
            else Resultado.fallo(ErrorNumerico.EvaluacionFallida(0, "«${p.nombre}», línea ${x.linea}: ${x.detalle}"))
        } catch (c: InterrupcionCalculo) {
            throw c
        }
    }

    /** Llamada desde una expresión (evaluador completo): el error se convierte en un error de evaluación en la posición de la llamada. */
    internal fun llamar(p: Programa, args: List<Valor>, contexto: Contexto, ctx: ContextoCalculo, pos: Int, profundidad: Int): Valor =
        when (val r = ejecutarEn(p, args, contexto, ctx, MAX_PASOS, false, profundidad)) {
            is Resultado.Exito -> r.valor.valor
            is Resultado.Fallo -> throw ErrorEvaluacion(if (r.error is ErrorNumerico.EvaluacionFallida) ErrorNumerico.EvaluacionFallida(pos, r.error.mensaje) else r.error)
        }

    /** Llamada desde una función compilada (1B): un fallo da NaN (= «no definida» en los métodos). */
    internal fun llamarReal(p: Programa, args: DoubleArray, contexto: Contexto): Double = try {
        when (val r = ejecutarEn(p, args.map { Valor.Escalar(it) }, contexto, ContextoLimitado(Limites.Predeterminados), MAX_PASOS, false, 0)) {
            is Resultado.Exito -> (r.valor.valor as? Valor.Escalar)?.valor?.takeIf { it.isFinite() } ?: Double.NaN
            is Resultado.Fallo -> Double.NaN
        }
    } catch (c: InterrupcionCalculo) {
        Double.NaN
    }
}
