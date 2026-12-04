package es.rafael.calcnumerica.nativa.datos

import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.nativa.dominio.Exponente
import es.rafael.calcnumerica.nativa.dominio.FormatoNumeros
import es.rafael.calcnumerica.nativa.dominio.Modulo
import es.rafael.calcnumerica.nativa.dominio.desactivable
import es.rafael.calcnumerica.nativa.dominio.Notacion

/** Tema de color (SPEC §2: «claro/oscuro/sistema»). */
enum class Tema { SISTEMA, CLARO, OSCURO }

/** Fase 29A: la paleta de colores. La del sistema (Material You) toma los colores del fondo de pantalla en Android 12 o posterior. */
enum class Paleta { AZUL_PIZARRA, VERDE_PETROLEO, TINTA_AMBAR, GRANATE, VIOLETA, GRAFITO, AZUL_MINERAL, SISTEMA }

/**
 * A-002 (agente A): la densidad de la interfaz: márgenes y separaciones (nunca el tamaño de la letra ni de lo que se toca). Sin elegir, la del
 * estilo: Compacta en Atlas, Normal en Actual.
 */
enum class Densidad { NORMAL, COMPACTA }

/**
 * Propuesta A-001 (agente A): el estilo de la interfaz. «Actual» es el de siempre; «Atlas», más sobrio y denso (esquinas de 6 dp, densidad
 * compacta por omisión, interpretación plegada…), con la paleta «Azul mineral» como pareja natural. Se añade: no sustituye nada.
 */
enum class EstiloInterfaz { ACTUAL, ATLAS }

/**
 * A-001: cambia al estilo [e] sin pisar una paleta elegida: Atlas trae «Azul mineral» solo si se seguía la de por omisión (azul pizarra), y volver a
 * Actual devuelve la de por omisión solo si se tenía la de Atlas.
 */
fun AjustesApp.conEstilo(e: EstiloInterfaz): AjustesApp = copy(
    estilo = e,
    paleta = when {
        e == EstiloInterfaz.ATLAS && paleta == Paleta.AZUL_PIZARRA -> Paleta.AZUL_MINERAL
        e == EstiloInterfaz.ACTUAL && paleta == Paleta.AZUL_MINERAL -> Paleta.AZUL_PIZARRA
        else -> paleta
    },
)

/**
 * Fase 30A: cómo se escribe la cifra principal de un resultado. Por omisión, todas las cifras con las que el error estimado no avala en gris;
 * o solo las fiables (con «+N» para ver el resto); o todas iguales (como antes). Lo que se copia o se guarda va siempre completo.
 */
enum class CifrasResultado { DUDOSAS_EN_GRIS, SOLO_FIABLES, TODAS_IGUALES }

/** Fase 18B: el tamaño de la etiqueta pequeña que muestra la alternativa de cada tecla (en sp). */
enum class TamanoAlternativas(val sp: Float) { PEQUENO(9f), MEDIANO(11f), GRANDE(13f) }

/**
 * Los ajustes de la APLICACIÓN (no de un proyecto): tema, escala de la interfaz, límites de los cálculos (PLAN, decisión 5: «30 s y 10⁷
 * evaluaciones, configurables en Ajustes») y el teclado de la calculadora (perfil, funciones favoritas y teclado alternativo). El nivel de uso NO está aquí: va con
 * cada proyecto.
 *
 * Se guardan como pares clave/valor en la tabla `ajustes` (sin migración). Un valor ilegible o fuera de las opciones se lee como el de por omisión.
 */
