package es.rafael.calcnumerica.core.mesh

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import kotlin.math.abs
import kotlin.math.max

/**
 * Las opciones de la malla: el área máxima de un triángulo (`null`: sin límite), el ángulo mínimo en grados (Ruppert garantiza hasta unos 20,7°
 * si el polígono no tiene ángulos de entrada agudos) y el máximo de nodos (el límite de memoria del cálculo).
 */
data class OpcionesMalla(val areaMaxima: Double? = null, val anguloMinimo: Double = 20.0, val maxNodos: Int = 60_000)

/**
 * **Mallador de calidad** de un polígono con agujeros (fase 23G; Ruppert, «A Delaunay refinement algorithm for quality 2-dimensional mesh
 * generation», J. Algorithms 18, 1995; Shewchuk, «Delaunay refinement algorithms for triangular mesh generation», CGTA 22, 2002):
 *
 * 1. **Delaunay por Bowyer–Watson** (Bowyer, 1981; Watson, 1981): cada punto nuevo borra la «cavidad» de triángulos cuyo círculo lo contiene y la
 *    rellena con un abanico; con adyacencias y búsqueda por paseo, O(log n)–O(√n) por inserción. Predicados con filtro exacto ([Predicados]).
 * 2. **Lados del polígono recuperados** partiendo por la mitad cada lado que falta o está INVADIDO (un vértice dentro de su círculo diametral):
 *    la triangulación resultante es un Delaunay conforme que contiene todos los lados (troceados) del polígono y de los agujeros.
 * 3. **Fuera** los triángulos cuyo centroide no está en el dominio (fuera del exterior o dentro de un agujero).
 * 4. **Refinamiento de Ruppert**: mientras haya un triángulo malo (ángulo < θ o área > A), se inserta su circuncentro; si el circuncentro invade un
 *    lado, en su lugar se parte ese lado. Termina con θ ≤ 20,7° si no hay ángulos de entrada < 60°; si no, el máximo de nodos lo corta con un aviso.
 */
