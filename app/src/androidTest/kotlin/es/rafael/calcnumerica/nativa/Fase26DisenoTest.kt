package es.rafael.calcnumerica.nativa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.physics.Rozamiento
import es.rafael.calcnumerica.nativa.ui.bio.EjemploGen
import es.rafael.calcnumerica.nativa.ui.bio.EjemploNeu
import es.rafael.calcnumerica.nativa.ui.bio.EstadoGenetica
import es.rafael.calcnumerica.nativa.ui.bio.EstadoNeuronas
import es.rafael.calcnumerica.nativa.ui.bio.GeneticaContenido
import es.rafael.calcnumerica.nativa.ui.bio.InterpreteGen
import es.rafael.calcnumerica.nativa.ui.bio.InterpreteNeu
import es.rafael.calcnumerica.nativa.ui.bio.ModoNeurona
import es.rafael.calcnumerica.nativa.ui.bio.NeuronasContenido
import es.rafael.calcnumerica.nativa.ui.bio.SalidaGen
import es.rafael.calcnumerica.nativa.ui.bio.SalidaNeu
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploElec
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploMec
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploSchT
import es.rafael.calcnumerica.nativa.ui.fisica.EjemploTub
import es.rafael.calcnumerica.nativa.ui.fisica.ElectrostaticaContenido
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoElectrostatica
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoMecanica
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoSchrodingerTiempo
import es.rafael.calcnumerica.nativa.ui.fisica.EstadoTuberias
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteElec
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteMec
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteSchT
import es.rafael.calcnumerica.nativa.ui.fisica.InterpreteTub
import es.rafael.calcnumerica.nativa.ui.fisica.MecanicaContenido
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaElec
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaMec
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaSchT
import es.rafael.calcnumerica.nativa.ui.fisica.SalidaTub
import es.rafael.calcnumerica.nativa.ui.fisica.SchrodingerTiempoContenido
import es.rafael.calcnumerica.nativa.ui.fisica.TuberiasContenido
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Diseño de los seis módulos nuevos de la fase 26 (Mecánica, Electrostática, Genética de poblaciones, Neuronas, Schrödinger en el tiempo y
 * Tuberías) en 320×640, 360×780 y horizontal: cada ejemplo con sus campos y su resultado calculado (gráficas, animaciones y tarjeta).
 */
@RunWith(AndroidJUnit4::class)
class Fase26DisenoTest {
    @get:Rule
    val regla = createComposeRule()

    private val ctx get() = ContextoLimitado(Limites.Predeterminados)

    /** Pinta el caso [k] de [casos] con [contenido] en los tres tamaños y comprueba que cada etiqueta cabe a lo ancho y empieza dentro del marco. */
    private fun probar(casos: List<List<String>>, contenido: @Composable (Int) -> Unit) {
        var ancho by mutableIntStateOf(320)
        var alto by mutableIntStateOf(640)
        var caso by mutableIntStateOf(0)
        regla.setContent {
            val ventana = LocalWindowInfo.current.containerSize
            val actual = LocalDensity.current
            val densidad = minOf(ventana.width / ancho.toFloat(), ventana.height / alto.toFloat())
            CompositionLocalProvider(LocalDensity provides Density(densidad, actual.fontScale)) {
                CalculadoraTheme {
                    Box(Modifier.requiredSize(ancho.dp, alto.dp).consumeWindowInsets(WindowInsets.systemBars).testTag("marco")) { contenido(caso) }
                }
            }
        }
        for ((w, h) in listOf(320 to 640, 360 to 780, 640 to 360)) {
            for ((k, etiquetas) in casos.withIndex()) {
                ancho = w
                alto = h
                caso = k
                regla.waitForIdle()
                regla.abrirFormulario() // fase 29A: al pasar de un caso calculado a otro, el armazón pliega el formulario
                regla.waitForIdle()
                val donde = "${w}x$h, caso $k"
                val marco = regla.onNodeWithTag("marco").getUnclippedBoundsInRoot()
                val dentro = DpRect(marco.left, marco.top, marco.left + w.dp, marco.top + h.dp)
                for (tag in etiquetas) {
                    // fase 29A: «>x» = tocar x antes de seguir (la pestaña de una gráfica del carrusel)
                    if (tag.startsWith(">")) {
                        regla.onNodeWithTag(tag.drop(1), useUnmergedTree = true).performScrollTo().performClick()
                        regla.waitForIdle()
                        continue
                    }
                    val nodo = regla.enFormulario(tag, useUnmergedTree = true)
                    nodo.performScrollTo()
                    val b = nodo.getUnclippedBoundsInRoot()
                    assertTrue("$tag se sale del ancho en $donde: $b", b.left >= dentro.left - 0.5.dp && b.right <= dentro.right + 0.5.dp)
                    // fase 29A: lo que es más alto que la pantalla (la tarjeta entera en horizontal) no puede empezar dentro: basta con que se vea
                    if (b.bottom - b.top < h.dp) assertTrue("$tag queda fuera del marco en $donde: $b", masAltoQueElMarco(b, dentro) || b.top >= dentro.top - 0.5.dp && b.top < dentro.bottom)
                    else assertTrue("$tag no se ve en $donde: $b", b.bottom > dentro.top && b.top < dentro.bottom)
                }
            }
        }
    }

