package es.rafael.calcnumerica.core.expr

import java.lang.StackOverflowError

/**
 * Fase 30A (usabilidad, decisión 15): una expresión del lenguaje en **notación matemática**, como cajas que la app dibuja encima del campo donde se
 * escribe: fracciones apiladas, potencias, raíces con su barra, valor absoluto, subíndices, griegas, π y · (×10ⁿ en los números con exponente).
 * Recorre el árbol del [Parser] con la misma precedencia que [LatexExpresion]: los paréntesis, solo donde hacen falta. Lo que se edita sigue
 * siendo el texto; esto solo se ve.
 */
object FormulaCajas {
    /** Una caja de la fórmula. */
    sealed interface Caja {
        /** La caja en una línea, para las pruebas: `frac(a,b)`, `pot(x,2)`, `raiz(x)`, `sub(x,1)`, `(…)`, `|…|`. */
        fun describir(): String
    }

    enum class TipoTexto { NUMERO, VARIABLE, FUNCION, OPERADOR, SIMBOLO }

    data class Texto(val texto: String, val tipo: TipoTexto) : Caja {
        override fun describir() = if (tipo == TipoTexto.OPERADOR) " $texto " else texto
    }

    data class Fila(val hijos: List<Caja>) : Caja {
        override fun describir() = hijos.joinToString("") { it.describir() }
    }

    data class Fraccion(val num: Caja, val den: Caja) : Caja {
        override fun describir() = "frac(${num.describir()},${den.describir()})"
    }

    data class Potencia(val base: Caja, val exp: Caja) : Caja {
        override fun describir() = "pot(${base.describir()},${exp.describir()})"
    }

    data class Subindice(val base: Caja, val sub: Caja) : Caja {
        override fun describir() = "sub(${base.describir()},${sub.describir()})"
    }

    data class Raiz(val dentro: Caja, val indice: Caja? = null) : Caja {
        override fun describir() = "raiz" + (indice?.let { "[${it.describir()}]" } ?: "") + "(${dentro.describir()})"
    }

    data class Delimitado(val dentro: Caja, val abre: String = "(", val cierra: String = ")") : Caja {
        override fun describir() = abre + dentro.describir() + cierra
    }

    data class Matriz(val filas: List<List<Caja>>) : Caja {
        override fun describir() = filas.joinToString(";", "[", "]") { f -> f.joinToString(",") { it.describir() } }
    }

    private const val SUMA = 1
    private const val PRODUCTO = 2
    private const val UNARIO = 3
    private const val POTENCIA = 4
    private const val ATOMO = 5

