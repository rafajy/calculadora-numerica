package es.rafael.calcnumerica.core.symbolic

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Binario
import es.rafael.calcnumerica.core.expr.Identificador
import es.rafael.calcnumerica.core.expr.Llamada
import es.rafael.calcnumerica.core.expr.Nodo
import es.rafael.calcnumerica.core.expr.Numero
import es.rafael.calcnumerica.core.expr.OpBinario
import es.rafael.calcnumerica.core.expr.OpPostfijo
import es.rafael.calcnumerica.core.expr.OpUnario
import es.rafael.calcnumerica.core.expr.Parseo
import es.rafael.calcnumerica.core.expr.Parser
import es.rafael.calcnumerica.core.expr.Postfijo
import es.rafael.calcnumerica.core.expr.SentenciaExpresion
import es.rafael.calcnumerica.core.expr.Unario
import es.rafael.calcnumerica.core.linalg.Racional
import java.math.BigInteger

/**
 * La API del núcleo simbólico (fase 22A): leer del lenguaje de la calculadora (el mismo analizador, 1A), escribir de vuelta en él, simplificar con
 * las reglas y los supuestos (anotando cada paso), expandir y sustituir.
 */
object Simbolico {
    /** Lo que no es simbólico (matrices, comparaciones, unidades, incertidumbres, índices, complejos) es un error con su posición. */
    fun leer(texto: String): Analizado<Expr> {
        val p = Parser.parsear(texto)
        if (p is Parseo.Error) return Analizado.Error(p.error)
        val s = (p as Parseo.Ok).sentencias
        if (s.size != 1 || s[0] !is SentenciaExpresion) return Analizado.Error(ErrorNumerico.ExpresionInvalida(0, "escribe una sola expresión, sin asignaciones"))
        return try {
            Analizado.Ok(convertir((s[0] as SentenciaExpresion).nodo))
        } catch (e: NoSimbolico) {
            Analizado.Error(ErrorNumerico.ExpresionInvalida(e.pos, e.message ?: "no es una expresión simbólica"))
        }
    }

    private class NoSimbolico(val pos: Int, mensaje: String) : ExcepcionLigera(mensaje)

    /** Del árbol del lenguaje al simbólico: los literales como racionales exactos (0.1 = 1/10), a − b = a + (−1)·b, a/b = a·b⁻¹, √x = x^(1/2), eˣ. */
    fun convertir(n: Nodo): Expr = when (n) {
        is Numero -> Expr.Num(Racional.leer(n.texto) ?: throw NoSimbolico(n.pos, "«${n.texto}» no es un número racional"))
        is Identificador -> when (n.nombre) {
            "pi", "π" -> Expr.PI
            "e" -> Expr.E
            "i" -> throw NoSimbolico(n.pos, "los complejos no tienen forma simbólica aquí")
            "Ans" -> throw NoSimbolico(n.pos, "«Ans» no tiene forma simbólica: escribe la expresión")
            else -> Expr.Sym(n.nombre)
        }
        is Unario -> if (n.op == OpUnario.NEG) Expr.neg(convertir(n.operando)) else convertir(n.operando)
        is Binario -> {
            val a = convertir(n.izq)
            val b = convertir(n.der)
            when (n.op) {
                OpBinario.SUMA -> Expr.suma(a, b)
                OpBinario.RESTA -> Expr.resta(a, b)
                OpBinario.MULT -> Expr.prod(a, b)
                OpBinario.DIV -> Expr.div(a, b)
                OpBinario.POT -> Expr.pot(a, b)
            }
        }
        is Postfijo -> when (n.op) {
            OpPostfijo.FACTORIAL -> Expr.`fun`("fact", listOf(convertir(n.operando)))
            OpPostfijo.PORCENTAJE -> Expr.prod(convertir(n.operando), Expr.Num(Racional(BigInteger.ONE, BigInteger.valueOf(100))))
        }
        is Llamada -> {
            val args = n.args.map { convertir(it) }
            when {
                n.nombre == "sqrt" && args.size == 1 -> Expr.pot(args[0], Expr.Num(Racional(BigInteger.ONE, BigInteger.valueOf(2))))
                n.nombre == "exp" && args.size == 1 -> Expr.pot(Expr.E, args[0])
                n.nombre == "pow" && args.size == 2 -> Expr.pot(args[0], args[1])
                else -> Expr.`fun`(n.nombre, args)
            }
        }
        else -> throw NoSimbolico(n.pos, "esta parte (matriz, comparación, unidad, incertidumbre o índice) no tiene forma simbólica")
    }

    // ------------------------------------------------------------------------------------------------ escribir

