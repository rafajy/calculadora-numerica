package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor

/**
 * Evalúa un árbol sobre un [Contexto]. Una instancia sirve para UNA sentencia: sus cachés (variables y
 * llamadas ya calculadas, válidas mientras nada cambie) evitan el coste exponencial de definiciones que
 * se apoyan dos veces en la anterior (`f2 = f1 + f1`, `f3 = f2 + f2`…).
 *
 * El modo de ángulo y si nacen etiquetas exactas se fijan en [ajustes] para toda la sentencia.
 *
 * Cada nodo cuenta como una evaluación y es un punto de cancelación. Las sumas y productos largos
 * (árbol profundo por la izquierda) se evalúan en bucle, sin recursión.
 */
internal class Evaluador(
    private val contexto: Contexto,
    private val ctx: ContextoCalculo,
    private val ajustes: Ajustes = Ajustes(contexto.modoAngulo),
) {
    private var locales: Map<String, Valor> = emptyMap()
    private var profundidad = 0
    private val cacheVariables = HashMap<String, Valor>()
    private val cacheLlamadas = HashMap<ClaveLlamada, Valor>()

    private class ClaveLlamada(val nombre: String, val args: List<Valor>) {
        override fun equals(other: Any?) = other is ClaveLlamada && nombre == other.nombre && args == other.args
        override fun hashCode() = 31 * nombre.hashCode() + args.hashCode()
    }

    /** Evalúa [n] con las variables locales [valores] (p. ej. `x` = un complejo): lo usa [FuncionCompleja]. */
    fun evaluarConLocales(n: Nodo, valores: Map<String, Valor>): Valor {
        val guardados = locales
        locales = valores
        try {
            return evaluar(n)
        } finally {
            locales = guardados
        }
    }

    fun evaluar(n: Nodo): Valor {
        if (n is Binario) return binario(n)
        ctx.contarEvaluaciones()
        ctx.punto()
        return when (n) {
            is Numero -> Valor.Escalar(n.valor, if (ajustes.exactos) n.exacto else null)
            is Identificador -> identificador(n.nombre, n.pos)
            is Unario -> {
                val v = evaluar(n.operando)
                sinEtiquetasSiHaceFalta(if (n.op == OpUnario.NEG) Operaciones.negar(v, n.pos) else Operaciones.positivo(v, n.pos))
            }
            is Postfijo -> {
                val v = evaluar(n.operando)
                sinEtiquetasSiHaceFalta(if (n.op == OpPostfijo.FACTORIAL) Operaciones.factorial(v, n.pos) else Operaciones.porcentaje(v, n.pos))
            }
            is Llamada -> llamada(n)
            is LiteralLista -> literal(n)
            is Indexado -> indexado(n)
            is Binario -> throw IllegalStateException("los binarios se evalúan en binario()")
        }
    }

    /** Desenrolla la espina izquierda del árbol: `1+2+…+n` no consume pila. */
    private fun binario(raiz: Binario): Valor {
        val espina = ArrayList<Binario>()
        var actual: Nodo = raiz
        while (actual is Binario) {
            espina.add(actual)
            actual = actual.izq
        }
        var acumulado = evaluar(actual)
        for (k in espina.indices.reversed()) {
            val b = espina[k]
            ctx.contarEvaluaciones()
            ctx.punto()
            val derecho = evaluar(b.der)
            acumulado = sinEtiquetasSiHaceFalta(
                if (esExponencial(b)) Funciones.exp(derecho.soloNumero(b.pos), b.pos) else Operaciones.aplicar(b.op, acumulado, derecho, b.pos),
            )
        }
        return acumulado
    }

    /** `e^x` es exp(x): la base `e` (constante, no un parámetro) con un exponente que puede ser complejo y exacto. */
    private fun esExponencial(b: Binario): Boolean {
        val base = b.izq
        return b.op == OpBinario.POT && base is Identificador && base.nombre == "e" && !locales.containsKey("e")
    }

    private fun Valor.soloNumero(pos: Int): Valor =
        if (esNumero(this)) this else falla(pos, "el exponente de e debe ser un número, no ${Tipos.nombre(this)}")

    /** Sin etiquetas exactas (compilación a IEEE puro) un complejo no debe arrastrar ceros exactos «de sobra». */
    private fun sinEtiquetasSiHaceFalta(v: Valor): Valor = when {
        ajustes.exactos -> v
        v is Valor.Escalar -> if (v.exacto == null) v else Valor.Escalar(v.valor)
        v is Valor.Complejo -> Valor.Complejo(v.re, v.im)
        else -> v
    }

    // ---------- nombres ----------

    private fun esConocido(nombre: String): Boolean =
        locales.containsKey(nombre) || contexto.variable(nombre) != null || nombre == "pi" || nombre == "e"

    private fun identificador(nombre: String, pos: Int): Valor {
        locales[nombre]?.let { return it }
        if (nombre == Nombres.ANS) return contexto.ans ?: falla(pos, "todavía no hay ningún resultado (Ans)")
        if (Nombres.esResultadoSesion(nombre)) {
            val k = Nombres.numeroSesion(nombre)
            if (k == 0) falla(pos, "los resultados de sesión empiezan en e1")
            return contexto.resultadoDeSesion(k) ?: falla(pos, "todavía no hay resultado $nombre (hay ${contexto.numeroResultados})")
        }
        when (nombre) {
            "pi" -> return Valor.Escalar(PI, if (ajustes.exactos) Exacto.PI else null)
            "e" -> return Valor.Escalar(E)
            "i" -> return if (ajustes.exactos) Valor.Complejo(0.0, 1.0, Exacto.CERO, Exacto.UNO) else Valor.Complejo(0.0, 1.0)
        }
        if (contexto.variable(nombre) != null) return variable(nombre, pos)
        contexto.funcion(nombre)?.let { return Valor.FuncionDefinida(it.nombre, it.parametros, it.fuente) }
        if (Funciones.existe(nombre)) falla(pos, "«$nombre» es una función: escríbela con paréntesis, p. ej. $nombre(…)")
        throw ErrorEvaluacion(ErrorNumerico.NombreNoDefinido(pos, nombre, Nombres.sugerirProducto(nombre, ::esConocido)))
    }

    private fun variable(nombre: String, pos: Int): Valor {
        cacheVariables[nombre]?.let { return it }
        val valor = when (val def = contexto.variable(nombre)!!) {
            is Contexto.Constante -> def.valor
            is Contexto.Viva -> enMarco(nombre, pos, emptyMap()) { evaluar(def.nodo) }
        }
        cacheVariables[nombre] = valor
        return valor
    }

    // ---------- llamadas ----------

    private fun llamada(n: Llamada): Valor {
        val nombre = n.nombre
        if (locales.containsKey(nombre)) return productoImplicito(n)
        contexto.funcion(nombre)?.let { f ->
            if (n.args.size != f.parametros.size) {
                falla(n.pos, "$nombre espera ${argumentos(f.parametros.size)}, pero recibió ${n.args.size}")
            }
            return llamarUsuario(f, n.args.map { evaluar(it) }, n.pos)
        }
        Funciones.buscar(nombre)?.let { f ->
            Funciones.comprobarAridad(f, n.args.size, n.pos)
            return sinEtiquetasSiHaceFalta(f.cuerpo(n.args.map { evaluar(it) }, n.pos, ajustes))
        }
        if (Nombres.esConstante(nombre) || Nombres.esDeSesion(nombre) || contexto.variable(nombre) != null) return productoImplicito(n)
        throw ErrorEvaluacion(ErrorNumerico.NombreNoDefinido(n.pos, nombre, null))
    }

    private fun argumentos(k: Int) = if (k == 1) "1 argumento" else "$k argumentos"

    /** `x(2)` con `x` variable: es el producto x·2. */
    private fun productoImplicito(n: Llamada): Valor {
        val izquierdo = identificador(n.nombre, n.pos)
        if (izquierdo is Valor.FuncionTabulada) return tabulada(n, izquierdo)
        if (n.args.size != 1) falla(n.pos, "«${n.nombre}» es una variable, no una función (para multiplicar usa *)")
        return Operaciones.multiplicar(izquierdo, evaluar(n.args[0]), n.pos)
    }

    /** `t(x)` con `t` una función tabulada (de un CSV): interpolación lineal por tramos, y error fuera de su dominio. */
    private fun tabulada(n: Llamada, ft: Valor.FuncionTabulada): Valor {
        if (n.args.size != 1) falla(n.pos, "«${n.nombre}» es una función tabulada de una variable: se llama con un argumento")
        val x = when (val a = evaluar(n.args[0])) {
            is Valor.Escalar -> a.valor
            is Valor.Complejo -> falla(n.pos, "«${n.nombre}» solo admite números reales")
            else -> falla(n.pos, "«${n.nombre}» espera un número, no ${Tipos.nombre(a)}")
        }
        val y = ft.evaluar(x)
            ?: falla(n.pos, "x = ${Mat.texto(x)} está fuera del dominio de «${n.nombre}», que es [${Mat.texto(ft.dominioInicio)}, ${Mat.texto(ft.dominioFin)}]")
        return Valor.Escalar(Mat.finito(y, n.pos))
    }

    private fun llamarUsuario(f: Contexto.FuncionUsuario, args: List<Valor>, pos: Int): Valor {
        val clave = ClaveLlamada(f.nombre, args)
        cacheLlamadas[clave]?.let { return it }
        val resultado = enMarco(f.nombre, pos, f.parametros.zip(args).toMap()) { evaluar(f.cuerpo) }
        if (cacheLlamadas.size < MAX_CACHE) cacheLlamadas[clave] = resultado
        return resultado
    }

    /**
     * Evalúa [cuerpo] con los [nuevos] locales (los de una función; vacíos para una variable). Los errores
     * que salen se re-señalan en la llamada (la posición dentro de la definición no le sirve a quien lee
     * lo que acaba de escribir) y nombran la función: «en g: en f: división por cero».
     */
    private inline fun <R> enMarco(nombre: String, pos: Int, nuevos: Map<String, Valor>, cuerpo: () -> R): R {
        if (profundidad >= MAX_LLAMADAS) falla(pos, "las llamadas anidadas superan la profundidad máxima ($MAX_LLAMADAS)")
        profundidad++
        val guardados = locales
        locales = nuevos
        try {
            return cuerpo()
        } catch (e: ErrorEvaluacion) {
            throw envolver(e, pos, nombre)
        } finally {
            locales = guardados
            profundidad--
        }
    }

    private fun envolver(e: ErrorEvaluacion, pos: Int, nombre: String): ErrorEvaluacion {
        val prefijo = if (e.niveles < MAX_NIVELES_EN_MENSAJE) "en «$nombre»: " else ""
        return ErrorEvaluacion(ErrorNumerico.EvaluacionFallida(pos, prefijo + detalleDe(e.error)), e.niveles + 1)
    }

    private fun detalleDe(error: ErrorNumerico): String = when (error) {
        is ErrorNumerico.EvaluacionFallida -> error.detalle
        is ErrorNumerico.ExpresionInvalida -> error.detalle
        is ErrorNumerico.NombreNoDefinido -> "«${error.nombre}» no está definido" + (error.sugerencia?.let { ". ¿Quisiste decir $it?" } ?: "")
        else -> error.mensaje
    }

    // ---------- vectores, matrices e índices ----------

    private fun literal(n: LiteralLista): Valor {
        if (n.conFilas) {
            val filas = n.filas.map { fila ->
                fila.map { e ->
                    when (val x = evaluar(e)) {
                        is Valor.Escalar -> x.valor
                        is Valor.Complejo -> falla(n.pos, "$SIN_COMPLEJOS_EN_MATRICES")
                        else -> falla(n.pos, "los elementos de una matriz deben ser números")
                    }
                }
            }
            return Valor.Matriz(filas.size, filas[0].size, filas.flatten().toDoubleArray())
        }
        val elementos = n.filas[0].map { evaluar(it) }
        return when {
            elementos.all { it is Valor.Escalar } -> Valor.Vector(DoubleArray(elementos.size) { (elementos[it] as Valor.Escalar).valor })
            elementos.any { it is Valor.Complejo } -> falla(n.pos, SIN_COMPLEJOS_EN_MATRICES)
            elementos.any { it is Valor.Matriz } -> falla(n.pos, "no se admiten listas de matrices ni matrices anidadas")
            elementos.all { it is Valor.Vector } -> {
                val filas = elementos.map { it as Valor.Vector }
                if (filas.any { it.tamano != filas[0].tamano }) falla(n.pos, "todas las filas deben tener el mismo número de elementos")
                Valor.Matriz(filas.size, filas[0].tamano, filas.flatMap { it.aArray().asList() }.toDoubleArray())
            }
            else -> falla(n.pos, "los elementos de una lista deben ser todos números o todos vectores")
        }
    }

    private fun indice(v: Valor, pos: Int): Int {
        if (v is Valor.Complejo) falla(pos, "el índice debe ser un número entero, no un número complejo")
        val d = (v as? Valor.Escalar)?.valor
        if (d == null || d != floor(d) || abs(d) > 1e9) falla(pos, "el índice debe ser un número entero")
        return d.toInt()
    }

    private fun indexado(n: Indexado): Valor {
        val base = evaluar(n.base)
        val indices = n.indices.map { indice(evaluar(it), n.pos) }
        return when (base) {
            is Valor.Vector -> {
                if (indices.size != 1) falla(n.pos, "un vector solo admite un índice")
                val k = indices[0]
                if (k !in 1..base.tamano) falla(n.pos, "el índice $k está fuera del vector (1 a ${base.tamano})")
                Valor.Escalar(base[k - 1])
            }
            is Valor.Matriz -> {
                if (indices.size != 2) falla(n.pos, "una matriz necesita dos índices: A[fila, columna]")
                val (i, j) = indices
                if (i !in 1..base.filas) falla(n.pos, "el índice de fila $i está fuera de la matriz (1 a ${base.filas})")
                if (j !in 1..base.columnas) falla(n.pos, "el índice de columna $j está fuera de la matriz (1 a ${base.columnas})")
                Valor.Escalar(base[i - 1, j - 1])
            }
            else -> falla(n.pos, "no se puede indexar ${Tipos.nombre(base)} (solo vectores y matrices)")
        }
    }

    private companion object {
        const val MAX_LLAMADAS = 200
        const val MAX_NIVELES_EN_MENSAJE = 3
        const val MAX_CACHE = 10_000
    }
}
