package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.plataforma.sincronizado
import es.rafael.calcnumerica.core.units.ConstantesFisicas
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.floor

/** Resultado de analizar o compilar una expresión: lo pedido, o el error tipado con su posición. */
sealed interface Analizado<out T> {
    class Ok<out T>(val valor: T) : Analizado<T>
    class Error(val error: ErrorNumerico) : Analizado<Nothing>
}

/**
 * Una expresión real compilada: `DoubleArray → Double` sin asignaciones por nodo, para los métodos
 * numéricos y los gráficos, que la llaman millones de veces.
 *
 * Contrato: devuelve un número finito o `NaN`, nunca un infinito ni una excepción. `NaN` significa «la función
 * no está definida en este punto» (división por cero, raíz de un negativo, resultado complejo, desbordamiento…) y
 * el método que la use lo convierte en `ErrorNumerico.FuncionNoDefinida`, no en un complejo silencioso.
 *
 * Es IEEE puro: sin etiquetas exactas (`sin(pi)` da 1,2·10⁻¹⁶, como cualquier función evaluada en el `double`
 * más cercano a π). El modo de ángulo es el vigente al compilar.
 */
class FuncionReal internal constructor(
    val variables: List<String>,
    private val raiz: NodoReal,
    /** Fase 21A: funciones de las variables cuyo cambio de signo es un salto (los dos lados de cada comparación, el argumento de `heaviside`…). */
    private val indicadores: List<NodoReal> = emptyList(),
) {
    val aridad: Int get() = variables.size

    /** Fase 21A: la expresión tiene condiciones (comparaciones, `if`, `piecewise`, `heaviside`…) que pueden hacerla saltar. */
    val tieneSaltos: Boolean get() = indicadores.isNotEmpty()

    /**
     * Fase 21A: los saltos que DECLARAN sus condiciones en (a, b) como función de la PRIMERA variable, con las demás valiendo [resto]: los ceros
     * de cada indicador (los dos lados de una comparación restados, el argumento de `heaviside`, una condición que no es una comparación),
     * hallados en una malla de [muestras] celdas y refinados por bisección hasta dos doubles contiguos ([Saltos]). Vacío si no tiene condiciones.
     */
    fun saltos(a: Double, b: Double, resto: DoubleArray = DoubleArray(0), muestras: Int = Saltos.MUESTRAS): DoubleArray {
        require(resto.size == variables.size - 1) { "se esperaban ${variables.size - 1} valores fijos y llegaron ${resto.size}" }
        if (indicadores.isEmpty() || !(a < b)) return DoubleArray(0)
        val x = DoubleArray(variables.size)
        resto.copyInto(x, 1)
        return Saltos.hallar(indicadores.map { g -> { t: Double -> x[0] = t; g.ev(x) } }, a, b, muestras)
    }

    fun evaluar(x: DoubleArray): Double {
        require(x.size == variables.size) { "se esperaban ${variables.size} valores y llegaron ${x.size}" }
        val r = raiz.ev(x)
        return if (r.isFinite()) r else Double.NaN
    }

    fun evaluar(x: Double): Double = evaluar(doubleArrayOf(x))

    override fun toString() = "FuncionReal(${variables.joinToString(", ")})"
}

internal fun interface NodoReal {
    fun ev(x: DoubleArray): Double
}

/**
 * Compila el mismo árbol (AST) que usa el evaluador completo a una [FuncionReal]. Las variables libres de la
 * expresión son [variables] (en ese orden); el resto de nombres se resuelve en el [Contexto]:
 * una variable se sustituye por su valor actual (debe ser un número real), una función de usuario se compila
 * una sola vez y se llama con su propio marco, `Ans`/`e<N>` valen lo que valen ahora.
 *
 * Una expresión con vectores, matrices, índices o números complejos no es una función real: error tipado.
 * Una función de usuario cuyas llamadas se encadenan en cascada (`f2 = f1 + f1`, `f3 = f2 + f2`…) cuesta
 * una evaluación por llamada, sin la memoización del evaluador.
 */
