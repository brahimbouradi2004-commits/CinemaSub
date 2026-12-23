package com.cinemasub.livetranslate.data

import android.content.Context
import com.cinemasub.livetranslate.model.DownloadState
import com.cinemasub.livetranslate.model.SupportedLanguage
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

class ModelManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val voskRootDir = File(context.filesDir, "vosk-models").apply { mkdirs() }
    private val mlKitModelManager = RemoteModelManager.getInstance()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    private val _installedVoskCodes = MutableStateFlow<Set<String>>(emptySet())
    val installedVoskCodes: StateFlow<Set<String>> = _installedVoskCodes.asStateFlow()

    private val _installedMlKitCodes = MutableStateFlow<Set<String>>(emptySet())
    val installedMlKitCodes: StateFlow<Set<String>> = _installedMlKitCodes.asStateFlow()

    private val _voskDownloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val voskDownloads: StateFlow<Map<String, DownloadState>> = _voskDownloads.asStateFlow()

    private val _mlKitDownloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val mlKitDownloads: StateFlow<Map<String, DownloadState>> = _mlKitDownloads.asStateFlow()

    init {
        refreshInstalledVoskModels()
    }

    fun getVoskModelDir(langCode: String): File = File(voskRootDir, langCode.lowercase())

    fun isVoskModelInstalled(langCode: String): Boolean {
        val dir = getVoskModelDir(langCode)
        return dir.isDirectory && File(dir, "am").isDirectory && File(dir, "conf").isDirectory
    }

    fun refreshInstalledVoskModels() {
        val installed = SupportedLanguage.ALL
            .filter { isVoskModelInstalled(it.code) }
            .map { it.code }
            .toSet()
        _installedVoskCodes.value = installed
    }

    suspend fun refreshInstalledMlKitModels() = withContext(Dispatchers.IO) {
        try {
            val models = mlKitModelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            _installedMlKitCodes.value = models.map { it.language }.toSet()
        } catch (_: Exception) {
            // Keep existing cached state if Play Services model query fails transiently
        }
    }

    suspend fun downloadVoskModel(language: SupportedLanguage): Result<File> =
        withContext(Dispatchers.IO) {
            val code = language.code
            val tempZip = File(context.cacheDir, "${language.voskModelId}.zip.part")
            val tempExtract = File(context.cacheDir, "extract_${language.voskModelId}")
            val finalDir = getVoskModelDir(code)

            try {
                updateVoskDownload(
                    code,
                    DownloadState(isDownloading = true, progress = 0f, statusText = "جارٍ الاتصال...")
                )

                val request = Request.Builder()
                    .url(language.voskDownloadUrl)
                    .build()
                val call = httpClient.newCall(request)
                activeCalls[code] = call

                val response = call.execute()
                if (!response.isSuccessful) {
                    response.close()
                    throw IllegalStateException("فشل التنزيل (HTTP ${response.code})")
                }

                val body = response.body ?: throw IllegalStateException("استجابة فارغة من الخادم")
                val totalBytes = body.contentLength()
                var readBytes = 0L

                body.use { respBody ->
                    BufferedInputStream(respBody.byteStream()).use { input ->
                        FileOutputStream(tempZip).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                readBytes += read
                                val pct = if (totalBytes > 0) {
                                    (readBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.88f)
                                } else {
                                    0.45f
                                }
                                val mbDone = readBytes / (1024f * 1024f)
                                val mbTotal = if (totalBytes > 0) totalBytes / (1024f * 1024f) else language.voskSizeMb.toFloat()
                                updateVoskDownload(
                                    code,
                                    DownloadState(
                                        isDownloading = true,
                                        progress = pct,
                                        statusText = String.format(java.util.Locale.US, "تنزيل %.1f / %.1f م.ب", mbDone, mbTotal)
                                    )
                                )
                            }
                        }
                    }
                }

                updateVoskDownload(
                    code,
                    DownloadState(isDownloading = true, progress = 0.90f, statusText = "جارٍ فك الضغط...")
                )

                if (tempExtract.exists()) tempExtract.deleteRecursively()
                tempExtract.mkdirs()
                unzipSafely(tempZip, tempExtract)

                // Find root directory containing am/ and conf/
                val modelRoot = findVoskModelRoot(tempExtract)
                    ?: throw IllegalStateException("بنية ملف النموذج غير صالحة")

                if (finalDir.exists()) finalDir.deleteRecursively()
                if (!modelRoot.renameTo(finalDir)) {
                    modelRoot.copyRecursively(finalDir, overwrite = true)
                }

                if (!isVoskModelInstalled(code)) {
                    finalDir.deleteRecursively()
                    throw IllegalStateException("تعذر التحقق من ملفات النموذج بعد فك الضغط")
                }

                refreshInstalledVoskModels()
                updateVoskDownload(code, DownloadState(isDownloading = false, progress = 1f, statusText = "جاهز"))
                Result.success(finalDir)
            } catch (e: Exception) {
                if (e is CancellationException) {
                    updateVoskDownload(code, DownloadState())
                } else {
                    val msg = if (activeCalls[code]?.isCanceled() == true) {
                        "تم إلغاء التنزيل"
                    } else {
                        e.message ?: "خطأ غير متوقع أثناء التنزيل"
                    }
                    updateVoskDownload(code, DownloadState(isDownloading = false, progress = 0f, error = msg))
                }
                Result.failure(e)
            } finally {
                activeCalls.remove(code)
                tempZip.delete()
                if (tempExtract.exists()) tempExtract.deleteRecursively()
            }
        }

    fun cancelVoskDownload(langCode: String) {
        activeCalls[langCode]?.cancel()
        updateVoskDownload(langCode, DownloadState())
    }

    suspend fun deleteVoskModel(langCode: String) = withContext(Dispatchers.IO) {
        val dir = getVoskModelDir(langCode)
        if (dir.exists()) dir.deleteRecursively()
        refreshInstalledVoskModels()
        updateVoskDownload(langCode, DownloadState())
    }

    suspend fun downloadMlKitPairWithArabic(mlKitCode: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                updateMlKitDownload(
                    mlKitCode,
                    DownloadState(isDownloading = true, progress = 0.25f, statusText = "جارٍ تنزيل حزمة الترجمة...")
                )
                val conditions = DownloadConditions.Builder().build()

                // Ensure Arabic model is present too
                val arabicModel = TranslateRemoteModel.Builder(TranslateLanguage.ARABIC).build()
                val arabicDownloaded = mlKitModelManager.isModelDownloaded(arabicModel).await()
                if (!arabicDownloaded) {
                    updateMlKitDownload(
                        mlKitCode,
                        DownloadState(isDownloading = true, progress = 0.35f, statusText = "جارٍ تنزيل حزمة العربية...")
                    )
                    mlKitModelManager.download(arabicModel, conditions).await()
                }

                if (mlKitCode != TranslateLanguage.ARABIC) {
                    updateMlKitDownload(
                        mlKitCode,
                        DownloadState(isDownloading = true, progress = 0.65f, statusText = "جارٍ تنزيل لغة المصدر...")
                    )
                    val srcModel = TranslateRemoteModel.Builder(mlKitCode).build()
                    mlKitModelManager.download(srcModel, conditions).await()
                }

                refreshInstalledMlKitModels()
                updateMlKitDownload(
                    mlKitCode,
                    DownloadState(isDownloading = false, progress = 1f, statusText = "جاهز")
                )
                Result.success(Unit)
            } catch (e: Exception) {
                updateMlKitDownload(
                    mlKitCode,
                    DownloadState(
                        isDownloading = false,
                        progress = 0f,
                        error = e.message ?: "تعذر تنزيل نموذج ML Kit"
                    )
                )
                Result.failure(e)
            }
        }

    suspend fun deleteMlKitModel(mlKitCode: String) = withContext(Dispatchers.IO) {
        try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            mlKitModelManager.deleteDownloadedModel(model).await()
            refreshInstalledMlKitModels()
            updateMlKitDownload(mlKitCode, DownloadState())
        } catch (_: Exception) {
        }
    }

    private fun updateVoskDownload(code: String, state: DownloadState) {
        _voskDownloads.update { it + (code to state) }
    }

    private fun updateMlKitDownload(code: String, state: DownloadState) {
        _mlKitDownloads.update { it + (code to state) }
    }

    private fun unzipSafely(zipFile: File, targetDir: File) {
        val canonicalTarget = targetDir.canonicalPath + File.separator
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
            val buffer = ByteArray(16 * 1024)
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(targetDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                    throw SecurityException("Zip path traversal blocked: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        var count = zis.read(buffer)
                        while (count != -1) {
                            fos.write(buffer, 0, count)
                            count = zis.read(buffer)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun findVoskModelRoot(dir: File): File? {
        if (File(dir, "am").isDirectory && File(dir, "conf").isDirectory) return dir
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                val found = findVoskModelRoot(child)
                if (found != null) return found
            }
        }
        return null
    }
}
