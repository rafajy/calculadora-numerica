package es.rafael.calcnumerica.nativa.ejemplos

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.algebrapoli.AlgebraPoliViewModel
import es.rafael.calcnumerica.nativa.ui.algebrapoli.EjemploAlgebraPoli
import es.rafael.calcnumerica.nativa.ui.algebrapoli.SalidaAlgebraPoli
import es.rafael.calcnumerica.nativa.ui.aplicaciones.AplicacionesViewModel
import es.rafael.calcnumerica.nativa.ui.aplicaciones.EjemploAplicacionesNombrado
import es.rafael.calcnumerica.nativa.ui.aplicaciones.SalidaAplicacion
import es.rafael.calcnumerica.nativa.ui.aproximacion.AproximacionViewModel
import es.rafael.calcnumerica.nativa.ui.aproximacion.EjemploAproximacionNombrado
import es.rafael.calcnumerica.nativa.ui.aproximacion.SalidaAprox
import es.rafael.calcnumerica.nativa.ui.bio.CrecimientoViewModel
import es.rafael.calcnumerica.nativa.ui.bio.EcologiaViewModel
import es.rafael.calcnumerica.nativa.ui.bio.EjemploCrec
import es.rafael.calcnumerica.nativa.ui.bio.EjemploEco
import es.rafael.calcnumerica.nativa.ui.bio.EjemploEpi
import es.rafael.calcnumerica.nativa.ui.bio.EjemploGen
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploMC
import es.rafael.calcnumerica.nativa.ui.fisica.MonteCarloViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaMC
import es.rafael.calcnumerica.nativa.ui.bio.EjemploRD
import es.rafael.calcnumerica.nativa.ui.bio.ReaccionDifusionViewModel
import es.rafael.calcnumerica.nativa.ui.bio.SalidaRD
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploTm
import es.rafael.calcnumerica.nativa.ui.fisica.TermoViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaTm
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploOpt
import es.rafael.calcnumerica.nativa.ui.fisica.OpticaViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaOpt
import es.rafael.calcnumerica.nativa.ui.quimica.EjemploCin
import es.rafael.calcnumerica.nativa.ui.quimica.CineticaViewModel
import es.rafael.calcnumerica.nativa.ui.quimica.SalidaCin
import es.rafael.calcnumerica.nativa.ui.bio.EjemploPK
import es.rafael.calcnumerica.nativa.ui.bio.FarmacoViewModel
import es.rafael.calcnumerica.nativa.ui.bio.SalidaPK
import es.rafael.calcnumerica.nativa.ui.quimica.EjemploAB
import es.rafael.calcnumerica.nativa.ui.quimica.AcidoBaseViewModel
import es.rafael.calcnumerica.nativa.ui.quimica.SalidaAB
import es.rafael.calcnumerica.nativa.ui.bio.EjemploEnz
import es.rafael.calcnumerica.nativa.ui.bio.EnzimasViewModel
import es.rafael.calcnumerica.nativa.ui.bio.SalidaEnz
import es.rafael.calcnumerica.nativa.ui.bio.EjemploNeu
import es.rafael.calcnumerica.nativa.ui.bio.EjemploTej
import es.rafael.calcnumerica.nativa.ui.bio.EpidemiasViewModel
import es.rafael.calcnumerica.nativa.ui.bio.GeneticaViewModel
import es.rafael.calcnumerica.nativa.ui.bio.NeuronasViewModel
import es.rafael.calcnumerica.nativa.ui.bio.SalidaCrec
import es.rafael.calcnumerica.nativa.ui.bio.SalidaEco
import es.rafael.calcnumerica.nativa.ui.bio.SalidaEpi
import es.rafael.calcnumerica.nativa.ui.bio.SalidaGen
import es.rafael.calcnumerica.nativa.ui.bio.SalidaNeu
import es.rafael.calcnumerica.nativa.ui.bio.SalidaTej
import es.rafael.calcnumerica.nativa.ui.bio.TejidoViewModel
import es.rafael.calcnumerica.nativa.ui.caos.CaosViewModel
import es.rafael.calcnumerica.nativa.ui.caos.EjemploCaos
import es.rafael.calcnumerica.nativa.ui.caos.SalidaCaos
import es.rafael.calcnumerica.nativa.ui.combinatoria.CombinatoriaViewModel
import es.rafael.calcnumerica.nativa.ui.combinatoria.EjemploCombinatoria
import es.rafael.calcnumerica.nativa.ui.combinatoria.SalidaCombinatoria
import es.rafael.calcnumerica.nativa.ui.comparaciones.ComparacionesViewModel
import es.rafael.calcnumerica.nativa.ui.comparaciones.EjemploComparacionesNombrado
import es.rafael.calcnumerica.nativa.ui.comparaciones.SalidaCmp
import es.rafael.calcnumerica.nativa.ui.compleja.ComplejaViewModel
import es.rafael.calcnumerica.nativa.ui.compleja.EjemploCompleja
import es.rafael.calcnumerica.nativa.ui.compleja.SalidaCompleja
import es.rafael.calcnumerica.nativa.ui.contorno.ContornoViewModel
import es.rafael.calcnumerica.nativa.ui.contorno.EjemploContorno
import es.rafael.calcnumerica.nativa.ui.contorno.SalidaContorno
import es.rafael.calcnumerica.nativa.ui.derivadas.DerivadasViewModel
import es.rafael.calcnumerica.nativa.ui.derivadas.EjemploDerivadasNombrado
import es.rafael.calcnumerica.nativa.ui.derivadas.SalidaDeriv
import es.rafael.calcnumerica.nativa.ui.edo.EdoViewModel
import es.rafael.calcnumerica.nativa.ui.edo.EjemploEdo
import es.rafael.calcnumerica.nativa.ui.edo.SalidaEdo
import es.rafael.calcnumerica.nativa.ui.edoexacta.EdoExactaViewModel
import es.rafael.calcnumerica.nativa.ui.edoexacta.EjemploEdoExacta
import es.rafael.calcnumerica.nativa.ui.edoexacta.SalidaEdoExacta
import es.rafael.calcnumerica.nativa.ui.edp.EdpViewModel
import es.rafael.calcnumerica.nativa.ui.edp.EjemploEdpNombrado
import es.rafael.calcnumerica.nativa.ui.edp.SalidaEdp
import es.rafael.calcnumerica.nativa.ui.enteros.EjemploEnterosNombrado
import es.rafael.calcnumerica.nativa.ui.enteros.EnterosViewModel
import es.rafael.calcnumerica.nativa.ui.enteros.SalidaEnteros
import es.rafael.calcnumerica.nativa.ui.espectral.EjemploSturmLiouville
import es.rafael.calcnumerica.nativa.ui.espectral.SalidaSturmLiouville
import es.rafael.calcnumerica.nativa.ui.espectral.SturmLiouvilleViewModel
import es.rafael.calcnumerica.nativa.ui.estadistica.EjemploEstadisticaNombrado
import es.rafael.calcnumerica.nativa.ui.estadistica.EstadisticaViewModel
import es.rafael.calcnumerica.nativa.ui.estadistica.SalidaEstad
import es.rafael.calcnumerica.nativa.ui.exacta.EjemploExactaNombrado
import es.rafael.calcnumerica.nativa.ui.exacta.ExactaViewModel
import es.rafael.calcnumerica.nativa.ui.exacta.SalidaExacta
import es.rafael.calcnumerica.nativa.ui.fem.EjemploEF
import es.rafael.calcnumerica.nativa.ui.fem.ElementosFinitosViewModel
import es.rafael.calcnumerica.nativa.ui.fem.SalidaEF
import es.rafael.calcnumerica.nativa.ui.finanzas.EjemploFinanzasNombrado
import es.rafael.calcnumerica.nativa.ui.finanzas.FinanzasViewModel
import es.rafael.calcnumerica.nativa.ui.finanzas.SalidaFinanzas
import es.rafael.calcnumerica.nativa.ui.fisica.CalorFisicoViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.CircuitosViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploCalor
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploCirc
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploElec
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploMec
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploOrbital
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploOsc
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploSchT
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploTub
import es.rafael.calcnumerica.nativa.ui.fisica.ElectrostaticaViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.MecanicaViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.OrbitalViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.OsciladoresViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaCalor
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaCirc
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaElec
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaMec
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaOrbital
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaOsc
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaSchT
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaTub
import es.rafael.calcnumerica.nativa.ui.fisica.SchrodingerTiempoViewModel
import es.rafael.calcnumerica.nativa.ui.fisica.TuberiasViewModel
import es.rafael.calcnumerica.nativa.ui.fourier.EjemploFourierNombrado
import es.rafael.calcnumerica.nativa.ui.fourier.FourierViewModel
import es.rafael.calcnumerica.nativa.ui.fourier.SalidaFourier
import es.rafael.calcnumerica.nativa.ui.graficos3d.EjemploTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.SalidaTresD
import es.rafael.calcnumerica.nativa.ui.graficos3d.TresDViewModel
import es.rafael.calcnumerica.nativa.ui.grafos.EjemploGrafo
import es.rafael.calcnumerica.nativa.ui.grafos.GrafosViewModel
import es.rafael.calcnumerica.nativa.ui.grafos.SalidaGrafo
import es.rafael.calcnumerica.nativa.ui.integrales.EjemploIntegralesNombrado
import es.rafael.calcnumerica.nativa.ui.integrales.IntegralesViewModel
import es.rafael.calcnumerica.nativa.ui.integrales.SalidaInteg
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EcIntegralViewModel
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EjemploEcIntegral
import es.rafael.calcnumerica.nativa.ui.integralesecuaciones.SalidaEcIntegral
import es.rafael.calcnumerica.nativa.ui.interpolacion.EjemploInterpolacionNombrado
import es.rafael.calcnumerica.nativa.ui.interpolacion.InterpolacionViewModel
import es.rafael.calcnumerica.nativa.ui.interpolacion.SalidaInterp
import es.rafael.calcnumerica.nativa.ui.iteraciones.EjemploIteracionesNombrado
import es.rafael.calcnumerica.nativa.ui.iteraciones.IteracionesViewModel
import es.rafael.calcnumerica.nativa.ui.iteraciones.SalidaIteraciones
import es.rafael.calcnumerica.nativa.ui.laplace.EjemploLaplaceNombrado
import es.rafael.calcnumerica.nativa.ui.laplace.LaplaceViewModel
import es.rafael.calcnumerica.nativa.ui.laplace.SalidaLaplace
import es.rafael.calcnumerica.nativa.ui.multiples.EjemploMultiple
import es.rafael.calcnumerica.nativa.ui.multiples.MultiplesViewModel
import es.rafael.calcnumerica.nativa.ui.multiples.SalidaMultiple
import es.rafael.calcnumerica.nativa.ui.multivariante.EjemploMultivariante
import es.rafael.calcnumerica.nativa.ui.multivariante.MultivarianteViewModel
import es.rafael.calcnumerica.nativa.ui.multivariante.SalidaMultivariante
import es.rafael.calcnumerica.nativa.ui.nolineales.EjemploNoLineal
import es.rafael.calcnumerica.nativa.ui.nolineales.NoLinealesViewModel
import es.rafael.calcnumerica.nativa.ui.nolineales.SalidaNoLineal
import es.rafael.calcnumerica.nativa.ui.optimizacion.EjemploOptimizacion
import es.rafael.calcnumerica.nativa.ui.optimizacion.OptimizacionViewModel
import es.rafael.calcnumerica.nativa.ui.optimizacion.SalidaOptimizacion
import es.rafael.calcnumerica.nativa.ui.polinomios.EjemploPolinomiosNombrado
import es.rafael.calcnumerica.nativa.ui.polinomios.PolinomiosViewModel
import es.rafael.calcnumerica.nativa.ui.polinomios.SalidaPolinomios
import es.rafael.calcnumerica.nativa.ui.primitivas.EjemploPrimitiva
import es.rafael.calcnumerica.nativa.ui.primitivas.PrimitivasViewModel
import es.rafael.calcnumerica.nativa.ui.primitivas.SalidaPrimitiva
import es.rafael.calcnumerica.nativa.ui.programas.EjemploProgramas
import es.rafael.calcnumerica.nativa.ui.programas.ProgramasViewModel
import es.rafael.calcnumerica.nativa.ui.programas.SalidaProgramas
import es.rafael.calcnumerica.nativa.ui.quenumero.EjemploQueNumero
import es.rafael.calcnumerica.nativa.ui.quenumero.QueNumeroViewModel
import es.rafael.calcnumerica.nativa.ui.quenumero.SalidaQueNumero
import es.rafael.calcnumerica.nativa.ui.quimica.EjemploQuimicaNombrado
import es.rafael.calcnumerica.nativa.ui.quimica.QuimicaViewModel
import es.rafael.calcnumerica.nativa.ui.quimica.SalidaQuimica
import es.rafael.calcnumerica.nativa.ui.raices.EjemploLaboratorioNombrado
import es.rafael.calcnumerica.nativa.ui.raices.EjemploRaices
import es.rafael.calcnumerica.nativa.ui.raices.LaboratorioViewModel
import es.rafael.calcnumerica.nativa.ui.raices.RaicesViewModel
import es.rafael.calcnumerica.nativa.ui.raices.SalidaLab
import es.rafael.calcnumerica.nativa.ui.raices.SalidaRaices
import es.rafael.calcnumerica.nativa.ui.retardos.EjemploRetardo
import es.rafael.calcnumerica.nativa.ui.retardos.RetardosViewModel
import es.rafael.calcnumerica.nativa.ui.retardos.SalidaRetardo
import es.rafael.calcnumerica.nativa.ui.series.EjemploSeriesNombrado
import es.rafael.calcnumerica.nativa.ui.series.SalidaSeries
import es.rafael.calcnumerica.nativa.ui.series.SeriesViewModel
import es.rafael.calcnumerica.nativa.ui.simplificacion.EjemploSimplificacionNombrado
import es.rafael.calcnumerica.nativa.ui.simplificacion.SalidaSimplificacion
import es.rafael.calcnumerica.nativa.ui.simplificacion.SimplificacionViewModel
import es.rafael.calcnumerica.nativa.ui.tabla.EjemploTablaValoresNombrado
import es.rafael.calcnumerica.nativa.ui.tabla.SalidaTabla
import es.rafael.calcnumerica.nativa.ui.tabla.TablaValoresViewModel
import es.rafael.calcnumerica.nativa.ui.vectorial.EjemploVectorial
import es.rafael.calcnumerica.nativa.ui.vectorial.SalidaVectorial
import es.rafael.calcnumerica.nativa.ui.vectorial.VectorialViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val LIMITE = 180_000L

