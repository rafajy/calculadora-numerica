package es.rafael.calcnumerica.core.linalg

import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max

/** La exponencial de una matriz con el grado del aproximante de Padé y el número de cuadrados que se usaron. */
class ResultadoExpm(val exponencial: Valor.Matriz, val grado: Int, val cuadrados: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida("exp(A)", exponencial))
    override fun toString() = "ResultadoExpm(Padé $grado, s=$cuadrados)"
}

/**
 * **Exponencial de una matriz por escalado y cuadrado con aproximantes de Padé** (Higham, «The scaling and squaring method for the matrix
 * exponential revisited», SIAM J. Matrix Anal. Appl. 26, 2005, algoritmo 2.3; Padé de grado 13 según su forma de evaluación eficiente, §2.4):
 *
 * - Si ‖A‖₁ ≤ θₘ (θ₃ = 0,015, θ₅ = 0,25, θ₇ = 0,95, θ₉ = 2,1) se usa el aproximante [m/m] más barato que alcanza la precisión de máquina.
 * - Si no, se escala A ← A/2ˢ con s = ⌈log₂(‖A‖₁/θ₁₃)⌉ (θ₁₃ = 5,37), se usa [13/13] y se eleva el resultado al cuadrado s veces.
 * - El aproximante es r(A) = (V − U)⁻¹(V + U) con U los términos impares y V los pares del polinomio de Padé; el sistema se resuelve por LU.
 *
 * Es el método de MATLAB (`expm`). Una exponencial que desborda (‖A‖ ≳ 700) es un error tipado, no un infinito.
 * La comprobación posterior es la identidad e^A·e^(−A) = I.
 */
object Expm {
    private val THETA = doubleArrayOf(1.495585217958292e-2, 2.539398330063230e-1, 9.504178996162932e-1, 2.097847961257068e+0)
    private const val THETA_13 = 5.371920351148152

    private val B3 = doubleArrayOf(120.0, 60.0, 12.0, 1.0)
    private val B5 = doubleArrayOf(30240.0, 15120.0, 3360.0, 420.0, 30.0, 1.0)
    private val B7 = doubleArrayOf(17297280.0, 8648640.0, 1995840.0, 277200.0, 25200.0, 1512.0, 56.0, 1.0)
    private val B9 = doubleArrayOf(17643225600.0, 8821612800.0, 2075673600.0, 302702400.0, 30270240.0, 2162160.0, 110880.0, 3960.0, 90.0, 1.0)
    private val B13 = doubleArrayOf(
        64764752532480000.0, 32382376266240000.0, 7771770303897600.0, 1187353796428800.0, 129060195264000.0,
        10559470521600.0, 670442572800.0, 33522128640.0, 1323241920.0, 40840800.0, 960960.0, 16380.0, 182.0, 1.0,
    )

    fun de(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoExpm> {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(12L * n * n)
        val densa = MatrizDensa.de(a)
        val e = calcular(densa, ctx)
        if (e.exponencial == null) return Resultado.fallo(ErrorNumerico.MatrizSingular("el aproximante de Padé es singular (no debería ocurrir con ‖A‖ escalada ≤ θ₁₃)"))
        if (!e.exponencial.datos.all { it.isFinite() }) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("exp(A) desborda: ‖A‖₁ = ${"%.4g".formatearRaiz(Normas.norma1(densa))} (el máximo representable es ≈ 709)"))
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Padé de grado ${e.grado}" + if (e.cuadrados > 0) " con ${e.cuadrados} cuadrados (A escalada por 2^−${e.cuadrados})." else " (sin escalar)."))
        // comprobación: e^A·e^(−A) = I
        val menos = densa.copia().also { for (i in it.datos.indices) it.datos[i] = -it.datos[i] }
        val inversa = calcular(menos, ctx).exponencial
        var desvio = Double.NaN
        var superada = false
        if (inversa != null && inversa.datos.all { it.isFinite() }) {
            val prod = MatrizDensa.producto(e.exponencial, inversa)
            for (i in 0 until n) prod[i, i] -= 1.0
            desvio = Normas.normaInf(prod)
            val cota = 1e3 * n * EPS * (1.0 + Normas.norma1(densa)) * max(1.0, Normas.normaInf(e.exponencial) * Normas.normaInf(inversa))
            superada = desvio <= cota
        }
        return Resultado.exito(
            ResultadoExpm(e.exponencial.aValor(), e.grado, e.cuadrados), CriterioParada.MetodoDirecto, MetodoId.MATRICES_EXPM,
            residuo = if (desvio.isNaN()) null else Residuo(desvio, 1.0, "‖e^A·e^(−A) − I‖∞"),
            avisos = avisos,
            comprobacion = Comprobacion("e^A·e^(−A) = I", superada, if (desvio.isNaN()) 0.0 else desvio),
        )
    }

