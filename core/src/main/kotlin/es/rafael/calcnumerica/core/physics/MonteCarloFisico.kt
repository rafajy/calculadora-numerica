package es.rafael.calcnumerica.core.physics

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import java.lang.StrictMath
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.sqrt

/** La dinámica de Monte Carlo del modelo de Ising: Metropolis (espín a espín, en tablero de ajedrez) o Wolff (racimos). */
enum class DinamicaIsing { METROPOLIS, WOLFF }

/** Una simulación de Ising a una temperatura: los [fotogramas] de los espines (±1), y m y e por espín en cada barrido (del 0 al último). */
class SimulacionIsing internal constructor(val lado: Int, val temperatura: Double, val campo: Double, val fotogramas: List<ByteArray>, val barridosFotograma: IntArray, val m: DoubleArray, val e: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("m y e finales por espín", Valor.Vector(doubleArrayOf(m.last(), e.last()))),
        Salida("m(t), e(t)", Valor.Tabla(listOf("barrido", "m", "e"), m.indices.map { doubleArrayOf(it.toDouble(), m[it], e[it]) })),
    )
}

/** El barrido en temperatura: ⟨|m|⟩, ⟨e⟩, C y χ por espín con sus errores por bloques, el T del pico de C y la M de Onsager–Yang (si h = 0 y T < T_c). */
class BarridoIsing internal constructor(
    val lado: Int,
    val t: DoubleArray,
    val m: DoubleArray, val mError: DoubleArray,
    val e: DoubleArray, val eError: DoubleArray,
    val c: DoubleArray, val cError: DoubleArray,
    val chi: DoubleArray, val chiError: DoubleArray,
    val tPico: Double,
    val onsager: List<Double?>,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("T del pico del calor específico", Valor.Escalar(tPico)),
        Salida("observables", Valor.Tabla(listOf("T", "|m|", "error", "e", "error", "C", "error", "χ", "error"), t.indices.map { doubleArrayOf(t[it], m[it], mError[it], e[it], eError[it], c[it], cError[it], chi[it], chiError[it]) })),
    )
}

/** Las caminatas aleatorias: ⟨r²⟩ y su error en cada paso, el IC 95 % al final, unas trayectorias (d ≤ 2) y los puntos finales. */
class Caminatas internal constructor(val dimension: Int, val pasos: Int, val caminantes: Int, val r2: DoubleArray, val errores: DoubleArray, val intervalo: Pair<Double, Double>, val trayectorias: List<Array<IntArray>>, val finales: List<IntArray>) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("⟨r²⟩ final", Valor.Escalar(r2.last())),
        Salida("IC 95 %", Valor.Vector(doubleArrayOf(intervalo.first, intervalo.second))),
        Salida("⟨r²⟩(n)", Valor.Tabla(listOf("n", "⟨r²⟩", "error"), r2.indices.filter { it % max(1, pasos / 500) == 0 || it == pasos }.map { doubleArrayOf(it.toDouble(), r2[it], errores[it]) })),
    )
}

/** Percolación de sitios: una muestra a p (etiquetas de los racimos, sus tamaños, si atraviesa) y, con réplicas, P(atravesar) frente a p y el umbral. */
class Percolacion internal constructor(
    val lado: Int,
    val p: Double,
    val etiquetas: IntArray,
    val tamanos: IntArray,
    val atraviesa: Boolean,
    val etiquetaQueAtraviesa: Int,
    val pBarrido: DoubleArray,
    val pAtraviesa: DoubleArray,
    val umbral: Double?,
    val errorUmbral: Double?,
) : ConSalidas {
    val racimos: Int get() = tamanos.size
    val mayor: Int get() = tamanos.maxOrNull() ?: 0

    override fun salidas(): List<Salida> = buildList {
        if (umbral != null && errorUmbral != null) add(Salida("umbral de percolación y error", Valor.Vector(doubleArrayOf(umbral, errorUmbral))))
        add(Salida("racimos y el mayor", Valor.Vector(doubleArrayOf(racimos.toDouble(), mayor.toDouble()))))
        if (pBarrido.isNotEmpty()) add(Salida("P(atravesar)", Valor.Tabla(listOf("p", "P"), pBarrido.indices.map { doubleArrayOf(pBarrido[it], pAtraviesa[it]) })))
    }
}

