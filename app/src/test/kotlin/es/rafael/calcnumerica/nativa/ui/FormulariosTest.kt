package es.rafael.calcnumerica.nativa.ui

import es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Restaurar tras un cierre (PLAN 15B): cada formulario guarda TODOS sus campos y los recupera tal cual. Si alguien añade un campo a una entrada y no
 * lo añade aquí, la cuenta de campos no cuadra y esta prueba falla.
 */
class FormulariosTest {
    @Suppress("UNCHECKED_CAST")
    private val todos: List<Pair<Formulario<Any>, Any>> = listOf(
        Formularios.CALCULADORA to EditorGuardado(),
        Formularios.RAICES to es.rafael.calcnumerica.nativa.ui.raices.EntradaRaices(),
        Formularios.LABORATORIO to es.rafael.calcnumerica.nativa.ui.raices.EntradaLab(),
        Formularios.DERIVADAS to es.rafael.calcnumerica.nativa.ui.derivadas.EntradaDeriv(),
        Formularios.INTEGRALES to es.rafael.calcnumerica.nativa.ui.integrales.EntradaInteg(),
        Formularios.GRAFICOS to es.rafael.calcnumerica.nativa.ui.graficos.EntradaGraficos(),
        Formularios.MATRICES to es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices(),
        Formularios.DISPERSOS to es.rafael.calcnumerica.nativa.ui.dispersos.EntradaDispersa(),
        Formularios.NO_LINEALES to es.rafael.calcnumerica.nativa.ui.nolineales.EntradaNoLineal(),
        Formularios.OPTIMIZACION to es.rafael.calcnumerica.nativa.ui.optimizacion.EntradaOptimizacion(),
        Formularios.INTERPOLACION to es.rafael.calcnumerica.nativa.ui.interpolacion.EntradaInterp(),
        Formularios.EDO to es.rafael.calcnumerica.nativa.ui.edo.EntradaEdo(),
        Formularios.CONTORNO to es.rafael.calcnumerica.nativa.ui.contorno.EntradaContorno(),
        Formularios.MULTIPLES to es.rafael.calcnumerica.nativa.ui.multiples.EntradaMultiple(),
        Formularios.TRES_D to es.rafael.calcnumerica.nativa.ui.graficos3d.EntradaTresD(),
        Formularios.CONVERSOR to es.rafael.calcnumerica.nativa.ui.conversor.EntradaConversor(),
        Formularios.COMPARACIONES to es.rafael.calcnumerica.nativa.ui.comparaciones.EntradaCmp(),
        Formularios.STURM_LIOUVILLE to es.rafael.calcnumerica.nativa.ui.espectral.EntradaSturmLiouville(), // fase 23B
        Formularios.SCHRODINGER to es.rafael.calcnumerica.nativa.ui.espectral.EntradaSchrodinger(), // fase 23C
        Formularios.OSCILADORES to es.rafael.calcnumerica.nativa.ui.fisica.EntradaOsciladores(), // fase 23E
        Formularios.ORBITAL to es.rafael.calcnumerica.nativa.ui.fisica.EntradaOrbital(), // fase 23F
        Formularios.CIRCUITOS to es.rafael.calcnumerica.nativa.ui.fisica.EntradaCircuitos(), // fase 24A
        Formularios.CALOR_FISICO to es.rafael.calcnumerica.nativa.ui.fisica.EntradaCalor(), // fase 24B
        Formularios.VECTORIAL to es.rafael.calcnumerica.nativa.ui.vectorial.EntradaVectorial(), // fase 25B
        Formularios.COMPLEJA to es.rafael.calcnumerica.nativa.ui.compleja.EntradaCompleja(), // fase 25C
        Formularios.QUE_NUMERO to es.rafael.calcnumerica.nativa.ui.quenumero.EntradaQueNumero(), // fase 25D
        Formularios.PROGRAMAS to es.rafael.calcnumerica.nativa.ui.programas.EntradaProgramas(), // fase 27J
        Formularios.COMBINATORIA to es.rafael.calcnumerica.nativa.ui.combinatoria.EntradaCombinatoria(), // fase 27F
        Formularios.MULTIVARIANTE to es.rafael.calcnumerica.nativa.ui.multivariante.EntradaMultivariante(), // fase 27E
        Formularios.EC_INTEGRAL to es.rafael.calcnumerica.nativa.ui.integralesecuaciones.EntradaEcIntegral(), // fase 27D
        Formularios.EDO_EXACTA to es.rafael.calcnumerica.nativa.ui.edoexacta.EntradaEdoExacta(), // fase 27C
        Formularios.PRIMITIVAS to es.rafael.calcnumerica.nativa.ui.primitivas.EntradaPrimitiva(), // fase 27B
        Formularios.ALGEBRA_POLI to es.rafael.calcnumerica.nativa.ui.algebrapoli.EntradaAlgebraPoli(), // fase 27A
        Formularios.GRAFOS to es.rafael.calcnumerica.nativa.ui.grafos.EntradaGrafo(), // fase 25E
        Formularios.RETARDOS to es.rafael.calcnumerica.nativa.ui.retardos.EntradaRetardo(), // fase 25F
        Formularios.CAOS to es.rafael.calcnumerica.nativa.ui.caos.EntradaCaos(), // fase 25G
        Formularios.CRECIMIENTO to es.rafael.calcnumerica.nativa.ui.bio.EntradaCrecimiento(), // fase 24C
        Formularios.MECANICA to es.rafael.calcnumerica.nativa.ui.fisica.EntradaMecanica(), // fase 26D
        Formularios.ELECTROSTATICA to es.rafael.calcnumerica.nativa.ui.fisica.EntradaElectrostatica(), // fase 26E
        Formularios.GENETICA to es.rafael.calcnumerica.nativa.ui.bio.EntradaGenetica(), // fase 26G
        Formularios.FISICA_ESTADISTICA to es.rafael.calcnumerica.nativa.ui.fisica.EntradaMC(), // fase 26M
        Formularios.REACCION_DIFUSION to es.rafael.calcnumerica.nativa.ui.bio.EntradaRD(), // fase 26I
        Formularios.TERMODINAMICA to es.rafael.calcnumerica.nativa.ui.fisica.EntradaTermo(), // fase 26L
        Formularios.OPTICA to es.rafael.calcnumerica.nativa.ui.fisica.EntradaOptica(), // fase 26K
        Formularios.CINETICA_QUIMICA to es.rafael.calcnumerica.nativa.ui.quimica.EntradaCinetica(), // fase 26O
        Formularios.FARMACOCINETICA to es.rafael.calcnumerica.nativa.ui.bio.EntradaFarmaco(), // fase 26A
        Formularios.ACIDO_BASE to es.rafael.calcnumerica.nativa.ui.quimica.EntradaAcidoBase(), // fase 26F
        Formularios.ENZIMAS to es.rafael.calcnumerica.nativa.ui.bio.EntradaEnzimas(), // fase 26C
        Formularios.NEURONAS to es.rafael.calcnumerica.nativa.ui.bio.EntradaNeuronas(), // fase 26H
        Formularios.SCHRODINGER_TIEMPO to es.rafael.calcnumerica.nativa.ui.fisica.EntradaSchrodingerTiempo(), // fase 26J
        Formularios.TUBERIAS to es.rafael.calcnumerica.nativa.ui.fisica.EntradaTuberias(), // fase 26N
        Formularios.ECOLOGIA to es.rafael.calcnumerica.nativa.ui.bio.EntradaEcologia(), // fase 24E
        Formularios.EPIDEMIAS to es.rafael.calcnumerica.nativa.ui.bio.EntradaEpidemia(), // fase 24F
        Formularios.TEJIDO to es.rafael.calcnumerica.nativa.ui.bio.EntradaTejido(), // fases 24G y 24H
        Formularios.ELEMENTOS_FINITOS to es.rafael.calcnumerica.nativa.ui.fem.EntradaEF(), // fase 23H
    ).map { (f, e) -> (f as Formulario<Any>) to e }

