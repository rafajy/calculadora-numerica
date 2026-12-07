package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.series.MetodoSerie
import es.rafael.calcnumerica.core.series.Series
import es.rafael.calcnumerica.core.series.Termino
import es.rafael.calcnumerica.core.units.ConstantesFisicas

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Resultado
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
internal const val SIN_INCERTIDUMBRE_EN_LISTAS = "los vectores y matrices no admiten valores con incertidumbre (úsalos por separado)"

internal class Evaluador(
    private val contexto: Contexto,
    private val ctx: ContextoCalculo,
    private val ajustes: Ajustes = Ajustes(contexto.modoAngulo),
    /** Fase 19G: el valor de cada literal `a ± u` ya evaluado en esta sentencia (el mismo nodo es la misma entrada, también en un sumatorio). */
    private val literales: java.util.IdentityHashMap<Nodo, Valor.Incierto> = java.util.IdentityHashMap(),
    /** Fase 19G: en una muestra de Monte Carlo, el valor muestreado de cada entrada (por su id); `null` fuera de Monte Carlo. */
    private val muestra: Map<Long, Double>? = null,
) {
    private var locales: Map<String, Valor> = emptyMap()
    private var profundidad = 0
    private val cacheVariables = HashMap<String, Valor>()
    private val cacheLlamadas = HashMap<ClaveLlamada, Valor>()

    /** Cuántos números aleatorios (o `seed`) ha sorteado esta sentencia (fase 19F): una llamada que sortea no se memoriza y una variable que sortea guarda el valor. */
    var sorteos = 0
        private set

    /** Las entradas con incertidumbre que han nacido en esta sentencia (fase 19G): una variable que las crea guarda su valor, no su expresión. */
    val fuentesCreadas = ArrayList<es.rafael.calcnumerica.core.common.Fuente>()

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
                val v = Magnitudes.normalizar(evaluar(n.operando), ajustes.modoAngulo)
                if (v is Valor.Incierto) return Incertidumbre.signo(n.op == OpUnario.NEG, v, n.pos)
                if (v is Valor.Magnitud) return Magnitudes.signo(n.op == OpUnario.NEG, v, n.pos)
                sinEtiquetasSiHaceFalta(if (n.op == OpUnario.NEG) Operaciones.negar(v, n.pos) else Operaciones.positivo(v, n.pos))
            }
            is Postfijo -> {
                val v = Magnitudes.normalizar(evaluar(n.operando), ajustes.modoAngulo)
                if (v is Valor.Incierto) {
                    if (n.op == OpPostfijo.PORCENTAJE) return Incertidumbre.porcentaje(v, n.pos)
                    falla(n.pos, "el factorial no admite valores con incertidumbre (solo tiene sentido con enteros)")
                }
                if (v is Valor.Magnitud) {
                    if (n.op == OpPostfijo.PORCENTAJE) return Magnitudes.porcentaje(v, n.pos)
                    falla(n.pos, "el factorial necesita un número sin unidades (${Magnitudes.texto(v)})")
                }
                sinEtiquetasSiHaceFalta(if (n.op == OpPostfijo.FACTORIAL) Operaciones.factorial(v, n.pos) else Operaciones.porcentaje(v, n.pos))
            }
            is ConUnidad -> {
                val v = n.operando?.let { evaluar(it) }
                val u = Magnitudes.leer(n.unidad, n.pos)
                if (v is Valor.Incierto) Incertidumbre.conUnidad(v, u, n.pos) else Magnitudes.literal(v, u, n.pos)
            }
            is Conversion -> {
                val v = evaluar(n.operando)
                val u = Magnitudes.leer(n.unidad, n.pos + n.longitudFlecha())
                if (v is Valor.Incierto) Incertidumbre.convertir(v, u, n.pos, ajustes.modoAngulo) else Magnitudes.convertir(v, u, n.pos, ajustes.modoAngulo)
            }
            is ConIncertidumbre -> literalIncierto(n)
            is Llamada -> llamada(n)
            is LiteralLista -> literal(n)
            is Indexado -> indexado(n)
            is Comparacion -> comparacion(n)
            is Logico -> {
                // cortocircuito: «x > 0 and ln(x) < 1» no evalúa ln(x) si x ≤ 0
                val a = FuncionesLogicas.verdad(n.op.simbolo, evaluar(n.izq), n.pos)
                val r = if (n.op == OpLogico.Y) a && FuncionesLogicas.verdad(n.op.simbolo, evaluar(n.der), n.pos)
                else a || FuncionesLogicas.verdad(n.op.simbolo, evaluar(n.der), n.pos)
                FuncionesLogicas.booleano(r, ajustes)
            }
            is Negacion -> FuncionesLogicas.booleano(!FuncionesLogicas.verdad("not", evaluar(n.operando), n.pos), ajustes)
            is Binario -> throw IllegalStateException("los binarios se evalúan en binario()")
        }
    }

    // ---------- comparaciones y condiciones (fase 21A) ----------

    /** Avisos de la sentencia (fase 21A: un `==` entre números que solo difieren por el redondeo). */
    val avisos = ArrayList<String>()

    /** Un lado de una comparación: un número real (una magnitud, en SI con su dimensión), o un complejo solo para == y !=. */
    private fun comparable(v: Valor, op: OpComparacion, pos: Int): Valor = when (val w = Magnitudes.normalizar(v, ajustes.modoAngulo)) {
        is Valor.Escalar -> w
        is Valor.Magnitud -> if (w.dimension.esAdimensional && !w.angulo) Valor.Escalar(w.valor) else w
        is Valor.Complejo -> if (op == OpComparacion.IGUAL || op == OpComparacion.DISTINTO) w
            else falla(pos, "los números complejos no se pueden ordenar (con «${op.simbolo}»): compara su módulo, abs(z), o sus partes re(z) e im(z)")
        is Valor.Incierto -> falla(pos, "una comparación no admite valores con incertidumbre: compara sus valores centrales")
        is Valor.Vector, is Valor.Matriz -> falla(pos, "«${op.simbolo}» compara números, no ${Tipos.nombre(w)}: compara sus elementos")
        else -> falla(pos, "«${op.simbolo}» compara números, no ${Tipos.nombre(w)}")
    }

    private fun comparacion(n: Comparacion): Valor {
        val a = comparable(evaluar(n.izq), n.op, n.pos)
        val b = comparable(evaluar(n.der), n.op, n.pos)
        if (a is Valor.Magnitud || b is Valor.Magnitud) {
            val ma = a as? Valor.Magnitud
            val mb = b as? Valor.Magnitud
            if (ma == null || mb == null || ma.dimension != mb.dimension || ma.angulo != mb.angulo) {
                falla(n.pos, "no se pueden comparar ${if (ma != null) Magnitudes.texto(ma) else "un número sin unidades"} y ${if (mb != null) Magnitudes.texto(mb) else "un número sin unidades"}: deben tener la misma dimensión")
            }
            return FuncionesLogicas.booleano(comparar(n.op, ma.valor, mb.valor), ajustes)
        }
        if (a is Valor.Complejo || b is Valor.Complejo) {
            val (ar, ai) = partes(a)
            val (br, bi) = partes(b)
            val iguales = ar == br && ai == bi
            return FuncionesLogicas.booleano(if (n.op == OpComparacion.IGUAL) iguales else !iguales, ajustes)
        }
        val x = (a as Valor.Escalar).valor
        val y = (b as Valor.Escalar).valor
        if ((n.op == OpComparacion.IGUAL || n.op == OpComparacion.DISTINTO) && x != y &&
            FuncionesLogicas.cerca(x, y, FuncionesLogicas.CERCA_REDONDEO, 0.0)
        ) {
            avisos.add(
                "${Mat.texto(x)} y ${Mat.texto(y)} no son iguales en coma flotante (difieren en ${Mat.texto(kotlin.math.abs(x - y))}): " +
                    "los decimales como 0,1 no se guardan exactos en binario. Para comparar con tolerancia usa isclose(a, b)",
            )
        }
        return FuncionesLogicas.booleano(comparar(n.op, x, y), ajustes)
    }

    private fun partes(v: Valor): Pair<Double, Double> = when (v) {
        is Valor.Complejo -> v.re to v.im
        else -> (v as Valor.Escalar).valor to 0.0
    }

    private fun comparar(op: OpComparacion, x: Double, y: Double): Boolean = when (op) {
        OpComparacion.MENOR -> x < y
        OpComparacion.MENOR_IGUAL -> x <= y
        OpComparacion.MAYOR -> x > y
        OpComparacion.MAYOR_IGUAL -> x >= y
        OpComparacion.IGUAL -> x == y
        OpComparacion.DISTINTO -> x != y
    }

    /** `if(c, a, b)` y `piecewise(c1, v1, …[, otro])`: solo se evalúa la rama elegida. */
    private fun condicional(n: Llamada): Valor {
        val nombre = n.nombre
        Funciones.comprobarAridad(Funciones.buscar(nombre)!!, n.args.size, n.pos)
        val args = n.args
        var k = 0
        while (k + 1 < args.size) {
            if (FuncionesLogicas.verdad(nombre, evaluar(args[k]), args[k].pos)) return evaluar(args[k + 1])
            k += 2
        }
        if (k < args.size) return evaluar(args[k])
        falla(n.pos, "«$nombre»: no se cumple ninguna condición y no hay valor para «en otro caso» (añádelo al final: $nombre(…, valor))")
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
                when {
                    b.elemento && (acumulado is Valor.Vector || acumulado is Valor.Matriz || derecho is Valor.Vector || derecho is Valor.Matriz) ->
                        Operaciones.elemento(b.op, acumulado, derecho, b.pos) // fase 25A: .*, ./ y .^
                    esExponencial(b) -> exponencial(derecho, b.pos)
                    else -> operar(b.op, acumulado, derecho, b.pos)
                },
            )
        }
        return acumulado
    }

    /** Un operador binario: con incertidumbre, su propagación; con magnitudes, su aritmética con dimensiones; si no, la de siempre. */
    private fun operar(op: OpBinario, a: Valor, b: Valor, pos: Int): Valor {
        if (a is Valor.Incierto || b is Valor.Incierto) return Incertidumbre.operar(op, a, b, pos, ajustes.modoAngulo)
        return Magnitudes.aplicar(op, a, b, pos, ajustes.modoAngulo) ?: Operaciones.aplicar(op, a, b, pos)
    }

    /** `e^x`: exp(x), también con incertidumbre. */
    private fun exponencial(x: Valor, pos: Int): Valor {
        val v = Incertidumbre.normalizar(x, ajustes.modoAngulo)
        if (v is Valor.Incierto) return Incertidumbre.funcion("exp", Funciones.buscar("exp")!!, listOf(v), pos, ajustes)
        return Funciones.exp(x.soloNumero(pos), pos)
    }

    /**
     * `a ± u` (fase 19G): una entrada nueva la primera vez que se evalúa este nodo en la sentencia; después, la misma (en un sumatorio o una función
     * llamada dos veces es la misma constante). En una muestra de Monte Carlo, su valor muestreado.
     */
    private fun literalIncierto(n: ConIncertidumbre): Valor {
        val previo = literales[n]
        val v = if (previo != null) previo else {
            val a = Magnitudes.normalizar(evaluar(n.valor), ajustes.modoAngulo).let { if (it is Valor.Magnitud && it.dimension.esAdimensional && !it.angulo) Valor.Escalar(it.valor) else it }
            val u = evaluar(n.incertidumbre)
            val nuevo = Incertidumbre.literal(a, u, n.pos, contexto.nuevaFuente())
            literales[n] = nuevo
            fuentesCreadas.add(nuevo.fuentes.single())
            nuevo
        }
        return muestrear(v)
    }

    /** En una muestra de Monte Carlo, un valor con incertidumbre que llega de fuera de la expresión (una variable, Ans, un parámetro) se muestrea. */
    private fun muestrear(v: Valor): Valor {
        val m = muestra ?: return v
        return if (v is Valor.Incierto) Incertidumbre.enMuestra(v, m) else v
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

    private fun identificador(nombre: String, pos: Int): Valor = muestrear(identificadorBase(nombre, pos))

    private fun identificadorBase(nombre: String, pos: Int): Valor {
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
        ConstantesFisicas.buscar(nombre)?.let { return Magnitudes.constante(it) }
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
        contexto.programa(nombre)?.let { p -> return Programas.llamar(p, n.args.map { evaluar(it) }, contexto, ctx, n.pos, 0) } // fase 27J
        n.indiceLigado()?.let { k ->
            return when {
                nombre == "map" || nombre == "filter" -> mapear(n, k) // fase 25A
                nombre in FuncionesMetodos.NOMBRES -> metodo(n, k)
                else -> sumatorio(n, k)
            }
        }
        if ((nombre == "sum" || nombre == "prod") && n.args.size == 4) {
            falla(n.args[1].pos, "«$nombre»: el 2.º argumento es el NOMBRE del índice, como en $nombre(k^2, k, 1, 10)")
        }
        if (FuncionesMetodos.admite(nombre, n.args.size)) falla(n.args[1].pos, FuncionesMetodos.errorNombre(nombre))
        if (nombre in FuncionesIncertidumbre.NOMBRES) return monteCarlo(n)
        if (nombre in FuncionesLogicas.PEREZOSAS) return condicional(n)
        if (nombre in FuncionesAleatorias.NOMBRES) {
            // fase 19F: rand, randn, randi y seed usan el generador de la sesión
            Funciones.comprobarAridad(Funciones.buscar(nombre)!!, n.args.size, n.pos)
            val args = n.args.map { evaluar(it) }
            sorteos++
            return FuncionesAleatorias.llamar(nombre, args, n.pos, contexto)
        }
        if (nombre == "norm" && n.args.size == 2 && FuncionesMetodos.infinito(n.args[1], ::esConocido) == Double.POSITIVE_INFINITY) {
            // norm(v, inf): el 2.º argumento es la norma ∞ (si «inf» no es un nombre del proyecto)
            return Valor.Escalar(FuncionesVectores.norma(evaluar(n.args[0]), Double.POSITIVE_INFINITY, n.pos))
        }
        Funciones.buscar(nombre)?.let { f ->
            Funciones.comprobarAridad(f, n.args.size, n.pos)
            val args = n.args.map { Incertidumbre.normalizar(evaluar(it), ajustes.modoAngulo) }
            if (args.any { it is Valor.Incierto }) return Incertidumbre.funcion(nombre, f, args, n.pos, ajustes)
            if (args.any { it is Valor.Magnitud }) return Magnitudes.funcion(nombre, args, n.pos)
            // fase 25A: sin(v), sqrt(A), mod(v, 3)… elemento a elemento
            if (nombre in FuncionesElemento.NOMBRES && args.any { it is Valor.Vector || it is Valor.Matriz }) return FuncionesElemento.aplicar(f, args, n.pos, ajustes)
            val r = f.cuerpo(args, n.pos, ajustes)
            FuncionesEnteras.aviso(nombre, args, r)?.let { avisos.add(it) } // fase 21C: rat(x) aproximado
            return sinEtiquetasSiHaceFalta(r)
        }
        if (Nombres.esConstante(nombre) || Nombres.esDeSesion(nombre) || contexto.variable(nombre) != null) return productoImplicito(n)
        throw ErrorEvaluacion(ErrorNumerico.NombreNoDefinido(n.pos, nombre, null))
    }

    private fun argumentos(k: Int) = if (k == 1) "1 argumento" else "$k argumentos"

    // ---------- sum y prod (fase 17D) ----------

    /** El cuerpo con el índice [k] valiendo [valor] (además de los locales que ya hubiera). */
    private fun conIndice(cuerpo: Nodo, k: String, valor: Long): Valor {
        val guardados = locales
        locales = guardados + (k to Valor.Escalar(valor.toDouble()))
        try {
            return evaluar(cuerpo)
        } finally {
            locales = guardados
        }
    }

    /**
     * Fase 25A: `map(expr, k, v)` (la expresión con k valiendo cada elemento de v) y `filter(cond, k, v)` (los elementos que cumplen la
     * condición); k es local, como el índice de un sumatorio.
     */
    private fun mapear(n: Llamada, k: String): Valor {
        val nombre = n.nombre
        if (Nombres.esConstante(k) || Nombres.esDeSesion(k)) falla(n.args[1].pos, "«$k» no puede ser el nombre del elemento de «$nombre»")
        val v = evaluar(n.args[2])
        val xs = when {
            v is Valor.Vector -> v.aArray()
            v is Valor.Matriz && (v.filas == 1 || v.columnas == 1) -> v.aArray()
            else -> falla(n.args[2].pos, "«$nombre»: el 3.er argumento debe ser un vector, no ${Tipos.nombre(v)}")
        }
        val guardados = locales
        val r = ArrayList<Double>(xs.size)
        try {
            for ((i, x) in xs.withIndex()) {
                ctx.punto()
                locales = guardados + (k to Valor.Escalar(x))
                val y = evaluar(n.args[0])
                val num = (y as? Valor.Escalar)?.valor ?: falla(n.args[0].pos, "«$nombre», elemento ${i + 1}: la expresión debe dar un número, no ${Tipos.nombre(y)}")
                if (nombre == "map") r.add(num) else if (num != 0.0) r.add(x)
            }
        } finally {
            locales = guardados
        }
        if (r.isEmpty()) falla(n.pos, "«filter»: ningún elemento cumple la condición (un vector no puede estar vacío)")
        return Valor.Vector(r.toDoubleArray())
    }

    private fun limiteEntero(n: Nodo, que: String, nombre: String): Long {
        val v = evaluar(n)
        val x = (v as? Valor.Escalar)?.valor ?: falla(n.pos, "«$nombre»: $que debe ser un número entero, no ${Tipos.nombre(v)}")
        if (x != kotlin.math.floor(x) || kotlin.math.abs(x) > 9e15) falla(n.pos, "«$nombre»: $que debe ser un número entero")
        return x.toLong()
    }

    /**
     * Σ o Π del cuerpo para k = desde…hasta. Con números reales, suma compensada; con complejos, vectores o matrices, la aritmética general. `sum`
     * hasta `inf` es una serie infinita, que se acelera ([Series.infinita]) y que, si no se estabiliza, es un error.
     */
    private fun sumatorio(n: Llamada, k: String): Valor {
        val nombre = n.nombre
        val producto = nombre == "prod"
        if (Nombres.esConstante(k) || Nombres.esDeSesion(k) || k == "inf") falla(n.args[1].pos, "«$k» no puede ser el índice de «$nombre»")
        val cuerpo = n.args[0]
        val desde = limiteEntero(n.args[2], "el inicio", nombre)
        val hastaNodo = n.args[3]
        if (hastaNodo is Identificador && hastaNodo.nombre == "inf" && !esConocido("inf")) {
            if (producto) falla(hastaNodo.pos, "«prod» necesita un final finito (solo las sumas pueden llegar a inf)")
            // un término que no se puede calcular lejos (fact(171) desborda) cuenta como no definido; si ocurre al principio, se da su error
            var primerError: ErrorNumerico? = null
            val termino = Termino { kk ->
                try {
                    (conIndice(cuerpo, k, kk) as? Valor.Escalar)?.valor ?: Double.NaN
                } catch (e: ErrorEvaluacion) {
                    if (primerError == null) primerError = e.error
                    Double.NaN
                }
            }
            val r = Series.infinita(termino, desde, MetodoSerie.AUTOMATICO, 1e-10, ctx)
            return when (r) {
                is Resultado.Exito -> Valor.Escalar(r.valor.valor)
                is Resultado.Fallo -> {
                    val e = primerError
                    if (r.error is ErrorNumerico.FuncionNoDefinida && e != null) throw ErrorEvaluacion(e)
                    falla(n.pos, "«sum» hasta inf: ${r.error.mensaje}")
                }
            }
        }
        val hasta = limiteEntero(hastaNodo, "el final", nombre)
        if (hasta < desde) return Valor.Escalar(if (producto) 1.0 else 0.0)
        if (hasta - desde >= Series.MAX_TERMINOS_FINITA) falla(n.pos, "«$nombre»: como mucho ${Series.MAX_TERMINOS_FINITA} términos")
        var real = true
        var s = if (producto) 1.0 else 0.0
        var c = 0.0
        var general: Valor? = null
        for (kk in desde..hasta) {
            val v = conIndice(cuerpo, k, kk)
            if (real && v is Valor.Escalar) {
                val a = v.valor
                if (producto) s *= a else {
                    val t = s + a
                    c += if (kotlin.math.abs(s) >= kotlin.math.abs(a)) (s - t) + a else (a - t) + s
                    s = t
                }
            } else {
                if (real) { general = Valor.Escalar(s + c); real = false }
                general = operar(if (producto) OpBinario.MULT else OpBinario.SUMA, general!!, v, n.pos)
            }
        }
        return if (real) Valor.Escalar(Mat.finito(s + c, n.pos)) else general!!
    }

    // ---------- solve, integral y deriv (fase 19A) ----------

    /** Lo que dio el último método de la sentencia (el más externo termina el último): el intérprete lo usa para el error estimado. */
    var ultimaSalidaMetodo: SalidaMetodo? = null
        private set

    /** Un límite o punto de un método: un número real; en `integral`, también `inf` o `-inf`. */
    private fun numeroDeMetodo(n: Nodo, nombre: String, que: String, infinito: Boolean): Double {
        if (infinito) FuncionesMetodos.infinito(n, ::esConocido)?.let { return it }
        val v = Magnitudes.normalizar(evaluar(n), ajustes.modoAngulo)
        val x = (v as? Valor.Escalar)?.valor ?: falla(n.pos, "«$nombre»: $que debe ser un número real, no ${Tipos.nombre(v)}")
        if (!x.isFinite()) falla(n.pos, "«$nombre»: $que debe ser un número finito")
        return x
    }

    /**
     * `solve`, `integral` o `deriv` con la variable ligada [k]: la expresión se evalúa con k valiendo cada punto que pide el método (además de los
     * locales que ya hubiera) y debe dar un número real; si no, el método la trata como no definida en ese punto.
     */
    private fun metodo(n: Llamada, k: String): Valor {
        val nombre = n.nombre
        if (Nombres.esConstante(k) || Nombres.esDeSesion(k) || k == "inf") falla(n.args[1].pos, "«$k» no puede ser la variable de «$nombre»")
        val que = when (nombre) {
            "solve" -> if (n.args.size == 4) listOf("el extremo a", "el extremo b") else listOf("el punto inicial")
            "integral" -> listOf("el límite inferior", "el límite superior")
            "laplace" -> listOf("s")
            "ilaplace" -> listOf("t")
            else -> if (n.args.size == 4) listOf("el punto", "el orden") else listOf("el punto")
        }
        if (nombre == "ilaplace") noAnaliticaParaTalbot(n, k)
        if (FuncionesAleatorias.usaAzar(n.args[0], contexto)) {
            falla(n.args[0].pos, "«$nombre»: la expresión usa números aleatorios (rand, randn, randi…): cada evaluación daría otro valor")
        }
        val numeros = DoubleArray(n.args.size - 2) { j -> numeroDeMetodo(n.args[j + 2], nombre, que[j], nombre == "integral") }
        val cuerpo = n.args[0]
        // un error de la expresión (un nombre que no existe…) se da tal cual si el método falla por él
        var primerError: ErrorNumerico? = null
        var conIncertidumbre = false
        val guardados = locales
        val f = es.rafael.calcnumerica.core.roots.FuncionEscalar { x ->
            locales = guardados + (k to Valor.Escalar(x))
            try {
                when (val v = Magnitudes.normalizar(evaluar(cuerpo), ajustes.modoAngulo)) {
                    is Valor.Escalar -> v.valor
                    is Valor.Incierto -> { conIncertidumbre = true; Double.NaN }
                    else -> Double.NaN
                }
            } catch (e: ErrorEvaluacion) {
                if (primerError == null) primerError = e.error
                Double.NaN
            } finally {
                locales = guardados
            }
        }
        // ilaplace: F en s complejos (Talbot) y reales (Stehfest, la comparación)
        val fc = if (nombre != "ilaplace") null else es.rafael.calcnumerica.core.transform.FuncionDeS { re, im ->
            locales = guardados + (k to Valor.Complejo(re, im))
            try {
                when (val v = Magnitudes.normalizar(evaluar(cuerpo), ajustes.modoAngulo)) {
                    is Valor.Escalar -> if (v.valor.isFinite()) doubleArrayOf(v.valor, 0.0) else null
                    is Valor.Complejo -> if (v.re.isFinite() && v.im.isFinite()) doubleArrayOf(v.re, v.im) else null
                    is Valor.Incierto -> { conIncertidumbre = true; null }
                    else -> null
                }
            } catch (e: ErrorEvaluacion) {
                if (primerError == null) primerError = e.error
                null
            } finally {
                locales = guardados
            }
        }
        val saltos = if (nombre == "integral") saltosDe(cuerpo, k, numeros) else DoubleArray(0)
        val (salida, fallo) = FuncionesMetodos.calcular(nombre, f, numeros, ctx, fc, saltos)
        if (conIncertidumbre) {
            falla(n.args[0].pos, "«$nombre» no admite valores con incertidumbre en la expresión: el método no la propagaría (usa su valor central)")
        }
        if (salida == null) {
            // un nombre que no existe o una expresión mal escrita se dicen tal cual; un punto fuera del dominio, con el mensaje del método
            val e = primerError
            if (fallo!!.noDefinida && (e is ErrorNumerico.NombreNoDefinido || e is ErrorNumerico.DependenciaCircular)) throw ErrorEvaluacion(e)
            falla(n.pos, "«$nombre»: ${fallo.texto}")
        }
        ultimaSalidaMetodo = salida
        return Valor.Escalar(Mat.finito(salida.valor, n.pos))
    }

    /**
     * Fase 21A: los saltos que declaran las condiciones del cuerpo de `integral` en (a, b) (`heaviside(x − 1)` en 1), para usarlos como puntos
     * especiales. Se compila el cuerpo con la variable [k] y los locales numéricos fijos; si no se puede compilar (usa complejos, vectores…), no
     * hay saltos declarados y el método adaptativo se las arregla solo.
     */
    private fun saltosDe(cuerpo: Nodo, k: String, numeros: DoubleArray): DoubleArray {
        val a = numeros[0]
        val b = numeros[1]
        if (!a.isFinite() || !b.isFinite() || a == b) return DoubleArray(0)
        val fijas = locales.filter { (nombre, v) -> nombre != k && v is Valor.Escalar }
        val variables = listOf(k) + fijas.keys
        val fr = (CompiladorReal.compilarNodo(cuerpo, variables, contexto, ajustes.modoAngulo) as? Analizado.Ok)?.valor ?: return DoubleArray(0)
        if (!fr.tieneSaltos) return DoubleArray(0)
        val resto = DoubleArray(variables.size - 1) { j -> (fijas.getValue(variables[j + 1]) as Valor.Escalar).valor }
        return fr.saltos(minOf(a, b), maxOf(a, b), resto)
    }

    /** `ilaplace` evalúa F en s complejos: si F usa algo que no es analítico (`abs`, `floor`…), Talbot no vale y se dice antes de calcular. */
    private fun noAnaliticaParaTalbot(n: Llamada, k: String) {
        val informe = Analiticidad.analizarNodo(n.args[0], locales.keys + k, contexto)
        if (!informe.analitica) {
            falla(n.args[0].pos, "«ilaplace»: F(s) usa ${informe.noAnaliticas.joinToString(", ")}, que no es analítica; Talbot evalúa F en s complejos (el módulo Transformada de Laplace tiene Stehfest, que solo usa s reales)")
        }
    }

    /** `x(2)` con `x` variable: es el producto x·2. */
    private fun productoImplicito(n: Llamada): Valor {
        val izquierdo = identificador(n.nombre, n.pos)
        if (izquierdo is Valor.FuncionTabulada) return tabulada(n, izquierdo)
        if (n.args.size != 1) falla(n.pos, "«${n.nombre}» es una variable, no una función (para multiplicar usa *)")
        return operar(OpBinario.MULT, izquierdo, evaluar(n.args[0]), n.pos)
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
        val antes = sorteos
        val resultado = enMarco(f.nombre, pos, f.parametros.zip(args).toMap()) { evaluar(f.cuerpo) }
        // una función que sortea (f(t) = t + rand()) da otro valor en cada llamada: no se memoriza
        if (cacheLlamadas.size < MAX_CACHE && sorteos == antes) cacheLlamadas[clave] = resultado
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
                        is Valor.Incierto -> falla(n.pos, SIN_INCERTIDUMBRE_EN_LISTAS)
                        else -> falla(n.pos, "los elementos de una matriz deben ser números")
                    }
                }
            }
            return Valor.Matriz(filas.size, filas[0].size, filas.flatten().toDoubleArray())
        }
        val elementos = n.filas[0].map { evaluar(it) }
        return when {
            elementos.all { it is Valor.Escalar } -> Valor.Vector(DoubleArray(elementos.size) { (elementos[it] as Valor.Escalar).valor })
            elementos.any { it is Valor.Incierto } -> falla(n.pos, SIN_INCERTIDUMBRE_EN_LISTAS)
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

    // ---------- Monte Carlo (fase 19G) ----------

    /**
     * `mc(expr[, n])`: [expr] con su propagación lineal y la comprobación de Monte Carlo ([MonteCarloIncertidumbre]): se vuelve a evaluar [expr] en
     * cada muestra con un evaluador nuevo (sin las cachés de esta sentencia), con los mismos literales y con las entradas muestreadas.
     */
    private fun monteCarlo(n: Llamada): Valor {
        Funciones.comprobarAridad(Funciones.buscar("mc")!!, n.args.size, n.pos)
        if (muestra != null) falla(n.pos, "«mc» no se puede anidar ni usar dentro de otro «mc»")
        var anidado = false
        n.args[0].recorrer { if (it is Llamada && it.nombre in FuncionesIncertidumbre.NOMBRES) anidado = true }
        if (anidado) falla(n.pos, "«mc» no se puede anidar ni usar dentro de otro «mc»")
        val muestras = if (n.args.size == 2) {
            val x = (evaluar(n.args[1]) as? Valor.Escalar)?.valor
            if (x == null || x != floor(x) || x < MonteCarloIncertidumbre.MIN_MUESTRAS || x > MonteCarloIncertidumbre.MAX_MUESTRAS) {
                falla(n.args[1].pos, "«mc»: el número de muestras debe ser un entero de ${MonteCarloIncertidumbre.MIN_MUESTRAS} a ${MonteCarloIncertidumbre.MAX_MUESTRAS}")
            }
            x.toInt()
        } else {
            MonteCarloIncertidumbre.MUESTRAS
        }
        val cuerpo = n.args[0]
        val v = Incertidumbre.normalizar(evaluar(cuerpo), ajustes.modoAngulo) as? Valor.Incierto
            ?: falla(cuerpo.pos, "«mc»: la expresión no tiene incertidumbre (escribe sus entradas como valor±u)")
        val externos = locales
        val resumen = MonteCarloIncertidumbre.comprobar(v, muestras, ctx) { m ->
            val e = Evaluador(contexto, ctx, ajustes, literales, m)
            e.locales = externos
            Incertidumbre.normalizar(e.evaluar(cuerpo), ajustes.modoAngulo)
        }
        return v.conMonteCarlo(resumen)
    }

    private companion object {
        const val MAX_LLAMADAS = 200
        const val MAX_NIVELES_EN_MENSAJE = 3
        const val MAX_CACHE = 10_000
    }
}