object Mallador {
    fun generar(exterior: Poligono, agujeros: List<Poligono>, opciones: OpcionesMalla = OpcionesMalla(), ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<Malla> {
        val contornos = listOf(exterior) + agujeros
        validar(contornos, opciones)?.let { return Resultado.fallo(it) }
        val areaDominio = abs(exterior.areaConSigno()) - agujeros.sumOf { abs(it.areaConSigno()) }
        opciones.areaMaxima?.let { amax ->
            val estimados = areaDominio / amax
            if (estimados > 2.0 * opciones.maxNodos) return Resultado.fallo(ErrorNumerico.MemoriaInsuficiente("con área máxima $amax harían falta unos ${estimados.toLong()} triángulos (máximo ${2 * opciones.maxNodos}): usa un área mayor"))
        }
        ctx.reservarCeldas(40L * opciones.maxNodos)
        val d = Delaunay(contornos, opciones.maxNodos + 8)
        // 1. los vértices de los contornos
        val indice = contornos.map { c -> IntArray(c.n) { i -> d.insertar(c.xs[i], c.ys[i]) } }
        if (indice.flatMap { it.toList() }.toSet().size != contornos.sumOf { it.n }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("polígono", "hay vértices repetidos"))
        for ((ci, c) in contornos.withIndex()) for (i in 0 until c.n) d.subsegmentos.add(Sub(indice[ci][i], indice[ci][(i + 1) % c.n], Frontera(ci, i)))
        // 2. lados recuperados
        d.colaSub.addAll(d.subsegmentos)
        d.procesarSubsegmentos(ctx)
        // 4. calidad
        val amax = opciones.areaMaxima ?: Double.POSITIVE_INFINITY
        val tmin = opciones.anguloMinimo
        var atascados = 0
        while (d.colaMalos.isNotEmpty() && !d.lleno) {
            val t = d.colaMalos.removeFirst()
            if (!d.vivo[t] || !d.real(t) || !d.dentro(t)) continue
            val areaT = d.area(t)
            val angT = d.angulo(t)
            if (areaT <= amax && angT >= tmin) continue
            if (d.colaMalos.size % 512 == 0) ctx.punto()
            val (cx, cy) = d.circuncentro(t)
            val invadidos = d.subsegmentos.filter { it.vivo && d.invade(cx, cy, it) }
            if (invadidos.isNotEmpty()) {
                for (s in invadidos) if (s.vivo) d.dividir(s)
                d.procesarSubsegmentos(ctx)
                if (d.vivo[t]) d.colaMalos.addLast(t)
                continue
            }
            if (!d.enDominio(cx, cy)) { atascados++; continue }
            val antes = d.nv
            d.insertar(cx, cy)
            if (d.nv == antes) atascados++ // coincide con un nodo (no debería ocurrir)
            d.procesarSubsegmentos(ctx)
        }
        // 3. los triángulos del dominio y la malla compacta
        val malla = d.extraer()
        val avisos = ArrayList<Aviso>()
        val minimo = malla.anguloMinimo()
        val aviso = when {
            d.lleno -> "se alcanzó el máximo de ${opciones.maxNodos} nodos antes de cumplir la calidad pedida (¿ángulos agudos en el polígono o un área máxima muy pequeña?)"
            minimo < tmin - 1e-9 -> "el ángulo mínimo es ${"%.1f".formatearRaiz(minimo)}°, menor que el pedido: el polígono tiene ángulos de entrada agudos"
            else -> null
        }
        aviso?.let { avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, it)) }
        val conAviso = if (aviso != null) Malla(malla.x, malla.y, malla.triangulos(), malla.fronteras, aviso) else malla
        val areaMalla = conAviso.areaTotal()
        val discrepancia = abs(areaMalla - areaDominio) / max(areaDominio, 1e-300)
        return Resultado.exito(
            conAviso, CriterioParada.MetodoDirecto, MetodoId.MALLA_DELAUNAY, iteraciones = d.nv,
            comprobacion = Comprobacion("suma de las áreas de los triángulos = área del dominio", discrepancia <= 1e-10, discrepancia),
            avisos = avisos,
        )
    }

    private fun validar(contornos: List<Poligono>, o: OpcionesMalla): ErrorNumerico? {
        o.areaMaxima?.let { if (!(it > 0 && it.isFinite())) return ErrorNumerico.ParametroInvalido("área máxima", "debe ser positiva") }
        if (!(o.anguloMinimo >= 0 && o.anguloMinimo <= 30)) return ErrorNumerico.ParametroInvalido("ángulo mínimo", "debe estar entre 0° y 30° (Ruppert garantiza unos 20,7°)")
        if (o.maxNodos < 3) return ErrorNumerico.ParametroInvalido("máximo de nodos", "debe ser al menos 3")
        for ((ci, c) in contornos.withIndex()) {
            val nombre = if (ci == 0) "el polígono" else "el agujero $ci"
            if (c.n < 3) return ErrorNumerico.ParametroInvalido(nombre, "hacen falta al menos 3 vértices")
            if (!(c.xs.all { it.isFinite() } && c.ys.all { it.isFinite() })) return ErrorNumerico.ParametroInvalido(nombre, "las coordenadas deben ser finitas")
            if (c.areaConSigno() == 0.0) return ErrorNumerico.ParametroInvalido(nombre, "tiene área nula")
        }
        // ningún par de lados se corta (salvo dos lados consecutivos de un mismo contorno en su vértice común)
        val lados = ArrayList<IntArray>() // contorno, lado
        for ((ci, c) in contornos.withIndex()) for (i in 0 until c.n) lados.add(intArrayOf(ci, i))
        if (lados.size > 4000) return ErrorNumerico.ParametroInvalido("polígono", "como mucho 4000 lados en total")
        for (p in lados.indices) for (q in p + 1 until lados.size) {
            val (c1, i1) = lados[p].let { it[0] to it[1] }
            val (c2, i2) = lados[q].let { it[0] to it[1] }
            val a = contornos[c1]; val b = contornos[c2]
            if (c1 == c2) {
                val n = a.n
                if ((i1 + 1) % n == i2 || (i2 + 1) % n == i1) continue
            }
            if (Geometria.seCortan(a.xs[i1], a.ys[i1], a.xs[(i1 + 1) % a.n], a.ys[(i1 + 1) % a.n], b.xs[i2], b.ys[i2], b.xs[(i2 + 1) % b.n], b.ys[(i2 + 1) % b.n])) {
                return ErrorNumerico.ParametroInvalido(if (c1 == c2) (if (c1 == 0) "el polígono" else "el agujero $c1") else "los contornos", "dos lados se cortan (lado ${i1 + 1}${if (c1 != c2) " del contorno ${c1 + 1}" else ""} y lado ${i2 + 1}${if (c1 != c2) " del contorno ${c2 + 1}" else ""}): el polígono debe ser simple")
            }
        }
        val ext = contornos[0]
        for (h in 1 until contornos.size) {
            val ag = contornos[h]
            if (!(0 until ag.n).all { ext.contiene(ag.xs[it], ag.ys[it]) }) return ErrorNumerico.ParametroInvalido("el agujero $h", "debe estar dentro del polígono exterior")
            for (k in 1 until contornos.size) if (k != h && contornos[k].contiene(ag.xs[0], ag.ys[0])) return ErrorNumerico.ParametroInvalido("el agujero $h", "está dentro del agujero $k")
        }
        return null
    }
}

