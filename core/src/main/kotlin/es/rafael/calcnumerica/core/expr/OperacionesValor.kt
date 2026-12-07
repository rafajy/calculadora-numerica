package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.LU
import kotlin.math.abs
import kotlin.math.floor

/** Cómo se nombra el tipo de un valor en los mensajes de error. */
internal object Tipos {
    fun nombre(v: Valor): String = when (v) {
        is Valor.Escalar -> "un número"
        is Valor.Vector -> "un vector"
        is Valor.Matriz -> "una matriz"
        is Valor.Complejo -> "un número complejo"
        is Valor.FuncionDefinida -> "una función"
        is Valor.FuncionTabulada -> "una función tabulada"
        is Valor.Magnitud -> "una magnitud con unidad"
        is Valor.Incierto -> "un valor con incertidumbre"
        else -> "un valor de otro tipo"
    }
}

internal const val SIN_COMPLEJOS_EN_MATRICES = "los vectores y matrices complejos no están disponibles"

/**
 * Aritmética del lenguaje sobre [Valor]: números reales y complejos, vectores y matrices reales.
 *
 * Los reales siguen siendo IEEE-754 puros (`0.1+0.2` = 0.30000000000000004); la etiqueta [Exacto] viaja
 * al lado y NUNCA cambia un valor. Un complejo cuya parte imaginaria es 0 vuelve a ser real (`i·i = -1`).
 * Las operaciones elemento a elemento exigen mismo tamaño; el producto de matrices, tamaños compatibles.
 * Las operaciones avanzadas (inversa, descomposiciones) llegan con el módulo de matrices (fase 6).
 */
internal object Operaciones {
    private val CIEN = Exacto.racional(100, 1)

    fun aplicar(op: OpBinario, a: Valor, b: Valor, pos: Int): Valor = when (op) {
        OpBinario.SUMA -> sumar(a, b, pos)
        OpBinario.RESTA -> restar(a, b, pos)
        OpBinario.MULT -> multiplicar(a, b, pos)
        OpBinario.DIV -> dividir(a, b, pos)
        OpBinario.POT -> potencia(a, b, pos)
    }

    private fun escalar(r: Double, pos: Int, exacto: Exacto? = null): Valor = Valor.Escalar(Mat.finito(r, pos), exacto)

    private fun comprobar(datos: DoubleArray, pos: Int): DoubleArray {
        for (x in datos) Mat.finito(x, pos)
        return datos
    }

    private fun vector(datos: DoubleArray, pos: Int): Valor = Valor.Vector(comprobar(datos, pos))
    private fun matriz(f: Int, c: Int, datos: DoubleArray, pos: Int): Valor = Valor.Matriz(f, c, comprobar(datos, pos))

    private fun dimensiones(m: Valor.Matriz) = "${m.filas}×${m.columnas}"

    private fun producto(a: Exacto?, b: Exacto?) = ExactoOps.multiplicar(a, b)

    /** Suma o resta elemento a elemento de dos vectores o dos matrices del mismo tamaño. */
    private fun combinar(verbo: String, a: Valor, b: Valor, pos: Int, f: (Double, Double) -> Double): Valor = when {
        a is Valor.Vector && b is Valor.Vector -> {
            if (a.tamano != b.tamano) falla(pos, "los tamaños no coinciden (${a.tamano} y ${b.tamano})")
            vector(DoubleArray(a.tamano) { f(a[it], b[it]) }, pos)
        }
        a is Valor.Matriz && b is Valor.Matriz -> {
            if (a.filas != b.filas || a.columnas != b.columnas) {
                falla(pos, "los tamaños no coinciden (${dimensiones(a)} y ${dimensiones(b)})")
            }
            val x = a.aArray()
            val y = b.aArray()
            matriz(a.filas, a.columnas, DoubleArray(x.size) { f(x[it], y[it]) }, pos)
        }
        else -> falla(pos, "no se puede $verbo ${Tipos.nombre(a)} y ${Tipos.nombre(b)}")
    }

    fun sumar(a: Valor, b: Valor, pos: Int): Valor = when {
        a is Valor.Escalar && b is Valor.Escalar -> escalar(a.valor + b.valor, pos, ExactoOps.sumar(a.exacto, b.exacto))
        esNumero(a) && esNumero(b) -> valorDeCx(
            FuncionesComplejas.sumar(a.aCx(), b.aCx()),
            ExactoOps.sumar(exactoRe(a), exactoRe(b)), ExactoOps.sumar(exactoIm(a), exactoIm(b)), pos,
        )
        else -> difundir(a, b, pos) { x, y -> x + y } ?: combinar("sumar", a, b, pos) { x, y -> x + y }
    }

