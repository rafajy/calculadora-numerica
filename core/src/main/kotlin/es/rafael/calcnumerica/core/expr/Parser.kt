package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ErrorNumerico

sealed interface Parseo {
    class Ok(val sentencias: List<Sentencia>) : Parseo
    class Error(val error: ErrorNumerico.ExpresionInvalida) : Parseo
}

/**
 * Analizador sintáctico por descenso recursivo. No consulta ningún contexto: el mismo texto da siempre
 * el mismo árbol (si `x(2)` es una llamada o un producto lo decide la evaluación, según qué sea `x`).
 *
 * Precedencia, de menor a mayor (todas asociativas por la izquierda salvo `^`):
 * ```
 * or  and  not             lógica (fase 21A), con cortocircuito
 * < <= > >= == !=          comparación, sin encadenar (a < b < c es un error)
 * → {unidad}               conversión
 * ±                        incertidumbre
 * + -                     binarios
 * * /  y producto implícito   (2x, 2(3), (a)(b), 3sin(x); `1/2x` es (1/2)·x)
 * + -                     signo prefijo   (-2^2 = -(2^2))
 * ^                       asociativo por la derecha, admite signo en el exponente (2^3^2 = 2^9, 2^-1)
 * ! %                     postfijos, más fuertes que ^ (2^3! = 2^6)   y   [i, j]  índices
 * ```
 * Referencia: descenso recursivo clásico (Aho, Lam, Sethi, Ullman, *Compiladores*, 2.ª ed., §2.4 y §4.4).
 *
 * Límites (contra entradas patológicas): 10 000 caracteres y 200 niveles de anidación.
 */
object Parser {
    const val MAX_LONGITUD = 10_000
    const val MAX_PROFUNDIDAD = 200

    fun parsear(texto: String): Parseo = try {
        Parseo.Ok(Analizador(texto).sentencias())
    } catch (e: ErrorSintaxis) {
        Parseo.Error(e.error)
    }
}

private class Analizador(private val texto: String) {
    private lateinit var tokens: List<Token>
    private var i = 0
    private var profundidad = 0

    private val actual: Token get() = tokens[i]

    private fun avanzar(): Token = tokens[i++]

    private fun entrar(t: Token) {
        if (++profundidad > Parser.MAX_PROFUNDIDAD) {
            errorSintaxis(t.pos, "la expresión está demasiado anidada (máximo ${Parser.MAX_PROFUNDIDAD} niveles)")
        }
    }

    private fun salir() {
        profundidad--
    }

    private fun descripcion(t: Token) = if (t.tipo == T.FIN) "el final de la expresión" else "«${t.texto}»"

    private fun inesperado(t: Token): Nothing =
        if (t.tipo == T.FIN) errorSintaxis(t.pos, "se esperaba un operando al final de la expresión")
        else errorSintaxis(t.pos, "no se esperaba ${descripcion(t)}")

    fun sentencias(): List<Sentencia> {
        if (texto.length > Parser.MAX_LONGITUD) {
            errorSintaxis(Parser.MAX_LONGITUD, "la expresión es demasiado larga (máximo ${Parser.MAX_LONGITUD} caracteres)")
        }
        tokens = Lexer.tokenizar(texto)
        if (tokens.size == 1) errorSintaxis(texto.length, "la expresión está vacía")
        val lista = ArrayList<Sentencia>()
        while (true) {
            lista.add(sentencia())
            when (actual.tipo) {
                T.PUNTOCOMA -> {
                    avanzar()
                    if (actual.tipo == T.FIN) break // un punto y coma final es válido
                }
                T.FIN -> break
                T.IGUAL -> errorSintaxis(
                    actual.pos,
                    "no se esperaba «=»: solo se puede asignar a un nombre (a = …) o definir una función (f(x) = …)",
                )
                else -> inesperado(actual)
            }
        }
        return lista
    }

    // ---------- sentencias ----------

    private fun sentencia(): Sentencia {
        val ini = actual
        if (ini.tipo == T.IDENT) {
            if (tokens[i + 1].tipo == T.LPAR) {
                val cierre = cierreDe(i + 1)
                if (cierre != -1 && tokens[cierre + 1].tipo == T.IGUAL) return definicionFuncion()
            }
            if (tokens[i + 1].tipo == T.IGUAL) {
                avanzar() // nombre
                avanzar() // =
                val (nodo, fuente) = expresionConFuente()
                return SentenciaAsignacion(ini.pos, nombreDe(ini), ini.pos, nodo, fuente)
            }
        }
        return SentenciaExpresion(ini.pos, expresion())
    }

