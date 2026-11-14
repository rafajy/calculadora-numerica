package es.rafael.calcnumerica.core.pde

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
import es.rafael.calcnumerica.core.linalg.contextoPorOmision
import es.rafael.calcnumerica.core.sparse.Coo
import es.rafael.calcnumerica.core.sparse.Minres
import es.rafael.calcnumerica.core.sparse.OpcionesDispersas
import es.rafael.calcnumerica.core.sparse.Pcg
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import kotlin.math.abs
import kotlin.math.max

/**
 * Δu = f(x, y) en [a, b] × [c, d] (f = 0: Laplace), con una condición en cada lado: [izquierda] (x = a) y [derecha] (x = b) son funciones de y;
 * [abajo] (y = c) y [arriba] (y = d), funciones de x.
 */
data class ProblemaPoisson(
    val a: Double,
    val b: Double,
    val c: Double,
    val d: Double,
    val f: (Double, Double) -> Double,
    val izquierda: Frontera,
    val derecha: Frontera,
    val abajo: Frontera,
    val arriba: Frontera,
)

/**
 * Poisson y Laplace 2D con la fórmula de 5 puntos (orden 2): −(u_{i−1,j} − 2u_{ij} + u_{i+1,j})/Δx² − (u_{i,j−1} − 2u_{ij} + u_{i,j+1})/Δy² = −f_{ij}.
 * Los nodos de Dirichlet se eliminan; los de Neumann y Robin llevan un punto fantasma (orden 2) y su fila se multiplica por ½ (¼ en una esquina)
 * para que la matriz siga siendo simétrica (Robin solo cambia la diagonal). Si es definida positiva (sin bordes de Robin que aporten energía) se
 * resuelve con el gradiente conjugado precondicionado con IC(0) de la fase 7B; si no, con MINRES (simétrica indefinida).
 * Con Neumann en los cuatro lados la solución no es única (u + C también lo es) y solo existe si ∫f = ∮∂u/∂n; un lado de Robin la fija.
 * LeVeque, «Finite Difference Methods for ODEs and PDEs», cap. 3.
 */
object Poisson {
    const val MAX_NODOS = 1_000_000

    private class Integrada(val u: Array<DoubleArray>, val iteraciones: Int, val eta: Double)

