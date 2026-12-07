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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** La raíz cuadrada o el logaritmo principal de una matriz, con las iteraciones y las raíces sucesivas que hicieron falta. */
class ResultadoFuncionMatriz(val valor: Valor.Matriz, val nombre: String, val iteraciones: Int, val raices: Int) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(Salida(nombre, valor))
    override fun toString() = "ResultadoFuncionMatriz($nombre, ${valor.filas}×${valor.columnas}, $iteraciones iteraciones)"
}

/**
 * **Raíz cuadrada y logaritmo principales de una matriz real** (fase 28D; Higham, *Functions of Matrices*, SIAM 2008):
 * - **sqrtm**: iteración de Denman–Beavers en forma de producto (Higham, ec. 6.17), Yₖ₊₁ = ½·Yₖ(I + Mₖ⁻¹), Mₖ₊₁ = ½·(I + (Mₖ + Mₖ⁻¹)/2) con
 *   Y₀ = M₀ = A, que converge cuadráticamente a A^(1/2) (y Mₖ → I), escalada por el determinante (μₖ = |det Mₖ|^(−1/(2n)), §6.5) mientras Mₖ
 *   está lejos de I.
 * - **logm**: escalado inverso y cuadrado (Kenney y Laub, 1989; Higham §11.5): se toman raíces cuadradas sucesivas hasta que ‖A^(1/2ᵏ) − I‖₁ < 0,9,
 *   y log(A^(1/2ᵏ)) se calcula por la serie de Gregory log((I + Y)(I − Y)⁻¹) = 2(Y + Y³/3 + Y⁵/5 + …) con Y = (B − I)(B + I)⁻¹: como
 *   ‖(B + I)⁻¹‖ ≤ 1/(2 − ‖B − I‖), ‖Y‖ ≤ 0,82 y la serie converge (un centenar de términos como mucho). Cada raíz menos es un factor 2 menos de
 *   amplificación del redondeo;
 *   log A = 2ᵏ·log(A^(1/2ᵏ)).
 * - Si A es simétrica, las dos se calculan por su descomposición espectral A = V·Λ·Vᵀ (Jacobi, 6C): f(A) = V·f(Λ)·Vᵀ, el método recomendado
 *   para matrices normales (Higham §6.2), exactamente simétrico y con error del orden de ε·‖A‖.
 * - Las dos exigen que A no tenga valores propios reales ≤ 0 (si no, la función principal no existe o no es real): se comprueba con la forma de
 *   Schur (6C) y se da un error tipado. La comprobación posterior es ‖X² − A‖/‖A‖ y ‖e^X − A‖/‖A‖ (con la expm de la 6B).
 */
object FuncionesMatriz {
    private const val EPS = 2.220446049250313e-16
    private const val MAX_ITER = 60
    private const val MAX_RAICES = 60

