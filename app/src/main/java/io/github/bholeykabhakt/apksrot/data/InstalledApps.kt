package io.github.bholeykabhakt.apksrot.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app installed on this device. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
)

/** Reads installed apps, the ones a user can have installed from an app store. */
class InstalledApps(private val context: Context) {
    private val packageManager get() = context.packageManager

    suspend fun list(): List<InstalledApp> = withContext(Dispatchers.IO) {
        packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
            .filter { it.packageName != context.packageName && it.isUserFacing() }
            .map { it.toInstalledApp() }
            .sortedBy { it.label.lowercase() }
    }

    fun get(packageName: String): InstalledApp? = try {
        packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).toInstalledApp()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun PackageInfo.isUserFacing(): Boolean {
        val flags = applicationInfo?.flags ?: return false
        // Updated system apps (Chrome, Gmail…) are on Play too; pristine system apps are not.
        return flags and ApplicationInfo.FLAG_SYSTEM == 0 || flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
    }

    private fun PackageInfo.toInstalledApp() = InstalledApp(
        packageName = packageName,
        label = applicationInfo?.loadLabel(packageManager)?.toString() ?: packageName,
        versionName = versionName.orEmpty(),
        versionCode = longVersionCode,
    )
}
