package es.rafael.calcnumerica.nativa.ui.practicas

import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.teaching.Dificultad
import es.rafael.calcnumerica.core.teaching.Tema
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.informes.BloqueInforme
import es.rafael.calcnumerica.nativa.informes.InformePractica
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Prácticas en la app (PLAN 14B): configuración, corrección, pistas, solución y progreso guardado POR PROYECTO; y el PDF con y sin soluciones. */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticasViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun sesion() = SesionCalculo(Interprete(), AlmacenEnMemoria(), esperaCarga = true).also { runBlocking { it.cargar() } }

    private val config = ConfigPractica(semilla = "42", dificultad = Dificultad.MEDIA, temas = setOf(Tema.SISTEMAS, Tema.RAICES), ejercicios = "4")

    private suspend fun PracticasViewModel.generarYEsperar() {
        generar()
        withTimeout(10_000) { estado.first { !it.generando && it.practica != null } }
    }

    @Test
    fun unaConfiguracionNoValidaSeSenalaSinGenerar() {
        val vm = PracticasViewModel(sesion())
        vm.cambiar(config.copy(semilla = "abc")); vm.generar()
        assertEquals(ProblemaConfig.SEMILLA, vm.estado.value.problema)
        vm.cambiar(config.copy(ejercicios = "0")); vm.generar()
        assertEquals(ProblemaConfig.EJERCICIOS, vm.estado.value.problema)
        vm.cambiar(config.copy(temas = emptySet())); vm.generar()
        assertEquals(ProblemaConfig.TEMAS, vm.estado.value.problema)
        assertNull(vm.estado.value.practica)
    }

    @Test
    fun corregirPistasYSolucion() = runBlocking<Unit> {
        val vm = PracticasViewModel(sesion())
        vm.cambiar(config)
        vm.generarYEsperar()
        val p = vm.estado.value.practica!!
        assertEquals(4, p.ejercicios.size)
        val q = p.ejercicios[0].preguntas[0]
        // mal, luego bien con coma decimal
        vm.escribir(0, 0, (q.solucion + 1).toString()); vm.comprobar(0, 0)
        assertEquals(false, vm.estado.value.respuesta(0, 0).correcta)
        vm.escribir(0, 0, q.solucion.toString().replace('.', ',')); vm.comprobar(0, 0)
        val r = vm.estado.value.respuesta(0, 0)
        assertEquals(true, r.correcta)
        assertEquals(2, r.intentos)
        assertEquals(1, vm.estado.value.correctas)
        // lo que no es un número se explica y no cuenta como intento
        vm.escribir(0, 1, "dos"); vm.comprobar(0, 1)
        assertNotNull(vm.estado.value.respuesta(0, 1).problema)
        assertEquals(0, vm.estado.value.respuesta(0, 1).intentos)
        // pistas, de una en una y sin pasarse
        repeat(10) { vm.pista(1) }
        assertEquals(p.ejercicios[1].pistas.size, vm.estado.value.pistas[1])
        vm.verSolucion(2, 0)
        assertTrue(vm.estado.value.respuesta(2, 0).solucionVista)
    }

    @Test
    fun elProgresoSeGuardaEnElProyectoYSeRecuperaAlVolverAGenerarLaMismaPractica() = runBlocking<Unit> {
        val s = sesion()
        val vm = PracticasViewModel(s)
        vm.cambiar(config)
        vm.generarYEsperar()
        val q = vm.estado.value.practica!!.ejercicios[0].preguntas[0]
        vm.escribir(0, 0, q.solucion.toString()); vm.comprobar(0, 0)
        vm.pista(1); vm.pista(1)
        vm.verSolucion(3, 0)
        // otra pantalla (otro ViewModel) con la misma práctica: recupera lo hecho
        val otra = PracticasViewModel(s)
        otra.cambiar(config)
        otra.generarYEsperar()
        assertEquals(true, otra.estado.value.respuesta(0, 0).correcta)
        assertEquals(q.solucion.toString(), otra.estado.value.respuesta(0, 0).texto)
        assertEquals(2, otra.estado.value.pistas[1])
        assertTrue(otra.estado.value.respuesta(3, 0).solucionVista)
        // otra semilla es otra práctica: empieza vacía
        otra.cambiar(config.copy(semilla = "43")); otra.generarYEsperar()
        assertTrue(otra.estado.value.respuestas.isEmpty())
        // en otro proyecto no está
        s.crearProyecto("Otro")
        val enOtro = PracticasViewModel(s)
        enOtro.cambiar(config); enOtro.generarYEsperar()
        assertTrue(enOtro.estado.value.respuestas.isEmpty())
        assertTrue(enOtro.estado.value.pistas.isEmpty())
    }

    @Test
    fun empezarDeNuevoBorraElProgreso() = runBlocking<Unit> {
        val s = sesion()
        val vm = PracticasViewModel(s)
        vm.cambiar(config); vm.generarYEsperar()
        vm.escribir(0, 0, "1"); vm.comprobar(0, 0); vm.pista(0)
        vm.reiniciar()
        assertTrue(vm.estado.value.respuestas.isEmpty() && vm.estado.value.pistas.isEmpty())
        val otra = PracticasViewModel(s)
        otra.cambiar(config); otra.generarYEsperar()
        assertTrue(otra.estado.value.respuestas.isEmpty())
        assertTrue(s.progresoPracticas().isEmpty())
    }

    @Test
    fun elPdfLlevaLasSolucionesSoloSiSePiden() = runBlocking<Unit> {
        val vm = PracticasViewModel(sesion())
        vm.cambiar(config); vm.generarYEsperar()
        val p = vm.estado.value.practica!!
        val t = TextosInforme { id, args -> "#$id" + args.joinToString("") { " $it" } }
        fun valores(m: es.rafael.calcnumerica.nativa.informes.ModeloInforme) = m.bloques.filterIsInstance<BloqueInforme.Datos>().flatMap { d -> d.filas.map { it.second } }
        val sin = InformePractica.modelo(p, false, t, "hoy")
        val con = InformePractica.modelo(p, true, t, "hoy")
        assertTrue(valores(sin).all { it.startsWith("____") })
        assertEquals(p.numPreguntas, valores(con).size)
        assertTrue(valores(con).all { it.startsWith("#${R.string.pr_pdf_solucion}") })
        // el subtítulo lleva la semilla (con ella se regenera la práctica)
        assertTrue(sin.subtitulo!!.startsWith("#${R.string.pr_pdf_subtitulo} 42"))
        // los enunciados van en los dos; las pistas, solo con soluciones
        val enunciados = p.ejercicios.map { it.enunciado }
        assertTrue(sin.bloques.filterIsInstance<BloqueInforme.Parrafo>().map { it.texto }.containsAll(enunciados))
        assertFalse(sin.bloques.filterIsInstance<BloqueInforme.Parrafo>().any { it.texto.startsWith("• ") })
        assertTrue(con.bloques.filterIsInstance<BloqueInforme.Parrafo>().any { it.texto.startsWith("• ") })
    }
}
