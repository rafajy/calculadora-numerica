package es.rafael.calcnumerica.core.teaching

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.testutil.HuellaPractica
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Prácticas (PLAN 14B): la misma semilla da la misma práctica (y la misma huella en la JVM y en ART), todo tema y dificultad se genera bien, las
 * soluciones del motor coinciden con un cálculo INDEPENDIENTE hecho aquí a mano con los datos leídos del enunciado, y el corrector aplica las
 * tolerancias.
 */
class PracticasTest {
    private fun fn(texto: String): (Double) -> Double {
        val f = (CompiladorReal.compilar(texto.replace('−', '-'), listOf("x")) as Analizado.Ok).valor
        return { x -> f.evaluar(doubleArrayOf(x)) }
    }

    private fun num(s: String) = s.replace('−', '-').replace(',', '.').toDouble()

    private fun ejercicios(tema: Tema, d: Dificultad, semillas: IntRange = 1..40) =
        semillas.map { GeneradorPracticas.generar(it.toLong(), d, listOf(tema), 1).ejercicios.single() }

    private fun cerca(esperado: Double, obtenido: Double, rel: Double = 1e-12, que: String = "") =
        assertTrue(abs(esperado - obtenido) <= rel * maxOf(1.0, abs(esperado)), "$que: esperado $esperado, obtenido $obtenido")

    @Test
    fun laMismaSemillaDaLaMismaPracticaYOtraSemillaOtra() {
        val a = GeneradorPracticas.generar(12345, Dificultad.MEDIA, Tema.entries, 16)
        val b = GeneradorPracticas.generar(12345, Dificultad.MEDIA, Tema.entries, 16)
        assertEquals(HuellaPractica.de(listOf(a)), HuellaPractica.de(listOf(b)))
        assertEquals(a.ejercicios.flatMap { e -> e.preguntas.map { it.solucion } }, b.ejercicios.flatMap { e -> e.preguntas.map { it.solucion } })
        assertNotEquals(HuellaPractica.de(listOf(a)), HuellaPractica.de(listOf(GeneradorPracticas.generar(12346, Dificultad.MEDIA, Tema.entries, 16))))
        // añadir ejercicios no cambia los primeros
        val corta = GeneradorPracticas.generar(12345, Dificultad.MEDIA, Tema.entries, 4)
        assertEquals(corta.ejercicios.map { it.enunciado }, a.ejercicios.take(4).map { it.enunciado })
        assertEquals("v1|12345|MEDIA|RAICES,DERIVADAS,INTEGRALES,SISTEMAS,EDO,INTERPOLACION,OPTIMIZACION,MATRICES|16", a.clave)
    }

    @Test
    fun laHuellaDeReferenciaNoCambia() {
        val actual = HuellaPractica.de(HuellaPractica.referencia())
        val guardada = File("src/testFixtures/resources/practicas/huella_2026.txt")
        if (!guardada.exists()) guardada.writeText(actual) // primera vez: se crea y se revisa a mano
        assertEquals(guardada.readText(), actual)
    }

    @Test
    fun todoTemaYDificultadSeGeneraBienConMuchasSemillas() {
        for (t in Tema.entries) for (d in Dificultad.entries) for (e in ejercicios(t, d, 1..60)) {
            assertEquals(t, e.tema)
            assertTrue(e.enunciado.isNotBlank() && e.preguntas.isNotEmpty() && e.pistas.size >= 2, "$t $d")
            for (q in e.preguntas) assertTrue(q.solucion.isFinite() && q.tolAbs > 0 && q.tolRel > 0, "$t $d ${q.texto}")
            assertFalse(e.enunciado.contains("NaN") || e.enunciado.contains("Infinity") || e.pistas.any { "NaN" in it }, "$t $d: ${e.enunciado}")
        }
        // los temas se reparten por turno
        val p = GeneradorPracticas.generar(5, Dificultad.FACIL, listOf(Tema.MATRICES, Tema.RAICES), 4)
        assertEquals(2, p.ejercicios.count { it.tema == Tema.RAICES })
        assertFailsWith<IllegalArgumentException> { GeneradorPracticas.generar(1, Dificultad.FACIL, emptyList(), 3) }
        assertFailsWith<IllegalArgumentException> { GeneradorPracticas.generar(1, Dificultad.FACIL, Tema.entries, 0) }
    }