/**
 * Fase 29D: TODOS los ejemplos de TODOS los módulos se ejecutan con el mismo ViewModel que en la app: terminan con un resultado, salvo los
 * marcados en [FALLOS_ESPERADOS] (los «fallos instructivos»), que deben fallar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EjemplosTodosTest {
    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun <E : Enum<E>> comprobar(ejemplos: List<E>, exito: suspend (E) -> Boolean) = runBlocking {
        val mal = mutableListOf<String>()
        for (ej in ejemplos) {
            val clave = "${ej.javaClass.simpleName}.${ej.name}"
            val esperado = clave !in FALLOS_ESPERADOS
            val dio = try { exito(ej) } catch (e: Throwable) { mal += "$clave: ${e::class.simpleName} ${e.message}"; continue }
            if (dio != esperado) mal += "$clave: " + (if (esperado) "falla y no debería" else "debería fallar y no falla")
        }
        assertTrue(mal.joinToString("\n"), mal.isEmpty())
    }

    @Test
    fun algebraPoli() = comprobar(EjemploAlgebraPoli.entries) { ej ->
        val vm = AlgebraPoliViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaAlgebraPoli.Nada } }.salida
        (s as? SalidaAlgebraPoli.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun aplicaciones() = comprobar(EjemploAplicacionesNombrado.entries) { ej ->
        val vm = AplicacionesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaAplicacion.Nada } }.salida
        s !is SalidaAplicacion.ErrorEntrada && s !is SalidaAplicacion.Interrumpido
    }

    @Test
    fun aproximacion() = comprobar(EjemploAproximacionNombrado.entries) { ej ->
        val vm = AproximacionViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaAprox.Nada } }.salida
        (s as? SalidaAprox.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun crec() = comprobar(EjemploCrec.entries) { ej ->
        val vm = CrecimientoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCrec.Nada } }.salida
        (s as? SalidaCrec.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun eco() = comprobar(EjemploEco.entries) { ej ->
        val vm = EcologiaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEco.Nada } }.salida
        (s as? SalidaEco.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun epi() = comprobar(EjemploEpi.entries) { ej ->
        val vm = EpidemiasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEpi.Nada } }.salida
        (s as? SalidaEpi.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun enz() = comprobar(EjemploEnz.entries) { ej ->
        val vm = EnzimasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEnz.Nada } }.salida
        (s as? SalidaEnz.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun ab() = comprobar(EjemploAB.entries) { ej ->
        val vm = AcidoBaseViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaAB.Nada } }.salida
        (s as? SalidaAB.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun pk() = comprobar(EjemploPK.entries) { ej ->
        val vm = FarmacoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaPK.Nada } }.salida
        (s as? SalidaPK.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun cin() = comprobar(EjemploCin.entries) { ej ->
        val vm = CineticaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCin.Nada } }.salida
        (s as? SalidaCin.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun opt() = comprobar(EjemploOpt.entries) { ej ->
        val vm = OpticaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaOpt.Nada } }.salida
        (s as? SalidaOpt.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun tm() = comprobar(EjemploTm.entries) { ej ->
        val vm = TermoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaTm.Nada } }.salida
        (s as? SalidaTm.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun rd() = comprobar(EjemploRD.entries) { ej ->
        val vm = ReaccionDifusionViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaRD.Nada } }.salida
        (s as? SalidaRD.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun mc() = comprobar(EjemploMC.entries) { ej ->
        val vm = MonteCarloViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaMC.Nada } }.salida
        (s as? SalidaMC.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun gen() = comprobar(EjemploGen.entries) { ej ->
        val vm = GeneticaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaGen.Nada } }.salida
        (s as? SalidaGen.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun neu() = comprobar(EjemploNeu.entries) { ej ->
        val vm = NeuronasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaNeu.Nada } }.salida
        (s as? SalidaNeu.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun tej() = comprobar(EjemploTej.entries) { ej ->
        val vm = TejidoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaTej.Nada } }.salida
        (s as? SalidaTej.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun caos() = comprobar(EjemploCaos.entries) { ej ->
        val vm = CaosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCaos.Nada } }.salida
        (s as? SalidaCaos.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun combinatoria() = comprobar(EjemploCombinatoria.entries) { ej ->
        val vm = CombinatoriaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCombinatoria.Nada } }.salida
        (s as? SalidaCombinatoria.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun comparaciones() = comprobar(EjemploComparacionesNombrado.entries) { ej ->
        val vm = ComparacionesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCmp.Nada } }.salida
        (s as? SalidaCmp.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun compleja() = comprobar(EjemploCompleja.entries) { ej ->
        val vm = ComplejaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCompleja.Nada } }.salida
        (s as? SalidaCompleja.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun contorno() = comprobar(EjemploContorno.entries) { ej ->
        val vm = ContornoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaContorno.Nada } }.salida
        (s as? SalidaContorno.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun derivadas() = comprobar(EjemploDerivadasNombrado.entries) { ej ->
        val vm = DerivadasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaDeriv.Nada } }.salida
        (s as? SalidaDeriv.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun edo() = comprobar(EjemploEdo.entries) { ej ->
        val vm = EdoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEdo.Nada } }.salida
        (s as? SalidaEdo.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun edoExacta() = comprobar(EjemploEdoExacta.entries) { ej ->
        val vm = EdoExactaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEdoExacta.Nada } }.salida
        (s as? SalidaEdoExacta.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun edp() = comprobar(EjemploEdpNombrado.entries) { ej ->
        val vm = EdpViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEdp.Nada } }.salida
        (s as? SalidaEdp.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun enteros() = comprobar(EjemploEnterosNombrado.entries) { ej ->
        val vm = EnterosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEnteros.Nada } }.salida
        s !is SalidaEnteros.ErrorEntrada && s !is SalidaEnteros.Interrumpido
    }

    @Test
    fun sturmLiouville() = comprobar(EjemploSturmLiouville.entries) { ej ->
        val vm = SturmLiouvilleViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaSturmLiouville.Nada } }.salida
        (s as? SalidaSturmLiouville.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun estadistica() = comprobar(EjemploEstadisticaNombrado.entries) { ej ->
        val vm = EstadisticaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEstad.Nada } }.salida
        (s as? SalidaEstad.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun exacta() = comprobar(EjemploExactaNombrado.entries) { ej ->
        val vm = ExactaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaExacta.Nada } }.salida
        s !is SalidaExacta.ErrorEntrada && s !is SalidaExacta.Interrumpido
    }

    @Test
    fun eF() = comprobar(EjemploEF.entries) { ej ->
        val vm = ElementosFinitosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEF.Nada } }.salida
        (s as? SalidaEF.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun finanzas() = comprobar(EjemploFinanzasNombrado.entries) { ej ->
        val vm = FinanzasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaFinanzas.Nada } }.salida
        s !is SalidaFinanzas.ErrorEntrada && s !is SalidaFinanzas.Interrumpido
    }

    @Test
    fun calor() = comprobar(EjemploCalor.entries) { ej ->
        val vm = CalorFisicoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCalor.Nada } }.salida
        (s as? SalidaCalor.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun circ() = comprobar(EjemploCirc.entries) { ej ->
        val vm = CircuitosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaCirc.Nada } }.salida
        (s as? SalidaCirc.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun elec() = comprobar(EjemploElec.entries) { ej ->
        val vm = ElectrostaticaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaElec.Nada } }.salida
        (s as? SalidaElec.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun mec() = comprobar(EjemploMec.entries) { ej ->
        val vm = MecanicaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaMec.Nada } }.salida
        (s as? SalidaMec.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun orbital() = comprobar(EjemploOrbital.entries) { ej ->
        val vm = OrbitalViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaOrbital.Nada } }.salida
        (s as? SalidaOrbital.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun osc() = comprobar(EjemploOsc.entries) { ej ->
        val vm = OsciladoresViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaOsc.Nada } }.salida
        (s as? SalidaOsc.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun schT() = comprobar(EjemploSchT.entries) { ej ->
        val vm = SchrodingerTiempoViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaSchT.Nada } }.salida
        (s as? SalidaSchT.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun tub() = comprobar(EjemploTub.entries) { ej ->
        val vm = TuberiasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaTub.Nada } }.salida
        (s as? SalidaTub.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun fourier() = comprobar(EjemploFourierNombrado.entries) { ej ->
        val vm = FourierViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaFourier.Nada } }.salida
        (s as? SalidaFourier.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun tresD() = comprobar(EjemploTresD.entries) { ej ->
        val vm = TresDViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaTresD.Nada } }.salida
        (s as? SalidaTresD.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun grafo() = comprobar(EjemploGrafo.entries) { ej ->
        val vm = GrafosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaGrafo.Nada } }.salida
        (s as? SalidaGrafo.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun integrales() = comprobar(EjemploIntegralesNombrado.entries) { ej ->
        val vm = IntegralesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaInteg.Nada } }.salida
        (s as? SalidaInteg.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun ecIntegral() = comprobar(EjemploEcIntegral.entries) { ej ->
        val vm = EcIntegralViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaEcIntegral.Nada } }.salida
        (s as? SalidaEcIntegral.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun interpolacion() = comprobar(EjemploInterpolacionNombrado.entries) { ej ->
        val vm = InterpolacionViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaInterp.Nada } }.salida
        (s as? SalidaInterp.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun iteraciones() = comprobar(EjemploIteracionesNombrado.entries) { ej ->
        val vm = IteracionesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaIteraciones.Nada } }.salida
        (s as? SalidaIteraciones.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun laplace() = comprobar(EjemploLaplaceNombrado.entries) { ej ->
        val vm = LaplaceViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaLaplace.Nada } }.salida
        (s as? SalidaLaplace.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun multiple() = comprobar(EjemploMultiple.entries) { ej ->
        val vm = MultiplesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaMultiple.Nada } }.salida
        (s as? SalidaMultiple.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun multivariante() = comprobar(EjemploMultivariante.entries) { ej ->
        val vm = MultivarianteViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaMultivariante.Nada } }.salida
        (s as? SalidaMultivariante.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun noLineal() = comprobar(EjemploNoLineal.entries) { ej ->
        val vm = NoLinealesViewModel(SesionCalculo())
        vm.cargarEjemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaNoLineal.Nada } }.salida
        (s as? SalidaNoLineal.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun optimizacion() = comprobar(EjemploOptimizacion.entries) { ej ->
        val vm = OptimizacionViewModel(SesionCalculo())
        vm.cargarEjemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaOptimizacion.Nada } }.salida
        (s as? SalidaOptimizacion.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun polinomios() = comprobar(EjemploPolinomiosNombrado.entries) { ej ->
        val vm = PolinomiosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaPolinomios.Nada } }.salida
        (s as? SalidaPolinomios.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun primitiva() = comprobar(EjemploPrimitiva.entries) { ej ->
        val vm = PrimitivasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaPrimitiva.Nada } }.salida
        (s as? SalidaPrimitiva.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun programas() = comprobar(EjemploProgramas.entries) { ej ->
        val vm = ProgramasViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaProgramas.Nada } }.salida
        (s as? SalidaProgramas.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun queNumero() = comprobar(EjemploQueNumero.entries) { ej ->
        val vm = QueNumeroViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaQueNumero.Nada } }.salida
        (s as? SalidaQueNumero.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun quimica() = comprobar(EjemploQuimicaNombrado.entries) { ej ->
        val vm = QuimicaViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaQuimica.Nada } }.salida
        s !is SalidaQuimica.ErrorEntrada && s !is SalidaQuimica.Interrumpido
    }

    @Test
    fun laboratorio() = comprobar(EjemploLaboratorioNombrado.entries) { ej ->
        val vm = LaboratorioViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaLab.Nada } }.salida
        (s as? SalidaLab.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun raices() = comprobar(EjemploRaices.entries) { ej ->
        val vm = RaicesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaRaices.Nada } }.salida
        (s as? SalidaRaices.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun retardo() = comprobar(EjemploRetardo.entries) { ej ->
        val vm = RetardosViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaRetardo.Nada } }.salida
        (s as? SalidaRetardo.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun series() = comprobar(EjemploSeriesNombrado.entries) { ej ->
        val vm = SeriesViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaSeries.Nada } }.salida
        (s as? SalidaSeries.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun simplificacion() = comprobar(EjemploSimplificacionNombrado.entries) { ej ->
        val vm = SimplificacionViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaSimplificacion.Nada } }.salida
        (s as? SalidaSimplificacion.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun tablaValores() = comprobar(EjemploTablaValoresNombrado.entries) { ej ->
        val vm = TablaValoresViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaTabla.Nada } }.salida
        (s as? SalidaTabla.Terminada)?.resultado as? Resultado.Exito<*> != null
    }

    @Test
    fun vectorial() = comprobar(EjemploVectorial.entries) { ej ->
        val vm = VectorialViewModel(SesionCalculo())
        vm.ejemplo(ej)
        vm.calcular()
        val s = withTimeout(LIMITE) { vm.estado.first { !it.enCurso && it.salida !is SalidaVectorial.Nada } }.salida
        (s as? SalidaVectorial.Terminada)?.resultado as? Resultado.Exito<*> != null
    }
}

/** Los ejemplos que fallan a propósito (un fallo instructivo: el error tipado es lo que se quiere mostrar). */
internal val FALLOS_ESPERADOS = setOf(
    "EjemploRaices.POLO", "EjemploRaices.SIN_SIGNO",
    "EjemploNoLineal.SIN_RAIZ", "EjemploGrafo.CICLO_NEGATIVO", "EjemploOptimizacion.NO_ACOTADA", "EjemploOptimizacion.INFACTIBLE",
    "EjemploPrimitiva.NO_ELEMENTAL", "EjemploProgramas.BUCLE", "EjemploContorno.INCOMPATIBLE", "EjemploContorno.SIN_UNICIDAD",
    "EjemploSeriesNombrado.LATERALES",
)
