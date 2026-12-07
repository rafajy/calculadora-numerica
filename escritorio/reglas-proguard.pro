# Versión de ordenador, compilación de publicación (packageReleaseDeb…): ProGuard SOLO quita los iconos de Material que la app no usa
# (material-icons-extended trae unos 7000 y pesa 37 MB; la app usa unas decenas, que se conservan porque el código los nombra).
# Todo lo demás se conserva entero, sin optimizar ni ofuscar: Room, kotlinx.serialization, PDFBox y SQLite usan reflexión y código nativo.
-keep class !androidx.compose.material.icons.**, ** { *; }
-dontwarn **
-dontnote **