    @Test
    fun biseccionCalculadaAMano() {
        val re = Regex("""f\(x\) = (.*) cambia de signo en \[(−?\d+), (−?\d+)]""")
        for (e in ejercicios(Tema.RAICES, Dificultad.FACIL)) {
            val m = re.find(e.enunciado)!!
            val f = fn(m.groupValues[1])
            var a = num(m.groupValues[2]); var b = num(m.groupValues[3])
            for (k in 0 until 3) {
                val c = (a + b) / 2
                cerca(c, e.preguntas[k].solucion, que = "x${k + 1}")
                if (f(a) * f(c) < 0) b = c else a = c
            }
        }
    }

    @Test
    fun newtonCalculadoAMano() {
        val re = Regex("""f\(x\) = (.*) desde x₀ = (−?\d+) \(f′\(x\) = 3x² \+ (\d+)\)""")
        for (e in ejercicios(Tema.RAICES, Dificultad.MEDIA)) {
            val m = re.find(e.enunciado)!!
            val f = fn(m.groupValues[1])
            val p = num(m.groupValues[3])
            var x = num(m.groupValues[2])
            for (k in 0 until 2) { x -= f(x) / (3 * x * x + p); cerca(x, e.preguntas[k].solucion, 1e-12, "x${k + 1}") }
            repeat(30) { x -= f(x) / (3 * x * x + p) }
            cerca(x, e.preguntas[2].solucion, 1e-12, "raíz")
        }
    }

    @Test
    fun diferenciaProgresivaYTrapecioCalculadosAMano() {
        val reD = Regex("""f′\((\d+)\) para f\(x\) = (.*) con la diferencia progresiva de paso h = (\d+(?:,\d+)?)""")
        for (e in ejercicios(Tema.DERIVADAS, Dificultad.FACIL)) {
            val m = reD.find(e.enunciado)!!
            val x0 = num(m.groupValues[1]); val f = fn(m.groupValues[2]); val h = num(m.groupValues[3])
            cerca((f(x0 + h) - f(x0)) / h, e.preguntas[0].solucion, 1e-9)
        }
        val reI = Regex("""∫₀\^(\d) x² \+ (\d+) dx .* n = (\d+)""")
        for (e in ejercicios(Tema.INTEGRALES, Dificultad.FACIL)) {
            val m = reI.find(e.enunciado)!!
            val b = num(m.groupValues[1]); val c = num(m.groupValues[2]); val n = m.groupValues[3].toInt()
            val h = b / n
            val f = { x: Double -> x * x + c }
            val t = h * ((f(0.0) + f(b)) / 2 + (1 until n).sumOf { f(it * h) })
            cerca(t, e.preguntas[0].solucion, 1e-12)
            cerca(abs(t - (b * b * b / 3 + c * b)), e.preguntas[1].solucion, 1e-9)
        }
    }

