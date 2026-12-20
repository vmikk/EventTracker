package dev.vmikk.eventtracker.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.di.IoDispatcher
import dev.vmikk.eventtracker.domain.backup.DocumentStore
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** [DocumentStore] over the ContentResolver (SAF document and tree URIs). */
class AndroidDocumentStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : DocumentStore {
    private val resolver get() = context.contentResolver

    override suspend fun read(uri: String): ByteArray = withContext(io) {
        val stream = resolver.openInputStream(uri.toUri()) ?: throw IOException("Cannot open $uri for reading")
        stream.use { it.readBytes() }
    }

    override suspend fun write(uri: String, bytes: ByteArray): Unit = withContext(io) {
        val stream =
            resolver.openOutputStream(uri.toUri(), "wt") ?: throw IOException("Cannot open $uri for writing")
        stream.use { it.write(bytes) }
    }

    override suspend fun displayName(uri: String): String? = withContext(io) {
        val parsed = uri.toUri()
        try {
            val document = if (DocumentsContract.isTreeUri(parsed)) {
                DocumentsContract.buildDocumentUriUsingTree(parsed, DocumentsContract.getTreeDocumentId(parsed))
            } else {
                parsed
            }
            resolver.query(document, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            // The provider is gone or refuses the query: callers fall back to a generic label.
            null
        }
    }

    override suspend fun persistFolderAccess(treeUri: String): Unit = withContext(io) {
        resolver.takePersistableUriPermission(treeUri.toUri(), READ_WRITE)
    }

    override suspend fun releaseFolderAccess(treeUri: String): Unit = withContext(io) {
        try {
            resolver.releasePersistableUriPermission(treeUri.toUri(), READ_WRITE)
        } catch (_: SecurityException) {
            // Not held (anymore): nothing to release.
        }
    }

    private companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
