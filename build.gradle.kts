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

/*
 * Las tres versiones de publicación, con el número de `gradle.properties` (calculadora.version): `./gradlew versiones` deja en
 * `versiones/<versión>/` la APK firmada de Android, el .deb de Linux y la web en un solo archivo HTML, con sus sumas SHA-256. La carpeta no
 * va a git: los archivos se suben a GitHub Releases.
 */
tasks.register("versiones") {
    description = "Android (.apk firmada), Linux (.deb) y web (.html) en versiones/<versión>/"
    group = "distribution"
    dependsOn(":app:assembleRelease", ":escritorio:packageReleaseDeb", ":web:archivoUnico")
    val version = providers.gradleProperty("calculadora.version")
    val raiz = layout.projectDirectory
    doLast {
        val v = version.get()
        val destino = raiz.dir("versiones/$v").asFile.apply { mkdirs() }
        val archivos = mapOf(
            "app/build/outputs/apk/release/app-release.apk" to "calculadora-numerica-$v.apk",
            "escritorio/build/compose/binaries/main-release/deb/calculadora-numerica_${v}_amd64.deb" to "calculadora-numerica_${v}_amd64.deb",
            "web/build/archivo-unico/calculadora.html" to "calculadora-numerica-$v.html",
        )
        val sumas = StringBuilder()
        for ((origen, nombre) in archivos) {
            val f = raiz.file(origen).asFile
            check(f.exists()) { "versiones: falta $origen" }
            val copia = f.copyTo(destino.resolve(nombre), overwrite = true)
            val hash = java.security.MessageDigest.getInstance("SHA-256").digest(copia.readBytes()).joinToString("") { "%02x".format(it) }
            sumas.append(hash).append("  ").append(nombre).append('\n')
        }
        destino.resolve("SHA256SUMS.txt").writeText(sumas.toString())
        println("versiones: $destino")
        destino.listFiles()!!.sortedBy { it.name }.forEach { println("  ${it.name}  ${it.length() / 1024} KB") }
    }
}
