package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.FuncionMultivariable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Una malla de triángulos en el espacio (superficie paramétrica, de revolución o implícita). Se dibuja con la MISMA escala en los tres ejes
 * (un toro se ve como un toro): el cubo [−1, 1]³ contiene la malla centrada y escalada por su mayor dimensión. [valorColor] (uno por vértice)
 * elige el color; si es null, la altura z.
 */
class Malla3D internal constructor(
    x: DoubleArray, y: DoubleArray, z: DoubleArray,
    triangulos: IntArray,
    private val valorColor: DoubleArray?,
) : ConSalidas {
    private val xs = x.copyOf(); private val ys = y.copyOf(); private val zs = z.copyOf()
    private val tri = triangulos.copyOf()
    val numVertices: Int get() = xs.size
    val numTriangulos: Int get() = tri.size / 3
    val rangos: Array<DoubleArray> = arrayOf(doubleArrayOf(xs.min(), xs.max()), doubleArrayOf(ys.min(), ys.max()), doubleArrayOf(zs.min(), zs.max()))
    private val centro = DoubleArray(3) { (rangos[it][0] + rangos[it][1]) / 2 }
    private val semi = max(max(rangos[0][1] - rangos[0][0], rangos[1][1] - rangos[1][0]), rangos[2][1] - rangos[2][0]).let { if (it > 0) it / 2 else 1.0 }

    fun vertice(k: Int) = doubleArrayOf(xs[k], ys[k], zs[k])
    fun triangulo(t: Int) = intArrayOf(tri[3 * t], tri[3 * t + 1], tri[3 * t + 2])

    /** Área de la malla: Σ |(b − a) × (c − a)|/2. */
    fun area(): Double = (0 until numTriangulos).sumOf { t -> val c = cruz(t); sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]) / 2 }

    /** Volumen encerrado (teorema de la divergencia sobre la malla orientada): |Σ a·(b × c)|/6. Solo tiene sentido si la malla es cerrada. */
    fun volumen(): Double = abs((0 until numTriangulos).sumOf { t ->
        val a = tri[3 * t]; val b = tri[3 * t + 1]; val c = tri[3 * t + 2]
        xs[a] * (ys[b] * zs[c] - zs[b] * ys[c]) - ys[a] * (xs[b] * zs[c] - zs[b] * xs[c]) + zs[a] * (xs[b] * ys[c] - ys[b] * xs[c])
    } / 6)

    private fun cruz(t: Int): DoubleArray {
        val a = tri[3 * t]; val b = tri[3 * t + 1]; val c = tri[3 * t + 2]
        val ux = xs[b] - xs[a]; val uy = ys[b] - ys[a]; val uz = zs[b] - zs[a]
        val vx = xs[c] - xs[a]; val vy = ys[c] - ys[a]; val vz = zs[c] - zs[a]
        return doubleArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
    }

    /**
     * El fotograma con la cámara [cam]: los triángulos en el orden del pintor, sombreados con 0,35 + 0,65·|n·L|. Cada triángulo abc se emite como
     * una «celda» de dos triángulos (abc y acc, degenerado) para que el renderizador de superficies (12 coordenadas por celda) lo pinte igual.
     */
    fun fotograma(cam: Camara): Fotograma3D {
        val n = numVertices
        val px = FloatArray(n); val py = FloatArray(n); val pd = DoubleArray(n)
        val tmp = DoubleArray(3)
        for (k in 0 until n) {
            cam.proyectar((xs[k] - centro[0]) / semi, (ys[k] - centro[1]) / semi, (zs[k] - centro[2]) / semi, tmp)
            px[k] = tmp[0].toFloat(); py[k] = tmp[1].toFloat(); pd[k] = tmp[2]
        }
        val m = numTriangulos
        val orden = OrdenPintor.orden(DoubleArray(m) { t -> (pd[tri[3 * t]] + pd[tri[3 * t + 1]] + pd[tri[3 * t + 2]]) / 3 })
        val col = valorColor ?: zs
        val cMin = col.min(); val cMax = col.max()
        val vertices = FloatArray(m * 12)
        val colores = IntArray(m * 6)
        val normal = DoubleArray(3)
        for ((q, t) in orden.withIndex()) {
            val a = tri[3 * t]; val b = tri[3 * t + 1]; val c = tri[3 * t + 2]
            val cr = cruz(t)
            cam.rotar(cr[0], cr[1], cr[2], normal)
            val nn = sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2])
            val luz = if (nn > 0) abs(normal[0] * Camara.LUZ[0] + normal[1] * Camara.LUZ[1] + normal[2] * Camara.LUZ[2]) / nn else 1.0
            val valor = (col[a] + col[b] + col[c]) / 3
            val color = OrdenPintor.color(if (cMax > cMin) (valor - cMin) / (cMax - cMin) else 0.5, 0.35 + 0.65 * luz)
            val v = q * 12
            vertices[v] = px[a]; vertices[v + 1] = py[a]; vertices[v + 2] = px[b]; vertices[v + 3] = py[b]; vertices[v + 4] = px[c]; vertices[v + 5] = py[c]
            vertices[v + 6] = px[a]; vertices[v + 7] = py[a]; vertices[v + 8] = px[c]; vertices[v + 9] = py[c]; vertices[v + 10] = px[c]; vertices[v + 11] = py[c]
            for (k in 0 until 6) colores[q * 6 + k] = color
        }
        val (ejes, etiquetas) = OrdenPintor.caja(cam, arrayOf(doubleArrayOf(centro[0] - semi, centro[0] + semi), doubleArrayOf(centro[1] - semi, centro[1] + semi), doubleArrayOf(centro[2] - semi, centro[2] + semi)), listOf("x", "y", "z"))
        return Fotograma3D(vertices, colores, orden, ejes, etiquetas)
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("área", Valor.Escalar(area())),
        Salida("volumen encerrado", Valor.Escalar(volumen())),
        Salida("triángulos", Valor.Escalar(numTriangulos.toDouble())),
    )
}

