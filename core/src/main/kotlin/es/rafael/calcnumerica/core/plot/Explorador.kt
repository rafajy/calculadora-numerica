package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Residuo
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.opt.BrentMin
import es.rafael.calcnumerica.core.opt.ParametrosMinimo
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.ListaRaices
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.roots.TodasLasRaices
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max

/** Qué marca un [Marcador]; [codigo] es el número que lleva en la tabla de resultados (1 raíz, 2 máximo, 3 mínimo, 4 intersección). */
enum class TipoMarcador(val codigo: Int) { RAIZ(1), MAXIMO(2), MINIMO(3), INTERSECCION(4) }

/**
 * Un punto notable de una curva ya VERIFICADO. [residuo] es la prueba de que lo es: |f(x)| en una raíz, |f(x) − g(x)| en una intersección y
 * |f′(x)|·(b − a)/escala de f (adimensional) en un extremo.
 */
class Marcador(val tipo: TipoMarcador, val x: Double, val y: Double, val residuo: Double)

/** Los marcadores de [a, b], ordenados por x. Un éxito nunca está vacío. */
class Hallazgos(val a: Double, val b: Double, val marcadores: List<Marcador>) : ConSalidas {
    init {
        require(marcadores.isNotEmpty()) { "una lista vacía es un SinHallazgos, no un éxito" }
    }

    /** La tabla `tipo, x, y, residuo` (guardable en una variable y exportable a CSV). */
    override fun salidas(): List<Salida> =
        listOf(Salida("Marcadores", Valor.Tabla(listOf("tipo", "x", "y", "residuo"), marcadores.map { doubleArrayOf(it.tipo.codigo.toDouble(), it.x, it.y, it.residuo) })))

    override fun toString() = "Hallazgos(${marcadores.map { "${it.tipo}@${it.x}" }})"
}

/**
 * **Explorador de curvas** (SPEC §8): raíces, extremos locales e intersecciones de funciones de x en [a, b]. Cada hallazgo se refina con un
 * método de `:core` y se VERIFICA con su residuo; lo que no lo supera (el «mínimo» junto a un polo, la «intersección» de un polo) se descarta
 * y se dice en un aviso: un marcador en el gráfico es siempre un hecho comprobado.
 *
 * - **Raíces** e **intersecciones** (raíces de f − g): [TodasLasRaices] (malla, Brent, polos y saltos descartados).
 * - **Extremos locales interiores**: una malla de 2001 puntos halla los nodos más bajos (o más altos) que sus dos vecinos y se refina cada uno
 *   en su encierro con [BrentMin] (Brent, 1973). Se verifica que la derivada centrada sea ≈ 0 respecto a la escala de f. Los extremos en el
 *   borde del intervalo no se buscan.
 *
 * Una malla no prueba nada: hallazgos más próximos que su paso pueden escaparse (un aviso lo dice siempre).
 */
object Explorador {
    const val MALLA_PREDETERMINADA = 2000
    private const val UMBRAL_DERIVADA = 1e-4
    private val PASO_DERIVADA = cbrt(2.220446049250313E-16)

    fun raices(f: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz = ParametrosRaiz(), ctx: ContextoCalculo, malla: Int = MALLA_PREDETERMINADA): Resultado<Hallazgos> =
        convertir(TodasLasRaices.buscar(f, a, b, p, ctx, malla), MetodoId.EXPLORADOR_RAICES, "raíz") { x -> abs(f.evaluar(x)).let { r -> Marcador(TipoMarcador.RAIZ, x, f.evaluar(x), r) } }

    fun intersecciones(f: FuncionEscalar, g: FuncionEscalar, a: Double, b: Double, p: ParametrosRaiz = ParametrosRaiz(), ctx: ContextoCalculo, malla: Int = MALLA_PREDETERMINADA): Resultado<Hallazgos> {
        val h = FuncionEscalar { x ->
            val u = f.evaluar(x)
            val v = g.evaluar(x)
            if (u.isFinite() && v.isFinite()) u - v else Double.NaN
        }
        return convertir(TodasLasRaices.buscar(h, a, b, p, ctx, malla), MetodoId.EXPLORADOR_INTERSECCIONES, "punto de intersección") { x ->
            Marcador(TipoMarcador.INTERSECCION, x, f.evaluar(x), abs(f.evaluar(x) - g.evaluar(x)))
        }
    }

