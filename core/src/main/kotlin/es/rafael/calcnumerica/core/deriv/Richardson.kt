package es.rafael.calcnumerica.core.deriv

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatear
import es.rafael.calcnumerica.core.formato.formatearRaiz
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
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.roots.FuncionContada
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * **Extrapolación de Richardson** sobre diferencias centradas (SPEC §5; Ridders, «Accurate computation of F′(x) and F′(x)F″(x)»,
 * *Advances in Engineering Software* 4(2), 1982). Una diferencia centrada tiene el desarrollo D(h) = D + c₂h² + c₄h⁴ + …, y con pasos
 * hₖ = h₀/2ᵏ se elimina un término por columna del tablero:
 *
 *     T(k, 0) = D(hₖ),    T(k, j) = (4ʲ·T(k, j−1) − T(k−1, j−1)) / (4ʲ − 1)
 *
 * T(k, j) tiene error O(h²ʲ⁺²). Se toma la entrada de menor error estimado `|T(k,j) − T(k,j−1)|` (una cota conservadora: es el error de la
 * entrada menos extrapolada) y se para cuando dos filas seguidas no mejoran (el redondeo ya domina: criterio de Ridders). Vale para derivadas de orden 1 a 4: el esquema
 * centrado de menor orden (3 o 5 puntos) tiene siempre un desarrollo en potencias pares.
 */
object Richardson {
    const val NIVELES_PREDETERMINADOS = 10
    private const val PRECISION_ACEPTABLE = 1e-4

    fun derivar(f: FuncionEscalar, x: Double, orden: Int, h: Double?, niveles: Int, ctx: ContextoCalculo): Resultado<Valor.Escalar> {
        if (!x.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("punto", "debe ser un número finito"))
        Stencils.problema(orden, Esquema.CENTRADA, 2)?.let { return Resultado.fallo(ErrorNumerico.ParametroInvalido("orden", it)) }
        if (h != null && (!h.isFinite() || h <= 0.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("paso h", "debe ser un número positivo"))
        if (niveles !in 2..20) return Resultado.fallo(ErrorNumerico.ParametroInvalido("niveles", "deben estar entre 2 y 20"))
        val inicio = ctx.evaluaciones
        val s = Stencils.de(orden, Esquema.CENTRADA, 2)
        val c = FuncionContada(f, ctx)
        var h0 = h ?: Barrido.h0(x)
        if (h == null) {
            // sin h: se acota h₀ con el mejor paso de un barrido (hasta 64 veces mayor), para que el tablero no empiece donde f cambia de escala
            // (un polo cerca de x, como 1/x en 1e-3) y el redondeo no domine los últimos niveles
            val filas = Barrido.filas(c, x, s, Barrido.h0(x), Barrido.NIVELES, ctx)
            val mejor = Barrido.mejor(filas)
            if (mejor >= 0) h0 = minOf(h0, 64.0 * filas[mejor].h)
        }

        // D(hₖ) para cada nivel; los primeros niveles pueden salirse del dominio de f: se empieza en el primero que vale
        val pasos = ArrayList<Double>()
        val base = ArrayList<Double>()
        val redondeos = ArrayList<Double>()
        for (k in 0 until niveles) {
            ctx.punto()
            val hk = h0 / 2.0.pow(k)
            val (v, r) = Barrido.valorEn(c, x, s, hk)
            if (v.isNaN()) {
                if (base.isNotEmpty()) break // si deja de estar definida al reducir h, no hay más datos
                continue
            }
            pasos.add(Barrido.pasoEfectivo(x, hk))
            base.add(v)
            redondeos.add(r)
        }
        if (base.size < 2) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(x, "f no está definida en los nodos del esquema para suficientes pasos"), evaluaciones = ctx.evaluaciones - inicio)

        val n = base.size
        val t = Array(n) { DoubleArray(n) { Double.NaN } }
        var mejorValor = Double.NaN
        var mejorError = Double.POSITIVE_INFINITY
        var mejorNivel = 0
        var anterior = Double.NaN // valor de comparación para la comprobación posterior
        var sinMejora = 0
        for (i in 0 until n) {
            t[i][0] = base[i]
            if (i == 0) continue
            val antes = mejorError
            for (j in 1..i) {
                val q = 4.0.pow(j)
                t[i][j] = (q * t[i][j - 1] - t[i - 1][j - 1]) / (q - 1.0)
                // la entrada menos extrapolada de su fila (T(i, j−1)) tiene un error MAYOR que T(i, j): su diferencia es una cota conservadora
                val err = abs(t[i][j] - t[i][j - 1])
                if (err <= mejorError) {
                    mejorError = err
                    mejorValor = t[i][j]
                    mejorNivel = i
                    anterior = t[i][j - 1]
                }
            }
            sinMejora = if (mejorError < antes) 0 else sinMejora + 1
            if (sinMejora >= 2) break // dos filas sin mejorar: el redondeo ya domina (criterio de Ridders)
        }
        if (!mejorValor.isFinite()) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la derivada no es finita"), evaluaciones = ctx.evaluaciones - inicio)
        val ruido = redondeos[mejorNivel]
        val error = max(mejorError, ruido)
        val relativa = error <= PRECISION_ACEPTABLE * abs(mejorValor)
        val cero = abs(mejorValor) <= 10.0 * error
        val esquina = if (orden == 1) Barrido.sospechaDeEsquina(c, x, pasos[mejorNivel]) else null
        val superada = (relativa || cero) && esquina == null
        val avisos = ArrayList<Aviso>()
        if (esquina != null) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "f parece tener una esquina o un salto en x (derivadas laterales ≈ ${"%.6g".formatearRaiz(esquina.first)} y ${"%.6g".formatearRaiz(esquina.second)}): no es derivable ahí."))
        } else if (!superada) {
            avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "El tablero de Richardson no converge bien (error estimado ${"%.1e".formatear(error)} frente a |D| = ${"%.1e".formatear(abs(mejorValor))}): f puede no ser derivable en x."))
        }
        avisos.add(Aviso(CodigoAviso.GENERAL, "Tablero de Richardson de ${n} niveles desde h₀ = $h0; se usó el nivel $mejorNivel (h = ${pasos[mejorNivel]})."))
        val columnas = listOf("k", "h") + List(n) { "T(k,$it)" }
        val traza = Traza(columnas, List(n) { i -> doubleArrayOf(i.toDouble(), pasos[i], *t[i]) })
        return Resultado.exito(
            Valor.Escalar(mejorValor),
            CriterioParada.PasosFijos(n.toLong()),
            MetodoId.DERIV_RICHARDSON,
            errorEstimado = ErrorEstimado(error, if (mejorValor != 0.0) error / abs(mejorValor) else null, OrigenError.DIFERENCIA_ENTRE_MALLAS),
            iteraciones = n,
            evaluaciones = ctx.evaluaciones - inicio,
            avisos = avisos,
            comprobacion = Comprobacion("Entrada vecina del tablero (menos extrapolada)", superada, abs(mejorValor - anterior)),
            traza = traza,
        )
    }
}