data class AjustesApp(
    val tema: Tema = Tema.SISTEMA,
    /** Factor de la escala de la interfaz (una de [ESCALAS]); la pantalla puede aplicar menos si no cabe (ver `EscalaInterfaz`). */
    val escala: Float = 1f,
    /** Tiempo máximo de un cálculo, en segundos (uno de [TIEMPOS]). */
    val tiempoMaximoS: Int = 30,
    /** Evaluaciones máximas de las funciones del usuario en un cálculo (una de [EVALUACIONES]). */
    val evaluacionesMaximas: Long = 10_000_000L,
    /** Nombre del perfil de teclado de la calculadora (`PerfilTeclado.name`), o `null` = el de por omisión. */
    val perfilTeclado: String? = null,
    /** Funciones favoritas del teclado (`sin`, `sqrt`…). */
    val favoritas: Set<String> = emptySet(),
    /** Cómo se muestran los números: cifras, notación y separador decimal (fase 17A). */
    val formato: FormatoNumeros = FormatoNumeros(),
    /** Fase 18A: el teclado tiene la tecla ⇧ con las alternativas de cada tecla (en lugar de %). */
    val tecladoAlternativo: Boolean = true,
    /** Fase 18B: el tamaño de las alternativas dibujadas en pequeño. */
    val tamanoAlternativas: TamanoAlternativas = TamanoAlternativas.MEDIANO,
    /** Fase 18B: los campos de los módulos se escriben con el teclado de la app (si no, con el de Android). */
    val tecladoAppEnModulos: Boolean = true,
    /** Fase 20B: los módulos desactivados (`Modulo.name`): no salen en el catálogo ni en la búsqueda. La calculadora no se puede desactivar. */
    val modulosOcultos: Set<String> = emptySet(),
    /** Fase 20B: la lista de módulos compacta (solo los nombres, en rejilla) en lugar de la detallada. */
    val catalogoCompacto: Boolean = false,
    /** Fase 29A: la paleta de colores de la app. */
    val paleta: Paleta = Paleta.AZUL_PIZARRA,
    /** Fase 29A: tocar un ejemplo rellena el formulario y, si es `true`, además calcula. */
    val ejemploCalcula: Boolean = false,
    /** Fase 29A: las gráficas de un resultado en un carrusel (una a la vista) o, si es `false`, una debajo de otra como antes. */
    val graficasEnCarrusel: Boolean = true,
    /** Fase 29B: el catálogo por campos (todos los módulos, con lo de nivel Avanzado) en lugar de por niveles; el nivel del proyecto no cambia. */
    val catalogoPorCampo: Boolean = false,
    /** Auditoría 2026-11-29, CAMBIO-02 (DUDA-07): la calculadora estaba en el modo Historial (se recuerda al abrir; las entradas eN, no). */
    val modoHistorial: Boolean = false,
    /** Fase 30A: cómo se escriben las cifras de la cifra principal de un resultado. */
    val cifrasResultado: CifrasResultado = CifrasResultado.DUDOSAS_EN_GRIS,
    /** Fase 30A: una minigráfica de f(x), en vivo, bajo el campo de la función (Raíces y, en la 30D, más módulos). Apagada salvo que se active. */
    val minigrafica: Boolean = false,
    /** Fase 30A: en la calculadora, el valor de lo escrito según se escribe («= 3,548…» en gris). Apagada salvo que se active. */
    val vistaPrevia: Boolean = false,
    /** Fase 30A: la expresión en notación matemática (fracciones, raíces, exponentes) encima del campo donde se escribe. */
    val formulaBonita: Boolean = true,
    /** Fase 30A: vibración suave al pulsar las teclas de la calculadora. */
    val vibracion: Boolean = true,
    /** Fase 30B (decisión 5): la barra compacta (Inicio · Calculadora · Módulos · Mis datos · ⋮) en lugar de la de 8 botones. */
    val barraCompacta: Boolean = false,
    /**
     * Fase 30G (usabilidad, decisión 19): «Lectura fácil»: letra algo mayor (sin pasar del 130 % que se ha probado en 320 dp), más espacio entre
     * líneas y, en la tarjeta del resultado, solo la cifra, la frase y el veredicto (lo demás, plegado).
     */
    val lecturaFacil: Boolean = false,
    /** Fase 30A: la bienvenida ya se vio (no vuelve a salir sola; se puede ver desde Ayuda). «Restablecer» no la toca. */
    val bienvenidaVista: Boolean = false,
    /** A-001: el estilo de la interfaz; «Actual» por omisión. */
    val estilo: EstiloInterfaz = EstiloInterfaz.ACTUAL,
    /** A-002: la densidad elegida, o `null` si no se ha elegido (entonces, la del estilo: [densidadEfectiva]). */
    val densidad: Densidad? = null,
) {
    /** A-002: la densidad que se aplica: la elegida o, si no, la del estilo (Atlas, Compacta; Actual, Normal). */
    val densidadEfectiva: Densidad get() = densidad ?: if (estilo == EstiloInterfaz.ATLAS) Densidad.COMPACTA else Densidad.NORMAL

    /** Los módulos desactivados. */
    val ocultos: Set<Modulo> get() = Modulo.entries.filter { it.name in modulosOcultos }.toSet()

    /** Los límites que aplican los módulos a cada cálculo (las celdas no se configuran: protegen la memoria). */
    val limites: Limites get() = Limites(evaluacionesMaximas, tiempoMaximoS * 1000L, Limites.Predeterminados.maxCeldas)

    /** Los ajustes como pares clave/valor, para guardarlos. */
    fun aClaves(): Map<String, String> = mapOf(
        TEMA to tema.name,
        ESCALA to escala.toString(),
        TIEMPO to tiempoMaximoS.toString(),
        EVALUACIONES_CLAVE to evaluacionesMaximas.toString(),
        PERFIL to perfilTeclado.orEmpty(),
        FAVORITAS to favoritas.sorted().joinToString(","),
        CIFRAS to formato.cifras.toString(),
        NOTACION to formato.notacion.name,
        SEPARADOR to if (formato.comaDecimal) "coma" else "punto",
        EXPONENTE to formato.exponente.name,
        TECLADO_ALTERNATIVO to tecladoAlternativo.toString(),
        TAMANO_ALTERNATIVAS to tamanoAlternativas.name,
        TECLADO_MODULOS to if (tecladoAppEnModulos) "app" else "android",
        MODULOS_OCULTOS to modulosOcultos.sorted().joinToString(","),
        CATALOGO to if (catalogoCompacto) "compacto" else "detallado",
        PALETA to paleta.name,
        EJEMPLO to if (ejemploCalcula) "calcula" else "rellena",
        GRAFICAS to if (graficasEnCarrusel) "carrusel" else "apiladas",
        ORDEN_CATALOGO to if (catalogoPorCampo) "campo" else "nivel",
        MODO_CALCULADORA to if (modoHistorial) "historial" else "simple",
        CIFRAS_RESULTADO to cifrasResultado.name,
        MINIGRAFICA to if (minigrafica) "si" else "no",
        VISTA_PREVIA to if (vistaPrevia) "si" else "no",
        FORMULA_BONITA to if (formulaBonita) "si" else "no",
        VIBRACION to if (vibracion) "si" else "no",
        BIENVENIDA to if (bienvenidaVista) "vista" else "pendiente",
        BARRA to if (barraCompacta) "compacta" else "completa",
        LECTURA_FACIL to if (lecturaFacil) "si" else "no",
        ESTILO to estilo.name,
        DENSIDAD to densidad?.name.orEmpty(),
    )

    companion object {
        const val TEMA = "tema"
        const val ESCALA = "escala"
        const val TIEMPO = "limite_tiempo_s"
        const val EVALUACIONES_CLAVE = "limite_evaluaciones"
        const val PERFIL = "perfil_teclado"
        const val FAVORITAS = "favoritas"
        const val CIFRAS = "formato_cifras"
        const val NOTACION = "formato_notacion"
        const val SEPARADOR = "formato_separador"
        const val TECLADO_ALTERNATIVO = "teclado_alternativo"
        const val TAMANO_ALTERNATIVAS = "tamano_alternativas"
        const val TECLADO_MODULOS = "teclado_modulos"
        const val MODULOS_OCULTOS = "modulos_ocultos"
        const val CATALOGO = "catalogo"
        const val EXPONENTE = "formato_exponente"
        const val PALETA = "paleta"
        const val EJEMPLO = "ejemplo"
        const val GRAFICAS = "graficas"
        const val ORDEN_CATALOGO = "orden_catalogo"
        const val MODO_CALCULADORA = "calculadora_modo"
        const val CIFRAS_RESULTADO = "cifras_resultado"
        const val MINIGRAFICA = "minigrafica"
        const val VISTA_PREVIA = "vista_previa"
        const val FORMULA_BONITA = "formula_bonita"
        const val VIBRACION = "vibracion"
        const val BIENVENIDA = "bienvenida"
        const val BARRA = "barra"
        const val LECTURA_FACIL = "lectura_facil"
        const val ESTILO = "estilo"
        const val DENSIDAD = "densidad"

        /** Las claves de los ajustes de la app (las demás de la tabla, como el proyecto activo, no son de aquí). */
        val CLAVES = listOf(TEMA, ESCALA, TIEMPO, EVALUACIONES_CLAVE, PERFIL, FAVORITAS, CIFRAS, NOTACION, SEPARADOR, TECLADO_ALTERNATIVO, TAMANO_ALTERNATIVAS, TECLADO_MODULOS, MODULOS_OCULTOS, CATALOGO, EXPONENTE, PALETA, EJEMPLO, GRAFICAS, ORDEN_CATALOGO, MODO_CALCULADORA,
            CIFRAS_RESULTADO, MINIGRAFICA, VISTA_PREVIA, FORMULA_BONITA, VIBRACION, BIENVENIDA, BARRA, LECTURA_FACIL, ESTILO, DENSIDAD)

        val ESCALAS: List<Float> = listOf(0.85f, 1f, 1.15f, 1.3f)
        val TIEMPOS: List<Int> = listOf(10, 30, 60, 120, 300)
        val EVALUACIONES: List<Long> = listOf(1_000_000L, 10_000_000L, 100_000_000L, 1_000_000_000L)

        private fun siNo(v: String?): Boolean? = when (v) { "si" -> true; "no" -> false; else -> null }

        /** Lee los ajustes de [claves]; lo que falte, no se entienda o no sea una de las opciones queda con su valor por omisión. */
        fun desde(claves: Map<String, String>): AjustesApp {
            val d = AjustesApp()
            return AjustesApp(
                tema = Tema.entries.firstOrNull { it.name == claves[TEMA] } ?: d.tema,
                escala = claves[ESCALA]?.toFloatOrNull()?.takeIf { it in ESCALAS } ?: d.escala,
                tiempoMaximoS = claves[TIEMPO]?.toIntOrNull()?.takeIf { it in TIEMPOS } ?: d.tiempoMaximoS,
                evaluacionesMaximas = claves[EVALUACIONES_CLAVE]?.toLongOrNull()?.takeIf { it in EVALUACIONES } ?: d.evaluacionesMaximas,
                perfilTeclado = claves[PERFIL]?.takeIf { it.isNotBlank() },
                favoritas = claves[FAVORITAS]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: d.favoritas,
                formato = FormatoNumeros(
                    cifras = claves[CIFRAS]?.toIntOrNull()?.takeIf { it in FormatoNumeros.CIFRAS } ?: d.formato.cifras,
                    notacion = Notacion.entries.firstOrNull { it.name == claves[NOTACION] } ?: d.formato.notacion,
                    comaDecimal = when (claves[SEPARADOR]) { "punto" -> false; "coma" -> true; else -> d.formato.comaDecimal },
                    exponente = Exponente.entries.firstOrNull { it.name == claves[EXPONENTE] } ?: d.formato.exponente,
                ),
                tecladoAlternativo = claves[TECLADO_ALTERNATIVO]?.toBooleanStrictOrNull() ?: d.tecladoAlternativo,
                tamanoAlternativas = TamanoAlternativas.entries.firstOrNull { it.name == claves[TAMANO_ALTERNATIVAS] } ?: d.tamanoAlternativas,
                tecladoAppEnModulos = when (claves[TECLADO_MODULOS]) { "android" -> false; "app" -> true; else -> d.tecladoAppEnModulos },
                modulosOcultos = claves[MODULOS_OCULTOS]?.split(',')?.map { it.trim() }
                    ?.filter { n -> Modulo.entries.any { it.name == n && it.desactivable } }?.toSet() ?: d.modulosOcultos,
                catalogoCompacto = when (claves[CATALOGO]) { "compacto" -> true; "detallado" -> false; else -> d.catalogoCompacto },
                paleta = Paleta.entries.firstOrNull { it.name == claves[PALETA] } ?: d.paleta,
                ejemploCalcula = when (claves[EJEMPLO]) { "calcula" -> true; "rellena" -> false; else -> d.ejemploCalcula },
                graficasEnCarrusel = when (claves[GRAFICAS]) { "carrusel" -> true; "apiladas" -> false; else -> d.graficasEnCarrusel },
                catalogoPorCampo = when (claves[ORDEN_CATALOGO]) { "campo" -> true; "nivel" -> false; else -> d.catalogoPorCampo },
                modoHistorial = when (claves[MODO_CALCULADORA]) { "historial" -> true; "simple" -> false; else -> d.modoHistorial },
                cifrasResultado = CifrasResultado.entries.firstOrNull { it.name == claves[CIFRAS_RESULTADO] } ?: d.cifrasResultado,
                minigrafica = siNo(claves[MINIGRAFICA]) ?: d.minigrafica,
                vistaPrevia = siNo(claves[VISTA_PREVIA]) ?: d.vistaPrevia,
                formulaBonita = siNo(claves[FORMULA_BONITA]) ?: d.formulaBonita,
                vibracion = siNo(claves[VIBRACION]) ?: d.vibracion,
                bienvenidaVista = when (claves[BIENVENIDA]) { "vista" -> true; "pendiente" -> false; else -> d.bienvenidaVista },
                barraCompacta = when (claves[BARRA]) { "compacta" -> true; "completa" -> false; else -> d.barraCompacta },
                lecturaFacil = siNo(claves[LECTURA_FACIL]) ?: d.lecturaFacil,
                estilo = EstiloInterfaz.entries.firstOrNull { it.name == claves[ESTILO] } ?: d.estilo,
                densidad = Densidad.entries.firstOrNull { it.name == claves[DENSIDAD] },
            )
        }
    }
}
