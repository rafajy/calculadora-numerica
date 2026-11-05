package es.rafael.calcnumerica.nativa.ui.teclado

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/**
 * Un perfil de teclado: con qué familia se abre y en qué orden se ofrecen las 8 familias (SPEC §3: «perfiles
 * y favoritos»). Los perfiles propios y su persistencia llegan con los proyectos (2C).
 */
enum class PerfilTeclado(@StringRes val nombre: Int, val inicial: FamiliaTeclas, val orden: List<FamiliaTeclas>) {
    GENERAL(
        R.string.perfil_general, FamiliaTeclas.TRIG,
        listOf(
            FamiliaTeclas.TRIG, FamiliaTeclas.HIPERB, FamiliaTeclas.POT_LOG, FamiliaTeclas.COMPLEJOS,
            FamiliaTeclas.ENTEROS, FamiliaTeclas.COMBIN, FamiliaTeclas.MIS_FX, FamiliaTeclas.SIMBOLOS,
        ),
    ),
    ALGEBRA(
        R.string.perfil_algebra, FamiliaTeclas.POT_LOG,
        listOf(
            FamiliaTeclas.POT_LOG, FamiliaTeclas.SIMBOLOS, FamiliaTeclas.MIS_FX, FamiliaTeclas.ENTEROS,
            FamiliaTeclas.COMBIN, FamiliaTeclas.TRIG, FamiliaTeclas.HIPERB, FamiliaTeclas.COMPLEJOS,
        ),
    ),
    COMPLEJOS(
        R.string.perfil_complejos, FamiliaTeclas.COMPLEJOS,
        listOf(
            FamiliaTeclas.COMPLEJOS, FamiliaTeclas.POT_LOG, FamiliaTeclas.TRIG, FamiliaTeclas.HIPERB,
            FamiliaTeclas.SIMBOLOS, FamiliaTeclas.MIS_FX, FamiliaTeclas.ENTEROS, FamiliaTeclas.COMBIN,
        ),
    ),
}