object CompiladorReal {
    fun compilar(
        fuente: String,
        variables: List<String>,
        contexto: Contexto = Contexto(),
        modoAngulo: ModoAngulo = contexto.modoAngulo,
    ): Analizado<FuncionReal> {
        val nodo = when (val parseo = Parser.parsear(fuente)) {
            is Parseo.Error -> return Analizado.Error(parseo.error)
            is Parseo.Ok -> (parseo.sentencias.singleOrNull() as? SentenciaExpresion)?.nodo
                ?: return Analizado.Error(ErrorNumerico.ExpresionInvalida(0, "se esperaba una sola expresión, sin asignaciones ni definiciones"))
        }
        return compilarNodo(nodo, variables, contexto, modoAngulo)
    }

    /** Compila un árbol ya analizado (fase 21A: el cuerpo de un `integral` del lenguaje, para sus saltos). */
    internal fun compilarNodo(nodo: Nodo, variables: List<String>, contexto: Contexto, modoAngulo: ModoAngulo = contexto.modoAngulo): Analizado<FuncionReal> =
        sinFallar { Compilador(contexto, modoAngulo).let { c -> FuncionReal(variables, c.raiz(nodo, variables), c.indicadoresRaiz()) } }

    /** Compila la función de usuario [nombre] (`f(x,y)=…`): sus parámetros son las variables. */
    fun compilarFuncion(nombre: String, contexto: Contexto, modoAngulo: ModoAngulo = contexto.modoAngulo): Analizado<FuncionReal> {
        val f = sincronizado(contexto) { contexto.funcion(nombre) }
            ?: return Analizado.Error(ErrorNumerico.NombreNoDefinido(0, nombre, null))
        return sinFallar { Compilador(contexto, modoAngulo).let { c -> FuncionReal(f.parametros, c.raiz(f.cuerpo, f.parametros), c.indicadoresRaiz()) } }
    }

    private inline fun <T> sinFallar(cuerpo: () -> T): Analizado<T> = try {
        Analizado.Ok(cuerpo())
    } catch (e: ErrorEvaluacion) {
        Analizado.Error(e.error)
    }
}

private fun fin(r: Double): Double = if (r.isFinite()) (if (r == 0.0) 0.0 else r) else Double.NaN

private class Compilador(private val contexto: Contexto, private val modo: ModoAngulo) {
    private val grados = modo == ModoAngulo.GRADOS
    private val ajustes = Ajustes(modo, exactos = false)
    private val compiladas = HashMap<String, NodoReal>()
    /** Fase 21A: los indicadores de salto del cuerpo de cada función de usuario compilada (en sus parámetros). */
    private val indicadoresDe = HashMap<String, List<NodoReal>>()
    private var profundidad = 0

    /** Fase 21A: los indicadores de salto del marco que se está compilando. */
    private var indicadores = ArrayList<NodoReal>()

    fun indicadoresRaiz(): List<NodoReal> = indicadores.toList()

    /** Compila [cuerpo] recogiendo sus indicadores aparte (los de un cuerpo con otro marco de variables). */
    private fun <T> conIndicadoresAparte(cuerpo: () -> T): Pair<T, List<NodoReal>> {
        val guardados = indicadores
        indicadores = ArrayList()
        try {
            val r = cuerpo()
            return r to indicadores.toList()
        } finally {
            indicadores = guardados
        }
    }

    /** Una condición: si no es ya una comparación o una operación lógica (que declaran lo suyo), su cambio de signo es un salto. */
    private fun condicion(n: Nodo, locales: Map<String, Int>): NodoReal {
        val c = compilar(n, locales)
        if (n !is Comparacion && n !is Logico && n !is Negacion) indicadores.add(c)
        return c
    }

    private fun comparacion(n: Comparacion, locales: Map<String, Int>): NodoReal {
        val a = compilar(n.izq, locales)
        val b = compilar(n.der, locales)
        indicadores.add(NodoReal { x -> a.ev(x) - b.ev(x) })
        val op = n.op
        return NodoReal { x ->
            val u = a.ev(x)
            val v = b.ev(x)
            if (u.isNaN() || v.isNaN()) Double.NaN
            else if (when (op) {
                    OpComparacion.MENOR -> u < v
                    OpComparacion.MENOR_IGUAL -> u <= v
                    OpComparacion.MAYOR -> u > v
                    OpComparacion.MAYOR_IGUAL -> u >= v
                    OpComparacion.IGUAL -> u == v
                    OpComparacion.DISTINTO -> u != v
                }
            ) 1.0 else 0.0
        }
    }