    /** Fase 25A: un escalar real con un vector o una matriz se combina con cada elemento (null si no es el caso). */
    private fun difundir(a: Valor, b: Valor, pos: Int, f: (Double, Double) -> Double): Valor? = when {
        a is Valor.Escalar && (b is Valor.Vector || b is Valor.Matriz) -> forma(b, pos) { f(a.valor, it) }
        b is Valor.Escalar && (a is Valor.Vector || a is Valor.Matriz) -> forma(a, pos) { f(it, b.valor) }
        else -> null
    }

    /** Un vector o una matriz con la forma de [v] y cada elemento transformado por [g]. */
    private fun forma(v: Valor, pos: Int, g: (Double) -> Double): Valor = when (v) {
        is Valor.Vector -> vector(DoubleArray(v.tamano) { g(v[it]) }, pos)
        is Valor.Matriz -> v.aArray().let { x -> matriz(v.filas, v.columnas, DoubleArray(x.size) { g(x[it]) }, pos) }
        else -> throw IllegalArgumentException("forma de un ${Tipos.nombre(v)}")
    }

    /**
     * Fase 25A: `.*`, `./` y `.^` entre vectores o matrices del mismo tamaño, o con un escalar; entre números, lo de siempre. Un elemento que no
     * es un número real (división por cero, potencia no real) es un error que dice cuál.
     */
    fun elemento(op: OpBinario, a: Valor, b: Valor, pos: Int): Valor {
        if (esNumero(a) && esNumero(b)) return aplicar(op, a, b, pos)
        val f: (Double, Double) -> Double = when (op) {
            OpBinario.MULT -> { x, y -> x * y }
            OpBinario.DIV -> { x, y -> x / y }
            OpBinario.POT -> { x, y -> Math.pow(x, y) }
            else -> return aplicar(op, a, b, pos)
        }
        val verbo = when (op) { OpBinario.MULT -> "multiplicar"; OpBinario.DIV -> "dividir"; else -> "elevar" }
        val (xa, xb, molde) = when {
            a is Valor.Escalar && (b is Valor.Vector || b is Valor.Matriz) -> Triple(null, b.aArrayElementos(), b)
            b is Valor.Escalar && (a is Valor.Vector || a is Valor.Matriz) -> Triple(a.aArrayElementos(), null, a)
            a is Valor.Vector && b is Valor.Vector -> {
                if (a.tamano != b.tamano) falla(pos, "no se puede $verbo elemento a elemento: los tamaños no coinciden (${a.tamano} y ${b.tamano})")
                Triple(a.aArray(), b.aArray(), a)
            }
            a is Valor.Matriz && b is Valor.Matriz -> {
                if (a.filas != b.filas || a.columnas != b.columnas) falla(pos, "no se puede $verbo elemento a elemento: los tamaños no coinciden (${dimensiones(a)} y ${dimensiones(b)})")
                Triple(a.aArray(), b.aArray(), a)
            }
            else -> falla(pos, "no se puede $verbo elemento a elemento ${Tipos.nombre(a)} y ${Tipos.nombre(b)}")
        }
        val sa = (a as? Valor.Escalar)?.valor ?: 0.0
        val sb = (b as? Valor.Escalar)?.valor ?: 0.0
        val n = (xa ?: xb)!!.size
        val r = DoubleArray(n) { k ->
            val x = xa?.get(k) ?: sa
            val y = xb?.get(k) ?: sb
            if (op == OpBinario.DIV && y == 0.0) falla(pos, "división por cero en el elemento ${k + 1}")
            val v = f(x, y)
            if (v.isNaN()) falla(pos, "el elemento ${k + 1} no es un número real ($x ${if (op == OpBinario.POT) "^" else "/"} $y)")
            v
        }
        return when (molde) {
            is Valor.Vector -> vector(r, pos)
            else -> (molde as Valor.Matriz).let { matriz(it.filas, it.columnas, r, pos) }
        }
    }

    private fun Valor.aArrayElementos(): DoubleArray = when (this) {
        is Valor.Vector -> aArray()
        is Valor.Matriz -> aArray()
        else -> DoubleArray(0)
    }

