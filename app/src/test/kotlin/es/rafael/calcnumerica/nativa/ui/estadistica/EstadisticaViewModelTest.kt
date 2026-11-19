package es.rafael.calcnumerica.nativa.ui.estadistica

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Módulo Estadística (fase 17C): lectura del formulario y cálculo. */
@OptIn(ExperimentalCoroutinesApi::class)
class EstadisticaViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private val interprete = Interprete()
    private fun fallo(e: EntradaEstad) = InterpreteEstad.planear(e, interprete).second!!

    @Test
    fun `cada operacion solo lee sus campos y senala el que falla`() {
        assertEquals(CampoEstad.DATOS, fallo(EntradaEstad(datos = "")).campo)
        assertEquals(Motivo.Falta, fallo(EntradaEstad(datos = "")).motivo)
        assertEquals(CampoEstad.NIVEL, fallo(EntradaEstad(OperacionEstad.INTERVALO_MEDIA, datos = "1, 2, 3", nivel = "95")).campo)
        assertEquals(CampoEstad.EXITOS, fallo(EntradaEstad(OperacionEstad.INTERVALO_PROPORCION, exitos = "60", n = "50")).campo)
        assertEquals(CampoEstad.N, fallo(EntradaEstad(OperacionEstad.INTERVALO_PROPORCION, exitos = "1", n = "2.5")).campo)
        assertEquals(CampoEstad.B, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, a = "0", b = "-1", x = "1")).campo)
        assertEquals(CampoEstad.X, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, a = "0", b = "1")).campo)
        assertEquals(CampoEstad.P, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, a = "0", b = "1", p = "2")).campo)
        assertEquals(CampoEstad.ESPERADOS, fallo(EntradaEstad(OperacionEstad.CHI2, datos = "1, 2, 3", esperados = "1, 1")).campo)
        // la descriptiva no lee el nivel aunque esté mal; y una tabla de una variable vale como datos
        assertNull(InterpreteEstad.planear(EntradaEstad(datos = "1, 2", nivel = "basura"), interprete).second)
        interprete.ejecutar("w = [4, 8, 15]")
        assertNull(InterpreteEstad.planear(EntradaEstad(datos = "w"), interprete).second)
        assertEquals(setOf(CampoEstad.A, CampoEstad.X, CampoEstad.P), OperacionEstad.DISTRIBUCION.campos(TipoDistribucion.POISSON))
    }

    @Test
    fun `los ejemplos de cada operacion se calculan`() = runBlocking {
        val vm = EstadisticaViewModel(SesionCalculo())
        for (op in OperacionEstad.entries) {
            vm.cambiar(EntradaEstad(operacion = op))
            vm.ejemplo()
            vm.calcular()
            val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida != SalidaEstad.Nada }.salida }
            val t = assertIs<SalidaEstad.Terminada>(s, "$op")
            assertIs<Resultado.Exito<*>>(t.resultado, "$op: ${t.resultado}")
        }
        // la descriptiva del ejemplo da la media 3,6 y su histograma
        vm.cambiar(EntradaEstad(OperacionEstad.DESCRIPTIVA))
        vm.ejemplo()
        vm.calcular()
        val t = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaEstad.Terminada }.salida } as SalidaEstad.Terminada
        assertEquals(3.6, ((t.resultado as Resultado.Exito).valor.salidas()[0].valor as Valor.Escalar).valor, 1e-14)
        assertEquals(1, t.graficos.size)
        // cambiar de distribución pone sus parámetros típicos
        vm.distribucion(TipoDistribucion.BINOMIAL)
        assertEquals("10" to "0.5", vm.estado.value.entrada.a to vm.estado.value.entrada.b)
    }

    private fun exito(e: EntradaEstad, i: Interprete = interprete): Any? {
        val (plan, f) = InterpreteEstad.planear(e, i)
        assertNull(f, f?.let { "${it.campo}: ${it.motivo}" })
        val r = plan!!.ejecutar(es.rafael.calcnumerica.core.common.ContextoLimitado(es.rafael.calcnumerica.core.common.Limites.Predeterminados))
        return assertIs<Resultado.Exito<*>>(r, "$r").valor
    }

    @Test
    fun `varias variables - la tabla escrita o en una variable, columnas por numero o por nombre y los errores de cada campo`() {
        val reg = EntradaEstad(OperacionEstad.REGRESION, tabla = "y x1 x2\n1 0 1\n3 1 0\n4 1 1\n7 2 1\n8 3 0\n12 4 2")
        val m = exito(reg) as es.rafael.calcnumerica.core.stats.ModeloLineal
        assertEquals(listOf("constante", "x1", "x2"), m.nombres)
        // por número, con las predictoras en otro orden
        val m2 = exito(reg.copy(columnaY = "1", columnasX = "3, 2")) as es.rafael.calcnumerica.core.stats.ModeloLineal
        assertEquals(listOf("constante", "x2", "x1"), m2.nombres)
        assertEquals(m.coeficientes[1], m2.coeficientes[2], 1e-12)
        // de una matriz guardada: columnas c1, c2…
        interprete.ejecutar("D = [[1, 0, 1], [3, 1, 0], [4, 1, 1], [7, 2, 1], [8, 3, 0], [12, 4, 2]]")
        val m3 = exito(reg.copy(tabla = "D")) as es.rafael.calcnumerica.core.stats.ModeloLineal
        assertEquals(listOf("constante", "c2", "c3"), m3.nombres)
        assertEquals(m.coeficientes.toList(), m3.coeficientes.toList())
        // errores
        assertEquals(CampoEstad.TABLA, fallo(reg.copy(tabla = "")).campo)
        assertEquals(CampoEstad.TABLA, fallo(reg.copy(tabla = "a,b\n1,2\n3")).campo)
        assertEquals(CampoEstad.COLUMNA_Y, fallo(reg.copy(columnaY = "z")).campo)
        assertEquals(CampoEstad.COLUMNA_Y, fallo(reg.copy(columnaY = "9")).campo)
        assertEquals(CampoEstad.COLUMNAS_X, fallo(reg.copy(columnaY = "y", columnasX = "x1, y")).campo)
        assertEquals(CampoEstad.COLUMNAS_X, fallo(reg.copy(columnasX = "x1, x1")).campo)
        assertEquals(CampoEstad.COLUMNAS_X, fallo(reg.copy(operacion = OperacionEstad.CORRELACION, columnasX = "x1, x2")).campo)
        assertEquals(CampoEstad.GRUPOS, fallo(EntradaEstad(OperacionEstad.ANOVA, tabla = "1\n2\n3")).campo)
        // la correlación sin columnas: la 1.ª y la 2.ª
        val c = exito(reg.copy(operacion = OperacionEstad.CORRELACION)) as es.rafael.calcnumerica.core.stats.Correlaciones
        assertEquals(6, c.n)
        assertEquals(setOf(CampoEstad.TABLA, CampoEstad.COLUMNA_Y, CampoEstad.GRUPOS), OperacionEstad.ANOVA.campos(TipoDistribucion.NORMAL))
    }

    @Test
    fun `varias variables - los ejemplos dan los valores certificados y el ANOVA en columnas es el mismo que en formato largo`() {
        val m = exito(EntradaEstad(OperacionEstad.REGRESION, tabla = EJEMPLO_LONGLEY, columnaY = "y")) as es.rafael.calcnumerica.core.stats.ModeloLineal
        assertEquals(-3482258.63459582, m.coeficientes[0], 1e-7 * 3482258.63459582)
        assertEquals(1829.15146461355, m.coeficientes[6], 1e-7 * 1829.15146461355)
        val a = exito(EntradaEstad(OperacionEstad.ANOVA, tabla = EJEMPLO_ANOVA, columnaY = "resistencia", grupos = "instrumento")) as es.rafael.calcnumerica.core.stats.TablaAnova
        assertEquals(1.18046237440255, a.f, 1e-9)
        assertEquals(listOf("1", "2", "3", "4", "5"), a.grupos)
        // los mismos datos con una columna por instrumento
        val ancha = "A B C D E\n" + (0 until 5).joinToString("\n") { fila ->
            (0 until 5).joinToString(" ") { g -> EJEMPLO_ANOVA.lines().drop(1)[g * 5 + fila].substringAfter(',') }
        }
        val b = exito(EntradaEstad(OperacionEstad.ANOVA, tabla = ancha)) as es.rafael.calcnumerica.core.stats.TablaAnova
        assertEquals(a.f, b.f, 1e-12 * a.f)
        assertEquals(listOf("A", "B", "C", "D", "E"), b.grupos)
        val c = exito(EntradaEstad(OperacionEstad.CORRELACION, tabla = EJEMPLO_CORRELACION, columnasX = "x", columnaY = "y")) as es.rafael.calcnumerica.core.stats.Correlaciones
        assertEquals(23.0 / 5040, c.pSpearman, 1e-15)
        assertEquals(37.0 / 6720, c.pKendall, 1e-15)
    }

    @Test
    fun `varias variables - graficas, CSV importado y el formulario guarda los campos nuevos`() = runBlocking {
        val vm = EstadisticaViewModel(SesionCalculo())
        for ((op, etiqueta) in listOf(OperacionEstad.REGRESION to "st_grafica_residuos", OperacionEstad.CORRELACION to "st_grafica_dispersion", OperacionEstad.ANOVA to "st_grafica_grupos")) {
            vm.cambiar(EntradaEstad(operacion = op))
            vm.ejemplo()
            vm.calcular()
            val t = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaEstad.Terminada }.salida } as SalidaEstad.Terminada
            assertEquals(listOf(etiqueta), t.graficos.map { it.etiqueta }, "$op")
        }
        val tabla = Valor.Tabla(listOf("a", "b"), listOf(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.5), doubleArrayOf(3.0, 5.9)))
        var error: es.rafael.calcnumerica.core.common.ErrorNumerico? = es.rafael.calcnumerica.core.common.ErrorNumerico.Cancelado
        vm.guardarDatosImportados("mis_datos", tabla) { error = it }
        withTimeout(10_000) { vm.estado.first { it.entrada.tabla == "mis_datos" } }
        assertNull(error)
        val e = EntradaEstad(OperacionEstad.ANOVA, tabla = "t", columnaY = "cy", columnasX = "cx", grupos = "g")
        assertEquals(e, es.rafael.calcnumerica.nativa.ui.Formularios.ESTADISTICA.restaurar(es.rafael.calcnumerica.nativa.ui.Formularios.ESTADISTICA.guardar(e)))
    }

    @Test
    fun `fase 21K - el tercer parametro, el error en su campo, Wilcoxon de una muestra o pareado y el bootstrap con semilla`() {
        val h = EntradaEstad(OperacionEstad.DISTRIBUCION, distribucion = TipoDistribucion.HIPERGEOMETRICA, a = "50", b = "12", c = "10", x = "2", p = "0.5")
        assertNull(InterpreteEstad.planear(h, interprete).second)
        assertEquals(setOf(CampoEstad.A, CampoEstad.B, CampoEstad.C, CampoEstad.X, CampoEstad.P), OperacionEstad.DISTRIBUCION.campos(TipoDistribucion.HIPERGEOMETRICA))
        // cada parámetro inválido se señala en SU campo
        assertEquals(CampoEstad.C, fallo(h.copy(c = "60")).campo)
        assertEquals(CampoEstad.B, fallo(h.copy(b = "70")).campo)
        assertEquals(CampoEstad.B, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, distribucion = TipoDistribucion.UNIFORME, a = "3", b = "1", x = "2")).campo)
        assertEquals(CampoEstad.A, fallo(EntradaEstad(OperacionEstad.DISTRIBUCION, distribucion = TipoDistribucion.GAMMA, a = "-1", b = "1", x = "2")).campo)
        // Wilcoxon: sin segunda muestra lee μ₀; con ella, pareado (y deben ser del mismo tamaño)
        val w = EntradaEstad(OperacionEstad.WILCOXON, datos = "5, 7, 7, 3, 9, 6, 6, 8, 10, 4, 7, 6", mu0 = "6")
        val r = exito(w) as es.rafael.calcnumerica.core.stats.ContrasteRangos
        assertEquals(29.5, r.estadistico)
        assertEquals(CampoEstad.MU0, fallo(w.copy(mu0 = "")).campo)
        assertEquals(CampoEstad.DATOS2, fallo(w.copy(datos2 = "1, 2")).campo)
        // bootstrap: réplicas y semilla, reproducible
        val b = EntradaEstad(OperacionEstad.BOOTSTRAP, datos = "2.5, 3.1, 4.7, 1.8, 3.3, 5.2, 2.9, 4.1, 3.8, 6.0, 2.2, 3.6", replicas = "500", semilla = "7")
        val b1 = exito(b) as es.rafael.calcnumerica.core.stats.IntervaloBootstrap
        val b2 = exito(b) as es.rafael.calcnumerica.core.stats.IntervaloBootstrap
        assertEquals(b1.percentil, b2.percentil)
        assertEquals(CampoEstad.REPLICAS, fallo(b.copy(replicas = "10")).campo)
        assertEquals(CampoEstad.SEMILLA, fallo(b.copy(semilla = "1.5")).campo)
        // Kruskal–Wallis con una columna por grupo
        val k = exito(EntradaEstad(OperacionEstad.KRUSKAL_WALLIS, tabla = "a b\n1 4\n2 5\n3 6")) as es.rafael.calcnumerica.core.stats.ContrasteRangos
        assertEquals(1, k.gradosLibertad)
        // Q–Q con la distribución elegida
        val q = exito(EntradaEstad(OperacionEstad.QQ, datos = "1, 2, 3, 4, 5", distribucion = TipoDistribucion.UNIFORME, a = "0", b = "6")) as es.rafael.calcnumerica.core.stats.PuntosQQ
        assertEquals(5, q.teoricos.size)
        // el formulario guarda los campos nuevos
        val e = EntradaEstad(OperacionEstad.BOOTSTRAP, c = "3", estadistico = es.rafael.calcnumerica.core.stats.EstadisticoBootstrap.DESVIACION, replicas = "999", semilla = "-4")
        assertEquals(e, es.rafael.calcnumerica.nativa.ui.Formularios.ESTADISTICA.restaurar(es.rafael.calcnumerica.nativa.ui.Formularios.ESTADISTICA.guardar(e)))
    }

    @Test
    fun `fase 21K - cada distribucion pone parametros validos y sus graficas, y las de bootstrap, Q-Q y Kruskal`() = runBlocking {
        val vm = EstadisticaViewModel(SesionCalculo())
        for (t in TipoDistribucion.entries) {
            vm.cambiar(EntradaEstad(OperacionEstad.DISTRIBUCION, x = "", p = "0.3"))
            vm.distribucion(t)
            vm.calcular()
            val s = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida !is SalidaEstad.Nada }.salida }
            val ter = assertIs<SalidaEstad.Terminada>(s, "$t: $s")
            assertIs<Resultado.Exito<*>>(ter.resultado, "$t: ${ter.resultado}")
            assertEquals(listOf("st_grafica_distribucion"), ter.graficos.map { it.etiqueta }, "$t")
        }
        for ((op, etiqueta) in listOf(OperacionEstad.BOOTSTRAP to "st_grafica_bootstrap", OperacionEstad.QQ to "st_grafica_qq", OperacionEstad.KRUSKAL_WALLIS to "st_grafica_grupos")) {
            vm.cambiar(EntradaEstad(operacion = op))
            vm.ejemplo()
            vm.calcular()
            val t = withTimeout(30_000) { vm.estado.first { !it.enCurso && it.salida is SalidaEstad.Terminada }.salida } as SalidaEstad.Terminada
            assertEquals(listOf(etiqueta), t.graficos.map { it.etiqueta }, "$op")
        }
    }
}
