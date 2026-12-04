package es.rafael.calcnumerica.nativa.ui.ajustes

import es.rafael.calcnumerica.nativa.datos.conEstilo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.Nivel
import es.rafael.calcnumerica.nativa.datos.AjustesApp
import es.rafael.calcnumerica.nativa.datos.TamanoAlternativas
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.desactivable
import es.rafael.calcnumerica.nativa.datos.Proyecto
import es.rafael.calcnumerica.nativa.datos.Tema
import es.rafael.calcnumerica.nativa.datos.Paleta
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EstadoAjustes(val ajustes: AjustesApp, val proyecto: Proyecto)

/**
 * Ajustes (SPEC §2, PLAN 15A): el nivel de uso del proyecto abierto y los ajustes de la aplicación (tema, escala de la interfaz y límites de los
 * cálculos). Cada cambio se guarda al momento.
 */
class AjustesViewModel(private val sesion: SesionCalculo) : ViewModel() {
    val estado: StateFlow<EstadoAjustes> = combine(sesion.ajustes, sesion.proyectoActivo, ::EstadoAjustes)
        .stateIn(viewModelScope, SharingStarted.Eagerly, EstadoAjustes(sesion.ajustes.value, sesion.proyectoActivo.value))

    fun nivel(n: Nivel) {
        viewModelScope.launch { sesion.cambiarNivel(n) }
    }

    private fun cambiar(f: (AjustesApp) -> AjustesApp) {
        viewModelScope.launch { sesion.cambiarAjustes(f) }
    }

    fun tema(t: Tema) = cambiar { it.copy(tema = t) }

    fun escala(e: Float) = cambiar { it.copy(escala = e) }

    fun tiempo(s: Int) = cambiar { it.copy(tiempoMaximoS = s) }

    fun evaluaciones(n: Long) = cambiar { it.copy(evaluacionesMaximas = n) }

    fun formato(f: FormatoNumeros) = cambiar { it.copy(formato = f) }

    fun tecladoAlternativo(activado: Boolean) = cambiar { it.copy(tecladoAlternativo = activado) }

    fun tamanoAlternativas(t: TamanoAlternativas) = cambiar { it.copy(tamanoAlternativas = t) }

    fun tecladoAppEnModulos(app: Boolean) = cambiar { it.copy(tecladoAppEnModulos = app) }

    /** Fase 20B: activa o desactiva un módulo (la calculadora no se puede desactivar). */
    fun moduloActivo(m: Modulo, activo: Boolean) {
        if (!m.desactivable) return
        cambiar { it.copy(modulosOcultos = if (activo) it.modulosOcultos - m.name else it.modulosOcultos + m.name) }
    }

    fun catalogoCompacto(compacto: Boolean) = cambiar { it.copy(catalogoCompacto = compacto) }

    /** Fase 29A. */
    fun paleta(p: Paleta) = cambiar { it.copy(paleta = p) }

    /** A-001: el estilo de la interfaz (Atlas trae su paleta solo si se seguía la de por omisión: [conEstilo]). */
    fun estilo(e: es.rafael.calcnumerica.nativa.datos.EstiloInterfaz) = cambiar { it.conEstilo(e) }

    /** A-002: la densidad de la interfaz (elegida, ya no sigue al estilo). */
    fun densidad(d: es.rafael.calcnumerica.nativa.datos.Densidad) = cambiar { it.copy(densidad = d) }

    /** Fase 29A: tocar un ejemplo también calcula. */
    fun ejemploCalcula(calcula: Boolean) = cambiar { it.copy(ejemploCalcula = calcula) }

    /** Fase 29A: las gráficas de un resultado en carrusel (true) o una debajo de otra. */
    fun graficasEnCarrusel(carrusel: Boolean) = cambiar { it.copy(graficasEnCarrusel = carrusel) }

    fun catalogoPorCampo(porCampo: Boolean) = cambiar { it.copy(catalogoPorCampo = porCampo) }

    /** Fase 30A: las ayudas para entender (cifras del resultado, minigráfica, fórmula, vibración) y volver a ver la bienvenida. */
    fun cifrasResultado(c: es.rafael.calcnumerica.nativa.datos.CifrasResultado) = cambiar { it.copy(cifrasResultado = c) }
    fun minigrafica(si: Boolean) = cambiar { it.copy(minigrafica = si) }

    /** Fase 30B: la barra compacta (Inicio · Calculadora · Módulos · Mis datos · ⋮). */
    fun barraCompacta(si: Boolean) = cambiar { it.copy(barraCompacta = si) }

    /** Fase 30G: «Lectura fácil». */
    fun lecturaFacil(si: Boolean) = cambiar { it.copy(lecturaFacil = si) }

    /** Fase 30A: la vista previa de la calculadora (el valor según se escribe). */
    fun vistaPrevia(si: Boolean) = cambiar { it.copy(vistaPrevia = si) }
    fun formulaBonita(si: Boolean) = cambiar { it.copy(formulaBonita = si) }
    fun vibracion(si: Boolean) = cambiar { it.copy(vibracion = si) }
    fun verBienvenida() = cambiar { it.copy(bienvenidaVista = false) }

    /** Vuelve a los ajustes por omisión de tema, escala, límites y formato de los números (el teclado y el nivel de los proyectos no se tocan). */
    fun restablecer() = cambiar {
        AjustesApp(
            perfilTeclado = it.perfilTeclado, favoritas = it.favoritas, tecladoAlternativo = it.tecladoAlternativo,
            tamanoAlternativas = it.tamanoAlternativas, tecladoAppEnModulos = it.tecladoAppEnModulos,
            modulosOcultos = it.modulosOcultos, catalogoCompacto = it.catalogoCompacto, modoHistorial = it.modoHistorial,
            bienvenidaVista = it.bienvenidaVista, // fase 30A: restablecer no vuelve a mostrar la bienvenida
        )
    }
}
