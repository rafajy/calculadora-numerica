package android.app

import android.content.Context

/** Capa de compatibilidad (ordenador): la aplicación es su propio contexto. */
open class Application : Context() {
    open fun onCreate() {}
}
