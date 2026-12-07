package es.rafael.calcnumerica.core.grid

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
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

/** Qué hay fuera de la rejilla: nada (FIJO: las celdas del borde tienen menos vecinas) o la rejilla repetida (PERIODICO, un toro). */
enum class BordeRejilla { FIJO, PERIODICO }

/** La vecindad: las 8 celdas de alrededor (Moore) o las 4 de los lados (von Neumann). */
enum class Vecindad(val desplazamientos: List<Pair<Int, Int>>) {
    MOORE(listOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1)),
    VON_NEUMANN(listOf(-1 to 0, 0 to -1, 0 to 1, 1 to 0)),
}

/**
 * Una rejilla de [filas] × [columnas] celdas, cada una en uno de [estados] estados (0…estados − 1), guardada en un `ByteArray` por filas: una
 * celda tiene un solo estado por construcción, y [set] rechaza los que no existen.
 */
class Rejilla(val filas: Int, val columnas: Int, val estados: Int) {
    init {
        require(filas in 1..Automatas.MAX_LADO && columnas in 1..Automatas.MAX_LADO) { "la rejilla debe tener entre 1 y ${Automatas.MAX_LADO} filas y columnas" }
        require(estados in 2..127) { "entre 2 y 127 estados" }
    }

    val celdas = ByteArray(filas * columnas)

    operator fun get(i: Int, j: Int): Int = celdas[i * columnas + j].toInt()

    operator fun set(i: Int, j: Int, v: Int) {
        require(v in 0 until estados) { "el estado $v no existe (0…${estados - 1})" }
        celdas[i * columnas + j] = v.toByte()
    }

    /** El índice de la celda vecina (i + di, j + dj), o −1 si cae fuera con el borde fijo. */
    fun vecino(i: Int, j: Int, di: Int, dj: Int, borde: BordeRejilla): Int {
        var a = i + di
        var b = j + dj
        if (a < 0 || a >= filas || b < 0 || b >= columnas) {
            if (borde == BordeRejilla.FIJO) return -1
            a = Math.floorMod(a, filas)
            b = Math.floorMod(b, columnas)
        }
        return a * columnas + b
    }

    fun recuentos(): IntArray = IntArray(estados).also { r -> for (c in celdas) r[c.toInt()]++ }

    fun copia(): Rejilla = Rejilla(filas, columnas, estados).also { celdas.copyInto(it.celdas) }
}

/** Una regla síncrona: el nuevo estado de una celda a partir del suyo y del número de vecinas en cada estado (`vecinos[s]`). */
fun interface SincronaRejilla {
    fun nuevo(estado: Int, vecinos: IntArray, i: Int, j: Int): Int
}

/** Una regla de actualización aleatoria: cambia la celda (i, j) elegida al azar (y, si quiere, sus vecinas) en la propia rejilla. */
fun interface AsincronaRejilla {
    fun actualizar(r: Rejilla, i: Int, j: Int, borde: BordeRejilla, rng: Rng)
}

/** Una regla B/S de tipo «vida»: nace una celda muerta con un número de vecinas vivas en [nacer] y sobrevive una viva con uno en [sobrevivir]. */
class ReglaVida(val nacer: Set<Int>, val sobrevivir: Set<Int>) : SincronaRejilla {
    override fun nuevo(estado: Int, vecinos: IntArray, i: Int, j: Int): Int = if (estado == 1) (if (vecinos[1] in sobrevivir) 1 else 0) else (if (vecinos[1] in nacer) 1 else 0)
    override fun toString() = "B${nacer.sorted().joinToString("")}/S${sobrevivir.sorted().joinToString("")}"
}

/**
 * La evolución: los [fotogramas] guardados (como mucho los pedidos, en los [pasos] indicados) y los [recuentos] por estado de TODOS los pasos
 * (0…n). Salidas: la tabla de recuentos (paso, estado 0, estado 1…) y el último fotograma como matriz.
 */
class EvolucionRejilla internal constructor(
    val filas: Int,
    val columnas: Int,
    val estados: Int,
    val fotogramas: List<ByteArray>,
    val pasos: IntArray,
    val recuentos: Array<IntArray>,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("recuentos (paso, estado 0, estado 1…)", Valor.Tabla(listOf("paso") + (0 until estados).map { "estado $it" }, recuentos.indices.map { k -> DoubleArray(estados + 1) { c -> if (c == 0) k.toDouble() else recuentos[k][c - 1].toDouble() } })),
        Salida("último fotograma", fotogramas.last().let { f -> Valor.Matriz(filas, columnas, DoubleArray(f.size) { f[it].toDouble() }) }),
    )
}

