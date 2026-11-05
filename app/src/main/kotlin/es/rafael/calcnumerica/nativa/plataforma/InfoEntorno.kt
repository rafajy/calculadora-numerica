package es.rafael.calcnumerica.nativa.plataforma

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

/** Datos de la aplicación y del dispositivo para la pantalla Entorno. */
data class InfoEntorno(
    val versionName: String,
    val versionCode: Long,
    val applicationId: String,
    val modelo: String,
    val release: String,
    val api: Int,
    val abi: String,
    /** Todos los permisos solicitados por el manifiesto fusionado. */
    val permisos: List<String>,
    /** Permisos que la propia aplicación declara (AndroidX Core añade uno de nivel firma para sus receptores). */
    val permisosDeclarados: List<String>,
) {
    /** Permisos solicitados que NO declara esta aplicación: los que podrían dar acceso a algo externo. */
    val permisosAjenos: List<String> get() = permisos.filterNot { it in permisosDeclarados }

    /** Permisos solicitados y declarados por la propia aplicación. */
    val permisosPropios: List<String> get() = permisos.filter { it in permisosDeclarados }
}

fun leerInfoEntorno(context: Context): InfoEntorno {
    val info: PackageInfo = if (Build.VERSION.SDK_INT >= 33) {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    }
    val codigo: Long = if (Build.VERSION.SDK_INT >= 28) {
        info.longVersionCode
    } else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }
    return InfoEntorno(
        versionName = info.versionName ?: "?",
        versionCode = codigo,
        applicationId = context.packageName,
        modelo = "${Build.MANUFACTURER} ${Build.MODEL}",
        release = Build.VERSION.RELEASE,
        api = Build.VERSION.SDK_INT,
        abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "?",
        permisos = info.requestedPermissions?.toList() ?: emptyList(),
        permisosDeclarados = info.permissions?.map { it.name } ?: emptyList(),
    )
}
