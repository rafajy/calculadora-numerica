package es.rafael.calcnumerica.nativa.sesion

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.expr.Interprete
import es.rafael.calcnumerica.nativa.datos.AlmacenEnMemoria
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.ui.derivadas.DerivadasViewModel
import es.rafael.calcnumerica.nativa.ui.edo.EdoViewModel
import es.rafael.calcnumerica.nativa.ui.estadistica.EstadisticaViewModel
import es.rafael.calcnumerica.nativa.ui.estadistica.OperacionEstad
import es.rafael.calcnumerica.nativa.ui.nolineales.NoLinealesViewModel
import es.rafael.calcnumerica.nativa.ui.optimizacion.OptimizacionViewModel
import es.rafael.calcnumerica.nativa.ui.raices.RaicesViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Fase 29B: los recientes y favoritos del catálogo son de cada proyecto y se guardan; un método pedido por la búsqueda lo elige su módulo. */
class SesionCatalogoTest {
    private fun sesion(almacen: AlmacenEnMemoria = AlmacenEnMemoria()) =
        SesionCalculo(Interprete(), almacen, esperaCarga = true).also { runBlocking { it.cargar() } }

    @Test
    fun recientesYFavoritosPorProyectoQueSobrevivenACerrarLaApp() = runBlocking<Unit> {
        val almacen = AlmacenEnMemoria()
        val s = sesion(almacen)
        val p1 = s.proyectoActivo.value
        s.registrarModulo(Modulo.RAICES)
        s.registrarModulo(Modulo.EDO)
        s.alternarFavorito(Modulo.FOURIER)
        assertEquals(listOf(Modulo.EDO, Modulo.RAICES), s.modulosRecientes.value)
        assertEquals(listOf(Modulo.FOURIER), s.favoritos.value)
        // otro proyecto empieza sin nada y tiene los suyos
        s.crearProyecto("Otro")
        assertEquals(emptyList<Modulo>(), s.modulosRecientes.value)
        assertEquals(emptyList<Modulo>(), s.favoritos.value)
        s.alternarFavorito(Modulo.MATRICES)
        s.cambiarProyecto(p1.id)
        assertEquals(listOf(Modulo.EDO, Modulo.RAICES), s.modulosRecientes.value)
        assertEquals(listOf(Modulo.FOURIER), s.favoritos.value)
        // cerrar y abrir
        val r = sesion(almacen)
        assertEquals(listOf(Modulo.EDO, Modulo.RAICES), r.modulosRecientes.value)
        assertEquals(listOf(Modulo.FOURIER), r.favoritos.value)
        // quitar la estrella también se guarda
        r.alternarFavorito(Modulo.FOURIER)
        assertEquals(emptyList<Modulo>(), sesion(almacen).favoritos.value)
    }

    @Test
    fun elMetodoPedidoLoEligeSuModuloUnaSolaVez() {
        val s = sesion()
        s.pedirMetodo(MetodoId.NEWTON)
        val rz = RaicesViewModel(s)
        rz.recibirMetodo()
        assertEquals(MetodoId.NEWTON, rz.estado.value.entrada.metodo)
        // ya se recogió: otra pantalla de Raíces no lo vuelve a elegir
        assertNull(s.tomarMetodo(Modulo.RAICES))
        s.pedirMetodo(MetodoId.DERIV_RICHARDSON)
        s.pedirMetodo(MetodoId.EDO_RK4)
        s.pedirMetodo(MetodoId.OPT_NELDER_MEAD)
        s.pedirMetodo(MetodoId.ESTAD_ANOVA)
        s.pedirMetodo(MetodoId.NOLINEAL_DOGLEG)
        // un método de otro módulo no cambia este
        val rz2 = RaicesViewModel(s).also { it.recibirMetodo() }
        assertEquals(MetodoId.RAICES_AUTOMATICO, rz2.estado.value.entrada.metodo)
        assertEquals(MetodoId.DERIV_RICHARDSON, DerivadasViewModel(s).also { it.recibirMetodo() }.estado.value.entrada.metodo)
        assertEquals(MetodoId.EDO_RK4, EdoViewModel(s).also { it.recibirMetodo() }.estado.value.entrada.metodo)
        assertEquals(MetodoId.OPT_NELDER_MEAD, OptimizacionViewModel(s).also { it.recibirMetodo() }.estado.value.entrada.operacion)
        assertEquals(OperacionEstad.entries.first { it.metodo == MetodoId.ESTAD_ANOVA }, EstadisticaViewModel(s).also { it.recibirMetodo() }.estado.value.entrada.operacion)
        assertEquals(MetodoId.NOLINEAL_DOGLEG, NoLinealesViewModel(s).also { it.recibirMetodo() }.estado.value.entrada.operacion)
    }
}
