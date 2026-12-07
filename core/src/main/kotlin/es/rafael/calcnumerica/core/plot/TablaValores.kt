package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import java.math.BigDecimal
import java.math.MathContext

/**
 * Una tabla de valores (fase 19C): las abscisas [xs] y, por cada función de [nombres], su valor en cada una (`null` = no definida ahí). Los puntos
 * no definidos seguidos de una misma función forman un [Hueco] con el motivo del primero.
 *
 * Lo que se guarda en una variable ([salidas]) es un [Valor.Tabla] con las filas COMPLETAS (un valor no guarda huecos: nunca NaN); el CSV lleva
 * todas las filas con el hueco vacío ([celdas]).
 */
class TablaDeValores(val nombres: List<String>, xs: DoubleArray, columnas: List<DoubleArray>, val huecos: List<Hueco>, val huecosSinMotivo: Int) : ConSalidas {
    /** Una racha de puntos seguidos donde la función [funcion] (desde 0) no está definida: de [desde] a [hasta], [puntos] filas. */
    data class Hueco(val funcion: Int, val desde: Double, val hasta: Double, val puntos: Int, val motivo: String)

    private val x = xs.copyOf()

    // NaN solo dentro: hacia fuera, null
    private val ys = columnas.map { it.copyOf() }

    init {
        require(nombres.size == ys.size && ys.all { it.size == x.size }) { "columnas de tamaños distintos" }
    }

    val numFilas: Int get() = x.size
    fun x(fila: Int): Double = x[fila]
    fun xs(): DoubleArray = x.copyOf()

    /** El valor de la función [funcion] en la fila [fila], o `null` si no está definida. */
    fun y(funcion: Int, fila: Int): Double? = ys[funcion][fila].takeIf { !it.isNaN() }

    private fun completa(fila: Int) = ys.all { !it[fila].isNaN() }

    /** Filas con algún valor no definido (no van en la tabla guardada). */
    val filasConHuecos: Int by lazy { (0 until numFilas).count { !completa(it) } }

    fun columnasCsv(): List<String> = listOf("x") + nombres

    /** Las filas para el CSV: x y cada valor (`null` = no definida: campo vacío). */
    fun celdas(): List<List<Any?>> = List(numFilas) { i -> listOf<Any?>(x[i]) + ys.map { c -> c[i].takeIf { v -> !v.isNaN() } } }

    /** La tabla que se guarda: solo las filas completas. */
    val tabla: Valor.Tabla by lazy {
        Valor.Tabla(columnasCsv(), (0 until numFilas).filter { completa(it) }.map { i -> DoubleArray(1 + ys.size) { j -> if (j == 0) x[i] else ys[j - 1][i] } })
    }

    override fun salidas(): List<Salida> = listOf(Salida("tabla", tabla))
}

/**
 * Tabla de valores (fase 19C): hasta [MAX_FUNCIONES] funciones de x desde a hasta b con un paso h o con un número de puntos.
 *
 * **Abscisas exactas**: x_k = a + k·h se calcula en DECIMAL (`BigDecimal` con los dígitos más cortos de a y de h) y se redondea una sola vez al
 * `double` más cercano. Sumar el paso acumula redondeo y, aun sin acumular, 3·0,1 en `double` es 0,30000000000000004; aquí x₃ = 0,3. Con un
 * número de puntos, h = (b − a)/(n − 1) en 34 cifras y la última abscisa es b exactamente. Con un paso, b solo entra si b − a es múltiplo de h
 * (en decimal, salvo 8ε relativo: un paso como π/4 llega redondeado y 4·h se pasa de π en 10⁻¹⁷); si no, la última fila es la última x antes de b.
 */
object TablaValores {
    const val MAX_FUNCIONES = 4
    const val MAX_FILAS = 10_000

    /** Rachas de puntos no definidos con motivo; las demás se cuentan (no se buscan más motivos). */
    const val MAX_HUECOS = 50

    /** Exceso relativo (frente a b − a) por debajo del cual el último paso «llega» a b: unas pocas ulp de un double (8ε). */
    private const val TOLERANCIA_PASO = 8 * 2.220446049250313e-16

