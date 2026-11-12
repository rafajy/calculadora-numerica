# Reglas de R8 de la versión publicada (y de «medicion», que es el mismo código).
# Room, Compose, corrutinas y kotlinx-serialization traen sus propias reglas; la app no usa reflexión.

# Los mensajes de error y los avisos llevan la línea del código si algo falla de verdad: se conserva la tabla de líneas
# (el nombre del archivo se oculta).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
