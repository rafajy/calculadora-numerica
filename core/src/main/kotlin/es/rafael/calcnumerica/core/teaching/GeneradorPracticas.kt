package es.rafael.calcnumerica.core.teaching

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.plataforma.textoDouble
import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.deriv.Derivacion
import es.rafael.calcnumerica.core.deriv.Esquema
import es.rafael.calcnumerica.core.deriv.ParametrosDerivada
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.interp.SplineNatural
import es.rafael.calcnumerica.core.linalg.Jacobi
import es.rafael.calcnumerica.core.linalg.JacobiSimetrica
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.OpcionesIterativas
import es.rafael.calcnumerica.core.linalg.SistemasLineales
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.ParserSistema
import es.rafael.calcnumerica.core.opt.BrentMin
import es.rafael.calcnumerica.core.opt.ParametrosMinimo
import es.rafael.calcnumerica.core.opt.SeccionAurea
import es.rafael.calcnumerica.core.quad.Compuestas
import es.rafael.calcnumerica.core.roots.Biseccion
import es.rafael.calcnumerica.core.roots.Brent
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.roots.Newton
import es.rafael.calcnumerica.core.roots.ParametrosRaiz
import es.rafael.calcnumerica.core.expr.Contexto
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/** El motor no pudo resolver un ejercicio generado (no debería ocurrir: los datos se eligen para que el problema esté bien planteado). */
class EjercicioSinSolucion(mensaje: String) : IllegalStateException(mensaje)

/**
 * **Generador de prácticas** (SPEC §15): ejercicios de los temas pedidos con datos elegidos por una semilla ([Rng], SplitMix64) y la dificultad.
 * Los datos son enteros o racionales sencillos, de modo que el enunciado es idéntico en cualquier plataforma; las soluciones las calcula el
 * propio motor (los mismos métodos que los módulos), y las pistas citan valores intermedios del cálculo (redondeados a 6 cifras).
 *
 * Cada ejercicio usa su propio generador derivado de la semilla y de su posición, así que cambiar el número de ejercicios no cambia los primeros.
 */
object GeneradorPracticas {
    const val MAX_EJERCICIOS = 20

    fun generar(semilla: Long, dificultad: Dificultad, temas: List<Tema>, ejercicios: Int): Practica {
        require(temas.isNotEmpty()) { "elige al menos un tema" }
        require(ejercicios in 1..MAX_EJERCICIOS) { "entre 1 y $MAX_EJERCICIOS ejercicios" }
        val orden = temas.distinct().sortedBy { it.ordinal }
        // los temas se reparten por turno, empezando por uno que elige la semilla
        val inicio = Rng(semilla).siguienteInt(orden.size)
        val lista = List(ejercicios) { i ->
            val rng = Rng(semilla * 1_000_003L + i * 7_919L + 17L)
            generarUno(orden[(inicio + i) % orden.size], dificultad, rng)
        }
        return Practica(semilla, dificultad, orden, lista)
    }

    fun generarUno(tema: Tema, d: Dificultad, rng: Rng): Ejercicio = when (tema) {
        Tema.RAICES -> raices(d, rng)
        Tema.DERIVADAS -> derivadas(d, rng)
        Tema.INTEGRALES -> integrales(d, rng)
        Tema.SISTEMAS -> sistemas(d, rng)
        Tema.EDO -> edo(d, rng)
        Tema.INTERPOLACION -> interpolacion(d, rng)
        Tema.OPTIMIZACION -> optimizacion(d, rng)
        Tema.MATRICES -> matrices(d, rng)
    }

    // ---------- utilidades ----------

    private fun ctx() = ContextoLimitado(Limites.Predeterminados)

    /** Un entero en [a, b]. */
    private fun Rng.entre(a: Int, b: Int): Int = a + siguienteInt(b - a + 1)

    /** Un entero no nulo en [−m, m]. */
    private fun Rng.noNulo(m: Int): Int { var v: Int; do { v = entre(-m, m) } while (v == 0); return v }

    /** Un número para un texto (coma decimal, sin ceros de más). */
    internal fun n(x: Double): String {
        if (x == Math.rint(x) && abs(x) < 1e12) return x.toLong().toString().replace('-', '−')
        return textoDouble(x).replace('.', ',').replace('-', '−')
    }

