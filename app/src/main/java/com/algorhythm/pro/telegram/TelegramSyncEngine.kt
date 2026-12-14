package com.algorhythm.pro.telegram

import android.content.Context
import androidx.core.content.edit
import android.util.Log
import com.algorhythm.pro.AlgoApplication
import com.algorhythm.pro.data.ConfigVault
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

sealed class SyncState {
    data object Idle : SyncState()
    data class Working(val message: String) : SyncState()
    data class Success(val message: String) : SyncState()
    data class Failed(val message: String) : SyncState()
}

@JsonClass(generateAdapter = true)
data class TelegramUpdatesResponse(val result: List<TelegramUpdate> = emptyList())

@JsonClass(generateAdapter = true)
data class TelegramUpdate(
    @Json(name = "update_id") val updateId: Long = 0,
    val message: TelegramMessage? = null
)

@JsonClass(generateAdapter = true)
data class TelegramMessage(
    @Json(name = "message_id") val messageId: Long = 0,
    val document: TelegramDocument? = null,
    val text: String? = null,
    val chat: TelegramChat? = null
)

@JsonClass(generateAdapter = true)
data class TelegramChat(
    val id: Long = 0
)

@JsonClass(generateAdapter = true)
data class TelegramDocument(
    @Json(name = "file_name") val fileName: String? = null,
    @Json(name = "mime_type") val mimeType: String? = null,
    @Json(name = "file_id") val fileId: String? = null,
    @Json(name = "file_size") val fileSize: Long? = null
)

@JsonClass(generateAdapter = true)
data class TelegramFileResponse(
    val ok: Boolean = false,
    val result: TelegramFile? = null
)

@JsonClass(generateAdapter = true)
data class TelegramFile(
    @Json(name = "file_id") val fileId: String? = null,
    @Json(name = "file_path") val filePath: String? = null
)

object TelegramSyncEngine {

    private const val TAG = "AlgoRhythm_Sync"
    private const val API_BASE = "https://api.telegram.org/bot"
    private const val BACKUP_FILE_NAME = "algorhythm_vault_backup.zip"
    private const val SQLITE_HEADER = "SQLite format 3"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder().build()

