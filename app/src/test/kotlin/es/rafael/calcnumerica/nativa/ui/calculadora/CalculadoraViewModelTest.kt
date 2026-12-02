package es.rafael.calcnumerica.nativa.ui.calculadora

import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.ui.diagnostico.posicionDelError
import es.rafael.calcnumerica.nativa.ui.teclado.AccionTecla
import es.rafael.calcnumerica.nativa.ui.teclado.FamiliaTeclas
import es.rafael.calcnumerica.nativa.ui.teclado.PerfilTeclado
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class CalculadoraViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun CalculadoraViewModel.teclear(texto: String) {
        for (c in texto) pulsar(AccionTecla.Insertar(c.toString()))
    }

    private fun CalculadoraViewModel.texto() = estado.value.editor.texto

    /** Calcula lo que haya en el editor y espera a que termine (con éxito o con error). */
    private suspend fun CalculadoraViewModel.calcularYEsperar(): EstadoCalculadora {
        val n = estado.value.calculos
        calcular()
        return withTimeout(10_000) { estado.first { it.calculos > n } }
    }

    private suspend fun CalculadoraViewModel.escribirYCalcular(texto: String): EstadoCalculadora {
        teclear(texto)
        return calcularYEsperar()
    }

    private fun numero(v: Valor?) = (v as Valor.Escalar).valor

    // ---------- métodos numéricos en la calculadora (fase 19A) ----------

    @Test
    fun `una integral en la calculadora muestra su error estimado y su metodo, y un calculo normal no`() = runBlocking {
        val vm = CalculadoraViewModel()
        val e = vm.escribirYCalcular("integral(exp(-x^2), x, 0, 1)")
        assertEquals(0.7468241328124270, numero(e.salidaSimple), 1e-15)
        val estimacion = e.estimacionSimple
        assertEquals(es.rafael.calcnumerica.core.common.MetodoId.INTEG_GK_ADAPTATIVO, estimacion?.metodo)
        assertTrue("error: ${estimacion?.errorAbsoluto}", (estimacion?.errorAbsoluto ?: 1.0) < 1e-12)
        // un cálculo sin método borra la estimación
        assertNull(vm.escribirYCalcular("2+3").estimacionSimple)
        // en el historial, cada entrada lleva la suya
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        val h = vm.escribirYCalcular("solve(x^3-2x-5, x, 2, 3)")
        assertEquals(es.rafael.calcnumerica.core.common.MetodoId.TOMS748, h.historial.last().estimacion?.metodo)
        val sin = vm.escribirYCalcular("1+1")
        assertNull(sin.historial.last().estimacion)
        // un fallo del método es un error con su motivo, no un número
        val fallo = vm.escribirYCalcular("solve(x^2+1, x, 0, 1)")
        assertTrue(fallo.error != null)
    }

    // ---------- incertidumbres (fase 19G) ----------

    @Test
    fun `Comprobar con Monte Carlo anade el resumen al mismo resultado sin cambiar sus entradas`() = runBlocking<Unit> {
        val vm = CalculadoraViewModel()
        val e = vm.escribirYCalcular("z = 0.1±0.05; 1/z")
        val v = assertIs<Valor.Incierto>(e.salidaSimple)
        assertEquals("z = 0.1±0.05; 1/z", e.textoSimple)
        assertNull(v.monteCarlo)
        vm.comprobarMonteCarlo()
        val fin = withTimeout(30_000) { vm.estado.first { !it.monteCarloEnCurso && (it.salidaSimple as? Valor.Incierto)?.monteCarlo != null } }
        val w = fin.salidaSimple as Valor.Incierto
        assertTrue("1/z con z = 0,1 ± 0,05 no es lineal", w.monteCarlo!!.apartaLineal)
        // las mismas entradas (guardarlo conserva la dependencia con z)
        assertEquals(v.fuentes, w.fuentes)
        assertNull(fin.errorMonteCarlo)
        // otro cálculo quita el resumen; sin incertidumbre el botón no hace nada
        val otra = vm.escribirYCalcular("2+3")
        assertNull(otra.errorMonteCarlo)
        vm.comprobarMonteCarlo()
        assertFalse(vm.estado.value.monteCarloEnCurso)
    }

    // ---------- teclado de letras (fase 16B) ----------

    @Test
    fun `con el teclado ABC se escribe un nombre y se define una variable sin el teclado de Android`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.cambiarFamilia(FamiliaTeclas.ABC)
        fun letra(c: String) = vm.pulsar(AccionTecla.Insertar(c))
        for (c in "precio") letra(c.toString())
        vm.pulsar(AccionTecla.Insertar("="))
        vm.pulsar(AccionTecla.Insertar("4"))
        assertEquals("precio=4", vm.texto())
        vm.calcularYEsperar()
        // la variable sale en «Mis variables» (la lista llega de la sesión un instante después del cálculo)
        assertEquals(listOf("precio"), withTimeout(10_000) { vm.estado.first { it.variablesUsuario.isNotEmpty() } }.variablesUsuario)
        // las mayúsculas se encienden y se apagan sin escribir nada
        vm.pulsar(AccionTecla.Mayusculas)
        assertTrue(vm.estado.value.mayusculas)
        assertEquals("", vm.texto())
        vm.pulsar(AccionTecla.Mayusculas)
        assertFalse(vm.estado.value.mayusculas)
    }

    // ---------- fase 18A: tecla ⇧ ----------

    /** La tecla [etiqueta] de [familia], tal como la manda el teclado según esté o no activa la ⇧. */
    private fun CalculadoraViewModel.pulsarTecla(familia: FamiliaTeclas, etiqueta: String) {
        val t = es.rafael.calcnumerica.nativa.ui.teclado.DisposicionTeclado.filas(familia).flatten().first { it.etiqueta == etiqueta }
        pulsar(t.efectiva(estado.value.alternativa).accion)
    }

    @Test
    fun `la tecla shift da una alternativa y vuelve sola al teclado normal`() {
        val vm = CalculadoraViewModel()
        assertFalse(vm.estado.value.alternativa)
        vm.pulsar(AccionTecla.Alternativa)
        assertTrue(vm.estado.value.alternativa)
        assertEquals("pulsar ⇧ no escribe nada", "", vm.texto())
        vm.pulsarTecla(FamiliaTeclas.TRIG, "sin")
        assertEquals("asin(", vm.texto())
        assertFalse("tras una alternativa vuelve al teclado normal", vm.estado.value.alternativa)
        vm.pulsarTecla(FamiliaTeclas.TRIG, "sin")
        assertEquals("asin(sin(", vm.texto())
        // ⇧ dos veces: vuelve al teclado normal sin escribir
        vm.pulsar(AccionTecla.Alternativa)
        vm.pulsar(AccionTecla.Alternativa)
        assertFalse(vm.estado.value.alternativa)
        assertEquals("asin(sin(", vm.texto())
        // corchetes y llaves
        vm.pulsar(AccionTecla.Limpiar)
        for (etiqueta in listOf("(", ")", "×", "÷")) {
            vm.pulsar(AccionTecla.Alternativa)
            vm.pulsarTecla(FamiliaTeclas.TRIG, etiqueta)
        }
        assertEquals("[]{}", vm.texto())
        // una tecla sin alternativa escribe lo suyo y también apaga la ⇧
        vm.pulsar(AccionTecla.Alternativa)
        vm.pulsarTecla(FamiliaTeclas.TRIG, "7")
        assertEquals("[]{}7", vm.texto())
        assertFalse(vm.estado.value.alternativa)
        // cambiar de familia la apaga
        vm.pulsar(AccionTecla.Alternativa)
        vm.cambiarFamilia(FamiliaTeclas.HIPERB)
        assertFalse(vm.estado.value.alternativa)
    }

    @Test
    fun `las alternativas de las flechas llevan el cursor al principio y al final`() {
        val vm = CalculadoraViewModel()
        vm.teclear("1+2")
        vm.pulsar(AccionTecla.Alternativa)
        vm.pulsarTecla(FamiliaTeclas.TRIG, "←")
        assertEquals(0, vm.estado.value.editor.cursor)
        vm.pulsarTecla(FamiliaTeclas.TRIG, "→")
        assertEquals(1, vm.estado.value.editor.cursor)
        vm.pulsar(AccionTecla.Alternativa)
        vm.pulsarTecla(FamiliaTeclas.TRIG, "→")
        assertEquals(3, vm.estado.value.editor.cursor)
    }

    @Test
    fun `el ajuste del teclado alternativo llega a la calculadora y apaga la tecla shift`() = runBlocking<Unit> {
        val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo()
        val vm = CalculadoraViewModel(sesion)
        assertTrue("activado por omisión", vm.estado.value.tecladoAlternativo)
        vm.pulsar(AccionTecla.Alternativa)
        sesion.cambiarAjustes { it.copy(tecladoAlternativo = false) }
        assertFalse(vm.estado.value.tecladoAlternativo)
        assertFalse(vm.estado.value.alternativa)
        // sin el teclado alternativo, ⇧ no se puede activar (no hay tecla, y una acción suelta no hace nada)
        vm.pulsar(AccionTecla.Alternativa)
        assertFalse(vm.estado.value.alternativa)
    }

    /** Auditoría 2026-11-29, CAMBIO-02 (DUDA-07): el modo Simple o Historial se recuerda al cerrar la app; las entradas e1, e2… no. */
    @Test
    fun `el modo de la calculadora se guarda como ajuste y vuelve al abrir, sin las entradas`() = runBlocking<Unit> {
        val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo()
        val vm = CalculadoraViewModel(sesion)
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        vm.escribirYCalcular("2+3")
        assertTrue(sesion.ajustes.value.modoHistorial)
        // ida y vuelta por las claves guardadas
        assertTrue(es.rafael.calcnumerica.nativa.datos.AjustesApp.desde(sesion.ajustes.value.aClaves()).modoHistorial)
        // una calculadora nueva (la app abierta de nuevo) empieza en Historial y vacía
        val otra = CalculadoraViewModel(sesion)
        assertEquals(ModoCalculadora.HISTORIAL, otra.estado.value.modo)
        assertTrue(otra.estado.value.historial.isEmpty())
        // volver a Simple también se guarda
        otra.cambiarModo(ModoCalculadora.SIMPLE)
        assertFalse(sesion.ajustes.value.modoHistorial)
        assertEquals(ModoCalculadora.SIMPLE, CalculadoraViewModel(sesion).estado.value.modo)
    }

    // ---------- modo simple ----------

    @Test
    fun `modo simple - al calcular la expresion desaparece y queda el resultado`() = runBlocking {
        val vm = CalculadoraViewModel()
        assertEquals(ModoCalculadora.SIMPLE, vm.estado.value.modo)
        vm.teclear("2+3")
        assertEquals("2+3", vm.texto())
        val e = vm.calcularYEsperar()
        assertEquals("", e.editor.texto)
        assertEquals(5.0, numero(e.salidaSimple), 0.0)
        assertTrue("el modo simple no llena el historial", e.historial.isEmpty())
        assertNull(e.error)
    }

    @Test
    fun `modo simple - el resultado actualiza Ans pero no consume e1 e2`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.escribirYCalcular("2+3")
        vm.teclear("e1") // e1 no está definido: el modo simple no los crea
        assertTrue(vm.calcularYEsperar().error != null)
        vm.pulsar(AccionTecla.Limpiar)
        vm.pulsar(AccionTecla.Insertar("Ans"))
        vm.teclear("*2")
        assertEquals(10.0, numero(vm.calcularYEsperar().salidaSimple), 0.0)
    }

    @Test
    fun `un error senala el caracter, conserva la expresion y se borra al editar`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.teclear("2+*3")
        assertNull(vm.estado.value.error)
        val e = vm.calcularYEsperar()
        assertEquals(2, posicionDelError(assertIs<Resultado.Fallo>(e.error!!.resultado).error))
        assertEquals("2+*3", e.error.texto)
        assertEquals("la expresión se queda para corregirla", "2+*3", e.editor.texto)
        vm.pulsar(AccionTecla.Borrar)
        assertNull("el marcador ya no encajaría: el error desaparece al editar", vm.estado.value.error)
    }

    @Test
    fun `no se evalua ni se avisa de nada mientras se escribe`() {
        val vm = CalculadoraViewModel()
        vm.teclear("2+*(")
        assertNull(vm.estado.value.error)
        assertNull(vm.estado.value.salidaSimple)
        assertTrue(vm.estado.value.historial.isEmpty())
    }

    @Test
    fun `un operador en un editor vacio continua desde Ans`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.pulsar(AccionTecla.Insertar("+"))
        assertEquals("sin resultado previo no se inventa Ans", "+", vm.texto())
        vm.pulsar(AccionTecla.Limpiar)
        vm.escribirYCalcular("4")
        vm.pulsar(AccionTecla.Insertar("×"))
        vm.teclear("3")
        assertEquals("Ans×3", vm.texto())
        assertEquals(12.0, numero(vm.calcularYEsperar().salidaSimple), 0.0)
    }

    // ---------- modo historial ----------

    @Test
    fun `modo historial - cada expresion queda con su resultado eN`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        vm.escribirYCalcular("2+3")
        val e = vm.escribirYCalcular("e1*2")
        assertEquals("", e.editor.texto)
        assertEquals(
            listOf(Triple("2+3", 5.0, 1), Triple("e1*2", 10.0, 2)),
            e.historial.map { Triple(it.expresion, numero(it.valor), it.k) },
        )
        assertNull(e.error)
    }

    @Test
    fun `modo historial - un error no entra en el historial y la expresion se queda`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        vm.escribirYCalcular("1+1")
        val e = vm.escribirYCalcular("2+*3")
        assertEquals(1, e.historial.size)
        assertEquals("2+*3", e.editor.texto)
        assertIs<ErrorNumerico.ExpresionInvalida>(assertIs<Resultado.Fallo>(e.error!!.resultado).error)
        Unit
    }

    @Test
    fun `modo historial - definir una funcion queda como entrada sin numero e`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        val e = vm.escribirYCalcular("f(x)=x^2")
        assertNull(e.historial.single().k as Any?)
        assertEquals(listOf("f"), e.funcionesUsuario)
        val e2 = vm.escribirYCalcular("f(3)")
        assertEquals("f(3) es el primer resultado: e1", 1, e2.historial.last().k)
    }

    @Test
    fun `de simple a historial el ultimo resultado simple pasa a ser el siguiente e libre, sin expresion`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        vm.escribirYCalcular("1+1") // e1 = 2
        vm.cambiarModo(ModoCalculadora.SIMPLE)
        vm.escribirYCalcular("2+2")
        vm.escribirYCalcular("3+3") // solo este último pasa al historial
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        val h = vm.estado.value.historial
        assertEquals(2, h.size)
        assertNull(h[1].expresion)
        assertEquals(2, h[1].k)
        assertEquals(6.0, numero(h[1].valor), 0.0)
        // y e2 ya existe de verdad
        vm.teclear("e2*10")
        assertEquals(60.0, numero(vm.calcularYEsperar().historial.last().valor), 0.0)
    }

    @Test
    fun `ir y volver sin calcular no duplica entradas`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.escribirYCalcular("5")
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        vm.cambiarModo(ModoCalculadora.SIMPLE)
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        assertEquals(1, vm.estado.value.historial.size)
        assertEquals(5.0, numero(vm.estado.value.historial.single().valor), 0.0)
    }

    @Test
    fun `de historial a simple la ultima salida del historial se muestra sin e`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        vm.escribirYCalcular("2+3")
        vm.escribirYCalcular("e1*7")
        vm.cambiarModo(ModoCalculadora.SIMPLE)
        assertEquals(35.0, numero(vm.estado.value.salidaSimple), 0.0)
        assertEquals("el historial se conserva", 2, vm.estado.value.historial.size)
        // lo traído del historial no se vuelve a promover al volver
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        assertEquals(2, vm.estado.value.historial.size)
    }

    @Test
    fun `cambiar de modo conserva lo escrito y no cambia Ans`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.escribirYCalcular("8")
        vm.teclear("1+")
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        assertEquals("1+", vm.texto())
        vm.pulsar(AccionTecla.Insertar("Ans"))
        assertEquals(9.0, numero(vm.calcularYEsperar().historial.last().valor), 0.0)
    }

    @Test
    fun `insertar un resultado de sesion pone eN en el cursor`() {
        val vm = CalculadoraViewModel()
        vm.insertarResultadoSesion(3)
        vm.teclear("+")
        vm.insertarResultadoSesion(4)
        assertEquals("e3+e4", vm.texto())
    }

    // ---------- edición ----------

    @Test
    fun `deshacer despues de calcular recupera la expresion`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.escribirYCalcular("2+3")
        assertEquals("", vm.texto())
        vm.deshacer()
        assertEquals("2+3", vm.texto())
    }

    @Test
    fun `deshacer y rehacer 80 pasos desde el ViewModel`() {
        val vm = CalculadoraViewModel()
        repeat(100) { vm.pulsar(AccionTecla.Insertar("1")) }
        assertEquals(100, vm.texto().length)
        var deshechos = 0
        while (vm.estado.value.puedeDeshacer) {
            vm.deshacer()
            deshechos++
        }
        assertEquals(80, deshechos)
        assertEquals(20, vm.texto().length)
        repeat(80) { vm.rehacer() }
        assertEquals(100, vm.texto().length)
        assertFalse(vm.estado.value.puedeRehacer)
    }

    @Test
    fun `mover el cursor no es un paso de deshacer`() {
        val vm = CalculadoraViewModel()
        vm.teclear("123")
        vm.colocarCursor(1)
        vm.pulsar(AccionTecla.Izquierda)
        vm.pulsar(AccionTecla.Derecha)
        vm.deshacer()
        assertEquals("12", vm.texto())
    }

    @Test
    fun `borrar limpiar y deshacer la limpieza`() {
        val vm = CalculadoraViewModel()
        vm.teclear("2+3")
        vm.pulsar(AccionTecla.Borrar)
        assertEquals("2+", vm.texto())
        vm.pulsar(AccionTecla.Limpiar)
        assertEquals("", vm.texto())
        vm.deshacer()
        assertEquals("2+", vm.texto())
    }

    @Test
    fun `el teclado del sistema edita el mismo estado`() {
        val vm = CalculadoraViewModel()
        vm.alternarTecladoSistema()
        assertTrue(vm.estado.value.tecladoSistema)
        vm.reemplazarTexto("sin(30", 6)
        vm.pulsar(AccionTecla.Insertar(")"))
        assertEquals("sin(30)", vm.texto())
        vm.deshacer()
        assertEquals("sin(30", vm.texto())
    }

    @Test
    fun `el modo de angulo cambia el resultado y la familia Mis f x ve las funciones definidas`() = runBlocking {
        val vm = CalculadoraViewModel()
        vm.cambiarModoAngulo(ModoAngulo.GRADOS)
        assertEquals(0.5, numero(vm.escribirYCalcular("sin(30)").salidaSimple), 0.0)
        val e = vm.escribirYCalcular("f(x)=x^2")
        assertEquals(listOf("f"), e.funcionesUsuario)
    }

    @Test
    fun `cambiar de perfil cambia la familia inicial y las favoritas se marcan y desmarcan`() {
        val vm = CalculadoraViewModel()
        vm.cambiarPerfil(PerfilTeclado.COMPLEJOS)
        assertEquals(FamiliaTeclas.COMPLEJOS, vm.estado.value.familia)
        vm.alternarFavorita("sin")
        vm.alternarFavorita("cos")
        assertEquals(setOf("sin", "cos"), vm.estado.value.favoritas)
        vm.alternarFavorita("sin")
        assertEquals(setOf("cos"), vm.estado.value.favoritas)
        vm.insertarFavorita("cos")
        assertEquals("cos(", vm.texto())
    }

    // ---------- fase 2B: salidas reutilizables ----------

    @Test
    fun `cada resultado entra en recientes y se inserta con todos sus decimales`() = runBlocking<Unit> {
        val vm = CalculadoraViewModel()
        vm.escribirYCalcular("0.1+0.2")
        val e = withTimeout(10_000) { vm.estado.first { it.recientes.isNotEmpty() } }
        assertEquals("0.1+0.2", e.recientes.single().expresion)
        vm.insertarReciente(e.recientes.single())
        assertEquals("0.30000000000000004", vm.texto())
        vm.pulsar(AccionTecla.Insertar("+"))
        vm.teclear("1")
        assertEquals(1.3, numero(vm.calcularYEsperar().salidaSimple), 0.0)
    }

    @Test
    fun `fijar y quitar recientes desde el ViewModel`() = runBlocking<Unit> {
        val vm = CalculadoraViewModel()
        for (k in 1..7) vm.escribirYCalcular("$k*10")
        // los recientes se guardan en segundo plano: se espera a ver el último (antes la prueba fallaba de vez en cuando por esa carrera)
        withTimeout(10_000) { vm.estado.first { e -> e.recientes.any { it.expresion == "7*10" } } }
        assertEquals(5, vm.estado.value.recientes.size)
        val id = vm.estado.value.recientes.last().id
        vm.fijarReciente(id, true)
        withTimeout(10_000) { vm.estado.first { it.recientes.firstOrNull()?.id == id } }
        vm.quitarReciente(id)
        withTimeout(10_000) { vm.estado.first { it.recientes.size == 4 } }
        assertEquals(4, vm.estado.value.recientes.size)
    }

    @Test
    fun `guardar el resultado en una variable y usarla en la calculadora`() = runBlocking<Unit> {
        val vm = CalculadoraViewModel()
        vm.escribirYCalcular("f(x)=x^2+1")
        val valor = vm.escribirYCalcular("f(3)").salidaSimple!!
        var error: ErrorNumerico? = ErrorNumerico.Cancelado
        assertEquals("r", vm.nombreSugerido())
        vm.guardarComoVariable("r", valor) { error = it }
        assertNull(error)
        assertEquals("r_2", vm.nombreSugerido())
        assertEquals(20.0, numero(vm.escribirYCalcular("2*r").salidaSimple), 0.0)
        vm.guardarComoVariable("pi", valor) { error = it }
        assertTrue("un nombre reservado devuelve su error", error is ErrorNumerico.ExpresionInvalida)
    }

    @Test
    fun `lo que otra pantalla pide insertar aparece en el editor y las funciones en Mis f x`() = runBlocking<Unit> {
        val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo()
        val vm = CalculadoraViewModel(sesion)
        sesion.definir("area(r)=pi*r^2")
        assertEquals(listOf("area"), vm.estado.value.funcionesUsuario)
        sesion.pedirInsercion("area(")
        assertEquals("area(", vm.texto())
        assertNull("se consume una sola vez", sesion.insercionPendiente.value)
        vm.teclear("1)")
        assertEquals(Math.PI, numero(vm.calcularYEsperar().salidaSimple), 0.0)
    }

    // ---------- fase 2C: proyectos ----------

    @Test
    fun `al abrir otro proyecto la pantalla empieza limpia y toma su unidad de angulo`() = runBlocking<Unit> {
        val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo().also { it.cargar() } // con proyectos cargados, como en la app
        val vm = CalculadoraViewModel(sesion)
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        vm.escribirYCalcular("2+3")
        vm.cambiarModoAngulo(ModoAngulo.GRADOS)
        assertEquals(1, vm.estado.value.historial.size)
        assertEquals(ModoAngulo.GRADOS, vm.estado.value.modoAngulo)
        val otro = sesion.crearProyecto("Otro")
        assertTrue("el historial y los e1… son del proyecto, no se arrastran", vm.estado.value.historial.isEmpty())
        assertNull(vm.estado.value.ans)
        assertEquals(ModoAngulo.RADIANES, vm.estado.value.modoAngulo)
        assertEquals(otro.id, sesion.proyectoActivo.value.id)
        sesion.cambiarProyecto(sesion.proyectos.value.first { it.id != otro.id }.id)
        assertEquals("el primero sigue en grados", ModoAngulo.GRADOS, vm.estado.value.modoAngulo)
        vm.teclear("sin(30)")
        assertEquals(0.5, numero(vm.calcularYEsperar().historial.last().valor), 0.0)
    }

    @Test
    fun `una funcion tabulada se llama desde la calculadora`() = runBlocking<Unit> {
        val sesion = es.rafael.calcnumerica.nativa.sesion.SesionCalculo()
        val vm = CalculadoraViewModel(sesion)
        sesion.guardarComoVariable("t", Valor.FuncionTabulada(doubleArrayOf(0.0, 1.0, 3.0), doubleArrayOf(0.0, 2.0, 3.0)))
        vm.teclear("t(2)")
        assertEquals(2.5, numero(vm.calcularYEsperar().salidaSimple), 0.0)
        vm.teclear("t(4)")
        val e = vm.calcularYEsperar()
        assertTrue("dominio" in assertIs<es.rafael.calcnumerica.core.common.Resultado.Fallo>(e.error!!.resultado).error.mensaje)
    }

    @Test
    fun `una condicion se lee como verdadero o falso y el doble igual avisa de la coma flotante`() = runBlocking {
        // fase 21A
        val vm = CalculadoraViewModel()
        val e = vm.escribirYCalcular("0.1 + 0.2 == 0.3")
        assertEquals(0.0, numero(e.salidaSimple), 0.0)
        assertEquals(false, e.notaSimple?.logico)
        assertTrue(e.notaSimple!!.avisos.single().contains("isclose"))
        val v = vm.escribirYCalcular("isclose(0.1 + 0.2, 0.3)")
        assertEquals(true, v.notaSimple?.logico)
        assertTrue(v.notaSimple!!.avisos.isEmpty())
        // un número que no es una condición no lleva nota
        assertNull(vm.escribirYCalcular("if(2 > 1, 10, 20)").notaSimple)
        vm.cambiarModo(ModoCalculadora.HISTORIAL)
        val h = vm.escribirYCalcular("3 < 4 and 2 > 1")
        assertEquals(true, h.historial.last().nota?.logico)
    }
}
