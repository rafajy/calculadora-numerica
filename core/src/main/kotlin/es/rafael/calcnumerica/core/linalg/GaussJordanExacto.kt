package es.rafael.calcnumerica.core.linalg

import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.InterrupcionCalculo

/** Una operación elemental de filas (índices desde 0; la app los muestra desde 1). */
sealed interface OperacionElemental {
    fun aplicar(m: MatrizRacional): MatrizRacional

    /** Fᵢ ↔ Fⱼ. */
    data class Intercambio(val i: Int, val j: Int) : OperacionElemental {
        override fun aplicar(m: MatrizRacional) = MatrizRacional(m.filas, m.columnas) { f, c -> m[if (f == i) j else if (f == j) i else f, c] }
    }

    /** Fᵢ ← k·Fᵢ. */
    data class Escalar(val i: Int, val k: Racional) : OperacionElemental {
        override fun aplicar(m: MatrizRacional) = MatrizRacional(m.filas, m.columnas) { f, c -> if (f == i) k * m[f, c] else m[f, c] }
    }

    /** Fᵢ ← Fᵢ − k·Fⱼ. */
    data class Combinar(val i: Int, val j: Int, val k: Racional) : OperacionElemental {
        override fun aplicar(m: MatrizRacional) = MatrizRacional(m.filas, m.columnas) { f, c -> if (f == i) m[f, c] - k * m[j, c] else m[f, c] }
    }
}

/** Un paso: la operación y la matriz que deja. */
class PasoGauss(val operacion: OperacionElemental, val matriz: MatrizRacional)

/** La forma escalonada reducida, sus pasos (vacíos si no se anotaron), las columnas pivote y el rango. */
class Reduccion(val original: MatrizRacional, val escalonada: MatrizRacional, val pasos: List<PasoGauss>, val pivotes: List<Int>, val rango: Int)

/** Rango, núcleo (base) e imagen (las columnas pivote de A) exactos. */
class Espacios(val reduccion: Reduccion, val nucleo: List<List<Racional>>, val imagen: List<List<Racional>>) {
    val rango: Int get() = reduccion.rango
}

enum class TipoSistema { COMPATIBLE_DETERMINADO, COMPATIBLE_INDETERMINADO, INCOMPATIBLE }

/** La solución general x = particular + Σ tₖ·parametros[k], con las variables [libres] como parámetros (sin solución si es incompatible). */
class SolucionGeneral(val tipo: TipoSistema, val particular: List<Racional>?, val parametros: List<List<Racional>>, val libres: List<Int>, val reduccion: Reduccion)

/**
 * Gauss–Jordan en aritmética racional exacta (fase 21H; Strang, *Introduction to Linear Algebra*, cap. 1–3; Lay, *Linear Algebra and Its
 * Applications*, cap. 1 y 4). Sin tolerancias: un pivote es 0 o no lo es, así que el rango y la clasificación del sistema son exactos.
 *
 * Por cada columna, el pivote es la fila (de las que quedan) cuyo coeficiente se escribe con menos cifras (los pasos se leen mejor: un 1 antes
 * que un 7/3), sin intercambiar si la actual ya es la mejor; se divide su fila y se anulan las demás. Por pivote hay a lo sumo un intercambio,
 * un escalado y m − 1 combinaciones. Si un coeficiente pasa de [Racional.MAX_DIGITOS] cifras se para con [ErrorNumerico.MemoriaInsuficiente].
 */
object GaussJordanExacto {
    /** Con pasos, hasta 8×8 (más no se puede seguir); sin ellos, hasta 20×20. */
    const val MAX_CON_PASOS = 8
    const val MAX_SIN_PASOS = 20

    private fun vigilar(m: MatrizRacional) {
        for (x in m.celdas()) if (x.bits > Racional.MAX_BITS) {
            throw InterrupcionCalculo(ErrorNumerico.MemoriaInsuficiente("un coeficiente pasa de ${Racional.MAX_DIGITOS} cifras: el cálculo exacto se detiene"))
        }
    }