/**
 * **Rejillas discretas** (fase 24G, T7): autómatas celulares síncronos (doble búfer y recuentos de vecinas reutilizados: ninguna asignación por
 * paso salvo los fotogramas que se guardan) y actualización aleatoria secuencial con semilla (en cada barrido, filas × columnas celdas elegidas
 * al azar con reemplazo). Bordes fijos o periódicos, vecindad de Moore o de von Neumann, reglas B/S de tipo «vida» (Gardner, Sci. Am. 223, 1970;
 * Wolfram, *A New Kind of Science*, 2002). Lo usan la morfogénesis (24H) y, más adelante, Ising, percolación y reacción-difusión.
 */
object Automatas {
    const val MAX_LADO = 1000
    const val MAX_PASOS = 1_000_000
    const val MAX_BYTES_FOTOGRAMAS = 40_000_000L

    /** Lee «B3/S23» (o «S23/B3», sin distinguir mayúsculas); null si no es una regla con cifras 0…8. */
    fun leerRegla(texto: String): ReglaVida? {
        val partes = texto.trim().uppercase().split('/')
        if (partes.size != 2) return null
        var nacer: Set<Int>? = null
        var sobrevivir: Set<Int>? = null
        for (p in partes) {
            if (p.isEmpty()) return null
            val cifras = p.substring(1)
            if (!cifras.all { it in '0'..'8' }) return null
            val conjunto = cifras.map { it - '0' }.toSet()
            when (p[0]) {
                'B' -> if (nacer == null) nacer = conjunto else return null
                'S' -> if (sobrevivir == null) sobrevivir = conjunto else return null
                else -> return null
            }
        }
        return ReglaVida(nacer ?: return null, sobrevivir ?: return null)
    }

    /** Una rejilla aleatoria: cada celda en el estado s con probabilidad [probabilidades][s] (normalizadas). */
    fun aleatoria(filas: Int, columnas: Int, probabilidades: DoubleArray, rng: Rng): Rejilla {
        val r = Rejilla(filas, columnas, probabilidades.size)
        val total = probabilidades.sum()
        require(total > 0 && probabilidades.all { it >= 0 }) { "probabilidades no válidas" }
        for (k in r.celdas.indices) {
            var u = rng.siguienteDouble() * total
            var s = 0
            while (s < probabilidades.size - 1 && u >= probabilidades[s]) { u -= probabilidades[s]; s++ }
            r.celdas[k] = s.toByte()
        }
        return r
    }

    /** Qué pasos se guardan como fotograma: el 0, el último y hasta [maximo] − 2 intermedios equiespaciados. */
    private fun guardados(n: Int, maximo: Int): IntArray =
        if (n + 1 <= maximo) IntArray(n + 1) { it } else IntArray(maximo) { ((it.toLong() * n) / (maximo - 1)).toInt() }.distinct().toIntArray()

    private fun validar(r: Rejilla, pasos: Int, maxFotogramas: Int): ErrorNumerico? {
        if (pasos !in 0..MAX_PASOS) return ErrorNumerico.ParametroInvalido("pasos", "entre 0 y $MAX_PASOS")
        if (maxFotogramas !in 2..10_000) return ErrorNumerico.ParametroInvalido("fotogramas", "entre 2 y 10000")
        if (minOf(pasos + 1, maxFotogramas).toLong() * r.celdas.size > MAX_BYTES_FOTOGRAMAS) return ErrorNumerico.ParametroInvalido("fotogramas", "demasiados para el tamaño de la rejilla: reduzca la rejilla o los fotogramas")
        return null
    }

