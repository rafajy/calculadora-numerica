package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** El resultado de la regla G7-K15 en un subintervalo. */
internal class ResultadoGk(val integral: Double, val error: Double, val absoluto: Double, val asc: Double)

/**
 * **Regla de Gauss-Kronrod 15/7** (QUADPACK, `qk15`; Piessens, de Doncker, Überhuber y Kahaner, *QUADPACK*, Springer 1983): 15 nodos que
 * contienen los 7 de la regla de Gauss de 7 puntos. La de 15 puntos (Kronrod) es exacta hasta el grado 22 y la de 7 hasta el 13; su diferencia
 * estima el error de la de 15 con solo 15 evaluaciones (los 7 de Gauss se reutilizan). El estimador de QUADPACK refina esa diferencia con la
 * variación del integrando (`resasc`): `err = resasc·min(1, (200·|K − G|/resasc)^1,5)`, con un suelo de 50·ε·∫|f|.
 *
 * Los nodos y pesos son los de QUADPACK; `tools/referencia/gauss_kronrod.py` los CONSTRUYE con mpmath (raíces de Legendre P₇ y del polinomio de
 * Stieltjes E₈) y la prueba los contrasta con esa construcción.
 */
internal object Gk15 {
    /** Nodos de Kronrod positivos (el 8.º es el central, 0). */
    val XGK = doubleArrayOf(
        0.9914553711208126, 0.9491079123427585, 0.8648644233597691, 0.7415311855993945,
        0.5860872354676911, 0.4058451513773972, 0.20778495500789848, 0.0,
    )

    /** Pesos de Kronrod. */
    val WGK = doubleArrayOf(
        0.022935322010529224, 0.06309209262997856, 0.10479001032225019, 0.14065325971552592,
        0.1690047266392679, 0.19035057806478542, 0.20443294007529889, 0.20948214108472782,
    )

    /** Pesos de Gauss de 7 puntos en los nodos XGK[1], XGK[3], XGK[5] y XGK[7] (el central). */
    val WG = doubleArrayOf(0.1294849661688697, 0.27970539148927664, 0.3818300505051189, 0.4179591836734694)

    private val MINIMO_NORMAL = java.lang.Double.MIN_NORMAL

    fun evaluar(f: FuncionContada, a: Double, b: Double): ResultadoGk {
        val centro = 0.5 * (a + b)
        val h = 0.5 * (b - a)
        val fc = f.en(centro)
        var resg = fc * WG[3]
        var resk = fc * WGK[7]
        var resabs = abs(resk)
        val fv1 = DoubleArray(7)
        val fv2 = DoubleArray(7)
        for (j in 0 until 7) {
            val dx = h * XGK[j]
            val f1 = f.en(centro - dx)
            val f2 = f.en(centro + dx)
            fv1[j] = f1
            fv2[j] = f2
            val suma = f1 + f2
            resk += WGK[j] * suma
            resabs += WGK[j] * (abs(f1) + abs(f2))
            if (j % 2 == 1) resg += WG[j / 2] * suma
        }
        val reskh = resk * 0.5
        var resasc = WGK[7] * abs(fc - reskh)
        for (j in 0 until 7) resasc += WGK[j] * (abs(fv1[j] - reskh) + abs(fv2[j] - reskh))
        val longitud = abs(h)
        val integral = resk * h
        resabs *= longitud
        resasc *= longitud
        var error = abs((resk - resg) * h)
        if (resasc != 0.0 && error != 0.0) error = resasc * min(1.0, (200.0 * error / resasc).pow(1.5))
        if (resabs > MINIMO_NORMAL / (50.0 * EPS)) error = max(50.0 * EPS * resabs, error)
        return ResultadoGk(integral, error, resabs, resasc)
    }
}

/**
 * **Gauss-Kronrod adaptativo** (SPEC §6): la regla G7-K15 con control LOCAL del error. Se parte en [Adaptativos.PANELES_INICIALES] paneles (una sola
 * regla de 15 puntos puede no ver una estructura estrecha); cada región se acepta si su error es ≤ tol·(longitud de la región / longitud total)
 * —el mismo error por unidad de longitud en todas— y si no se parte por la mitad. A diferencia de [GaussKronrodGlobal] no mira el error de las demás
 * regiones: refina todo lo que supera su cuota, aunque otras regiones sobren. Se detiene al agotar [ParametrosIntegral.maxSubdivisiones].
 */
object GaussKronrodAdaptativo {
    fun integrar(f: FuncionEscalar, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> =
        Adaptativos.ejecutar(MetodoId.INTEG_GK_ADAPTATIVO, f, a, b, p, ctx, usadoGk = true) { c, x, y, pp, cc -> nucleo(c, x, y, pp, cc) }

    internal fun nucleo(f: FuncionContada, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Nucleo {
        val n0 = Adaptativos.PANELES_INICIALES
        val pila = ArrayDeque<Triple<Double, Double, ResultadoGk>>()
        var i0 = 0.0
        var s0 = 0.0
        val iniciales = ArrayList<Triple<Double, Double, ResultadoGk>>()
        for (k in 0 until n0) {
            val x = nodo(a, b, k, n0)
            val y = nodo(a, b, k + 1, n0)
            val r = Gk15.evaluar(f, x, y)
            i0 += r.integral
            s0 += r.absoluto
            iniciales.add(Triple(x, y, r))
        }
        val tol = tolerancia(p, i0, s0)
        val longitud = b - a
        for (t in iniciales.reversed()) pila.addLast(t) // se procesa de izquierda a derecha
        val aceptadas = ArrayList<Triple<Double, Double, ResultadoGk>>()
        var subdivisiones = 0
        var cumplida = true
        var motivo: String? = null
        while (pila.isNotEmpty()) {
            ctx.punto()
            val (x, y, r) = pila.removeLast()
            val cuota = tol * (y - x) / longitud
            // aceptada si cumple su cuota, o si su error ya es el suelo de redondeo de QUADPACK (50·ε·∫|f| de la región): no se puede mejorar
            if (r.error <= cuota || r.error <= 50.0 * EPS * r.absoluto * 1.000001) {
                aceptadas.add(Triple(x, y, r))
                continue
            }
            val medio = 0.5 * (x + y)
            if (medio <= x || medio >= y) {
                cumplida = false
                motivo = "un subintervalo ya no se puede partir en x = $x (¿una singularidad?)"
                aceptadas.add(Triple(x, y, r))
                continue
            }
            if (subdivisiones >= p.maxSubdivisiones) {
                cumplida = false
                aceptadas.add(Triple(x, y, r))
                continue
            }
            subdivisiones++
            val izq = Gk15.evaluar(f, x, medio)
            val der = Gk15.evaluar(f, medio, y)
            pila.addLast(Triple(medio, y, der))
            pila.addLast(Triple(x, medio, izq))
        }
        aceptadas.sortBy { it.first }
        val v = AcumuladorNeumaier()
        val e = AcumuladorNeumaier()
        val s = AcumuladorNeumaier()
        for ((_, _, r) in aceptadas) {
            v.sumar(r.integral)
            e.sumar(r.error)
            s.sumar(r.absoluto)
        }
        val bordes = DoubleArray(aceptadas.size + 1) { if (it < aceptadas.size) aceptadas[it].first else b }
        val filas = aceptadas.map { (x, y, r) -> doubleArrayOf(x, y, r.integral, r.error) }
        return Nucleo(v.total(), e.total(), s.total(), bordes, subdivisiones, cumplida && e.total() <= tol * 1.000001 + 0.0, listOf("a", "b", "integral", "error"), filas, motivo)
    }
}