    /** Un coeficiente delante de algo: «» si es 1, «2,5» si no (para «cos x = x», «e^(2x)»). */
    private fun coef(c: Double): String = if (c == 1.0) "" else n(c)

    /** Un número con 6 cifras significativas para las pistas. */
    internal fun c6(x: Double): String = if (x == 0.0) "0" else java.math.BigDecimal(x).round(java.math.MathContext(6)).stripTrailingZeros().let {
        if (it.scale() > 10 || it.precision() - it.scale() > 10) it.toString() else it.toPlainString()
    }.replace('.', ',').replace('-', '−').replace("E", "·10^")

    /** Un número para escribir dentro de una expresión (punto decimal). */
    private fun e(x: Double): String = if (x == Math.rint(x) && abs(x) < 1e12) x.toLong().toString() else textoDouble(x)

    /** `+ 3x` / `− 3x` con el signo delante (para escribir polinomios). */
    private fun termino(coef: Int, resto: String, primero: Boolean = false): String {
        if (coef == 0) return ""
        val absC = abs(coef)
        val c = if (absC == 1 && resto.isNotEmpty()) "" else absC.toString()
        val signo = if (coef < 0) (if (primero) "−" else " − ") else (if (primero) "" else " + ")
        return signo + c + (if (resto.isNotEmpty() && c.isNotEmpty()) "*" else "") + resto
    }

    private fun f(texto: String, variables: List<String> = listOf("x")): (DoubleArray) -> Double {
        val r = CompiladorReal.compilar(texto, variables, Contexto())
        val fr = (r as? Analizado.Ok)?.valor ?: throw EjercicioSinSolucion("expresión mal generada: $texto")
        return { v -> fr.evaluar(v) }
    }

    private fun f1(texto: String): FuncionEscalar { val g = f(texto); return FuncionEscalar { x -> g(doubleArrayOf(x)) } }

    private fun <V : es.rafael.calcnumerica.core.common.ConSalidas> Resultado<V>.o(que: String): V = when (this) {
        is Resultado.Exito -> valor
        is Resultado.Fallo -> throw EjercicioSinSolucion("$que: ${error.mensaje}")
    }

    /**
     * Una respuesta que se calcula a mano o con la calculadora: se admiten 6 cifras significativas (error relativo 10⁻⁶, o absoluto 10⁻⁹ si el
     * valor es casi 0).
     */
    private fun exacta(texto: String, s: Double) = Pregunta(texto, s, 1e-9, 1e-6)
    private fun aproximada(texto: String, s: Double, rel: Double) = Pregunta(texto, s, rel * max(1.0, abs(s)), rel)

    // ---------- raíces ----------

