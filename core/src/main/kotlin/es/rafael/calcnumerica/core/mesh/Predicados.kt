package es.rafael.calcnumerica.core.mesh

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.math.BigDecimal
import kotlin.math.abs

/**
 * **Predicados geométricos con filtro** (Shewchuk, «Adaptive precision floating-point arithmetic and fast robust geometric predicates», 1997, en su
 * forma más simple): orientación e incírculo se calculan en double y, si el resultado cae dentro de su cota de error de redondeo, se recalculan
 * EXACTAMENTE con `BigDecimal` (todo double es un decimal exacto). Así el Delaunay nunca toma decisiones contradictorias con puntos casi
 * alineados o casi cocirculares (las mallas de un cuadrado los tienen a montones).
 */
internal object Predicados {
    private const val EPS = 1.1102230246251565E-16

    /** > 0 si (a, b, c) va en sentido antihorario, < 0 si horario y 0 si están alineados (exacto). */
    fun orientacion(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double): Double {
        val izq = (bx - ax) * (cy - ay)
        val der = (by - ay) * (cx - ax)
        val det = izq - der
        val cota = (3.0 + 16 * EPS) * EPS * (abs(izq) + abs(der))
        if (det > cota || -det > cota) return det
        return exactaOrientacion(ax, ay, bx, by, cx, cy)
    }

    private fun exactaOrientacion(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double): Double {
        val axb = BigDecimal(ax); val ayb = BigDecimal(ay)
        val d = BigDecimal(bx).subtract(axb).multiply(BigDecimal(cy).subtract(ayb)).subtract(BigDecimal(by).subtract(ayb).multiply(BigDecimal(cx).subtract(axb)))
        return d.signum().toDouble()
    }

    /** > 0 si d está DENTRO del círculo de (a, b, c) en sentido antihorario, < 0 fuera y 0 sobre él (exacto). */
    fun incirculo(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, dx: Double, dy: Double): Double {
        val adx = ax - dx; val ady = ay - dy
        val bdx = bx - dx; val bdy = by - dy
        val cdx = cx - dx; val cdy = cy - dy
        val bc = bdx * cdy - cdx * bdy
        val ca = cdx * ady - adx * cdy
        val ab = adx * bdy - bdx * ady
        val al = adx * adx + ady * ady
        val bl = bdx * bdx + bdy * bdy
        val cl = cdx * cdx + cdy * cdy
        val det = al * bc + bl * ca + cl * ab
        val perm = al * (abs(bdx * cdy) + abs(cdx * bdy)) + bl * (abs(cdx * ady) + abs(adx * cdy)) + cl * (abs(adx * bdy) + abs(bdx * ady))
        val cota = (10.0 + 96 * EPS) * EPS * perm
        if (det > cota || -det > cota) return det
        return exactoIncirculo(ax, ay, bx, by, cx, cy, dx, dy)
    }

    private fun exactoIncirculo(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, dx: Double, dy: Double): Double {
        val dxb = BigDecimal(dx); val dyb = BigDecimal(dy)
        val adx = BigDecimal(ax).subtract(dxb); val ady = BigDecimal(ay).subtract(dyb)
        val bdx = BigDecimal(bx).subtract(dxb); val bdy = BigDecimal(by).subtract(dyb)
        val cdx = BigDecimal(cx).subtract(dxb); val cdy = BigDecimal(cy).subtract(dyb)
        val al = adx.multiply(adx).add(ady.multiply(ady))
        val bl = bdx.multiply(bdx).add(bdy.multiply(bdy))
        val cl = cdx.multiply(cdx).add(cdy.multiply(cdy))
        val bc = bdx.multiply(cdy).subtract(cdx.multiply(bdy))
        val ca = cdx.multiply(ady).subtract(adx.multiply(cdy))
        val ab = adx.multiply(bdy).subtract(bdx.multiply(ady))
        return al.multiply(bc).add(bl.multiply(ca)).add(cl.multiply(ab)).signum().toDouble()
    }
}
