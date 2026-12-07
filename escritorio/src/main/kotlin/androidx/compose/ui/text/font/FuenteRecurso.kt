package androidx.compose.ui.text.font

import es.rafael.calcnumerica.nativa.escritorio.Textos

/** Capa de compatibilidad (ordenador): `Font(R.font.x, …)` de Android, sobre la misma fuente copiada a los recursos. */
fun Font(resId: Int, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal): Font =
    androidx.compose.ui.text.platform.Font(Textos.rutaFuente(resId).removePrefix("/"), weight, style)
