package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Exacto
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.test.assertIs

class SesionCalculoTest {
    private fun sesion(almacen: AlmacenEnMemoria = AlmacenEnMemoria()) = SesionCalculo(Interprete(), almacen, esperaCarga = true)

    private fun SesionCalculo.ejecutar(texto: String): Valor = (assertIs<Resultado.Exito<Valor>>(interprete.ejecutar(texto), texto)).valor

    private fun SesionCalculo.numero(texto: String) = (ejecutar(texto) as Valor.Escalar).valor

    /** Cierra y vuelve a abrir la app: una sesión NUEVA que lee lo que dejó el almacén. */
    private fun reabrir(almacen: AlmacenEnMemoria) = sesion(almacen).also { runBlocking { it.cargar() } }

    @Test
    fun `f de 3 se guarda en r y 2 por r vale 20`() = runBlocking {
        val s = sesion().also { it.cargar() }
        s.interprete.ejecutar("f(x)=x^2+1")
        val v = s.ejecutar("f(3)")
        assertNull(s.guardarComoVariable("r", v))
        assertEquals(20.0, s.numero("2*r"), 0.0)
        Unit
    }

    @Test
    fun `0,1 mas 0,2 guardado conserva los 17 digitos tambien tras cerrar y abrir`() = runBlocking {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen).also { it.cargar() }
        assertNull(s.guardarComoVariable("t", s.ejecutar("0.1+0.2")))
        assertEquals(0.30000000000000004, s.numero("t"), 0.0)
        val reabierta = reabrir(almacen)
        val t = reabierta.interprete.valorDe("t") as Valor.Escalar
        assertEquals(0.30000000000000004, t.valor, 0.0)
        assertEquals(Exacto.Racional(3, 10), t.exacto)
        assertEquals("la diferencia con 0,3 es el error de redondeo de IEEE, no 0", 5.551115123125783E-17, reabierta.numero("t-0.3"), 0.0)
        Unit
    }

    @Test
    fun `se guarda en variable un escalar, un vector, una matriz, un complejo y una tabla`() = runBlocking {
        val s = sesion().also { it.cargar() }
        val tabla = Valor.Tabla(listOf("t", "y"), listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.5, 1.6487212707001282)))
        assertNull(s.guardarComoVariable("e1x", Valor.Escalar(2.5)))
        assertNull(s.guardarComoVariable("v", s.ejecutar("[1,2,3]")))
        assertNull(s.guardarComoVariable("m", s.ejecutar("[[1,2],[3,4]]")))
        assertNull(s.guardarComoVariable("z", s.ejecutar("3+4i")))
        assertNull(s.guardarComoVariable("tab", tabla))
        assertEquals(12.0, s.numero("v[1]+v[2]*2+v[3]*3-2"), 0.0) // 1 + 4 + 9 − 2
        assertEquals(10.0, s.numero("m[1,1]+m[1,2]+m[2,1]+m[2,2]"), 0.0)
        assertEquals(-7.0, s.numero("re(z*z)"), 0.0) // (3+4i)² = −7 + 24i
        assertIs<Valor.Tabla>(s.interprete.valorDe("tab"))
        Unit
    }

    @Test
    fun `lo guardado sobrevive a cerrar la app, incluidas las funciones y las variables vivas`() = runBlocking {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen).also { it.cargar() }
        assertNull(s.definir("a=3; b=a^2+1; g(x)=x*b"))
        s.guardarComoVariable("m", s.ejecutar("[[1,2],[3,4]]"))
        s.guardarComoVariable("tab", Valor.Tabla(listOf("x"), listOf(doubleArrayOf(1.5))))
        val r = reabrir(almacen)
        assertEquals(10.0, r.numero("b"), 0.0)
        assertEquals(30.0, r.numero("g(3)"), 0.0)
        r.interprete.definir("a=4") // sigue siendo viva
        assertEquals(17.0, r.numero("b"), 0.0)
        assertEquals(Valor.Matriz(2, 2, doubleArrayOf(1.0, 2.0, 3.0, 4.0)), r.interprete.valorDe("m"))
        assertIs<Valor.Tabla>(r.interprete.valorDe("tab"))
        assertEquals(listOf("a", "b", "m", "tab"), r.definiciones.value.variables.map { it.nombre })
        assertEquals(listOf("g"), r.definiciones.value.funciones.map { it.nombre })
        Unit
    }

    @Test
    fun `Ans y los resultados e1 e2 no persisten`() = runBlocking {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen).also { it.cargar() }
        s.ejecutar("2+3")
        s.sincronizar()
        val r = reabrir(almacen)
        assertNull(r.interprete.contexto.ans)
        assertEquals(0, r.interprete.contexto.numeroResultados)
        Unit
    }

    @Test
    fun `las dependencias circulares y los nombres reservados se rechazan al guardar`() = runBlocking {
        val s = sesion().also { it.cargar() }
        assertNull(s.definir("a=1; b=a+1"))
        assertIs<ErrorNumerico.DependenciaCircular>(s.definir("a=b+1"))
        assertIs<ErrorNumerico.DependenciaCircular>(s.definir("a=a+1"))
        assertIs<ErrorNumerico.ExpresionInvalida>(s.guardarComoVariable("pi", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ExpresionInvalida>(s.guardarComoVariable("2x", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ExpresionInvalida>(s.guardarComoVariable("sin", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ExpresionInvalida>(s.guardarComoVariable("e1", Valor.Escalar(3.0)))
        assertIs<ErrorNumerico.ResultadoNoFinito>(s.guardarComoVariable("n", Valor.Escalar(Double.NaN)))
        assertEquals("lo rechazado no se guarda", listOf("a", "b"), s.definiciones.value.variables.map { it.nombre })
        Unit
    }

    @Test
    fun `eliminar, duplicar y editar`() = runBlocking {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen).also { it.cargar() }
        s.definir("a=2; b=a*3; f(x)=x+a")
        assertIs<ErrorNumerico.ProblemaIncompatible>(s.eliminar("a"), "b y f la usan")
        val copia = s.duplicar("b")
        assertEquals("b_2", copia.nombre)
        assertNull(copia.error)
        assertEquals(6.0, s.numero("b_2"), 0.0)
        val copiaF = s.duplicar("f")
        assertEquals("f_2", copiaF.nombre)
        assertEquals(5.0, s.numero("f_2(3)"), 0.0)
        assertNull(s.eliminar("b_2"))
        assertNull(s.definir("b=a*10")) // editar
        assertEquals(20.0, s.numero("b"), 0.0)
        assertEquals(listOf("a", "b"), reabrir(almacen).definiciones.value.variables.map { it.nombre })
        assertNotNull(s.duplicar("noexiste").error)
        Unit
    }

    @Test
    fun `no se reescribe el almacen si no cambio nada`() = runBlocking {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen).also { it.cargar() }
        s.definir("a=1")
        val escrituras = almacen.escrituras
        s.sincronizar()
        s.sincronizar()
        assertEquals(escrituras, almacen.escrituras)
        Unit
    }

    @Test
    fun `5 recientes, fijar y persistir`() = runBlocking {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen).also { it.cargar() }
        for (k in 1..7) s.registrarReciente(Valor.Escalar(k.toDouble()), "e$k")
        assertEquals(listOf(7.0, 6.0, 5.0, 4.0, 3.0), s.recientes.value.map { (it.valor as Valor.Escalar).valor })
        val tres = s.recientes.value.last().id
        s.fijarReciente(tres, true)
        for (k in 8..12) s.registrarReciente(Valor.Escalar(k.toDouble()), "e$k")
        assertEquals(5, s.recientes.value.size)
        assertTrue("el fijado sigue ahí", s.recientes.value.any { it.id == tres })
        assertEquals("los fijados se muestran primero", tres, s.recientes.value.first().id)
        val r = reabrir(almacen)
        assertEquals(s.recientes.value, r.recientes.value)
        r.quitarReciente(tres)
        assertFalse(r.recientes.value.any { it.id == tres })
        Unit
    }

    @Test
    fun `los ids de recientes no se repiten tras reabrir`() = runBlocking {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen).also { it.cargar() }
        s.registrarReciente(Valor.Escalar(1.0), null)
        val r = reabrir(almacen)
        r.registrarReciente(Valor.Escalar(2.0), null)
        assertEquals(2, r.recientes.value.map { it.id }.toSet().size)
        Unit
    }

    @Test
    fun `una pantalla puede pedir insertar texto en el editor`() {
        val s = sesion()
        assertNull(s.insercionPendiente.value)
        s.pedirInsercion("miFuncion(")
        assertEquals("miFuncion(", s.insercionPendiente.value)
        s.consumirInsercion()
        assertNull(s.insercionPendiente.value)
    }

    @Test
    fun `nombreLibre da el nombre y despues sufijos`() = runBlocking {
        val s = sesion().also { it.cargar() }
        assertEquals("r", s.nombreLibre("r"))
        s.guardarComoVariable("r", Valor.Escalar(1.0))
        assertEquals("r_2", s.nombreLibre("r"))
        s.guardarComoVariable("r_2", Valor.Escalar(1.0))
        assertEquals("r_3", s.nombreLibre("r"))
        assertEquals("un nombre reservado tampoco está libre", "pi_2", s.nombreLibre("pi"))
        Unit
    }

    @Test
    fun `esperarCarga espera a cargar y no se bloquea si la carga falla`() = runBlocking {
        val roto = object : es.rafael.calcnumerica.nativa.datos.AlmacenSesion by AlmacenEnMemoria() {
            override suspend fun cargarDefiniciones(proyecto: Long): List<es.rafael.calcnumerica.core.expr.DefinicionGuardada> = throw IllegalStateException("disco roto")
        }
        val s = SesionCalculo(Interprete(), roto, esperaCarga = true)
        try {
            s.cargar()
        } catch (e: IllegalStateException) {
            // la excepción se propaga a quien cargó, pero nadie queda esperando
        }
        s.esperarCarga()
        Unit
    }
}
