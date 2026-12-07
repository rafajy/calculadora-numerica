import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    // Kotlin va integrado en AGP 9: no se aplica org.jetbrains.kotlin.android.
}

/**
 * Firma de la versión publicada (release). Los datos van en `keystore.properties` (en la raíz del proyecto, FUERA de git) o en el archivo que diga
 * `-PpropiedadesFirma=ruta`: `storeFile` (ruta del keystore, relativa a ese archivo), `storePassword`, `keyAlias` y `keyPassword`. Sin ellos, la
 * release se compila igual pero SIN firmar (`app-release-unsigned.apk`).
 */
val archivoFirma: File = providers.gradleProperty("propiedadesFirma").orNull?.let { File(it) } ?: rootProject.file("keystore.properties")
val datosFirma = Properties().apply { if (archivoFirma.isFile) archivoFirma.inputStream().use { load(it) } }

android {
    namespace = "es.rafael.calcnumerica.nativa"

    // El SDK instalado es la plataforma 37.2 (API 37, versión menor 2).
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        // Identificador distinto del de CalcNum (es.rafael.calcnumerica): ambas apps conviven en el móvil.
        applicationId = "es.rafael.calcnumerica.nativa"
        minSdk = 24
        targetSdk = 37
        versionCode = providers.gradleProperty("calculadora.codigo").get().toInt()
        versionName = providers.gradleProperty("calculadora.version").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (datosFirma.getProperty("storeFile") != null) {
            create("publicacion") {
                storeFile = File(archivoFirma.parentFile, datosFirma.getProperty("storeFile")).let { if (it.isFile) it else File(datosFirma.getProperty("storeFile")) }
                storePassword = datosFirma.getProperty("storePassword")
                keyAlias = datosFirma.getProperty("keyAlias")
                keyPassword = datosFirma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // La versión publicada: R8 (reduce, optimiza y ofusca) y quita los recursos que no se usan.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("publicacion")
        }
        // EL MISMO código que la release (R8 incluido), pero firmada con la clave de debug: se instala encima de la de desarrollo sin perder
        // datos, sirve para medir el rendimiento real y es la que prueban, como caja negra, las pruebas del flujo completo (`:flujo`).
        create("medicion") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
        // Las propuestas de interfaz de agentes externos (rama `propuestas-ui`): la misma app que «medicion» con otro identificador y otro
        // nombre, para instalarla JUNTO a la actual y compararlas en el móvil. Sus datos van aparte; desinstalarla no toca la otra.
        create("propuestas") {
            initWith(getByName("medicion"))
            applicationIdSuffix = ".propuestas"
            matchingFallbacks += listOf("medicion", "release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        animationsDisabled = true
    }

    lint {
        checkDependencies = true
        abortOnError = true
        // lint limpio (fase 15B): cualquier aviso nuevo detiene la compilación
        warningsAsErrors = true
    }

    sourceSets {
        // los esquemas exportados son recursos de las pruebas en dispositivo (MigrationTestHelper)
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Room exporta el esquema de cada versión de la base de datos (la prueba de migración lo necesita, R11).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(testFixtures(project(":core")))

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Compose arrastra Espresso 3.5.0, que falla en Android 17 (InputManager.getInstance).
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(testFixtures(project(":core")))

    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Las pruebas JVM de fichas y Ayuda leen `res/raw` directamente: si cambia un JSON, deben repetirse aunque no cambie el código.
tasks.withType<Test>().configureEach {
    inputs.dir("src/main/res/raw").withPropertyName("textosRaw").withPathSensitivity(PathSensitivity.RELATIVE)
}