    private fun campos(o: Any) = o.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }

    @Test
    fun cadaFormularioGuardaTodosSusCamposYLosRecupera() {
        for ((f, base) in todos) {
            val clase = base.javaClass.simpleName
            assertEquals("campos de $clase", campos(base).size, f.campos.size)
            assertEquals("nombres repetidos en $clase", f.campos.size, f.campos.map { it.nombre }.toSet().size)
            // todo cambiado: cada campo de la entrada es distinto del de por omisión…
            val cambiada = f.campos.fold(base) { acc, c -> c.cambiar(acc) }
            for (campo in campos(base)) assertNotEquals("$clase.${campo.name} no lo cambia ningún campo", campo.get(base), campo.get(cambiada))
            // …y vuelve igual
            assertEquals(clase, cambiada, f.restaurar(f.guardar(cambiada)))
            assertEquals(clase, base, f.restaurar(f.guardar(base)))
        }
    }

    @Test
    fun loQueNoSeEntiendeQuedaComoAntes() {
        val f = Formularios.RAICES
        assertNull(f.restaurar("esto no es JSON"))
        // un campo que falta o es de otro tipo, o un método que no existe, deja su valor de por omisión; los demás se recuperan
        val e = f.restaurar("""{"funcion":"x^2-2","metodo":"NO_EXISTE","maxIter":{"a":1}}""")
        assertEquals(EntradaRaices(funcion = "x^2-2"), e)
        // una matriz cuyas celdas no cuadran con sus dimensiones no se restaura
        val m = Formularios.MATRICES.restaurar("""{"a":{"filas":2,"columnas":2,"celdas":["1"]}}""")
        assertEquals(es.rafael.calcnumerica.nativa.ui.matrices.EntradaMatrices(), m)
        assertTrue(Formulario.MAX_CARACTERES >= 10_000)
    }
}