/** Un trozo de lado del polígono (entre dos nodos de la triangulación) con su etiqueta. */
internal class Sub(val a: Int, val b: Int, val frontera: Frontera) {
    var vivo = true
}

/**
 * La triangulación incremental de Bowyer–Watson con un triángulo envolvente (vértices 0, 1, 2), adyacencias (vecino frente a cada vértice) y un
 * mapa arista → triángulo para comprobar los subsegmentos.
 */
private class Delaunay(private val contornos: List<Poligono>, private val maxNodos: Int) {
    var vx = DoubleArray(256); var vy = DoubleArray(256); var nv = 0
    var tv = IntArray(768); var tn = IntArray(768); var vivo = BooleanArray(256); var nt = 0
    private var ultimo = 0
    private val aristas = HashMap<Long, Int>()
    val subsegmentos = ArrayList<Sub>()
    val colaSub = ArrayDeque<Sub>()
    val colaMalos = ArrayDeque<Int>()
    var lleno = false
    private val diametro: Double

    init {
        var xmin = Double.POSITIVE_INFINITY; var xmax = Double.NEGATIVE_INFINITY; var ymin = Double.POSITIVE_INFINITY; var ymax = Double.NEGATIVE_INFINITY
        for (c in contornos) for (i in 0 until c.n) { xmin = minOf(xmin, c.xs[i]); xmax = maxOf(xmax, c.xs[i]); ymin = minOf(ymin, c.ys[i]); ymax = maxOf(ymax, c.ys[i]) }
        diametro = max(xmax - xmin, ymax - ymin)
        val cx = 0.5 * (xmin + xmax); val cy = 0.5 * (ymin + ymax); val dd = 20 * diametro
        agregarVertice(cx - 2 * dd, cy - dd); agregarVertice(cx + 2 * dd, cy - dd); agregarVertice(cx, cy + 2 * dd)
        nuevoTriangulo(0, 1, 2)
        tn[0] = -1; tn[1] = -1; tn[2] = -1
    }

    private fun agregarVertice(x: Double, y: Double): Int {
        if (nv == vx.size) { vx = vx.copyOf(2 * nv); vy = vy.copyOf(2 * nv) }
        vx[nv] = x; vy[nv] = y
        return nv++
    }

    private fun nuevoTriangulo(a: Int, b: Int, c: Int): Int {
        if (nt == vivo.size) { tv = tv.copyOf(6 * nt); tn = tn.copyOf(6 * nt); vivo = vivo.copyOf(2 * nt) }
        tv[3 * nt] = a; tv[3 * nt + 1] = b; tv[3 * nt + 2] = c
        tn[3 * nt] = -1; tn[3 * nt + 1] = -1; tn[3 * nt + 2] = -1
        vivo[nt] = true
        return nt++
    }

    private fun clave(a: Int, b: Int): Long = (minOf(a, b).toLong() shl 32) or maxOf(a, b).toLong()

    fun real(t: Int) = tv[3 * t] >= 3 && tv[3 * t + 1] >= 3 && tv[3 * t + 2] >= 3

    private fun orient(a: Int, b: Int, x: Double, y: Double) = Predicados.orientacion(vx[a], vy[a], vx[b], vy[b], x, y)

    /** El triángulo que contiene (x, y): paseo por las adyacencias desde el último creado y, si se atasca, búsqueda exhaustiva. */
    private fun localizar(x: Double, y: Double): Int {
        var t = if (vivo[ultimo]) ultimo else (0 until nt).first { vivo[it] }
        var pasos = 0
        val limite = 4 * nt + 16
        while (pasos++ < limite) {
            var siguiente = -1
            for (k in 0 until 3) {
                val a = tv[3 * t + (k + 1) % 3]; val b = tv[3 * t + (k + 2) % 3]
                if (orient(a, b, x, y) < 0) { siguiente = tn[3 * t + k]; break }
            }
            if (siguiente == -1) return t
            t = siguiente
        }
        for (u in 0 until nt) if (vivo[u]) {
            var dentro = true
            for (k in 0 until 3) if (orient(tv[3 * u + (k + 1) % 3], tv[3 * u + (k + 2) % 3], x, y) < 0) { dentro = false; break }
            if (dentro) return u
        }
        error("punto fuera de la triangulación")
    }

