package com.modemagent.core

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

/**
 * In-app update download + install for a sideloaded APK:
 * DownloadManager -> app external files dir (Download/updates/update.apk) -> FileProvider uri ->
 * system package installer (REQUEST_INSTALL_PACKAGES). The browser link remains the fallback.
 */
object ApkInstall {
    const val FILE_NAME = "update.apk"
    private const val MAX_APK_BYTES = 200L * 1024L * 1024L

    fun isHttpUrl(url: String): Boolean = Config.isValidHttpUrl(url)

    /** Derives an .apk file name from the URL (query/fragment stripped). */
    fun fileNameFrom(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#')
        val name = clean.substringAfterLast('/').ifBlank { FILE_NAME }
        return if (name.endsWith(".apk", ignoreCase = true)) name else "$name.apk"
    }

    /** Starts a DownloadManager download; returns the download id, or -1 on failure. */
    fun download(context: Context, url: String): Long {
        if (!isHttpUrl(url)) return -1L
        return try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle("Modem Agent update")
                .setDescription("Mengunduh update APK…")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "updates/$FILE_NAME")
                .setMimeType("application/vnd.android.package-archive")
            dm.enqueue(req)
        } catch (t: Throwable) {
            AgentLog.w("OTA", "download gagal: ${t.message}")
            -1L
        }
    }

    fun downloadedFile(context: Context): File =
        File(File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "updates"), FILE_NAME)

    private fun status(context: Context, id: Long): Int? {
        if (id < 0) return null
        return try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val c = dm.query(DownloadManager.Query().setFilterById(id)) ?: return null
            c.use {
                if (!it.moveToFirst()) return null
                it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun isComplete(context: Context, id: Long): Boolean = status(context, id) == DownloadManager.STATUS_SUCCESSFUL

    fun isFailed(context: Context, id: Long): Boolean = status(context, id) == DownloadManager.STATUS_FAILED

    /** SHA-256 fingerprint tiap signature, terurut deterministik. */
    fun certificateFingerprints(signatures: Array<Signature>?): List<String> {
        if (signatures == null) return emptyList()
        val md = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            md.reset()
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.sorted()
    }

    /**
     * Validasi murni identitas APK update terhadap aplikasi terpasang.
     * Mengembalikan pesan error, atau null bila APK layak dipasang.
     */
    fun verifyArchive(
        expectedPackage: String,
        currentVersionCode: Int,
        expectedVersionCode: Int,
        archivePackage: String?,
        archiveVersionCode: Int,
        archiveCerts: List<String>,
        installedCerts: List<String>
    ): String? {
        if (archivePackage.isNullOrBlank()) return "APK tidak bisa dibaca"
        if (archivePackage != expectedPackage) return "Paket APK tidak sesuai ($archivePackage)"
        if (archiveVersionCode <= currentVersionCode) {
            return "Versi APK tidak lebih baru ($archiveVersionCode <= $currentVersionCode)"
        }
        if (expectedVersionCode > currentVersionCode && archiveVersionCode < expectedVersionCode) {
            return "Versi APK tidak sesuai pengumuman ($archiveVersionCode < $expectedVersionCode)"
        }
        val archive = archiveCerts.map { it.lowercase() }.sorted()
        val installed = installedCerts.map { it.lowercase() }.sorted()
        if (archive.isEmpty() || installed.isEmpty()) return "Sertifikat APK tidak tersedia"
        if (archive != installed) return "Sertifikat APK tidak sama dengan aplikasi terpasang"
        return null
    }

    /**
     * Salin APK unduhan ke penyimpanan privat aplikasi (atomik) sebelum verifikasi dan instal.
     * Verifikasi dan penginstal membaca salinan privat yang sama sehingga file eksternal tidak
     * bisa ditukar di antara keduanya (TOCTOU).
     */
    fun stageForInstall(context: Context, source: File): Pair<File?, String?> {
        if (!source.isFile || source.length() <= 0L) return null to "File APK tidak ditemukan atau kosong"
        if (source.length() > MAX_APK_BYTES) return null to "Ukuran APK terlalu besar"
        val dir = File(context.filesDir, "updates")
        if (!dir.exists() && !dir.mkdirs()) return null to "Gagal membuat folder update privat"
        val dest = File(dir, FILE_NAME)
        val tmp = File(dir, "$FILE_NAME.tmp")
        return try {
            source.inputStream().use { input ->
                tmp.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
            }
            if (tmp.length() != source.length()) {
                tmp.delete()
                return null to "Ukuran salinan APK tidak cocok"
            }
            if (!tmp.renameTo(dest)) {
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.delete()
                    return null to "Gagal menyimpan salinan APK privat"
                }
            }
            dest to null
        } catch (t: Throwable) {
            try {
                tmp.delete()
            } catch (_: Throwable) {
            }
            null to "Gagal menyalin APK: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /** Membaca paket, versi, dan sertifikat APK hasil unduhan lalu memverifikasinya. */
    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    fun verifyDownloadedApk(context: Context, file: File, expectedVersionCode: Int = -1): String? {
        if (!file.isFile || file.length() <= 0L) return "File APK tidak ditemukan atau kosong"
        return try {
            val pm = context.packageManager
            val archive = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
                ?: return "APK tidak bisa dibaca"
            val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            verifyArchive(
                expectedPackage = context.packageName,
                currentVersionCode = Updater.currentVersionCode(),
                expectedVersionCode = expectedVersionCode,
                archivePackage = archive.packageName,
                archiveVersionCode = archive.versionCode,
                archiveCerts = certificateFingerprints(archive.signatures),
                installedCerts = certificateFingerprints(installed.signatures)
            )
        } catch (t: Throwable) {
            "Gagal memverifikasi APK: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    /** Launches the system installer for the downloaded APK; returns false if no installer. */
    fun install(context: Context, file: File, expectedVersionCode: Int = -1): Boolean {
        val verifyError = verifyDownloadedApk(context, file, expectedVersionCode)
        if (verifyError != null) {
            AgentLog.w("OTA", "APK ditolak sebelum instal: $verifyError")
            return false
        }
        return installVerified(context, file)
    }

    /** Buka penginstal untuk APK yang sudah diverifikasi di background (tanpa verifikasi ulang di main thread). */
    fun installVerified(context: Context, file: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
            true
        } catch (t: Throwable) {
            AgentLog.w("OTA", "install gagal: ${t.message}")
            false
        }
    }
}