    private fun convertir(r: Resultado<ListaRaices>, metodo: MetodoId, que: String, marcador: (Double) -> Marcador): Resultado<Hallazgos> = when (r) {
        is Resultado.Fallo -> {
            val error = r.error
            if (error is ErrorNumerico.SinRaices && metodo == MetodoId.EXPLORADOR_INTERSECCIONES) {
                Resultado.fallo(ErrorNumerico.SinHallazgos(que, error.a, error.b, error.puntos), null, r.iteraciones, r.evaluaciones, r.avisos, r.traza)
            } else r
        }
        is Resultado.Exito -> {
            val marcadores = r.valor.raices.map { marcador(it.x) }.sortedBy { it.x }
            // las intersecciones son las raíces de f − g: los textos de la búsqueda de raíces hablan de intersecciones
            val avisos = if (metodo == MetodoId.EXPLORADOR_INTERSECCIONES) r.avisos.map { it.copy(mensaje = comoInterseccion(it.mensaje)) } else r.avisos
            val comprobacion = if (metodo == MetodoId.EXPLORADOR_INTERSECCIONES) r.comprobacion?.let { it.copy(metodo = comoInterseccion(it.metodo)) } else r.comprobacion
            Resultado.exito(
                Hallazgos(r.valor.a, r.valor.b, marcadores), r.criterioParada, metodo, r.errorEstimado, r.residuo, r.iteraciones, r.evaluaciones, avisos, comprobacion,
            )
        }
    }

    private fun comoInterseccion(texto: String): String =
        texto.replace("raíces", "intersecciones").replace("raíz", "intersección").replace("Reevaluación de f", "Reevaluación de f − g")

