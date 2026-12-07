package es.rafael.calcnumerica.core.fem

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.SeleccionAutovalores
import es.rafael.calcnumerica.core.mesh.Cuadratura
import es.rafael.calcnumerica.core.mesh.Frontera
import es.rafael.calcnumerica.core.mesh.Malla
import es.rafael.calcnumerica.core.sparse.Coo
import es.rafael.calcnumerica.core.sparse.Csr
import es.rafael.calcnumerica.core.sparse.Lanczos
import es.rafael.calcnumerica.core.sparse.OpcionesDispersas
import es.rafael.calcnumerica.core.sparse.Pcg
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** La condición de un lado de la frontera: Dirichlet u = g, o Neumann k·∂u/∂n = h (n la normal exterior). */
sealed interface CondicionFem {
    class Dirichlet(val g: (Double, Double) -> Double) : CondicionFem
    class Neumann(val h: (Double, Double) -> Double) : CondicionFem
}

/** −∇·(k∇u) + c·u = f en el dominio de la [malla], con una condición en cada lado de la frontera ([condiciones] por su etiqueta). */
class ProblemaFem2D(
    val malla: Malla,
    val k: (Double, Double) -> Double,
    val c: (Double, Double) -> Double,
    val f: (Double, Double) -> Double,
    val condiciones: (Frontera) -> CondicionFem,
)

/** La solución nodal [u], el estimador de error de cada triángulo [estimador] (η_K) y el global η = √Σ η_K². */
class SolucionFem2D internal constructor(val malla: Malla, u: DoubleArray, val estimador: DoubleArray, val estimadorGlobal: Double, val iteraciones: Int) : ConSalidas {
    private val valores = u.copyOf()
    val u: DoubleArray get() = valores
    override fun salidas(): List<Salida> = listOf(
        Salida("u", Valor.Vector(valores)),
        Salida("tabla", Valor.Tabla(listOf("x", "y", "u"), (0 until malla.numNodos).map { doubleArrayOf(malla.x[it], malla.y[it], valores[it]) })),
        Salida("η", Valor.Escalar(estimadorGlobal)),
    )
}

/** Los errores frente a una solución exacta: ‖u − u_h‖ en L² y la seminorma |u − u_h|₁ en H¹. */
class ErroresFem(val l2: Double, val h1: Double)

/** Una fila del estudio de convergencia: el tamaño h, nodos y triángulos, el estimador η y, si hay solución exacta, los errores. */
class FilaConvergencia(val h: Double, val nodos: Int, val triangulos: Int, val eta: Double, val errores: ErroresFem?)

/**
 * El estudio de convergencia: la solución en la malla más fina y una fila por malla (la dada y sus refinamientos uniformes), con los órdenes
 * observados log(eᵢ₋₁/eᵢ)/log(hᵢ₋₁/hᵢ) de η, del error L² y del H¹.
 */
class EstudioFem2D internal constructor(val solucion: SolucionFem2D, val filas: List<FilaConvergencia>) : ConSalidas {
    fun orden(i: Int, valor: (FilaConvergencia) -> Double?): Double? {
        if (i == 0) return null
        val a = valor(filas[i - 1]) ?: return null
        val b = valor(filas[i]) ?: return null
        if (!(a > 0 && b > 0)) return null
        return kotlin.math.ln(a / b) / kotlin.math.ln(filas[i - 1].h / filas[i].h)
    }

    override fun salidas(): List<Salida> = solucion.salidas() + Salida(
        "convergencia",
        Valor.Tabla(listOf("h", "nodos", "η", "error L²", "error H¹"), filas.map { doubleArrayOf(it.h, it.nodos.toDouble(), it.eta, it.errores?.l2 ?: 0.0, it.errores?.h1 ?: 0.0) }),
    )
}

