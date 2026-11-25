package es.rafael.calcnumerica.nativa.ui.teclado

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisposicionTecladoTest {
    @Test
    fun `cada familia tiene 42 teclas en 7 filas de 6 (ABC, 7 filas de 10 desde la fase 18D)`() {
        for (f in FamiliaTeclas.entries.filter { it != FamiliaTeclas.ABC }) {
            val filas = DisposicionTeclado.filas(f, listOf("f", "g"))
            assertEquals("filas de $f", 7, filas.size)
            assertTrue("columnas de $f", filas.all { it.size == 6 })
            assertEquals(42, filas.sumOf { it.size })
        }
    }

    @Test
    fun `hay 12 familias y cada una cambia las teclas cientificas`() {
        assertEquals(13, FamiliaTeclas.entries.size) // 10 + Polinomios (fase 17B) + Física (fase 17H) + Teoría (fase 21C)
        val cientificas = FamiliaTeclas.entries.associateWith { f ->
            DisposicionTeclado.filas(f, listOf("f", "g")).take(2).flatten().map { it.etiqueta }
        }
        for (a in FamiliaTeclas.entries) for (b in FamiliaTeclas.entries) {
            if (a < b) assertNotEquals("$a y $b tienen las mismas teclas científicas", cientificas.getValue(a), cientificas.getValue(b))
        }
    }

    @Test
    fun `las cinco filas inferiores no cambian con la familia (salvo ABC, que es otro teclado)`() {
        val referencia = DisposicionTeclado.filas(FamiliaTeclas.TRIG).drop(2)
        for (f in FamiliaTeclas.entries.filter { it != FamiliaTeclas.ABC }) assertEquals("filas fijas de $f", referencia, DisposicionTeclado.filas(f, listOf("f")).drop(2))
    }

    @Test
    fun `todas las funciones del lenguaje estan en alguna pestana del teclado, con la tecla ⇧ y sin ella`() {
        for (alternativas in listOf(false, true)) {
            // con el teclado alternativo, una función puede estar como tecla o como alternativa de otra (fase 18B)
            val teclas = FamiliaTeclas.entries.flatMap { DisposicionTeclado.filas(it, alternativas = alternativas).flatten() }.flatMap { listOfNotNull(it, it.alternativa) }
            val funciones = teclas.mapNotNull { it.funcion }.toSet()
            val faltan = es.rafael.calcnumerica.nativa.dominio.FuncionesLenguaje.TODAS
                // los métodos numéricos (fase 19A) y las funciones especiales (19D) están solo en «Todas f(x)», como pide el plan
                .filter {
                    it.grupo !in setOf(
                        es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.CONSTANTES, es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.FISICA,
                        es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.METODOS, es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.ESPECIALES,
                        es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.VECTORES, es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.ALEATORIOS, es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.INCERTIDUMBRE,
                        // fase 21A: la lógica (comparaciones, if, piecewise…) se inserta desde «Todas f(x)» → Lógica
                        es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.LOGICA,
                        // fase 21C: los bits están en «Teoría» solo con la ⇧ (y en «Todas f(x)»)
                        *(if (alternativas) emptyArray() else arrayOf(es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.BITS)),
                        // fase 21D: ulp, nextup y nextdown, solo en «Todas f(x)» (el laboratorio es un módulo)
                        es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.COMA_FLOTANTE,
                        // fase 21K: las distribuciones (pdf, cdf e inversa), solo en «Todas f(x)»
                        es.rafael.calcnumerica.nativa.dominio.GrupoFuncion.DISTRIBUCIONES,
                    )
                }
                // fase 28D: expm, sqrtm y logm están en Matrices solo con la ⇧ (y en «Todas f(x)»)
                .filter { alternativas || it.nombre !in setOf("expm", "sqrtm", "logm") }
                .map { it.nombre }.filter { it !in funciones }
            assertTrue("funciones sin tecla (alternativas = $alternativas): $faltan", faltan.isEmpty())
            // y las constantes: π y e entre las fijas, i en Complejos o como alternativa de π
            val etiquetas = teclas.map { it.etiqueta }.toSet()
            assertTrue(etiquetas.containsAll(listOf("π", "e", "i")))
            // las constantes físicas: sin la ⇧, las 9 de siempre; con ella, las 18
            val fisicas = etiquetas.filter { it.startsWith("_") && it.length > 1 }
            assertEquals("constantes físicas con alternativas = $alternativas: $fisicas", if (alternativas) 18 else 9, fisicas.size)
        }
    }

    /** Lo que escribe una tecla (o `null` si no escribe nada: edición, ⇧). */
    private fun escribe(t: Tecla): String? = (t.accion as? AccionTecla.Insertar)?.texto?.takeIf { it.isNotEmpty() }

    @Test
    fun `con la tecla ⇧ ninguna familia repite lo que escribe una tecla o una alternativa`() {
        // fase 18B (pedido al probar la 18A): lo que ya es la alternativa de una tecla no ocupa además una tecla propia; tampoco dos alternativas iguales
        for (f in FamiliaTeclas.entries.filter { it != FamiliaTeclas.ABC }) {
            val teclas = DisposicionTeclado.filas(f, listOf("f", "g"), listOf("a")).flatten()
            val textos = teclas.flatMap { listOfNotNull(it, it.alternativa) }.mapNotNull { escribe(it) }
            val repetidos = textos.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            assertTrue("en $f se repite: $repetidos", repetidos.isEmpty())
        }
    }

    @Test
    fun `con la tecla ⇧ cada tecla cientifica tiene alternativa, y sin ella la disposicion es la de antes`() {
        for (f in FamiliaTeclas.entries.filter { it !in listOf(FamiliaTeclas.ABC, FamiliaTeclas.MIS_FX, FamiliaTeclas.MIS_VAR) }) {
            val cientificas = DisposicionTeclado.filas(f).take(2).flatten()
            assertTrue("en $f hay teclas científicas sin alternativa: ${cientificas.filter { it.alternativa == null }.map { it.etiqueta }}", cientificas.all { it.alternativa != null })
        }
        // sin el teclado alternativo vuelven las de siempre (asin tiene su tecla: sin la ⇧ no habría otra forma de escribirlo)
        val trig = DisposicionTeclado.filas(FamiliaTeclas.TRIG, alternativas = false).take(2).flatten().map { it.etiqueta }
        assertEquals(listOf("sin", "cos", "tan", "asin", "acos", "atan", "atan2", "deg", "rad", "hypot", "abs", "sqrt"), trig)
        val matrices = DisposicionTeclado.filas(FamiliaTeclas.MATRICES, alternativas = false).take(2).flatten().map { it.etiqueta }
        assertTrue(matrices.containsAll(listOf("[", "]", ";", "[[", "]]")))
    }

    @Test
    fun `matrices tiene sus funciones y lo necesario para escribir una matriz`() {
        val cientificas = DisposicionTeclado.filas(FamiliaTeclas.MATRICES, alternativas = false).take(2).flatten()
        assertEquals(listOf("det", "trace", "rank", "cond", "matnorm"), cientificas.mapNotNull { it.funcion })
        assertTrue(cientificas.map { it.etiqueta }.containsAll(listOf("[", "]", ";", "^-1")))
        // con la ⇧ (fase 18B): [ ] y ; son las alternativas de ( ) y +, y [[ ]] una tecla con su alternativa
        val conAlternativas = DisposicionTeclado.filas(FamiliaTeclas.MATRICES).flatten().flatMap { listOfNotNull(it, it.alternativa) }.map { it.etiqueta }
        assertTrue(conAlternativas.containsAll(listOf("det", "trace", "rank", "cond", "matnorm", "^-1", "[[", "]]", "[", "]", ";")))
        assertEquals(AccionTecla.Insertar("^-1"), cientificas.first { it.etiqueta == "^-1" }.accion)
    }

    @Test
    fun `mis variables muestra las variables del usuario`() {
        val cientificas = DisposicionTeclado.filas(FamiliaTeclas.MIS_VAR, misVariables = listOf("precio", "A")).take(2).flatten()
        assertEquals(listOf("precio", "A"), cientificas.filter { it.activa }.map { it.etiqueta })
        assertEquals(AccionTecla.Insertar("precio"), cientificas[0].accion)
        assertEquals(10, cientificas.count { !it.activa })
    }

    @Test
    fun `ABC tiene las 27 letras, el guion bajo, mayusculas y borrar`() {
        // fase 18D: en QWERTY, en las filas 1 a 3 (la 0 son las cifras)
        val letras = DisposicionTeclado.filas(FamiliaTeclas.ABC).drop(1).take(3).flatten()
        val insertan = letras.mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }
        assertEquals(("qwertyuiopasdfghjklñzxcvbnm").map { it.toString() } + "_", insertan)
        assertTrue(letras.any { it.accion == AccionTecla.Mayusculas })
        assertTrue(letras.any { it.accion == AccionTecla.Borrar })
        // con mayúsculas, las letras se ven y se escriben en mayúscula
        val grandes = DisposicionTeclado.filas(FamiliaTeclas.ABC, mayusculas = true).drop(1).take(3).flatten().mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }
        assertEquals(("QWERTYUIOPASDFGHJKLÑZXCVBNM").map { it.toString() } + "_", grandes)
    }

    @Test
    fun `menor y mayor - teclas propias en ABC y con la shift sobre la coma y el punto`() {
        // pedido al probar la 21A: las comparaciones se escriben desde los dos teclados
        val abc = DisposicionTeclado.filas(FamiliaTeclas.ABC).flatten().mapNotNull { (it.accion as? AccionTecla.Insertar)?.texto }
        assertTrue("<" in abc && ">" in abc)
        assertTrue(DisposicionTeclado.filas(FamiliaTeclas.ABC).all { fila -> fila.sumOf { it.ancho } == DisposicionTeclado.COLUMNAS_ABC })
        for (f in FamiliaTeclas.entries.filter { it != FamiliaTeclas.ABC }) {
            assertEquals(AccionTecla.Insertar("<"), tecla(f, ",").alternativa?.accion)
            assertEquals(AccionTecla.Insertar(">"), tecla(f, ".").alternativa?.accion)
        }
    }

    @Test
    fun `las teclas fijas cubren cifras e operadores parentesis edicion Ans y pi`() {
        for (alternativas in listOf(true, false)) {
            val etiquetas = DisposicionTeclado.filas(FamiliaTeclas.TRIG, alternativas = alternativas).drop(2).flatten().map { it.etiqueta }
            assertEquals("no hay teclas repetidas en las filas fijas", etiquetas.size, etiquetas.toSet().size)
            assertEquals(30, etiquetas.size)
            assertTrue(etiquetas.containsAll(("0123456789").map { it.toString() }))
            assertTrue(etiquetas.containsAll(listOf("e", "+", "−", "×", "÷", "^", "(", ")", ".", ",", "⌫", "C", "←", "→", "Ans", "π", "!", "=", "x")))
            // fase 18A: con el teclado alternativo, ⇧ ocupa el sitio de % (que pasa a ser la alternativa de !)
            assertEquals(if (alternativas) "⇧" else "%", DisposicionTeclado.filas(FamiliaTeclas.TRIG, alternativas = alternativas).last()[3].etiqueta)
        }
    }

    // ---------- fase 18A: tecla ⇧ y alternativas ----------

    private fun tecla(familia: FamiliaTeclas, etiqueta: String, alternativas: Boolean = true) =
        DisposicionTeclado.filas(familia, alternativas = alternativas).flatten().first { it.etiqueta == etiqueta }

    @Test
    fun `la tecla shift ocupa el sitio del porcentaje, que es la alternativa de la exclamacion`() {
        val ultima = DisposicionTeclado.filas(FamiliaTeclas.TRIG).last()
        assertEquals(listOf("←", "→", "!", "⇧", "=", "x"), ultima.map { it.etiqueta })
        assertEquals(AccionTecla.Alternativa, ultima[3].accion)
        assertEquals(AccionTecla.Insertar("%"), ultima[2].alternativa?.accion)
        // en todas las familias menos ABC, que desde la fase 18D tiene una tecla para cada cosa
        for (f in FamiliaTeclas.entries.filter { it != FamiliaTeclas.ABC }) assertEquals("⇧ en $f", AccionTecla.Alternativa, DisposicionTeclado.filas(f, listOf("f")).last()[3].accion)
        // sin el teclado alternativo, todo como antes de la fase 18A: % en su sitio y ninguna alternativa
        val sin = DisposicionTeclado.filas(FamiliaTeclas.TRIG, alternativas = false)
        assertEquals(listOf("←", "→", "!", "%", "=", "x"), sin.last().map { it.etiqueta })
        for (f in FamiliaTeclas.entries) {
            val teclas = DisposicionTeclado.filas(f, listOf("f"), alternativas = false).flatten()
            assertTrue("alternativas en $f sin el teclado alternativo", teclas.all { it.alternativa == null })
            assertTrue("⇧ en $f sin el teclado alternativo", teclas.none { it.accion == AccionTecla.Alternativa })
        }
    }

    @Test
    fun `alternativas de las teclas fijas`() {
        val esperadas = mapOf(
            "(" to AccionTecla.Insertar("["), ")" to AccionTecla.Insertar("]"), "×" to AccionTecla.Insertar("{"), "÷" to AccionTecla.Insertar("}"),
            "+" to AccionTecla.Insertar(";"), "−" to AccionTecla.Insertar("_"), "Ans" to AccionTecla.Insertar("→{"), "^" to AccionTecla.Insertar("sqrt("),
            "π" to AccionTecla.Insertar("i"), "!" to AccionTecla.Insertar("%"), "x" to AccionTecla.Insertar("y"), "," to AccionTecla.Insertar("<"), "." to AccionTecla.Insertar(">"),
            "←" to AccionTecla.Inicio, "→" to AccionTecla.Fin,
        )
        val fijas = DisposicionTeclado.filas(FamiliaTeclas.TRIG).drop(2).flatten()
        for (t in fijas) {
            assertEquals("alternativa de «${t.etiqueta}»", esperadas[t.etiqueta], t.alternativa?.accion)
        }
        // el √ se ve como √ y escribe sqrt(
        assertEquals("√", tecla(FamiliaTeclas.TRIG, "^").alternativa?.etiqueta)
    }

    @Test
    fun `las alternativas de las cientificas son la inversa o la pareja natural`() {
        fun alt(f: FamiliaTeclas, etiqueta: String) = DisposicionTeclado.filas(f).take(2).flatten().first { it.etiqueta == etiqueta }.alternativa?.accion
        val esperadas = listOf(
            Triple(FamiliaTeclas.TRIG, "sin", "asin("), Triple(FamiliaTeclas.TRIG, "cos", "acos("), Triple(FamiliaTeclas.TRIG, "tan", "atan("),
            Triple(FamiliaTeclas.TRIG, "deg", "rad("), Triple(FamiliaTeclas.TRIG, "sinh", "asinh("), Triple(FamiliaTeclas.TRIG, "exp", "ln("),
            Triple(FamiliaTeclas.HIPERB, "sinh", "asinh("), Triple(FamiliaTeclas.HIPERB, "cosh", "acosh("), Triple(FamiliaTeclas.HIPERB, "exp", "ln("),
            Triple(FamiliaTeclas.HIPERB, "log", "10^"), Triple(FamiliaTeclas.HIPERB, "log2", "2^"),
            Triple(FamiliaTeclas.POT_LOG, "^2", "^3"), Triple(FamiliaTeclas.POT_LOG, "cbrt", "root("), Triple(FamiliaTeclas.POT_LOG, "exp", "ln("),
            Triple(FamiliaTeclas.COMPLEJOS, "re", "im("), Triple(FamiliaTeclas.COMPLEJOS, "abs", "arg("), Triple(FamiliaTeclas.ENTEROS, "floor", "ceil("),
            Triple(FamiliaTeclas.ENTEROS, "mod", "rem("), Triple(FamiliaTeclas.ENTEROS, "max", "min("), Triple(FamiliaTeclas.ENTEROS, "nCr", "nPr("),
            Triple(FamiliaTeclas.ESTAD, "mean", "median("), Triple(FamiliaTeclas.ESTAD, "std", "var("), Triple(FamiliaTeclas.ESTAD, "normcdf", "norminv("),
            Triple(FamiliaTeclas.ESTAD, "tcdf", "tinv("), Triple(FamiliaTeclas.POLINOMIOS, "polyder", "polyint("), Triple(FamiliaTeclas.POLINOMIOS, "polymul", "polydiv("),
            Triple(FamiliaTeclas.POLINOMIOS, "sum", "prod("), Triple(FamiliaTeclas.MATRICES, "[[", "]]"), Triple(FamiliaTeclas.FISICA, "_kB", "_R"),
            Triple(FamiliaTeclas.FISICA, "_e", "_F"), Triple(FamiliaTeclas.FISICA, "_NA", "_u"), Triple(FamiliaTeclas.FISICA, "_me", "_mp"),
        )
        for ((f, etiqueta, texto) in esperadas) assertEquals("$etiqueta en $f", AccionTecla.Insertar(texto), alt(f, etiqueta))
        // Mis f/x, Mis variables y las letras de ABC no tienen alternativas (ABC ya tiene sus mayúsculas)
        assertTrue(DisposicionTeclado.filas(FamiliaTeclas.MIS_FX, listOf("f", "g")).take(2).flatten().all { it.alternativa == null })
        assertTrue(DisposicionTeclado.filas(FamiliaTeclas.MIS_VAR, misVariables = listOf("a")).take(2).flatten().all { it.alternativa == null })
        assertTrue(DisposicionTeclado.filas(FamiliaTeclas.ABC).flatten().all { it.alternativa == null })
    }

    @Test
    fun `toda alternativa es distinta de su tecla y se acepta en el lenguaje`() {
        val interprete = Interprete()
        var cuantas = 0
        for (f in FamiliaTeclas.entries) for (t in DisposicionTeclado.filas(f, listOf("f")).flatten()) {
            val a = t.alternativa ?: continue
            cuantas++
            assertNotEquals("la alternativa de «${t.etiqueta}» en $f es la misma tecla", t.accion, a.accion)
            assertTrue(a.etiqueta.isNotBlank())
            assertEquals("una alternativa no tiene a su vez alternativa", null, a.alternativa)
            val nombre = a.funcion ?: continue
            val error = (interprete.ejecutar(nombre) as? Resultado.Fallo)?.error as? ErrorNumerico.EvaluacionFallida
            assertTrue("«$nombre» (alternativa de «${t.etiqueta}») no es una función del lenguaje", error != null && "es una función" in error.detalle)
        }
        assertTrue("pocas alternativas: $cuantas", cuantas >= 60)
        // las alternativas que no son funciones, en una expresión
        val ejemplos = mapOf(
            "[" to "[1,2]", "{" to "3{m}", ";" to "[1;2]", "_" to "_c", "→{" to "3{km} →{m}", "i" to "2i", "%" to "50%", "y" to "y=2",
            "10^" to "10^2", "2^" to "2^3", "^3" to "2^3", "^2" to "3^2", "_R" to "_R", "_F" to "_F", "_u" to "_u", "_mp" to "_mp",
        )
        for ((_, expresion) in ejemplos) assertTrue(expresion, interprete.ejecutar(expresion) is Resultado.Exito<*>)
    }

    @Test
    fun `en ABC las mayusculas son la tecla ⇪, para no confundirla con ⇧`() {
        val letras = DisposicionTeclado.filas(FamiliaTeclas.ABC).flatten()
        assertEquals("⇪", letras.first { it.accion == AccionTecla.Mayusculas }.etiqueta)
    }

    @Test
    fun `efectiva elige la alternativa solo si la hay y la tecla ⇧ esta activa`() {
        val sin = tecla(FamiliaTeclas.TRIG, "sin")
        assertEquals(sin, sin.efectiva(false))
        assertEquals(AccionTecla.Insertar("asin("), sin.efectiva(true).accion)
        val siete = tecla(FamiliaTeclas.TRIG, "7")
        assertEquals(siete, siete.efectiva(true))
    }

    @Test
    fun `la tecla e esta siempre, para la constante, los resultados e1 e2 y la notacion cientifica`() {
        val interprete = Interprete()
        for (f in FamiliaTeclas.entries) {
            assertTrue("falta la «e» en $f", DisposicionTeclado.filas(f).flatten().any { it.etiqueta == "e" && it.accion == AccionTecla.Insertar("e") })
        }
        fun valor(t: String) = ((interprete.ejecutar(t) as Resultado.Exito<Valor>).valor as Valor.Escalar).valor
        assertEquals(Math.E, valor("e"), 0.0)
        assertEquals(0.1, valor("1e-1"), 0.0)
        assertEquals(Math.E, valor("e1"), 0.0)
    }

    @Test
    fun `toda tecla de funcion existe en el lenguaje (y solo se escribe con parentesis)`() {
        val interprete = Interprete()
        // las teclas y sus alternativas, con el teclado alternativo y sin él
        val funciones = listOf(true, false)
            .flatMap { alternativas -> FamiliaTeclas.entries.flatMap { DisposicionTeclado.filas(it, alternativas = alternativas).flatten() } }
            .flatMap { listOfNotNull(it, it.alternativa) }
            .mapNotNull { it.funcion }
            .toSet()
        assertTrue("pocas funciones: $funciones", funciones.size >= 40)
        for (nombre in funciones) {
            val r = interprete.ejecutar(nombre)
            val error = (r as? Resultado.Fallo)?.error as? ErrorNumerico.EvaluacionFallida
            assertTrue("«$nombre» no es una función del lenguaje: $r", error != null && "es una función" in error.detalle)
        }
    }

    @Test
    fun `todas las teclas de simbolo se aceptan en una expresion`() {
        val interprete = Interprete()
        val ejemplos = mapOf(
            "e" to "2e", "i" to "2i", "π" to "2π", "^2" to "3^2", "!" to "3!", "%" to "50%", "Ans" to "2",
            // fase 17H: las teclas de Física, en el orden en que se pulsan
            "{" to "3{km/h}", "→{" to "3{km/h} →{m/s}", "_c" to "_c*2{s}", "_hbar" to "_hbar", "_kB" to "_kB*300{K}", "_NA" to "_NA", "_G" to "_G", "_me" to "_me",
            "_g0" to "_g0", "_e" to "_e", "_h" to "_h",
        )
        for ((tecla, expresion) in ejemplos) {
            assertTrue("$tecla → $expresion", interprete.ejecutar(expresion) is Resultado.Exito<*>)
        }
        assertTrue("la coma suelta es un error de sintaxis, no un valor", interprete.ejecutar("2×3÷1−1+0.5,") is Resultado.Fallo)
        assertEquals(Valor.Escalar(5.0).valor, ((interprete.ejecutar("2×3÷1−1") as Resultado.Exito<Valor>).valor as Valor.Escalar).valor, 0.0)
    }

    @Test
    fun `Mis f x muestra las funciones del usuario y deja el resto desactivado`() {
        val filas = DisposicionTeclado.filas(FamiliaTeclas.MIS_FX, listOf("f", "g", "area"))
        val cientificas = filas.take(2).flatten()
        assertEquals(12, cientificas.size)
        assertEquals(listOf("f", "g", "area"), cientificas.filter { it.activa }.map { it.etiqueta })
        assertEquals(9, cientificas.count { !it.activa })
        assertEquals(AccionTecla.Insertar("area("), cientificas[2].accion)
        assertFalse(cientificas.last().activa)
        assertEquals(12, DisposicionTeclado.filas(FamiliaTeclas.MIS_FX, List(25) { "f$it" }).take(2).flatten().count { it.activa })
    }

    @Test
    fun `los perfiles ofrecen 11 familias sin repetir y abren con la suya`() {
        for (p in PerfilTeclado.entries) {
            assertEquals(12, p.orden.size) // fase 21C: dos filas de 6 llenas
            assertEquals(12, p.orden.toSet().size)
            assertEquals(p.inicial, p.orden.first())
            // Física solo en «Ciencias», que deja fuera Polinomios (decisión de la fase 17H: las pestañas siguen en dos filas de 6)
            val fuera = if (p == PerfilTeclado.CIENCIAS) FamiliaTeclas.POLINOMIOS else FamiliaTeclas.FISICA
            assertEquals(FamiliaTeclas.entries.toSet() - fuera, p.orden.toSet())
        }
        // todas las teclas de Física están en el teclado de Ciencias
        assertEquals(FamiliaTeclas.FISICA, PerfilTeclado.CIENCIAS.inicial)
    }
}