    private fun logico(n: Logico, locales: Map<String, Int>): NodoReal {
        val a = condicion(n.izq, locales)
        val b = condicion(n.der, locales)
        val y = n.op == OpLogico.Y
        return NodoReal { x ->
            val u = a.ev(x)
            when {
                u.isNaN() -> Double.NaN
                y && u == 0.0 -> 0.0
                !y && u != 0.0 -> 1.0
                else -> {
                    val v = b.ev(x)
                    if (v.isNaN()) Double.NaN else if (v != 0.0) 1.0 else 0.0
                }
            }
        }
    }

    /** `if` y `piecewise` compilados: solo se evalúa la rama elegida; si ninguna condición se cumple y no hay «otro», NaN (no definida). */
    private fun condicional(n: Llamada, locales: Map<String, Int>): NodoReal {
        Funciones.comprobarAridad(Funciones.buscar(n.nombre)!!, n.args.size, n.pos)
        val pares = n.args.size / 2
        val conds = Array(pares) { k -> condicion(n.args[2 * k], locales) }
        val valores = Array(pares) { k -> compilar(n.args[2 * k + 1], locales) }
        val otro = if (n.args.size % 2 == 1) compilar(n.args.last(), locales) else null
        return NodoReal { x ->
            for (k in 0 until pares) {
                val c = conds[k].ev(x)
                if (c.isNaN()) return@NodoReal Double.NaN
                if (c != 0.0) return@NodoReal valores[k].ev(x)
            }
            otro?.ev(x) ?: Double.NaN
        }
    }

    fun raiz(n: Nodo, variables: List<String>): NodoReal = sincronizado(contexto) {
        compilar(n, variables.withIndex().associate { it.value to it.index })
    }

    private fun const(v: Double): NodoReal {
        val c = fin(v)
        return NodoReal { c }
    }

    private fun angulo(r: Double) = if (grados) r * GRADOS_POR_RADIAN else r

    private fun compilar(n: Nodo, locales: Map<String, Int>): NodoReal = when (n) {
        is Numero -> const(n.valor)
        is Identificador -> identificador(n, locales)
        is Unario -> {
            val a = compilar(n.operando, locales)
            if (n.op == OpUnario.NEG) NodoReal { x -> fin(-a.ev(x)) } else a
        }
        is Postfijo -> {
            val a = compilar(n.operando, locales)
            if (n.op == OpPostfijo.PORCENTAJE) NodoReal { x -> fin(a.ev(x) / 100.0) }
            else NodoReal { x -> fin(factorial(a.ev(x))) }
        }
        is Binario -> binario(n, locales)
        is Comparacion -> comparacion(n, locales)
        is Logico -> logico(n, locales)
        is Negacion -> {
            val a = condicion(n.operando, locales)
            NodoReal { x -> val v = a.ev(x); if (v.isNaN()) Double.NaN else if (v == 0.0) 1.0 else 0.0 }
        }
        is Llamada -> llamada(n, locales)
        is LiteralLista, is Indexado -> falla(n.pos, "una función real no admite vectores, matrices ni índices")
        is ConIncertidumbre -> falla(n.pos, "los valores con incertidumbre (±) son de la calculadora: en las funciones de los métodos y las gráficas escribe su valor central")
        is ConUnidad, is Conversion -> falla(
            n.pos,
            "las magnitudes con unidad ({…}) son de la calculadora: en las funciones de los métodos y las gráficas escribe los números en unidades SI (las constantes físicas como _c sí valen, con su valor SI)",
        )
    }

    // ---------- operadores (la espina izquierda en bucle: 4000 sumandos no consumen pila) ----------

    private fun binario(raiz: Binario, locales: Map<String, Int>): NodoReal {
        val espina = ArrayList<Binario>()
        var actual: Nodo = raiz
        while (actual is Binario) {
            espina.add(actual)
            actual = actual.izq
        }
        val pasos = espina.size
        val ops = Array(pasos) { espina[pasos - 1 - it].op }
        val derechos = Array(pasos) { compilar(espina[pasos - 1 - it].der, locales) }
        val exponencial = actual is Identificador && actual.nombre == "e" && "e" !in locales && ops[0] == OpBinario.POT
        val primero = if (exponencial) const(0.0) else compilar(actual, locales)
        return NodoReal { x ->
            var acumulado = primero.ev(x)
            for (k in 0 until pasos) {
                if (acumulado.isNaN()) return@NodoReal Double.NaN
                val d = derechos[k].ev(x)
                if (d.isNaN()) return@NodoReal Double.NaN
                acumulado = if (k == 0 && exponencial) Math.exp(d) else aplicar(ops[k], acumulado, d)
                acumulado = fin(acumulado)
            }
            acumulado
        }
    }