    private fun raices(d: Dificultad, rng: Rng): Ejercicio = when (d) {
        Dificultad.FACIL -> {
            // f(x) = x³ + p·x + q creciente (p > 0), con la raíz en (a, a + 1)
            val p = rng.entre(1, 5)
            val a = rng.entre(-3, 2)
            val qMin = -((a + 1) * (a + 1) * (a + 1) + p * (a + 1)) + 1
            val qMax = -(a * a * a + p * a) - 1
            val q = rng.entre(qMin, qMax)
            val texto = "x^3" + termino(p, "x") + termino(q, "")
            val r = Biseccion.resolver(f1(texto), a.toDouble(), a + 1.0, ParametrosRaiz(), ctx())
            val t = r.traza ?: throw EjercicioSinSolucion("bisección sin traza")
            val x = (1..3).map { t.filas[it][1] }
            Ejercicio(
                Tema.RAICES, MetodoId.BISECCION, "Bisección",
                "La función f(x) = $texto cambia de signo en [${n(a.toDouble())}, ${n(a + 1.0)}]. Aplica tres pasos del método de bisección empezando en ese intervalo.",
                listOf(exacta("Primer punto medio x₁", x[0]), exacta("Segundo punto medio x₂", x[1]), exacta("Tercer punto medio x₃", x[2])),
                listOf(
                    "Cada paso toma c = (a + b)/2 y se queda con la mitad en la que f cambia de signo.",
                    "f(${n(a.toDouble())}) = ${n(f1(texto).evaluar(a.toDouble()))} y f(${n(a + 1.0)}) = ${n(f1(texto).evaluar(a + 1.0))}.",
                    "Tras el primer paso el intervalo es el de la mitad donde f(x₁) tiene el signo contrario al de un extremo; x₁ = ${n(x[0])}.",
                ),
            )
        }
        Dificultad.MEDIA -> {
            val p = rng.entre(2, 6)
            val a = rng.entre(-2, 2)
            val q = rng.entre(-((a + 1) * (a + 1) * (a + 1) + p * (a + 1)) + 1, -(a * a * a + p * a) - 1)
            val texto = "x^3" + termino(p, "x") + termino(q, "")
            val derivada = "3*x^2 + $p"
            val x0 = a + 1
            val r = Newton.resolver(f1(texto), f1(derivada), x0.toDouble(), ParametrosRaiz(), ctx())
            val raiz = r.o("Newton").x
            val t = r.traza ?: throw EjercicioSinSolucion("Newton sin traza")
            Ejercicio(
                Tema.RAICES, MetodoId.NEWTON, "Newton-Raphson",
                "Aplica el método de Newton-Raphson a f(x) = $texto desde x₀ = ${n(x0.toDouble())} (f′(x) = 3x² + $p).",
                listOf(exacta("x₁", t.filas[1][1]), exacta("x₂", t.filas[2][1]), aproximada("La raíz, con 8 cifras correctas", raiz, 1e-8)),
                listOf(
                    "xₖ₊₁ = xₖ − f(xₖ)/f′(xₖ).",
                    "f(${n(x0.toDouble())}) = ${n(f1(texto).evaluar(x0.toDouble()))} y f′(${n(x0.toDouble())}) = ${n(3.0 * x0 * x0 + p)}.",
                    "La convergencia es cuadrática: con 5 o 6 iteraciones ya se tienen todas las cifras (x₃ ≈ ${c6(t.filas[3.coerceAtMost(t.filas.size - 1)][1])}).",
                ),
            )
        }
        Dificultad.DIFICIL -> {
            // cos x − c·x con c = k/4: una sola raíz en (0, π/2)
            val k = rng.entre(2, 8)
            val c = k / 4.0
            val texto = "cos(x) - ${e(c)}*x"
            val raiz = Brent.resolver(f1(texto), 0.0, Math.PI / 2, ParametrosRaiz(), ctx()).o("Brent").x
            val r = Newton.resolver(f1(texto), f1("-sin(x) - ${e(c)}"), 1.0, ParametrosRaiz(), ctx())
            val t = r.traza ?: throw EjercicioSinSolucion("Newton sin traza")
            Ejercicio(
                Tema.RAICES, MetodoId.NEWTON, "Raíz de una ecuación trascendente",
                "La ecuación cos x = ${coef(c)}x tiene una sola raíz en (0, π/2). Usa Newton-Raphson desde x₀ = 1 (en radianes).",
                listOf(exacta("x₁", t.filas[1][1]), exacta("x₂", t.filas[2][1]), aproximada("La raíz, con 10 cifras correctas", raiz, 1e-10)),
                listOf(
                    "f(x) = cos x − ${coef(c)}x y f′(x) = −sin x − ${n(c)}.",
                    "f(0) = 1 > 0 y f(π/2) = −${coef(c)}${if (c == 1.0) "" else "·"}π/2 < 0: hay cambio de signo.",
                    "x₁ = 1 − f(1)/f′(1) ≈ ${c6(t.filas[1][1])}.",
                ),
            )
        }
    }

    // ---------- derivadas ----------