/** Los primeros modos: valores λ (ascendentes) y las formas nodales (con 0 en los nodos de Dirichlet), normalizadas con uᵀMu = 1. */
class ModosFem internal constructor(val malla: Malla, val valores: DoubleArray, val modos: List<DoubleArray>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("λ", Valor.Vector(valores)),
        Salida("modos", Valor.Tabla(listOf("x", "y") + modos.indices.map { "φ${it + 1}" }, (0 until malla.numNodos).map { i -> DoubleArray(2 + modos.size) { c -> when (c) { 0 -> malla.x[i]; 1 -> malla.y[i]; else -> modos[c - 2][i] } } })),
    )
}

/**
 * **Elementos finitos lineales en 2D** (fase 23H; Brenner y Scott, *The Mathematical Theory of Finite Element Methods*, 2008; Johnson, *Numerical
 * Solution of PDE by the FEM*, 1987) para −∇·(k∇u) + c·u = f sobre una malla de triángulos (23G):
 * - **Ensamblado** en COO → CSR (los duplicados se suman): rigidez ∫ k ∇φᵢ·∇φⱼ (k por Dunavant de grado 2), masa ∫ c φᵢφⱼ y carga ∫ f φᵢ
 *   (Dunavant de grado 4), Neumann ∫ h φᵢ ds (Gauss-Legendre de 3 puntos en cada arista).
 * - **Dirichlet por eliminación** (u = g en sus nodos, pasa al lado derecho) y el sistema SPD de los nodos libres por el **PCG con IC(0)** de la 7B.
 *   Neumann puro con c ≡ 0: se comprueba la compatibilidad ∫f + ∮h = 0 (si no, error tipado), se fija un nodo y se resta la media.
 * - **Estimador de residuo** (Verfürth, 1996): η_K² = h_K²‖f − c·u_h + ∇k·∇u_h‖²_K + ½ Σ h_E‖[k∂u_h/∂n]‖²_E (aristas interiores) + Σ h_E‖h −
 *   k∂u_h/∂n‖²_E (Neumann).
 * Convergencia en mallas regulares: ‖u − u_h‖ = O(h²) en L² y O(h) en H¹.
 */
object Fem2D {
    private class Evaluacion(val x: Double, val y: Double) : ExcepcionLigera(null)

    private fun ev(f: (Double, Double) -> Double, x: Double, y: Double): Double {
        val v = f(x, y)
        if (!v.isFinite()) throw Evaluacion(x, y)
        return v
    }

