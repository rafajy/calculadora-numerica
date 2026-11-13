package es.rafael.calcnumerica.core.common

/**
 * Dimensión física: los exponentes de las 7 unidades básicas del SI (m, kg, s, A, K, mol, cd) y del byte, que en esta app es una magnitud propia
 * (información). El radián no tiene dimensión (BIPM, *Le Système international d’unités*, 9.ª ed., 2019, §2.3.3).
 */
data class Dimension(val m: Int = 0, val kg: Int = 0, val s: Int = 0, val a: Int = 0, val k: Int = 0, val mol: Int = 0, val cd: Int = 0, val b: Int = 0) {
    private fun exponentes() = intArrayOf(m, kg, s, a, k, mol, cd, b)

    val esAdimensional: Boolean get() = exponentes().all { it == 0 }

    operator fun plus(o: Dimension) = Dimension(m + o.m, kg + o.kg, s + o.s, a + o.a, k + o.k, mol + o.mol, cd + o.cd, b + o.b)
    operator fun minus(o: Dimension) = Dimension(m - o.m, kg - o.kg, s - o.s, a - o.a, k - o.k, mol - o.mol, cd - o.cd, b - o.b)
    operator fun times(n: Int) = Dimension(m * n, kg * n, s * n, a * n, k * n, mol * n, cd * n, b * n)

    /** La dimensión elevada a p/q, o `null` si algún exponente no queda entero (√(1 m) no es una unidad). */
    fun potencia(p: Int, q: Int): Dimension? {
        val e = exponentes().map { it * p }
        if (e.any { it % q != 0 }) return null
        val r = e.map { it / q }
        return Dimension(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7])
    }

    /** En unidades básicas: `kg·m²/s²`. */
    fun textoSI(): String {
        val nombres = listOf("m", "kg", "s", "A", "K", "mol", "cd", "B")
        val e = exponentes()
        fun termino(i: Int, n: Int) = nombres[i] + when (n) { 1 -> ""; 2 -> "²"; 3 -> "³"; else -> "^$n" }
        val arriba = e.indices.filter { e[it] > 0 }.joinToString("·") { termino(it, e[it]) }
        val abajo = e.indices.filter { e[it] < 0 }.map { termino(it, -e[it]) }
        return when {
            arriba.isEmpty() && abajo.isEmpty() -> ""
            abajo.isEmpty() -> arriba
            else -> (arriba.ifEmpty { "1" }) + "/" + (if (abajo.size == 1) abajo[0] else abajo.joinToString("·", "(", ")"))
        }
    }

    override fun toString() = textoSI().ifEmpty { "1" }

    companion object {
        val SIN = Dimension()
        val LONGITUD = Dimension(m = 1)
        val SUPERFICIE = Dimension(m = 2)
        val VOLUMEN = Dimension(m = 3)
        val MASA = Dimension(kg = 1)
        val TIEMPO = Dimension(s = 1)
        val CORRIENTE = Dimension(a = 1)
        val TEMPERATURA = Dimension(k = 1)
        val CANTIDAD = Dimension(mol = 1)
        val INTENSIDAD_LUMINOSA = Dimension(cd = 1)
        val INFORMACION = Dimension(b = 1)
        val VELOCIDAD = Dimension(m = 1, s = -1)
        val ACELERACION = Dimension(m = 1, s = -2)
        val FUERZA = Dimension(m = 1, kg = 1, s = -2)
        val PRESION = Dimension(m = -1, kg = 1, s = -2)
        val ENERGIA = Dimension(m = 2, kg = 1, s = -2)
        val POTENCIA = Dimension(m = 2, kg = 1, s = -3)
        val FRECUENCIA = Dimension(s = -1)
        val DENSIDAD = Dimension(m = -3, kg = 1)
        val CAUDAL = Dimension(m = 3, s = -1)
        val CONCENTRACION_MOLAR = Dimension(m = -3, mol = 1)
        val CARGA = Dimension(s = 1, a = 1)
        val TENSION = Dimension(m = 2, kg = 1, s = -3, a = -1)
        val RESISTENCIA = Dimension(m = 2, kg = 1, s = -3, a = -2)
        val CAPACIDAD = Dimension(m = -2, kg = -1, s = 4, a = 2)
        val INDUCTANCIA = Dimension(m = 2, kg = 1, s = -2, a = -2)
        val CAMPO_MAGNETICO = Dimension(kg = 1, s = -2, a = -1)
        val FLUJO_MAGNETICO = Dimension(m = 2, kg = 1, s = -2, a = -1)
        val CONDUCTANCIA = Dimension(m = -2, kg = -1, s = 3, a = 2)
    }
}

/**
 * La unidad con la que se MUESTRA una magnitud: [texto] (`km/h`) y su relación con el SI, `SI = (x + desplazamiento)·factor`. El desplazamiento
 * solo es distinto de 0 en las escalas de temperatura con el cero desplazado (°C, °F).
 */
data class UnidadMostrada(val texto: String, val factor: Double, val desplazamiento: Double = 0.0)
