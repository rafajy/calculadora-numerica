package es.rafael.calcnumerica.nativa.ui.proyectos

import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class ProyectosViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun sesion() = SesionCalculo(Interprete(), AlmacenEnMemoria(), esperaCarga = true).also { runBlocking { it.cargar() } }

    private fun hecho(vm: ProyectosViewModel) = assertIs<Aviso.Hecho>(vm.aviso.value)

    @Test
    fun `crear abre el proyecto nuevo y avisa`() {
        val s = sesion()
        val vm = ProyectosViewModel(s)
        var error: String? = "sin llamar"
        vm.crear("Física") { error = it }
        assertNull(error)
        assertEquals(Aviso.Hecho(ClaveAviso.CREADO, "Física"), vm.aviso.value)
        assertEquals("Física", vm.activo.value.nombre)
        assertEquals(2, vm.proyectos.value.size)
    }

    @Test
    fun `un nombre no valido se devuelve al dialogo y no avisa`() {
        val vm = ProyectosViewModel(sesion())
        var error: String? = null
        vm.crear("   ") { error = it }
        assertTrue("vacío" in error!!)
        assertNull(vm.aviso.value)
        var error2: String? = null
        vm.renombrar(vm.activo.value.id, "") { error2 = it }
        assertTrue(error2 != null)
        assertEquals(1, vm.proyectos.value.size)
    }

    @Test
    fun `abrir, duplicar, renombrar y borrar`() {
        val s = sesion()
        val vm = ProyectosViewModel(s)
        val primero = vm.activo.value
        vm.crear("Dos") {}
        vm.abrir(primero.id)
        assertEquals(Aviso.Hecho(ClaveAviso.ABIERTO, primero.nombre), vm.aviso.value)
        assertEquals(primero.id, vm.activo.value.id)
        vm.duplicar(primero.id)
        assertEquals(ClaveAviso.DUPLICADO, hecho(vm).clave)
        assertEquals(3, vm.proyectos.value.size)
        var error: String? = "x"
        vm.renombrar(primero.id, "Renombrado") { error = it }
        assertNull(error)
        assertEquals("Renombrado", vm.activo.value.nombre)
        vm.borrar(vm.proyectos.value.last().id)
        assertEquals(ClaveAviso.BORRADO, hecho(vm).clave)
        assertEquals(2, vm.proyectos.value.size)
        vm.avisoMostrado()
        assertNull(vm.aviso.value)
    }

    @Test
    fun `no se puede borrar el unico proyecto`() {
        val vm = ProyectosViewModel(sesion())
        vm.borrar(vm.activo.value.id)
        assertEquals(Aviso.Hecho(ClaveAviso.ULTIMO_NO_SE_BORRA), vm.aviso.value)
        assertEquals(1, vm.proyectos.value.size)
    }

    @Test
    fun `exportar entrega el JSON y un archivo invalido es un aviso de error con su motivo`() {
        val s = sesion()
        runBlocking { s.definir("a=3") }
        val vm = ProyectosViewModel(s)
        var json = ""
        vm.exportar(vm.activo.value.id) { _, j -> json = j }
        assertTrue("\"version\": 2" in json && "\"a\"" in json)
        vm.importarComoNuevo("esto no es un proyecto", abrir = true)
        val e = assertIs<Aviso.Error>(vm.aviso.value)
        assertTrue(e.mensaje, "JSON" in e.mensaje)
        assertEquals(1, vm.proyectos.value.size)
        vm.importarComoNuevo(json, abrir = true)
        assertEquals(Aviso.Hecho(ClaveAviso.IMPORTADO, "Proyecto 1 (2)"), vm.aviso.value)
        assertEquals("Proyecto 1 (2)", vm.activo.value.nombre)
    }

    @Test
    fun `fusionar cuenta lo anadido y lo renombrado`() {
        val s = sesion()
        runBlocking {
            s.definir("a=10")
            val vm0 = ProyectosViewModel(s)
            var json = ""
            vm0.exportar(s.proyectoActivo.value.id) { _, j -> json = j }
            val vm = ProyectosViewModel(s)
            vm.fusionar(json)
            val h = hecho(vm)
            assertEquals(ClaveAviso.FUSIONADO, h.clave)
            assertEquals("1", h.nombre)
            assertEquals("a → a_2", h.detalle)
        }
    }

    /**
     * Auditoría 2026-11-29, BUG-004: un JSON roto o con un ciclo se rechazaba DESPUÉS de un diálogo que decía «El archivo es un proyecto válido».
     * Ahora se valida al elegirlo, el error empieza con mayúscula y no cambia nada.
     */
    @Test
    fun `un archivo no valido se rechaza al elegirlo, con mayuscula, sin preguntar ni cambiar nada`() {
        val s = sesion()
        val vm = ProyectosViewModel(s)
        assertTrue(!vm.validarImportacion("{ esto no es json"))
        val e1 = assertIs<Aviso.Error>(vm.aviso.value)
        assertTrue(e1.mensaje, e1.mensaje.first().isUpperCase())
        val ciclo = """{"formato":"calculadora-numerica-proyecto","version":2,"nombre":"Roto","variables":[{"nombre":"a","tipo":"viva","fuente":"b"},{"nombre":"b","tipo":"viva","fuente":"a"}]}"""
        assertTrue(!vm.validarImportacion(ciclo))
        val e2 = assertIs<Aviso.Error>(vm.aviso.value)
        assertTrue(e2.mensaje, "ciclo" in e2.mensaje && e2.mensaje.first().isUpperCase())
        assertEquals(1, vm.proyectos.value.size)
        // un proyecto válido sí pasa (y entonces se pregunta qué hacer con él)
        vm.avisoMostrado()
        val valido = """{"formato":"calculadora-numerica-proyecto","version":2,"nombre":"P2","variables":[{"nombre":"a","tipo":"viva","fuente":"5"}]}"""
        assertTrue(vm.validarImportacion(valido))
        assertNull(vm.aviso.value)
    }
}
