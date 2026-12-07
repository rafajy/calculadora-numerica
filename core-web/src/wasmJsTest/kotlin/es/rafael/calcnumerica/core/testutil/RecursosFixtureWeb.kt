package es.rafael.calcnumerica.core.testutil

import es.rafael.calcnumerica.core.RECURSOS_PRUEBAS
import es.rafael.calcnumerica.core.plataforma.leerRecursoTexto

/** En la web, los recursos de las utilidades de prueba van incrustados en el código. */
fun textoRecurso(ruta: String): String? = RECURSOS_PRUEBAS[ruta] ?: leerRecursoTexto(ruta)