    fun reducir(a: MatrizRacional, ctx: ContextoCalculo, anotar: Boolean = true, columnasPivote: Int = a.columnas): Reduccion {
        vigilar(a)
        var m = a
        val pasos = ArrayList<PasoGauss>()
        val pivotes = ArrayList<Int>()
        var fila = 0
        fun hacer(op: OperacionElemental) {
            ctx.punto()
            m = op.aplicar(m)
            vigilar(m)
            if (anotar) pasos.add(PasoGauss(op, m))
        }
        for (c in 0 until columnasPivote) {
            if (fila == m.filas) break
            val candidatas = (fila until m.filas).filter { !m[it, c].esCero }
            if (candidatas.isEmpty()) continue
            val mejor = candidatas.minByOrNull { m[it, c].bits * 2 + (if (it == fila) 0 else 1) }!!
            if (mejor != fila) hacer(OperacionElemental.Intercambio(fila, mejor))
            val piv = m[fila, c]
            if (piv != Racional.UNO) hacer(OperacionElemental.Escalar(fila, Racional.UNO / piv))
            for (i in 0 until m.filas) if (i != fila && !m[i, c].esCero) hacer(OperacionElemental.Combinar(i, fila, m[i, c]))
            pivotes.add(c)
            fila++
        }
        return Reduccion(a, m, pasos, pivotes, pivotes.size)
    }

    /** La inversa exacta reduciendo [A | I], o `null` si A es singular (o no es cuadrada). */
    fun inversa(a: MatrizRacional, ctx: ContextoCalculo, anotar: Boolean = false): MatrizRacional? = inversaConPasos(a, ctx, anotar)?.second

    fun inversaConPasos(a: MatrizRacional, ctx: ContextoCalculo, anotar: Boolean): Pair<Reduccion, MatrizRacional?>? {
        if (a.filas != a.columnas) return null
        val r = reducir(a.ampliada(MatrizRacional.identidad(a.filas)), ctx, anotar, columnasPivote = a.columnas)
        val inv = if (r.rango == a.filas) r.escalonada.columnasDe(a.columnas, 2 * a.columnas) else null
        return r to inv
    }

    private fun nucleoDe(r: MatrizRacional, pivotes: List<Int>, n: Int): Pair<List<List<Racional>>, List<Int>> {
        val libres = (0 until n).filter { it !in pivotes }
        val base = libres.map { f ->
            val v = MutableList(n) { Racional.CERO }
            v[f] = Racional.UNO
            for ((k, p) in pivotes.withIndex()) v[p] = -r[k, f]
            v.toList()
        }
        return base to libres
    }

    fun espacios(a: MatrizRacional, ctx: ContextoCalculo, anotar: Boolean = true): Espacios {
        val r = reducir(a, ctx, anotar)
        val (nucleo, _) = nucleoDe(r.escalonada, r.pivotes, a.columnas)
        val imagen = r.pivotes.map { c -> List(a.filas) { a[it, c] } }
        return Espacios(r, nucleo, imagen)
    }

    /** Ax = b: reduce [A | b]; un pivote en la columna de b es incompatible; si no, la solución con las variables libres como parámetros. */
    fun resolver(a: MatrizRacional, b: List<Racional>, ctx: ContextoCalculo, anotar: Boolean = true): SolucionGeneral {
        require(b.size == a.filas) { "b debe tener ${a.filas} elementos" }
        val n = a.columnas
        val r = reducir(a.ampliada(MatrizRacional.columna(b)), ctx, anotar)
        if (n in r.pivotes) return SolucionGeneral(TipoSistema.INCOMPATIBLE, null, emptyList(), emptyList(), r)
        val (base, libres) = nucleoDe(r.escalonada, r.pivotes, n)
        val x = MutableList(n) { Racional.CERO }
        for ((k, p) in r.pivotes.withIndex()) x[p] = r.escalonada[k, n]
        val tipo = if (libres.isEmpty()) TipoSistema.COMPATIBLE_DETERMINADO else TipoSistema.COMPATIBLE_INDETERMINADO
        return SolucionGeneral(tipo, x, base, libres, r)
    }
}
