package es.rafael.calcnumerica.nativa.plataforma

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Donde se hacen las esperas de entrada y salida (archivos, base de datos): `Dispatchers.IO` en Android y en ordenador. La versión web trae
 * el suyo (allí no existe `Dispatchers.IO`).
 */
val DespachadorES: CoroutineDispatcher = Dispatchers.IO
