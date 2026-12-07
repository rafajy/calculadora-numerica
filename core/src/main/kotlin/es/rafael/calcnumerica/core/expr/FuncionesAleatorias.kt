package es.rafael.calcnumerica.core.expr

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.floor

/**
 * Números aleatorios en la calculadora (fase 19F): `rand()` uniforme en [0, 1), `rand(n)` un vector de n, `randn()` normal estándar,
 * `randn(μ, σ)`, `randi(a, b)` entero uniforme en [a, b] y `seed(k)` para fijar la semilla. Usan el generador propio [Rng] (SplitMix64, fase 14B),
 * así que con la misma semilla dan los mismos números en la JVM y en el móvil. El generador es de la sesión ([Contexto.generador]); sin `seed`
 * empieza con una semilla distinta cada vez.
 *
 * El evaluador los llama con su contexto ([llamar]); no son funciones reales compilables: en una gráfica o un método cada evaluación daría otro
 * valor, así que el compilador los rechaza con un error claro, igual que `solve`, `integral` y `deriv` en la calculadora.
 */
internal object FuncionesAleatorias {
    val NOMBRES: Set<String> = linkedSetOf("rand", "randn", "randi", "seed")

    /** Como mucho, los elementos de `rand(n)`. */
    const val MAX_ELEMENTOS = 1_000_000

    /** 2⁵³: el mayor entero que un double representa sin huecos. */
    private const val MAX_ENTERO = 9007199254740992.0

    private val ARIDAD = mapOf("rand" to (0 to 1), "randn" to (0 to 2), "randi" to (2 to 2), "seed" to (1 to 1))

    /** El mensaje de por qué no valen en una función real (gráficas, métodos de los módulos y de la calculadora). */
    fun motivoNoCompilable(nombre: String) = "«$nombre» da un número aleatorio distinto en cada evaluación: no vale en gráficas ni en métodos (úsalo en la calculadora)"

    /** Las registra en la tabla de funciones (nombre reservado, aridad y catálogo); el cuerpo de verdad es [llamar], que necesita la sesión. */
    fun anadir(m: MutableMap<String, Funcion>) {
        for ((nombre, aridad) in ARIDAD) m[nombre] = Funcion(nombre, aridad.first, aridad.second) { _, p, _ -> falla(p, motivoNoCompilable(nombre)) }
    }

    /** ¿Usa [nodo] (directamente o a través de funciones del usuario) algún número aleatorio? */
    fun usaAzar(nodo: Nodo, contexto: Contexto): Boolean {
        val visitadas = HashSet<String>()
        val pendientes = ArrayList<Nodo>()
        pendientes.add(nodo)
        while (pendientes.isNotEmpty()) {
            var hay = false
            pendientes.removeAt(pendientes.size - 1).recorrer { n ->
                if (n is Llamada) {
                    if (n.nombre in NOMBRES) hay = true
                    contexto.funcion(n.nombre)?.let { f -> if (visitadas.add(f.nombre)) pendientes.add(f.cuerpo) }
                }
                if (n is Identificador) {
                    (contexto.variable(n.nombre) as? Contexto.Viva)?.let { v -> if (visitadas.add(n.nombre)) pendientes.add(v.nodo) }
                }
            }
            if (hay) return true
        }
        return false
    }

    fun llamar(nombre: String, args: List<Valor>, pos: Int, contexto: Contexto): Valor = when (nombre) {
        "rand" -> if (args.isEmpty()) Valor.Escalar(contexto.generador().siguienteDouble()) else {
            val n = entero(nombre, "n", args[0], pos)
            if (n < 1 || n > MAX_ELEMENTOS) falla(pos, "«rand(n)»: n debe ser un entero entre 1 y $MAX_ELEMENTOS")
            val g = contexto.generador()
            Valor.Vector(DoubleArray(n.toInt()) { g.siguienteDouble() })
        }
        "randn" -> when (args.size) {
            0 -> Valor.Escalar(contexto.generador().siguienteNormal())
            2 -> {
                val mu = real(nombre, "μ", args[0], pos)
                val sigma = real(nombre, "σ", args[1], pos)
                if (sigma < 0) falla(pos, "«randn»: la desviación σ debe ser ≥ 0")
                Valor.Escalar(Mat.finito(mu + sigma * contexto.generador().siguienteNormal(), pos))
            }
            else -> falla(pos, "«randn» se escribe randn() (normal estándar) o randn(μ, σ)")
        }
        "randi" -> {
            val a = entero(nombre, "a", args[0], pos)
            val b = entero(nombre, "b", args[1], pos)
            if (a > b) falla(pos, "«randi(a, b)» necesita a ≤ b")
            Valor.Escalar(contexto.generador().siguienteEntre(a, b).toDouble())
        }
        "seed" -> {
            val k = entero(nombre, "la semilla", args[0], pos)
            contexto.sembrar(k)
            Valor.Escalar(k.toDouble())
        }
        else -> throw IllegalArgumentException(nombre)
    }

    private fun real(nombre: String, que: String, v: Valor, pos: Int): Double =
        (v as? Valor.Escalar)?.valor ?: falla(pos, "«$nombre»: $que debe ser un número real, no ${Tipos.nombre(v)}")

    private fun entero(nombre: String, que: String, v: Valor, pos: Int): Long {
        val x = real(nombre, que, v, pos)
        if (x != floor(x)) falla(pos, "«$nombre»: $que debe ser un número entero")
        if (abs(x) > MAX_ENTERO) falla(pos, "«$nombre»: $que debe estar entre −2⁵³ y 2⁵³")
        return x.toLong()
    }
}
