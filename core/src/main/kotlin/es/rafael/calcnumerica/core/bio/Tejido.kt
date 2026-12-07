package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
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
import es.rafael.calcnumerica.core.grid.AsincronaRejilla
import es.rafael.calcnumerica.core.grid.Automatas
import es.rafael.calcnumerica.core.grid.BordeRejilla
import es.rafael.calcnumerica.core.grid.EvolucionRejilla
import es.rafael.calcnumerica.core.grid.Rejilla
import es.rafael.calcnumerica.core.grid.Vecindad
import kotlin.math.PI
import kotlin.math.exp

/**
 * Un tejido en una rejilla de [filas] × [columnas] (estado 0 vacío, 1 tipo A, 2 tipo B): en cada intento, una célula de tipo τ muere con
 * probabilidad [muerte][τ], se divide hacia una vecina libre con [division][τ] (si no hay sitio, no se divide: inhibición por contacto) o migra con
 * [migracion] (intercambio con una vecina, vacía u ocupada por el otro tipo, aceptado según la energía de adhesión J y la [temperatura]). Empieza
 * con un disco de [radioInicial] celdas en el centro, con una fracción [fraccionB] del tipo B al azar.
 */
data class ParametrosTejido(
    val filas: Int = 60,
    val columnas: Int = 60,
    val division: DoubleArray = doubleArrayOf(0.3, 0.3),
    val muerte: DoubleArray = doubleArrayOf(0.02, 0.02),
    val migracion: Double = 0.1,
    val jAA: Double = 1.0,
    val jBB: Double = 1.0,
    val jAB: Double = 1.0,
    val jMedio: Double = 1.0,
    val temperatura: Double = 1.0,
    val radioInicial: Double = 5.0,
    val fraccionB: Double = 0.0,
    val barridos: Int = 100,
    val semilla: Long = 1,
    val borde: BordeRejilla = BordeRejilla.FIJO,
)

/** Las medidas de un fotograma: [area] (células), [perimetro] (aristas entre célula y vacío o borde), compacidad 4πA/P², mezcla y grupos. */
class MedidasTejido internal constructor(val area: Int, val perimetro: Int, val compacidad: Double, val mezcla: Double?, val grupos: List<Int>)

/**
 * La simulación: la [evolucion] (fotogramas y recuentos de la 24G) y, en cada barrido, el [area], los [nacimientos] y las [muertes] acumulados
 * (N = N₀ + nacimientos − muertes), la [compacidad], el [perimetro] y el índice de [mezcla] (fracción de parejas vecinas de tipos distintos; null
 * con un solo tipo); los tamaños de los [grupos] conexos al final.
 */
class SimulacionTejido internal constructor(
    val evolucion: EvolucionRejilla,
    val area: IntArray,
    val perimetro: IntArray,
    val compacidad: DoubleArray,
    val mezcla: DoubleArray?,
    val nacimientos: IntArray,
    val muertes: IntArray,
    val grupos: List<Int>,
) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        val cols = listOf("barrido", "área", "perímetro", "compacidad", "nacimientos", "muertes") + (if (mezcla != null) listOf("mezcla") else emptyList())
        add(Salida("crecimiento (barrido, área, perímetro, compacidad, nacimientos, muertes)", Valor.Tabla(cols, area.indices.map { k ->
            val f = arrayListOf(k.toDouble(), area[k].toDouble(), perimetro[k].toDouble(), compacidad[k], nacimientos[k].toDouble(), muertes[k].toDouble())
            if (mezcla != null) f.add(mezcla[k])
            f.toDoubleArray()
        })))
        add(Salida("tamaños de los grupos", Valor.Vector(grupos.map { it.toDouble() }.toDoubleArray())))
        addAll(evolucion.salidas().drop(1))
    }
}

/**
 * **Morfogénesis en una rejilla** (fase 24H, B15) sobre las rejillas de la 24G: un autómata celular estocástico con actualización aleatoria
 * secuencial (reproducible con la semilla) de proliferación con inhibición por contacto (crecimiento de Eden, 1961), muerte y migración por
 * intercambio con una vecina (dinámica de Kawasaki) aceptada con la regla de Metropolis min(1, e^(−ΔE/T)), con E = Σ J(σᵢ, σⱼ) sobre las parejas
 * vecinas: la **adhesión diferencial** de Steinberg (Science 141, 1963) que clasifica las células, como en el modelo de Graner y Glazier (Phys.
 * Rev. Lett. 69, 1992) pero con una célula por casilla (un CPM simplificado). Ningún sitio tiene dos estados: la rejilla guarda uno por casilla.
 */
object Tejido {
    const val MAX_LADO = 400