    private fun aplicar(op: OpBinario, a: Double, b: Double): Double = when (op) {
        OpBinario.SUMA -> a + b
        OpBinario.RESTA -> a - b
        OpBinario.MULT -> a * b
        OpBinario.DIV -> if (b == 0.0) Double.NaN else a / b
        OpBinario.POT -> potencia(a, b)
    }

    private fun potencia(a: Double, b: Double): Double = if (a == 0.0 && b < 0.0) Double.NaN else Math.pow(a, b)

    private fun factorial(a: Double): Double = try {
        Mat.factorial(a, 0)
    } catch (e: ErrorEvaluacion) {
        Double.NaN
    }

    // ---------- nombres ----------

    private fun identificador(n: Identificador, locales: Map<String, Int>): NodoReal {
        val nombre = n.nombre
        locales[nombre]?.let { k -> return NodoReal { x -> x[k] } }
        return when {
            nombre == Nombres.ANS || Nombres.esResultadoSesion(nombre) -> constanteDeContexto(nombre, n.pos)
            nombre == "pi" -> const(Math.PI)
            nombre == "e" -> const(Math.E)
            nombre == "i" -> falla(n.pos, "la unidad imaginaria «i» no es un número real")
            ConstantesFisicas.buscar(nombre) != null -> const(ConstantesFisicas.buscar(nombre)!!.valor)
            contexto.variable(nombre) != null -> constanteDeContexto(nombre, n.pos)
            contexto.funcion(nombre) != null || Funciones.existe(nombre) -> falla(n.pos, "«$nombre» es una función: escríbela con paréntesis, p. ej. $nombre(…)")
            else -> throw ErrorEvaluacion(ErrorNumerico.NombreNoDefinido(n.pos, nombre, Nombres.sugerirProducto(nombre) { it in locales || contexto.variable(it) != null || it == "pi" || it == "e" }))
        }
    }

    /** El valor actual de una variable (viva o no), `Ans` o `e<N>`, que debe ser real. */
    private fun valorDeContexto(nombre: String, pos: Int): Valor =
        Evaluador(contexto, ContextoLimitado(Limites.Predeterminados), ajustes).evaluar(Identificador(pos, nombre))

    private fun constanteDeContexto(nombre: String, pos: Int): NodoReal {
        val v = valorDeContexto(nombre, pos)
        return when (v) {
            is Valor.Escalar -> const(v.valor)
            else -> falla(pos, "«$nombre» no es un número real (es ${Tipos.nombre(v)}), no puede ser parte de una función real")
        }
    }

    // ---------- llamadas ----------

