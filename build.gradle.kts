// Los plugins se declaran aquí (apply false) para que todos los módulos compartan
// el mismo cargador de clases y la misma versión de Kotlin.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.jb.compose) apply false
}
