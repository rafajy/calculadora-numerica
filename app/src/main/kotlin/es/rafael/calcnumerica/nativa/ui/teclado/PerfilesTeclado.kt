package es.rafael.calcnumerica.nativa.ui.teclado

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R

/**
 * Un perfil de teclado: con qué familia se abre y en qué orden se ofrecen las 11 familias (SPEC §3: «perfiles y favoritos»). El perfil elegido se
 * guarda con los ajustes de la app.
 */
enum class PerfilTeclado(@StringRes val nombre: Int, val inicial: FamiliaTeclas, val orden: List<FamiliaTeclas>) {
    GENERAL(
        R.string.perfil_general, FamiliaTeclas.TRIG,
        listOf(
            FamiliaTeclas.TRIG, FamiliaTeclas.HIPERB, FamiliaTeclas.POT_LOG, FamiliaTeclas.COMPLEJOS, FamiliaTeclas.ENTEROS,
            FamiliaTeclas.COMBIN, FamiliaTeclas.MATRICES, FamiliaTeclas.POLINOMIOS, FamiliaTeclas.MIS_FX, FamiliaTeclas.MIS_VAR, FamiliaTeclas.ABC,
        ),
    ),
    ALGEBRA(
        R.string.perfil_algebra, FamiliaTeclas.POT_LOG,
        listOf(
            FamiliaTeclas.POT_LOG, FamiliaTeclas.MATRICES, FamiliaTeclas.POLINOMIOS, FamiliaTeclas.MIS_FX, FamiliaTeclas.MIS_VAR, FamiliaTeclas.ENTEROS,
            FamiliaTeclas.COMBIN, FamiliaTeclas.TRIG, FamiliaTeclas.HIPERB, FamiliaTeclas.COMPLEJOS, FamiliaTeclas.ABC,
        ),
    ),
    COMPLEJOS(
        R.string.perfil_complejos, FamiliaTeclas.COMPLEJOS,
        listOf(
            FamiliaTeclas.COMPLEJOS, FamiliaTeclas.POT_LOG, FamiliaTeclas.TRIG, FamiliaTeclas.HIPERB, FamiliaTeclas.MATRICES, FamiliaTeclas.POLINOMIOS,
            FamiliaTeclas.MIS_FX, FamiliaTeclas.MIS_VAR, FamiliaTeclas.ENTEROS, FamiliaTeclas.COMBIN, FamiliaTeclas.ABC,
        ),
    ),
}
