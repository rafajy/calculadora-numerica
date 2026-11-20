package es.rafael.calcnumerica.core.expr

/**
 * Fase 25I (PH06): una expresión del lenguaje escrita en **LaTeX** recorriendo su árbol: fracciones con `\frac`, potencias con llaves, raíces,
 * valor absoluto, logaritmos con base, combinatorios, matrices con `pmatrix` y paréntesis solo donde la precedencia los exige.
 */
object LatexExpresion {
    private const val SUMA = 1
    private const val PRODUCTO = 2
    private const val UNARIO = 3
    private const val POTENCIA = 4
    private const val ATOMO = 5

    private val GRIEGAS = setOf("alpha", "beta", "gamma", "delta", "epsilon", "zeta", "eta", "theta", "iota", "kappa", "lambda", "mu", "nu", "xi", "pi", "rho", "sigma", "tau", "phi", "chi", "psi", "omega")
    private val FUNCIONES = mapOf(
        "sin" to "\\sin", "cos" to "\\cos", "tan" to "\\tan", "sec" to "\\sec", "csc" to "\\csc", "cot" to "\\cot", "asin" to "\\arcsin", "acos" to "\\arccos",
        "atan" to "\\arctan", "sinh" to "\\sinh", "cosh" to "\\cosh", "tanh" to "\\tanh", "ln" to "\\ln", "exp" to "\\exp", "det" to "\\det", "max" to "\\max", "min" to "\\min",
    )

    /** El LaTeX de [fuente] (una sola expresión), o null si no se puede leer. */
    fun deTexto(fuente: String): String? {
        val p = Parser.parsear(fuente) as? Parseo.Ok ?: return null
        val s = p.sentencias.singleOrNull() ?: return null
        return when (s) {
            is SentenciaExpresion -> latex(s.nodo).first
            else -> null
        }
    }

    private fun numero(t: String) = t.replace(".", "{,}").replace(Regex("[eE]([+−-]?\\d+)$")) { " \\times 10^{${it.groupValues[1].replace("−", "-").removePrefix("+")}}" }

    private fun nombre(n: String): String = when {
        n in GRIEGAS -> "\\$n"
        n == "Ans" -> "\\mathrm{Ans}"
        '_' in n -> nombre(n.substringBefore('_')) + "_{" + n.substringAfter('_') + "}"
        n.length == 1 -> n
        else -> "\\mathrm{$n}"
    }

    private fun par(t: Pair<String, Int>, minimo: Int) = if (t.second < minimo) "(${t.first})" else t.first

    /** (texto, precedencia del nodo). */
    private fun latex(n: Nodo): Pair<String, Int> = when (n) {
        is Numero -> numero(n.texto) to (if (n.texto.contains('e') || n.texto.contains('E')) PRODUCTO else ATOMO)
        is Identificador -> nombre(n.nombre) to ATOMO
        is Unario -> {
            val o = latex(n.operando)
            (if (n.op == OpUnario.NEG) "-" else "+") + par(o, UNARIO) to UNARIO
        }
        is Binario -> {
            val l = latex(n.izq); val r = latex(n.der)
            when (n.op) {
                OpBinario.SUMA -> "${l.first} + ${par(r, SUMA)}" to SUMA
                OpBinario.RESTA -> "${l.first} - ${par(r, SUMA + 1)}" to SUMA
                OpBinario.MULT -> (if (n.implicita) par(l, PRODUCTO) + par(r, PRODUCTO + 1) else "${par(l, PRODUCTO)} ${if (n.elemento) "\\odot" else "\\cdot"} ${par(r, PRODUCTO + 1)}") to PRODUCTO
                OpBinario.DIV -> (if (n.elemento) "${par(l, PRODUCTO)} \\oslash ${par(r, PRODUCTO + 1)}" else "\\frac{${l.first}}{${r.first}}") to (if (n.elemento) PRODUCTO else ATOMO)
                OpBinario.POT -> "${par(l, ATOMO)}^{${r.first}}" to POTENCIA
            }
        }
        is Postfijo -> par(latex(n.operando), ATOMO) + (if (n.op == OpPostfijo.FACTORIAL) "!" else "\\%") to ATOMO
        is Llamada -> llamada(n) to ATOMO
        is LiteralLista -> {
            val filas: List<List<Nodo>> = if (!n.conFilas && n.filas.size == 1 && n.filas[0].isNotEmpty() && n.filas[0].all { it is LiteralLista }) n.filas[0].map { (it as LiteralLista).filas.flatten() } else n.filas
            "\\begin{pmatrix}" + filas.joinToString("\\\\ ") { f -> f.joinToString(" & ") { latex(it).first } } + "\\end{pmatrix}" to ATOMO
        }
        is Indexado -> par(latex(n.base), ATOMO) + "_{" + n.indices.joinToString(",") { latex(it).first } + "}" to ATOMO
        is ConUnidad -> (n.operando?.let { latex(it).first + "\\," } ?: "") + "\\mathrm{" + n.unidad + "}" to PRODUCTO
        is Conversion -> latex(n.operando).first + " \\to \\mathrm{" + n.unidad + "}" to SUMA
        is Comparacion -> latex(n.izq).first + " " + mapOf(OpComparacion.MENOR to "<", OpComparacion.MENOR_IGUAL to "\\le", OpComparacion.MAYOR to ">", OpComparacion.MAYOR_IGUAL to "\\ge", OpComparacion.IGUAL to "=", OpComparacion.DISTINTO to "\\ne")[n.op] + " " + latex(n.der).first to 0
        is Logico -> latex(n.izq).first + (if (n.op == OpLogico.Y) " \\land " else " \\lor ") + latex(n.der).first to 0
        is Negacion -> "\\lnot " + par(latex(n.operando), ATOMO) to UNARIO
        is ConIncertidumbre -> latex(n.valor).first + " \\pm " + latex(n.incertidumbre).first to SUMA
    }

    private fun llamada(n: Llamada): String {
        val a = n.args.map { latex(it) }
        fun arg(i: Int) = a[i].first
        return when {
            n.nombre == "sqrt" && a.size == 1 -> "\\sqrt{${arg(0)}}"
            n.nombre == "root" && a.size == 2 -> "\\sqrt[${arg(1)}]{${arg(0)}}"
            n.nombre == "cbrt" && a.size == 1 -> "\\sqrt[3]{${arg(0)}}"
            n.nombre == "abs" && a.size == 1 -> "\\left|${arg(0)}\\right|"
            n.nombre == "exp" && a.size == 1 -> "e^{${arg(0)}}"
            n.nombre == "log" && a.size == 2 -> "\\log_{${arg(1)}}(${arg(0)})"
            n.nombre == "log" && a.size == 1 -> "\\log(${arg(0)})"
            n.nombre == "log2" && a.size == 1 -> "\\log_{2}(${arg(0)})"
            n.nombre == "nCr" && a.size == 2 -> "\\binom{${arg(0)}}{${arg(1)}}"
            n.nombre == "fact" && a.size == 1 -> par(a[0], ATOMO) + "!"
            n.nombre == "floor" && a.size == 1 -> "\\lfloor ${arg(0)} \\rfloor"
            n.nombre == "ceil" && a.size == 1 -> "\\lceil ${arg(0)} \\rceil"
            n.nombre in FUNCIONES -> FUNCIONES[n.nombre] + "(" + a.joinToString(", ") { it.first } + ")"
            else -> (if (n.nombre.length == 1) n.nombre else "\\operatorname{${n.nombre.replace("_", "\\_")}}") + "(" + a.joinToString(", ") { it.first } + ")"
        }
    }
}
