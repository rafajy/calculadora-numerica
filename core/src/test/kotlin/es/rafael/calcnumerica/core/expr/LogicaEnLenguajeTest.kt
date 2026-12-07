package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.plot.MuestreoAdaptativo
import java.util.Random
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Fase 21A: comparaciones, `and`/`or`/`not`, `if`, `piecewise`, `heaviside`, `ind` e `isclose` en el lenguaje, y los saltos que declaran las
 * funciones a trozos (gráficos e integrales). Referencias analíticas: ∫₀³ heaviside(x − 1) dx = 2; ∫₋₁¹ piecewise(x<0, −x, x²) dx = 1/2 + 1/3 = 5/6.
 */
class LogicaEnLenguajeTest {
    private fun exito(texto: String, i: Interprete = Interprete()): Resultado.Exito<Valor> {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Exito<Valor>>(r, "«$texto» falló: $r")
        return r
    }

    private fun valor(texto: String, i: Interprete = Interprete()): Double = (exito(texto, i).valor as Valor.Escalar).valor

    private fun fallo(texto: String, i: Interprete = Interprete()): ErrorNumerico {
        val r = i.ejecutar(texto)
        assertIs<Resultado.Fallo>(r, "«$texto» debía fallar y dio $r")
        return r.error
    }

    private fun arbol(texto: String) = ((Parser.parsear(texto) as Parseo.Ok).sentencias.single() as SentenciaExpresion).nodo.sexpr()

    private fun compilar(texto: String, vararg variables: String, contexto: Contexto = Contexto()): FuncionReal =
        (CompiladorReal.compilar(texto, variables.toList(), contexto) as Analizado.Ok).valor

    @Test
    fun `precedencia - la aritmetica antes que la comparacion, y not, and, or por ese orden`() {
        assertEquals("(< (+ 1 2) 4)", arbol("1 + 2 < 4"))
        assertEquals("(or (and (< x 1) (>= y 2)) (not (== z 0)))", arbol("x < 1 and y >= 2 or not z == 0"))
        assertEquals("(not (< x 1))", arbol("not x < 1"))
        assertEquals("(and (not (< x 1)) (not (> y 2)))", arbol("not x < 1 and not y > 2"))
        assertEquals("(<= a b)", arbol("a ≤ b"))
        assertEquals("(>= a b)", arbol("a ≥ b"))
        assertEquals("(!= a b)", arbol("a ≠ b"))
        assertEquals("(!= a b)", arbol("a != b"))
        assertEquals("(== (! 5) 120)", arbol("5!==120"))
        assertEquals("if((< x 0), (neg x), x)", arbol("if(x < 0, -x, x)"))
        // la asignación sigue siendo «=»
        assertEquals("b = (> a 1)", ((Parser.parsear("b = a > 1") as Parseo.Ok).sentencias.single()).sexpr())
    }

    @Test
    fun `errores con posicion - comparaciones encadenadas, 5!=120 ambiguo, and suelto`() {
        val encadenada = fallo("1 < 2 < 3") as ErrorNumerico.ExpresionInvalida
        assertEquals(6, encadenada.posicion)
        assertContains(encadenada.mensaje, "a < b and b < c")
        val ambiguo = fallo("5!=120") as ErrorNumerico.ExpresionInvalida
        assertEquals(1, ambiguo.posicion)
        assertContains(ambiguo.mensaje, "5! == …")
        assertContains(fallo("and 1").mensaje, "falta una condición antes de «and»")
        assertContains(fallo("x = 2; 3 and").mensaje, "operando")
        assertContains(fallo("and = 3").mensaje, "")
        assertContains(fallo("2*not 1").mensaje, "«not» va delante")
        // and, or y not son palabras reservadas
        assertContains(fallo("f(and) = 1").mensaje, "")
        assertEquals("«or» es una palabra del lenguaje (and, or, not)", Nombres.motivoReservado("or"))
    }

