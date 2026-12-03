package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.Nivel

/** Fase 20B: la calculadora es la pantalla principal y no se puede desactivar; los demás módulos, sí (Ajustes → Módulos). */
val Modulo.desactivable: Boolean get() = this != Modulo.CALCULADORA

/**
 * La lista de módulos del catálogo (fase 20B): los del [nivel] del proyecto, sin los desactivados en Ajustes, filtrados por el buscador. La consulta
 * no distingue mayúsculas ni tildes, y cada palabra debe aparecer en el nombre, en la descripción o (fase 30C) en la tarea del módulo ([texto] da el texto de un recurso).
 */
object ListaModulos {
    fun visibles(nivel: Nivel, ocultos: Set<Modulo>, consulta: String, texto: (Int) -> String): List<Modulo> {
        return Niveles.modulos(nivel).filter { m -> (!m.desactivable || m !in ocultos) && Buscador.coincide(consulta, texto(m.nombre), texto(m.descripcion), texto(m.tarea)) }
    }
}