    fun restar(a: Valor, b: Valor, pos: Int): Valor = when {
        a is Valor.Escalar && b is Valor.Escalar -> escalar(a.valor - b.valor, pos, ExactoOps.restar(a.exacto, b.exacto))
        esNumero(a) && esNumero(b) -> valorDeCx(
            FuncionesComplejas.restar(a.aCx(), b.aCx()),
            ExactoOps.restar(exactoRe(a), exactoRe(b)), ExactoOps.restar(exactoIm(a), exactoIm(b)), pos,
        )
        else -> difundir(a, b, pos) { x, y -> x - y } ?: combinar("restar", a, b, pos) { x, y -> x - y }
    }

    private fun escalado(a: Valor, k: Double, pos: Int, f: (Double, Double) -> Double): Valor? = when (a) {
        is Valor.Vector -> vector(DoubleArray(a.tamano) { f(a[it], k) }, pos)
        is Valor.Matriz -> matriz(a.filas, a.columnas, a.aArray().map { f(it, k) }.toDoubleArray(), pos)
        else -> null
    }

    fun multiplicar(a: Valor, b: Valor, pos: Int): Valor {
        if (a is Valor.Escalar && b is Valor.Escalar) return escalar(a.valor * b.valor, pos, producto(a.exacto, b.exacto))
        if (esNumero(a) && esNumero(b)) {
            val ar = exactoRe(a)
            val ai = exactoIm(a)
            val br = exactoRe(b)
            val bi = exactoIm(b)
            return valorDeCx(
                FuncionesComplejas.multiplicar(a.aCx(), b.aCx()),
                ExactoOps.restar(producto(ar, br), producto(ai, bi)),
                ExactoOps.sumar(producto(ar, bi), producto(ai, br)),
                pos,
            )
        }
        if (a is Valor.Escalar) escalado(b, a.valor, pos) { x, k -> x * k }?.let { return it }
        if (b is Valor.Escalar) escalado(a, b.valor, pos) { x, k -> x * k }?.let { return it }
        if (a is Valor.Matriz && b is Valor.Matriz) return producto(a, b, pos)
        if (a is Valor.Matriz && b is Valor.Vector) {
            if (a.columnas != b.tamano) {
                falla(pos, "los tamaños no son compatibles para multiplicar (${dimensiones(a)} por un vector de ${b.tamano})")
            }
            return vector(DoubleArray(a.filas) { i -> var s = 0.0; for (j in 0 until a.columnas) s += a[i, j] * b[j]; s }, pos)
        }
        falla(pos, "no se puede multiplicar ${Tipos.nombre(a)} y ${Tipos.nombre(b)}")
    }

    fun dividir(a: Valor, b: Valor, pos: Int): Valor {
        if (b is Valor.Escalar && a is Valor.Escalar) {
            if (b.valor == 0.0) falla(pos, "división por cero")
            return escalar(a.valor / b.valor, pos, ExactoOps.dividir(a.exacto, b.exacto))
        }
        if (esNumero(a) && esNumero(b)) return dividirNumeros(a, b, pos)
        if (b is Valor.Escalar && (a is Valor.Vector || a is Valor.Matriz)) {
            if (b.valor == 0.0) falla(pos, "división por cero")
            return escalado(a, b.valor, pos) { x, k -> x / k }!!
        }
        // fase 25A: un escalar entre cada elemento
        if (a is Valor.Escalar && (b is Valor.Vector || b is Valor.Matriz)) return elemento(OpBinario.DIV, a, b, pos)
        falla(pos, "no se puede dividir ${Tipos.nombre(a)} entre ${Tipos.nombre(b)}")
    }

    /** Cociente de dos números, alguno complejo. */
    private fun dividirNumeros(a: Valor, b: Valor, pos: Int): Valor {
        val zb = b.aCx()
        if (zb.re == 0.0 && zb.im == 0.0) falla(pos, "división por cero")
        val za = a.aCx()
        val ar = exactoRe(a)
        val ai = exactoIm(a)
        if (b is Valor.Escalar) { // dividir por un real: cada parte entre él (exacto, sin pasar por Smith)
            return valorDeCx(Cx(za.re / zb.re, za.im / zb.re), ExactoOps.dividir(ar, b.exacto), ExactoOps.dividir(ai, b.exacto), pos)
        }
        val br = exactoRe(b)
        val bi = exactoIm(b)
        // (a+bi)/(c+di) = ((ac+bd) + (bc−ad)i) / (c²+d²) para las etiquetas
        val modulo2 = ExactoOps.sumar(producto(br, br), producto(bi, bi))
        val re = ExactoOps.dividir(ExactoOps.sumar(producto(ar, br), producto(ai, bi)), modulo2)
        val im = ExactoOps.dividir(ExactoOps.restar(producto(ai, br), producto(ar, bi)), modulo2)
        return valorDeCx(FuncionesComplejas.dividir(za, zb), re, im, pos)
    }

