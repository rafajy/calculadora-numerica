package es.rafael.calcnumerica.core.expr

import java.lang.Math
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VariablesTest {
    private val i = Interprete()

    @Test
    fun `a=3 y b=a^2+1 dan b=10`() {
        assertEquals(3.0, i.escalar("a=3"), "asignar devuelve el valor asignado")
        assertEquals(10.0, i.escalar("b = a^2 + 1"))
        assertEquals(10.0, i.escalar("b"))
    }

    @Test
    fun `varias sentencias en una linea devuelven la ultima`() {
        assertEquals(10.0, i.escalar("a=3; b=a^2+1"))
        assertEquals(10.0, i.escalar("b"))
        assertEquals(7.0, i.escalar("2; 3; 7;"), "un punto y coma final es válido")
    }

    @Test
    fun `las variables son vivas al cambiar lo que usan`() {
        i.valor("a=3; b=a+1")
        assertEquals(4.0, i.escalar("b"))
        i.valor("a=10")
        assertEquals(11.0, i.escalar("b"), "b se recalcula porque depende de a")
        assertEquals(22.0, i.escalar("c = b*2"))
        i.valor("a=20")
        assertEquals(42.0, i.escalar("c"), "c sigue a b, que sigue a a")
    }

    @Test
    fun `reasignar una variable independiente la sustituye`() {
        i.valor("a=1; a=2")
        assertEquals(2.0, i.escalar("a"))
        assertEquals(listOf("a"), i.contexto.nombresVariables())
    }

    @Test
    fun `una variable puede guardar un vector o una matriz`() {
        i.valor("v=[1,2,3]; M=[[1,2],[3,4]]")
        assertEquals(vector(1.0, 2.0, 3.0), i.valor("v"))
        assertEquals(matriz(2, 2, 1.0, 2.0, 3.0, 4.0), i.valor("M"))
        assertEquals(vector(2.0, 4.0, 6.0), i.valor("2v"))
    }

    @Test
    fun `los nombres distinguen mayusculas y las letras griegas valen`() {
        i.valor("A=1; a=2; α=3")
        assertEquals(1.0, i.escalar("A"))
        assertEquals(2.0, i.escalar("a"))
        assertEquals(3.0, i.escalar("α"))
        i.valor("E=5; I=7")
        assertEquals(5.0, i.escalar("E"), "E no es la constante e")
        assertEquals(7.0, i.escalar("I"), "I no es la unidad imaginaria")
    }

    @Test
    fun `una asignacion fallida no cambia nada`() {
        i.valor("a=3")
        assertIs<ErrorNumerico.EvaluacionFallida>(i.error("a=1/0"))
        assertEquals(3.0, i.escalar("a"))
        assertIs<ErrorNumerico.NombreNoDefinido>(i.error("c=zz+1"))
        assertEquals(listOf("a"), i.contexto.nombresVariables())
    }

    @Test
    fun `en una secuencia que falla se conservan las anteriores y se detiene en la que falla`() {
        val e = i.error("a=1; b=1/0; c=3")
        assertIs<ErrorNumerico.EvaluacionFallida>(e)
        assertEquals(listOf("a"), i.contexto.nombresVariables())
    }

    @Test
    fun `valorDe evalua una variable sin tocar el historial`() {
        i.valor("a=3; b=a*2")
        val antes = i.contexto.numeroResultados
        assertEquals(6.0, (i.valorDe("b") as Valor.Escalar).valor)
        assertNull(i.valorDe("noexiste"))
        assertEquals(antes, i.contexto.numeroResultados)
    }
}

class VariablesReservadasTest {
    private val i = Interprete()

    @Test
    fun `no se pueden asignar constantes ni Ans ni los resultados de sesion`() {
        for (nombre in listOf("pi", "e", "i", "Ans", "e1", "e12")) {
            val e = assertIs<ErrorNumerico.ExpresionInvalida>(i.error("$nombre=3"), nombre)
            assertEquals(0, e.posicion)
            assertTrue("reservad" in e.mensaje, e.mensaje)
        }
    }

    @Test
    fun `no se pueden usar nombres de funciones integradas`() {
        assertTrue("función" in assertIs<ErrorNumerico.ExpresionInvalida>(i.error("sin=2")).mensaje)
        assertTrue("reservad" in assertIs<ErrorNumerico.ExpresionInvalida>(i.error("max(x)=x")).mensaje)
        assertTrue("reservad" in assertIs<ErrorNumerico.ExpresionInvalida>(i.error("f(pi)=pi")).mensaje)
    }

