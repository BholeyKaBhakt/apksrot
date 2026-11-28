package io.github.bholeykabhakt.apksrot.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app installed on this device. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    /** Shipped with the system image, updated since or not. */
    val isSystem: Boolean = false,
)

/** Reads the apps installed on this device. */
class InstalledApps(private val context: Context) {
    private val packageManager get() = context.packageManager

    /** Installed apps sorted by label; system apps only when [includeSystem]. */
    suspend fun list(includeSystem: Boolean = false): List<InstalledApp> = withContext(Dispatchers.IO) {
        installedPackages()
            .filter { it.packageName != context.packageName && it.applicationInfo != null }
            .map { it.toInstalledApp() }
            .filter { includeSystem || !it.isSystem }
            .sortedBy { it.label.lowercase() }
    }

    fun get(packageName: String): InstalledApp? = try {
        packageInfo(packageName).toInstalledApp()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    // The flag-object overloads arrived in Android 13; older releases only have the int ones
    private fun installedPackages(): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(0)
        }

    private fun packageInfo(packageName: String): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }

    private fun PackageInfo.toInstalledApp() = InstalledApp(
        packageName = packageName,
        label = applicationInfo?.loadLabel(packageManager)?.toString() ?: packageName,
        versionName = versionName.orEmpty(),
        versionCode = longVersionCode,
        isSystem = (applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0,
    )
}