    private fun producto(a: Valor.Matriz, b: Valor.Matriz, pos: Int): Valor {
        if (a.columnas != b.filas) {
            falla(pos, "los tamaños no son compatibles para multiplicar (${dimensiones(a)} por ${dimensiones(b)})")
        }
        val m = a.filas
        val n = b.columnas
        val p = a.columnas
        val x = a.aArray()
        val y = b.aArray()
        val r = DoubleArray(m * n)
        for (i in 0 until m) for (k in 0 until p) {
            val aik = x[i * p + k]
            for (j in 0 until n) r[i * n + j] += aik * y[k * n + j]
        }
        return matriz(m, n, r, pos)
    }

    // ---------- potencias ----------

    fun potencia(a: Valor, b: Valor, pos: Int): Valor {
        if (a is Valor.Escalar && b is Valor.Escalar) return potenciaReal(a, b, pos)
        if (esNumero(a) && esNumero(b)) return potenciaCompleja(a, b, pos)
        if (a is Valor.Matriz && b is Valor.Escalar) return potenciaMatriz(a, b.valor, pos)
        if (b is Valor.Complejo || a is Valor.Complejo) falla(pos, "$SIN_COMPLEJOS_EN_MATRICES: la potencia no admite números complejos con matrices")
        // fase 25A: con «^» un vector no se eleva; para cada elemento, «.^»
        if (a is Valor.Vector || b is Valor.Vector || (a is Valor.Escalar && b is Valor.Matriz)) {
            falla(pos, "la potencia con ^ no está definida para ${Tipos.nombre(a)} y ${Tipos.nombre(b)}: para elevar cada elemento usa .^")
        }
        falla(pos, "la potencia solo está definida entre números, o una matriz cuadrada elevada a un entero")
    }

    private fun enteroDe(e: Exacto?): Long? = if (e is Exacto.Racional && e.den == 1L) e.num else null

    private fun potenciaReal(a: Valor.Escalar, b: Valor.Escalar, pos: Int): Valor {
        val x = a.valor
        val y = b.valor
        if (x == 0.0 && y < 0.0) falla(pos, "división por cero (0 elevado a un exponente negativo)")
        val r = Math.pow(x, y)
        if (!r.isNaN()) {
            val n = enteroDe(b.exacto)
            return escalar(r, pos, if (n != null) ExactoOps.potenciaEntera(a.exacto, n) else null)
        }
        return potenciaNegativaNoEntera(a, b, pos)
    }

    /**
     * x^y con x < 0 e y no entero: |x|^y·(cos πy + i·sen πy), la rama principal (ln x = ln|x| + iπ).
     * Si πy es un múltiplo exacto de π/12 se usa la tabla exacta: `(−1)^0.5 = i`, no `6e-17+i`.
     */
    private fun potenciaNegativaNoEntera(a: Valor.Escalar, b: Valor.Escalar, pos: Int): Valor {
        val modulo = Math.pow(-a.valor, b.valor)
        if (modulo.isInfinite()) falla(pos, RANGO)
        val angulo = ExactoOps.multiplicar(b.exacto, Exacto.PI)
        val k = angulo?.let { TablaExacta.doceavos(it) }
        if (k != null) {
            val c = TablaExacta.cos(k)
            val s = TablaExacta.sin(k)
            return valorDeCx(
                Cx(modulo * c.valor, modulo * s.valor),
                if (c.exacto?.num == 0L) Exacto.CERO else null, if (s.exacto?.num == 0L) Exacto.CERO else null, pos,
            )
        }
        val theta = Math.PI * b.valor
        return valorDeCx(Cx(modulo * Math.cos(theta), modulo * Math.sin(theta)), null, null, pos)
    }