    /** Las medidas de una rejilla (vecindad de von Neumann para el perímetro y la mezcla; de Moore para los grupos). */
    fun medidas(r: Rejilla): MedidasTejido {
        val f = r.filas
        val c = r.columnas
        var area = 0
        var perimetro = 0
        var parejas = 0
        var distintas = 0
        val cel = r.celdas
        for (i in 0 until f) for (j in 0 until c) {
            val s = cel[i * c + j].toInt()
            if (s == 0) continue
            area++
            for ((di, dj) in Vecindad.VON_NEUMANN.desplazamientos) {
                val a = i + di
                val b = j + dj
                val v = if (a < 0 || a >= f || b < 0 || b >= c) 0 else cel[a * c + b].toInt()
                if (v == 0) perimetro++ else if (di > 0 || (di == 0 && dj > 0)) { parejas++; if (v != s) distintas++ }
            }
        }
        // grupos conexos con la vecindad de Moore (la de la división: dos células en diagonal se tocan), por recorrido en anchura
        val visto = BooleanArray(cel.size)
        val grupos = ArrayList<Int>()
        val cola = IntArray(cel.size)
        for (k in cel.indices) {
            if (cel[k].toInt() == 0 || visto[k]) continue
            var cabeza = 0
            var fin = 0
            cola[fin++] = k
            visto[k] = true
            while (cabeza < fin) {
                val x = cola[cabeza++]
                val i = x / c
                val j = x % c
                for ((di, dj) in Vecindad.MOORE.desplazamientos) {
                    val a = i + di
                    val b = j + dj
                    if (a < 0 || a >= f || b < 0 || b >= c) continue
                    val y = a * c + b
                    if (!visto[y] && cel[y].toInt() != 0) { visto[y] = true; cola[fin++] = y }
                }
            }
            grupos.add(fin)
        }
        grupos.sortDescending()
        val comp = if (perimetro > 0) 4 * PI * area / (perimetro.toDouble() * perimetro) else 0.0
        return MedidasTejido(area, perimetro, comp, if (parejas > 0) distintas.toDouble() / parejas else null, grupos)
    }

    private fun validar(p: ParametrosTejido): ErrorNumerico? {
        if (p.filas !in 3..MAX_LADO || p.columnas !in 3..MAX_LADO) return ErrorNumerico.ParametroInvalido("rejilla", "entre 3 y $MAX_LADO filas y columnas")
        if (p.division.size != 2 || p.muerte.size != 2) return ErrorNumerico.ParametroInvalido("tasas", "una de división y una de muerte por tipo")
        if (!(p.migracion in 0.0..1.0)) return ErrorNumerico.ParametroInvalido("migración", "entre 0 y 1")
        for (t in 0..1) {
            if (!(p.division[t] in 0.0..1.0) || !(p.muerte[t] in 0.0..1.0)) return ErrorNumerico.ParametroInvalido("tasas", "las probabilidades van de 0 a 1")
            if (p.division[t] + p.muerte[t] + p.migracion > 1 + 1e-12) return ErrorNumerico.ParametroInvalido("tasas", "división + muerte + migración del tipo ${if (t == 0) "A" else "B"} no puede pasar de 1 (son probabilidades de un mismo intento)")
        }
        if (!(p.temperatura > 0 && p.temperatura.isFinite())) return ErrorNumerico.ParametroInvalido("temperatura", "debe ser positiva")
        if (listOf(p.jAA, p.jBB, p.jAB, p.jMedio).any { !it.isFinite() }) return ErrorNumerico.ParametroInvalido("energías J", "deben ser números finitos")
        if (!(p.fraccionB in 0.0..1.0)) return ErrorNumerico.ParametroInvalido("fracción de B", "entre 0 y 1")
        if (!(p.radioInicial >= 0.5 && p.radioInicial.isFinite())) return ErrorNumerico.ParametroInvalido("radio inicial", "al menos 0,5 (una célula)")
        if (p.barridos !in 1..Automatas.MAX_PASOS) return ErrorNumerico.ParametroInvalido("barridos", "entre 1 y ${Automatas.MAX_PASOS}")
        return null
    }

    /** La regla de un intento sobre la célula (i, j), con los contadores de nacimientos y muertes. */
    private class Regla(private val p: ParametrosTejido) : AsincronaRejilla {
        var nacimientos = 0
        var muertes = 0
        private val d = Vecindad.MOORE.desplazamientos

        private fun j(a: Int, b: Int): Double = when {
            a == 0 && b == 0 -> 0.0
            a == 0 || b == 0 -> p.jMedio
            a == b -> if (a == 1) p.jAA else p.jBB
            else -> p.jAB
        }

