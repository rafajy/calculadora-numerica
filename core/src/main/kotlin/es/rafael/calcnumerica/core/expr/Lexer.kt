package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble

internal enum class T {
    NUMERO, IDENT, MAS, MENOS, POR, DIV, POT, FACT, PORC, LPAR, RPAR, LCOR, RCOR, COMA, PUNTOCOMA, IGUAL, UNIDAD, FLECHA, MASMENOS,
    // fase 21A: comparaciones
    MENOR, MENOR_IGUAL, MAYOR, MAYOR_IGUAL, IGUAL_IGUAL, DISTINTO,
    // fase 25A: operadores elemento a elemento (.*  ./  .^) y rangos (:)
    EPOR, EDIV, EPOT, DOSPUNTOS,
    FIN,
}

/**
 * @property espacioAntes había espacio en blanco justo antes: distingue `x[1]` (índice) de `x [1]`.
 */
internal class Token(val tipo: T, val texto: String, val pos: Int, val espacioAntes: Boolean, val valor: Double = 0.0) {
    val fin: Int get() = pos + texto.length
}

/**
 * Analizador léxico. El separador decimal es el punto (la coma separa argumentos). Acepta los
 * símbolos del teclado propio (π × ÷ − ·) como sinónimos de pi * / - *.
 */
internal object Lexer {
    fun tokenizar(texto: String): List<Token> {
        val tokens = ArrayList<Token>()
        var i = 0
        var espacio = false
        val n = texto.length
        while (i < n) {
            val c = texto[i]
            if (java.lang.Character.isWhitespace(c)) {
                espacio = true
                i++
                continue
            }
            val inicio = i
            when {
                c in '0'..'9' || (c == '.' && i + 1 < n && texto[i + 1] in '0'..'9') -> {
                    i = numero(texto, i)
                    // el «−» del teclado propio vale como «-» en el exponente (1e−1); el texto se normaliza para toDouble/BigDecimal
                    val t = texto.substring(inicio, i).replace('−', '-').replace('–', '-')
                    tokens.add(Token(T.NUMERO, t, inicio, espacio, valorNumero(t, inicio)))
                }
                // una unidad entre llaves (fase 17H): el texto de dentro, sin las llaves; la posición es la de «{»
                c == '{' -> {
                    val cierre = texto.indexOf('}', i + 1)
                    if (cierre < 0) errorSintaxis(inicio, "la llave abierta en el carácter ${inicio + 1} no se cierra")
                    if (texto.indexOf('{', i + 1).let { it in 0 until cierre }) errorSintaxis(texto.indexOf('{', i + 1), "no se pueden anidar llaves")
                    i = cierre + 1
                    tokens.add(Token(T.UNIDAD, texto.substring(inicio + 1, cierre), inicio, espacio))
                }
                c == '}' -> errorSintaxis(inicio, "llave «}» sin abrir")
                // conversión: → o ->
                c == '→' || (c == '-' && i + 1 < n && texto[i + 1] == '>') -> {
                    i += if (c == '→') 1 else 2
                    tokens.add(Token(T.FLECHA, texto.substring(inicio, i), inicio, espacio))
                }
                // fase 19G: un valor con incertidumbre, 9.81±0.02 o 9.81+/-0.02 («+-» ya era 1 + (−2) desde la fase 1A); con las teclas de la
                // app, + ÷ − (sin la tecla ⇧, que es la que tiene ±)
                c == '±' || (c == '+' && i + 2 < n && texto[i + 1] in "/÷∕" && texto[i + 2] in "-−–") -> {
                    i += if (c == '±') 1 else 3
                    tokens.add(Token(T.MASMENOS, texto.substring(inicio, i), inicio, espacio))
                }
                // fase 21A: comparaciones (<, <=, >, >=, ==, != y los símbolos ≤ ≥ ≠); «!» seguido de «==» es el factorial: 5!==120
                c == '<' || c == '>' || c == '≤' || c == '≥' || c == '≠' || (c == '=' && i + 1 < n && texto[i + 1] == '=') ||
                    (c == '!' && i + 1 < n && texto[i + 1] == '=' && !(i + 2 < n && texto[i + 2] == '=')) -> {
                    val doble = i + 1 < n && texto[i + 1] == '=' && c in "<>=!"
                    if (c == '!' && tokens.lastOrNull()?.let { it.tipo == T.NUMERO && !espacio } == true) {
                        val num = tokens.last().texto
                        errorSintaxis(inicio, "«$num!=» es ambiguo: para el factorial escribe «$num! == …» y para «distinto de», «$num != …» o «$num ≠ …»")
                    }
                    val tipo = when (c) {
                        '<' -> if (doble) T.MENOR_IGUAL else T.MENOR
                        '>' -> if (doble) T.MAYOR_IGUAL else T.MAYOR
                        '≤' -> T.MENOR_IGUAL
                        '≥' -> T.MAYOR_IGUAL
                        '≠', '!' -> T.DISTINTO
                        else -> T.IGUAL_IGUAL
                    }
                    i += if (doble) 2 else 1
                    tokens.add(Token(tipo, texto.substring(inicio, i), inicio, espacio))
                }
                // fase 25A: «.*», «./» y «.^» (elemento a elemento); un número como «2.» ya se ha leído antes
                c == '.' && i + 1 < n && texto[i + 1] in "*×/÷^" -> {
                    val tipo = when (texto[i + 1]) { '*', '×' -> T.EPOR; '/', '÷' -> T.EDIV; else -> T.EPOT }
                    i += 2
                    tokens.add(Token(tipo, texto.substring(inicio, i), inicio, espacio))
                }
                c == ':' -> {
                    if (i + 1 < n && texto[i + 1] == '=') errorSintaxis(inicio, "carácter no reconocido «:=» (para asignar usa «=»)")
                    i++
                    tokens.add(Token(T.DOSPUNTOS, ":", inicio, espacio))
                }
                c.isLetter() || c == '_' -> {
                    i++
                    while (i < n && (texto[i].isLetterOrDigit() || texto[i] == '_')) i++
                    tokens.add(Token(T.IDENT, texto.substring(inicio, i), inicio, espacio))
                }
                else -> {
                    val tipo = when (c) {
                        '+' -> T.MAS
                        '-', '−', '–' -> T.MENOS
                        '*', '×', '·', '⋅' -> T.POR
                        '/', '÷', '∕' -> T.DIV
                        '^' -> T.POT
                        '!' -> T.FACT
                        '%' -> T.PORC
                        '(' -> T.LPAR
                        ')' -> T.RPAR
                        '[' -> T.LCOR
                        ']' -> T.RCOR
                        ',' -> T.COMA
                        ';' -> T.PUNTOCOMA
                        '=' -> T.IGUAL
                        else -> errorSintaxis(inicio, "carácter no reconocido «$c»")
                    }
                    i++
                    tokens.add(Token(tipo, c.toString(), inicio, espacio))
                }
            }
            espacio = false
        }
        tokens.add(Token(T.FIN, "", n, espacio))
        return tokens
    }

