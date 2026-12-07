package es.rafael.calcnumerica.core

import es.rafael.calcnumerica.core.plataforma.leerRecursoTexto

/** En la web, los recursos de las pruebas (y si no, los del motor) van incrustados en el código. */
fun recursoDePrueba(ruta: String): String? = RECURSOS_PRUEBAS[ruta] ?: leerRecursoTexto(ruta)
