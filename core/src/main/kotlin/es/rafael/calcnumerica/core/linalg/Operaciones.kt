package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs

/** Qué norma de matriz: 1 (mayor suma por columnas), 2 (el mayor valor singular, por la SVD), ∞ (mayor suma por filas) o Frobenius. */
enum class TipoNorma { UNO, DOS, INFINITO, FROBENIUS }

/**
 * Operaciones entre matrices de SPEC §9: A + B, A − B, A·B, Aᵀ, Aᵏ (con k negativo = la inversa elevada a |k|), traza y normas. Cada una valida las
 * dimensiones y devuelve un [Resultado] (una dimensión incompatible es un [ErrorNumerico.ProblemaIncompatible] con las dos dimensiones, no una
 * excepción). El producto y la potencia cuentan puntos de cancelación por fila.
 */
object Operaciones {
    /** Exponente máximo de una potencia (|k|): con más el resultado desbordaría o llevaría una eternidad. */
    const val MAX_EXPONENTE = 1_000_000

    private fun incompatibles(a: Valor.Matriz, b: Valor.Matriz, que: String) =
        ErrorNumerico.ProblemaIncompatible("A es ${a.filas}×${a.columnas} y B es ${b.filas}×${b.columnas}: $que")

    private fun ok(v: Valor, metodo: MetodoId, nombre: String = "Resultado") = Resultado.exito(ResultadoOperacion(v, nombre), CriterioParada.MetodoDirecto, metodo)

    fun suma(a: Valor.Matriz, b: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOperacion> = sumaORestas(a, b, 1.0, ctx, MetodoId.MATRICES_SUMA, "la suma necesita matrices de la misma dimensión")

    fun resta(a: Valor.Matriz, b: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOperacion> = sumaORestas(a, b, -1.0, ctx, MetodoId.MATRICES_RESTA, "la resta necesita matrices de la misma dimensión")

    private fun sumaORestas(a: Valor.Matriz, b: Valor.Matriz, signo: Double, ctx: ContextoCalculo, metodo: MetodoId, motivo: String): Resultado<ResultadoOperacion> {
        Entrada.problema(a, "A")?.let { return Resultado.fallo(it) }
        Entrada.problema(b, "B")?.let { return Resultado.fallo(it) }
        if (a.filas != b.filas || a.columnas != b.columnas) return Resultado.fallo(incompatibles(a, b, motivo))
        ctx.reservarCeldas(a.filas.toLong() * a.columnas)
        val x = a.aArray()
        val y = b.aArray()
        return ok(Valor.Matriz(a.filas, a.columnas, DoubleArray(x.size) { x[it] + signo * y[it] }), metodo)
    }

    fun producto(a: Valor.Matriz, b: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOperacion> {
        Entrada.problema(a, "A")?.let { return Resultado.fallo(it) }
        Entrada.problema(b, "B")?.let { return Resultado.fallo(it) }
        if (a.columnas != b.filas) return Resultado.fallo(incompatibles(a, b, "el producto A·B necesita que las columnas de A (${a.columnas}) sean las filas de B (${b.filas})"))
        ctx.reservarCeldas(a.filas.toLong() * b.columnas)
        return ok(multiplicar(MatrizDensa.de(a), MatrizDensa.de(b), ctx).aValor(), MetodoId.MATRICES_PRODUCTO)
    }

    private fun multiplicar(a: MatrizDensa, b: MatrizDensa, ctx: ContextoCalculo): MatrizDensa {
        val c = MatrizDensa(a.filas, b.columnas)
        for (i in 0 until a.filas) {
            ctx.punto()
            for (k in 0 until a.columnas) {
                val aik = a[i, k]
                if (aik == 0.0) continue
                for (j in 0 until b.columnas) c.datos[i * c.columnas + j] += aik * b[k, j]
            }
        }
        return c
    }

    fun transpuesta(a: Valor.Matriz): Resultado<ResultadoOperacion> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        return ok(MatrizDensa.de(a).transpuesta().aValor(), MetodoId.MATRICES_TRANSPUESTA)
    }

    /** Aᵏ por exponenciación por cuadrados (O(log k) productos). k = 0 da la identidad; k < 0 eleva la inversa a |k|. */
    fun potencia(a: Valor.Matriz, k: Int, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOperacion> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        if (abs(k.toLong()) > MAX_EXPONENTE) return Resultado.fallo(ErrorNumerico.ParametroInvalido("exponente", "debe estar entre −$MAX_EXPONENTE y $MAX_EXPONENTE"))
        val n = a.filas
        ctx.reservarCeldas(3L * n * n)
        var base: MatrizDensa = if (k < 0) {
            when (val inv = LU.inversa(a, ctx)) {
                is Resultado.Fallo -> return Resultado.fallo(inv.error, avisos = inv.avisos)
                is Resultado.Exito -> MatrizDensa.de(inv.valor.inversa)
            }
        } else MatrizDensa.de(a)
        var e = abs(k.toLong())
        var resultado = MatrizDensa.identidad(n)
        while (e > 0) {
            if (e and 1L == 1L) resultado = multiplicar(resultado, base, ctx)
            e = e shr 1
            if (e > 0) base = multiplicar(base, base, ctx)
        }
        return ok(resultado.aValor(), MetodoId.MATRICES_POTENCIA)
    }

    fun traza(a: Valor.Matriz): Resultado<ResultadoOperacion> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        var s = 0.0
        for (i in 0 until a.filas) s += a[i, i]
        return ok(Valor.Escalar(s), MetodoId.MATRICES_TRAZA, "traza")
    }

    /** Producto de Kronecker A ⊗ B (Van Loan, «The ubiquitous Kronecker product», 2000): el bloque (i, j) es a_ij·B; mide (m·p)×(n·q). */
    fun kron(a: Valor.Matriz, b: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOperacion> {
        Entrada.problema(a, "A")?.let { return Resultado.fallo(it) }
        Entrada.problema(b, "B")?.let { return Resultado.fallo(it) }
        val filas = a.filas.toLong() * b.filas
        val columnas = a.columnas.toLong() * b.columnas
        if (filas > 100_000 || columnas > 100_000) return Resultado.fallo(ErrorNumerico.MemoriaInsuficiente("A ⊗ B sería de $filas×$columnas"))
        ctx.reservarCeldas(filas * columnas)
        val f = filas.toInt()
        val c = columnas.toInt()
        val k = DoubleArray(f * c)
        for (i in 0 until a.filas) {
            ctx.punto()
            for (j in 0 until a.columnas) {
                val aij = a[i, j]
                for (p in 0 until b.filas) for (q in 0 until b.columnas) k[(i * b.filas + p) * c + j * b.columnas + q] = aij * b[p, q]
            }
        }
        return ok(Valor.Matriz(f, c, k), MetodoId.MATRICES_KRON)
    }

    fun norma(a: Valor.Matriz, tipo: TipoNorma, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoOperacion> {
        Entrada.problema(a)?.let { return Resultado.fallo(it) }
        val v = when (tipo) {
            TipoNorma.UNO -> Normas.norma1(a)
            TipoNorma.INFINITO -> Normas.normaInf(a)
            TipoNorma.FROBENIUS -> Normas.normaFrobenius(a)
            TipoNorma.DOS -> when (val r = SVD.valoresSingulares(a, ctx)) {
                is Resultado.Fallo -> return Resultado.fallo(r.error, avisos = r.avisos)
                is Resultado.Exito -> r.valor[0]
            }
        }
        return ok(Valor.Escalar(v), MetodoId.MATRICES_NORMA, "norma")
    }
}
