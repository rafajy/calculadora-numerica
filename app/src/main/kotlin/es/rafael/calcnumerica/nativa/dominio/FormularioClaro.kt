package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.plataforma.toDoubleOrNull
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.FormulaCajas
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.PlotScene

/**
 * Fase 30D (usabilidad, U13): la etiqueta de un campo, corta para que no se corte («a», «Tolerancia relativa»), con su explicación debajo
 * («extremo izquierdo», «por ejemplo 1e-8»). Solo se parte una etiqueta larga (más de [LARGA] caracteres) que acaba en un paréntesis bien cerrado
 * con algo delante; las demás quedan igual. TalkBack lee las dos partes.
 */
object EtiquetaCorta {
    /** A partir de esta longitud la etiqueta ya no cabe entera en un campo de media anchura (dos por fila en un móvil de 360 dp). */
    const val LARGA = 18

    /** (lo corto, la explicación) de [etiqueta]; la explicación es `null` si no se parte. */
    fun partir(etiqueta: String): Pair<String, String?> {
        val e = etiqueta.trim()
        if (e.length <= LARGA || !e.endsWith(")")) return e to null
        // el paréntesis que abre el último: el que cierra al final, contando los que hay dentro
        var nivel = 0
        var i = e.length - 1
        while (i >= 0) {
            when (e[i]) {
                ')' -> nivel++
                '(' -> if (--nivel == 0) break
            }
            i--
        }
        if (i <= 1 || e[i - 1] != ' ') return e to null
        val corto = e.substring(0, i - 1).trim()
        val dentro = e.substring(i + 1, e.length - 1).trim()
        return if (corto.isEmpty() || dentro.isEmpty()) e to null else corto to dentro
    }
}

/**
 * Fase 30D (decisión 15): la fórmula en notación matemática que se ve bajo un campo mientras se escribe (si el ajuste «Fórmula en notación
 * matemática» está activado). Solo si aporta algo sobre lo escrito: una fracción, una potencia, una raíz, un subíndice, un valor absoluto, una
 * matriz o una letra griega. Un número, un nombre, una lista o algo que no se puede leer no la muestran.
 */
object FormulaCampo {
    /** Más largo que esto es una tabla o una lista pegada: no se dibuja. */
    private const val MAX_CARACTERES = 160

    /** Las cajas de la fórmula de [texto], o `null` si no se muestra. */
    fun caja(texto: String): FormulaCajas.Caja? {
        // un número suelto, aunque lleve exponente («1e-10» se vería 1×10⁻¹⁰): ya se lee bien escrito (y la tolerancia dice su sentido)
        if (texto.isBlank() || texto.length > MAX_CARACTERES || texto.trim().toDoubleOrNull() != null) return null
        return FormulaCajas.deTexto(texto)?.takeIf { vistosa(it) }
    }

    private fun vistosa(c: FormulaCajas.Caja): Boolean = when (c) {
        is FormulaCajas.Fraccion, is FormulaCajas.Potencia, is FormulaCajas.Raiz, is FormulaCajas.Subindice, is FormulaCajas.Matriz -> true
        is FormulaCajas.Delimitado -> c.abre != "(" || vistosa(c.dentro)
        is FormulaCajas.Fila -> c.hijos.any { vistosa(it) }
        is FormulaCajas.Texto -> c.texto.any { it.code > 0x7F && it.isLetter() } // π, α…: lo escrito era «pi», «alpha»
    }
}

/**
 * Fase 30D (decisión 8): la minigráfica de una función de una variable mientras se escribe, en Integrales (con [a, b]), Derivadas (con el punto)
 * y Optimización en una variable (con [a, b]). La misma ventana y las mismas marcas que la de Raíces ([GraficosRaiz.vistaPrevia]). Los extremos y
 * el punto pueden ser expresiones (`pi/2`); el que no se puede leer no se marca.
 */
object VistaPreviaFuncion {
    /** Lo que dibuja la minigráfica de [funcion] de [variable] (en segundo plano), o `null` si la función no se puede leer. */
    fun preparar(funcion: String, variable: String, a: String?, b: String?, x0: String?, contexto: Contexto): (() -> PlotScene)? {
        if (funcion.isBlank() || variable.isBlank()) return null
        val f = (CompiladorReal.compilar(funcion, listOf(variable.trim()), contexto) as? Analizado.Ok)?.valor ?: return null
        val num = { t: String? -> t?.takeIf { it.isNotBlank() }?.let { numero(it, contexto) } }
        val na = num(a)
        val nb = num(b)
        val nx = num(x0)
        return { GraficosRaiz.vistaPrevia(FuncionEscalar { f.evaluar(it) }, na, nb, nx) }
    }

    /** Un número escrito como expresión (`2`, `pi/2`); `null` si no es un real finito. */
    private fun numero(texto: String, contexto: Contexto): Double? {
        val r = (CompiladorReal.compilar(texto, emptyList(), contexto) as? Analizado.Ok)?.valor ?: return null
        return r.evaluar(DoubleArray(0)).takeIf { it.isFinite() }
    }
}