    private fun llamada(n: Llamada, locales: Map<String, Int>): NodoReal {
        val nombre = n.nombre
        if (nombre in locales) return producto(identificador(Identificador(n.pos, nombre), locales), n, locales)
        contexto.funcion(nombre)?.let { return usuario(it, n, locales) }
        contexto.programa(nombre)?.let { p -> // fase 27J: el programa se ejecuta en cada evaluación; un fallo es NaN
            if (n.args.size != p.parametros.size) falla(n.pos, "${p.nombre} espera ${p.parametros.size} argumentos, pero recibió ${n.args.size}")
            val args = n.args.map { compilar(it, locales) }.toTypedArray()
            return NodoReal { x -> Programas.llamarReal(p, DoubleArray(args.size) { args[it].ev(x) }, contexto) }
        }
        if (nombre == "map" || nombre == "filter") falla(n.pos, "«$nombre» da un vector: no puede ser parte de una función real") // fase 25A
        n.indiceLigado()?.let { k -> return if (nombre in FuncionesMetodos.NOMBRES) metodo(n, k, locales) else sumatorio(n, k, locales) }
        if (FuncionesMetodos.admite(nombre, n.args.size)) falla(n.args[1].pos, FuncionesMetodos.errorNombre(nombre))
        if (nombre in FuncionesAleatorias.NOMBRES) falla(n.pos, FuncionesAleatorias.motivoNoCompilable(nombre)) // fase 19F
        if (nombre in FuncionesIncertidumbre.NOMBRES) falla(n.pos, FuncionesIncertidumbre.MOTIVO_NO_COMPILABLE) // fase 19G
        if (nombre in FuncionesLogicas.PEREZOSAS) return condicional(n, locales) // fase 21A
        Funciones.buscar(nombre)?.let { f ->
            Funciones.comprobarAridad(f, n.args.size, n.pos)
            val args = n.args.mapIndexed { k, a -> if (k == 0 && nombre == "ind") condicion(a, locales) else compilar(a, locales) }
            if (nombre == "heaviside") indicadores.add(args[0])
            return incorporada(nombre, args, n.pos)
        }
        if (contexto.variable(nombre) != null) {
            val valor = valorDeContexto(nombre, n.pos)
            if (valor is Valor.FuncionTabulada) return tabulada(valor, n, locales)
        }
        if (Nombres.esConstante(nombre) || Nombres.esDeSesion(nombre) || contexto.variable(nombre) != null) {
            return producto(identificador(Identificador(n.pos, nombre), locales), n, locales)
        }
        throw ErrorEvaluacion(ErrorNumerico.NombreNoDefinido(n.pos, nombre, null))
    }

    /**
     * `sum(cuerpo, k, a, b)` y `prod(…)` compilados (fase 17D): el índice ocupa una casilla más del vector de variables; a y b pueden depender de las
     * variables (si no son enteros, NaN). En una función real el final debe ser finito (una serie infinita no es una función de evaluación rápida).
     */
    private fun sumatorio(n: Llamada, k: String, locales: Map<String, Int>): NodoReal {
        if (Nombres.esConstante(k) || k == "inf") falla(n.args[1].pos, "«$k» no puede ser el índice de «${n.nombre}»")
        val nodoFinal = n.args[3]
        if (nodoFinal is Identificador && nodoFinal.nombre == "inf" && contexto.variable("inf") == null) falla(nodoFinal.pos, "en una función para gráficas o métodos la suma necesita un final finito")
        val indice = (locales.values.maxOrNull() ?: -1) + 1
        // los saltos del cuerpo dependen del índice, no de las variables: no se declaran
        val cuerpo = conIndicadoresAparte { compilar(n.args[0], locales + (k to indice)) }.first
        val desde = compilar(n.args[2], locales)
        val hasta = compilar(nodoFinal, locales)
        val producto = n.nombre == "prod"
        return NodoReal { x ->
            val a = desde.ev(x)
            val b = hasta.ev(x)
            if (a != floor(a) || b != floor(b) || b - a >= 1e7) return@NodoReal Double.NaN
            val y = x.copyOf(indice + 1)
            var s = if (producto) 1.0 else 0.0
            var c = 0.0
            var kk = a
            while (kk <= b) {
                y[indice] = kk
                val t = cuerpo.ev(y)
                if (producto) s *= t else {
                    val u = s + t
                    c += if (abs(s) >= abs(t)) (s - u) + t else (t - u) + s
                    s = u
                }
                kk += 1.0
            }
            fin(s + c)
        }
    }