    /** Devuelve el índice siguiente al número que empieza en [inicio]: `12`, `1.5`, `.5`, `5.`, `1e3`, `2E-5` (y `1e−1` con el menos del teclado). */
    private fun numero(t: String, inicio: Int): Int {
        var i = inicio
        val n = t.length
        while (i < n && t[i] in '0'..'9') i++
        if (i < n && t[i] == '.') {
            i++
            while (i < n && t[i] in '0'..'9') i++
        }
        // exponente: e|E [+-] cifras (si no hay cifras, la «e» no es parte del número: 2e es 2·e)
        if (i < n && (t[i] == 'e' || t[i] == 'E')) {
            var j = i + 1
            if (j < n && (t[j] == '+' || t[j] == '-' || t[j] == '−' || t[j] == '–')) j++
            if (j < n && t[j] in '0'..'9') {
                while (j < n && t[j] in '0'..'9') j++
                i = j
            }
        }
        if (i < n && t[i] == '.') errorSintaxis(inicio, "número mal formado (demasiados puntos decimales)")
        return i
    }

    private fun valorNumero(t: String, pos: Int): Double {
        val v = t.toDouble()
        val mantisaNoNula = t.takeWhile { it != 'e' && it != 'E' }.any { it in '1'..'9' }
        if (v.isInfinite() || (v == 0.0 && mantisaNoNula)) {
            errorSintaxis(pos, "el número «$t» está fuera del rango representable")
        }
        return v
    }
}