    fun resolver(problema: ProblemaPoisson, nx: Int, ny: Int, ctx: ContextoCalculo = contextoPorOmision(), tolerancia: Double = 1e-12): Resultado<SolucionPoisson> {
        Edp.intervalo("[a, b]", problema.a, problema.b)?.let { return Resultado.fallo(it) }
        Edp.intervalo("[c, d]", problema.c, problema.d)?.let { return Resultado.fallo(it) }
        if (nx < 2 || ny < 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "hacen falta al menos 2 intervalos en cada dirección"))
        if ((nx + 1L) * (ny + 1) > MAX_NODOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "como mucho $MAX_NODOS nodos"))
        (Edp.validar(problema.izquierda, "izquierda") ?: Edp.validar(problema.derecha, "derecha") ?: Edp.validar(problema.abajo, "de abajo") ?: Edp.validar(problema.arriba, "de arriba"))
            ?.let { return Resultado.fallo(it) }
        val p = problema.copy(
            izquierda = Edp.normalizar(problema.izquierda), derecha = Edp.normalizar(problema.derecha),
            abajo = Edp.normalizar(problema.abajo), arriba = Edp.normalizar(problema.arriba),
        )
        val lados = listOf(p.izquierda, p.derecha, p.abajo, p.arriba)
        val avisos = ArrayList<Aviso>()
        val energia = Edp.avisosEnergia(
            listOf(Triple(p.izquierda, true, "del lado izquierdo"), Triple(p.derecha, false, "del lado derecho"), Triple(p.abajo, true, "del lado de abajo"), Triple(p.arriba, false, "del lado de arriba")),
            "la matriz deja de ser definida positiva y la solución podría no ser única; se resuelve con MINRES en lugar del gradiente conjugado.",
        )
        avisos.addAll(energia)
        val indefinida = energia.isNotEmpty()
        val principal = try {
            if (lados.none { it is Frontera.Dirichlet || Edp.sigma(it) != 0.0 }) return Resultado.fallo(todoNeumann(p, nx, ny, ctx))
            integrar(p, nx, ny, tolerancia, indefinida, ctx)
        } catch (e: Edp.NoDefinida) {
            return Resultado.fallo(e.error)
        } catch (e: FalloInterno) {
            return Resultado.fallo(e.error)
        }
        val x = DoubleArray(nx + 1) { p.a + it * (p.b - p.a) / nx }
        val y = DoubleArray(ny + 1) { p.c + it * (p.d - p.c) / ny }
        // error estimado: la malla con la mitad de intervalos (si nx y ny son pares), comparada en sus nodos
        var errorEst: ErrorEstimado? = null
        var comprobacion: Comprobacion? = null
        if (nx % 2 == 0 && ny % 2 == 0 && nx >= 4 && ny >= 4) {
            try {
                val gruesa = integrar(p, nx / 2, ny / 2, tolerancia, indefinida, ctx)
                var diff = 0.0
                var escala = 0.0
                for (j in 0..ny / 2) for (i in 0..nx / 2) {
                    diff = max(diff, abs(gruesa.u[j][i] - principal.u[2 * j][2 * i]))
                    escala = max(escala, abs(principal.u[2 * j][2 * i]))
                }
                errorEst = ErrorEstimado(diff, if (escala > 0) diff / escala else null, OrigenError.DIFERENCIA_ENTRE_MALLAS)
                comprobacion = Comprobacion("malla de ${nx / 2}×${ny / 2} y residuo del sistema", (diff <= 0.05 * escala || diff == 0.0) && principal.eta <= 100 * tolerancia, if (escala > 0) diff / escala else diff)
            } catch (e: FalloInterno) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "No se pudo resolver la malla más gruesa: ${e.error.mensaje}"))
            }
        } else {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Con un número impar de intervalos no se compara con la malla de la mitad: no hay error estimado."))
            comprobacion = Comprobacion("residuo del sistema", principal.eta <= 100 * tolerancia, principal.eta)
        }
        return Resultado.exito(
            SolucionPoisson(x, y, principal.u, principal.iteraciones),
            CriterioParada.ToleranciaRelativa(tolerancia), MetodoId.EDP_POISSON,
            errorEstimado = errorEst, iteraciones = principal.iteraciones, evaluaciones = ctx.evaluaciones, avisos = avisos, comprobacion = comprobacion,
        )
    }

    private class FalloInterno(val error: ErrorNumerico) : Exception()

    /** Valor de Dirichlet de un nodo del borde (en una esquina con dos lados de Dirichlet, la media), o null si no es de Dirichlet. */
    private fun dirichlet(p: ProblemaPoisson, i: Int, j: Int, nx: Int, ny: Int, x: Double, y: Double, ctx: ContextoCalculo): Double? {
        val valores = ArrayList<Double>(2)
        if (i == 0 && p.izquierda is Frontera.Dirichlet) valores.add(Edp.evaluar(p.izquierda.valor, y, "la condición izquierda", ctx))
        if (i == nx && p.derecha is Frontera.Dirichlet) valores.add(Edp.evaluar(p.derecha.valor, y, "la condición derecha", ctx))
        if (j == 0 && p.abajo is Frontera.Dirichlet) valores.add(Edp.evaluar(p.abajo.valor, x, "la condición de abajo", ctx))
        if (j == ny && p.arriba is Frontera.Dirichlet) valores.add(Edp.evaluar(p.arriba.valor, x, "la condición de arriba", ctx))
        return if (valores.isEmpty()) null else valores.average()
    }

    /**
     * Ensambla A·u = rhs (A = −Δ discreto, con las filas de Neumann escaladas) sobre los nodos que no son de Dirichlet. [conocidos] lleva los valores de
     * Dirichlet (NaN en las incógnitas) e [indice] el número de incógnita de cada nodo (−1 en los de Dirichlet).
     */
    private class Sistema(val coo: Coo, val rhs: DoubleArray, val indice: IntArray, val conocidos: DoubleArray)

    private fun ensamblar(p: ProblemaPoisson, nx: Int, ny: Int, ctx: ContextoCalculo): Sistema {
        val hx = (p.b - p.a) / nx
        val hy = (p.d - p.c) / ny
        val ix2 = 1 / (hx * hx)
        val iy2 = 1 / (hy * hy)
        val nNodos = (nx + 1) * (ny + 1)
        val conocidos = DoubleArray(nNodos) { Double.NaN }
        val indice = IntArray(nNodos) { -1 }
        var m = 0
        for (j in 0..ny) for (i in 0..nx) {
            if (i % 64 == 0) ctx.punto()
            val v = dirichlet(p, i, j, nx, ny, p.a + i * hx, p.c + j * hy, ctx)
            if (v != null) conocidos[j * (nx + 1) + i] = v else indice[j * (nx + 1) + i] = m++
        }
        ctx.reservarCeldas(12L * m)
        val fila = IntArray(5 * m)
        val col = IntArray(5 * m)
        val valor = DoubleArray(5 * m)
        var nnz = 0
        val rhs = DoubleArray(m)
        for (j in 0..ny) for (i in 0..nx) {
            val k = indice[j * (nx + 1) + i]
            if (k < 0) continue
            val x = p.a + i * hx
            val y = p.c + j * hy
            val pesoX = if (i == 0 || i == nx) 0.5 else 1.0
            val pesoY = if (j == 0 || j == ny) 0.5 else 1.0
            val w = pesoX * pesoY
            var diag = 0.0
            var b = -Edp.evaluar2(p.f, x, y, "f", ctx)
            // vecinos en x: coeficiente −1/Δx² cada uno (−2/Δx² al único vecino real si el nodo es de Neumann), con el punto fantasma
            fun vecino(ii: Int, jj: Int, coef: Double) {
                val q = jj * (nx + 1) + ii
                val kk = indice[q]
                if (kk >= 0) { fila[nnz] = k; col[nnz] = kk; valor[nnz] = w * coef; nnz++ } else b -= coef * conocidos[q]
            }
            if (i == 0) {
                // u_x = γ − σ·u: u_{−1} = u_1 − 2Δx·(γ − σ·u_0)  →  −(2u_1 − (2 − 2Δx·σ)·u_0 − 2Δx·γ)/Δx²
                val g = Edp.gamma(p.izquierda, Edp.evaluar(p.izquierda.valor, y, "la condición izquierda", ctx))
                vecino(1, j, -2 * ix2); diag += (2 - 2 * hx * Edp.sigma(p.izquierda)) * ix2; b -= 2 * hx * g * ix2
            } else if (i == nx) {
                // u_{n+1} = u_{n−1} + 2Δx·(γ − σ·u_n)  →  −(2u_{n−1} − (2 + 2Δx·σ)·u_n + 2Δx·γ)/Δx²
                val g = Edp.gamma(p.derecha, Edp.evaluar(p.derecha.valor, y, "la condición derecha", ctx))
                vecino(nx - 1, j, -2 * ix2); diag += (2 + 2 * hx * Edp.sigma(p.derecha)) * ix2; b += 2 * hx * g * ix2
            } else {
                vecino(i - 1, j, -ix2); vecino(i + 1, j, -ix2); diag += 2 * ix2
            }
            if (j == 0) {
                val g = Edp.gamma(p.abajo, Edp.evaluar(p.abajo.valor, x, "la condición de abajo", ctx))
                vecino(i, 1, -2 * iy2); diag += (2 - 2 * hy * Edp.sigma(p.abajo)) * iy2; b -= 2 * hy * g * iy2
            } else if (j == ny) {
                val g = Edp.gamma(p.arriba, Edp.evaluar(p.arriba.valor, x, "la condición de arriba", ctx))
                vecino(i, ny - 1, -2 * iy2); diag += (2 + 2 * hy * Edp.sigma(p.arriba)) * iy2; b += 2 * hy * g * iy2
            } else {
                vecino(i, j - 1, -iy2); vecino(i, j + 1, -iy2); diag += 2 * iy2
            }
            fila[nnz] = k; col[nnz] = k; valor[nnz] = w * diag; nnz++
            rhs[k] = w * b
        }
        return Sistema(Coo(m, m, fila.copyOf(nnz), col.copyOf(nnz), valor.copyOf(nnz)), rhs, indice, conocidos)
    }

    /**
     * Ensambla y resuelve. NOTA sobre los «b −= 2Δx·g/Δx²»: en un nodo de Neumann (i = 0) la ecuación es −(u_{−1} − 2u_0 + u_1)/Δx² − … = −f, con
     * u_{−1} = u_1 − 2Δx·g; el término conocido +2Δx·g/Δx² pasa al otro lado restando.
     */
    private fun integrar(p: ProblemaPoisson, nx: Int, ny: Int, tolerancia: Double, indefinida: Boolean, ctx: ContextoCalculo): Integrada {
        val s = ensamblar(p, nx, ny, ctx)
        val a = s.coo.aCsr(ctx).let { it.csr ?: throw FalloInterno(it.error!!) }
        val maxIter = maxOf(1000, 4 * (nx + ny) * 10)
        val r = if (indefinida) {
            // MINRES admite una matriz simétrica indefinida; el precondicionador de Jacobi solo si la diagonal es positiva (debe ser SPD)
            val diagonalPositiva = s.coo.fila.indices.all { s.coo.fila[it] != s.coo.columna[it] || s.coo.valor[it] > 0 }
            val prec = if (diagonalPositiva) TipoPrecondicionador.JACOBI else TipoPrecondicionador.NINGUNO
            Minres.resolver(a, s.rhs, OpcionesDispersas(tolerancia = tolerancia, maxIteraciones = 10 * maxIter, precondicionador = prec), ctx)
        } else {
            Pcg.resolver(a, s.rhs, OpcionesDispersas(tolerancia = tolerancia, maxIteraciones = maxIter, precondicionador = TipoPrecondicionador.IC0), ctx)
        }
        val sol = when (r) {
            is Resultado.Fallo -> throw FalloInterno(r.error)
            is Resultado.Exito -> r.valor
        }
        val xs = sol.x.aArray()
        val u = Array(ny + 1) { j -> DoubleArray(nx + 1) { i -> val q = j * (nx + 1) + i; if (s.indice[q] >= 0) xs[s.indice[q]] else s.conocidos[q] } }
        return Integrada(u, r.iteraciones, sol.errorHaciaAtras)
    }

    /**
     * Neumann en los cuatro lados: la matriz es singular (las constantes están en su núcleo). La ecuación discreta tiene solución si la suma de
     * las filas (escaladas) del término independiente es 0, la versión discreta de ∫f = ∮∂u/∂n; entonces la solución no es única.
     */
    private fun todoNeumann(p: ProblemaPoisson, nx: Int, ny: Int, ctx: ContextoCalculo): ErrorNumerico {
        val s = ensamblar(p, nx, ny, ctx)
        val suma = s.rhs.sum()
        val escala = s.rhs.sumOf { abs(it) }
        return if (abs(suma) <= 1e-10 * max(escala, Double.MIN_VALUE) || escala == 0.0) {
            ErrorNumerico.SinUnicidad("con Neumann en los cuatro lados, si u es solución también lo es u + C; ponga Dirichlet al menos en un lado")
        } else {
            ErrorNumerico.ProblemaIncompatible("con Neumann en los cuatro lados hace falta ∫f = ∮∂u/∂n (lo que entra por el borde debe compensar la fuente), y aquí no se cumple")
        }
    }
}