    /**
     * `solve`, `integral` y `deriv` compilados (fase 19A): la variable ligada ocupa una casilla más del vector de variables. El método usa el
     * [ContextoActual] del trabajo que llama a la función (así sus evaluaciones cuentan y se cancelan con él); donde el método falla, NaN (no definida).
     */
    private fun metodo(n: Llamada, k: String, locales: Map<String, Int>): NodoReal {
        val nombre = n.nombre
        if (Nombres.esConstante(k) || k == "inf") falla(n.args[1].pos, "«$k» no puede ser la variable de «$nombre»")
        val indice = (locales.values.maxOrNull() ?: -1) + 1
        // fase 21A: los saltos del cuerpo en la variable ligada (con las demás fijas) son puntos especiales de «integral»
        val (cuerpo, saltosCuerpo) = conIndicadoresAparte { compilar(n.args[0], locales + (k to indice)) }
        val conocido = { m: String -> m in locales || contexto.variable(m) != null }
        val argumentos = n.args.drop(2).map { a ->
            val inf = if (nombre == "integral") FuncionesMetodos.infinito(a, conocido) else null
            if (inf != null) NodoReal { inf } else compilar(a, locales)
        }
        val complejo = if (nombre == "ilaplace") funcionCompleja(n, k, locales, indice) else null
        return NodoReal { x ->
            val numeros = DoubleArray(argumentos.size) { j -> argumentos[j].ev(x) }
            if (numeros.any { it.isNaN() }) return@NodoReal Double.NaN
            val fc = complejo?.let { g ->
                es.rafael.calcnumerica.core.transform.FuncionDeS { re, im ->
                    val r = x.copyOf(indice + 1)
                    r[indice] = re
                    val i = DoubleArray(indice + 1)
                    i[indice] = im
                    g.evaluar(r, i)
                }
            }
            val f = es.rafael.calcnumerica.core.roots.FuncionEscalar { t ->
                val y = x.copyOf(indice + 1)
                y[indice] = t
                cuerpo.ev(y)
            }
            val ctx = es.rafael.calcnumerica.core.common.ContextoActual.obtener() ?: ContextoLimitado(Limites.Predeterminados)
            val saltos = if (nombre != "integral" || saltosCuerpo.isEmpty() || !numeros[0].isFinite() || !numeros[1].isFinite()) DoubleArray(0) else {
                val y = x.copyOf(indice + 1)
                Saltos.hallar(saltosCuerpo.map { g -> { t: Double -> y[indice] = t; g.ev(y) } }, minOf(numeros[0], numeros[1]), maxOf(numeros[0], numeros[1]), Saltos.MUESTRAS)
            }
            fin(FuncionesMetodos.calcular(nombre, f, numeros, ctx, fc, saltos).first?.valor ?: Double.NaN)
        }
    }

    /**
     * El cuerpo de `ilaplace` como [FuncionCompleja] (fase 19L): sus variables son las locales en vigor (reales) más la ligada [k] en la casilla
     * [indice]; si F no es analítica, Talbot no vale y es un error al compilar.
     */
    private fun funcionCompleja(n: Llamada, k: String, locales: Map<String, Int>, indice: Int): FuncionCompleja {
        val informe = Analiticidad.analizarNodo(n.args[0], locales.keys + k, contexto)
        if (!informe.analitica) falla(n.args[0].pos, "«ilaplace»: F(s) usa ${informe.noAnaliticas.joinToString(", ")}, que no es analítica; Talbot evalúa F en s complejos")
        val nombres = Array(indice + 1) { "\u0000$it" }
        for ((m, j) in locales) nombres[j] = m
        nombres[indice] = k
        return FuncionCompleja(nombres.toList(), n.args[0], contexto, modo)
    }

    /** `t(x)` con `t` una función tabulada: interpolación lineal por tramos; fuera de su dominio, NaN (no definida). */
    private fun tabulada(ft: Valor.FuncionTabulada, n: Llamada, locales: Map<String, Int>): NodoReal {
        if (n.args.size != 1) falla(n.pos, "«${n.nombre}» es una función tabulada de una variable: se llama con un argumento")
        val arg = compilar(n.args[0], locales)
        return NodoReal { x -> fin(ft.evaluar(arg.ev(x)) ?: Double.NaN) }
    }

    /** `x(2)` con `x` variable: el producto x·2. */
    private fun producto(izq: NodoReal, n: Llamada, locales: Map<String, Int>): NodoReal {
        if (n.args.size != 1) falla(n.pos, "«${n.nombre}» es una variable, no una función (para multiplicar usa *)")
        val der = compilar(n.args[0], locales)
        return NodoReal { x -> fin(izq.ev(x) * der.ev(x)) }
    }