    private val GRIEGAS = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε", "zeta" to "ζ", "eta" to "η", "theta" to "θ", "iota" to "ι",
        "kappa" to "κ", "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π", "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "phi" to "φ",
        "chi" to "χ", "psi" to "ψ", "omega" to "ω", "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Sigma" to "Σ", "Phi" to "Φ",
        "Psi" to "Ψ", "Omega" to "Ω",
    )
    private val ARCO = mapOf("asin" to "arcsin", "acos" to "arccos", "atan" to "arctan")

    /** Las cajas de [fuente] (una sola sentencia: expresión, asignación o definición de función), o `null` si no se puede leer. */
    fun deTexto(fuente: String): Caja? {
        if (fuente.isBlank()) return null
        val p = Parser.parsear(fuente) as? Parseo.Ok ?: return null
        val s = p.sentencias.singleOrNull() ?: return null
        return try {
            when (s) {
                is SentenciaExpresion -> caja(s.nodo).first
                is SentenciaAsignacion -> Fila(listOf(nombre(s.nombre), op("="), caja(s.nodo).first))
                is SentenciaFuncion -> Fila(
                    listOf(
                        Fila(listOf(Texto(s.nombre, TipoTexto.FUNCION), Delimitado(separado(s.parametros.map { nombre(it) })))),
                        op("="), caja(s.cuerpo).first,
                    ),
                )
            }
        } catch (_: StackOverflowError) {
            null // un árbol desmesurado (miles de términos anidados): sin fórmula, como si no se pudiera leer
        }
    }

    private fun op(t: String) = Texto(t, TipoTexto.OPERADOR)
    private fun simbolo(t: String) = Texto(t, TipoTexto.SIMBOLO)
    private fun fila(vararg c: Caja) = Fila(c.toList())
    private fun par(c: Pair<Caja, Int>, minimo: Int): Caja = if (c.second < minimo) Delimitado(c.first) else c.first

    private fun separado(cs: List<Caja>): Caja =
        Fila(cs.flatMapIndexed { i, c -> if (i == 0) listOf(c) else listOf(simbolo(", "), c) })

    private fun nombre(n: String): Caja = when {
        n in GRIEGAS -> Texto(GRIEGAS.getValue(n), TipoTexto.VARIABLE)
        '_' in n && n.substringAfter('_').isNotEmpty() -> Subindice(nombre(n.substringBefore('_')), Texto(n.substringAfter('_'), TipoTexto.NUMERO))
        n.length == 1 -> Texto(n, TipoTexto.VARIABLE)
        else -> Texto(n, TipoTexto.FUNCION)
    }

    private fun numero(t: String): Pair<Caja, Int> {
        val m = Regex("^(.*?)[eE]([+−-]?\\d+)$").find(t) ?: return Texto(t, TipoTexto.NUMERO) to ATOMO
        val exp = m.groupValues[2].replace("-", "−").removePrefix("+")
        return fila(Texto(m.groupValues[1], TipoTexto.NUMERO), op("×"), Potencia(Texto("10", TipoTexto.NUMERO), Texto(exp, TipoTexto.NUMERO))) to PRODUCTO
    }

    /** (caja, precedencia del nodo). */
    private fun caja(n: Nodo): Pair<Caja, Int> = when (n) {
        is Numero -> numero(n.texto)
        is Identificador -> nombre(n.nombre) to ATOMO
        is Unario -> fila(simbolo(if (n.op == OpUnario.NEG) "−" else "+"), par(caja(n.operando), UNARIO)) to UNARIO
        is Binario -> {
            val l = caja(n.izq)
            val r = caja(n.der)
            when (n.op) {
                OpBinario.SUMA -> fila(l.first, op("+"), par(r, SUMA)) to SUMA
                OpBinario.RESTA -> fila(l.first, op("−"), par(r, SUMA + 1)) to SUMA
                OpBinario.MULT -> (if (n.implicita) fila(par(l, PRODUCTO), par(r, PRODUCTO + 1)) else fila(par(l, PRODUCTO), op(if (n.elemento) "∘" else "·"), par(r, PRODUCTO + 1))) to PRODUCTO
                OpBinario.DIV -> if (n.elemento) fila(par(l, PRODUCTO), op("⊘"), par(r, PRODUCTO + 1)) to PRODUCTO else Fraccion(l.first, r.first) to ATOMO
                OpBinario.POT -> Potencia(par(l, ATOMO), r.first) to POTENCIA
            }
        }
        is Postfijo -> fila(par(caja(n.operando), ATOMO), simbolo(if (n.op == OpPostfijo.FACTORIAL) "!" else "%")) to ATOMO
        is Llamada -> llamada(n) to ATOMO
        is LiteralLista -> {
            val filas: List<List<Nodo>> = if (!n.conFilas && n.filas.size == 1 && n.filas[0].isNotEmpty() && n.filas[0].all { it is LiteralLista }) n.filas[0].map { (it as LiteralLista).filas.flatten() } else n.filas
            Matriz(filas.map { f -> f.map { caja(it).first } }) to ATOMO
        }
        is Indexado -> Subindice(par(caja(n.base), ATOMO), separado(n.indices.map { caja(it).first })) to ATOMO
        is ConUnidad -> (if (n.operando == null) Texto(n.unidad, TipoTexto.FUNCION) else fila(caja(n.operando).first, simbolo(" "), Texto(n.unidad, TipoTexto.FUNCION))) to PRODUCTO
        is Conversion -> fila(caja(n.operando).first, op("→"), Texto(n.unidad, TipoTexto.FUNCION)) to SUMA
        is Comparacion -> fila(caja(n.izq).first, op(COMPARACIONES.getValue(n.op)), caja(n.der).first) to 0
        is Logico -> fila(caja(n.izq).first, op(if (n.op == OpLogico.Y) "∧" else "∨"), caja(n.der).first) to 0
        is Negacion -> fila(simbolo("¬"), par(caja(n.operando), ATOMO)) to UNARIO
        is ConIncertidumbre -> fila(caja(n.valor).first, op("±"), caja(n.incertidumbre).first) to SUMA
    }

    private val COMPARACIONES = mapOf(
        OpComparacion.MENOR to "<", OpComparacion.MENOR_IGUAL to "≤", OpComparacion.MAYOR to ">", OpComparacion.MAYOR_IGUAL to "≥",
        OpComparacion.IGUAL to "=", OpComparacion.DISTINTO to "≠",
    )

    private fun llamada(n: Llamada): Caja {
        val a = n.args.map { caja(it) }
        fun arg(i: Int) = a[i].first
        fun funcion(nombre: String) = Fila(listOf(Texto(nombre, TipoTexto.FUNCION), Delimitado(separado(a.map { it.first }))))
        return when {
            n.nombre == "sqrt" && a.size == 1 -> Raiz(arg(0))
            n.nombre == "root" && a.size == 2 -> Raiz(arg(0), arg(1))
            n.nombre == "cbrt" && a.size == 1 -> Raiz(arg(0), Texto("3", TipoTexto.NUMERO))
            n.nombre == "abs" && a.size == 1 -> Delimitado(arg(0), "|", "|")
            n.nombre == "exp" && a.size == 1 -> Potencia(Texto("e", TipoTexto.VARIABLE), arg(0))
            n.nombre == "log" && a.size == 2 -> Fila(listOf(Subindice(Texto("log", TipoTexto.FUNCION), arg(1)), Delimitado(arg(0))))
            n.nombre == "log2" && a.size == 1 -> Fila(listOf(Subindice(Texto("log", TipoTexto.FUNCION), Texto("2", TipoTexto.NUMERO)), Delimitado(arg(0))))
            n.nombre == "fact" && a.size == 1 -> fila(par(a[0], ATOMO), simbolo("!"))
            n.nombre == "floor" && a.size == 1 -> Delimitado(arg(0), "⌊", "⌋")
            n.nombre == "ceil" && a.size == 1 -> Delimitado(arg(0), "⌈", "⌉")
            n.nombre in ARCO -> funcion(ARCO.getValue(n.nombre))
            else -> funcion(n.nombre)
        }
    }
}
