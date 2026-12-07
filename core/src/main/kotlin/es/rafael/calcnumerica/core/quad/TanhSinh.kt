package es.rafael.calcnumerica.core.quad

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.common.AcumuladorNeumaier
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.FuncionIndefinida
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.sinh

/**
 * **Tanh-sinh** (SPEC §6; Takahasi y Mori, «Double exponential formulas for numerical integration», *Publ. RIMS Kyoto Univ.* 9, 1974): el cambio de variable
 * `x = (a+b)/2 + (b−a)/2·tanh(π/2·sinh t)` lleva [a, b] a la recta y hace que el integrando transformado decaiga de forma doble exponencial, de modo que la
 * regla del trapecio con paso h sobre t converge MUY rápido (el número de dígitos se duplica al partir h) incluso con singularidades integrables en los extremos
 * (1/√x, ln x, x^(−0,9)) que hunden a las reglas de Gauss. Los nodos no tocan los extremos, y los pesos `w = (π/2)·cosh t / cosh²(π/2·sinh t)·(b−a)/2` se
 * calculan como `4s/(1+s)²` (s = e^(−π sinh t)) para no desbordar, y la distancia al extremo como `(b−a)·s/(1+s)` para no perderla.
 *
 * Con |t| ≤ 6 las distancias llegan a 1e-275. Cada nivel parte h por la mitad y solo evalúa los nodos nuevos (los impares). Se acepta cuando el cambio entre
 * niveles es ≤ la tolerancia; como el error de T(h) es ≈ el cuadrado del cambio anterior, el resultado suele tener precisión de máquina.
 *
 * **Límite honrado**: una singularidad en un extremo NO nulo (1/√(1−x²) en 1) pierde los nodos con distancia < ε·|extremo| (x = 1 − d redondea a 1), y se omiten: el error
 * es ≈ √ε·(un factor). El resultado lo dice con un aviso (para una singularidad en 0 no hay pérdida).
 */
object TanhSinh {
    private const val T_MAX = 6.0

    /** Lo que calcula el motor: la integral en [a, b] (sin signo), su error estimado y los niveles. */
    internal class NucleoTs(
        val valor: Double,
        val error: Double,
        val escala: Double,
        val perdida: Double,
        val omitidos: Int,
        val cumplida: Boolean,
        val filas: List<DoubleArray>,
        val niveles: Int,
    )