    private class Calculo(val exponencial: MatrizDensa?, val grado: Int, val cuadrados: Int)

    private fun producto(x: MatrizDensa, y: MatrizDensa, ctx: ContextoCalculo): MatrizDensa {
        ctx.punto()
        return MatrizDensa.producto(x, y)
    }

    private fun combinar(n: Int, terminos: List<Pair<Double, MatrizDensa>>): MatrizDensa {
        val r = MatrizDensa(n, n)
        for ((c, m) in terminos) for (i in r.datos.indices) r.datos[i] += c * m.datos[i]
        return r
    }

    private fun calcular(a: MatrizDensa, ctx: ContextoCalculo): Calculo {
        val n = a.filas
        val norma = Normas.norma1(a)
        val id = MatrizDensa.identidad(n)
        for ((idx, grado) in intArrayOf(3, 5, 7, 9).withIndex()) {
            if (norma <= THETA[idx]) {
                val b = when (grado) { 3 -> B3; 5 -> B5; 7 -> B7; else -> B9 }
                val potencias = ArrayList<MatrizDensa>() // potencias[j] = A^(2j)
                potencias.add(id)
                val a2 = producto(a, a, ctx)
                potencias.add(a2)
                for (j in 2..(grado - 1) / 2) potencias.add(producto(potencias[j - 1], a2, ctx))
                val impares = combinar(n, (0..(grado - 1) / 2).map { b[2 * it + 1] to potencias[it] })
                val u = producto(a, impares, ctx)
                val v = combinar(n, (0..(grado - 1) / 2).map { b[2 * it] to potencias[it] })
                return Calculo(resolverPade(u, v, ctx), grado, 0)
            }
        }
        // escalado y cuadrado con Padé de grado 13
        val s = max(0, ceil(ln(norma / THETA_13) / ln(2.0)).toInt())
        val escala = Math.scalb(1.0, -s)
        val as1 = a.copia().also { for (i in it.datos.indices) it.datos[i] *= escala }
        val a2 = producto(as1, as1, ctx)
        val a4 = producto(a2, a2, ctx)
        val a6 = producto(a4, a2, ctx)
        val b = B13
        val interior1 = combinar(n, listOf(b[13] to a6, b[11] to a4, b[9] to a2))
        val t1 = producto(a6, interior1, ctx)
        val u = producto(as1, combinar(n, listOf(1.0 to t1, b[7] to a6, b[5] to a4, b[3] to a2, b[1] to id)), ctx)
        val interior2 = combinar(n, listOf(b[12] to a6, b[10] to a4, b[8] to a2))
        val t2 = producto(a6, interior2, ctx)
        val v = combinar(n, listOf(1.0 to t2, b[6] to a6, b[4] to a4, b[2] to a2, b[0] to id))
        var r = resolverPade(u, v, ctx) ?: return Calculo(null, 13, s)
        repeat(s) { r = producto(r, r, ctx) }
        return Calculo(r, 13, s)
    }

    /** r = (V − U)⁻¹·(V + U) por LU del denominador. */
    private fun resolverPade(u: MatrizDensa, v: MatrizDensa, ctx: ContextoCalculo): MatrizDensa? {
        val n = u.filas
        val den = MatrizDensa(n, n)
        val num = MatrizDensa(n, n)
        for (i in den.datos.indices) {
            den.datos[i] = v.datos[i] - u.datos[i]
            num.datos[i] = v.datos[i] + u.datos[i]
        }
        val f = LU.factorizarDensa(den, ctx)
        if (f.singular) return null
        val r = MatrizDensa(n, n)
        for (j in 0 until n) {
            ctx.punto()
            val x = LU.resolver(f, DoubleArray(n) { num[it, j] })
            for (i in 0 until n) r[i, j] = x[i]
        }
        return r
    }
}