    @Test
    fun `un nombre no puede ser variable y funcion a la vez`() {
        i.valor("f(x)=x; a=3")
        assertTrue("función" in assertIs<ErrorNumerico.ExpresionInvalida>(i.error("f=3")).mensaje)
        assertTrue("variable" in assertIs<ErrorNumerico.ExpresionInvalida>(i.error("a(x)=x")).mensaje)
    }

    @Test
    fun `e seguido de cifras es un resultado de sesion pero ex o e_1 son nombres normales`() {
        i.valor("ex=4; e_1=5; e1a=6")
        assertEquals(4.0, i.escalar("ex"))
        assertEquals(5.0, i.escalar("e_1"))
        assertEquals(6.0, i.escalar("e1a"))
    }
}

class SesionYAnsTest {
    private val i = Interprete()

    @Test
    fun `Ans y e1 e2 e3 guardan los resultados de la sesion`() {
        assertEquals(5.0, i.escalar("2+3"))
        assertEquals(10.0, i.escalar("Ans*2"))
        assertEquals(10.0, i.escalar("Ans"))
        assertEquals(15.0, i.escalar("e1+e2"))
        assertEquals(4, i.contexto.numeroResultados, "cada expresión evaluada es un resultado de sesión")
        assertEquals(5.0, (i.contexto.resultadoDeSesion(1) as Valor.Escalar).valor)
        assertEquals(10.0, (i.contexto.resultadoDeSesion(2) as Valor.Escalar).valor)
    }