    private fun enCirculo(t: Int, x: Double, y: Double): Boolean {
        val a = tv[3 * t]; val b = tv[3 * t + 1]; val c = tv[3 * t + 2]
        return Predicados.incirculo(vx[a], vy[a], vx[b], vy[b], vx[c], vy[c], x, y) > 0
    }

    /** Inserta (x, y) por Bowyer–Watson; devuelve su índice (o el del nodo que ya estaba en ese punto). */
    fun insertar(x: Double, y: Double): Int {
        val t0 = localizar(x, y)
        for (k in 0 until 3) { val v = tv[3 * t0 + k]; if (vx[v] == x && vy[v] == y) return v }
        if (nv >= maxNodos) { lleno = true; return -1 }
        // la cavidad: triángulos conectados cuyo círculo contiene el punto
        val cavidad = LinkedHashSet<Int>()
        val pila = ArrayDeque<Int>()
        cavidad.add(t0); pila.add(t0)
        while (pila.isNotEmpty()) {
            val t = pila.removeLast()
            for (k in 0 until 3) {
                val nb = tn[3 * t + k]
                if (nb >= 0 && nb !in cavidad && enCirculo(nb, x, y)) { cavidad.add(nb); pila.add(nb) }
            }
        }
        // la cavidad debe ser estrellada respecto del punto: un lado del borde que no lo «ve» saca de la cavidad a su triángulo (salvo t0)
        while (true) {
            var quitar = -1
            loop@ for (t in cavidad) for (k in 0 until 3) {
                val nb = tn[3 * t + k]
                if (nb >= 0 && nb in cavidad) continue
                val a = tv[3 * t + (k + 1) % 3]; val b = tv[3 * t + (k + 2) % 3]
                if (orient(a, b, x, y) <= 0 && t != t0) { quitar = t; break@loop }
            }
            if (quitar < 0) break
            cavidad.remove(quitar)
        }
        val p = agregarVertice(x, y)
        // el borde de la cavidad y el abanico nuevo
        val porInicio = HashMap<Int, Int>()
        val porFin = HashMap<Int, Int>()
        val nuevos = ArrayList<Int>()
        for (t in cavidad) for (k in 0 until 3) {
            val nb = tn[3 * t + k]
            if (nb >= 0 && nb in cavidad) continue
            val a = tv[3 * t + (k + 1) % 3]; val b = tv[3 * t + (k + 2) % 3]
            val n = nuevoTriangulo(a, b, p)
            tn[3 * n + 2] = nb // frente a p, el vecino de fuera
            if (nb >= 0) for (j in 0 until 3) if (tn[3 * nb + j] == t) tn[3 * nb + j] = n
            porInicio[a] = n; porFin[b] = n
            nuevos.add(n)
        }
        for (n in nuevos) {
            val a = tv[3 * n]; val b = tv[3 * n + 1]
            tn[3 * n] = porInicio[b] ?: -1      // frente a a: el lado (b, p)
            tn[3 * n + 1] = porFin[a] ?: -1     // frente a b: el lado (p, a)
        }
        for (t in cavidad) {
            vivo[t] = false
            for (k in 0 until 3) {
                val key = clave(tv[3 * t + (k + 1) % 3], tv[3 * t + (k + 2) % 3])
                if (aristas[key] == t) {
                    val nb = tn[3 * t + k]
                    if (nb >= 0 && vivo[nb] && nb !in cavidad) aristas[key] = nb else aristas.remove(key)
                }
            }
        }
        for (n in nuevos) {
            for (k in 0 until 3) aristas[clave(tv[3 * n + (k + 1) % 3], tv[3 * n + (k + 2) % 3])] = n
            colaMalos.addLast(n)
        }
        ultimo = nuevos.last()
        return p
    }

    // ---------- subsegmentos ----------

    /** Si el subsegmento falta en la triangulación o el vértice opuesto de un triángulo vecino cae dentro de su círculo diametral (ángulo > 90°). */
    private fun invadido(s: Sub): Boolean {
        val a = s.a; val b = s.b
        val largo2 = (vx[a] - vx[b]).let { it * it } + (vy[a] - vy[b]).let { it * it }
        if (largo2 < (1e-10 * diametro) * (1e-10 * diametro)) return false
        val t = aristas[clave(a, b)] ?: return true
        if (!vivo[t]) return true
        var k0 = -1
        for (k in 0 until 3) { val v = tv[3 * t + k]; if (v != a && v != b) k0 = k }
        if (k0 < 0) return true
        for (tri in listOf(t, tn[3 * t + k0])) {
            if (tri < 0) continue
            for (k in 0 until 3) {
                val c = tv[3 * tri + k]
                if (c == a || c == b || c < 3) continue
                val dot = (vx[a] - vx[c]) * (vx[b] - vx[c]) + (vy[a] - vy[c]) * (vy[b] - vy[c])
                if (dot < 0) return true
            }
        }
        return false
    }

