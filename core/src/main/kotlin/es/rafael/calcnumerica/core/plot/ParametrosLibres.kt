package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.sincronizado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.ReferenciasExpresion

/**
 * Detección de los parámetros libres de unas expresiones (los que llevarán un deslizador). En `a*sin(b*x)` con la variable `x`, `a` y `b` no están
 * definidos en la sesión: son parámetros. Se compila una y otra vez añadiendo como variable cada nombre que el compilador diga que falta, hasta que
 * compile o aparezca un error que no sea de un nombre libre.
 *
 * No es parámetro: un nombre que se usa como función (`foo(x)`), uno con sugerencia de producto (`xy` → ¿`x*y`?: casi seguro un descuido), ni uno
 * reservado (`pi`, `e`, `i`, `Ans`). Como mucho [MAXIMO] parámetros.
 */
object ParametrosLibres {
    const val MAXIMO = 6

    sealed interface Deteccion {
        /** Los parámetros, en el orden en que aparecen. */
        class Parametros(val nombres: List<String>) : Deteccion

        class Error(val error: ErrorNumerico, val fuente: String) : Deteccion
    }

    /**
     * [forzados]: nombres que son parámetros AUNQUE existan como variables de la sesión (la variable `a = 3` no debe quitarle el deslizador a
     * `a*sin(x)` si el usuario lo pide). Los que no aparecen en ninguna expresión se descartan; uno no válido es un error.
     */
    fun detectar(fuentes: List<String>, fijas: List<String>, contexto: Contexto, forzados: List<String> = emptyList()): Deteccion {
        for (n in forzados) {
            val motivo = contexto.motivoNombreInvalido(n) ?: if (n in fijas) "ya es la variable de la gráfica" else null
            if (motivo != null) return Deteccion.Error(ErrorNumerico.ParametroInvalido(n, motivo), fuentes.firstOrNull().orEmpty())
        }
        val libres = ArrayList<String>(forzados.distinct())
        var vueltas = 0
        while (vueltas++ <= MAXIMO + 1) {
            var nuevo: String? = null
            for (fuente in fuentes) {
                when (val r = CompiladorReal.compilar(fuente, fijas + libres, contexto)) {
                    is Analizado.Ok -> Unit
                    is Analizado.Error -> {
                        val e = r.error
                        if (e is ErrorNumerico.NombreNoDefinido && esParametro(e, fuente, contexto)) {
                            if (libres.size >= MAXIMO) return Deteccion.Error(ErrorNumerico.ParametroInvalido("parámetros", "como mucho $MAXIMO parámetros libres"), fuente)
                            nuevo = e.nombre
                        } else {
                            return Deteccion.Error(e, fuente)
                        }
                    }
                }
                if (nuevo != null) break
            }
            if (nuevo == null) return Deteccion.Parametros(enOrdenDeAparicion(libres, fuentes).filter { aparece(it, fuentes) })
            libres.add(nuevo)
        }
        return Deteccion.Parametros(enOrdenDeAparicion(libres, fuentes).filter { aparece(it, fuentes) })
    }

    /**
     * Auditoría 2026-11-29, CAMBIO-01 (DUDA-03): las VARIABLES del proyecto que se usan en [fuentes] y por eso no son deslizadores (las variables
     * mandan sobre los parámetros). No cuentan las variables de la gráfica ([fijas]), las ya [forzados], las funciones ni los índices ligados.
     */
    fun tapados(fuentes: List<String>, fijas: List<String>, contexto: Contexto, forzados: List<String> = emptyList()): List<String> {
        val candidatos = fuentes.flatMap { f -> IDENTIFICADOR.findAll(f).map { it.value } }.distinct()
            .filter { it !in fijas && it !in forzados && sincronizado(contexto) { contexto.variable(it) != null } }
            .filter { n -> fuentes.any { ReferenciasExpresion.usa(it, n) == true } }
        return enOrdenDeAparicion(candidatos, fuentes).take(MAXIMO)
    }

    private val IDENTIFICADOR = Regex("(?<![\\p{L}\\p{N}_.])[\\p{L}_][\\p{L}\\p{N}_]*(?![\\p{L}\\p{N}_])(?!\\s*\\()")

    private fun aparece(nombre: String, fuentes: List<String>): Boolean {
        val re = Regex("(?<![\\p{L}\\p{N}_])${Regex.escape(nombre)}(?![\\p{L}\\p{N}_])")
        return fuentes.any { re.containsMatchIn(it) }
    }

    /** Los nombres en el orden en que aparecen leyendo las expresiones de izquierda a derecha (el compilador los descubre en otro orden). */
    private fun enOrdenDeAparicion(nombres: List<String>, fuentes: List<String>): List<String> {
        fun posicion(n: String): Long {
            val re = Regex("(?<![\\p{L}\\p{N}_])${Regex.escape(n)}(?![\\p{L}\\p{N}_])")
            for ((k, f) in fuentes.withIndex()) re.find(f)?.let { return k * 1_000_000L + it.range.first }
            return Long.MAX_VALUE
        }
        return nombres.sortedBy { posicion(it) }
    }

    private fun esParametro(e: ErrorNumerico.NombreNoDefinido, fuente: String, contexto: Contexto): Boolean {
        if (e.sugerencia != null) return false
        if (contexto.motivoNombreInvalido(e.nombre) != null) return false
        val despues = e.posicion + e.nombre.length
        // el nombre se usa como función: «foo(x)»
        var k = despues
        while (k < fuente.length && fuente[k] == ' ') k++
        if (k < fuente.length && fuente[k] == '(') return false
        return true
    }
}
