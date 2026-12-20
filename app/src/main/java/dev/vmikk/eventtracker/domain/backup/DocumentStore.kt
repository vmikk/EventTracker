package dev.vmikk.eventtracker.domain.backup

/** Reads/writes user-picked documents (Storage Access Framework URIs as strings), off the main thread. */
interface DocumentStore {
    suspend fun read(uri: String): ByteArray

    suspend fun write(uri: String, bytes: ByteArray)

    /** Display name of a document or tree URI, if the provider reports one. */
    suspend fun displayName(uri: String): String?

    /** Keeps read/write access to a picked folder across restarts (takePersistableUriPermission). */
    suspend fun persistFolderAccess(treeUri: String)

    /** Gives up access to a previously persisted folder (no-op when not held). */
    suspend fun releaseFolderAccess(treeUri: String)
}