        /** La energía de contacto del sitio [k] si tuviera el estado [s], sin contar la pareja con el sitio [otro]. */
        private fun local(r: Rejilla, k: Int, s: Int, otro: Int): Double {
            if (s == 0) return 0.0
            val i = k / r.columnas
            val jj = k % r.columnas
            var e = 0.0
            for ((di, dj) in d) {
                val v = r.vecino(i, jj, di, dj, p.borde)
                if (v < 0 || v == otro) continue
                e += j(s, r.celdas[v].toInt())
            }
            return e
        }

        override fun actualizar(r: Rejilla, i: Int, j: Int, borde: BordeRejilla, rng: Rng) {
            val k = i * r.columnas + j
            val s = r.celdas[k].toInt()
            if (s == 0) return
            val t = s - 1
            val u = rng.siguienteDouble()
            val (di, dj) = d[rng.siguienteInt(d.size)]
            val v = r.vecino(i, j, di, dj, borde)
            when {
                u < p.muerte[t] -> { r.celdas[k] = 0; muertes++ }
                u < p.muerte[t] + p.division[t] -> if (v >= 0 && r.celdas[v].toInt() == 0) { r.celdas[v] = s.toByte(); nacimientos++ }
                u < p.muerte[t] + p.division[t] + p.migracion -> {
                    if (v < 0) return
                    val w = r.celdas[v].toInt()
                    if (w == s) return
                    val antes = local(r, k, s, v) + local(r, v, w, k)
                    val despues = local(r, k, w, v) + local(r, v, s, k)
                    val de = despues - antes
                    if (de <= 0 || rng.siguienteDouble() < exp(-de / p.temperatura)) { r.celdas[k] = w.toByte(); r.celdas[v] = s.toByte() }
                }
            }
        }
    }

    fun simular(p: ParametrosTejido, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SimulacionTejido> {
        validar(p)?.let { return Resultado.fallo(it) }
        val r = Rejilla(p.filas, p.columnas, 3)
        val rng = Rng(p.semilla xor 0x5DEECE66DL)
        val ci = (p.filas - 1) / 2.0
        val cj = (p.columnas - 1) / 2.0
        for (i in 0 until p.filas) for (j in 0 until p.columnas) {
            if ((i - ci) * (i - ci) + (j - cj) * (j - cj) <= p.radioInicial * p.radioInicial) r[i, j] = if (rng.siguienteDouble() < p.fraccionB) 2 else 1
        }
        val regla = Regla(p)
        val nac = IntArray(p.barridos + 1)
        val mue = IntArray(p.barridos + 1)
        val area = IntArray(p.barridos + 1)
        val per = IntArray(p.barridos + 1)
        val comp = DoubleArray(p.barridos + 1)
        val dosTipos = p.fraccionB > 0
        val mez = if (dosTipos) DoubleArray(p.barridos + 1) else null
        // la regla anota tras cada barrido: se envuelve para medir sin otra pasada por la rejilla
        var barrido = 0
        val celdasPorBarrido = p.filas * p.columnas
        var intentos = 0
        fun medir(rr: Rejilla, k: Int) {
            val m = medidas(rr)
            area[k] = m.area; per[k] = m.perimetro; comp[k] = m.compacidad; mez?.set(k, m.mezcla ?: 0.0)
            nac[k] = regla.nacimientos; mue[k] = regla.muertes
        }
        medir(r, 0)
        val envoltura = AsincronaRejilla { rr, i, j, borde, g ->
            regla.actualizar(rr, i, j, borde, g)
            if (++intentos == celdasPorBarrido) { intentos = 0; barrido++; medir(rr, barrido) }
        }
        val ev = when (val e = Automatas.asincrona(r, envoltura, p.barridos, p.borde, p.semilla, ctx = ctx, metodo = MetodoId.BIO_TEJIDO)) {
            is Resultado.Exito -> e.valor
            is Resultado.Fallo -> return Resultado.fallo(e.error)
        }
        val fin = ev.fotogramas.last()
        val grupos = medidas(Rejilla(p.filas, p.columnas, 3).also { fin.copyInto(it.celdas) }).grupos
        val balance = area.indices.maxOf { kotlin.math.abs(area[it] - (area[0] + nac[it] - mue[it])) }
        return Resultado.exito(
            SimulacionTejido(ev, area, per, comp, mez, nac, mue, grupos),
            CriterioParada.PasosFijos(p.barridos.toLong()), MetodoId.BIO_TEJIDO, iteraciones = p.barridos,
            comprobacion = Comprobacion("balance N = N₀ + nacimientos − muertes en cada barrido", balance == 0, balance.toDouble()),
        )
    }
}
