package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.linalg.Vectores
import kotlin.math.floor

/**
 * Funciones de vectores y datos de la calculadora (fase 19E): `dot`, `cross`, `norm(v)` y `norm(v, p)` con p = 1, 2 o `inf`, `angle` (en el modo de
 * ángulo actual), `proj`, `linspace`, `cumsum`, `diff` y `trapz(y)` o `trapz(x, y)`. Los algoritmos (producto escalar y sumas compensadas, norma sin
 * desbordamiento, ángulo de Kahan) están en [Vectores]. Un vector es un `Valor.Vector` o una matriz de una fila o de una columna. No son funciones
 * reales compilables (no valen en gráficos ni en métodos).
 */
internal object FuncionesVectores {
    val NOMBRES: Set<String> = linkedSetOf("dot", "cross", "norm", "angle", "proj", "linspace", "cumsum", "diff", "trapz", "range", "map", "filter")

    /** Fase 25A: como mucho tantos elementos en un rango. */
    const val MAX_RANGO = 100_000

    /** Exceso relativo (frente al largo) por debajo del cual el último paso llega al final: 8ε, como en las abscisas de la 19C. */
    private const val TOLERANCIA_PASO = 8 * 2.220446049250313e-16

    /** Como mucho, los puntos de `linspace`. */
    const val MAX_PUNTOS = 1_000_000

    fun anadir(m: MutableMap<String, Funcion>) {
        m["dot"] = Funcion("dot", 2, 2) { a, p, _ ->
            val (u, v) = pareja("dot", a, p)
            Valor.Escalar(Mat.finito(Vectores.productoEscalar(u, v), p))
        }
        m["cross"] = Funcion("cross", 2, 2) { a, p, _ ->
            val u = vector("cross", a[0], p)
            val v = vector("cross", a[1], p)
            if (u.size != 3 || v.size != 3) falla(p, "«cross» necesita dos vectores de 3 componentes (tienen ${u.size} y ${v.size})")
            resultado(Vectores.productoVectorial(u, v), p)
        }
        m["norm"] = Funcion("norm", 1, 2) { a, p, _ ->
            val tipo = if (a.size == 2) {
                when ((a[1] as? Valor.Escalar)?.valor) {
                    1.0 -> 1.0
                    2.0 -> 2.0
                    else -> falla(p, "«norm»: el segundo argumento es la norma p: 1, 2 o inf (máx|vᵢ|)")
                }
            } else 2.0
            Valor.Escalar(norma(a[0], tipo, p))
        }
        m["angle"] = Funcion("angle", 2, 2) { a, p, aj ->
            val (u, v) = pareja("angle", a, p)
            if (u.all { it == 0.0 } || v.all { it == 0.0 }) falla(p, "«angle»: el vector nulo no tiene dirección")
            angulo(Vectores.angulo(u, v), aj)
        }
        m["proj"] = Funcion("proj", 2, 2) { a, p, _ ->
            val (u, v) = pareja("proj", a, p)
            if (v.all { it == 0.0 }) falla(p, "«proj»: no se puede proyectar sobre el vector nulo")
            resultado(Vectores.proyeccion(u, v), p)
        }
        m["linspace"] = Funcion("linspace", 3, 3) { a, p, _ ->
            val ini = numero("linspace", "a", a[0], p)
            val fin = numero("linspace", "b", a[1], p)
            val n = numero("linspace", "n", a[2], p)
            if (n != floor(n)) falla(p, "«linspace»: el número de puntos n debe ser un entero")
            if (n < 2) falla(p, "«linspace» necesita al menos 2 puntos (los dos extremos)")
            if (n > MAX_PUNTOS) falla(p, "«linspace»: como mucho $MAX_PUNTOS puntos")
            resultado(Vectores.linspace(ini, fin, n.toInt()), p)
        }
        // fase 25A: range(a, b[, h]) = a:b o a:h:b, con las abscisas exactas de la 19C (a + k·h en decimal, redondeado una vez)
        m["range"] = Funcion("range", 2, 3) { a, p, _ ->
            val ini = numero("range", "el inicio", a[0], p)
            val fin = numero("range", "el final", a[1], p)
            val h = if (a.size == 3) numero("range", "el paso", a[2], p) else 1.0
            resultado(rango(ini, fin, h, p), p)
        }
        // fase 25A: map(expr, k, v) y filter(cond, k, v) los evalúa el Evaluador (el 2.º argumento es el NOMBRE del índice)
        for (n in listOf("map", "filter")) m[n] = Funcion(n, 3, 3) { _, p, _ -> falla(p, "«$n»: el 2.º argumento es el NOMBRE del elemento, como en $n(k^2, k, [1, 2, 3])") }
        m["cumsum"] = Funcion("cumsum", 1, 1) { a, p, _ -> resultado(Vectores.sumaAcumulada(vector("cumsum", a[0], p)), p) }
        m["diff"] = Funcion("diff", 1, 1) { a, p, _ ->
            val v = vector("diff", a[0], p)
            if (v.size < 2) falla(p, "«diff» necesita al menos 2 elementos")
            resultado(Vectores.diferencias(v), p)
        }
        m["trapz"] = Funcion("trapz", 1, 2) { a, p, _ ->
            val y = vector("trapz", a.last(), p)
            val x = if (a.size == 2) vector("trapz", a[0], p) else null
            if (x != null && x.size != y.size) falla(p, "«trapz»: x e y deben tener la misma longitud (${x.size} y ${y.size})")
            if (y.size < 2) falla(p, "«trapz» necesita al menos 2 puntos")
            Valor.Escalar(Mat.finito(Vectores.trapecio(x, y), p))
        }
    }