    private fun usuario(f: Contexto.FuncionUsuario, n: Llamada, locales: Map<String, Int>): NodoReal {
        if (n.args.size != f.parametros.size) {
            falla(n.pos, "${f.nombre} espera ${if (f.parametros.size == 1) "1 argumento" else "${f.parametros.size} argumentos"}, pero recibió ${n.args.size}")
        }
        val args = n.args.map { compilar(it, locales) }.toTypedArray()
        val cuerpo = compiladas[f.nombre] ?: run {
            if (profundidad >= MAX_LLAMADAS) falla(n.pos, "las llamadas anidadas superan la profundidad máxima ($MAX_LLAMADAS)")
            profundidad++
            try {
                val (c, ind) = conIndicadoresAparte { compilar(f.cuerpo, f.parametros.withIndex().associate { it.value to it.index }) }
                indicadoresDe[f.nombre] = ind
                c.also { compiladas[f.nombre] = it }
            } catch (e: ErrorEvaluacion) {
                throw ErrorEvaluacion(ErrorNumerico.EvaluacionFallida(n.pos, "en «${f.nombre}»: " + detalle(e.error)))
            } finally {
                profundidad--
            }
        }
        val k = args.size
        // fase 21A: los saltos del cuerpo, vistos desde aquí (con los argumentos de esta llamada)
        for (g in indicadoresDe[f.nombre].orEmpty()) {
            indicadores.add(NodoReal { x -> val marco = DoubleArray(k); for (j in 0 until k) marco[j] = args[j].ev(x); g.ev(marco) })
        }
        return NodoReal { x ->
            val marco = DoubleArray(k)
            for (j in 0 until k) marco[j] = args[j].ev(x)
            fin(cuerpo.ev(marco))
        }
    }

    private fun detalle(error: ErrorNumerico): String = when (error) {
        is ErrorNumerico.EvaluacionFallida -> error.detalle
        is ErrorNumerico.ExpresionInvalida -> error.detalle
        is ErrorNumerico.NombreNoDefinido -> "«${error.nombre}» no está definido"
        else -> error.mensaje
    }

    // ---------- funciones integradas (IEEE puro; fuera de su dominio real: NaN) ----------

    // Un NaN nunca «se recupera»: Math.pow(NaN, 0) o Math.pow(1, NaN) valen 1 en IEEE, sign(NaN) valdría 0…
    private inline fun u(a: NodoReal, crossinline f: (Double) -> Double) = NodoReal { x ->
        val v = a.ev(x)
        if (v.isNaN()) Double.NaN else fin(f(v))
    }

    private inline fun b(a: NodoReal, c: NodoReal, crossinline f: (Double, Double) -> Double) = NodoReal { x ->
        val v = a.ev(x)
        val w = c.ev(x)
        if (v.isNaN() || w.isNaN()) Double.NaN else fin(f(v, w))
    }

    private fun esEnteroImpar(n: Double) = n == Math.floor(n) && n % 2.0 != 0.0

    private fun dominio(f: () -> Double): Double = try {
        f()
    } catch (e: ErrorEvaluacion) {
        Double.NaN
    }