    /** Índice del `)` que cierra el `(` de la posición [abre], o -1 si no se cierra. */
    private fun cierreDe(abre: Int): Int {
        var nivel = 0
        for (k in abre until tokens.size) {
            when (tokens[k].tipo) {
                T.LPAR -> nivel++
                T.RPAR -> if (--nivel == 0) return k
                T.FIN -> return -1
                else -> Unit
            }
        }
        return -1
    }

    private fun definicionFuncion(): Sentencia {
        val nombre = avanzar()
        avanzar() // (
        val parametros = ArrayList<String>()
        val posiciones = ArrayList<Int>()
        if (actual.tipo != T.RPAR) {
            while (true) {
                val p = actual
                if (p.tipo != T.IDENT) errorSintaxis(p.pos, "los parámetros de una función deben ser nombres (f(x, y) = …)")
                avanzar()
                val nombreParam = nombreDe(p)
                if (nombreParam in parametros) errorSintaxis(p.pos, "parámetro repetido «$nombreParam»")
                parametros.add(nombreParam)
                posiciones.add(p.pos)
                if (actual.tipo == T.COMA) {
                    avanzar()
                    continue
                }
                break
            }
        }
        if (actual.tipo != T.RPAR) errorSintaxis(actual.pos, "se esperaba «,» o «)» en la lista de parámetros")
        avanzar() // )
        avanzar() // =
        val (cuerpo, fuente) = expresionConFuente()
        return SentenciaFuncion(nombre.pos, nombreDe(nombre), nombre.pos, parametros, posiciones, cuerpo, fuente)
    }

    /** Analiza una expresión y devuelve también el texto exacto que la forma. */
    private fun expresionConFuente(): Pair<Nodo, String> {
        val primero = actual
        val nodo = expresion()
        val ultimo = tokens[i - 1]
        return nodo to texto.substring(primero.pos, ultimo.fin)
    }

    private fun nombreDe(t: Token): String = if (t.texto == "π") "pi" else t.texto

    // ---------- expresiones ----------

    // ---------- lógica (fase 21A): or < and < not < comparación < lo aritmético ----------
    // Los niveles entre `expresion` y `suma` van en línea (`inline`): cada paréntesis anidado recorre toda la cadena de niveles, y con un
    // marco por nivel 200 paréntesis no cabían en el MB de pila de ART (PilaMinimaTest, CoreEnDispositivoTest). Así son 7 marcos por nivel.

    private fun esPalabra(palabra: String): Boolean = actual.tipo == T.IDENT && actual.texto == palabra

    /** expresión := y (or y)* */
    private fun expresion(): Nodo {
        var n = logicaY()
        while (esPalabra("or")) {
            val op = avanzar()
            n = Logico(op.pos, OpLogico.O, n, logicaY())
        }
        return n
    }

    /** y := negación (and negación)* */
    @Suppress("NOTHING_TO_INLINE")
    private inline fun logicaY(): Nodo {
        var n = negacion()
        while (esPalabra("and")) {
            val op = avanzar()
            n = Logico(op.pos, OpLogico.Y, n, negacion())
        }
        return n
    }

    /** negación := not negación | comparación  (`not x < 1` es not (x < 1), como en Python); con un bucle, sin recursión. */
    @Suppress("NOTHING_TO_INLINE")
    private inline fun negacion(): Nodo {
        var nots: ArrayList<Token>? = null
        while (esPalabra("not")) {
            val t = avanzar()
            entrar(t)
            (nots ?: ArrayList<Token>().also { nots = it }).add(t)
        }
        var n = comparacion()
        nots?.let { lista ->
            for (k in lista.indices.reversed()) {
                n = Negacion(lista[k].pos, n)
                salir()
            }
        }
        return n
    }

    private fun opComparacion(t: Token): OpComparacion? = when (t.tipo) {
        T.MENOR -> OpComparacion.MENOR
        T.MENOR_IGUAL -> OpComparacion.MENOR_IGUAL
        T.MAYOR -> OpComparacion.MAYOR
        T.MAYOR_IGUAL -> OpComparacion.MAYOR_IGUAL
        T.IGUAL_IGUAL -> OpComparacion.IGUAL
        T.DISTINTO -> OpComparacion.DISTINTO
        else -> null
    }

    /** comparación := aritmética [op aritmética]; `a < b < c` es un error con la forma correcta (en matemáticas se lee distinto que en algunos lenguajes). */
    @Suppress("NOTHING_TO_INLINE")
    private inline fun comparacion(): Nodo {
        val izq = rango()
        val op = opComparacion(actual) ?: return izq
        val t = avanzar()
        val der = rango()
        if (opComparacion(actual) != null) {
            errorSintaxis(actual.pos, "no se pueden encadenar comparaciones: escribe a ${t.texto} b and b ${actual.texto} c")
        }
        return Comparacion(t.pos, op, izq, der)
    }

