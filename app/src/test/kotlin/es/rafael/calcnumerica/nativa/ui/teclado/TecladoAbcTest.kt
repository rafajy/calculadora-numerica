package es.rafael.calcnumerica.nativa.ui.teclado

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.ode.ParserSistema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.sin

/**
 * Fase 18D (`correcciones.txt`): con el teclado ABC se escriben funciones, matrices y ecuaciones enteras sin cambiar al teclado de la calculadora.
 * Cada ejemplo se teclea solo con las teclas de ABC (y la «′» de la barra en las EDO) y luego se evalúa o se lee.
 */
class TecladoAbcTest {
    private fun abc(mayusculas: Boolean = false) = DisposicionTeclado.filas(FamiliaTeclas.ABC, mayusculas = mayusculas)

    /**
     * Las pulsaciones de ABC que escriben [texto] (con ⇪ para las mayúsculas y, si [prima], la «′» de la barra). Falla si hace falta una tecla
     * que no está en ABC.
     */
    private fun teclear(texto: String, prima: Boolean = false): String {
        var mayusculas = false
        val escrito = StringBuilder()
        var k = 0
        while (k < texto.length) {
            if (prima && texto[k] == '\'') {
                escrito.append(ControlTecladoApp.PRIMA)
                k++
                continue
            }
            val c = texto[k]
            if (c.isLetter() && c.isUpperCase() != mayusculas) {
                assertTrue("falta ⇪", abc(mayusculas).flatten().any { it.accion == AccionTecla.Mayusculas })
                mayusculas = !mayusculas
            }
            // la tecla que escribe más de lo que queda (Ans, →{), o la de un carácter
            val candidatas = abc(mayusculas).flatten().mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }.filter { it.isNotEmpty() }
            val t = candidatas.filter { texto.startsWith(it, k) }.maxByOrNull { it.length }
                ?: throw AssertionError("«${texto.substring(k)}»: no hay tecla en ABC para «$c» (en «$texto»)")
            escrito.append(t)
            k += t.length
        }
        return escrito.toString()
    }

    private fun numero(r: Resultado<Valor>): Double = ((r as Resultado.Exito<Valor>).valor as Valor.Escalar).valor

    @Test
    fun `ABC son 7 filas de 10 como el teclado de un movil, sin la tecla shift ni alternativas`() {
        val filas = abc()
        assertEquals(7, filas.size)
        for ((i, fila) in filas.withIndex()) assertEquals("ancho de la fila $i", 10, fila.sumOf { it.ancho })
        assertEquals("1234567890".map { it.toString() }, filas[0].map { it.etiqueta })
        assertEquals("qwertyuiop".map { it.toString() }, filas[1].map { it.etiqueta })
        assertEquals("asdfghjklñ".map { it.toString() }, filas[2].map { it.etiqueta })
        assertEquals(listOf("⇪") + "zxcvbnm".map { it.toString() } + listOf("_", "⌫"), filas[3].map { it.etiqueta })
        val todas = filas.flatten()
        assertTrue(todas.none { it.accion == AccionTecla.Alternativa || it.alternativa != null })
        // con el teclado alternativo apagado, lo mismo
        assertEquals(filas, DisposicionTeclado.filas(FamiliaTeclas.ABC, alternativas = false))
        // ninguna tecla repetida
        val textos = todas.mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }
        assertEquals(textos.size, textos.toSet().size)
        // la barra espaciadora es la tecla ancha
        val espacio = todas.single { it.accion == AccionTecla.Insertar(" ") }
        assertTrue(espacio.ancho >= 3) // 3 desde que < y > tienen tecla (pedido al probar la 21A)
        assertTrue(espacio.etiquetaVista != null)
        // edición
        for (a in listOf(AccionTecla.Borrar, AccionTecla.Limpiar, AccionTecla.Izquierda, AccionTecla.Derecha, AccionTecla.Inicio, AccionTecla.Fin, AccionTecla.Mayusculas)) {
            assertTrue("falta $a", todas.any { it.accion == a })
        }
    }

    @Test
    fun `ABC tiene todo lo que escriben las teclas fijas de la calculadora`() {
        val abc = abc().flatten().mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }.toSet()
        for (alternativas in listOf(false, true)) {
            val fijas = DisposicionTeclado.filas(FamiliaTeclas.TRIG, alternativas = alternativas).drop(DisposicionTeclado.FILAS_CIENTIFICAS).flatten()
                .flatMap { listOfNotNull(it, it.alternativa) }
                .mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }
                // √ es una función: en ABC se escribe con sus letras (sqrt)
                .filter { it != "sqrt(" }
            assertTrue("faltan en ABC: ${fijas - abc}", abc.containsAll(fijas))
        }
    }

    @Test
    fun `los ejemplos de correcciones se escriben solo con ABC`() {
        val interprete = Interprete()
        // f(x, y) = sin(x)/(1+x^2 exp(-x))
        val f = teclear("f(x, y)=sin(x)÷(1+x^2 exp(−x))")
        assertTrue(f, interprete.ejecutar(f) is Resultado.Exito<*>)
        assertEquals(sin(1.0) / (1 + exp(-1.0)), numero(interprete.ejecutar(teclear("f(1, 2)"))), 1e-15)
        // con el espacio, x^2 exp(-x) es x²·e^(-x)
        assertEquals(4 * exp(-2.0), numero(interprete.ejecutar(teclear("x=2; x^2 exp(−x)"))), 1e-15)
        // [[1,2],[2,3]]
        val m = (interprete.ejecutar(teclear("[[1,2],[2,3]]")) as Resultado.Exito<Valor>).valor as Valor.Matriz
        assertEquals(listOf(1.0, 2.0, 2.0, 3.0), m.aArray().toList())
        // y' = y^2 x/(1+y), con t en lugar de x (la variable de las EDO); la prima, de la barra
        val edo = teclear("y'=y^2 t÷(1+y)", prima = true)
        val sistema = (ParserSistema.analizar(edo, Contexto()) as Analizado.Ok).valor
        val dy = DoubleArray(1)
        sistema.campo.evaluar(2.0, doubleArrayOf(1.0), dy)
        assertEquals(1.0, dy[0], 1e-15)
        assertEquals(1, sistema.dimension)
        val segundo = teclear("x''=−x−0.1x'", prima = true)
        assertTrue(segundo, ParserSistema.analizar(segundo, Contexto()) is Analizado.Ok)
    }

    @Test
    fun `otras expresiones con letras se escriben sin salir de ABC`() {
        val interprete = Interprete()
        val ejemplos = mapOf(
            "precio_A=4" to 4.0,
            "A=[1,2;3,4]" to null,
            "A[1,2]+A[2,1]" to 5.0,
            "g(t)=e^(−t)×cos(2π t)" to null,
            "g(0)" to 1.0,
            "50%+5!" to 120.5,
            "Ans−0.5" to 120.0,
            "max(3, 7)÷2" to 3.5,
            "3{km÷h}→{m÷s}" to null,
            "_c÷299792458{m÷s}" to 1.0,
            "sqrt(16)+log(100)" to 6.0,
            "nCr(5,2)" to 10.0,
            "1.5e3" to 1500.0,
        )
        for ((texto, esperado) in ejemplos) {
            val escrito = teclear(texto)
            assertEquals(texto, escrito)
            val r = interprete.ejecutar(escrito)
            assertTrue("$texto: $r", r is Resultado.Exito<*>)
            if (esperado != null) assertEquals(texto, esperado, numero(r), 1e-12)
        }
    }

    @Test
    fun `con las mayusculas solo cambian las letras`() {
        val pequenas = abc()
        val grandes = abc(mayusculas = true)
        for (i in pequenas.indices) for (j in pequenas[i].indices) {
            val a = pequenas[i][j]
            val b = grandes[i][j]
            // las letras (π no, que es la constante, ni C, que borra todo)
            if (a.etiqueta.length == 1 && a.etiqueta[0].isLetter() && a.etiqueta != "π" && a.accion is AccionTecla.Insertar) {
                assertEquals(a.etiqueta.uppercase(), b.etiqueta)
                assertEquals(AccionTecla.Insertar(a.etiqueta.uppercase()), b.accion)
            } else if (a.accion != AccionTecla.Mayusculas) {
                assertEquals(a, b)
            }
        }
        assertEquals("las 27 letras", 27, pequenas.flatten().count { it.etiqueta.length == 1 && it.etiqueta[0].isLetter() && it.etiqueta != "π" && it.accion is AccionTecla.Insertar })
    }
}
