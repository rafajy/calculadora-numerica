# Versión de ordenador, compilación de publicación (packageReleaseDeb…): ProGuard quita lo que no se usa de Compose, de la biblioteca de
# Kotlin y de los iconos de Material (material-icons-extended trae unos 7000; la app usa unas decenas). Sin optimizar ni ofuscar.
#
# Se conserva ENTERO lo que se usa por reflexión, por ServiceLoader o desde código nativo, y lo nuestro:
#  - la app (es.rafael…) y su capa de compatibilidad (android.…);
#  - Room y SQLite (la base de datos generada y la biblioteca nativa), PDFBox (y su registro de mensajes, commons-logging);
#  - kotlinx.serialization (serializadores de las rutas y de los proyectos), las corrutinas (Dispatchers.Main de Swing por ServiceLoader);
#  - navegación, lifecycle y savedstate (leen anotaciones y crean ViewModel por reflexión);
#  - Skia/Skiko (código nativo). Las reglas propias de Compose para escritorio las añade el complemento.
# `./gradlew :escritorio:testPublicacion` pasa las pruebas de interfaz (los 71 módulos, los atajos, el PDF) sobre lo que queda.
-keep class es.rafael.** { *; }
-keep class android.** { *; }
-keep class androidx.room.** { *; }
-keep class androidx.sqlite.** { *; }
-keep class org.apache.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class androidx.navigation.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.savedstate.** { *; }
-keep class org.jetbrains.skia.** { *; }
-keep class org.jetbrains.skiko.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,AnnotationDefault,RuntimeVisible*
-dontwarn **
-dontnote **
