package io.github.bholeykabhakt.apksrot.download

import android.content.Context
import android.content.pm.PackageInfo
import com.aurora.gplayapi.model.AppFile
import io.github.bholeykabhakt.apksrot.R
import io.github.bholeykabhakt.apksrot.data.VersionCodes
import io.github.bholeykabhakt.apksrot.play.PlayRepository
import io.github.bholeykabhakt.apksrot.play.UserFacingException
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One app version to fetch from Play. */
data class FetchRequest(
    val packageName: String,
    val versionCode: Long,
    val offerType: Int = 1,
    /** False to fail before downloading when Play serves the app as split APKs. */
    val allowSplits: Boolean = true,
)

/** An original APK (or `.apks` of a split app) ready to hand on. */
data class FetchedApk(
    val file: File,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val splitCount: Int,
) {
    val isSplit: Boolean get() = splitCount > 0
}

/** Where a fetch is, for progress UI. */
sealed interface FetchStep {
    data object Resolving : FetchStep
    data class Downloading(val progress: DownloadProgress) : FetchStep
    data object Packaging : FetchStep
}

/**
 * Turns a [FetchRequest] into a file: asks Play for the version's APKs, downloads them, checks
 * the base APK really is that package and version, and packs split APKs into one `.apks`.
 */
class ApkFetcher(
    private val context: Context,
    private val play: PlayRepository,
    private val downloader: ApkDownloader,
    /** Where fetched versions are noted, or null for a fetch whose codes must not be offered later. */
    private val versionCodes: VersionCodes?,
) {
    private val workRoot get() = File(context.cacheDir, "downloads")
    private val outputRoot get() = File(context.cacheDir, "fetched")

    suspend fun fetch(request: FetchRequest, onStep: (FetchStep) -> Unit = {}): FetchedApk {
        onStep(FetchStep.Resolving)
        val files = play.resolveFiles(request.packageName, request.versionCode, request.offerType)
            .filter { it.type == AppFile.Type.BASE || it.type == AppFile.Type.SPLIT }
        if (files.none { it.type == AppFile.Type.BASE }) {
            throw UserFacingException(context.getString(R.string.error_no_files))
        }
        if (!request.allowSplits && files.any { it.type == AppFile.Type.SPLIT }) {
            throw UserFacingException(context.getString(R.string.error_split_not_allowed))
        }

        val workDir = File(workRoot, "${request.packageName}/${request.versionCode}")
        val apks = downloader.download(files, workDir) { onStep(FetchStep.Downloading(it)) }

        onStep(FetchStep.Packaging)
        return withContext(Dispatchers.IO) {
            val base = apks.first { it.name == files.first { f -> f.type == AppFile.Type.BASE }.name }
            val info = context.packageManager.getPackageArchiveInfo(base.path, 0)
                ?: throw UserFacingException(context.getString(R.string.error_unreadable_apk))
            info.requireMatches(request)

            val versionName = info.versionName.orEmpty().ifBlank { request.versionCode.toString() }
            val splitCount = apks.size - 1
            val extension = if (splitCount > 0) SplitArchive.EXTENSION else "apk"
            val output = File(outputRoot, fileName(request.packageName, versionName, extension))
            output.parentFile?.mkdirs()
            if (splitCount > 0) SplitArchive.write(apks, output) else base.copyTo(output, overwrite = true)
            workDir.deleteRecursively()

            FetchedApk(output, request.packageName, versionName, info.longVersionCode, splitCount)
        }.also { versionCodes?.record(it.packageName, it.versionName, it.versionCode) }
    }

    /** Directory the finished files are written to, for sharing through a FileProvider. */
    val outputDirectory: File get() = outputRoot

    /**
     * Deletes fetched files older than [maxAgeMillis]. A file handed to another app is copied by
     * it straight away, so old ones are only clutter. Unfinished downloads are kept for resuming.
     */
    suspend fun pruneOutputs(maxAgeMillis: Long = 60 * 60 * 1000L) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        outputRoot.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    private fun PackageInfo.requireMatches(request: FetchRequest) {
        if (packageName != request.packageName || longVersionCode != request.versionCode) {
            throw UserFacingException(
                context.getString(
                    R.string.error_wrong_apk,
                    packageName,
                    longVersionCode,
                    request.packageName,
                    request.versionCode,
                )
            )
        }
    }

    companion object {
        private val UNSAFE = Regex("[^A-Za-z0-9._-]+")

        /** `com.example.app-1.2.3.apks`, with anything a file system might reject replaced. */
        fun fileName(packageName: String, versionName: String, extension: String) =
            "$packageName-${versionName.replace(UNSAFE, "_")}.$extension"
    }
}