/** Flechas de un campo vectorial en una rejilla, con la misma escala en los tres ejes; el color, por el módulo. */
class Flechas3D internal constructor(private val base: Array<DoubleArray>, private val vector: Array<DoubleArray>, val rangos: Array<DoubleArray>, val moduloMax: Double) : ConSalidas {
    val numFlechas: Int get() = base.size
    private val centro = DoubleArray(3) { (rangos[it][0] + rangos[it][1]) / 2 }
    private val semi = max(max(rangos[0][1] - rangos[0][0], rangos[1][1] - rangos[1][0]), rangos[2][1] - rangos[2][0]).let { if (it > 0) it / 2 else 1.0 }

    /** Cada flecha: el tallo y cuatro trazos de la punta (en dos planos perpendiculares). */
    fun fotograma(cam: Camara): FotogramaCurva3D {
        val seg = ArrayList<Float>(); val col = ArrayList<Int>()
        val p = DoubleArray(3); val q = DoubleArray(3)
        fun linea(a: DoubleArray, b: DoubleArray, color: Int) {
            cam.proyectar((a[0] - centro[0]) / semi, (a[1] - centro[1]) / semi, (a[2] - centro[2]) / semi, p)
            cam.proyectar((b[0] - centro[0]) / semi, (b[1] - centro[1]) / semi, (b[2] - centro[2]) / semi, q)
            seg.add(p[0].toFloat()); seg.add(p[1].toFloat()); seg.add(q[0].toFloat()); seg.add(q[1].toFloat()); col.add(color)
        }
        for (k in base.indices) {
            val v = vector[k]
            val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
            if (!(l > 0)) continue
            val color = OrdenPintor.color(l / moduloMax, 0.95)
            val a = base[k]; val b = DoubleArray(3) { a[it] + v[it] }
            linea(a, b, color)
            // perpendiculares a la dirección
            val d = DoubleArray(3) { v[it] / l }
            val e = if (abs(d[0]) < 0.9) doubleArrayOf(1.0, 0.0, 0.0) else doubleArrayOf(0.0, 1.0, 0.0)
            val p1 = doubleArrayOf(d[1] * e[2] - d[2] * e[1], d[2] * e[0] - d[0] * e[2], d[0] * e[1] - d[1] * e[0]).let { w -> val nw = sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]); DoubleArray(3) { w[it] / nw } }
            val p2 = doubleArrayOf(d[1] * p1[2] - d[2] * p1[1], d[2] * p1[0] - d[0] * p1[2], d[0] * p1[1] - d[1] * p1[0])
            for (w in listOf(p1, p2)) for (s in listOf(-1.0, 1.0)) linea(b, DoubleArray(3) { b[it] - 0.3 * l * d[it] + s * 0.12 * l * w[it] }, color)
        }
        val (ejes, etiquetas) = OrdenPintor.caja(cam, arrayOf(doubleArrayOf(centro[0] - semi, centro[0] + semi), doubleArrayOf(centro[1] - semi, centro[1] + semi), doubleArrayOf(centro[2] - semi, centro[2] + semi)), listOf("x", "y", "z"))
        return FotogramaCurva3D(seg.toFloatArray(), col.toIntArray(), ejes, etiquetas)
    }

    override fun salidas(): List<Salida> = listOf(
        Salida("módulo máximo", Valor.Escalar(moduloMax)),
        Salida("campo", Valor.Tabla(listOf("x", "y", "z", "Fx", "Fy", "Fz"), base.indices.map { k -> doubleArrayOf(base[k][0], base[k][1], base[k][2], vector[k][0], vector[k][1], vector[k][2]) })),
    )
}

