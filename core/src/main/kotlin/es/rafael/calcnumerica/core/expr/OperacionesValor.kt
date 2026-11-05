package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.floor

/** Cómo se nombra el tipo de un valor en los mensajes de error. */
internal object Tipos {
    fun nombre(v: Valor): String = when (v) {
        is Valor.Escalar -> "un número"
        is Valor.Vector -> "un vector"
        is Valor.Matriz -> "una matriz"
        is Valor.Complejo -> "un número complejo"
        is Valor.FuncionDefinida -> "una función"
        else -> "un valor de otro tipo"
    }
}

/**
 * Aritmética del lenguaje sobre [Valor]: números, vectores y matrices reales.
 * Las operaciones elemento a elemento exigen mismo tamaño; el producto de matrices, tamaños compatibles.
 * Las operaciones avanzadas (inversa, descomposiciones) llegan con el módulo de matrices (fase 6).
 */
internal object Operaciones {
    fun aplicar(op: OpBinario, a: Valor, b: Valor, pos: Int): Valor = when (op) {
        OpBinario.SUMA -> sumar(a, b, pos)
        OpBinario.RESTA -> restar(a, b, pos)
        OpBinario.MULT -> multiplicar(a, b, pos)
        OpBinario.DIV -> dividir(a, b, pos)
        OpBinario.POT -> potencia(a, b, pos)
    }

    private fun escalar(r: Double, pos: Int): Valor = Valor.Escalar(Mat.finito(r, pos))

    private fun comprobar(datos: DoubleArray, pos: Int): DoubleArray {
        for (x in datos) Mat.finito(x, pos)
        return datos
    }

    private fun vector(datos: DoubleArray, pos: Int): Valor = Valor.Vector(comprobar(datos, pos))
    private fun matriz(f: Int, c: Int, datos: DoubleArray, pos: Int): Valor = Valor.Matriz(f, c, comprobar(datos, pos))

    private fun dimensiones(m: Valor.Matriz) = "${m.filas}×${m.columnas}"

    /** Suma o resta elemento a elemento de dos números, dos vectores o dos matrices del mismo tamaño. */
    private fun combinar(verbo: String, a: Valor, b: Valor, pos: Int, f: (Double, Double) -> Double): Valor = when {
        a is Valor.Escalar && b is Valor.Escalar -> escalar(f(a.valor, b.valor), pos)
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

    fun sumar(a: Valor, b: Valor, pos: Int): Valor = combinar("sumar", a, b, pos) { x, y -> x + y }
    fun restar(a: Valor, b: Valor, pos: Int): Valor = combinar("restar", a, b, pos) { x, y -> x - y }

    private fun escalado(a: Valor, k: Double, pos: Int, f: (Double, Double) -> Double): Valor? = when (a) {
        is Valor.Vector -> vector(DoubleArray(a.tamano) { f(a[it], k) }, pos)
        is Valor.Matriz -> matriz(a.filas, a.columnas, a.aArray().map { f(it, k) }.toDoubleArray(), pos)
        else -> null
    }

    fun multiplicar(a: Valor, b: Valor, pos: Int): Valor {
        if (a is Valor.Escalar && b is Valor.Escalar) return escalar(a.valor * b.valor, pos)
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
        if (b is Valor.Escalar && (a is Valor.Escalar || a is Valor.Vector || a is Valor.Matriz)) {
            if (b.valor == 0.0) falla(pos, "división por cero")
            if (a is Valor.Escalar) return escalar(a.valor / b.valor, pos)
            return escalado(a, b.valor, pos) { x, k -> x / k }!!
        }
        falla(pos, "no se puede dividir ${Tipos.nombre(a)} entre ${Tipos.nombre(b)}")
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

    fun potencia(a: Valor, b: Valor, pos: Int): Valor {
        if (a is Valor.Escalar && b is Valor.Escalar) return Valor.Escalar(Mat.potencia(a.valor, b.valor, pos))
        if (a is Valor.Matriz && b is Valor.Escalar) return potenciaMatriz(a, b.valor, pos)
        falla(pos, "la potencia solo está definida entre números, o una matriz cuadrada elevada a un entero")
    }

    private fun potenciaMatriz(m: Valor.Matriz, e: Double, pos: Int): Valor {
        if (m.filas != m.columnas) falla(pos, "solo se puede elevar una matriz cuadrada")
        if (e != floor(e)) falla(pos, "el exponente de una matriz debe ser un número entero")
        if (e < 0) falla(pos, "la potencia negativa de una matriz necesita la inversa (módulo de matrices, aún no disponible)")
        if (e > 1e9) falla(pos, "el exponente es demasiado grande")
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

    fun negar(a: Valor, pos: Int): Valor = when (a) {
        is Valor.Escalar -> escalar(-a.valor, pos)
        is Valor.Vector -> vector(DoubleArray(a.tamano) { -a[it] }, pos)
        is Valor.Matriz -> matriz(a.filas, a.columnas, a.aArray().map { -it }.toDoubleArray(), pos)
        else -> falla(pos, "no se puede cambiar el signo de ${Tipos.nombre(a)}")
    }

    fun positivo(a: Valor, pos: Int): Valor = when (a) {
        is Valor.Escalar, is Valor.Vector, is Valor.Matriz -> a
        else -> falla(pos, "no se puede aplicar un signo a ${Tipos.nombre(a)}")
    }

    fun factorial(a: Valor, pos: Int): Valor =
        if (a is Valor.Escalar) Valor.Escalar(Mat.factorial(a.valor, pos)) else falla(pos, "el factorial solo se aplica a números enteros")

    fun porcentaje(a: Valor, pos: Int): Valor =
        if (a is Valor.Escalar) escalar(a.valor / 100.0, pos) else falla(pos, "el porcentaje solo se aplica a números")
}