    fun integrar(f: FuncionEscalar, a0: Double, b0: Double, p: ParametrosIntegral, ctx: ContextoCalculo): Resultado<Integral> {
        p.problema()?.let { return Resultado.fallo(it) }
        val (limites, error) = ordenarLimites(a0, b0)
        if (limites == null) return Resultado.fallo(error!!)
        if (limites.longitud == 0.0) return Resultado.exito(Integral(0.0), CriterioParada.Exacto, MetodoId.INTEG_TANH_SINH)
        val inicio = ctx.evaluaciones
        val c = FuncionContada(f, ctx)
        try {
            val n = nucleo(c, limites.a, limites.b, p, ctx)
            val traza = Traza(listOf("nivel", "integral", "diferencia", "nodos"), n.filas)
            val signo = limites.signo
            if (!n.cumplida) {
                return Resultado.fallo(
                    ErrorNumerico.NoConverge(
                        n.niveles, p.niveles,
                        "el cambio entre niveles (${"%.2e".formatear(n.filas.last()[2])}) no llega a la tolerancia (¿el integrando no es suave, o tiene una singularidad en el interior?)",
                    ),
                    Valor.Escalar(signo * n.valor), n.niveles, ctx.evaluaciones - inicio, emptyList(), traza,
                )
            }
            val avisos = ArrayList<Aviso>()
            if (n.omitidos > 0 && n.perdida > 1e-12 * maxOf(n.escala, Double.MIN_VALUE)) {
                avisos.add(
                    Aviso(
                        CodigoAviso.PRECISION_LIMITADA,
                        "${n.omitidos} nodos caen sobre un extremo en doble precisión y se omiten (x = extremo ∓ d con d < ε·|extremo| redondea al extremo): con una singularidad en un extremo " +
                            "distinto de 0 se pierde una contribución estimada en ${"%.1e".formatear(n.perdida)}; el error real puede ser de ese orden.",
                    ),
                )
            }
            val errorTotal = n.error + n.perdida
            val comprobacion = ComprobacionIntegral.otraRegla(c, limites.a, limites.b, n.valor, errorTotal, n.escala, usadoGk = false, ctx = ctx, avisos = avisos)
            return Resultado.exito(
                Integral(signo * n.valor),
                CriterioParada.ToleranciaCombinada(p.tolAbs, p.tolRel),
                MetodoId.INTEG_TANH_SINH,
                errorEstimado = ErrorEstimado(errorTotal, if (n.valor != 0.0) errorTotal / abs(n.valor) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
                iteraciones = n.niveles,
                evaluaciones = ctx.evaluaciones - inicio,
                avisos = avisos,
                comprobacion = comprobacion,
                traza = traza,
            )
        } catch (e: FuncionIndefinida) {
            return noDefinida(e)
        }
    }

    internal fun nucleo(c: FuncionContada, a: Double, b: Double, p: ParametrosIntegral, ctx: ContextoCalculo): NucleoTs {
        val longitud = b - a
        val mitad = 0.5 * longitud
        val suma = AcumuladorNeumaier()
        val sumaAbs = AcumuladorNeumaier()
        val perdida = AcumuladorNeumaier()
        var ultimaIzq = 0.0
        var ultimaDer = 0.0
        var omitidos = 0
        val filas = ArrayList<DoubleArray>()
        var nodos = 0
        var previo = Double.NaN
        var valor = 0.0
        var escala = 0.0
        var aceptado = false
        var k = 0
        var dif = Double.NaN
        var hFinal = 1.0

        /** Un nodo en t: lo evalúa y lo acumula (o lo omite si cae sobre un extremo o su peso es 0). */
        fun nodo(t: Double) {
            val s = exp(-PI * sinh(abs(t)))
            if (s == 0.0) return
            val distancia = longitud * s / (1.0 + s)
            val x = if (t < 0.0) a + distancia else b - distancia
            val peso = mitad * (PI / 2.0) * cosh(t) * 4.0 * s / ((1.0 + s) * (1.0 + s))
            if (t != 0.0 && (x <= a || x >= b)) {
                omitidos++
                perdida.sumar(peso * (if (t < 0.0) ultimaIzq else ultimaDer))
                return
            }
            val fx = c.en(x)
            nodos++
            suma.sumar(peso * fx)
            sumaAbs.sumar(abs(peso * fx))
            if (t < 0.0) ultimaIzq = abs(fx) else if (t > 0.0) ultimaDer = abs(fx)
        }

        while (k < p.niveles) {
            ctx.punto()
            val h = 1.0 / (1 shl k)
            hFinal = h
            if (k == 0) {
                nodo(0.0)
                var j = 1
                while (j * h <= T_MAX) { nodo(-j * h); nodo(j * h); j++ }
            } else {
                // los nodos nuevos son los múltiplos IMPARES de h (los pares ya estaban en el nivel anterior)
                var j = 1
                while (j * h <= T_MAX) { nodo(-j * h); nodo(j * h); j += 2 }
            }
            valor = h * suma.total()
            escala = h * sumaAbs.total()
            dif = if (previo.isNaN()) Double.NaN else abs(valor - previo)
            filas.add(doubleArrayOf(k.toDouble(), valor, dif, nodos.toDouble()))
            val tol = tolerancia(p, valor, escala)
            k++
            if (k >= 4 && !dif.isNaN() && dif <= tol) {
                aceptado = true
                break
            }
            previo = valor
        }
        val error = (if (dif.isNaN()) 0.0 else dif) + 4.0 * EPS * escala // el cambio entre niveles acota el error del anterior; el actual es mucho menor (convergencia cuadrática)
        return NucleoTs(valor, error, escala, abs(hFinal * perdida.total()), omitidos, aceptado, filas, k)
    }
}