    sealed interface Paso {
        data class Fijo(val h: Double) : Paso
        data class Puntos(val n: Int) : Paso
    }

    enum class CampoAbscisas { DESDE, HASTA, PASO, PUNTOS }

    class ErrorAbscisas(val campo: CampoAbscisas, val mensaje: String)

    class Abscisas(val xs: DoubleArray?, val error: ErrorAbscisas?)

    /** Una función de la tabla: su [nombre] (la expresión), su evaluación [f] (NaN = no definida) y el [motivo] de un NaN. */
    class Columna(val nombre: String, val f: (Double) -> Double, val motivo: (Double) -> String)

    private fun error(c: CampoAbscisas, m: String) = Abscisas(null, ErrorAbscisas(c, m))

    private fun miles(n: BigDecimal): String = n.toBigInteger().toString().reversed().chunked(3).joinToString(" ").reversed()

    /** Las abscisas de a a b con [paso], o el error del campo culpable. */
    fun abscisas(a: Double, b: Double, paso: Paso): Abscisas {
        if (!a.isFinite()) return error(CampoAbscisas.DESDE, "debe ser un número finito")
        if (!b.isFinite()) return error(CampoAbscisas.HASTA, "debe ser un número finito")
        val da = BigDecimal(a.toString())
        val db = BigDecimal(b.toString())
        val largo = db.subtract(da)
        val maximo = BigDecimal(MAX_FILAS)
        return when (paso) {
            is Paso.Fijo -> {
                val h = paso.h
                if (!h.isFinite() || h == 0.0) return error(CampoAbscisas.PASO, "debe ser un número distinto de 0")
                if (a == b) return Abscisas(doubleArrayOf(a), null)
                if ((h > 0) != (b > a)) return error(CampoAbscisas.PASO, "debe ir de a hacia b (${if (b > a) "positivo" else "negativo"})")
                val dh = BigDecimal(h.toString())
                // cuántos pasos caben, en decimal y sin generar las filas (un paso absurdo no cuelga)
                var pasos = largo.divideToIntegralValue(dh)
                // un paso que no es decimal (pi/4) llega redondeado: si b − a es múltiplo de h salvo el redondeo del double, b entra
                var llegaAb = largo.compareTo(dh.multiply(pasos)) == 0
                if (!llegaAb) {
                    val siguiente = pasos.add(BigDecimal.ONE)
                    val exceso = dh.multiply(siguiente).subtract(largo).abs()
                    if (exceso <= largo.abs().multiply(BigDecimal(TOLERANCIA_PASO))) {
                        pasos = siguiente
                        llegaAb = true
                    }
                }
                val filas = pasos.add(BigDecimal.ONE)
                if (filas > maximo) {
                    val cuantas = if (filas.precision() - filas.scale() > 15) "más de 10¹⁵" else miles(filas)
                    return error(CampoAbscisas.PASO, "con este paso salen $cuantas filas y el máximo es ${miles(maximo)}: usa un paso mayor")
                }
                val n = filas.toInt()
                Abscisas(DoubleArray(n) { k -> if (llegaAb && k == n - 1) b else da.add(dh.multiply(BigDecimal(k))).toDouble() }, null)
            }
            is Paso.Puntos -> {
                val n = paso.n
                if (a == b && n >= 1) return Abscisas(doubleArrayOf(a), null)
                if (n < 2) return error(CampoAbscisas.PUNTOS, "deben ser al menos 2")
                if (n > MAX_FILAS) return error(CampoAbscisas.PUNTOS, "como mucho ${miles(maximo)}")
                val dh = largo.divide(BigDecimal(n - 1), MathContext.DECIMAL128)
                Abscisas(DoubleArray(n) { k -> if (k == n - 1) b else da.add(dh.multiply(BigDecimal(k))).round(MathContext.DECIMAL128).toDouble() }, null)
            }
        }
    }