    /** Si (x, y) está estrictamente dentro del círculo diametral del subsegmento. */
    fun invade(x: Double, y: Double, s: Sub): Boolean {
        val mx = 0.5 * (vx[s.a] + vx[s.b]); val my = 0.5 * (vy[s.a] + vy[s.b])
        val r2 = 0.25 * ((vx[s.a] - vx[s.b]).let { it * it } + (vy[s.a] - vy[s.b]).let { it * it })
        return (x - mx) * (x - mx) + (y - my) * (y - my) < r2 * (1 - 1e-12)
    }

    /** Parte el subsegmento por la mitad. */
    fun dividir(s: Sub) {
        val mx = 0.5 * (vx[s.a] + vx[s.b]); val my = 0.5 * (vy[s.a] + vy[s.b])
        val m = insertar(mx, my)
        if (m < 0) return
        s.vivo = false
        val s1 = Sub(s.a, m, s.frontera); val s2 = Sub(m, s.b, s.frontera)
        subsegmentos.add(s1); subsegmentos.add(s2)
        colaSub.addLast(s1); colaSub.addLast(s2)
        // el punto medio puede invadir otros lados (los que llegan a un vértice con un ángulo pequeño)
        for (o in subsegmentos) if (o.vivo && o !== s1 && o !== s2 && invade(mx, my, o)) colaSub.addLast(o)
    }

    fun procesarSubsegmentos(ctx: ContextoCalculo) {
        var n = 0
        while (colaSub.isNotEmpty() && !lleno) {
            val s = colaSub.removeFirst()
            if (s.vivo && invadido(s)) dividir(s)
            if (++n % 256 == 0) ctx.punto()
        }
        subsegmentos.removeAll { !it.vivo }
    }

    // ---------- calidad y dominio ----------

    fun area(t: Int): Double {
        val a = tv[3 * t]; val b = tv[3 * t + 1]; val c = tv[3 * t + 2]
        return 0.5 * ((vx[b] - vx[a]) * (vy[c] - vy[a]) - (vx[c] - vx[a]) * (vy[b] - vy[a]))
    }

    fun angulo(t: Int): Double = Geometria.anguloMinimo(vx[tv[3 * t]], vy[tv[3 * t]], vx[tv[3 * t + 1]], vy[tv[3 * t + 1]], vx[tv[3 * t + 2]], vy[tv[3 * t + 2]])

    fun circuncentro(t: Int): Pair<Double, Double> {
        val a = tv[3 * t]; val b = tv[3 * t + 1]; val c = tv[3 * t + 2]
        val bx = vx[b] - vx[a]; val by = vy[b] - vy[a]; val cx = vx[c] - vx[a]; val cy = vy[c] - vy[a]
        val d = 2 * (bx * cy - by * cx)
        val b2 = bx * bx + by * by; val c2 = cx * cx + cy * cy
        return Pair(vx[a] + (cy * b2 - by * c2) / d, vy[a] + (bx * c2 - cx * b2) / d)
    }

    fun enDominio(x: Double, y: Double): Boolean = contornos[0].contiene(x, y) && (1 until contornos.size).none { contornos[it].contiene(x, y) }

    fun dentro(t: Int): Boolean = enDominio((vx[tv[3 * t]] + vx[tv[3 * t + 1]] + vx[tv[3 * t + 2]]) / 3, (vy[tv[3 * t]] + vy[tv[3 * t + 1]] + vy[tv[3 * t + 2]]) / 3)

    /** Los triángulos del dominio con los nodos renumerados (sin los del triángulo envolvente ni los que no se usan) y las fronteras. */
    fun extraer(): Malla {
        val usados = IntArray(nv) { -1 }
        val tris = ArrayList<Int>()
        for (t in 0 until nt) if (vivo[t] && real(t) && dentro(t)) for (k in 0 until 3) tris.add(tv[3 * t + k])
        var n = 0
        for (v in tris) if (usados[v] < 0) usados[v] = n++
        val x = DoubleArray(n); val y = DoubleArray(n)
        for (v in 0 until nv) if (usados[v] >= 0) { x[usados[v]] = vx[v]; y[usados[v]] = vy[v] }
        val fr = subsegmentos.filter { it.vivo && usados[it.a] >= 0 && usados[it.b] >= 0 }.map { AristaFrontera(usados[it.a], usados[it.b], it.frontera) }
        return Malla(x, y, IntArray(tris.size) { usados[tris[it]] }, fr)
    }
}
