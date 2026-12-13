package com.nonamebelow.bot.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UpdateRepository(context: Context) {
    private val appContext = context.applicationContext
    private val tokenStore = GitHubTokenStore(appContext)
    private val releaseClient = GitHubReleaseClient()

    fun isConfigured(): Boolean = tokenStore.read() != null

    suspend fun validateAndSaveToken(token: String) = withContext(Dispatchers.IO) {
        releaseClient.listReleases(token)
        tokenStore.save(token)
    }

    fun clearToken() = tokenStore.clear()

    fun pendingUpdateFile(): File = File(File(appContext.filesDir, UPDATE_DIRECTORY), UPDATE_FILE_NAME)

    suspend fun checkAndDownload(): File? = withContext(Dispatchers.IO) {
        val token = tokenStore.read() ?: throw IllegalStateException("Сначала настрой доступ к приватному GitHub-репозиторию")
        val installedInfo = installedPackageInfo()
        val installedVersion = PackageInfoCompat.getLongVersionCode(installedInfo)
        val release = selectNewestRelease(releaseClient.listReleases(token), installedVersion)
            ?: run {
                pendingUpdateFile().delete()
                return@withContext null
            }

        val destination = pendingUpdateFile()
        releaseClient.downloadAsset(release, token, destination)

        try {
            val archiveInfo = appContext.packageManager.getPackageArchiveInfo(destination.absolutePath, signingFlags())
                ?: throw IOException("Не удалось прочитать манифест скачанного APK")
            if (archiveInfo.packageName != appContext.packageName) {
                throw IOException("APK принадлежит другому приложению; установка отменена")
            }

            val archiveVersion = PackageInfoCompat.getLongVersionCode(archiveInfo)
            if (archiveVersion <= installedVersion || archiveVersion != release.buildNumber) {
                throw IOException("Версия APK не совпадает с номером релиза или не новее установленной")
            }

            val installedSignatures = signingCertificateDigests(installedInfo)
            val archiveSignatures = signingCertificateDigests(archiveInfo)
            if (installedSignatures.isEmpty() || archiveSignatures.isEmpty() || installedSignatures != archiveSignatures) {
                throw SigningMismatchException(
                    "Подпись APK отличается от установленной версии. Android не разрешит обновление поверх неё; " +
                        "нужна однократная ручная переустановка новой версии.",
                )
            }
            destination
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    private fun installedPackageInfo(): PackageInfo = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, signingFlags())
    } catch (error: PackageManager.NameNotFoundException) {
        throw IOException("Не удалось определить установленную версию приложения", error)
    }

    @Suppress("DEPRECATION")
    private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }

    @Suppress("DEPRECATION")
    private fun signingCertificateDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else {
            info.signatures?.toList().orEmpty()
        }
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        }.toSet()
    }

    class SigningMismatchException(message: String) : IOException(message)

    private companion object {
        const val UPDATE_DIRECTORY = "updates"
        const val UPDATE_FILE_NAME = "pending-update.apk"
    }
}