    private fun derivadas(d: Dificultad, rng: Rng): Ejercicio = when (d) {
        Dificultad.FACIL -> {
            val a = rng.entre(1, 4)
            val x0 = rng.entre(1, 3)
            val h = listOf(0.1, 0.05, 0.2)[rng.siguienteInt(3)]
            val texto = "x^3" + termino(-a, "x^2")
            val aprox = Derivacion.derivar(f1(texto), x0.toDouble(), ParametrosDerivada(1, Esquema.PROGRESIVA, 1, h), ctx()).o("progresiva").valor
            val exactaD = 3.0 * x0 * x0 - 2.0 * a * x0
            Ejercicio(
                Tema.DERIVADAS, MetodoId.DERIV_DIFERENCIAS, "Diferencia progresiva",
                "Aproxima f′($x0) para f(x) = $texto con la diferencia progresiva de paso h = ${n(h)}.",
                listOf(exacta("La aproximación D(h)", aprox), exacta("El error |D(h) − f′($x0)|", abs(aprox - exactaD))),
                listOf(
                    "D(h) = (f(x₀ + h) − f(x₀))/h.",
                    "f′(x) = 3x² − ${2 * a}x, así que f′($x0) = ${n(exactaD)}.",
                    "f(${n(x0 + h)}) = ${c6(f1(texto).evaluar(x0 + h))} y f($x0) = ${n(f1(texto).evaluar(x0.toDouble()))}.",
                ),
            )
        }
        Dificultad.MEDIA -> {
            val k = rng.entre(1, 3)
            val x0 = rng.entre(0, 2) * 0.5
            val h = 0.2
            val texto = "exp($k*x)"
            fun dc(paso: Double) = Derivacion.derivar(f1(texto), x0, ParametrosDerivada(1, Esquema.CENTRADA, 2, paso), ctx()).o("centrada").valor
            val d1 = dc(h)
            val d2 = dc(h / 2)
            Ejercicio(
                Tema.DERIVADAS, MetodoId.DERIV_RICHARDSON, "Diferencias centradas y Richardson",
                "Para f(x) = ${if (k == 1) "eˣ" else "e^(${k}x)"} en x₀ = ${n(x0)}: calcula la diferencia centrada con h = ${n(h)} y con h/2, y extrapola con Richardson.",
                listOf(exacta("D(h)", d1), exacta("D(h/2)", d2), exacta("Richardson: (4·D(h/2) − D(h))/3", (4 * d2 - d1) / 3)),
                listOf(
                    "D(h) = (f(x₀ + h) − f(x₀ − h))/(2h); su error es O(h²).",
                    "Richardson elimina el término en h²: R = (4·D(h/2) − D(h))/3.",
                    "D(h) ≈ ${c6(d1)}; el valor exacto es ${coef(k.toDouble())}${if (k == 1) "" else "·"}e^${n(k * x0)} ≈ ${c6(k * exp(k * x0))}.",
                ),
            )
        }
        Dificultad.DIFICIL -> {
            val a = rng.entre(1, 3)
            val x0 = rng.entre(1, 3) * 0.5
            val h = 0.1
            val texto = "ln(1 + $a*x^2)"
            val segunda = Derivacion.derivar(f1(texto), x0, ParametrosDerivada(2, Esquema.CENTRADA, 2, h), ctx()).o("segunda").valor
            Ejercicio(
                Tema.DERIVADAS, MetodoId.DERIV_DIFERENCIAS, "Segunda derivada",
                "Aproxima f″(${n(x0)}) para f(x) = ln(1 + ${coef(a.toDouble())}x²) con la diferencia centrada de segundo orden y h = ${n(h)}.",
                listOf(exacta("La aproximación de f″(${n(x0)})", segunda)),
                listOf(
                    "f″(x₀) ≈ (f(x₀ + h) − 2f(x₀) + f(x₀ − h))/h².",
                    "f(x₀) = ln(${n(1 + a * x0 * x0)}) ≈ ${c6(ln(1 + a * x0 * x0))}.",
                    "El error de esta fórmula es O(h²): al dividir h por 2 se divide por 4 (aproximadamente).",
                ),
            )
        }
    }

    // ---------- integrales ----------

