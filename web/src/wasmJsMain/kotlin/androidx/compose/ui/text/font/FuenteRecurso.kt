package androidx.compose.ui.text.font

import es.rafael.calcnumerica.nativa.web.Fuentes

/** Capa de compatibilidad (web): `Font(R.font.x)` de Android, con los bytes de la letra que la página descargó al arrancar ([Fuentes]). */
fun Font(resId: Int, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal): Font =
    androidx.compose.ui.text.platform.Font("fuente-$resId", Fuentes.bytesDe(resId), weight, style)