    /** Evalúa cada función en cada abscisa (cancelable; cada evaluación se cuenta). */
    fun tabular(columnas: List<Columna>, xs: DoubleArray, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<TablaDeValores> {
        if (columnas.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("funciones", "falta al menos una"))
        if (columnas.size > MAX_FUNCIONES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("funciones", "como mucho $MAX_FUNCIONES"))
        if (xs.isEmpty() || xs.size > MAX_FILAS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("filas", "entre 1 y $MAX_FILAS"))
        val inicio = ctx.evaluaciones
        ctx.reservarCeldas(xs.size.toLong() * (columnas.size + 1))
        val ys = List(columnas.size) { DoubleArray(xs.size) }
        for (i in xs.indices) {
            ctx.punto()
            for ((j, c) in columnas.withIndex()) {
                val v = c.f(xs[i])
                ys[j][i] = if (v.isFinite()) (if (v == 0.0) 0.0 else v) else Double.NaN
            }
            ctx.contarEvaluaciones(columnas.size)
            if (i % 256 == 0) ctx.progreso(i.toDouble() / xs.size, null)
        }
        if (ys.all { c -> c.all { it.isNaN() } }) {
            return Resultado.fallo(
                ErrorNumerico.FuncionNoDefinida(null, "ninguna función está definida en ningún punto de la tabla (${columnas.first().motivo(xs.first())} en x = ${xs.first()})"),
                evaluaciones = ctx.evaluaciones - inicio,
            )
        }
        // las rachas de puntos no definidos, con el motivo del primero de cada una
        val huecos = ArrayList<TablaDeValores.Hueco>()
        var sinMotivo = 0
        for ((j, c) in columnas.withIndex()) {
            var i = 0
            while (i < xs.size) {
                if (!ys[j][i].isNaN()) {
                    i++
                    continue
                }
                var fin = i
                while (fin + 1 < xs.size && ys[j][fin + 1].isNaN()) fin++
                if (huecos.size < MAX_HUECOS) {
                    ctx.punto()
                    huecos.add(TablaDeValores.Hueco(j, xs[i], xs[fin], fin - i + 1, c.motivo(xs[i])))
                } else {
                    sinMotivo++
                }
                i = fin + 1
            }
        }
        val t = TablaDeValores(columnas.map { it.nombre }, xs, ys, huecos, sinMotivo)
        val avisos = buildList {
            if (t.filasConHuecos > 0) {
                val n = t.filasConHuecos
                add(Aviso(CodigoAviso.GENERAL, "$n ${if (n == 1) "fila tiene" else "filas tienen"} algún valor no definido: no van en la tabla que se guarda en una variable (sí en el CSV, con el hueco vacío)"))
            }
            if (sinMotivo > 0) add(Aviso(CodigoAviso.GENERAL, "hay $sinMotivo tramos más sin definir de los que no se dice el motivo"))
        }
        // la tabla entera (con NaN = «—» donde no está definida) va como traza: la muestra, la exporta a CSV y la lleva al PDF
        val traza = Traza(t.columnasCsv(), List(xs.size) { i -> DoubleArray(1 + ys.size) { j -> if (j == 0) xs[i] else ys[j - 1][i] } })
        return Resultado.exito(t, CriterioParada.MetodoDirecto, MetodoId.TABLA_VALORES, evaluaciones = ctx.evaluaciones - inicio, avisos = avisos, traza = traza)
    }

    /** La gráfica de la tabla: cada función como línea por sus puntos (cortada donde no está definida) y los puntos marcados; `null` si no hay ≥ 2 filas. */
    fun escena(t: TablaDeValores): PlotScene? {
        if (t.numFilas < 2) return null
        val xs = t.xs()
        val prim = ArrayList<Primitiva>()
        for (j in t.nombres.indices) {
            val ys = DoubleArray(t.numFilas) { t.y(j, it) ?: Double.NaN }
            val color = Graficos2D.COLORES[j % Graficos2D.COLORES.size]
            prim.add(Polilinea(xs, ys, color, 2f))
            val def = ys.indices.filter { !ys[it].isNaN() }
            if (def.size <= 400) prim.add(Puntos(DoubleArray(def.size) { xs[def[it]] }, DoubleArray(def.size) { ys[def[it]] }, color, 3f))
        }
        return PlotScene(prim, EjeSpec("x"), EjeSpec("y"))
    }
}