    /** El juego de la vida (o cualquier regla B/S) en una rejilla de 2 estados. */
    fun vida(inicial: Rejilla, regla: ReglaVida, pasos: Int, borde: BordeRejilla, vecindad: Vecindad, maxFotogramas: Int = 201, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EvolucionRejilla> {
        if (inicial.estados != 2) return Resultado.fallo(ErrorNumerico.ParametroInvalido("estados", "una regla B/S necesita una rejilla de 2 estados (muerta, viva)"))
        if (vecindad == Vecindad.VON_NEUMANN && (regla.nacer + regla.sobrevivir).any { it > 4 }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("regla", "con la vecindad de von Neumann hay como mucho 4 vecinas"))
        return sincrona(inicial, 2, regla, pasos, borde, vecindad, maxFotogramas, ctx)
    }

    /** Un autómata síncrono cualquiera: todas las celdas cambian a la vez según [regla]. */
    fun sincrona(inicial: Rejilla, estados: Int, regla: SincronaRejilla, pasos: Int, borde: BordeRejilla, vecindad: Vecindad, maxFotogramas: Int = 201, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<EvolucionRejilla> {
        validar(inicial, pasos, maxFotogramas)?.let { return Resultado.fallo(it) }
        if (estados != inicial.estados) return Resultado.fallo(ErrorNumerico.ParametroInvalido("estados", "la rejilla tiene ${inicial.estados} estados, no $estados"))
        val f = inicial.filas
        val c = inicial.columnas
        var a = inicial.celdas.copyOf()
        var b = ByteArray(a.size)
        val vec = IntArray(estados)
        // los índices de las vecinas de cada celda, calculados una vez (−1 fuera)
        val d = vecindad.desplazamientos
        val vecinas = IntArray(a.size * d.size) { k -> val celda = k / d.size; val (di, dj) = d[k % d.size]; inicial.vecino(celda / c, celda % c, di, dj, borde) }
        val guardar = guardados(pasos, maxFotogramas)
        val fotos = ArrayList<ByteArray>(guardar.size)
        val recuentos = Array(pasos + 1) { IntArray(estados) }
        var siguiente = 0
        fun anotar(paso: Int, celdas: ByteArray) {
            val rc = recuentos[paso]
            for (x in celdas) rc[x.toInt()]++
            if (siguiente < guardar.size && guardar[siguiente] == paso) { fotos.add(celdas.copyOf()); siguiente++ }
        }
        anotar(0, a)
        for (p in 1..pasos) {
            if (p and 15 == 0) { ctx.punto(); ctx.progreso(p.toDouble() / pasos, null) }
            for (k in a.indices) {
                vec.fill(0)
                val base = k * d.size
                for (m in d.indices) { val v = vecinas[base + m]; if (v >= 0) vec[a[v].toInt()]++ }
                val nuevo = regla.nuevo(a[k].toInt(), vec, k / c, k % c)
                if (nuevo !in 0 until estados) return Resultado.fallo(ErrorNumerico.RupturaMetodo("la regla dio el estado $nuevo, que no existe (0…${estados - 1})"))
                b[k] = nuevo.toByte()
            }
            val t = a; a = b; b = t
            anotar(p, a)
        }
        return Resultado.exito(EvolucionRejilla(f, c, estados, fotos, guardar, recuentos), CriterioParada.PasosFijos(pasos.toLong()), MetodoId.REJILLA_AUTOMATA, iteraciones = pasos)
    }

    /** Actualización aleatoria secuencial: en cada uno de los [barridos], filas × columnas celdas al azar (con reemplazo) aplican [regla]. */
    fun asincrona(inicial: Rejilla, regla: AsincronaRejilla, barridos: Int, borde: BordeRejilla, semilla: Long, maxFotogramas: Int = 201, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados), metodo: MetodoId = MetodoId.REJILLA_AUTOMATA): Resultado<EvolucionRejilla> {
        validar(inicial, barridos, maxFotogramas)?.let { return Resultado.fallo(it) }
        val r = inicial.copia()
        val rng = Rng(semilla)
        val n = r.celdas.size
        val guardar = guardados(barridos, maxFotogramas)
        val fotos = ArrayList<ByteArray>(guardar.size)
        val recuentos = Array(barridos + 1) { IntArray(r.estados) }
        var siguiente = 0
        fun anotar(paso: Int) {
            val rc = recuentos[paso]
            for (x in r.celdas) {
                val v = x.toInt()
                if (v !in 0 until r.estados) throw IllegalStateException("estado $v fuera de 0…${r.estados - 1}")
                rc[v]++
            }
            if (siguiente < guardar.size && guardar[siguiente] == paso) { fotos.add(r.celdas.copyOf()); siguiente++ }
        }
        anotar(0)
        for (p in 1..barridos) {
            ctx.punto()
            ctx.progreso(p.toDouble() / barridos, null)
            repeat(n) {
                val k = rng.siguienteInt(n)
                regla.actualizar(r, k / r.columnas, k % r.columnas, borde, rng)
            }
            anotar(p)
        }
        return Resultado.exito(EvolucionRejilla(r.filas, r.columnas, r.estados, fotos, guardar, recuentos), CriterioParada.PasosFijos(barridos.toLong()), metodo, iteraciones = barridos)
    }
}