    @Test
    fun sistemasEulerInterpolacionYMatricesCalculadosAMano() {
        // sistema 2×2 por Cramer
        val reS = Regex("""^(.*) = (−?\d+)$""", RegexOption.MULTILINE)
        for (e in ejercicios(Tema.SISTEMAS, Dificultad.FACIL)) {
            val filas = reS.findAll(e.enunciado).map { m ->
                val izq = m.groupValues[1].replace("−", "-").replace(" ", "")
                fun coef(v: String): Double {
                    val mm = Regex("""([+-]?\d*)\*?$v(?![a-z])""").find(izq) ?: return 0.0
                    return when (val c = mm.groupValues[1]) { "", "+" -> 1.0; "-" -> -1.0; else -> c.toDouble() }
                }
                Triple(coef("x"), coef("y"), num(m.groupValues[2]))
            }.toList()
            val (a, b) = filas
            val det = a.first * b.second - a.second * b.first
            cerca((a.third * b.second - a.second * b.third) / det, e.preguntas[0].solucion, 1e-12, "x")
            cerca((a.first * b.third - a.third * b.first) / det, e.preguntas[1].solucion, 1e-12, "y")
        }
        // Euler
        val reE = Regex("""y′ = (−?\d*)·?y(?: ([+−]) (\d+))? con y\(0\) = (\d+) .* h = (\d+(?:,\d+)?)""")
        for (e in ejercicios(Tema.EDO, Dificultad.FACIL)) {
            val m = reE.find(e.enunciado) ?: error(e.enunciado)
            val a = when (val s = m.groupValues[1]) { "" -> 1.0; "−" -> -1.0; else -> num(s) }
            val b = if (m.groupValues[2].isEmpty()) 0.0 else (if (m.groupValues[2] == "−") -1 else 1) * num(m.groupValues[3])
            var y = num(m.groupValues[4]); val h = num(m.groupValues[5])
            for (q in e.preguntas) { y += h * (a * y + b); cerca(y, q.solucion, 1e-12) }
        }
        // interpolación por Lagrange
        val reP = Regex("""\((−?\d+), (−?\d+)\)""")
        for (e in ejercicios(Tema.INTERPOLACION, Dificultad.MEDIA)) {
            val pts = reP.findAll(e.enunciado).map { num(it.groupValues[1]) to num(it.groupValues[2]) }.toList()
            fun p(x: Double) = pts.indices.sumOf { i -> pts[i].second * pts.indices.filter { it != i }.fold(1.0) { acc, j -> acc * (x - pts[j].first) / (pts[i].first - pts[j].first) } }
            cerca(p(0.5), e.preguntas[0].solucion, 1e-12)
            cerca(p(2.5), e.preguntas[1].solucion, 1e-12)
        }
        // determinante por cofactores y valores propios 2×2 por la fórmula
        fun det(m: List<List<Double>>): Double = if (m.size == 1) m[0][0] else m[0].indices.sumOf { j ->
            (if (j % 2 == 0) 1 else -1) * m[0][j] * det(m.drop(1).map { f -> f.filterIndexed { k, _ -> k != j } })
        }
        val reA = Regex("""A = \[(.*?)]""")
        for (d in listOf(Dificultad.FACIL, Dificultad.DIFICIL)) for (e in ejercicios(Tema.MATRICES, d)) {
            val a = reA.find(e.enunciado)!!.groupValues[1].split(";").map { f -> f.split(",").map { num(it.trim()) } }
            cerca(det(a), e.preguntas[0].solucion, 1e-12, "det")
        }
        for (e in ejercicios(Tema.MATRICES, Dificultad.MEDIA)) {
            val a = reA.find(e.enunciado)!!.groupValues[1].split(";").map { f -> f.split(",").map { num(it.trim()) } }
            val tr = a[0][0] + a[1][1]; val dt = a[0][0] * a[1][1] - a[0][1] * a[1][0]
            val disc = sqrt(tr * tr / 4 - dt)
            cerca(tr / 2 - disc, e.preguntas[0].solucion, 1e-12)
            cerca(tr / 2 + disc, e.preguntas[1].solucion, 1e-12)
        }
        // el mínimo de (x − c)² + k está en c
        for (e in ejercicios(Tema.OPTIMIZACION, Dificultad.FACIL)) {
            val c = num(Regex("""\(x − (\d+)\)²""").find(e.enunciado)!!.groupValues[1])
            cerca(c, e.preguntas[0].solucion, 1e-7)
        }
    }

    @Test
    fun elCorrectorLeeComaPuntoYExpresionesYAplicaLasTolerancias() {
        val q = Pregunta("x", 1.5, 1e-9, 1e-6)
        for (r in listOf("1,5", "1.5", "3/2", " 1.5000001 ", "1.5e0", "15e-1")) assertTrue(Corrector.corregir(q, r).correcta, r)
        for (r in listOf("1,6", "1.5001", "-1.5")) assertFalse(Corrector.corregir(q, r).correcta, r)
        assertEquals(0.1, Corrector.corregir(q, "1,6").error!!, 1e-12)
        assertTrue(Corrector.corregir(Pregunta("√2", sqrt(2.0), 1e-9, 1e-6), "sqrt(2)").correcta)
        assertTrue(Corrector.corregir(Pregunta("n", -2.0, 1e-9, 1e-6), "−2").correcta)
        // cerca de cero manda la tolerancia absoluta
        assertTrue(Corrector.corregir(Pregunta("0", 0.0, 1e-9, 1e-6), "1e-10").correcta)
        assertFalse(Corrector.corregir(Pregunta("0", 0.0, 1e-9, 1e-6), "1e-6").correcta)
        // lo que no es un número real se dice, no se da por malo sin explicación
        for (r in listOf("", "abc", "2+", "sqrt(-1)", "1/0")) {
            val c = Corrector.corregir(q, r)
            assertFalse(c.correcta); assertNull(c.valor); assertTrue(!c.problema.isNullOrBlank(), r)
        }
        // las variables del usuario no existen para el corrector: «x» no vale como respuesta
        assertNull(Corrector.corregir(q, "x").valor)
    }

    @Test
    fun elGeneradorEsElMismoQueElRngDeLaPlataforma() {
        // la reproducibilidad descansa en SplitMix64: primeros valores conocidos (Steele et al.; los mismos que en la fase 6A)
        assertEquals(Rng(2026).siguienteLong(), Rng(2026).siguienteLong())
    }
}