    @Test
    fun `comparaciones - verdadero es 1 y falso es 0`() {
        assertEquals(1.0, valor("3 < 4"))
        assertEquals(0.0, valor("3 >= 4"))
        assertEquals(1.0, valor("2 == 2"))
        assertEquals(1.0, valor("5 != 120"))
        assertEquals(1.0, valor("5! == 120"))
        assertEquals(1.0, valor("sin(pi) == 0")) // con la etiqueta exacta, sin(π) es 0 exacto
        assertEquals(0.0, valor("x = -2; x*(x > 0)"))
        assertEquals(1.0, valor("not 0"))
        assertEquals(0.0, valor("not 7"))
        assertEquals(1.0, valor("1 < 2 and 3 < 4"))
        assertEquals(1.0, valor("1 > 2 or 3 < 4"))
        assertEquals(0.0, valor("1 > 2 or 3 > 4"))
        // complejos solo en == y !=
        assertEquals(1.0, valor("i == i"))
        assertEquals(1.0, valor("2i != 2"))
        assertContains(fallo("i < 1").mensaje, "no se pueden ordenar")
        // magnitudes: en SI, con la misma dimensión
        assertEquals(1.0, valor("1{km} > 500{m}"))
        assertContains(fallo("1{m} < 1{s}").mensaje, "misma dimensión")
        assertContains(fallo("[1,2] == [1,2]").mensaje, "compara números")
        assertTrue(Interprete().esLogica("3 < 4"))
        assertTrue(Interprete().esLogica("b = 1 < 2 or 0"))
        assertTrue(Interprete().esLogica("isclose(1, 1)"))
        assertFalse(Interprete().esLogica("3 + 4"))
        assertFalse(Interprete().esLogica("if(1 < 2, 3, 4)"))
    }

    @Test
    fun `0,1 + 0,2 == 0,3 es falso y avisa de la coma flotante, isclose es verdadero`() {
        val r = exito("0.1 + 0.2 == 0.3")
        assertEquals(0.0, (r.valor as Valor.Escalar).valor)
        val aviso = r.avisos.single()
        assertEquals(CodigoAviso.COMA_FLOTANTE, aviso.codigo)
        assertContains(aviso.mensaje, "isclose")
        assertContains(aviso.mensaje, "0,30000000000000004")
        assertEquals(1.0, valor("isclose(0.1 + 0.2, 0.3)"))
        assertEquals(0.0, valor("isclose(1, 1.001)"))
        assertEquals(1.0, valor("isclose(1, 1.001, 1e-2)"))
        assertEquals(1.0, valor("isclose(0, 1e-12, 0, 1e-10)"))
        // sin aviso si son iguales o si difieren de verdad
        assertTrue(exito("1 == 1").avisos.isEmpty())
        assertTrue(exito("1 == 2").avisos.isEmpty())
        assertContains(fallo("isclose(1, 2, -1)").mensaje, "negativas")
    }

    @Test
    fun `if y piecewise solo evaluan la rama elegida`() {
        assertEquals(10.0, valor("if(2 > 1, 10, 20)"))
        assertEquals(20.0, valor("if(2 < 1, 10, 20)"))
        assertEquals(5.0, valor("if(0, 1/0, 5)"))
        assertEquals(0.0, valor("x = -1; if(x > 0, ln(x), 0)"))
        // cortocircuito: no se evalúa ln(−1) (que sería complejo y no se podría comparar)
        assertEquals(0.0, valor("x = -1; x > 0 and ln(x) < 1"))
        val i = Interprete()
        exito("f(x) = piecewise(x < 0, -x, x < 2, x^2, 10)", i)
        assertEquals(3.0, valor("f(-3)", i))
        assertEquals(1.0, valor("f(1)", i))
        assertEquals(10.0, valor("f(5)", i))
        exito("g(x) = piecewise(x < 0, -x, x >= 0 and x < 1, 1)", i)
        assertContains(fallo("g(2)", i).mensaje, "no se cumple ninguna condición")
        assertEquals(0.5, valor("heaviside(0)"))
        assertEquals(1.0, valor("heaviside(0, 1)"))
        assertEquals(0.0, valor("heaviside(-1e-300)"))
        assertEquals(1.0, valor("heaviside(3)"))
        assertEquals(1.0, valor("ind(2 > 1)"))
        assertEquals(0.0, valor("ind(0)"))
        assertContains(fallo("if(i, 1, 2)").mensaje, "número real")
        assertContains(fallo("if(1, 2)").mensaje, "espera 3 argumentos")
    }