    fun extremos(f: FuncionEscalar, a0: Double, b0: Double, p: ParametrosRaiz = ParametrosRaiz(), ctx: ContextoCalculo, malla: Int = MALLA_PREDETERMINADA): Resultado<Hallazgos> {
        if (!a0.isFinite() || !b0.isFinite() || a0 == b0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo", "hace falta un intervalo [a, b] finito con a ≠ b"))
        if (malla !in TodasLasRaices.MALLA_MINIMA..TodasLasRaices.MALLA_MAXIMA) {
            return Resultado.fallo(ErrorNumerico.ParametroInvalido("malla", "debe estar entre ${TodasLasRaices.MALLA_MINIMA} y ${TodasLasRaices.MALLA_MAXIMA} celdas"))
        }
        p.problema()?.let { return Resultado.fallo(it) }
        return BusquedaExtremos(f, minOf(a0, b0), maxOf(a0, b0), p, ctx, malla).ejecutar()
    }

    private class BusquedaExtremos(val f: FuncionEscalar, val a: Double, val b: Double, val p: ParametrosRaiz, val ctx: ContextoCalculo, val n: Int) {
        private val evaluacionesIniciales = ctx.evaluaciones
        private val xs = DoubleArray(n + 1) { if (it == n) b else a + (b - a) * it / n }
        private val ys = DoubleArray(n + 1)
        private val avisos = ArrayList<Aviso>()
        private val marcadores = ArrayList<Marcador>()
        private var iteraciones = 0
        private var errorMax = 0.0
        private var residuoMax = 0.0
        private val parametros = ParametrosMinimo(p.tolAbs, max(p.tolRel, ParametrosMinimo.RAIZ_EPS), max(p.maxIter, 200))

        private fun ev(x: Double): Double {
            ctx.contarEvaluaciones(1)
            return f.evaluar(x).let { if (it.isFinite()) it else Double.NaN }
        }

        fun ejecutar(): Resultado<Hallazgos> {
            ctx.reservarCeldas(2L * (n + 1))
            for (i in 0..n) {
                if (i % 128 == 0) {
                    ctx.punto()
                    ctx.progreso(0.3 * i / n, "malla")
                }
                ys[i] = ev(xs[i])
            }
            val finitos = ys.filter { it.isFinite() }
            if (finitos.isEmpty()) return Resultado.fallo(ErrorNumerico.FuncionNoDefinida(a, "f no es un número real finito en ningún punto de la malla"), evaluaciones = evaluaciones())
            val escalaTipica = finitos.map { abs(it) }.sorted().let { it[it.size / 2] }
            buscar(+1.0, TipoMarcador.MINIMO, escalaTipica)
            buscar(-1.0, TipoMarcador.MAXIMO, escalaTipica)
            return cerrar()
        }

        /** Los extremos de un tipo: con signo +1 los mínimos de f, con −1 los mínimos de −f (los máximos de f). */
        private fun buscar(signo: Double, tipo: TipoMarcador, escalaTipica: Double) {
            val encontrados = ArrayList<Marcador>()
            for (i in 1 until n) {
                if (i % 64 == 0) {
                    ctx.punto()
                    ctx.progreso(0.3 + 0.7 * (if (tipo == TipoMarcador.MINIMO) 0.0 else 0.5) + 0.35 * i / n, "extremos")
                }
                val y0 = ys[i - 1]; val y1 = ys[i]; val y2 = ys[i + 1]
                if (!(y0.isFinite() && y1.isFinite() && y2.isFinite())) continue
                if (!(signo * y1 < signo * y0 && signo * y1 <= signo * y2)) continue
                refinar(signo, tipo, xs[i - 1], xs[i + 1], escalaTipica)?.let { encontrados.add(it) }
            }
            // un mismo extremo hallado desde dos celdas contiguas (una meseta) cuenta una vez
            for (m in encontrados.sortedBy { it.x }) {
                val previo = marcadores.lastOrNull { it.tipo == tipo }
                if (previo == null || abs(m.x - previo.x) > 1e-6 * (1.0 + abs(m.x))) marcadores.add(m)
            }
        }

        private fun refinar(signo: Double, tipo: TipoMarcador, lo: Double, hi: Double, escalaTipica: Double): Marcador? {
            val r = BrentMin.minimizar(FuncionEscalar { signo * f.evaluar(it) }, lo, hi, parametros, ctx)
            if (r !is Resultado.Exito) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "Se descartó un candidato a extremo en [${formato(lo)}, ${formato(hi)}]: ${(r as Resultado.Fallo).error.mensaje}"))
                return null
            }
            iteraciones += r.iteraciones
            val x = r.valor.x
            val y = ev(x)
            if (!y.isFinite()) return null
            // verificación: la derivada centrada debe ser ≈ 0 respecto a la escala de f (un polo o un salto la hace enorme)
            val h = PASO_DERIVADA * max(abs(x), hi - lo)
            val derivada = (ev(x + h) - ev(x - h)) / (2.0 * h)
            val escala = max(abs(y), max(escalaTipica, 1e-300))
            val residuo = if (derivada.isFinite()) abs(derivada) * (b - a) / escala else Double.POSITIVE_INFINITY
            // y estricto: una meseta (floor x, una función constante a tramos) no es un extremo aunque su derivada sea 0
            val delta = 0.5 * (hi - lo) / 2.0
            val izq = ev(x - delta)
            val der = ev(x + delta)
            if (izq.isFinite() && der.isFinite() && !(signo * y < signo * izq && signo * y < signo * der)) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "Se descartó x ≈ ${formato(x)}: f es constante a su alrededor (una meseta no es un extremo estricto)."))
                return null
            }
            if (residuo > UMBRAL_DERIVADA) {
                avisos.add(Aviso(CodigoAviso.GENERAL, "Se descartó x ≈ ${formato(x)}: f′ no es ≈ 0 ahí (¿un polo o un salto de f?)."))
                return null
            }
            errorMax = max(errorMax, r.errorEstimado?.absoluto ?: 0.0)
            residuoMax = max(residuoMax, residuo)
            return Marcador(tipo, x, y, residuo)
        }

        private fun evaluaciones() = ctx.evaluaciones - evaluacionesIniciales

        private fun cerrar(): Resultado<Hallazgos> {
            val h = (b - a) / n
            avisos.add(
                0,
                Aviso(
                    CodigoAviso.MINIMO_LOCAL_CANDIDATO,
                    "Extremos locales interiores de [a, b] hallados en una malla de ${n + 1} puntos (paso h = ${formato(h)}): los del borde del intervalo no se buscan " +
                        "y dos extremos más próximos que h, o un extremo plano, pueden pasar desapercibidos. La posición de un extremo se conoce a ≈ √ε·|x|.",
                ),
            )
            if (marcadores.isEmpty()) {
                return Resultado.fallo(ErrorNumerico.SinHallazgos("extremo local", a, b, n + 1), null, iteraciones, evaluaciones(), avisos)
            }
            val ordenados = marcadores.sortedBy { it.x }
            return Resultado.exito(
                Hallazgos(a, b, ordenados),
                CriterioParada.ToleranciaCombinada(parametros.tolAbs, parametros.tolRel),
                MetodoId.EXPLORADOR_EXTREMOS,
                errorEstimado = ErrorEstimado(errorMax, null, OrigenError.COTA_ENCIERRO),
                residuo = Residuo(residuoMax, 1.0, "|f′(x)|·(b − a) / escala de f, en cada extremo"),
                iteraciones = iteraciones,
                evaluaciones = evaluaciones(),
                avisos = avisos,
                comprobacion = Comprobacion("Derivada centrada en cada extremo (debe ser ≈ 0)", true, residuoMax),
            )
        }

        private fun formato(x: Double): String = if (x == 0.0) "0" else "%.8g".formatearRaiz(x)
    }
}