    private fun integrales(d: Dificultad, rng: Rng): Ejercicio {
        val (metodo, nombre, nSub) = when (d) {
            Dificultad.FACIL -> Triple(MetodoId.INTEG_TRAPECIO, "trapecio", 4)
            Dificultad.MEDIA -> Triple(MetodoId.INTEG_SIMPSON_13, "Simpson 1/3", 4)
            Dificultad.DIFICIL -> Triple(MetodoId.INTEG_SIMPSON_38, "Simpson 3/8", 6)
        }
        // Simpson 3/8 con 6 subintervalos en [0, 3]: h = 0,5 (un h que se escribe sin decimales periódicos)
        val b = if (d == Dificultad.DIFICIL) 3.also { rng.siguienteLong() } else rng.entre(1, 3)
        val (texto, legible, exactaI) = when (d) {
            Dificultad.FACIL -> {
                val c = rng.entre(1, 5)
                Triple("x^2 + $c", "x² + $c", b * b * b / 3.0 + c * b)
            }
            Dificultad.MEDIA -> Triple("exp(-x)", "e^(−x)", 1 - exp(-b.toDouble()))
            Dificultad.DIFICIL -> {
                val k = rng.entre(1, 3)
                Triple("1/(1 + $k*x)", "1/(1 + ${coef(k.toDouble())}x)", ln(1.0 + k * b) / k)
            }
        }
        val valor = Compuestas.integrar(metodo, f1(texto), 0.0, b.toDouble(), nSub, ctx()).o(nombre).valor
        val h = b.toDouble() / nSub
        return Ejercicio(
            Tema.INTEGRALES, metodo, if (metodo == MetodoId.INTEG_TRAPECIO) "Regla del trapecio" else "Regla de $nombre",
            "Aproxima ∫₀^$b $legible dx con la regla compuesta ${if (metodo == MetodoId.INTEG_TRAPECIO) "del" else "de"} $nombre y n = $nSub subintervalos (h = ${n(h)}).",
            listOf(exacta("La aproximación", valor), exacta("El error |aproximación − valor exacto|", abs(valor - exactaI))),
            listOf(
                when (metodo) {
                    MetodoId.INTEG_TRAPECIO -> "T = h·[f(x₀)/2 + f(x₁) + … + f(xₙ₋₁) + f(xₙ)/2]."
                    MetodoId.INTEG_SIMPSON_13 -> "S = (h/3)·[f₀ + 4f₁ + 2f₂ + 4f₃ + f₄]."
                    else -> "En cada grupo de tres subintervalos: (3h/8)·[f₀ + 3f₁ + 3f₂ + f₃]."
                },
                "Los nodos son xᵢ = i·${n(h)}, de 0 a $b.",
                "El valor exacto de la integral es ${c6(exactaI)}.",
            ),
        )
    }

    // ---------- sistemas lineales ----------

    /** Una matriz n×n de enteros diagonalmente dominante (no singular) y una solución entera. */
    private fun dominante(rng: Rng, n: Int, m: Int): Pair<Array<IntArray>, IntArray> {
        val a = Array(n) { i -> IntArray(n) { j -> if (i == j) 0 else rng.entre(-m, m) } }
        for (i in 0 until n) a[i][i] = (0 until n).filter { it != i }.sumOf { abs(a[i][it]) } + rng.entre(1, 3)
        var x: IntArray
        do { x = IntArray(n) { rng.entre(-4, 4) } } while (x.all { it == 0 }) // con x = 0, Jacobi desde 0 ya ha terminado
        return a to x
    }

    private fun matrizTexto(a: Array<IntArray>) = a.joinToString("; ", "[", "]") { f -> f.joinToString(", ") { n(it.toDouble()) } }