    fun resolver(p: ProblemaFem2D, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SolucionFem2D> {
        val m = p.malla
        val n = m.numNodos
        ctx.reservarCeldas(30L * m.numTriangulos + 10L * n)
        return try {
            resolverInterno(p, ctx)
        } catch (e: Evaluacion) {
            Resultado.fallo(ErrorNumerico.FuncionNoDefinida(e.x, "una función del problema no está definida en (${e.x}, ${e.y})"))
        }
    }

    private fun resolverInterno(p: ProblemaFem2D, ctx: ContextoCalculo): Resultado<SolucionFem2D> {
        val m = p.malla
        val n = m.numNodos
        val nt = m.numTriangulos
        val reglaK = Cuadratura.triangulo(2)
        val regla = Cuadratura.triangulo(4)
        // nodos de Dirichlet (ganan a Neumann en las esquinas)
        val dirichlet = BooleanArray(n)
        val valorD = DoubleArray(n)
        var hayNeumann = false
        for (fr in m.fronteras) when (val c = p.condiciones(fr.frontera)) {
            is CondicionFem.Dirichlet -> for (v in intArrayOf(fr.a, fr.b)) { dirichlet[v] = true; valorD[v] = ev(c.g, m.x[v], m.y[v]) }
            is CondicionFem.Neumann -> hayNeumann = true
        }
        val filas = IntArray(9 * nt); val cols = IntArray(9 * nt); val vals = DoubleArray(9 * nt)
        val b = DoubleArray(n)
        var cNula = true
        var nz = 0
        val bx = DoubleArray(3); val by = DoubleArray(3)
        for (t in 0 until nt) {
            if (t % 2048 == 0) ctx.punto()
            val v = intArrayOf(m.nodo(t, 0), m.nodo(t, 1), m.nodo(t, 2))
            val area = m.area(t)
            for (i in 0 until 3) {
                val j = v[(i + 1) % 3]; val k = v[(i + 2) % 3]
                bx[i] = (m.y[j] - m.y[k]) / (2 * area); by[i] = (m.x[k] - m.x[j]) / (2 * area)
            }
            var kMedia = 0.0
            for (q in reglaK.pesos.indices) {
                val x = reglaK.l1[q] * m.x[v[0]] + reglaK.l2[q] * m.x[v[1]] + reglaK.l3[q] * m.x[v[2]]
                val y = reglaK.l1[q] * m.y[v[0]] + reglaK.l2[q] * m.y[v[1]] + reglaK.l3[q] * m.y[v[2]]
                val kv = ev(p.k, x, y)
                if (!(kv > 0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("k", "debe ser positiva en todo el dominio y k($x, $y) = $kv"))
                kMedia += reglaK.pesos[q] * kv
            }
            val ke = Array(3) { DoubleArray(3) }
            for (i in 0 until 3) for (j in 0 until 3) ke[i][j] = kMedia * area * (bx[i] * bx[j] + by[i] * by[j])
            for (q in regla.pesos.indices) {
                val l = doubleArrayOf(regla.l1[q], regla.l2[q], regla.l3[q])
                val x = l[0] * m.x[v[0]] + l[1] * m.x[v[1]] + l[2] * m.x[v[2]]
                val y = l[0] * m.y[v[0]] + l[1] * m.y[v[1]] + l[2] * m.y[v[2]]
                val cv = ev(p.c, x, y)
                if (cv < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("c", "debe ser ≥ 0 en todo el dominio (si no, el problema puede no tener solución única) y c($x, $y) = $cv"))
                if (cv != 0.0) cNula = false
                val fv = ev(p.f, x, y)
                val w = regla.pesos[q] * area
                for (i in 0 until 3) {
                    b[v[i]] += w * fv * l[i]
                    for (j in 0 until 3) ke[i][j] += w * cv * l[i] * l[j]
                }
            }
            for (i in 0 until 3) for (j in 0 until 3) { filas[nz] = v[i]; cols[nz] = v[j]; vals[nz] = ke[i][j]; nz++ }
        }
        // Neumann: ∫ h φᵢ ds en cada arista
        val gl = Cuadratura.segmento(3)
        for (fr in m.fronteras) {
            val c = p.condiciones(fr.frontera) as? CondicionFem.Neumann ?: continue
            val ax = m.x[fr.a]; val ay = m.y[fr.a]; val bxx = m.x[fr.b]; val byy = m.y[fr.b]
            val largo = sqrt((bxx - ax) * (bxx - ax) + (byy - ay) * (byy - ay))
            for (q in gl.nodos.indices) {
                val s = gl.nodos[q]
                val h = ev(c.h, ax + s * (bxx - ax), ay + s * (byy - ay))
                b[fr.a] += gl.pesos[q] * largo * h * (1 - s)
                b[fr.b] += gl.pesos[q] * largo * h * s
            }
        }
        val avisos = ArrayList<Aviso>()
        val sinDirichlet = dirichlet.none { it }
        if (sinDirichlet && cNula) {
            // Neumann puro: compatibilidad ∫f + ∮h = Σ bᵢ = 0; se fija el nodo 0 y luego se resta la media
            val suma = b.sum()
            val escala = b.sumOf { abs(it) }
            if (abs(suma) > 1e-8 * max(escala, 1e-300)) {
                return Resultado.fallo(ErrorNumerico.ProblemaIncompatible("con Neumann en toda la frontera y c = 0 hace falta ∫f + ∮h = 0 (compatibilidad) y aquí vale ${"%.4g".formatearRaiz(suma)}"))
            }
            dirichlet[0] = true; valorD[0] = 0.0
            avisos.add(Aviso(CodigoAviso.GENERAL, "con Neumann en toda la frontera la solución está definida salvo una constante: se da la de media nula"))
        }
        // los nodos libres y el sistema reducido
        val libre = IntArray(n) { -1 }
        var nl = 0
        for (i in 0 until n) if (!dirichlet[i]) libre[i] = nl++
        val u = DoubleArray(n) { if (dirichlet[it]) valorD[it] else 0.0 }
        var iteraciones = 0
        var residuo: Residuo? = null
        if (nl > 0) {
            val bl = DoubleArray(nl)
            for (i in 0 until n) if (libre[i] >= 0) bl[libre[i]] += b[i]
            val fi = ArrayList<Int>(nz); val co = ArrayList<Int>(nz); val va = ArrayList<Double>(nz)
            for (e in 0 until nz) {
                val i = filas[e]; val j = cols[e]
                if (libre[i] < 0) continue
                if (libre[j] >= 0) { fi.add(libre[i]); co.add(libre[j]); va.add(vals[e]) } else bl[libre[i]] -= vals[e] * u[j]
            }
            val csr = Coo(nl, nl, fi.toIntArray(), co.toIntArray(), va.toDoubleArray()).aCsr(ctx).csr ?: return Resultado.fallo(ErrorNumerico.ErrorInterno("no se pudo ensamblar la matriz", null))
            val r = Pcg.resolver(csr, bl, OpcionesDispersas(tolerancia = 1e-13, maxIteraciones = max(2000, 4 * nl), precondicionador = TipoPrecondicionador.IC0), ctx)
            val sol = when (r) {
                is Resultado.Exito -> r
                is Resultado.Fallo -> return Resultado.fallo(r.error, iteraciones = r.iteraciones)
            }
            val x = sol.valor.x
            for (i in 0 until n) if (libre[i] >= 0) u[i] = x[libre[i]]
            iteraciones = sol.iteraciones
            residuo = sol.residuo
        }
        if (sinDirichlet && cNula) {
            // media nula (con la masa concentrada: el área asociada a cada nodo)
            val peso = DoubleArray(n)
            for (t in 0 until nt) for (k in 0 until 3) peso[m.nodo(t, k)] += m.area(t) / 3
            val media = (0 until n).sumOf { peso[it] * u[it] } / peso.sum()
            for (i in 0 until n) u[i] -= media
        }
        val est = estimador(p, u)
        val eta = sqrt(est.sumOf { it * it })
        return Resultado.exito(
            SolucionFem2D(m, u, est, eta, iteraciones), CriterioParada.MetodoDirecto, MetodoId.FEM_POISSON_2D,
            errorEstimado = ErrorEstimado(eta, null, OrigenError.COTA_TEORICA), residuo = residuo, iteraciones = iteraciones,
            comprobacion = Comprobacion("sistema SPD resuelto por PCG con IC(0) (residuo verdadero)", true, residuo?.relativo ?: 0.0),
            avisos = avisos,
        )
    }

    /** El gradiente de u_h en el triángulo [t] (constante) y los gradientes de las tres funciones base. */
    private fun gradiente(m: Malla, t: Int, u: DoubleArray): DoubleArray {
        val area = m.area(t)
        var gx = 0.0; var gy = 0.0
        for (i in 0 until 3) {
            val vi = m.nodo(t, i); val j = m.nodo(t, (i + 1) % 3); val k = m.nodo(t, (i + 2) % 3)
            gx += u[vi] * (m.y[j] - m.y[k]) / (2 * area); gy += u[vi] * (m.x[k] - m.x[j]) / (2 * area)
        }
        return doubleArrayOf(gx, gy)
    }

    /** El estimador de residuo de cada triángulo. */
    private fun estimador(p: ProblemaFem2D, u: DoubleArray): DoubleArray {
        val m = p.malla
        val nt = m.numTriangulos
        val regla = Cuadratura.triangulo(4)
        val eta2 = DoubleArray(nt)
        val grad = Array(nt) { gradiente(m, it, u) }
        val kc = DoubleArray(nt)
        for (t in 0 until nt) {
            val (cx, cy) = m.centroide(t)
            kc[t] = ev(p.k, cx, cy)
            var hK = 0.0
            for (i in 0 until 3) { val a = m.nodo(t, i); val b = m.nodo(t, (i + 1) % 3); hK = max(hK, sqrt((m.x[a] - m.x[b]) * (m.x[a] - m.x[b]) + (m.y[a] - m.y[b]) * (m.y[a] - m.y[b]))) }
            // ∇k en el centroide por diferencias centradas (∇·(k∇u_h) = ∇k·∇u_h con u_h lineal)
            val d = 1e-6 * max(1.0, hK)
            val dkx = (ev(p.k, cx + d, cy) - ev(p.k, cx - d, cy)) / (2 * d)
            val dky = (ev(p.k, cx, cy + d) - ev(p.k, cx, cy - d)) / (2 * d)
            val area = m.area(t)
            var r2 = 0.0
            for (q in regla.pesos.indices) {
                val l1 = regla.l1[q]; val l2 = regla.l2[q]; val l3 = regla.l3[q]
                val a = m.nodo(t, 0); val b = m.nodo(t, 1); val c = m.nodo(t, 2)
                val x = l1 * m.x[a] + l2 * m.x[b] + l3 * m.x[c]
                val y = l1 * m.y[a] + l2 * m.y[b] + l3 * m.y[c]
                val uh = l1 * u[a] + l2 * u[b] + l3 * u[c]
                val res = ev(p.f, x, y) - ev(p.c, x, y) * uh + dkx * grad[t][0] + dky * grad[t][1]
                r2 += regla.pesos[q] * area * res * res
            }
            eta2[t] = hK * hK * r2
        }
        // saltos del flujo en las aristas interiores y residuo de Neumann
        val vecinos = HashMap<Long, Int>(3 * nt)
        val n = m.numNodos.toLong()
        for (t in 0 until nt) for (i in 0 until 3) {
            val a = m.nodo(t, i); val b = m.nodo(t, (i + 1) % 3)
            val key = minOf(a, b) * n + maxOf(a, b)
            val otro = vecinos.remove(key)
            if (otro == null) { vecinos[key] = t; continue }
            // normal unitaria de la arista (a, b), exterior a t (t es antihorario: la normal exterior es (dy, −dx))
            val dx = m.x[b] - m.x[a]; val dy = m.y[b] - m.y[a]
            val largo = sqrt(dx * dx + dy * dy)
            val nx = dy / largo; val ny = -dx / largo
            val salto = (kc[t] * grad[t][0] - kc[otro] * grad[otro][0]) * nx + (kc[t] * grad[t][1] - kc[otro] * grad[otro][1]) * ny
            val contrib = 0.5 * largo * salto * salto * largo
            eta2[t] += contrib; eta2[otro] += contrib
        }
        // lo que queda en «vecinos» son las aristas de frontera: en las de Neumann, h − k∂u_h/∂n
        val porArista = HashMap<Long, Frontera>()
        for (fr in m.fronteras) porArista[minOf(fr.a, fr.b) * n + maxOf(fr.a, fr.b)] = fr.frontera
        val gl = Cuadratura.segmento(3)
        for ((key, t) in vecinos) {
            val cond = porArista[key]?.let { p.condiciones(it) } as? CondicionFem.Neumann ?: continue
            val a = (key / n).toInt(); val b = (key % n).toInt()
            // la orientación de la normal exterior: la del lado tal como aparece en t
            var ia = a; var ib = b
            for (i in 0 until 3) if (m.nodo(t, i) == b && m.nodo(t, (i + 1) % 3) == a) { ia = b; ib = a }
            val dx = m.x[ib] - m.x[ia]; val dy = m.y[ib] - m.y[ia]
            val largo = sqrt(dx * dx + dy * dy)
            val flujo = kc[t] * (grad[t][0] * dy - grad[t][1] * dx) / largo
            var r2 = 0.0
            for (q in gl.nodos.indices) {
                val s = gl.nodos[q]
                val d = ev(cond.h, m.x[ia] + s * dx, m.y[ia] + s * dy) - flujo
                r2 += gl.pesos[q] * largo * d * d
            }
            eta2[t] += largo * r2
        }
        return DoubleArray(nt) { sqrt(eta2[it]) }
    }

    /**
     * El estudio de convergencia: resuelve en la malla de [base] y en [niveles] refinamientos uniformes (cada triángulo en 4), con el error frente a
     * [exacta] si se da. Cada malla multiplica por 4 los triángulos: como mucho 4 niveles.
     */
    fun estudio(base: ProblemaFem2D, niveles: Int, exacta: ((Double, Double) -> Double)?, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EstudioFem2D> {
        if (niveles !in 0..4) return Resultado.fallo(ErrorNumerico.ParametroInvalido("refinamientos", "entre 0 y 4"))
        var malla = base.malla
        val filas = ArrayList<FilaConvergencia>()
        var ultimo: Resultado.Exito<SolucionFem2D>? = null
        for (nivel in 0..niveles) {
            ctx.punto()
            if (nivel > 0) malla = malla.refinarUniforme()
            val r = resolver(ProblemaFem2D(malla, base.k, base.c, base.f, base.condiciones), ctx)
            val e = when (r) {
                is Resultado.Exito -> r
                is Resultado.Fallo -> return Resultado.fallo(r.error, iteraciones = r.iteraciones, avisos = r.avisos)
            }
            ultimo = e
            filas.add(FilaConvergencia(malla.tamano(), malla.numNodos, malla.numTriangulos, e.valor.estimadorGlobal, exacta?.let { errores(e.valor, it) }))
        }
        val u = checkNotNull(ultimo)
        val avisos = ArrayList(u.avisos)
        if (filas.size >= 3) {
            val est = EstudioFem2D(u.valor, filas)
            val o = est.orden(filas.size - 1) { it.errores?.l2 }
            if (o != null && kotlin.math.abs(o - 2) > 0.5) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "el orden observado en L² es ${"%.2f".formatearRaiz(o)} (el teórico es 2): la solución puede no ser suave (esquinas entrantes, coeficientes discontinuos)"))
        }
        return Resultado.exito(
            EstudioFem2D(u.valor, filas), u.criterioParada, MetodoId.FEM_POISSON_2D,
            errorEstimado = u.errorEstimado, residuo = u.residuo, iteraciones = u.iteraciones, comprobacion = u.comprobacion, avisos = avisos,
        )
    }

    /** Los errores en L² y H¹ (seminorma) frente a la solución exacta [u] (su gradiente por diferencias centradas en cada punto de cuadratura). */
    fun errores(s: SolucionFem2D, u: (Double, Double) -> Double): ErroresFem {
        val m = s.malla
        val regla = Cuadratura.triangulo(6)
        var l2 = 0.0; var h1 = 0.0
        for (t in 0 until m.numTriangulos) {
            val g = gradiente(m, t, s.u)
            val area = m.area(t)
            val a = m.nodo(t, 0); val b = m.nodo(t, 1); val c = m.nodo(t, 2)
            for (q in regla.pesos.indices) {
                val x = regla.l1[q] * m.x[a] + regla.l2[q] * m.x[b] + regla.l3[q] * m.x[c]
                val y = regla.l1[q] * m.y[a] + regla.l2[q] * m.y[b] + regla.l3[q] * m.y[c]
                val uh = regla.l1[q] * s.u[a] + regla.l2[q] * s.u[b] + regla.l3[q] * s.u[c]
                val d = 1e-5 * max(1.0, max(abs(x), abs(y)))
                val ux = (u(x + d, y) - u(x - d, y)) / (2 * d)
                val uy = (u(x, y + d) - u(x, y - d)) / (2 * d)
                val w = regla.pesos[q] * area
                val e = u(x, y) - uh
                l2 += w * e * e
                h1 += w * ((ux - g[0]) * (ux - g[0]) + (uy - g[1]) * (uy - g[1]))
            }
        }
        return ErroresFem(sqrt(l2), sqrt(h1))
    }

    /**
     * **Análisis modal** −∇·(k∇u) = λ·u: K u = λ M u con la masa consistente (|T|/12·[2 1 1; 1 2 1; 1 1 2]), los nodos de Dirichlet eliminados y
     * los primeros [k] modos por el Lanczos de la 23A (con su recuento de Sturm).
     */
    fun modal(m: Malla, kf: (Double, Double) -> Double, condiciones: (Frontera) -> CondicionFem, k: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<ModosFem> {
        val n = m.numNodos
        val dirichlet = BooleanArray(n)
        for (fr in m.fronteras) if (condiciones(fr.frontera) is CondicionFem.Dirichlet) { dirichlet[fr.a] = true; dirichlet[fr.b] = true }
        val libre = IntArray(n) { -1 }
        var nl = 0
        for (i in 0 until n) if (!dirichlet[i]) libre[i] = nl++
        if (k < 1 || k > nl) return Resultado.fallo(ErrorNumerico.ParametroInvalido("número de modos", "debe estar entre 1 y $nl (los nodos libres)"))
        val kf2 = ArrayList<Int>(); val kc = ArrayList<Int>(); val kv = ArrayList<Double>()
        val mv = ArrayList<Double>()
        val regla = Cuadratura.triangulo(2)
        for (t in 0 until m.numTriangulos) {
            val v = intArrayOf(m.nodo(t, 0), m.nodo(t, 1), m.nodo(t, 2))
            val area = m.area(t)
            var kMedia = 0.0
            for (q in regla.pesos.indices) {
                val x = regla.l1[q] * m.x[v[0]] + regla.l2[q] * m.x[v[1]] + regla.l3[q] * m.x[v[2]]
                val y = regla.l1[q] * m.y[v[0]] + regla.l2[q] * m.y[v[1]] + regla.l3[q] * m.y[v[2]]
                val kk = kf(x, y)
                if (!(kk > 0 && kk.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("k", "debe ser positiva y finita en todo el dominio"))
                kMedia += regla.pesos[q] * kk
            }
            for (i in 0 until 3) for (j in 0 until 3) {
                val li = libre[v[i]]; val lj = libre[v[j]]
                if (li < 0 || lj < 0) continue
                val ii = v[(i + 1) % 3]; val ik = v[(i + 2) % 3]; val ji = v[(j + 1) % 3]; val jk = v[(j + 2) % 3]
                val bxi = (m.y[ii] - m.y[ik]) / (2 * area); val byi = (m.x[ik] - m.x[ii]) / (2 * area)
                val bxj = (m.y[ji] - m.y[jk]) / (2 * area); val byj = (m.x[jk] - m.x[ji]) / (2 * area)
                kf2.add(li); kc.add(lj); kv.add(kMedia * area * (bxi * bxj + byi * byj)); mv.add(area / 12 * (if (i == j) 2.0 else 1.0))
            }
        }
        val kcsr: Csr = Coo(nl, nl, kf2.toIntArray(), kc.toIntArray(), kv.toDoubleArray()).aCsr(ctx).csr ?: return Resultado.fallo(ErrorNumerico.ErrorInterno("no se pudo ensamblar K", null))
        val mcsr: Csr = Coo(nl, nl, kf2.toIntArray(), kc.toIntArray(), mv.toDoubleArray()).aCsr(ctx).csr ?: return Resultado.fallo(ErrorNumerico.ErrorInterno("no se pudo ensamblar M", null))
        val r = when (val l = Lanczos.resolver(kcsr, mcsr, SeleccionAutovalores.Menores(k), ctx)) {
            is Resultado.Exito -> l
            is Resultado.Fallo -> return Resultado.fallo(l.error, iteraciones = l.iteraciones)
        }
        val e = r.valor
        val modos = (0 until e.valores.tamano).map { j -> DoubleArray(n) { i -> if (libre[i] >= 0) e.vectores[libre[i], j] else 0.0 } }
        return Resultado.exito(
            ModosFem(m, e.valores.aArray(), modos), CriterioParada.MetodoDirecto, MetodoId.FEM_MODAL,
            residuo = r.residuo, iteraciones = r.iteraciones, comprobacion = r.comprobacion, avisos = r.avisos,
        )
    }
}