    private fun incorporada(nombre: String, a: List<NodoReal>, pos: Int): NodoReal {
        val a0 = a[0]
        return when (nombre) {
            "sin" -> u(a0) { Math.sin(if (grados) it * RADIANES_POR_GRADO else it) }
            "cos" -> u(a0) { Math.cos(if (grados) it * RADIANES_POR_GRADO else it) }
            "tan" -> u(a0) { Math.tan(if (grados) it * RADIANES_POR_GRADO else it) }
            "asin" -> u(a0) { if (abs(it) > 1.0) Double.NaN else angulo(Math.asin(it)) }
            "acos" -> u(a0) { if (abs(it) > 1.0) Double.NaN else angulo(Math.acos(it)) }
            "atan" -> u(a0) { angulo(Math.atan(it)) }
            "atan2" -> b(a0, a[1]) { y, x -> angulo(Math.atan2(y, x)) }
            "sinh" -> u(a0) { Math.sinh(it) }
            "cosh" -> u(a0) { Math.cosh(it) }
            "tanh" -> u(a0) { Math.tanh(it) }
            "asinh" -> u(a0) { Mat.asinh(it) }
            "acosh" -> u(a0) { if (it < 1.0) Double.NaN else Mat.acosh(it) }
            "atanh" -> u(a0) { if (abs(it) >= 1.0) Double.NaN else Mat.atanh(it) }
            "deg" -> u(a0) { Math.toDegrees(it) }
            "rad" -> u(a0) { Math.toRadians(it) }
            "exp" -> u(a0) { Math.exp(it) }
            "ln" -> u(a0) { if (it > 0.0) Math.log(it) else Double.NaN }
            "log2" -> u(a0) { if (it > 0.0) Mat.log2(it) else Double.NaN }
            "log" ->
                if (a.size == 1) u(a0) { if (it > 0.0) Math.log10(it) else Double.NaN }
                else b(a0, a[1]) { x, base -> if (x > 0.0 && base > 0.0 && base != 1.0) Mat.logBase(x, base) else Double.NaN }
            "sqrt" -> u(a0) { if (it >= 0.0) Math.sqrt(it) else Double.NaN }
            "cbrt" -> u(a0) { Math.cbrt(it) }
            "root" -> b(a0, a[1]) { x, n ->
                when {
                    n == 0.0 -> Double.NaN
                    x >= 0.0 || esEnteroImpar(n) -> dominio { Mat.raiz(x, n, 0) }
                    else -> potencia(x, 1.0 / n) // x^(1/n) con x < 0: real solo si 1/n es entero
                }
            }
            "pow" -> b(a0, a[1]) { x, y -> potencia(x, y) }
            "hypot" -> b(a0, a[1]) { x, y -> Math.hypot(x, y) }
            "abs" -> u(a0) { abs(it) }
            "sign" -> u(a0) { if (it > 0.0) 1.0 else if (it < 0.0) -1.0 else 0.0 }
            "floor" -> u(a0) { Math.floor(it) }
            "ceil" -> u(a0) { Math.ceil(it) }
            "trunc" -> u(a0) { Mat.truncar(it) }
            "round" -> u(a0) { Mat.redondear(it) }
            "mod" -> b(a0, a[1]) { x, y -> if (y == 0.0) Double.NaN else Mat.modulo(x, y, 0) }
            "rem" -> b(a0, a[1]) { x, y -> if (y == 0.0) Double.NaN else Mat.resto(x, y, 0) }
            "fact" -> u(a0) { factorial(it) }
            "nCr" -> b(a0, a[1]) { n, k -> dominio { Mat.combinaciones(n, k, 0) } }
            "nPr" -> b(a0, a[1]) { n, k -> dominio { Mat.variaciones(n, k, 0) } }
            "max" -> agregado(a, true)
            "min" -> agregado(a, false)
            "re", "conj" -> a0
            "im" -> u(a0) { 0.0 }
            "arg" -> u(a0) { if (it < 0.0) (if (grados) 180.0 else Math.PI) else 0.0 }
            in FuncionesEspeciales.NOMBRES -> FuncionesEspeciales.compilar(nombre, a)
            in FuncionesEnteras.ESCALARES -> FuncionesEnteras.compilar(nombre, a) // fase 21C
            in FuncionesComaFlotante.NOMBRES -> FuncionesComaFlotante.compilar(nombre, a) // fase 21D
            // fase 21A
            "heaviside" -> if (a.size == 1) u(a0) { FuncionesLogicas.heaviside(it, 0.5) } else b(a0, a[1]) { x, h -> FuncionesLogicas.heaviside(x, h) }
            "ind" -> u(a0) { if (it != 0.0) 1.0 else 0.0 }
            "isclose" -> {
                val args = a.toTypedArray()
                NodoReal { x ->
                    val v = DoubleArray(args.size) { k -> args[k].ev(x) }
                    val rtol = if (v.size >= 3) v[2] else FuncionesLogicas.RTOL_ISCLOSE
                    val atol = if (v.size == 4) v[3] else 0.0
                    if (v.any { it.isNaN() } || rtol < 0.0 || atol < 0.0) Double.NaN else if (FuncionesLogicas.cerca(v[0], v[1], rtol, atol)) 1.0 else 0.0
                }
            }
            else -> falla(pos, "«$nombre» no está disponible en una función real (necesita el módulo de matrices)")
        }
    }

    private fun agregado(a: List<NodoReal>, maximo: Boolean): NodoReal {
        val args = a.toTypedArray()
        return NodoReal { x ->
            var r = args[0].ev(x)
            for (k in 1 until args.size) {
                val v = args[k].ev(x)
                if (v.isNaN() || r.isNaN()) return@NodoReal Double.NaN
                if (if (maximo) v > r else v < r) r = v
            }
            fin(r)
        }
    }

    private companion object {
        const val MAX_LLAMADAS = 200
    }
}