    private fun sistemas(d: Dificultad, rng: Rng): Ejercicio {
        val tam = if (d == Dificultad.FACIL) 2 else 3
        val (a, xs) = dominante(rng, tam, if (d == Dificultad.FACIL) 3 else 2)
        val b = IntArray(tam) { i -> (0 until tam).sumOf { a[i][it] * xs[it] } }
        val m = Valor.Matriz(tam, tam, DoubleArray(tam * tam) { a[it / tam][it % tam].toDouble() })
        val bd = DoubleArray(tam) { b[it].toDouble() }
        val ecuaciones = (0 until tam).joinToString("\n") { i ->
            (0 until tam).joinToString("") { j -> termino(a[i][j], "xyz"[j].toString(), primero = j == 0 || (0 until j).all { a[i][it] == 0 }) } + " = ${n(b[i].toDouble())}"
        }
        return if (d == Dificultad.DIFICIL) {
            val r = Jacobi.resolver(m, bd, OpcionesIterativas(DoubleArray(tam), 1e-14, 2), ctx())
            val x2 = ((r as? Resultado.Fallo)?.mejorParcial as? Valor.Vector) ?: (r as? Resultado.Exito)?.valor?.x
                ?: throw EjercicioSinSolucion("Jacobi sin aproximación")
            val r1 = Jacobi.resolver(m, bd, OpcionesIterativas(DoubleArray(tam), 1e-14, 1), ctx())
            val x1 = ((r1 as? Resultado.Fallo)?.mejorParcial as? Valor.Vector) ?: (r1 as? Resultado.Exito)?.valor?.x
                ?: throw EjercicioSinSolucion("Jacobi sin aproximación")
            Ejercicio(
                Tema.SISTEMAS, MetodoId.SISTEMAS_JACOBI, "Método de Jacobi",
                "Aplica dos iteraciones del método de Jacobi al sistema\n$ecuaciones\npartiendo de x⁽⁰⁾ = (0, 0, 0).",
                listOf(exacta("x tras dos iteraciones", x2[0]), exacta("y tras dos iteraciones", x2[1]), exacta("z tras dos iteraciones", x2[2])),
                listOf(
                    "Cada incógnita se despeja de su ecuación con los valores de la iteración anterior: x⁽ᵏ⁺¹⁾ = (b₁ − a₁₂y⁽ᵏ⁾ − a₁₃z⁽ᵏ⁾)/a₁₁.",
                    "La matriz es diagonalmente dominante: Jacobi converge.",
                    "Tras la primera iteración: (${c6(x1[0])}, ${c6(x1[1])}, ${c6(x1[2])}).",
                ),
            )
        } else {
            val sol = SistemasLineales.lu(m, bd, ctx()).o("LU").x
            val nombres = listOf("x", "y", "z").take(tam)
            Ejercicio(
                Tema.SISTEMAS, MetodoId.SISTEMAS_LU, "Eliminación gaussiana",
                "Resuelve el sistema\n$ecuaciones\n(eliminación gaussiana con pivoteo parcial o LU).",
                nombres.mapIndexed { i, v -> exacta(v, sol[i]) },
                listOf(
                    "Elimina la primera incógnita de las ecuaciones de abajo restando múltiplos de la primera fila.",
                    "La solución tiene componentes enteras.",
                    "Comprueba tu resultado sustituyendo en las ${tam} ecuaciones.",
                ),
            )
        }
    }

    // ---------- EDO ----------

    private fun edo(d: Dificultad, rng: Rng): Ejercicio {
        val (metodo, nombre, h, pasos) = when (d) {
            Dificultad.FACIL -> Cuatro(MetodoId.EDO_EULER, "Euler", 0.1, 3)
            Dificultad.MEDIA -> Cuatro(MetodoId.EDO_HEUN, "Heun", 0.2, 2)
            Dificultad.DIFICIL -> Cuatro(MetodoId.EDO_RK4, "Runge-Kutta 4", 0.1, 2)
        }
        val a = rng.noNulo(2)
        val b = rng.entre(-2, 3)
        val y0 = rng.entre(1, 3)
        val ecuacion = when (d) {
            Dificultad.FACIL -> "y' = $a*y" + termino(b, "")
            else -> "y' = t" + termino(-1, "y")
        }
        val legible = if (d == Dificultad.FACIL) "y′ = ${if (a == 1) "" else if (a == -1) "−" else "${n(a.toDouble())}·"}y${termino(b, "")}" else "y′ = t − y"
        val sistema = (ParserSistema.analizar(ecuacion, Contexto()) as? Analizado.Ok)?.valor ?: throw EjercicioSinSolucion("EDO mal generada")
        val t1 = h * pasos
        fun tiempo(k: Int) = c6(k * h)
        val sol = Integrador.resolver(metodo, sistema, 0.0, t1, doubleArrayOf(y0.toDouble()), OpcionesEdo(paso = h), ctx()).o(nombre)
        val ys = sol.y.map { it[0] }
        return Ejercicio(
            Tema.EDO, metodo, "Método de $nombre",
            "Resuelve $legible con y(0) = $y0 por el método de $nombre con paso h = ${n(h)}, hasta t = ${tiempo(pasos)}.",
            (1..pasos).map { k -> exacta("y(${tiempo(k)})", ys[k]) },
            listOf(
                when (metodo) {
                    MetodoId.EDO_EULER -> "yₙ₊₁ = yₙ + h·f(tₙ, yₙ)."
                    MetodoId.EDO_HEUN -> "k₁ = f(tₙ, yₙ), k₂ = f(tₙ + h, yₙ + h·k₁), yₙ₊₁ = yₙ + h(k₁ + k₂)/2."
                    else -> "k₁…k₄ y yₙ₊₁ = yₙ + h(k₁ + 2k₂ + 2k₃ + k₄)/6."
                },
                "f(t, y) es el lado derecho de la ecuación: f(0, $y0) = ${c6(if (d == Dificultad.FACIL) a * y0 + b.toDouble() else -y0.toDouble())}.",
                "El primer paso da y(${tiempo(1)}) ≈ ${c6(ys[1])}.",
            ),
        )
    }

