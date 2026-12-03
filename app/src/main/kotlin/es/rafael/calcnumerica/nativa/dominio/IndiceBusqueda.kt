package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.Definiciones
import es.rafael.calcnumerica.nativa.ui.comoTexto
import es.rafael.calcnumerica.nativa.ui.nombreRes

/** La ruta de la Ayuda abierta en una sección. */
fun rutaAyuda(seccion: String): String = "$RUTA_AYUDA?seccion=$seccion"

/**
 * El índice de la búsqueda (fase 16A): todos los módulos, todos los métodos (llevan a su módulo), las funciones del lenguaje (se insertan en la
 * calculadora), las variables y funciones del proyecto abierto y las secciones de la Ayuda. [texto] da el texto de un recurso (en la app,
 * `Resources::getString`; en las pruebas, cualquier función).
 */
object IndiceBusqueda {
    /** [ocultos]: los módulos desactivados en Ajustes (fase 20B); no salen, ni sus métodos. */
    fun construir(texto: (Int) -> String, ayuda: List<SeccionAyuda>, definiciones: Definiciones, ocultos: Set<Modulo> = emptySet()): List<Hallazgo> {
        val modulos = Modulo.entries.filter { it !in ocultos || !it.desactivable }.map { m ->
            Hallazgo(TipoHallazgo.MODULO, texto(m.nombre), texto(m.descripcion), AccionHallazgo.Abrir(m.ruta), m.nivel, claves = m.name.replace('_', ' ') + " " + texto(m.tarea))
        }
        val metodos = MetodoId.entries.filter { Niveles.moduloDe(it) !in ocultos }.map { m ->
            val modulo = Niveles.moduloDe(m)
            // los no lineales están en el menú de Sistemas, pero tienen su propia pantalla (se llega desde Sistemas)
            val ruta = if (m in es.rafael.calcnumerica.nativa.ui.nolineales.METODOS_NO_LINEALES_PUBLICOS) RUTA_NO_LINEALES else modulo.ruta
            Hallazgo(
                TipoHallazgo.METODO, texto(m.nombreRes()), texto(R.string.bus_en_modulo).replace("%1\$s", texto(modulo.nombre)),
                AccionHallazgo.Abrir(ruta, m), Niveles.efectivo(m), claves = m.name.replace('_', ' ') + " " + SinonimosMetodos.de(m),
            )
        }
        val funciones = FuncionesLenguaje.TODAS.map { f ->
            Hallazgo(TipoHallazgo.FUNCION, f.firma, texto(f.descripcion), AccionHallazgo.Insertar(f.insertar), claves = "${f.nombre} ${texto(f.grupo.nombre)}")
        }
        val mias = definiciones.variables.map { v ->
            Hallazgo(TipoHallazgo.MIA, v.nombre, v.fuente ?: v.valor?.comoTexto().orEmpty(), AccionHallazgo.Insertar(v.nombre), claves = texto(R.string.bus_variable))
        } + definiciones.funciones.map { f ->
            Hallazgo(TipoHallazgo.MIA, f.descripcion, texto(R.string.bus_funcion_propia), AccionHallazgo.Insertar("${f.nombre}("), claves = f.nombre)
        }
        val secciones = ayuda.map { s ->
            Hallazgo(TipoHallazgo.AYUDA, s.titulo, s.parrafos.firstOrNull().orEmpty(), AccionHallazgo.Abrir(rutaAyuda(s.id)), claves = s.parrafos.drop(1).joinToString(" ") + " " + texto(R.string.ay_titulo))
        }
        return modulos + metodos + funciones + mias + secciones
    }
}