    /**
     * rango := aritmética [: aritmética [: aritmética]] (fase 25A): `a:b` es range(a, b) y `a:h:b`, range(a, b, h); tiene menos prioridad que la
     * suma, así que `1:n+1` es 1:(n+1).
     */
    private fun rango(): Nodo {
        val a = aritmetica()
        if (actual.tipo != T.DOSPUNTOS) return a
        val dp = avanzar()
        val b = aritmetica()
        if (actual.tipo != T.DOSPUNTOS) return Llamada(dp.pos, "range", listOf(a, b))
        avanzar()
        val c = aritmetica()
        if (actual.tipo == T.DOSPUNTOS) errorSintaxis(actual.pos, "un rango es a:b o a:paso:b")
        return Llamada(dp.pos, "range", listOf(a, c, b))
    }

    /** aritmética := suma [(→ | -> | en) {unidad}]* (la conversión es lo último que se hace: 3{km}+2{m} → {m}) */
    @Suppress("NOTHING_TO_INLINE")
    private inline fun aritmetica(): Nodo {
        var n = incierto()
        while (actual.tipo == T.FLECHA || esEn()) {
            val flecha = avanzar()
            val u = actual
            if (u.tipo != T.UNIDAD) errorSintaxis(u.pos, "después de «${flecha.texto}» va la unidad entre llaves, como {m/s}")
            avanzar()
            n = Conversion(flecha.pos, n, u.texto, flecha.texto)
        }
        return n
    }

    /**
     * incierto := suma [± suma] (fase 19G): el ± es lo último antes de la conversión, así que `2*3 ± 0.1` es 6 ± 0,1 y una unidad va entre
     * paréntesis con el valor: `(9.81±0.02){m/s^2}`, o en cada lado: `9.81{m/s^2} ± 0.02{m/s^2}`.
     */
    @Suppress("NOTHING_TO_INLINE")
    private inline fun incierto(): Nodo {
        val valor = suma()
        if (actual.tipo != T.MASMENOS) return valor
        val op = avanzar()
        val u = suma()
        if (actual.tipo == T.MASMENOS) errorSintaxis(actual.pos, "un valor solo lleva un «±»: para sumar dos con incertidumbre usa paréntesis, (a±u) + (b±v)")
        return ConIncertidumbre(op.pos, valor, u)
    }

    /** «en» seguido de una unidad entre llaves es una conversión (si no, «en» es un nombre como cualquier otro). */
    private fun esEn(): Boolean = actual.tipo == T.IDENT && actual.texto == "en" && tokens[i + 1].tipo == T.UNIDAD

    private fun suma(): Nodo {
        var izq = producto()
        while (actual.tipo == T.MAS || actual.tipo == T.MENOS) {
            val op = avanzar()
            val der = producto()
            izq = Binario(op.pos, if (op.tipo == T.MAS) OpBinario.SUMA else OpBinario.RESTA, izq, der)
        }
        return izq
    }

    private fun producto(): Nodo {
        var izq = unario()
        while (true) {
            val t = actual
            when {
                t.tipo == T.POR || t.tipo == T.DIV -> {
                    avanzar()
                    val der = unario()
                    izq = Binario(t.pos, if (t.tipo == T.POR) OpBinario.MULT else OpBinario.DIV, izq, der)
                }
                t.tipo == T.EPOR || t.tipo == T.EDIV -> {
                    avanzar()
                    val der = unario()
                    izq = Binario(t.pos, if (t.tipo == T.EPOR) OpBinario.MULT else OpBinario.DIV, izq, der, elemento = true)
                }
                esEn() -> return izq
                // and, or y not son palabras del lenguaje (fase 21A): no son un factor de un producto implícito
                esPalabra("and") || esPalabra("or") || esPalabra("not") -> return izq
                // producto implícito: lo que sigue empieza un nombre o un paréntesis
                t.tipo == T.IDENT || t.tipo == T.LPAR -> {
                    val der = unario()
                    izq = Binario(t.pos, OpBinario.MULT, izq, der, implicita = true)
                }
                t.tipo == T.NUMERO || t.tipo == T.LCOR ->
                    errorSintaxis(t.pos, "falta un operador antes de «${t.texto}» (para multiplicar usa *)")
                else -> return izq
            }
        }
    }

    private fun unario(): Nodo {
        val t = actual
        if (t.tipo == T.MAS || t.tipo == T.MENOS) {
            avanzar()
            entrar(t)
            try {
                return Unario(t.pos, if (t.tipo == T.MAS) OpUnario.POS else OpUnario.NEG, unario())
            } finally {
                salir()
            }
        }
        return potencia()
    }