    @Test
    fun `antes de cualquier resultado Ans y e1 no existen`() {
        for (texto in listOf("Ans", "e1")) {
            val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error(texto), texto)
            assertTrue("todavía no hay" in e.mensaje, e.mensaje)
        }
    }

    @Test
    fun `un resultado de sesion que no existe indica cuantos hay`() {
        i.valor("1; 2; 3")
        assertTrue("hay 3" in assertIs<ErrorNumerico.EvaluacionFallida>(i.error("e5")).mensaje)
        assertTrue("e1" in assertIs<ErrorNumerico.EvaluacionFallida>(i.error("e0")).mensaje)
    }

    @Test
    fun `las asignaciones tambien son resultados, los errores y las definiciones de funcion no`() {
        i.valor("a=3")
        assertEquals(1, i.contexto.numeroResultados)
        assertEquals(3.0, (i.contexto.ans as Valor.Escalar).valor)
        i.error("1/0")
        assertEquals(1, i.contexto.numeroResultados)
        i.valor("f(x)=x")
        assertEquals(1, i.contexto.numeroResultados)
        assertEquals(3.0, (i.contexto.ans as Valor.Escalar).valor)
    }

    @Test
    fun `una variable que usa Ans guarda el valor en ese momento (instantanea)`() {
        i.valor("5; r = Ans*2")
        assertEquals(10.0, i.escalar("r"))
        i.valor("1")
        assertEquals(10.0, i.escalar("r"), "r no cambia aunque Ans cambie")
        i.valor("100; b = e1 + 1")
        assertEquals(6.0, i.escalar("b"), "e1 sigue siendo 5; b es una instantánea")
        i.valor("200")
        assertEquals(6.0, i.escalar("b"))
    }

    @Test
    fun `las funciones no pueden depender de Ans ni de e1`() {
        i.valor("5")
        assertTrue("Ans" in assertIs<ErrorNumerico.ExpresionInvalida>(i.error("f(x)=x+Ans")).mensaje)
        assertTrue("Ans" in assertIs<ErrorNumerico.ExpresionInvalida>(i.error("g(x)=x*e1")).mensaje)
    }

    @Test
    fun `guardar un resultado en una variable conserva toda la precision`() {
        i.valor("0.1+0.2")
        assertNull(i.contexto.definirConstante("r", assertIs<Valor.Escalar>(i.contexto.ans)))
        assertEquals(0.30000000000000004, i.escalar("r"))
        assertEquals(0.6000000000000001, i.escalar("2r"))
    }

    @Test
    fun `definirConstante valida el nombre y el valor`() {
        val c = i.contexto
        assertNull(c.definirConstante("r", Valor.Escalar(2.5)))
        assertEquals(5.0, i.escalar("2*r"))
        assertNull(c.definirConstante("M", Valor.Matriz(1, 2, doubleArrayOf(1.0, 2.0))))
        assertIs<ErrorNumerico.ExpresionInvalida>(c.definirConstante("pi", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ExpresionInvalida>(c.definirConstante("2x", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ExpresionInvalida>(c.definirConstante("", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ExpresionInvalida>(c.definirConstante("a b", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ResultadoNoFinito>(c.definirConstante("n", Valor.Escalar(Double.NaN)))
        assertIs<ErrorNumerico.ResultadoNoFinito>(c.definirConstante("n", Valor.Escalar(Double.POSITIVE_INFINITY)))
    }

    @Test
    fun `cada resultado exitoso cumple el formato comun`() {
        val r = assertIs<Resultado.Exito<Valor>>(i.ejecutar("1+2*3"))
        assertEquals(MetodoId.EVALUAR_EXPRESION, r.metodo)
        assertEquals(CriterioParada.MetodoDirecto, r.criterioParada)
        assertEquals(7.0, (r.valor as Valor.Escalar).valor)
        assertTrue(r.evaluaciones >= 5, "se cuentan los nodos evaluados: ${r.evaluaciones}")
    }

    @Test
    fun `un error de sintaxis llega como Fallo tipado`() {
        val f = assertIs<Resultado.Fallo>(i.ejecutar("2+*3"))
        assertEquals(2, assertIs<ErrorNumerico.ExpresionInvalida>(f.error).posicion)
    }
}

class FuncionesDeUsuarioTest {
    private val i = Interprete()

    @Test
    fun `f(x)=x^2+1 y f(3) da 10`() {
        assertEquals(10.0, i.escalar("f(x)=x^2+1; f(3)"))
        assertEquals(10.0, i.escalar("f(3)"))
    }

    @Test
    fun `se puede guardar el resultado en r y reutilizarlo`() {
        i.valor("f(x)=x^2+1")
        val r = i.valor("f(3)")
        assertNull(i.contexto.definirConstante("r", r))
        assertEquals(20.0, i.escalar("2*r"))
    }

    @Test
    fun `varios argumentos`() {
        assertEquals(24.0, i.escalar("g(x,y,a)=a*x*y; g(2,3,4)"))
        assertEquals(3.0, i.escalar("h()=3; h()"))
    }

    @Test
    fun `las funciones pueden llamarse entre si`() {
        assertEquals(8.0, i.escalar("f(x)=x+1; g(x)=f(x)*2; g(3)"))
    }

    @Test
    fun `redefinir una funcion actualiza a las que la usan`() {
        i.valor("f(x)=x+1; g(x)=f(x)*2")
        assertEquals(4.0, i.escalar("g(1)"))
        i.valor("f(x)=x+10")
        assertEquals(22.0, i.escalar("g(1)"))
    }

    @Test
    fun `los parametros ocultan a las variables del mismo nombre`() {
        i.valor("x=100; f(x)=x+1")
        assertEquals(3.0, i.escalar("f(2)"))
        assertEquals(100.0, i.escalar("x"))
    }

    @Test
    fun `las variables globales de una funcion son vivas`() {
        i.valor("k=2; f(x)=k*x")
        assertEquals(10.0, i.escalar("f(5)"))
        i.valor("k=3")
        assertEquals(15.0, i.escalar("f(5)"))
    }

    @Test
    fun `definir una funcion devuelve su descripcion y escribir su nombre tambien`() {
        val esperado = Valor.FuncionDefinida("f", listOf("x"), "x^2+1")
        assertEquals(esperado, i.valor("f(x) = x^2+1"))
        assertEquals(esperado, i.valor("f"))
        assertEquals("f(x) = x^2+1", esperado.descripcion)
        assertEquals(listOf("f"), i.contexto.nombresFunciones())
    }

    @Test
    fun `argumentos que son expresiones, vectores o llamadas`() {
        i.valor("f(x)=x*2; s(v)=v[1]+v[2]")
        assertEquals(14.0, i.escalar("f(3+4)"))
        assertEquals(12.0, i.escalar("f(f(3))"))
        assertEquals(30.0, i.escalar("s([10,20])"))
    }

    @Test
    fun `numero de argumentos incorrecto`() {
        i.valor("f(x)=x; g(x,y)=x")
        for (texto in listOf("f(1,2)", "g(1)", "f()")) {
            val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error(texto), texto)
            assertEquals(0, e.posicion)
            assertTrue("argumento" in e.mensaje, e.mensaje)
        }
    }

    @Test
    fun `una funcion desconocida`() {
        assertEquals(ErrorNumerico.NombreNoDefinido(0, "foo", null), i.error("foo(3)"))
    }

    @Test
    fun `un error dentro de una funcion se senala en la llamada y nombra la funcion`() {
        i.valor("f(x)=1/x; g(x)=f(x)+1")
        val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("2 + f(0)"))
        assertEquals(4, e.posicion, "el carácter de la llamada en lo que escribió el usuario")
        assertTrue("«f»" in e.mensaje && "división por cero" in e.mensaje, e.mensaje)
        val e2 = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("g(0)"))
        assertEquals(0, e2.posicion)
        assertTrue("«g»" in e2.mensaje && "«f»" in e2.mensaje && "división por cero" in e2.mensaje, e2.mensaje)
    }

    @Test
    fun `la definicion se valida al crearla`() {
        val sinVariable = assertIs<ErrorNumerico.NombreNoDefinido>(i.error("f(x)=y+1"))
        assertEquals(5, sinVariable.posicion)
        assertEquals("y", sinVariable.nombre)
        assertEquals(ErrorNumerico.NombreNoDefinido(5, "bar", null), i.error("f(x)=bar(x)"))
        val aridad = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("f(x)=sin(x,2)"))
        assertEquals(5, aridad.posicion)
        assertTrue("argumento" in aridad.mensaje, aridad.mensaje)
        assertTrue(i.contexto.nombresFunciones().isEmpty(), "ninguna definición inválida se guarda")
    }

    @Test
    fun `una funcion no se puede llamar con mas o menos argumentos que los que se le vieron al definir una dependiente`() {
        i.valor("f(x)=x; g(x)=f(x)")
        i.valor("f(x,y)=x+y") // cambia la aridad de f: g queda rota, pero se avisa al usarla
        val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("g(1)"))
        assertTrue("«g»" in e.mensaje && "argumento" in e.mensaje, e.mensaje)
    }
}

class MultiplicacionImplicitaConNombresTest {
    private val i = Interprete()

    @Test
    fun `variable seguida de parentesis es un producto, funcion seguida de parentesis es una llamada`() {
        i.valor("x=3; f(t)=t+1")
        assertEquals(6.0, i.escalar("x(2)"))
        assertEquals(4.0, i.escalar("f(3)"))
        assertEquals(12.0, i.escalar("x f(3)"), "x * f(3)")
        i.valor("a=2")
        assertEquals(6.0, i.escalar("a(a+1)"))
    }

    @Test
    fun `numero y variable`() {
        i.valor("x=3")
        assertEquals(6.0, i.escalar("2x"))
        assertEquals(18.0, i.escalar("2x^2"))
        assertEquals(1.5, i.escalar("1/2x"), "1/2x es (1/2)*x")
        assertEquals(18.0, i.escalar("2x x"), "(2*x)*x con x=3")
    }

    @Test
    fun `una variable no se puede llamar con varios argumentos`() {
        i.valor("a=2")
        assertTrue("variable" in assertIs<ErrorNumerico.EvaluacionFallida>(i.error("a(1,2)")).mensaje)
    }
}

class SugerenciasTest {
    private val i = Interprete()

    private fun sugerencia(texto: String): String? = assertIs<ErrorNumerico.NombreNoDefinido>(i.error(texto), texto).sugerencia

    @Test
    fun `xy se propone como x por y cuando x e y existen`() {
        i.valor("x=2; y=3")
        val e = assertIs<ErrorNumerico.NombreNoDefinido>(i.error("xy"))
        assertEquals(0, e.posicion)
        assertEquals("xy", e.nombre)
        assertEquals("x*y", e.sugerencia)
        assertTrue("¿Quisiste decir x*y?" in e.mensaje, e.mensaje)
    }

    @Test
    fun `la posicion es la del nombre, no la del principio`() {
        i.valor("x=2; y=3")
        val e = assertIs<ErrorNumerico.NombreNoDefinido>(i.error("2xy"))
        assertEquals(1, e.posicion)
        assertEquals("x*y", e.sugerencia)
    }

    @Test
    fun `tambien con constantes y con tres nombres`() {
        i.valor("x=1; y=2; z=3")
        assertEquals("pi*x", sugerencia("pix"))
        assertEquals("x*y*z", sugerencia("xyz"))
        assertEquals("x*x", sugerencia("xx"))
    }

    @Test
    fun `sin sugerencia si algun trozo no existe o si solo hay un nombre desconocido`() {
        i.valor("x=2; y=3")
        assertNull(sugerencia("xyz"))
        assertNull(sugerencia("foo"))
        assertNull(sugerencia("z"))
    }

    @Test
    fun `dentro de una definicion se usan los parametros`() {
        val e = assertIs<ErrorNumerico.NombreNoDefinido>(i.error("f(x,y)=xy+1"))
        assertEquals("x*y", e.sugerencia)
        assertEquals(7, e.posicion)
    }
}

class CiclosTest {
    private val i = Interprete()

    @Test
    fun `a=b se rechaza porque b no existe`() {
        assertEquals(ErrorNumerico.NombreNoDefinido(2, "b", null), i.error("a=b"))
    }

    @Test
    fun `a=3, b=a+1, a=b es un ciclo`() {
        i.valor("a=3; b=a+1")
        assertEquals(ErrorNumerico.DependenciaCircular(listOf("a", "b", "a")), i.error("a=b"))
        assertEquals(3.0, i.escalar("a"), "la definición rechazada no cambia nada")
        assertEquals(4.0, i.escalar("b"))
    }

    @Test
    fun `una variable no puede depender de si misma`() {
        i.valor("a=3")
        assertEquals(ErrorNumerico.DependenciaCircular(listOf("a", "a")), i.error("a=a+1"))
        assertEquals(3.0, i.escalar("a"))
    }

    @Test
    fun `ciclo de tres variables`() {
        i.valor("a=1; b=a; c=b")
        assertEquals(ErrorNumerico.DependenciaCircular(listOf("a", "c", "b", "a")), i.error("a=c"))
    }

    @Test
    fun `ciclo entre funciones`() {
        i.valor("f(x)=x; g(x)=f(x)")
        assertEquals(ErrorNumerico.DependenciaCircular(listOf("f", "g", "f")), i.error("f(x)=g(x)"))
        assertEquals(3.0, i.escalar("g(3)"), "f sigue siendo la identidad")
    }

    @Test
    fun `una funcion no puede llamarse a si misma`() {
        assertEquals(ErrorNumerico.DependenciaCircular(listOf("f", "f")), i.error("f(x)=f(x)+1"))
    }

    @Test
    fun `ciclo entre una funcion y una variable`() {
        i.valor("f(x)=x+1; a=f(2)")
        assertEquals(ErrorNumerico.DependenciaCircular(listOf("f", "a", "f")), i.error("f(x)=a+x"))
    }

    @Test
    fun `un parametro con el nombre de una variable no crea dependencia`() {
        i.valor("a=1; f(a)=a+1")
        assertEquals(6.0, i.escalar("f(5)"))
        i.valor("a=f(2)") // a depende de f; f no depende de a (su 'a' es el parámetro)
        assertEquals(3.0, i.escalar("a"))
    }
}

class EliminarTest {
    private val i = Interprete()

    @Test
    fun `no se elimina lo que otros usan`() {
        i.valor("a=3; b=a+1; f(x)=b*x")
        assertTrue("usan" in assertIs<ErrorNumerico.ProblemaIncompatible>(i.contexto.eliminar("a")).mensaje)
        assertTrue("usan: f" in assertIs<ErrorNumerico.ProblemaIncompatible>(i.contexto.eliminar("b")).mensaje)
        assertNull(i.contexto.eliminar("f"))
        assertNull(i.contexto.eliminar("b"))
        assertNull(i.contexto.eliminar("a"))
        assertTrue(i.contexto.nombresVariables().isEmpty() && i.contexto.nombresFunciones().isEmpty())
        assertIs<ErrorNumerico.NombreNoDefinido>(i.error("a"))
    }

    @Test
    fun `eliminar lo que no existe`() {
        assertIs<ErrorNumerico.NombreNoDefinido>(i.contexto.eliminar("zzz"))
    }
}

class LimitesDeEvaluacionTest {
    @Test
    fun `se puede cancelar una evaluacion`() {
        val i = Interprete()
        val f = assertIs<Resultado.Fallo>(i.ejecutar("1+2+3", ContextoLimitado(Limites.Predeterminados, cancelado = { true })))
        assertEquals(ErrorNumerico.Cancelado, f.error)
    }

    @Test
    fun `un limite de evaluaciones pequeno corta una expresion larga`() {
        val i = Interprete()
        val f = assertIs<Resultado.Fallo>(
            i.ejecutar("1+".repeat(200) + "1", ContextoLimitado(Limites(maxEvaluaciones = 50L, maxTiempoMs = 60_000L, maxCeldas = 10L))),
        )
        assertEquals(ErrorNumerico.LimiteEvaluaciones(50L), f.error)
    }

    @Test
    fun `una cancelacion a mitad de una secuencia deja el estado anterior intacto`() {
        val i = Interprete()
        i.valor("a=1")
        var cancelar = false
        val ctx = ContextoLimitado(Limites.Predeterminados, cancelado = { cancelar })
        cancelar = true
        assertIs<Resultado.Fallo>(i.ejecutar("b=2", ctx))
        assertEquals(listOf("a"), i.contexto.nombresVariables())
    }

    @Test
    fun `una cadena de 40 funciones que se doblan no explota (memoizacion)`() {
        val i = Interprete()
        i.valor("f0(x)=x")
        for (k in 1..40) i.valor("f$k(x)=f${k - 1}(x)+f${k - 1}(x)")
        assertEquals(1099511627776.0, i.escalar("f40(1)"))
    }

    @Test
    fun `una cadena de 50 variables que se doblan tampoco`() {
        val i = Interprete()
        i.valor("v0=1")
        for (k in 1..50) i.valor("v$k=v${k - 1}+v${k - 1}")
        assertEquals(Math.pow(2.0, 50.0), i.escalar("v50"))
    }

    @Test
    fun `hay un limite de profundidad de llamadas`() {
        val i = Interprete()
        i.valor("f1(x)=x+1")
        for (k in 2..250) i.valor("f$k(x)=f${k - 1}(x)+1")
        assertEquals(151.0, i.escalar("f150(1)"))
        val e = assertIs<ErrorNumerico.EvaluacionFallida>(i.error("f250(1)"))
        assertTrue("profundidad" in e.mensaje, e.mensaje)
    }

    @Test
    fun `evaluar una entrada vacia es un error de sintaxis`() {
        assertNotNull(assertIs<ErrorNumerico.ExpresionInvalida>(Interprete().error("")))
    }

    @Test
    fun `el modo simple actualiza Ans sin consumir numeros e`() {
        val i = Interprete()
        assertIs<Resultado.Exito<Valor>>(i.ejecutar("2+3", enSesion = false))
        assertEquals(5.0, (i.contexto.ans as Valor.Escalar).valor)
        assertEquals(0, i.contexto.numeroResultados)
        assertEquals(10.0, ((i.ejecutar("Ans*2", enSesion = false) as Resultado.Exito<Valor>).valor as Valor.Escalar).valor, "Ans funciona igual")
        assertEquals(0, i.contexto.numeroResultados)
        assertIs<ErrorNumerico.EvaluacionFallida>(i.error("e1"), "e1 todavía no existe")
        assertIs<Resultado.Exito<Valor>>(i.ejecutar("a=7", enSesion = false))
        assertEquals(0, i.contexto.numeroResultados, "las asignaciones tampoco")
    }

    @Test
    fun `promover Ans lo convierte en el siguiente e libre una sola vez`() {
        val i = Interprete()
        assertEquals(null, i.contexto.promoverAnsASesion(), "sin Ans no hay nada que promover")
        i.ejecutar("1+1") // e1 = 2
        i.ejecutar("2+2", enSesion = false) // Ans = 4, sin e
        assertEquals(2, i.contexto.promoverAnsASesion())
        assertEquals(4.0, (i.contexto.resultadoDeSesion(2) as Valor.Escalar).valor)
        assertEquals(null, i.contexto.promoverAnsASesion(), "no se duplica")
        assertEquals(2, i.contexto.numeroResultados)
        i.ejecutar("3+3") // e3
        assertEquals(null, i.contexto.promoverAnsASesion(), "Ans ya es e3")
    }
}