    @Test
    fun `integral de heaviside(x-1) en 0, 3 es 2 usando el salto como punto especial`() {
        val r = exito("integral(heaviside(x - 1), x, 0, 3)")
        assertEquals(2.0, (r.valor as Valor.Escalar).valor, 1e-14)
        assertEquals(5.0 / 6.0, valor("integral(piecewise(x < 0, -x, x^2), x, -1, 1)"), 1e-14)
        // dentro de una función de usuario y con un local numérico
        val i = Interprete()
        exito("F(a) = integral(heaviside(x - a), x, 0, 3)", i)
        assertEquals(2.0, valor("F(1)", i), 1e-14)
        assertEquals(0.5, valor("F(2.5)", i), 1e-14)
        // compilada (gráficas y métodos): también con los saltos
        val compilada = (CompiladorReal.compilarFuncion("F", i.contexto) as Analizado.Ok).valor
        assertEquals(2.0, compilada.evaluar(1.0), 1e-14)
        assertEquals(1.25, compilada.evaluar(1.75), 1e-14)
        // con el salto, Gauss-Kronrod no tiene que cercarlo: muchas menos evaluaciones
        val conSalto = exito("integral(heaviside(x - 1/3), x, 0, 1)").evaluaciones
        val sinSalto = exito("integral(sign(x - 1/3)/2 + 1/2, x, 0, 1)").evaluaciones
        assertTrue(conSalto * 3 < sinSalto, "con el salto $conSalto evaluaciones, sin él $sinSalto")
    }

    @Test
    fun `la funcion compilada declara sus saltos, tambien dentro de funciones de usuario`() {
        val f = compilar("piecewise(x < 1, x, x + 2)", "x")
        assertEquals(0.5, f.evaluar(0.5))
        assertEquals(4.0, f.evaluar(2.0))
        assertTrue(f.tieneSaltos)
        assertEquals(listOf(1.0), f.saltos(-5.0, 5.0).toList())
        assertEquals(listOf(1.0, 2.0), compilar("heaviside(x - 1) + ind(x > 2)", "x").saltos(0.0, 3.0).toList())
        assertEquals(listOf(-2.0, 2.0), compilar("if(x^2 < 4, 0, 1)", "x").saltos(-3.0, 3.0).toList().map { Math.rint(it * 1e12) / 1e12 })
        assertFalse(compilar("x^2 + floor(x)", "x").tieneSaltos)
        // un parámetro fijo: el salto de x > a
        val g = compilar("x > a", "x", "a")
        assertEquals(listOf(0.7), g.saltos(0.0, 1.0, doubleArrayOf(0.7)).toList())
        // en una función de usuario, visto con su argumento
        val i = Interprete()
        exito("h(t) = piecewise(t < 1, t, t + 2)", i)
        assertEquals(listOf(0.5), compilar("h(2*x)", "x", contexto = i.contexto).saltos(0.0, 1.0).toList())
        // un salto fuera del intervalo no cuenta; uno en el extremo tampoco
        assertTrue(f.saltos(2.0, 3.0).isEmpty())
        assertTrue(f.saltos(1.0, 3.0).isEmpty())
        // NaN en la condición: no definida; ninguna condición y sin «otro»: no definida
        assertTrue(compilar("if(sqrt(x) > 1, 1, 2)", "x").evaluar(-1.0).isNaN())
        assertTrue(compilar("piecewise(x < 0, 1)", "x").evaluar(1.0).isNaN())
        assertEquals(5.0, compilar("if(0, 1/0, 5)", "x").evaluar(0.0))
    }

    @Test
    fun `escala - el salto se halla igual en 1e-8 y en 1e8`() {
        for (s in listOf(1e-8, 1.0, 1e8)) {
            val f = compilar("piecewise(x < 0.3*$s, 0, 1)", "x")
            val salto = f.saltos(0.0, s).single()
            assertTrue(abs(salto - 0.3 * s) <= 2 * Math.ulp(0.3 * s), "escala $s: $salto")
            assertEquals(0.7 * s, valor("integral(heaviside(x - 0.3*$s), x, 0, $s)"), 1e-14 * s)
        }
    }

    @Test
    fun `el grafico de una funcion a trozos no dibuja la vertical del salto`() {
        // un salto pequeño frente a la ventana (0,001 en una altura de 20): sin declararlo, el muestreo lo uniría
        val f = compilar("piecewise(x < 1, x, x + 0.001)", "x")
        val saltos = f.saltos(-10.0, 10.0)
        val curva = MuestreoAdaptativo.muestrear({ f.evaluar(it) }, -10.0, 10.0, -10.0, 10.0, saltos = saltos)
        var antes = Double.NEGATIVE_INFINITY
        var despues = Double.POSITIVE_INFINITY
        for (k in 0 until curva.tamano - 1) {
            val (x0, y0, x1, y1) = listOf(curva.xs[k], curva.ys[k], curva.xs[k + 1], curva.ys[k + 1])
            if (y0.isFinite() && y1.isFinite()) assertFalse(x0 < 1.0 && x1 >= 1.0, "un segmento cruza el salto: ($x0, $y0) – ($x1, $y1)")
            if (curva.ys[k].isFinite() && curva.xs[k] < 1.0) antes = maxOf(antes, curva.xs[k])
            if (curva.ys[k].isFinite() && curva.xs[k] >= 1.0) despues = minOf(despues, curva.xs[k])
        }
        // la línea llega hasta el salto por los dos lados (al double contiguo)
        assertEquals(Math.nextDown(1.0), antes)
        assertEquals(Math.nextUp(1.0), despues)
        // sin los saltos sí se uniría (es lo que justifica declararlos)
        val unida = MuestreoAdaptativo.muestrear({ f.evaluar(it) }, -10.0, 10.0, -10.0, 10.0)
        assertTrue((0 until unida.tamano - 1).any { unida.xs[it] < 1.0 && unida.xs[it + 1] >= 1.0 && unida.ys[it].isFinite() && unida.ys[it + 1].isFinite() })
    }