/**
 * **Gráficos 3D ampliados** (fase 27G, PH07): superficies paramétricas r(u, v), de revolución, implícitas F(x, y, z) = 0 por **marching
 * tetrahedra** (cada cubo de la rejilla en 6 tetraedros por la diagonal principal: sin los casos ambiguos del marching cubes; Doi y Koide,
 * *IEICE Trans.* E74, 1991) y campos vectoriales con flechas. Todo cancelable; un punto no definido deja un hueco.
 */
object Superficies3D {
    const val MAX_PARAM = 300
    const val MAX_IMPLICITA = 64
    const val MAX_FLECHAS = 16

    /** r(u, v) en (nu + 1) × (nv + 1) nodos; [colorPorU] colorea por u en vez de por la altura. */
    fun parametrica(r: (Double, Double) -> DoubleArray, u0: Double, u1: Double, v0: Double, v1: Double, nu: Int, nv: Int, ctx: ContextoCalculo, colorPorU: Boolean = false, metodo: MetodoId = MetodoId.GRAF3D_PARAMETRICA): Resultado<Malla3D> {
        if (!(u0.isFinite() && u1.isFinite() && v0.isFinite() && v1.isFinite()) || !(u1 > u0) || !(v1 > v0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalos", "u0 < u1 y v0 < v1, finitos"))
        if (nu !in 2..MAX_PARAM || nv !in 2..MAX_PARAM) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "entre 2 y $MAX_PARAM divisiones por parámetro"))
        val mu = nu + 1; val mv = nv + 1
        ctx.reservarCeldas(6L * mu * mv)
        val x = DoubleArray(mu * mv); val y = DoubleArray(mu * mv); val z = DoubleArray(mu * mv); val c = DoubleArray(mu * mv)
        for (j in 0..nv) {
            ctx.punto()
            val v = v0 + (v1 - v0) * j / nv
            for (i in 0..nu) {
                val u = u0 + (u1 - u0) * i / nu
                val p = r(u, v)
                val k = j * mu + i
                x[k] = p[0]; y[k] = p[1]; z[k] = p[2]; c[k] = if (colorPorU) u else p[2]
            }
            ctx.contarEvaluaciones(mu)
        }
        val ok = BooleanArray(mu * mv) { x[it].isFinite() && y[it].isFinite() && z[it].isFinite() }
        if (ok.none { it }) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "r(u, v) no está definida en ningún nodo"))
        val tri = ArrayList<Int>(nu * nv * 6)
        for (j in 0 until nv) for (i in 0 until nu) {
            val a = j * mu + i; val b = a + 1; val d = a + mu; val e = d + 1
            if (ok[a] && ok[b] && ok[e]) { tri.add(a); tri.add(b); tri.add(e) }
            if (ok[a] && ok[e] && ok[d]) { tri.add(a); tri.add(e); tri.add(d) }
        }
        return compactar(x, y, z, tri, c, metodo, if (ok.all { it }) emptyList() else listOf(Aviso(CodigoAviso.GENERAL, "r(u, v) no está definida en algunos nodos: quedan huecos")))
    }

    /** La curva y = f(x), x ∈ [a, b], girada alrededor del eje x: (x, f(x)·cos θ, f(x)·sin θ). */
    fun revolucion(f: (Double) -> Double, a: Double, b: Double, n: Int, ctx: ContextoCalculo): Resultado<Malla3D> =
        parametrica({ x, t -> val r = f(x); doubleArrayOf(x, r * kotlin.math.cos(t), r * kotlin.math.sin(t)) }, a, b, 0.0, 2 * Math.PI, n, max(24, n), ctx, colorPorU = true, metodo = MetodoId.GRAF3D_REVOLUCION)

    /** Quita los vértices sin triángulos y construye la malla. */
    private fun compactar(x: DoubleArray, y: DoubleArray, z: DoubleArray, tri: List<Int>, c: DoubleArray?, metodo: MetodoId, avisos: List<Aviso>): Resultado<Malla3D> {
        if (tri.isEmpty()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "no queda ningún triángulo que dibujar"))
        val nuevo = IntArray(x.size) { -1 }
        var k = 0
        for (v in tri) if (nuevo[v] < 0) nuevo[v] = k++
        val xx = DoubleArray(k); val yy = DoubleArray(k); val zz = DoubleArray(k); val cc = c?.let { DoubleArray(k) }
        for (v in x.indices) if (nuevo[v] >= 0) { xx[nuevo[v]] = x[v]; yy[nuevo[v]] = y[v]; zz[nuevo[v]] = z[v]; if (cc != null) cc[nuevo[v]] = c[v] }
        val malla = Malla3D(xx, yy, zz, IntArray(tri.size) { nuevo[tri[it]] }, cc)
        return Resultado.exito(malla, CriterioParada.MetodoDirecto, metodo, avisos = avisos)
    }

    // los 6 tetraedros de un cubo por la diagonal 0–6 (vértices del cubo: bit 0 = x, bit 1 = y, bit 2 = z)
    private val TETRAS = arrayOf(intArrayOf(0, 1, 3, 7), intArrayOf(0, 3, 2, 7), intArrayOf(0, 2, 6, 7), intArrayOf(0, 6, 4, 7), intArrayOf(0, 4, 5, 7), intArrayOf(0, 5, 1, 7))

    /**
     * F(x, y, z) = 0 en la caja con n cubos por eje. Cada arista con cambio de signo da un vértice por interpolación lineal; si |F| en ese
     * vértice es mayor que en los dos extremos, es un polo y no una raíz, y la arista se descarta. Cada triángulo se orienta hacia F creciente.
     */
    fun implicita(f: FuncionMultivariable, l: DoubleArray, u: DoubleArray, n: Int, ctx: ContextoCalculo): Resultado<Malla3D> {
        if (l.size != 3 || u.size != 3 || (0..2).any { !(l[it].isFinite() && u[it].isFinite() && u[it] > l[it]) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("caja", "x, y, z con mínimo < máximo, finitos"))
        if (n !in 4..MAX_IMPLICITA) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "entre 4 y $MAX_IMPLICITA cubos por eje"))
        val m = n + 1
        ctx.reservarCeldas(m.toLong() * m * m)
        val h = DoubleArray(3) { (u[it] - l[it]) / n }
        val valores = DoubleArray(m * m * m)
        val p = DoubleArray(3)
        for (k in 0..n) {
            ctx.punto()
            for (j in 0..n) for (i in 0..n) {
                p[0] = l[0] + h[0] * i; p[1] = l[1] + h[1] * j; p[2] = l[2] + h[2] * k
                valores[(k * m + j) * m + i] = f.evaluar(p)
            }
            ctx.contarEvaluaciones(m * m)
        }
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>(); val zs = ArrayList<Double>()
        val tri = ArrayList<Int>()
        val cache = HashMap<Long, Int>() // arista (índices de nodo ordenados) → vértice
        var polos = 0
        fun nodo(i: Int, j: Int, k: Int) = (k * m + j) * m + i
        fun pos(idx: Int, d: Int) = l[d] + h[d] * when (d) { 0 -> idx % m; 1 -> (idx / m) % m; else -> idx / (m * m) }
        fun vertice(a: Int, b: Int): Int {
            val clave = if (a < b) a.toLong() * m * m * m + b else b.toLong() * m * m * m + a
            cache[clave]?.let { return it }
            val fa = valores[a]; val fb = valores[b]
            val t = fa / (fa - fb)
            val q = DoubleArray(3) { pos(a, it) + t * (pos(b, it) - pos(a, it)) }
            val fq = f.evaluar(q)
            ctx.contarEvaluaciones(1)
            val idx = if (!fq.isFinite() || abs(fq) > max(abs(fa), abs(fb))) { polos++; -1 } else { xs.add(q[0]); ys.add(q[1]); zs.add(q[2]); xs.size - 1 }
            cache[clave] = idx
            return idx
        }
        fun triangulo(a: Int, b: Int, c: Int, dentro: DoubleArray, fuera: DoubleArray) {
            if (a < 0 || b < 0 || c < 0 || a == b || b == c || a == c) return
            // orientación: la normal hacia F creciente (de los nodos negativos a los positivos)
            val ux = xs[b] - xs[a]; val uy = ys[b] - ys[a]; val uz = zs[b] - zs[a]
            val vx = xs[c] - xs[a]; val vy = ys[c] - ys[a]; val vz = zs[c] - zs[a]
            val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
            val s = nx * (fuera[0] - dentro[0]) + ny * (fuera[1] - dentro[1]) + nz * (fuera[2] - dentro[2])
            if (s >= 0) { tri.add(a); tri.add(b); tri.add(c) } else { tri.add(a); tri.add(c); tri.add(b) }
        }
        for (k in 0 until n) {
            ctx.punto()
            for (j in 0 until n) for (i in 0 until n) {
                val cubo = IntArray(8) { b -> nodo(i + (b and 1), j + ((b shr 1) and 1), k + ((b shr 2) and 1)) }
                if (cubo.any { !valores[it].isFinite() }) continue
                for (t in TETRAS) {
                    val v = IntArray(4) { cubo[t[it]] }
                    val neg = v.filter { valores[it] < 0 }; val pos = v.filter { valores[it] >= 0 }
                    if (neg.isEmpty() || pos.isEmpty()) continue
                    val dentro = DoubleArray(3) { d -> neg.sumOf { pos(it, d) } / neg.size }
                    val fuera = DoubleArray(3) { d -> pos.sumOf { pos(it, d) } / pos.size }
                    if (neg.size == 1 || pos.size == 1) {
                        val solo = if (neg.size == 1) neg[0] else pos[0]
                        val otros = if (neg.size == 1) pos else neg
                        triangulo(vertice(solo, otros[0]), vertice(solo, otros[1]), vertice(solo, otros[2]), dentro, fuera)
                    } else {
                        // dos y dos: un cuadrilátero a-c, a-d, b-d, b-c
                        val (a, b) = neg; val (c, d) = pos
                        val ac = vertice(a, c); val ad = vertice(a, d); val bd = vertice(b, d); val bc = vertice(b, c)
                        triangulo(ac, ad, bd, dentro, fuera)
                        triangulo(ac, bd, bc, dentro, fuera)
                    }
                }
            }
        }
        if (tri.isEmpty()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "F no cambia de signo en la caja: no hay superficie F = 0 (o es más fina que la malla)"))
        val avisos = if (polos > 0) listOf(Aviso(CodigoAviso.GENERAL, "se descartaron $polos cambios de signo que eran polos de F, no ceros")) else emptyList()
        return compactar(xs.toDoubleArray(), ys.toDoubleArray(), zs.toDoubleArray(), tri, null, MetodoId.GRAF3D_IMPLICITA, avisos)
    }

    /** F(x, y, z) en n³ puntos de la caja; las flechas se escalan para que la mayor mida 0,9 de la separación. */
    fun campo(f: (DoubleArray) -> DoubleArray, l: DoubleArray, u: DoubleArray, n: Int, ctx: ContextoCalculo): Resultado<Flechas3D> {
        if (l.size != 3 || u.size != 3 || (0..2).any { !(l[it].isFinite() && u[it].isFinite() && u[it] > l[it]) }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("caja", "x, y, z con mínimo < máximo, finitos"))
        if (n !in 2..MAX_FLECHAS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "entre 2 y $MAX_FLECHAS puntos por eje"))
        val bases = ArrayList<DoubleArray>(); val vec = ArrayList<DoubleArray>()
        for (k in 0 until n) {
            ctx.punto()
            for (j in 0 until n) for (i in 0 until n) {
                val p = doubleArrayOf(l[0] + (u[0] - l[0]) * i / (n - 1), l[1] + (u[1] - l[1]) * j / (n - 1), l[2] + (u[2] - l[2]) * k / (n - 1))
                val v = f(p)
                if (v.size == 3 && v.all { it.isFinite() }) { bases.add(p); vec.add(v) }
            }
            ctx.contarEvaluaciones(n * n)
        }
        if (bases.isEmpty()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(null, "el campo no está definido en ningún punto de la rejilla"))
        val maxMod = vec.maxOf { sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]) }
        val sep = (0..2).minOf { (u[it] - l[it]) / (n - 1) }
        val escala = if (maxMod > 0) 0.9 * sep / maxMod else 0.0
        val rangos = Array(3) { doubleArrayOf(l[it], u[it]) }
        val avisos = if (maxMod == 0.0) listOf(Aviso(CodigoAviso.GENERAL, "el campo es nulo en toda la rejilla")) else emptyList()
        return Resultado.exito(
            Flechas3D(bases.toTypedArray(), vec.map { v -> DoubleArray(3) { v[it] * escala } }.toTypedArray(), rangos, maxMod), CriterioParada.MetodoDirecto, MetodoId.GRAF3D_CAMPO, avisos = avisos,
        )
    }

    /**
     * La escena 3D (ya proyectada) como [PlotScene] de primitivas 2D, para el informe PDF (vectorial: triángulos, segmentos y textos). La vista
     * es fija en [−1,95, 1,95]², como en pantalla.
     */
    fun comoEscena(superficie: Fotograma3D?, curva: FotogramaCurva3D?, formato: (Double) -> String, colorEjes: Int = 0xFF808080.toInt(), colorTexto: Int = 0xFF202020.toInt()): PlotScene {
        val prims = ArrayList<Primitiva>()
        val ejes = superficie?.ejes ?: curva?.ejes
        if (ejes != null) {
            val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
            for (s in 0 until ejes.size / 4) { xs.add(ejes[4 * s].toDouble()); ys.add(ejes[4 * s + 1].toDouble()); xs.add(ejes[4 * s + 2].toDouble()); ys.add(ejes[4 * s + 3].toDouble()); xs.add(Double.NaN); ys.add(Double.NaN) }
            prims.add(Polilinea(xs.toDoubleArray(), ys.toDoubleArray(), colorEjes, 0.8f))
        }
        if (superficie != null && superficie.vertices.isNotEmpty()) {
            val v = superficie.vertices
            val nt = v.size / 6 // triángulos (3 vértices × 2 coordenadas)
            prims.add(Triangulos(DoubleArray(nt * 3) { v[2 * it].toDouble() }, DoubleArray(nt * 3) { v[2 * it + 1].toDouble() }, IntArray(nt * 3) { it }, IntArray(nt) { superficie.colores[3 * it] }, null))
        }
        if (curva != null) for (s in curva.colores.indices) {
            prims.add(Polilinea(doubleArrayOf(curva.segmentos[4 * s].toDouble(), curva.segmentos[4 * s + 2].toDouble()), doubleArrayOf(curva.segmentos[4 * s + 1].toDouble(), curva.segmentos[4 * s + 3].toDouble()), curva.colores[s], 1.6f))
        }
        for (e in superficie?.etiquetas ?: curva?.etiquetas.orEmpty()) {
            val t = e.texto ?: e.valor?.let(formato) ?: continue
            prims.add(Texto(e.x.toDouble(), e.y.toDouble(), t, colorTexto, 9f, Alineacion.CENTRO))
        }
        return PlotScene(prims, EjeSpec("", min = -1.95, max = 1.95), EjeSpec("", min = -1.95, max = 1.95))
    }
}