    private fun potencia(): Nodo {
        val base = postfijo()
        if (actual.tipo == T.POT || actual.tipo == T.EPOT) {
            val op = avanzar()
            entrar(op)
            try {
                return Binario(op.pos, OpBinario.POT, base, unario(), elemento = op.tipo == T.EPOT)
            } finally {
                salir()
            }
        }
        return base
    }

    private fun postfijo(): Nodo {
        var n = primario()
        while (true) {
            val t = actual
            n = when {
                t.tipo == T.FACT -> { avanzar(); Postfijo(t.pos, OpPostfijo.FACTORIAL, n) }
                t.tipo == T.PORC -> { avanzar(); Postfijo(t.pos, OpPostfijo.PORCENTAJE, n) }
                t.tipo == T.LCOR && !t.espacioAntes && puedeIndexar() -> indexado(n)
                t.tipo == T.UNIDAD -> { avanzar(); ConUnidad(t.pos, n, t.texto) }
                else -> return n
            }
        }
    }

    /** Un índice solo cuelga de un nombre, de un paréntesis o de otro índice/literal, no de un número. */
    private fun puedeIndexar(): Boolean = tokens[i - 1].tipo.let { it == T.IDENT || it == T.RPAR || it == T.RCOR }

    private fun indexado(base: Nodo): Nodo {
        val abre = avanzar()
        entrar(abre)
        val indices = ArrayList<Nodo>()
        while (true) {
            indices.add(expresion())
            if (actual.tipo == T.COMA) {
                avanzar()
                continue
            }
            break
        }
        cerrar(T.RCOR, abre, "el corchete abierto")
        salir()
        return Indexado(abre.pos, base, indices)
    }

    private fun primario(): Nodo {
        val t = actual
        return when (t.tipo) {
            T.NUMERO -> { avanzar(); Numero(t.pos, t.valor, t.texto) }
            T.IDENT -> {
                if (t.texto == "and" || t.texto == "or") errorSintaxis(t.pos, "falta una condición antes de «${t.texto}»")
                if (t.texto == "not") errorSintaxis(t.pos, "«not» va delante de una condición completa; escribe la condición entre paréntesis: (not x > 1)")
                avanzar()
                if (actual.tipo == T.LPAR) llamada(t) else Identificador(t.pos, nombreDe(t))
            }
            T.LPAR -> {
                avanzar()
                entrar(t)
                val dentro = expresion()
                cerrar(T.RPAR, t, "el paréntesis abierto")
                salir()
                dentro
            }
            T.LCOR -> literal()
            T.UNIDAD -> { avanzar(); ConUnidad(t.pos, null, t.texto) }
            else -> inesperado(t)
        }
    }

    /** Exige el cierre [tipo] del par abierto en [abre]; si falta porque se acabó el texto, lo dice. */
    private fun cerrar(tipo: T, abre: Token, queAbre: String) {
        if (actual.tipo == tipo) {
            avanzar()
        } else if (actual.tipo == T.FIN) {
            errorSintaxis(abre.pos, "$queAbre en el carácter ${abre.pos + 1} no se cierra")
        } else {
            errorSintaxis(actual.pos, "no se esperaba ${descripcion(actual)}")
        }
    }

    private fun llamada(nombre: Token): Nodo {
        val abre = avanzar() // (
        entrar(abre)
        val args = ArrayList<Nodo>()
        if (actual.tipo != T.RPAR) {
            while (true) {
                args.add(expresion())
                if (actual.tipo == T.COMA) {
                    avanzar()
                    continue
                }
                break
            }
        }
        cerrar(T.RPAR, abre, "el paréntesis abierto")
        salir()
        return Llamada(nombre.pos, nombreDe(nombre), args)
    }

    private fun literal(): Nodo {
        val abre = avanzar() // [
        entrar(abre)
        val filas = ArrayList<List<Nodo>>()
        val inicios = ArrayList<Int>()
        var fila = ArrayList<Nodo>()
        inicios.add(actual.pos)
        var conFilas = false
        while (true) {
            fila.add(expresion())
            when (actual.tipo) {
                T.COMA -> avanzar()
                T.PUNTOCOMA -> {
                    avanzar()
                    filas.add(fila)
                    fila = ArrayList()
                    inicios.add(actual.pos)
                    conFilas = true
                }
                else -> break
            }
        }
        filas.add(fila)
        cerrar(T.RCOR, abre, "el corchete abierto")
        salir()
        for (k in 1 until filas.size) {
            if (filas[k].size != filas[0].size) {
                errorSintaxis(inicios[k], "todas las filas deben tener el mismo número de elementos")
            }
        }
        return LiteralLista(abre.pos, filas, conFilas)
    }
}