    private fun potenciaCompleja(a: Valor, b: Valor, pos: Int): Valor {
        val za = a.aCx()
        val zb = b.aCx()
        if (za.re == 0.0 && za.im == 0.0) {
            if (zb.re > 0.0) return Valor.Escalar(0.0, Exacto.CERO)
            if (zb.re == 0.0 && zb.im == 0.0) return Valor.Escalar(1.0, Exacto.UNO)
            falla(pos, "división por cero (0 elevado a un exponente cuya parte real no es positiva)")
        }
        if (b is Valor.Escalar && b.valor == floor(b.valor) && abs(b.valor) <= MAX_EXPONENTE_ENTERO) {
            return potenciaEnteraCompleja(a, b.valor.toInt(), pos)
        }
        return valorDeCx(FuncionesComplejas.pow(za, zb), null, null, pos)
    }

    private const val MAX_EXPONENTE_ENTERO = 1024.0

    /** z^n por cuadrados (O(log n) productos), cada uno con su etiqueta: `(1+i)^2 = 2i` exacto, `i^4 = 1`. */
    private fun potenciaEnteraCompleja(z: Valor, n: Int, pos: Int): Valor {
        if (n == 0) return Valor.Escalar(1.0, Exacto.UNO)
        var base = z
        var k = abs(n)
        var resultado: Valor? = null
        while (k > 0) {
            if (k and 1 == 1) resultado = if (resultado == null) base else multiplicar(resultado, base, pos)
            k = k shr 1
            if (k > 0) base = multiplicar(base, base, pos)
        }
        return if (n < 0) dividir(Valor.Escalar(1.0, Exacto.UNO), resultado!!, pos) else resultado!!
    }

    private fun potenciaMatriz(m: Valor.Matriz, e: Double, pos: Int): Valor {
        if (m.filas != m.columnas) falla(pos, "solo se puede elevar una matriz cuadrada")
        if (e != floor(e)) falla(pos, "el exponente de una matriz debe ser un número entero")
        if (e > 1e9 || e < -1e9) falla(pos, "el exponente es demasiado grande")
        if (e < 0) {
            // A^−k = (A⁻¹)^k: la inversa por LU con pivoteo (error claro si la matriz es singular)
            val inversa = when (val r = LU.inversa(m)) {
                is Resultado.Exito -> r.valor.inversa
                is Resultado.Fallo -> falla(pos, "la matriz no tiene inversa: ${r.error.mensaje}")
            }
            return potenciaMatriz(inversa, -e, pos)
        }
        val n = m.filas
        var resultado: Valor.Matriz = Valor.Matriz(n, n, DoubleArray(n * n) { if (it / n == it % n) 1.0 else 0.0 })
        var base = m
        var k = e.toLong()
        while (k > 0) { // exponenciación por cuadrados: O(log k) productos
            if (k and 1L == 1L) resultado = producto(resultado, base, pos) as Valor.Matriz
            k = k shr 1
            if (k > 0) base = producto(base, base, pos) as Valor.Matriz
        }
        return resultado
    }

    // ---------- signo, factorial, porcentaje ----------

    fun negar(a: Valor, pos: Int): Valor = when (a) {
        is Valor.Escalar -> escalar(-a.valor, pos, ExactoOps.negar(a.exacto))
        is Valor.Complejo -> valorDeCx(Cx(-a.re, -a.im), ExactoOps.negar(a.exactoRe), ExactoOps.negar(a.exactoIm), pos)
        is Valor.Vector -> vector(DoubleArray(a.tamano) { -a[it] }, pos)
        is Valor.Matriz -> matriz(a.filas, a.columnas, a.aArray().map { -it }.toDoubleArray(), pos)
        else -> falla(pos, "no se puede cambiar el signo de ${Tipos.nombre(a)}")
    }

    fun positivo(a: Valor, pos: Int): Valor = when (a) {
        is Valor.Escalar, is Valor.Complejo, is Valor.Vector, is Valor.Matriz -> a
        else -> falla(pos, "no se puede aplicar un signo a ${Tipos.nombre(a)}")
    }

    fun factorial(a: Valor, pos: Int): Valor =
        if (a is Valor.Escalar) Valor.Escalar(Mat.factorial(a.valor, pos))
        else falla(pos, "el factorial solo admite números reales enteros")

    fun porcentaje(a: Valor, pos: Int): Valor =
        if (a is Valor.Escalar) escalar(a.valor / 100.0, pos, ExactoOps.dividir(a.exacto, CIEN))
        else falla(pos, "el porcentaje solo admite números reales")
}