    /** En el lenguaje de la calculadora, con los paréntesis justos; se vuelve a leer y da el mismo árbol. */
    fun aTexto(e: Expr): String = escribir(e)

    private fun escribir(e: Expr): String = when (e) {
        is Expr.Num -> if (e.v.esEntero) e.v.p.toString() else "${e.v.p}/${e.v.q}"
        is Expr.Const -> e.nombre
        is Expr.Sym -> e.nombre
        is Expr.Suma -> escribirSuma(e)
        is Expr.Prod -> escribirProducto(e)
        is Expr.Pot -> escribirProducto(Expr.Prod(listOf(e)))
        is Expr.Fun -> "${e.nombre}(${e.args.joinToString(", ") { escribir(it) }})"
    }

    /** Los términos de mayor grado primero y el número al final (x^2 - 3*x + 2). */
    private fun escribirSuma(s: Expr.Suma): String {
        val orden = s.terminos.sortedWith(compareBy<Expr>({ if (it is Expr.Num) 1 else 0 }, { -grado(it) }).thenComparator { a, b -> Orden.comparar(a, b) })
        val sb = StringBuilder()
        for ((i, t) in orden.withIndex()) {
            val c = Expr.separarCoeficiente(t).first
            val negativo = c.signo < 0 || (t is Expr.Num && t.v.signo < 0)
            val abs = if (negativo) Expr.prod(Expr.MENOS_UNO, t) else t
            val texto = escribirTermino(abs)
            if (i == 0) sb.append(if (negativo) "-$texto" else texto) else sb.append(if (negativo) " - $texto" else " + $texto")
        }
        return sb.toString()
    }

    /** Grado total en los símbolos (para ordenar al escribir; una función cuenta como 1). */
    private fun grado(e: Expr): Double = when (e) {
        is Expr.Num, is Expr.Const -> 0.0
        is Expr.Sym, is Expr.Fun -> 1.0
        is Expr.Pot -> (e.exp as? Expr.Num)?.v?.aDouble()?.let { it * grado(e.base) } ?: grado(e.base)
        is Expr.Prod -> e.factores.sumOf { grado(it) }
        is Expr.Suma -> e.terminos.maxOf { grado(it) }
    }

    private fun escribirTermino(t: Expr): String = when (t) {
        is Expr.Suma -> "(${escribirSuma(t)})"
        is Expr.Prod, is Expr.Pot -> escribirProducto(if (t is Expr.Prod) t else Expr.Prod(listOf(t)))
        else -> escribir(t)
    }

    /** Numerador / denominador: el coeficiente p/q reparte p arriba y q abajo; los exponentes negativos van abajo (x*y/(2*z)). */
    private fun escribirProducto(p: Expr.Prod): String {
        var coef = Racional.UNO
        val arriba = ArrayList<String>()
        val abajo = ArrayList<String>()
        for (f in p.factores) {
            when {
                f is Expr.Num -> coef *= f.v
                f is Expr.Pot && f.exp.let { it is Expr.Num && it.v.signo < 0 } -> {
                    val pos = Expr.pot(f.base, Expr.Num(-(f.exp as Expr.Num).v))
                    abajo.add(factor(pos))
                }
                else -> arriba.add(factor(f))
            }
        }
        val signo = if (coef.signo < 0) "-" else ""
        val a = coef.p.abs()
        if (a != BigInteger.ONE || arriba.isEmpty()) arriba.add(0, a.toString())
        if (coef.q != BigInteger.ONE) abajo.add(0, coef.q.toString())
        val num = arriba.joinToString("*")
        if (abajo.isEmpty()) return signo + num
        val den = if (abajo.size == 1) abajo[0] else "(" + abajo.joinToString("*") + ")"
        return "$signo$num/$den"
    }

    /** Un factor de un producto: entre paréntesis si es una suma; las potencias, con su base y su exponente protegidos. */
    private fun factor(f: Expr): String = when (f) {
        is Expr.Suma -> "(${escribirSuma(f)})"
        is Expr.Num -> if (f.v.esEntero && f.v.signo >= 0) f.v.p.toString() else "(${escribir(f)})"
        is Expr.Pot -> potencia(f)
        is Expr.Prod -> "(${escribirProducto(f)})"
        else -> escribir(f)
    }

