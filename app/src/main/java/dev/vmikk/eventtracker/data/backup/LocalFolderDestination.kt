package dev.vmikk.eventtracker.data.backup

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.di.IoDispatcher
import dev.vmikk.eventtracker.domain.backup.BACKUP_FILE_MIME
import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.FolderDestinationFactory
import dev.vmikk.eventtracker.domain.backup.isBackupFileName
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Backup files in a user-picked folder via DocumentsContract (no androidx.documentfile dependency). */
class LocalFolderDestination(
    private val context: Context,
    private val treeUri: String,
    private val io: CoroutineDispatcher,
) : BackupDestination {
    private val resolver get() = context.contentResolver
    private val tree: Uri get() = treeUri.toUri()

    override suspend fun list(): List<BackupFile> = withContext(io) { mapAccessLoss { listFiles() } }

    override suspend fun write(name: String, bytes: ByteArray): BackupFile =
        withContext(io) { mapAccessLoss { writeFile(name, bytes) } }

    /**
     * Turns failures caused by losing the folder (permission revoked, folder deleted/moved, storage gone) into
     * [DestinationProblem.ACCESS_LOST] so the user is asked to choose the folder again; other errors pass through.
     */
    private inline fun <T> mapAccessLoss(block: () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        throw DestinationException(DestinationProblem.ACCESS_LOST, "No access to $treeUri", e)
    } catch (e: Exception) {
        if (!folderReachable()) throw DestinationException(DestinationProblem.ACCESS_LOST, "Folder gone: $treeUri", e)
        throw e
    }

    /** Persisted write permission still held and the folder document still exists. */
    private fun folderReachable(): Boolean = try {
        val tree = tree
        val permitted = resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        permitted && resolver.query(root, PROJECTION, null, null, null)?.use { it.moveToFirst() } == true
    } catch (_: Exception) {
        false
    }

    private fun listFiles(): List<BackupFile> {
        val tree = tree
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree,
            DocumentsContract.getTreeDocumentId(tree),
        )
        val files = ArrayList<BackupFile>()
        val cursor = resolver.query(children, PROJECTION, null, null, null) ?: throw IOException("Cannot list $treeUri")
        cursor.use {
            while (it.moveToNext()) {
                val documentId = it.getString(COL_ID) ?: continue
                val file = it.toBackupFile(DocumentsContract.buildDocumentUriUsingTree(tree, documentId))
                if (file != null && isBackupFileName(file.name)) files += file
            }
        }
        return files.sortedWith(
            compareByDescending<BackupFile> { it.modifiedAt ?: Instant.MIN }.thenByDescending { it.name },
        )
    }

    private fun writeFile(name: String, bytes: ByteArray): BackupFile {
        val tree = tree
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val created = DocumentsContract.createDocument(resolver, parent, BACKUP_FILE_MIME, name)
            ?: throw IOException("Cannot create $name in $treeUri")
        try {
            val stream = resolver.openOutputStream(created, "wt") ?: throw IOException("Cannot write $created")
            stream.use { it.write(bytes) }
        } catch (e: IOException) {
            runCatching { DocumentsContract.deleteDocument(resolver, created) }.onFailure { /* best effort */ }
            throw e
        }
        return queryFile(created) ?: BackupFile(created.toString(), name, bytes.size.toLong(), null)
    }

    override suspend fun read(file: BackupFile): ByteArray = withContext(io) {
        val stream = resolver.openInputStream(file.id.toUri()) ?: throw IOException("Cannot read ${file.name}")
        stream.use { it.readBytes() }
    }

    override suspend fun delete(file: BackupFile): Unit = withContext(io) {
        if (!DocumentsContract.deleteDocument(resolver, file.id.toUri())) {
            throw IOException("Cannot delete ${file.name}")
        }
    }

    private fun queryFile(document: Uri): BackupFile? = try {
        resolver.query(document, PROJECTION, null, null, null)?.use {
            if (it.moveToFirst()) it.toBackupFile(document) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun Cursor.toBackupFile(document: Uri): BackupFile? {
        val name = getString(COL_NAME) ?: return null
        val size = if (isNull(COL_SIZE)) null else getLong(COL_SIZE)
        val modified = if (isNull(COL_MODIFIED)) null else getLong(COL_MODIFIED).takeIf { it > 0 }
        return BackupFile(document.toString(), name, size, modified?.let(Instant::ofEpochMilli))
    }

    private companion object {
        val PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        const val COL_ID = 0
        const val COL_NAME = 1
        const val COL_SIZE = 2
        const val COL_MODIFIED = 3
    }
}

/** Creates a [LocalFolderDestination] for a folder picked with the system document picker. */
class LocalFolderDestinationFactory @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : FolderDestinationFactory {
    override fun forFolder(treeUri: String): BackupDestination = LocalFolderDestination(context, treeUri, io)
}