    @Test
    fun `las condiciones no son analiticas`() {
        val informe = (Analiticidad.analizar("if(x < 1, x, 2) + heaviside(x)", listOf("x")) as Analizado.Ok).valor
        assertFalse(informe.analitica)
        assertTrue("<" in informe.noAnaliticas && "heaviside" in informe.noAnaliticas)
    }

    private val comparadores = listOf("<", "<=", ">", ">=", "==", "!=")
    private val numeros = listOf("0", "1", "2", "0.5", "-1", "3", "x", "y")

    private fun aritmetica(azar: Random, p: Int): String = if (p == 0 || azar.nextInt(3) == 0) numeros[azar.nextInt(numeros.size)] else when (azar.nextInt(4)) {
        0 -> "(${aritmetica(azar, p - 1)}${"+-*"[azar.nextInt(3)]}${aritmetica(azar, p - 1)})"
        1 -> "if(${condicion(azar, p - 1)}, ${aritmetica(azar, p - 1)}, ${aritmetica(azar, p - 1)})"
        2 -> "piecewise(${condicion(azar, p - 1)}, ${aritmetica(azar, p - 1)}, ${condicion(azar, p - 1)}, ${aritmetica(azar, p - 1)}${if (azar.nextBoolean()) ", " + aritmetica(azar, p - 1) else ""})"
        else -> listOf("heaviside", "ind", "abs", "floor")[azar.nextInt(4)] + "(${aritmetica(azar, p - 1)})"
    }

    private fun condicion(azar: Random, p: Int): String = when (if (p == 0) 0 else azar.nextInt(4)) {
        0 -> "(${aritmetica(azar, p)} ${comparadores[azar.nextInt(comparadores.size)]} ${aritmetica(azar, p)})"
        1 -> "(${condicion(azar, p - 1)} and ${condicion(azar, p - 1)})"
        2 -> "(${condicion(azar, p - 1)} or ${condicion(azar, p - 1)})"
        else -> "(not ${condicion(azar, p - 1)})"
    }

    @Test
    fun `1000 expresiones logicas aleatorias coinciden entre evaluar y compilar`() {
        val azar = Random(20_261_116L)
        var comparadas = 0
        repeat(1000) {
            val texto = if (azar.nextBoolean()) aritmetica(azar, 3) else condicion(azar, 3)
            val nodo = ((Parser.parsear(texto) as Parseo.Ok).sentencias.single() as SentenciaExpresion).nodo
            val compilada = compilar(texto, "x", "y")
            repeat(3) {
                val x = (azar.nextInt(9) - 4) / 2.0
                val y = (azar.nextInt(9) - 4) / 2.0
                val contexto = Contexto().also { it.definirConstante("x", Valor.Escalar(x)); it.definirConstante("y", Valor.Escalar(y)) }
                val evaluado = try {
                    Evaluador(contexto, ContextoLimitado(Limites.Predeterminados), Ajustes(ModoAngulo.RADIANES, exactos = false)).evaluar(nodo)
                } catch (e: ErrorEvaluacion) {
                    null
                }
                val c = compilada.evaluar(doubleArrayOf(x, y))
                if (evaluado is Valor.Escalar) {
                    assertEquals(evaluado.valor, c, "«$texto» con x=$x, y=$y")
                    comparadas++
                } else {
                    assertTrue(c.isNaN(), "«$texto» con x=$x, y=$y: el evaluador no da un número ($evaluado) y el compilado da $c")
                }
            }
        }
        assertTrue(comparadas >= 2500, "pocos casos comparados: $comparadas")
    }
}
