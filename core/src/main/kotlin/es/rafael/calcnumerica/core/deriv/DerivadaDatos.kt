package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * **Derivación de datos por ajuste polinómico local** (SPEC §5). Para cada punto xᵢ se toma una ventana de [ventana] puntos vecinos (en los
 * bordes la ventana se desplaza y es unilateral), se ajusta por mínimos cuadrados un polinomio de grado [grado] y se deriva en xᵢ. Con
 * ventana > grado + 1 el ajuste promedia el ruido de los datos (Savitzky y Golay, *Analytical Chemistry* 36(8), 1964, que lo hacen para datos
 * equiespaciados; aquí vale con abscisas cualesquiera); con ventana = grado + 1 es la derivada del polinomio interpolante.
 *
 * El ajuste se hace sobre t = (x − xᵢ)/s (s = mayor distancia de la ventana), con QR de Householder: sin ecuaciones normales y sin que el
 * origen de las abscisas (1e6, 1990…) cause cancelación. La derivada de orden d es `d!·c_d / sᵈ`. El error estimado es el error estándar de
 * c_d (`σ·‖R⁻ᵀe_d‖`, σ = desviación residual) y la comprobación posterior repite el cálculo con una ventana mayor.
 */
object DerivadaDatos {
    fun derivar(x: DoubleArray, y: DoubleArray, orden: Int, grado: Int, ventana: Int, ctx: ContextoCalculo): Resultado<Valor.Tabla> {
        val n = x.size
        if (orden !in 1..Stencils.ORDEN_MAXIMO) return invalido("orden", "debe estar entre 1 y ${Stencils.ORDEN_MAXIMO}")
        if (grado !in 1..8) return invalido("grado", "debe estar entre 1 y 8")
        if (orden > grado) return invalido("grado", "el grado del polinomio ($grado) no puede ser menor que el orden de la derivada ($orden)")
        if (ventana < grado + 1) return invalido("ventana", "hacen falta al menos grado + 1 = ${grado + 1} puntos")
        if (y.size != n) return invalido("datos", "hay $n abscisas y ${y.size} ordenadas")
        if (n < ventana) return invalido("ventana", "la ventana ($ventana) es mayor que el número de datos ($n)")
        if (x.any { !it.isFinite() } || y.any { !it.isFinite() }) return invalido("datos", "hay valores que no son números finitos")
        for (i in 1 until n) if (x[i] <= x[i - 1]) return invalido("abscisas", "deben ser estrictamente crecientes (falla en la fila ${i + 1}: ${x[i - 1]} → ${x[i]})")
        ctx.reservarCeldas(3L * n)
        val inicio = ctx.evaluaciones

        val principal = Local(x, y, orden, grado, ventana, ctx)
        val vecina = if (ventana + 2 <= n) Local(x, y, orden, grado, ventana + 2, ctx) else null
        var errorMax = 0.0
        var hayError = false
        var discrepancia = 0.0
        for (i in 0 until n) {
            if (principal.error[i].isFinite()) { errorMax = max(errorMax, principal.error[i]); hayError = true }
            if (vecina != null) {
                val dif = abs(principal.derivada[i] - vecina.derivada[i])
                discrepancia = max(discrepancia, dif)
            }
        }
        val nombre = when (orden) { 1 -> "f′(x)"; 2 -> "f″(x)"; 3 -> "f‴(x)"; else -> "f⁽⁴⁾(x)" }
        val tabla = Valor.Tabla(listOf("x", nombre), List(n) { doubleArrayOf(x[it], principal.derivada[it]) })
        val avisos = ArrayList<Aviso>()
        avisos.add(Aviso(CodigoAviso.GENERAL, "Ajuste local de grado $grado en ventanas de $ventana puntos (en los bordes, ventanas unilaterales: son menos fiables)."))
        if (ventana == grado + 1) avisos.add(Aviso(CodigoAviso.GENERAL, "Con ventana = grado + 1 no se promedia el ruido: es la derivada del polinomio interpolante."))
        // la comprobación: con una ventana mayor la derivada no debe cambiar más de lo que permite el ruido (error estándar) o el redondeo
        val escalaDatos = max(y.maxOf { abs(it) }, Double.MIN_VALUE)
        val rangoX = x[n - 1] - x[0]
        val tolerancia = max(3.0 * errorMax, 1e-8 * escalaDatos / rangoX.pow(orden) * 1e2) // el segundo término: ruido de redondeo de los datos
        val superada = vecina == null || discrepancia <= max(tolerancia, 1e-6 * principal.derivada.maxOf { abs(it) })
        if (vecina == null) avisos.add(Aviso(CodigoAviso.GENERAL, "No hay datos para repetir el cálculo con una ventana mayor: no se pudo comprobar."))
        else if (!superada) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Con una ventana mayor la derivada cambia hasta ${"%.2e".formatear(discrepancia)}: los datos no son bien descritos por un polinomio de grado $grado en esa ventana (o el ruido es grande)."))
        return Resultado.exito(
            tabla,
            CriterioParada.PasosFijos(n.toLong()),
            MetodoId.DERIV_DATOS,
            errorEstimado = if (hayError) ErrorEstimado(errorMax, null, OrigenError.ERROR_ESTANDAR) else null,
            iteraciones = n,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = if (vecina != null) Comprobacion("Ventana de ${ventana + 2} puntos", superada, discrepancia) else null,
        )
    }

