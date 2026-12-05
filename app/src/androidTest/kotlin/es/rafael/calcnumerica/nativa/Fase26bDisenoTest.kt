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
import es.rafael.calcnumerica.nativa.ui.bio.*
import es.rafael.calcnumerica.nativa.ui.quimica.*
import es.rafael.calcnumerica.nativa.ui.fisica.*
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Diseño de los ocho módulos de las subfases aplazadas de la fase 26 (A, C, F, I, K, L, M y O) en 320×640, 360×780 y horizontal: cada ejemplo
 * con sus campos y su resultado calculado (gráficas, animaciones y tarjeta).
 */
@RunWith(AndroidJUnit4::class)
class Fase26bDisenoTest {
    @get:Rule
    val regla = createComposeRule()

    /**
     * Los ejemplos se calculan con los límites de la app salvo el de tiempo, de 120 s: esta prueba mira el diseño, no la rapidez, y en el emulador
     * cargado (dos a la vez) la cinética estocástica pasaba a veces de los 30 s (tras los lotes 5 y 6). La rapidez la miden sus pruebas propias.
     */
    private val ctx get() = ContextoLimitado(Limites.Predeterminados.copy(maxTiempoMs = 120_000L))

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
    fun enzimas() {
        val estados = EjemploEnz.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteEnz.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoEnzimas(e, SalidaEnz.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("fila_ejemplos", "en_operaciones", "enlace_ficha", "en_calcular", "en_nivel", "tarjeta_resultado_en", "veredicto_en", "en_res_ajuste", "en_grafica_1") + when (e.operacion) {
                MetodoId.BIO_ENZIMA -> listOf("en_modelos", "en_formula", "en_datos", "en_res_param_0", "en_res_param_1", ">pestana_en_grafica_2", "en_grafica_2") +
                    if (e.modelo == es.rafael.calcnumerica.core.bio.ModeloEnzima.MICHAELIS_MENTEN) listOf("en_res_linealizadas") else listOf("en_res_param_2")
                else -> listOf("en_dosis", "en_res_dosis_0", "en_res_dosis_3")
            }
        }
        probar(casos) { k -> EnzimasContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }


    @Test
    fun acidoBase() {
        val estados = EjemploAB.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteAB.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoAcidoBase(e, SalidaAB.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            // una disolución sin componentes débiles (HCl) no tiene diagrama de especiación
            val conGrafica = (s.salida as SalidaAB.Terminada).presentacion?.primera != null
            listOf("fila_ejemplos", "ab_operaciones", "enlace_ficha", "ab_calcular", "ab_componentes", "ab_pkw", "tarjeta_resultado_ab", "veredicto_ab") + (if (conGrafica) listOf("ab_grafica_1") else emptyList()) + when (e.operacion) {
                MetodoId.QUIM_VALORACION -> listOf("ab_titulante", "ab_v0", "ab_v_final", "ab_puntos", "ab_res_equivalencias", "ab_res_extremos", ">pestana_ab_grafica_2", "ab_grafica_2")
                else -> listOf("ab_res_ph", "ab_res_iones") + if (conGrafica) listOf("ab_res_especies", "ab_res_especie_0") else emptyList()
            }
        }
        probar(casos) { k -> AcidoBaseContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }


    @Test
    fun farmacocinetica() {
        val estados = EjemploPK.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpretePK.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoFarmaco(e, SalidaPK.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("fila_ejemplos", "pk_aviso", "pk_operaciones", "pk_modelos", "pk_vias", "enlace_ficha", "pk_calcular", "pk_cantidad", "tarjeta_resultado_pk", "veredicto_pk", "pk_grafica_1", ">pestana_pk_grafica_2", "pk_grafica_2") +
                if (e.operacion == MetodoId.BIO_FARMACO_AJUSTE) listOf("pk_datos", "pk_nivel", "pk_res_param_0", "pk_res_param_1", "pk_res_derivados")
                else listOf("pk_n_dosis", "pk_intervalo", "pk_t_final", "pk_k10", "pk_v", "pk_res_cmax", "pk_res_auc")
        }
        probar(casos) { k -> FarmacoContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }


    @Test
    fun cineticaQuimica() {
        val estados = EjemploCin.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteCin.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoCinetica(e, SalidaCin.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("fila_ejemplos", "cq_operaciones", "enlace_ficha", "cq_calcular", "cq_mecanismo", "cq_parametros", "cq_iniciales", "tarjeta_resultado_cq", "veredicto_cq", "cq_grafica_1") + when (e.operacion) {
                MetodoId.REAC_AJUSTE_K -> listOf("cq_metodos", "cq_ajustar", "cq_observadas", "cq_datos", "cq_nivel", "cq_res_param_0", "cq_res_r2")
                MetodoId.REAC_CINETICA_ESTOCASTICA -> listOf("cq_t_final", "cq_realizaciones", "cq_semilla", "cq_res_estocastica", ">pestana_cq_grafica_2", "cq_grafica_2")
                else -> listOf("cq_metodos", "cq_t_final", "cq_puntos", "cq_logaritmico", "cq_intermedias", "cq_res_final", "cq_res_pasos", ">pestana_cq_grafica_2", "cq_grafica_2")
            }
        }
        probar(casos) { k -> CineticaContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }


    @Test
    fun optica() {
        val estados = EjemploOpt.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteOpt.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoOptica(e, SalidaOpt.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("fila_ejemplos", "op_operaciones", "enlace_ficha", "op_calcular", "tarjeta_resultado_op", "veredicto_op", "op_grafica") + when (e.operacion) {
                MetodoId.FIS_OPTICA_SNELL -> listOf("op_indices", "op_angulo", "op_res_angulos", "op_res_fresnel")
                MetodoId.FIS_FRAUNHOFER -> listOf("op_aberturas", "op_lambda", "op_maximo") + if (e.abertura == ModoAbertura.ESCRITA) listOf("op_tramos", "op_res_fft") else listOf("op_a")
                MetodoId.FIS_FRESNEL_BORDE -> listOf("op_lambda", "op_z", "op_x_min", "op_x_max", "op_res_borde")
                else -> listOf("op_elementos", "op_objeto", "op_altura", "op_res_imagen", "op_res_focal", "op_res_matriz")
            }
        }
        probar(casos) { k -> OpticaContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }


    @Test
    fun termodinamica() {
        val estados = EjemploTm.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteTm.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoTermo(e, SalidaTm.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("fila_ejemplos", "tm_unidades", "tm_operaciones", "enlace_ficha", "tm_calcular", "tarjeta_resultado_tm", "veredicto_tm", "tm_grafica") + when (e.operacion) {
                MetodoId.FIS_TERMO_CICLO -> listOf("tm_ciclos", "tm_gamma", "tm_n", "tm_res_rendimiento", "tm_res_proceso_0", "tm_res_estado_0")
                else -> listOf("tm_ecuaciones", "tm_temperaturas", "tm_v_min", "tm_v_max", "tm_res_t_0")
            }
        }
        probar(casos) { k -> TermoContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }


    @Test
    fun reaccionDifusion() {
        val estados = EjemploRD.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteRD.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoRD(e, SalidaRD.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("fila_ejemplos", "rd_operaciones", "rd_modelos", "enlace_ficha", "rd_calcular", "rd_formula", "rd_parametros", "rd_du", "tarjeta_resultado_rd", "veredicto_rd") +
                if (e.operacion == MetodoId.BIO_TURING) listOf("rd_dv", "rd_res_banda", "rd_grafica_dispersion")
                else listOf("rd_dominio", "rd_celdas", "rd_longitud", "rd_dt", "rd_t_final", "rd_fotogramas", "rd_semilla", "rd_instante", "rd_grafica_patron", "rd_reproducir", "rd_res_pasos")
        }
        probar(casos) { k -> ReaccionDifusionContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }


    @Test
    fun fisicaEstadistica() {
        val estados = EjemploMC.entries.map { ej ->
            val e = ej.entrada
            val (plan, _) = InterpreteMC.planear(e, Contexto())
            val r = plan!!.ejecutar(ctx)
            EstadoMC(e, SalidaMC.Terminada(plan.metodo, r, 7, (r as? Resultado.Exito)?.let { plan.presentar(it.valor) }, e))
        }
        val casos = estados.map { s ->
            val e = s.entrada
            listOf("fila_ejemplos", "mc_operaciones", "enlace_ficha", "mc_calcular", "tarjeta_resultado_mc", "veredicto_mc", "mc_semilla") + when (e.operacion) {
                MetodoId.FIS_ISING -> listOf("mc_dinamicas", "mc_lado", "mc_temperatura", "mc_campo", "mc_barridos", "mc_instante", "mc_grafica_espines", "mc_reproducir", "mc_res_ising")
                MetodoId.FIS_ISING_BARRIDO -> listOf("mc_dinamicas", "mc_t_min", "mc_t_max", "mc_n_t", "mc_termalizacion", "mc_medida", "mc_res_pico", "mc_grafica_0")
                MetodoId.FIS_CAMINATA -> listOf("mc_dimension", "mc_pasos", "mc_caminantes", "mc_res_caminata", "mc_grafica_0")
                else -> listOf("mc_lado", "mc_p", "mc_replicas", "mc_res_racimos", "mc_grafica_0")
            }
        }
        probar(casos) { k -> MonteCarloContenido(estados[k], {}, {}, {}, {}, null, {}) }
    }
}