    suspend fun backup(context: Context, passphrase: CharArray?): SyncState = withContext(Dispatchers.IO) {
        val botToken = ConfigVault.getTelegramBotToken()
        val chatId = ConfigVault.getTelegramChatId()
        if (botToken.isBlank() || chatId.isBlank()) {
            return@withContext SyncState.Failed("Backup connection is not configured yet.")
        }

        try {
            var zip = zipDatabase(context)
                ?: return@withContext SyncState.Failed("Nothing to back up yet. Identify a song first.")

            if (passphrase != null && passphrase.isNotEmpty()) {
                val sealed = BackupCrypto.seal(zip.readBytes(), passphrase)
                zip.delete()
                zip = File(context.cacheDir, BACKUP_FILE_NAME)
                zip.writeBytes(sealed)
            }

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("chat_id", chatId)
                .addFormDataPart("caption", "AlgoRhythm vault backup")
                .addFormDataPart(
                    "document",
                    zip.name,
                    zip.asRequestBody("application/zip".toMediaTypeOrNull())
                )
                .build()

            val request = Request.Builder()
                .url("${API_BASE}$botToken/sendDocument")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SyncState.Failed("Backup upload failed (code ${response.code}).")
                }
            }
            zip.delete()
            markLastBackupTime(context)
            SyncState.Success("Backup saved to your private cloud.")
        } catch (e: Exception) {
            Log.e(TAG, "Backup failed: ${e.message}")
            SyncState.Failed("Backup failed: ${e.message ?: "unknown error"}")
        }
    }

    suspend fun restoreLatestBackup(context: Context, passphrase: CharArray?): SyncState = withContext(Dispatchers.IO) {
        val botToken = ConfigVault.getTelegramBotToken()
        val chatId = ConfigVault.getTelegramChatId()
        if (botToken.isBlank() || chatId.isBlank()) {
            return@withContext SyncState.Failed("Backup connection is not configured yet.")
        }

        try {
            val document = findLatestBackupDocument(botToken)
                ?: return@withContext SyncState.Failed("No previous backup found in your cloud.")

            val fileMetaRequest = Request.Builder()
                .url("${API_BASE}$botToken/getFile?file_id=${document.fileId}")
                .build()
            val filePath = client.newCall(fileMetaRequest).execute().use { response ->
                val body = response.body?.string() ?: return@use null
                moshi.adapter(TelegramFileResponse::class.java)
                    .fromJson(body)?.result?.filePath
            } ?: return@withContext SyncState.Failed("Could not locate the backup file.")

            val downloadRequest = Request.Builder()
                .url("${API_BASE}$botToken/$filePath")
                .build()
            val zipFile = File(context.cacheDir, BACKUP_FILE_NAME)
            client.newCall(downloadRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SyncState.Failed("Backup download failed (code ${response.code}).")
                }
                response.body?.byteStream()?.use { input ->
                    FileOutputStream(zipFile).use { output -> input.copyTo(output) }
                }
            }

            val sealedBytes = zipFile.readBytes()
            if (BackupCrypto.isSealed(sealedBytes)) {
                if (passphrase == null || passphrase.isEmpty()) {
                    zipFile.delete()
                    return@withContext SyncState.Failed(
                        "This backup is protected. Enter your backup key to restore it."
                    )
                }
                val plain = BackupCrypto.open(sealedBytes, passphrase)
                if (plain == null) {
                    zipFile.delete()
                    return@withContext SyncState.Failed(
                        "That key didn't unlock the backup. Check it and try again."
                    )
                }
                zipFile.writeBytes(plain)
            }

            val dbFileName = AlgoApplication.instance.databaseFileName(
                AlgoApplication.instance.activeProfileId
            )
            restoreDatabase(context, zipFile, dbFileName)
            SyncState.Success("Your library was restored from backup. Reopen the app to see it.")
        } catch (e: Exception) {
            Log.e(TAG, "Restore failed: ${e.message}")
            SyncState.Failed("Restore failed: ${e.message ?: "unknown error"}")
        }
    }

    private fun findLatestBackupDocument(botToken: String): TelegramDocument? {
        val request = Request.Builder()
            .url("${API_BASE}$botToken/getUpdates?offset=-1&limit=20&timeout=0")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string() ?: return null
            val updates = moshi.adapter(TelegramUpdatesResponse::class.java).fromJson(body)
            return updates?.result
                ?.mapNotNull { it.message?.document }
                ?.filter { it.fileName?.endsWith(".zip") == true }
                ?.maxByOrNull { it.fileSize ?: 0L }
        }
    }

    fun zipDatabase(context: Context): File? {
        val profileId = AlgoApplication.instance.activeProfileId
        val dbFile = context.getDatabasePath(
            AlgoApplication.instance.databaseFileName(profileId)
        )
        if (!dbFile.exists()) {
            return null
        }
        try {
            AlgoApplication.instance.database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        } catch (e: Exception) {
            Log.w(TAG, "Checkpoint before backup skipped: ${e.message}")
        }

        val zipFile = File(context.cacheDir, BACKUP_FILE_NAME)
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            val buffer = ByteArray(8192)
            FileInputStream(dbFile).use { fis ->
                zos.putNextEntry(ZipEntry(dbFile.name))
                var length: Int
                while (fis.read(buffer).also { length = it } > 0) {
                    zos.write(buffer, 0, length)
                }
                zos.closeEntry()
            }
        }
        return zipFile
    }

    private fun restoreDatabase(context: Context, zipFile: File, dbFileName: String) {
        val dbFile = context.getDatabasePath(dbFileName)
        val extracted = File(context.cacheDir, "restore_$dbFileName")
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                if (entry.name == dbFileName || entry.name == "algo_rhythm_db") {
                    FileOutputStream(extracted).use { zis.copyTo(it) }
                    break
                }
                entry = zis.nextEntry
            }
        }
        require(extracted.exists() && extracted.length() > 0) { "Backup archive did not contain a library file." }
        FileInputStream(extracted).use { input ->
            val header = ByteArray(SQLITE_HEADER.length)
            val read = input.read(header)
            require(read == SQLITE_HEADER.length && String(header, Charsets.US_ASCII) == SQLITE_HEADER) {
                "Backup file is not a valid library archive."
            }
        }

        AlgoApplication.instance.switchDatabaseForProfile(AlgoApplication.instance.activeProfileId)
        extracted.copyTo(dbFile, overwrite = true)
        File(dbFile.parentFile, "$dbFileName-wal").delete()
        File(dbFile.parentFile, "$dbFileName-shm").delete()
        extracted.delete()
        zipFile.delete()
        AlgoApplication.instance.switchDatabaseForProfile(AlgoApplication.instance.activeProfileId)
    }


    suspend fun bindChat(context: Context, code: String): SyncState = withContext(Dispatchers.IO) {
        val botToken = ConfigVault.getTelegramBotToken()
        if (botToken.isBlank()) {
            return@withContext SyncState.Failed("Backup connection is not configured yet.")
        }
        try {
            val request = Request.Builder()
                .url("${API_BASE}$botToken/getUpdates?offset=-1&limit=20&timeout=0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SyncState.Failed("Could not reach the backup service.")
                }
                val body = response.body?.string()
                val updates = body?.let {
                    moshi.adapter(TelegramUpdatesResponse::class.java).fromJson(it)
                }
                val expected = "/start $code"
                val match = updates?.result?.firstOrNull { update ->
                    update.message?.text?.trim()?.equals(expected, ignoreCase = false) == true
                }
                if (match == null) {
                    return@withContext SyncState.Failed(
                        "No message found yet. Send the code to your backup chat first."
                    )
                }
                val chatId = match.message?.chat?.id ?: return@withContext SyncState.Failed(
                    "Could not read the backup chat."
                )
                ConfigVault.saveTelegramChatId(chatId.toString())
                SyncState.Success("Backup chat connected.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Chat binding failed: ${e.message}")
            SyncState.Failed("Connection failed: ${e.message ?: "unknown error"}")
        }
    }

    fun generateBindingCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = java.security.SecureRandom()
        return buildString {
            repeat(6) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
    }

    private fun markLastBackupTime(context: Context) {
        context.getSharedPreferences("backup_prefs", Context.MODE_PRIVATE).edit {
            putLong("last_backup_time", System.currentTimeMillis())
        }
    }

    fun lastBackupTime(context: Context): Long =
        context.getSharedPreferences("backup_prefs", Context.MODE_PRIVATE)
            .getLong("last_backup_time", 0L)
}