/**
 * **Física estadística por Monte Carlo** (fase 26M, PF06; Newman y Barkema, *Monte Carlo Methods in Statistical Physics*, 1999, cap. 3–4 y 13;
 * Landau y Binder, *A Guide to Monte Carlo Simulations in Statistical Physics*, 4.ª ed., 2015; Stauffer y Aharony, *Introduction to Percolation
 * Theory*, 2.ª ed., 1994), con el `Rng` con semilla y `StrictMath` en las probabilidades (la misma secuencia en la JVM y en ART):
 * - **Ising 2D** (J = 1, k_B = 1, periódico): Metropolis en tablero de ajedrez con la tabla de e^(−ΔE/T), o Wolff (racimos con
 *   p = 1 − e^(−2/T); un barrido son tantos espines volteados como sitios). Observables por bloques: ⟨|m|⟩, ⟨e⟩, C = N(⟨e²⟩ − ⟨e⟩²)/T² y
 *   χ = N(⟨m²⟩ − ⟨|m|⟩²)/T, con el error de las medias de 20 bloques. En Wolff, los racimos por barrido se fijan antes de medir (el número
 *   de N espines con el tamaño medio de la termalización): cortar el barrido al llegar a N espines sesga hacia el orden. Onsager–Yang: M = (1 − sinh(2/T)⁻⁴)^(1/8) para T < T_c = 2/ln(1 + √2).
 * - **Caminatas** en la red ℤᵈ (d = 1, 2, 3): ⟨r²⟩ = n.
 * - **Percolación de sitios**: Hoshen–Kopelman (unión–búsqueda en una pasada), racimo que une la fila de arriba con la de abajo; con réplicas
 *   (los mismos números aleatorios para todo p: P(atravesar) es monótona), el umbral de cada réplica por bisección y su media con el error.
 */
object MonteCarloFisico {
    const val MAX_LADO = 256
    const val MAX_TRABAJO = 2_000_000_000L
    const val BLOQUES = 20
    val TC: Double = 2 / ln(1 + sqrt(2.0))

    /** La M espontánea de Onsager–Yang (null si T ≥ T_c). */
    fun onsager(t: Double): Double? = if (t >= TC) null else (1 - sinh(2 / t).pow(-4)).pow(1.0 / 8)

    /** La energía total −Σ⟨ij⟩ sᵢsⱼ − h·Σ s de la configuración [s] (periódica). */
    fun energia(s: ByteArray, l: Int, h: Double): Double {
        var e = 0.0
        var m = 0
        for (i in 0 until l) for (j in 0 until l) {
            val k = i * l + j
            val si = s[k].toInt()
            e -= si * (s[i * l + (j + 1) % l] + s[((i + 1) % l) * l + j])
            m += si
        }
        return e - h * m
    }

    /** El estado de una simulación de Ising, con E y M llevados al día en cada volteo. */
    private class Ising(val l: Int, val t: Double, val h: Double, val rng: Rng) {
        val n = l * l
        val s = ByteArray(n) { if (rng.siguienteDouble() < 0.5) 1 else -1 }
        var e = energia(s, l, h)
        var m = s.sum().toDouble()
        private val cola = IntArray(n)
        private val visto = BooleanArray(n)
        // tabla de aceptación para Metropolis: ΔE = 2sᵢ(Σ vecinas + h), con s = ±1 y Σ ∈ {−4, −2, 0, 2, 4}
        private val tabla = Array(2) { a -> DoubleArray(5) { b -> val si = if (a == 0) -1 else 1; val suma = 2 * b - 4; StrictMath.exp(-2.0 * si * (suma + h) / t) } }
        private val pAnadir = 1 - StrictMath.exp(-2 / t)