    private data class Cuatro(val metodo: MetodoId, val nombre: String, val h: Double, val pasos: Int)

    // ---------- interpolación ----------

    private fun interpolacion(d: Dificultad, rng: Rng): Ejercicio {
        val puntos = if (d == Dificultad.FACIL) 3 else 4
        val xs = DoubleArray(puntos) { it.toDouble() }
        val ys = DoubleArray(puntos) { rng.entre(-3, 6).toDouble() }
        val en = if (puntos == 3) doubleArrayOf(0.5, 1.5) else doubleArrayOf(0.5, 2.5)
        val datos = xs.indices.joinToString(", ") { "(${n(xs[it])}, ${n(ys[it])})" }
        return if (d == Dificultad.DIFICIL) {
            val r = SplineNatural.interpolar(xs, ys, en, ctx()).o("spline")
            Ejercicio(
                Tema.INTERPOLACION, MetodoId.INTERP_SPLINE, "Spline cúbico natural",
                "Construye el spline cúbico natural que pasa por $datos y evalúalo.",
                listOf(exacta("S(${n(en[0])})", r.valores[0]), exacta("S(${n(en[1])})", r.valores[1])),
                listOf(
                    "Natural: S″(x₀) = S″(x₃) = 0. Las segundas derivadas Mᵢ de los nodos interiores salen de un sistema tridiagonal.",
                    "Con h = 1: Mᵢ₋₁ + 4Mᵢ + Mᵢ₊₁ = 6(yᵢ₊₁ − 2yᵢ + yᵢ₋₁).",
                    "S(${n(en[0])}) ≈ ${c6(r.valores[0])}.",
                ),
            )
        } else {
            val r = es.rafael.calcnumerica.core.interp.Newton.interpolar(xs, ys, en, ctx()).o("Newton")
            Ejercicio(
                Tema.INTERPOLACION, MetodoId.INTERP_NEWTON, "Polinomio de interpolación",
                "Halla el polinomio de interpolación que pasa por $datos (diferencias divididas de Newton) y evalúalo.",
                listOf(exacta("p(${n(en[0])})", r.valores[0]), exacta("p(${n(en[1])})", r.valores[1])),
                listOf(
                    "p(x) = f[x₀] + f[x₀, x₁](x − x₀) + f[x₀, x₁, x₂](x − x₀)(x − x₁) + …",
                    "f[x₀, x₁] = (y₁ − y₀)/(x₁ − x₀) = ${n(ys[1] - ys[0])}.",
                    "p(${n(en[0])}) ≈ ${c6(r.valores[0])}.",
                ),
            )
        }
    }

    // ---------- optimización ----------