    private fun invalido(parametro: String, motivo: String) = Resultado.fallo(ErrorNumerico.ParametroInvalido(parametro, motivo))

    /** Los ajustes locales de todos los puntos con una ventana y un grado dados. */
    private class Local(x: DoubleArray, y: DoubleArray, orden: Int, grado: Int, ventana: Int, ctx: ContextoCalculo) {
        val n = x.size
        val derivada = DoubleArray(n)
        val error = DoubleArray(n) { Double.NaN }

        init {
            var factorial = 1.0
            for (k in 2..orden) factorial *= k
            for (i in 0 until n) {
                ctx.punto()
                ctx.contarEvaluaciones(1)
                val inicio = (i - ventana / 2).coerceIn(0, n - ventana)
                var s = 0.0
                for (j in inicio until inicio + ventana) s = max(s, abs(x[j] - x[i]))
                val a = Array(ventana) { r -> DoubleArray(grado + 1) { c -> ((x[inicio + r] - x[i]) / s).pow(c) } }
                val b = DoubleArray(ventana) { y[inicio + it] }
                val qr = MinimosCuadrados.resolver(a, b)
                derivada[i] = factorial * qr.coeficientes[orden] / s.pow(orden)
                if (ventana > grado + 1) {
                    // error estándar del coeficiente c_d: σ·‖R⁻ᵀ e_d‖, con σ² = ‖residuo‖²/(m − p)
                    val sigma = sqrt(qr.sumaResiduos2 / (ventana - (grado + 1)))
                    error[i] = factorial * sigma * qr.normaFilaInversa(orden) / s.pow(orden)
                } else {
                    error[i] = 0.0
                }
            }
        }
    }
}

/** Mínimos cuadrados `min‖Ac − b‖₂` por QR de Householder (la factorización `R` queda para el error estándar). Matrices pequeñas. */
internal object MinimosCuadrados {
    class Solucion(val coeficientes: DoubleArray, val sumaResiduos2: Double, private val r: Array<DoubleArray>) {
        /** ‖R⁻ᵀ e_k‖₂: la raíz de (AᵀA)⁻¹ₖₖ. */
        fun normaFilaInversa(k: Int): Double {
            val p = coeficientes.size
            // resolver Rᵀ z = e_k hacia delante (Rᵀ es triangular inferior)
            val z = DoubleArray(p)
            for (i in 0 until p) {
                var suma = if (i == k) 1.0 else 0.0
                for (j in 0 until i) suma -= r[j][i] * z[j]
                z[i] = if (r[i][i] == 0.0) Double.POSITIVE_INFINITY else suma / r[i][i]
            }
            return sqrt(z.sumOf { it * it })
        }
    }

    fun resolver(a0: Array<DoubleArray>, b0: DoubleArray): Solucion {
        val m = a0.size
        val p = a0[0].size
        val a = Array(m) { a0[it].copyOf() }
        val b = b0.copyOf()
        for (k in 0 until p) {
            var norma = 0.0
            for (i in k until m) norma += a[i][k] * a[i][k]
            norma = sqrt(norma)
            if (norma == 0.0) continue
            val alfa = if (a[k][k] > 0) -norma else norma
            val v = DoubleArray(m)
            for (i in k until m) v[i] = a[i][k]
            v[k] -= alfa
            var vv = 0.0
            for (i in k until m) vv += v[i] * v[i]
            if (vv == 0.0) continue
            for (j in k until p) {
                var d = 0.0
                for (i in k until m) d += v[i] * a[i][j]
                val f = 2.0 * d / vv
                for (i in k until m) a[i][j] -= f * v[i]
            }
            var d = 0.0
            for (i in k until m) d += v[i] * b[i]
            val f = 2.0 * d / vv
            for (i in k until m) b[i] -= f * v[i]
        }
        val c = DoubleArray(p)
        for (i in p - 1 downTo 0) {
            var suma = b[i]
            for (j in i + 1 until p) suma -= a[i][j] * c[j]
            c[i] = if (a[i][i] == 0.0) 0.0 else suma / a[i][i]
        }
        var res = 0.0
        for (i in p until m) res += b[i] * b[i]
        return Solucion(c, res, Array(p) { a[it].copyOf(p) })
    }
}