    /** ‖v‖ₚ con p = 1, 2 o ∞ (el evaluador pasa ∞ cuando el segundo argumento es `inf`). */
    fun norma(v: Valor, tipo: Double, p: Int): Double {
        if (v is Valor.Matriz && v.filas > 1 && v.columnas > 1) falla(p, "«norm» es la norma de un vector; para una matriz, matnorm(A)")
        val x = vector("norm", v, p)
        val r = when (tipo) {
            1.0 -> Vectores.norma1(x)
            2.0 -> Vectores.norma2(x)
            else -> Vectores.normaInfinito(x)
        }
        return Mat.finito(r, p)
    }

    private fun angulo(a: Vectores.Angulo, aj: Ajustes): Valor {
        val exacto: Exacto? = when (a.mediosDePi) {
            0 -> Exacto.CERO
            1 -> Exacto.MultiploDePi(1, 2)
            2 -> Exacto.MultiploDePi(1, 1)
            else -> null
        }
        if (aj.modoAngulo == ModoAngulo.RADIANES) return Valor.Escalar(a.radianes, exacto)
        val grados = ExactoOps.aGrados(exacto)
        return if (grados != null) Valor.Escalar(ExactoOps.valor(grados), grados) else Valor.Escalar(a.radianes * GRADOS_POR_RADIAN)
    }

    /** Las abscisas de un rango: de [ini] hacia [fin] con paso [h]; el final entra si b − a es múltiplo de h (en decimal, salvo 8ε). */
    fun rango(ini: Double, fin: Double, h: Double, p: Int): DoubleArray {
        if (!ini.isFinite() || !fin.isFinite() || !h.isFinite()) falla(p, "«range»: el inicio, el final y el paso deben ser finitos")
        if (h == 0.0) falla(p, "«range»: el paso no puede ser 0")
        if (ini == fin) return doubleArrayOf(ini)
        if ((h > 0) != (fin > ini)) falla(p, "«range»: el paso debe ir del inicio hacia el final (${if (fin > ini) "positivo" else "negativo"})")
        val da = java.math.BigDecimal(ini.toString())
        val db = java.math.BigDecimal(fin.toString())
        val dh = java.math.BigDecimal(h.toString())
        val largo = db.subtract(da)
        var pasos = largo.divideToIntegralValue(dh)
        var llega = largo.compareTo(dh.multiply(pasos)) == 0
        if (!llega) {
            val siguiente = pasos.add(java.math.BigDecimal.ONE)
            if (dh.multiply(siguiente).subtract(largo).abs() <= largo.abs().multiply(java.math.BigDecimal(TOLERANCIA_PASO))) { pasos = siguiente; llega = true }
        }
        if (pasos >= java.math.BigDecimal(MAX_RANGO)) falla(p, "un rango tiene como mucho $MAX_RANGO elementos")
        val n = pasos.toInt() + 1
        return DoubleArray(n) { k -> if (llega && k == n - 1) fin else da.add(dh.multiply(java.math.BigDecimal(k))).toDouble() }
    }

    private fun resultado(x: DoubleArray, p: Int): Valor = Valor.Vector(DoubleArray(x.size) { Mat.finito(x[it], p) })

    private fun pareja(nombre: String, a: List<Valor>, p: Int): Pair<DoubleArray, DoubleArray> {
        val u = vector(nombre, a[0], p)
        val v = vector(nombre, a[1], p)
        if (u.size != v.size) falla(p, "«$nombre»: los vectores deben tener la misma longitud (${u.size} y ${v.size})")
        return u to v
    }

    private fun numero(nombre: String, que: String, v: Valor, p: Int): Double =
        (v as? Valor.Escalar)?.valor ?: falla(p, "«$nombre»: $que debe ser un número real, no ${Tipos.nombre(v)}")

    /** Un vector, o una matriz de una fila o de una columna. */
    private fun vector(nombre: String, v: Valor, p: Int): DoubleArray = when {
        v is Valor.Vector -> v.aArray()
        v is Valor.Matriz && (v.filas == 1 || v.columnas == 1) -> v.aArray()
        v is Valor.Matriz -> falla(p, "«$nombre» espera un vector, no una matriz ${v.filas}×${v.columnas}")
        v is Valor.Complejo || v is Valor.VectorComplejo -> falla(p, "«$nombre» no admite números complejos")
        else -> falla(p, "«$nombre» espera un vector, no ${Tipos.nombre(v)}")
    }
}