    private fun optimizacion(d: Dificultad, rng: Rng): Ejercicio {
        val (texto, legible, a, b, derivada) = when (d) {
            Dificultad.FACIL -> {
                val c = rng.entre(1, 4)
                val k = rng.entre(0, 5)
                Cuatro2("(x - $c)^2 + $k", "(x − $c)²" + termino(k, ""), 0.0, 5.0, "f′(x) = 2(x − $c).")
            }
            Dificultad.MEDIA -> {
                val c = rng.entre(2, 9)
                Cuatro2("x^4/4 - $c*x", "x⁴/4 − ${c}x", 0.0, 3.0, "f′(x) = x³ − $c: el mínimo está en la raíz cúbica de $c.")
            }
            Dificultad.DIFICIL -> {
                val k = rng.entre(2, 6)
                Cuatro2("exp(x) - $k*x", "eˣ − ${k}x", 0.0, 3.0, "f′(x) = eˣ − $k: el mínimo está en x = ln $k.")
            }
        }
        val r = (if (d == Dificultad.FACIL) SeccionAurea.minimizar(f1(texto), a, b, ParametrosMinimo(), ctx()) else BrentMin.minimizar(f1(texto), a, b, ParametrosMinimo(), ctx()))
            .o("mínimo")
        return Ejercicio(
            Tema.OPTIMIZACION, if (d == Dificultad.FACIL) MetodoId.OPT_SECCION_AUREA else MetodoId.OPT_BRENT_1D, "Mínimo en un intervalo",
            "Halla el mínimo de f(x) = $legible en [${n(a)}, ${n(b)}] (sección áurea, Brent o derivando).",
            listOf(aproximada("x del mínimo", r.x, 1e-6), aproximada("f en el mínimo", r.fx, 1e-8)),
            listOf(
                "En un mínimo interior f′(x) = 0.",
                derivada,
                "x* ≈ ${c6(r.x)}.",
            ),
        )
    }

    private data class Cuatro2(val texto: String, val legible: String, val a: Double, val b: Double, val derivada: String)

    // ---------- matrices ----------

    private fun matrices(d: Dificultad, rng: Rng): Ejercicio = when (d) {
        Dificultad.FACIL, Dificultad.DIFICIL -> {
            val tam = if (d == Dificultad.FACIL) 3 else 4
            var a: Array<IntArray>
            var det: Double
            do {
                a = Array(tam) { IntArray(tam) { rng.entre(-3, 4) } }
                val m = Valor.Matriz(tam, tam, DoubleArray(tam * tam) { a[it / tam][it % tam].toDouble() })
                det = LU.determinante(m, ctx()).o("determinante").valor
            } while (det == 0.0)
            val m = Valor.Matriz(tam, tam, DoubleArray(tam * tam) { a[it / tam][it % tam].toDouble() })
            val preguntas = mutableListOf(exacta("det A", det))
            if (d == Dificultad.DIFICIL) {
                val inv = LU.inversa(m, ctx()).o("inversa").inversa
                preguntas.add(exacta("El elemento (1, 1) de A⁻¹", inv[0, 0]))
            } else {
                preguntas.add(exacta("tr A", (0 until tam).sumOf { a[it][it] }.toDouble()))
            }
            Ejercicio(
                Tema.MATRICES, if (d == Dificultad.FACIL) MetodoId.MATRICES_DET else MetodoId.MATRICES_INV, if (d == Dificultad.FACIL) "Determinante" else "Determinante e inversa",
                "Sea A = ${matrizTexto(a)} (las filas separadas por «;»).",
                preguntas,
                listOf(
                    "Con eliminación gaussiana, det A es el producto de los pivotes (con el signo de los intercambios de filas).",
                    "El determinante de una matriz de enteros es entero.",
                    if (d == Dificultad.DIFICIL) "(A⁻¹)₁₁ = C₁₁/det A, con C₁₁ el adjunto del elemento (1, 1)." else "La traza es la suma de la diagonal.",
                ),
            )
        }
        Dificultad.MEDIA -> {
            val p = rng.entre(1, 6)
            val q = rng.noNulo(3)
            val r = rng.entre(1, 6)
            val m = Valor.Matriz(2, 2, doubleArrayOf(p.toDouble(), q.toDouble(), q.toDouble(), r.toDouble()))
            val l = JacobiSimetrica.de(m, ctx()).o("valores propios").valores
            val (l1, l2) = minOf(l[0], l[1]) to maxOf(l[0], l[1])
            Ejercicio(
                Tema.MATRICES, MetodoId.MATRICES_EIG_SIMETRICA, "Valores propios",
                "Halla los valores propios de la matriz simétrica A = [$p, ${n(q.toDouble())}; ${n(q.toDouble())}, $r].",
                listOf(exacta("El menor valor propio", l1), exacta("El mayor valor propio", l2)),
                listOf(
                    "Son las raíces de det(A − λI) = λ² − tr(A)·λ + det A = 0.",
                    "tr A = ${p + r} y det A = ${n((p * r - q * q).toDouble())}.",
                    "La suma de los valores propios es la traza y su producto, el determinante.",
                ),
            )
        }
    }
}