    @Test
    fun mecanica() {
        val estados = EjemploMec.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteMec.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoMecanica(e, SalidaMec.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor, e, Contexto()) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            // fase 29A: las gráficas van en un carrusel: se toca la pestaña de cada una antes de buscarla
            val graficas = if (e.operacion == MetodoId.FIS_DOBLE_PENDULO) listOf("me_animacion", "me_reproducir", ">pestana_me_grafica_1", "me_grafica_1", ">pestana_me_grafica_2", "me_grafica_2")
            else listOf("me_grafica_1", ">pestana_me_grafica_2", "me_grafica_2")
            listOf("fila_ejemplos", "me_operaciones", "enlace_ficha", "me_calcular", "tarjeta_resultado_me", "veredicto_me", "acciones_resultado_me", "me_g") + when (e.operacion) {
                MetodoId.FIS_PENDULO -> listOf("me_longitud", "me_amplitud", "me_res_periodo", "me_res_periodo_edo")
                MetodoId.FIS_DOBLE_PENDULO -> listOf("me_m1", "me_m2", "me_l1", "me_l2", "me_theta1", "me_theta2", "me_omega1", "me_omega2", "me_t_final", "me_h", "me_delta", "me_res_energia", "me_res_lyapunov")
                else -> listOf("me_v0", "me_angulo", "me_rozamientos", "me_res_alcance", "me_res_optimo") + if (e.rozamiento != Rozamiento.NINGUNO) listOf("me_k") else emptyList()
            } + graficas
        }
        probar(casos) { k -> MecanicaContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }

    @Test
    fun electrostatica() {
        val estados = EjemploElec.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteElec.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoElectrostatica(e, SalidaElec.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("el_operaciones", "enlace_ficha", "el_vista", "el_punto", "el_celdas", "el_calcular", "tarjeta_resultado_el", "el_grafica", "el_res_punto") + when (e.operacion) {
                MetodoId.FIS_ELECTROSTATICA -> listOf("el_cargas", "el_hilos", "el_circulo", "el_lineas")
                MetodoId.FIS_MAGNETOSTATICA -> listOf("el_corrientes", "el_circulo", "el_res_ley")
                else -> listOf("el_conductores", "el_lineas", "el_res_cargas", "el_res_capacidad")
            }
        }
        probar(casos) { k -> ElectrostaticaContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }

    @Test
    fun genetica() {
        val estados = EjemploGen.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteGen.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoGenetica(e, SalidaGen.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("ge_operaciones", "enlace_ficha", "ge_calcular", "tarjeta_resultado_ge", "ge_grafica_1") + when (e.operacion) {
                MetodoId.BIO_HARDY_WEINBERG -> listOf("ge_naa", "ge_naa_het", "ge_naa_rec", "ge_res_hw", "ge_res_veredicto")
                MetodoId.BIO_SELECCION -> listOf("ge_p0", "ge_eficacias", "ge_mu", "ge_nu", "ge_generaciones", "ge_res_final", "ge_res_equilibrios")
                else -> listOf("ge_p0", "ge_eficacias", "ge_n", "ge_replicas", "ge_semilla", "ge_res_fijacion", "ge_grafica_2")
            }
        }
        probar(casos) { k -> GeneticaContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }

    @Test
    fun neuronas() {
        val estados = EjemploNeu.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteNeu.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoNeuronas(e, SalidaNeu.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("ne_operaciones", "ne_modos", "enlace_ficha", "ne_t_final", "ne_calcular", "tarjeta_resultado_ne", "ne_grafica_1", "ne_grafica_2") +
                if (e.modo == ModoNeurona.SIMULAR) listOf("ne_corriente", "ne_res_disparos", "ne_res_equilibrio", "ne_grafica_3") else listOf("ne_i_min", "ne_i_max", "ne_puntos", "ne_res_hopf")
        }
        probar(casos) { k -> NeuronasContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }

    @Test
    fun schrodingerEnElTiempo() {
        val estados = EjemploSchT.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteSchT.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoSchrodingerTiempo(e, SalidaSchT.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val etiquetas = listOf(
            "st_potencial", "st_a", "st_b", "st_masa", "st_x0", "st_sigma0", "st_k0", "st_n", "st_dt", "st_t_final", "st_absorbente", "st_umbral", "st_calcular",
            "enlace_ficha", "tarjeta_resultado_st", "st_res_transmitida", "st_res_observables", "st_animacion", "st_reproducir", "st_grafica_posicion", "st_grafica_probabilidades",
        )
        probar(estados.map { etiquetas }) { k -> SchrodingerTiempoContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }

    @Test
    fun tuberias() {
        val estados = EjemploTub.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteTub.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoTuberias(e, SalidaTub.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("tu_operaciones", "enlace_ficha", "tu_calcular", "tarjeta_resultado_tu", "tu_grafica", "tu_viscosidad") + if (e.operacion == MetodoId.FIS_TUBERIA) {
                listOf("tu_diametro", "tu_rugosidad", "tu_caudal", "tu_longitud", "tu_densidad", "tu_res_friccion", "tu_res_perdida")
            } else {
                listOf("tu_nudos", "tu_tramos", "tu_res_red", "tu_res_cross")
            }
        }
        probar(casos) { k -> TuberiasContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }
}