        private fun vecinas(k: Int): Int {
            val i = k / l
            val j = k % l
            return s[i * l + (j + 1) % l] + s[i * l + (j + l - 1) % l] + s[((i + 1) % l) * l + j] + s[((i + l - 1) % l) * l + j]
        }

        fun metropolis() {
            for (color in 0..1) for (i in 0 until l) {
                var j = (i + color) % 2
                while (j < l) {
                    val k = i * l + j
                    val si = s[k].toInt()
                    val suma = vecinas(k)
                    val de = 2.0 * si * (suma + h)
                    if (de <= 0 || rng.siguienteDouble() < tabla[(si + 1) / 2][(suma + 4) / 2]) {
                        s[k] = (-si).toByte()
                        e += de
                        m -= 2 * si
                    }
                    j += 2
                }
            }
        }

        /** Racimos por barrido de Wolff: se fija antes de medir (ver [calibrar]); 0 mientras no se ha fijado. */
        var racimosPorBarrido = 0
        private var volteadosTotal = 0L
        private var racimosTotal = 0L

        /** Un racimo de Wolff; devuelve cuántos espines volteó. */
        private fun racimo(): Int {
            val semilla = rng.siguienteInt(n)
            val signo = s[semilla]
            var cabeza = 0
            var fin = 0
            cola[fin++] = semilla
            visto[semilla] = true
            while (cabeza < fin) {
                val k = cola[cabeza++]
                val i = k / l
                val j = k % l
                for (v in intArrayOf(i * l + (j + 1) % l, i * l + (j + l - 1) % l, ((i + 1) % l) * l + j, ((i + l - 1) % l) * l + j)) {
                    if (!visto[v] && s[v] == signo && rng.siguienteDouble() < pAnadir) { visto[v] = true; cola[fin++] = v }
                }
            }
            for (q in 0 until fin) { val k = cola[q]; s[k] = (-s[k]).toByte(); visto[k] = false }
            m -= 2.0 * signo * fin
            volteadosTotal += fin
            racimosTotal++
            return fin
        }

        /**
         * Un barrido de Wolff. Mientras no se ha fijado el número de racimos, se voltean racimos hasta llegar a N espines (para termalizar);
         * medir así sesgaría hacia el orden (el barrido acabaría justo tras los racimos grandes), por eso antes de medir se fija un número de
         * racimos por barrido, el de N espines con el tamaño medio visto.
         */
        fun wolff() {
            if (racimosPorBarrido > 0) repeat(racimosPorBarrido) { racimo() } else { var v = 0; while (v < n) v += racimo() }
            e = energia(s, l, h)
        }

        /** Fija los racimos por barrido con el tamaño medio de los racimos ya volteados (o de 50 de prueba si aún no hay). */
        fun calibrar() {
            if (racimosTotal == 0L) repeat(50) { racimo() }
            racimosPorBarrido = max(1, Math.round(n * racimosTotal.toDouble() / volteadosTotal).toInt())
            e = energia(s, l, h)
        }

        fun barrido(d: DinamicaIsing) = if (d == DinamicaIsing.METROPOLIS) metropolis() else wolff()
    }

    private fun validarIsing(l: Int, t: Double, h: Double, d: DinamicaIsing): ErrorNumerico? = when {
        l !in 2..MAX_LADO -> ErrorNumerico.ParametroInvalido("L", "el lado de la red entre 2 y $MAX_LADO")
        !(t > 0 && t.isFinite()) -> ErrorNumerico.ParametroInvalido("T", "la temperatura debe ser positiva")
        !h.isFinite() -> ErrorNumerico.ParametroInvalido("h", "el campo debe ser finito")
        d == DinamicaIsing.WOLFF && h != 0.0 -> ErrorNumerico.ParametroInvalido("h", "el algoritmo de Wolff solo vale sin campo (h = 0): usa Metropolis")
        else -> null
    }

