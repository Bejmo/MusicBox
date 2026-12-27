package com.musicbox.app.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AutomaticBackupState(
    val frequency: BackupFrequency,
    /** Null until one is chosen. */
    val folderName: String?,
    /** Of any backup, also the ones that the user exports. Null if there is none. */
    val lastBackupAt: Long?,
    /** The last automatic one could not be saved. */
    val failed: Boolean,
    /** One is being saved in the folder. */
    val saving: Boolean = false,
)

/**
 * Saves a backup from time to time in a folder that the user chose, while the app is used. Kept with the player
 * preferences. It only deletes backups that it made itself.
 */
class AutomaticBackups(context: Context, private val backups: BackupManager, private val scope: CoroutineScope) {
    private val contentResolver: ContentResolver = context.contentResolver
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val running = Mutex()
    private val mutableState = MutableStateFlow(
        AutomaticBackupState(
            frequency = BackupFrequency.entries.firstOrNull { it.name == preferences.getString(FREQUENCY_KEY, null) } ?: BackupFrequency.NEVER,
            folderName = preferences.getString(FOLDER_NAME_KEY, null),
            lastBackupAt = preferences.getLong(LAST_KEY, 0L).takeIf { it > 0L },
            failed = preferences.getBoolean(FAILED_KEY, false),
        ),
    )
    val state = mutableState.asStateFlow()

    private val mutableMessages = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** How a backup ended, to show it for a moment. Of the ones made by themselves, only the first failure. */
    val messages = mutableMessages.asSharedFlow()

    fun setFrequency(frequency: BackupFrequency) {
        preferences.edit { putString(FREQUENCY_KEY, frequency.name) }
        mutableState.update { it.copy(frequency = frequency) }
        runIfDue()
    }

    /** Uses [folder] from now on, and saves a backup there at once. The ones in the previous folder are left to the user. */
    fun setFolder(folder: Uri, frequency: BackupFrequency) {
        scope.launch {
            running.withLock {
                val previous = preferences.getString(FOLDER_KEY, null)
                try {
                    // Also for the same folder, whose permission may have been lost.
                    contentResolver.takePersistableUriPermission(folder, FOLDER_ACCESS)
                } catch (error: SecurityException) {
                    Log.w(TAG, "Folder not available", error)
                    mutableMessages.tryEmit("No se puede usar esa carpeta. Elige otra")
                    return@launch
                }
                if (previous != folder.toString()) {
                    previous?.let { runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(it), FOLDER_ACCESS) } }
                    preferences.edit { remove(MADE_KEY) }
                }
                val name = withContext(Dispatchers.IO) { runCatching { nameOf(folderDocument(folder)) }.getOrNull() } ?: "Carpeta elegida"
                preferences.edit {
                    putString(FOLDER_KEY, folder.toString())
                    putString(FOLDER_NAME_KEY, name)
                    putString(FREQUENCY_KEY, frequency.name)
                    remove(CHECKED_KEY)
                }
                mutableState.update { it.copy(frequency = frequency, folderName = name) }
            }
            runNow()
        }
    }

    /** Also for the backups that the user exports. */
    fun backupSaved() {
        val now = System.currentTimeMillis()
        preferences.edit { putLong(LAST_KEY, now) }
        mutableState.update { it.copy(lastBackupAt = now) }
    }

    fun runIfDue() {
        // One that is running already does it.
        if (running.isLocked) return
        scope.launch {
            running.withLock {
                if (state.value.frequency.isDue(preferences.getLong(CHECKED_KEY, 0L), System.currentTimeMillis())) run(asked = false)
            }
        }
    }

    /** Saves one now, because the user asks for it. Needs a folder. */
    fun runNow() {
        scope.launch { running.withLock { run(asked = true) } }
    }

    /** @param asked by the user, who is told how it ends and gets a backup even if nothing changed. */
    private suspend fun run(asked: Boolean) {
        val folder = preferences.getString(FOLDER_KEY, null)?.let(Uri::parse) ?: return
        mutableState.update { it.copy(saving = true) }
        var failed = true
        try {
            val saved = save(folder, evenIfSame = asked)
            preferences.edit { putLong(CHECKED_KEY, System.currentTimeMillis()) }
            failed = false
            if (asked) mutableMessages.tryEmit(if (saved) "Copia guardada en ${state.value.folderName}" else "Todavía no hay nada que guardar")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Backup not saved", error)
            if (asked) {
                mutableMessages.tryEmit("No se ha podido guardar la copia. Elige otra vez la carpeta")
            } else if (!state.value.failed) {
                mutableMessages.tryEmit("No se ha podido guardar la copia automática. Revisa la carpeta en Ajustes")
            }
        } finally {
            preferences.edit { putBoolean(FAILED_KEY, failed) }
            mutableState.update { it.copy(failed = failed, saving = false) }
        }
    }

    /**
     * Returns false if there was nothing to save: the library is empty, or as it was in the last one. With [evenIfSame]
     * the new one takes the place of that last one, so that the older ones, which are different, are kept.
     */
    private suspend fun save(folder: Uri, evenIfSame: Boolean): Boolean = withContext(Dispatchers.IO) {
        val content = backups.prepare(includeAudio = false)
        if (content.isEmpty) return@withContext false
        val made = preferences.getString(MADE_KEY, null)?.split('\n').orEmpty().filter { it.isNotEmpty() }
        val fingerprint = content.fingerprint()
        val same = made.lastOrNull()?.takeIf { fingerprint == preferences.getString(FINGERPRINT_KEY, null) && exists(Uri.parse(it)) }
        if (same != null && !evenIfSame) return@withContext false

        val target = checkNotNull(
            DocumentsContract.createDocument(contentResolver, folderDocument(folder), "application/zip", "MusicBox automática ${LocalDate.now()}.zip"),
        ) { "Could not create the file" }
        try {
            backups.write(target, content)
        } catch (error: Exception) {
            runCatching { DocumentsContract.deleteDocument(contentResolver, target) }
            throw error
        }
        val all = made + target.toString()
        // One that cannot be deleted is tried again next time, unless the user already did it.
        val deleted = (outdatedBackups(all - setOfNotNull(same)) + listOfNotNull(same)).filter { old ->
            val uri = Uri.parse(old)
            runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }.getOrDefault(false) || !exists(uri)
        }
        preferences.edit {
            putString(MADE_KEY, (all - deleted.toSet()).joinToString("\n"))
            putString(FINGERPRINT_KEY, fingerprint)
        }
        backupSaved()
        true
    }

    private fun folderDocument(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))

    private fun nameOf(document: Uri): String? =
        contentResolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun exists(document: Uri): Boolean = runCatching { nameOf(document) != null }.getOrDefault(false)

    private companion object {
        const val TAG = "AutomaticBackups"
        const val FOLDER_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        const val FREQUENCY_KEY = "backup_frequency"
        const val FOLDER_KEY = "backup_folder"
        const val FOLDER_NAME_KEY = "backup_folder_name"
        const val CHECKED_KEY = "backup_checked_at"
        const val LAST_KEY = "backup_last_at"
        const val FAILED_KEY = "backup_failed"
        const val FINGERPRINT_KEY = "backup_fingerprint"

        /** Addresses of the automatic backups in the folder, one per line, from the oldest. */
        const val MADE_KEY = "backup_made"
    }
}