    fun sqrtm(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoFuncionMatriz> {
        espectral(a, "sqrtm", ctx) { Math.sqrt(it) }?.let { return it }
        dominio(a, "sqrtm", ctx)?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(10L * n * n)
        val densa = MatrizDensa.de(a)
        val r = raiz(densa, ctx) ?: return Resultado.fallo(ErrorNumerico.NoConverge(MAX_ITER, MAX_ITER, "la iteración de Denman–Beavers no convergió (¿A casi singular o con valores propios cerca del semieje real negativo?)"))
        val x = r.first
        // comprobación: X² = A
        val x2 = MatrizDensa.producto(x, x)
        for (i in x2.datos.indices) x2.datos[i] -= densa.datos[i]
        val escala = max(Normas.norma1(densa), Double.MIN_VALUE)
        val residuo = Normas.norma1(x2)
        val cond = condicion(x)
        val tol = 100.0 * n * EPS * cond
        val avisos = ArrayList<Aviso>()
        if (residuo > tol * escala) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "‖X² − A‖₁/‖A‖₁ = ${"%.3g".formatearRaiz(residuo / escala)}: la raíz está mal condicionada."))
        return Resultado.exito(
            ResultadoFuncionMatriz(x.aValor(), "sqrt(A)", r.second, 0), CriterioParada.ToleranciaRelativa(n * EPS), MetodoId.MATRICES_SQRTM,
            iteraciones = r.second, residuo = Residuo(residuo, escala, "‖X² − A‖₁"), avisos = avisos,
            comprobacion = Comprobacion("‖X² − A‖₁/‖A‖₁ ≤ 100·n·ε·κ(X)", residuo <= tol * escala, residuo / escala),
        )
    }

    fun logm(a: Valor.Matriz, ctx: ContextoCalculo = contextoPorOmision()): Resultado<ResultadoFuncionMatriz> {
        espectral(a, "logm", ctx) { ln(it) }?.let { return it }
        dominio(a, "logm", ctx)?.let { return Resultado.fallo(it) }
        val n = a.filas
        ctx.reservarCeldas(14L * n * n)
        val densa = MatrizDensa.de(a)
        var b = densa.copia()
        var k = 0
        var iteraciones = 0
        while (Normas.norma1(menosIdentidad(b)) >= 0.9) {
            if (k == MAX_RAICES) return Resultado.fallo(ErrorNumerico.NoConverge(k, MAX_RAICES, "las raíces sucesivas no se acercaron a I"))
            val r = raiz(b, ctx) ?: return Resultado.fallo(ErrorNumerico.NoConverge(MAX_ITER, MAX_ITER, "la iteración de Denman–Beavers no convergió en la raíz ${k + 1}"))
            b = r.first
            iteraciones += r.second
            k++
        }
        // Y = (B − I)(B + I)⁻¹ y la serie de Gregory 2·Σ Y^(2j+1)/(2j + 1)
        val masI = b.copia()
        for (i in 0 until n) masI[i, i] += 1.0
        val inv = inversa(masI, ctx) ?: return Resultado.fallo(ErrorNumerico.MatrizSingular("B + I es singular"))
        val y = MatrizDensa.producto(menosIdentidad(b), inv)
        val y2 = MatrizDensa.producto(y, y)
        val suma = y.copia()
        var potencia = y
        var j = 1
        while (j < 400) {
            ctx.punto()
            potencia = MatrizDensa.producto(potencia, y2)
            val factor = 1.0 / (2 * j + 1)
            var mayor = 0.0
            for (i in suma.datos.indices) {
                val t = factor * potencia.datos[i]
                suma.datos[i] += t
                mayor = max(mayor, abs(t))
            }
            if (mayor <= EPS * 1e-2 * max(suma.maxAbs(), Double.MIN_VALUE)) break
            j++
        }
        val factor = 2.0 * Math.scalb(1.0, k)
        for (i in suma.datos.indices) suma.datos[i] *= factor
        // comprobación: e^L = A
        val escala = max(Normas.norma1(densa), Double.MIN_VALUE)
        val avisos = ArrayList<Aviso>()
        val comprobacion = (Expm.de(suma.aValor(), ctx) as? Resultado.Exito)?.let { e ->
            val dif = MatrizDensa.de(e.valor.exponencial)
            for (i in dif.datos.indices) dif.datos[i] -= densa.datos[i]
            val residuo = Normas.norma1(dif)
            val tol = 1000.0 * n * EPS * max(1.0, Normas.norma1(suma)) * (1 shl minOf(k, 20))
            if (residuo > tol * escala) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "‖e^L − A‖₁/‖A‖₁ = ${"%.3g".formatearRaiz(residuo / escala)}: el logaritmo está mal condicionado."))
            Comprobacion("‖e^L − A‖₁/‖A‖₁ (expm por Padé)", residuo <= tol * escala, residuo / escala)
        }
        if (k > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "$k raíces cuadradas sucesivas (log A = 2^$k·log A^(1/2^$k)) y ${j + 1} términos de la serie de Gregory."))
        return Resultado.exito(
            ResultadoFuncionMatriz(suma.aValor(), "log(A)", iteraciones, k), CriterioParada.ToleranciaRelativa(n * EPS), MetodoId.MATRICES_LOGM,
            iteraciones = iteraciones, avisos = avisos, comprobacion = comprobacion,
        )
    }

    /**
     * Si A es simétrica, f(A) = V·f(Λ)·Vᵀ por Jacobi (con su error si algún λ ≤ 0); `null` si no es simétrica (entonces se usa la iteración).
     */
    private fun espectral(a: Valor.Matriz, nombre: String, ctx: ContextoCalculo, f: (Double) -> Double): Resultado<ResultadoFuncionMatriz>? {
        if (Entrada.problema(a) != null || Entrada.cuadrada(a) != null) return null
        val densa = MatrizDensa.de(a)
        if (!densa.esSimetrica(1e-14)) return null
        val e = JacobiSimetrica.de(a, ctx) as? Resultado.Exito ?: return null
        val n = a.filas
        val l = e.valor.valores.aArray()
        val v = e.valor.vectores
        val escala = max(densa.maxAbs(), Double.MIN_VALUE)
        val que = if (nombre == "sqrtm") "raíz cuadrada" else "logaritmo"
        for (lambda in l) {
            if (abs(lambda) <= 100 * n * EPS * escala) return Resultado.fallo(ErrorNumerico.MatrizSingular("«$nombre»: A es singular (tiene un valor propio 0), así que no tiene $que principal"))
            if (lambda < 0) return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("«$nombre»: A tiene el valor propio real negativo ${"%.6g".formatearRaiz(lambda)}: su $que principal no es real"))
        }
        val fl = DoubleArray(n) { f(l[it]) }
        val x = MatrizDensa(n, n)
        for (i in 0 until n) for (j in 0..i) {
            var s = 0.0
            for (p in 0 until n) s += v[i, p] * fl[p] * v[j, p]
            x[i, j] = s
            x[j, i] = s
        }
        // comprobación: X² = A o e^X = A
        val dif = if (nombre == "sqrtm") MatrizDensa.producto(x, x) else MatrizDensa.de((Expm.de(x.aValor(), ctx) as? Resultado.Exito ?: return null).valor.exponencial)
        for (i in dif.datos.indices) dif.datos[i] -= densa.datos[i]
        val residuo = Normas.norma1(dif)
        val norma = max(Normas.norma1(densa), Double.MIN_VALUE)
        val kappa = l.max() / l.min()
        val tol = 100.0 * n * EPS * max(1.0, if (nombre == "sqrtm") sqrt(kappa) else Normas.norma1(x))
        val avisos = listOf(Aviso(CodigoAviso.GENERAL, "A es simétrica: f(A) = V·f(Λ)·Vᵀ con la descomposición espectral de Jacobi."))
        return Resultado.exito(
            ResultadoFuncionMatriz(x.aValor(), if (nombre == "sqrtm") "sqrt(A)" else "log(A)", e.valor.barridos, 0), CriterioParada.MetodoDirecto,
            if (nombre == "sqrtm") MetodoId.MATRICES_SQRTM else MetodoId.MATRICES_LOGM,
            iteraciones = e.valor.barridos, residuo = Residuo(residuo, norma, if (nombre == "sqrtm") "‖X² − A‖₁" else "‖e^X − A‖₁"), avisos = avisos,
            comprobacion = Comprobacion(if (nombre == "sqrtm") "‖X² − A‖₁/‖A‖₁" else "‖e^X − A‖₁/‖A‖₁ (expm por Padé)", residuo <= tol * norma, residuo / norma),
        )
    }

    /** `null` si A es cuadrada, finita y sin valores propios reales ≤ 0; si no, el error. */
    private fun dominio(a: Valor.Matriz, nombre: String, ctx: ContextoCalculo): ErrorNumerico? {
        (Entrada.problema(a) ?: Entrada.cuadrada(a))?.let { return it }
        val s = SchurReal.factorizar(a, ctx) as? Resultado.Exito ?: return ErrorNumerico.NoConverge(0, 0, "no se pudieron calcular los valores propios de A")
        val v = s.valor.valores
        val escala = max(MatrizDensa.de(a).maxAbs(), Double.MIN_VALUE)
        for (i in 0 until v.tamano) {
            val re = v.re(i)
            val im = v.im(i)
            if (abs(im) <= 100 * EPS * escala && re <= 100 * a.filas * EPS * escala) {
                return if (abs(re) <= 100 * a.filas * EPS * escala) ErrorNumerico.MatrizSingular("«$nombre»: A es singular (tiene un valor propio 0), así que no tiene ${if (nombre == "sqrtm") "raíz cuadrada" else "logaritmo"} principal")
                else ErrorNumerico.ProblemaIncompatible("«$nombre»: A tiene el valor propio real negativo ${"%.6g".formatearRaiz(re)}: su ${if (nombre == "sqrtm") "raíz cuadrada" else "logaritmo"} principal no es real")
            }
        }
        return null
    }

    /** Denman–Beavers en forma de producto con escalado por el determinante: (A^(1/2), iteraciones), o `null` si no converge. */
    private fun raiz(a: MatrizDensa, ctx: ContextoCalculo): Pair<MatrizDensa, Int>? {
        val n = a.filas
        var y = a.copia()
        var m = a.copia()
        for (k in 1..MAX_ITER) {
            ctx.punto()
            val lu = LU.factorizarDensa(m, ctx)
            if (lu.singular) return null
            val distancia = Normas.norma1(menosIdentidad(m))
            if (distancia > 1e-2) {
                // μ = |det M|^(−1/(2n)), con el logaritmo del determinante para no desbordar
                var lnDet = 0.0
                for (i in 0 until n) lnDet += ln(abs(lu.compacta[i, i]))
                val mu = exp(-lnDet / (2 * n))
                for (i in y.datos.indices) y.datos[i] *= mu
                for (i in m.datos.indices) m.datos[i] *= mu * mu
            }
            val inv = inversa(m, ctx) ?: return null
            // Y ← ½·Y(I + M⁻¹)
            val iMasInv = inv.copia()
            for (i in 0 until n) iMasInv[i, i] += 1.0
            val nuevaY = MatrizDensa.producto(y, iMasInv)
            for (i in nuevaY.datos.indices) nuevaY.datos[i] *= 0.5
            // M ← ½·(I + (M + M⁻¹)/2)
            val nuevaM = MatrizDensa(n, n)
            for (i in nuevaM.datos.indices) nuevaM.datos[i] = 0.25 * (m.datos[i] + inv.datos[i])
            for (i in 0 until n) nuevaM[i, i] += 0.5
            y = nuevaY
            m = nuevaM
            if (!y.datos.all { it.isFinite() }) return null
            // convergencia cuadrática: si M ya estaba a menos de 1e-7 de I, esta iteración la ha dejado en el redondeo
            if (distancia < 1e-7 || Normas.norma1(menosIdentidad(m)) <= 10 * n * EPS) return y to k
        }
        return null
    }

    private fun menosIdentidad(m: MatrizDensa): MatrizDensa {
        val r = m.copia()
        for (i in 0 until m.filas) r[i, i] -= 1.0
        return r
    }

    /** A⁻¹ por LU con pivoteo parcial, o `null` si A es singular. */
    internal fun inversa(a: MatrizDensa, ctx: ContextoCalculo): MatrizDensa? {
        val n = a.filas
        val lu = LU.factorizarDensa(a, ctx)
        if (lu.singular) return null
        val r = MatrizDensa(n, n)
        val e = DoubleArray(n)
        for (j in 0 until n) {
            e.fill(0.0)
            e[j] = 1.0
            val x = LU.resolver(lu, e)
            for (i in 0 until n) r[i, j] = x[i]
        }
        return r
    }

    /** κ₁(X) = ‖X‖₁‖X⁻¹‖₁ (∞ si X es singular). */
    private fun condicion(x: MatrizDensa): Double {
        val inv = inversa(x, contextoPorOmision()) ?: return Double.POSITIVE_INFINITY
        return Normas.norma1(x) * Normas.norma1(inv)
    }
}