    /** Simula Ising a la temperatura [t] durante [barridos] barridos y guarda [fotogramas] configuraciones. */
    fun ising(l: Int, t: Double, h: Double, barridos: Int, dinamica: DinamicaIsing, fotogramas: Int, semilla: Long, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionIsing> {
        validarIsing(l, t, h, dinamica)?.let { return Resultado.fallo(it) }
        if (barridos !in 1..1_000_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("barridos", "entre 1 y 10⁶"))
        if (fotogramas !in 2..201) return Resultado.fallo(ErrorNumerico.ParametroInvalido("fotogramas", "entre 2 y 201"))
        if (barridos.toLong() * l * l > MAX_TRABAJO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("barridos", "barridos × L² como mucho 2·10⁹"))
        ctx.reservarCeldas(l.toLong() * l * fotogramas / 8 + 2L * barridos)
        val sim = Ising(l, t, h, Rng(semilla))
        if (dinamica == DinamicaIsing.WOLFF) sim.calibrar()
        val n = (l * l).toDouble()
        val m = DoubleArray(barridos + 1)
        val e = DoubleArray(barridos + 1)
        m[0] = sim.m / n
        e[0] = sim.e / n
        val marcos = arrayListOf(sim.s.copyOf())
        val cuando = arrayListOf(0)
        for (k in 1..barridos) {
            if (k % 8 == 0) ctx.punto()
            sim.barrido(dinamica)
            m[k] = sim.m / n
            e[k] = sim.e / n
            while (marcos.size - 1 < (k.toLong() * (fotogramas - 1) / barridos).toInt()) { marcos.add(sim.s.copyOf()); cuando.add(k) }
        }
        val recalculada = energia(sim.s, l, h)
        val disc = abs(recalculada - sim.e) / max(abs(recalculada), n)
        return Resultado.exito(
            SimulacionIsing(l, t, h, marcos, cuando.toIntArray(), m, e), CriterioParada.MetodoDirecto, MetodoId.FIS_ISING,
            comprobacion = Comprobacion("la energía llevada al día en cada volteo coincide con la recalculada de la configuración final", disc <= 1e-12, disc),
        )
    }

    /** Media y error de la media de los [BLOQUES] valores de cada bloque de [x] (por la función [f] de cada bloque). */
    private fun porBloques(nb: Int, valor: (Int) -> Double): Pair<Double, Double> {
        val v = DoubleArray(nb) { valor(it) }
        val media = v.average()
        val varianza = v.sumOf { (it - media) * (it - media) } / (nb - 1)
        return media to sqrt(varianza / nb)
    }

    /**
     * Recorre las temperaturas [t] (en ese orden, cada una desde la configuración final de la anterior) con [termalizacion] barridos sin medir y
     * [medida] barridos medidos, y da los observables por espín con el error por bloques.
     */
    fun barridoIsing(l: Int, t: DoubleArray, h: Double, termalizacion: Int, medida: Int, dinamica: DinamicaIsing, semilla: Long, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<BarridoIsing> {
        if (t.isEmpty() || t.size > 200) return Resultado.fallo(ErrorNumerico.ParametroInvalido("temperaturas", "entre 1 y 200"))
        for (x in t) validarIsing(l, x, h, dinamica)?.let { return Resultado.fallo(it) }
        if (termalizacion !in 0..1_000_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("termalización", "entre 0 y 10⁶ barridos"))
        if (medida !in 5 * BLOQUES..10_000_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("medida", "al menos ${5 * BLOQUES} barridos (${BLOQUES} bloques)"))
        if (t.size.toLong() * (termalizacion + medida) * l * l > MAX_TRABAJO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("barridos", "temperaturas × barridos × L² como mucho 2·10⁹"))
        val rng = Rng(semilla)
        var sim = Ising(l, t[0], h, rng)
        val n = (l * l).toDouble()
        val nt = t.size
        val m = DoubleArray(nt); val mE = DoubleArray(nt); val e = DoubleArray(nt); val eE = DoubleArray(nt)
        val c = DoubleArray(nt); val cE = DoubleArray(nt); val x = DoubleArray(nt); val xE = DoubleArray(nt)
        val por = medida / BLOQUES
        for ((q, tq) in t.withIndex()) {
            val siguiente = Ising(l, tq, h, rng)
            sim.s.copyInto(siguiente.s)
            siguiente.e = energia(siguiente.s, l, h)
            siguiente.m = siguiente.s.sum().toDouble()
            sim = siguiente
            for (k in 0 until termalizacion) { if (k % 8 == 0) ctx.punto(); sim.barrido(dinamica) }
            if (dinamica == DinamicaIsing.WOLFF) sim.calibrar()
            val sm = DoubleArray(BLOQUES); val sm2 = DoubleArray(BLOQUES); val se = DoubleArray(BLOQUES); val se2 = DoubleArray(BLOQUES)
            for (b in 0 until BLOQUES) for (k in 0 until por) {
                if (k % 8 == 0) ctx.punto()
                sim.barrido(dinamica)
                val mm = abs(sim.m) / n
                val ee = sim.e / n
                sm[b] += mm; sm2[b] += mm * mm; se[b] += ee; se2[b] += ee * ee
            }
            porBloques(BLOQUES) { sm[it] / por }.let { (a, b) -> m[q] = a; mE[q] = b }
            porBloques(BLOQUES) { se[it] / por }.let { (a, b) -> e[q] = a; eE[q] = b }
            porBloques(BLOQUES) { b -> val me = se[b] / por; n * (se2[b] / por - me * me) / (tq * tq) }.let { (a, b) -> c[q] = a; cE[q] = b }
            porBloques(BLOQUES) { b -> val mm = sm[b] / por; n * (sm2[b] / por - mm * mm) / tq }.let { (a, b) -> x[q] = a; xE[q] = b }
        }
        // el pico de C: el máximo de la rejilla, afinado con la parábola por él y sus vecinos si es interior y las temperaturas son crecientes
        val i = c.indices.maxBy { c[it] }
        var pico = t[i]
        if (i in 1 until nt - 1 && t[i - 1] < t[i] && t[i] < t[i + 1]) {
            val (x0, x1, x2) = Triple(t[i - 1], t[i], t[i + 1])
            val (y0, y1, y2) = Triple(c[i - 1], c[i], c[i + 1])
            val den = (x0 - x1) * (x0 - x2) * (x1 - x2)
            val a = (x2 * (y1 - y0) + x1 * (y0 - y2) + x0 * (y2 - y1)) / den
            val b = (x2 * x2 * (y0 - y1) + x1 * x1 * (y2 - y0) + x0 * x0 * (y1 - y2)) / den
            if (a < 0) pico = (-b / (2 * a)).coerceIn(x0, x2)
        }
        val avisos = ArrayList<Aviso>()
        if (l < 16) avisos.add(Aviso(CodigoAviso.GENERAL, "con L = $l los efectos de tamaño finito son grandes: el pico de C está por encima de T_c y es ancho"))
        if (dinamica == DinamicaIsing.METROPOLIS && t.any { abs(it - TC) < 0.1 } && l >= 32) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "cerca de T_c Metropolis se frena (frenado crítico): Wolff da errores menores con los mismos barridos"))
        return Resultado.exito(
            BarridoIsing(l, t.copyOf(), m, mE, e, eE, c, cE, x, xE, pico, t.map { if (h == 0.0) onsager(it) else null }),
            CriterioParada.MetodoDirecto, MetodoId.FIS_ISING_BARRIDO, avisos = avisos,
        )
    }