    private fun potencia(f: Expr.Pot): String {
        if (f.exp == Expr.Num(Racional(BigInteger.ONE, BigInteger.valueOf(2)))) return "sqrt(${escribir(f.base)})"
        if (f.base == Expr.E) return "exp(${escribir(f.exp)})"
        val base = when (val b = f.base) {
            is Expr.Sym, is Expr.Const, is Expr.Fun -> escribir(b)
            is Expr.Num -> if (b.v.esEntero && b.v.signo >= 0) escribir(b) else "(${escribir(b)})"
            else -> "(${escribir(b)})"
        }
        val exp = when (val x = f.exp) {
            is Expr.Num -> if (x.v.esEntero && x.v.signo >= 0) x.v.p.toString() else "(${escribir(x)})"
            is Expr.Sym, is Expr.Const -> escribir(x)
            else -> "(${escribir(x)})"
        }
        return "$base^$exp"
    }

    // ------------------------------------------------------------------------------------------------ simplificar, expandir, sustituir

    /**
     * Aplica [reglas] de abajo arriba hasta que nada cambia (como mucho 50 pasadas), con los [supuestos]; cada aplicación queda como un [Paso] con su
     * condición.
     */
    fun simplificar(e: Expr, supuestos: Supuestos, reglas: List<Regla> = Reglas.TODAS): Simplificacion {
        val pasos = ArrayList<Paso>()
        var actual = e
        repeat(50) {
            val siguiente = pasada(actual, supuestos, reglas, pasos)
            if (siguiente == actual) return Simplificacion(actual, pasos)
            actual = siguiente
        }
        return Simplificacion(actual, pasos)
    }

    private fun pasada(e: Expr, s: Supuestos, reglas: List<Regla>, pasos: MutableList<Paso>): Expr {
        val hijos = reconstruir(e) { pasada(it, s, reglas, pasos) }
        var nodo = hijos
        for (r in reglas) {
            val (nuevo, cond) = r.aplicar(nodo, s) ?: continue
            if (nuevo == nodo) continue
            pasos.add(Paso(r.nombre, cond, nodo, nuevo))
            nodo = nuevo
        }
        return nodo
    }

    /** El mismo nodo con [f] aplicada a cada hijo, reconstruido con los constructores canónicos. */
    fun reconstruir(e: Expr, f: (Expr) -> Expr): Expr = when (e) {
        is Expr.Num, is Expr.Const, is Expr.Sym -> e
        is Expr.Suma -> Expr.suma(e.terminos.map(f))
        is Expr.Prod -> Expr.prod(e.factores.map(f))
        is Expr.Pot -> Expr.pot(f(e.base), f(e.exp))
        is Expr.Fun -> Expr.`fun`(e.nombre, e.args.map(f))
    }

    fun sustituir(e: Expr, nombre: String, valor: Expr): Expr = if (e is Expr.Sym && e.nombre == nombre) valor else reconstruir(e) { sustituir(it, nombre, valor) }

    /** Los símbolos que aparecen, ordenados. */
    fun simbolos(e: Expr): Set<String> {
        val r = java.util.TreeSet<String>()
        fun ir(x: Expr) { if (x is Expr.Sym) r.add(x.nombre); reconstruirHijos(x).forEach { ir(it) } }
        ir(e)
        return r
    }

    internal fun reconstruirHijos(e: Expr): List<Expr> = when (e) {
        is Expr.Num, is Expr.Const, is Expr.Sym -> emptyList()
        is Expr.Suma -> e.terminos
        is Expr.Prod -> e.factores
        is Expr.Pot -> listOf(e.base, e.exp)
        is Expr.Fun -> e.args
    }

    /** Desarrolla productos de sumas y potencias enteras positivas de sumas (hasta exponente 64), sin entrar en los argumentos de las funciones. */
    fun expandir(e: Expr): Expr = when (e) {
        is Expr.Num, is Expr.Const, is Expr.Sym, is Expr.Fun -> e
        is Expr.Suma -> Expr.suma(e.terminos.map { expandir(it) })
        is Expr.Prod -> e.factores.map { expandir(it) }.fold(Expr.UNO as Expr) { acc, f -> multiplicar(acc, f) }
        is Expr.Pot -> {
            val b = expandir(e.base)
            val n = (e.exp as? Expr.Num)?.v
            if (b is Expr.Suma && n != null && n.esEntero && n.signo > 0 && n.p <= BigInteger.valueOf(64)) {
                var r: Expr = Expr.UNO
                repeat(n.p.toInt()) { r = multiplicar(r, b) }
                r
            } else Expr.pot(b, e.exp)
        }
    }

    private fun multiplicar(a: Expr, b: Expr): Expr {
        val ta = if (a is Expr.Suma) a.terminos else listOf(a)
        val tb = if (b is Expr.Suma) b.terminos else listOf(b)
        if (ta.size == 1 && tb.size == 1) return Expr.prod(a, b)
        return Expr.suma(ta.flatMap { x -> tb.map { y -> expandir(Expr.prod(x, y)) } })
    }
}