    /** [caminantes] caminatas de [pasos] pasos en ℤ^[dimension] desde el origen. */
    fun caminatas(dimension: Int, pasos: Int, caminantes: Int, semilla: Long, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<Caminatas> {
        if (dimension !in 1..3) return Resultado.fallo(ErrorNumerico.ParametroInvalido("dimensión", "1, 2 o 3"))
        if (pasos !in 1..100_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("pasos", "entre 1 y 10⁵"))
        if (caminantes !in 2..100_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("caminantes", "entre 2 y 10⁵"))
        if (pasos.toLong() * caminantes > 200_000_000L) return Resultado.fallo(ErrorNumerico.ParametroInvalido("pasos", "pasos × caminantes como mucho 2·10⁸"))
        ctx.reservarCeldas(3L * (pasos + 1) + 5L * dimension * (pasos + 1))
        val rng = Rng(semilla)
        val suma = DoubleArray(pasos + 1)
        val suma2 = DoubleArray(pasos + 1)
        val trayectorias = ArrayList<Array<IntArray>>()
        val finales = ArrayList<IntArray>()
        for (w in 0 until caminantes) {
            if (w % 64 == 0) ctx.punto()
            val x = IntArray(dimension)
            val guardar = w < 5 && dimension <= 2
            val tr = if (guardar) Array(pasos + 1) { IntArray(dimension) } else null
            for (k in 1..pasos) {
                val eje = if (dimension == 1) 0 else rng.siguienteInt(dimension)
                x[eje] += if (rng.siguienteDouble() < 0.5) 1 else -1
                var r2 = 0.0
                for (v in x) r2 += v.toDouble() * v
                suma[k] += r2
                suma2[k] += r2 * r2
                if (tr != null) x.copyInto(tr[k])
            }
            if (tr != null) trayectorias.add(tr)
            if (finales.size < 2000) finales.add(x.copyOf())
        }
        val r = caminantes.toDouble()
        val media = DoubleArray(pasos + 1) { suma[it] / r }
        val error = DoubleArray(pasos + 1) { val v = max(suma2[it] / r - media[it] * media[it], 0.0); sqrt(v * r / (r - 1) / r) }
        val ic = (media[pasos] - 1.959963984540054 * error[pasos]) to (media[pasos] + 1.959963984540054 * error[pasos])
        return Resultado.exito(Caminatas(dimension, pasos, caminantes, media, error, ic, trayectorias, finales), CriterioParada.MetodoDirecto, MetodoId.FIS_CAMINATA)
    }

    /** Hoshen–Kopelman: etiqueta los racimos de los sitios ocupados (uᵢ < p) y dice cuál une la fila de arriba con la de abajo. */
    private class Etiquetado(val etiquetas: IntArray, val tamanos: IntArray, val atraviesa: Int)

    private fun hoshenKopelman(u: DoubleArray, l: Int, p: Double, padre: IntArray): Etiquetado {
        val n = l * l
        val et = IntArray(n)
        var siguiente = 1
        fun raiz(a: Int): Int { var x = a; while (padre[x] != x) { padre[x] = padre[padre[x]]; x = padre[x] }; return x }
        for (k in 0 until n) {
            if (!(u[k] < p)) continue
            val i = k / l
            val j = k % l
            val arriba = if (i > 0) et[k - l] else 0
            val izq = if (j > 0) et[k - 1] else 0
            et[k] = when {
                arriba == 0 && izq == 0 -> { padre[siguiente] = siguiente; siguiente++ }
                arriba != 0 && izq == 0 -> raiz(arriba)
                arriba == 0 -> raiz(izq)
                else -> { val a = raiz(arriba); val b = raiz(izq); if (a != b) padre[max(a, b)] = minOf(a, b); minOf(a, b) }
            }
        }
        // etiquetas consecutivas 1…K
        val nueva = IntArray(siguiente)
        var k2 = 0
        val tam = ArrayList<Int>()
        for (k in 0 until n) {
            if (et[k] == 0) continue
            val r = raiz(et[k])
            if (nueva[r] == 0) { nueva[r] = ++k2; tam.add(0) }
            et[k] = nueva[r]
            tam[et[k] - 1]++
        }
        var atraviesa = 0
        val enArriba = HashSet<Int>()
        for (j in 0 until l) if (et[j] != 0) enArriba.add(et[j])
        for (j in 0 until l) { val v = et[(l - 1) * l + j]; if (v != 0 && v in enArriba) { atraviesa = v; break } }
        return Etiquetado(et, tam.toIntArray(), atraviesa)
    }

    /** ¿Atraviesa la réplica de números [u] a [p]? (solo la búsqueda del racimo, sin etiquetas consecutivas). */
    private fun atraviesa(u: DoubleArray, l: Int, p: Double, padre: IntArray): Boolean = hoshenKopelman(u, l, p, padre).atraviesa != 0

    /**
     * Percolación de sitios en una red de [l] × [l]: una muestra a [p] (con la semilla) y, si [replicas] ≥ 2, P(atravesar) en [puntos]
     * valores de p entre [pMin] y [pMax] y el umbral (la media del umbral de cada réplica, por bisección, con su error).
     */
    fun percolacion(l: Int, p: Double, replicas: Int, pMin: Double, pMax: Double, puntos: Int, semilla: Long, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<Percolacion> {
        if (l !in 2..MAX_LADO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("L", "el lado entre 2 y $MAX_LADO"))
        if (!(p in 0.0..1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("p", "entre 0 y 1"))
        if (replicas !in 1..10_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("réplicas", "entre 1 y 10⁴"))
        if (!(pMin >= 0 && pMax <= 1 && pMin < pMax)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("intervalo de p", "0 ≤ p mínimo < p máximo ≤ 1"))
        if (puntos !in 2..201) return Resultado.fallo(ErrorNumerico.ParametroInvalido("puntos", "entre 2 y 201"))
        val n = l * l
        if (replicas.toLong() * n * (puntos + 45) > MAX_TRABAJO) return Resultado.fallo(ErrorNumerico.ParametroInvalido("réplicas", "réplicas × L² demasiado grande"))
        ctx.reservarCeldas(4L * n)
        val padre = IntArray(n + 2)
        val u = DoubleArray(n)
        fun llenar(r: Long) { val g = Rng(r); for (k in 0 until n) u[k] = g.siguienteDouble() }
        llenar(semilla)
        val muestra = hoshenKopelman(u, l, p, padre)
        var pB = DoubleArray(0)
        var pA = DoubleArray(0)
        var umbral: Double? = null
        var error: Double? = null
        if (replicas >= 2) {
            pB = DoubleArray(puntos) { pMin + (pMax - pMin) * it / (puntos - 1) }
            pA = DoubleArray(puntos)
            val umbrales = DoubleArray(replicas)
            for (r in 0 until replicas) {
                ctx.punto()
                llenar(semilla + 1 + r)
                for (q in pB.indices) if (atraviesa(u, l, pB[q], padre)) pA[q] += 1.0 / replicas
                // el umbral de la réplica: el p a partir del cual atraviesa (monótono con los mismos números)
                var a = 0.0
                var b = 1.0
                repeat(40) { val m = (a + b) / 2; if (atraviesa(u, l, m, padre)) b = m else a = m }
                umbrales[r] = (a + b) / 2
            }
            val media = umbrales.average()
            umbral = media
            error = sqrt(umbrales.sumOf { (it - media) * (it - media) } / (replicas - 1) / replicas)
        }
        val avisos = ArrayList<Aviso>()
        if (replicas >= 2 && l < 32) avisos.add(Aviso(CodigoAviso.GENERAL, "con L = $l el umbral tiene un sesgo de tamaño finito apreciable (≈ L^(−3/4))"))
        return Resultado.exito(
            Percolacion(l, p, muestra.etiquetas, muestra.tamanos, muestra.atraviesa != 0, muestra.atraviesa, pB, pA, umbral, error),
            CriterioParada.MetodoDirecto, MetodoId.FIS_PERCOLACION, avisos = avisos,
        )
    }
}
