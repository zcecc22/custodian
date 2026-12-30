/*
 * This file is part of Custodian Password Manager, a fork of KeePassDX.
 *
 *  Custodian is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  Custodian is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with Custodian.  If not, see <http://www.gnu.org/licenses/>.
 */
package xyz.frentzel.custodian.app.database

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import xyz.frentzel.custodian.utils.getUriInputStream

/** SHA-256 of a whole file, to tell whether it is still the one that was read or written last */
fun fileDigest(): MessageDigest = MessageDigest.getInstance("SHA-256")

/** Reads to the end when closed, as a reader can leave the end of the file out. Then gives the hash. */
class HashedInputStream(
    stream: InputStream,
    private val onHash: (ByteArray?) -> Unit
) : FilterInputStream(DigestInputStream(stream, fileDigest())) {

    private var closed = false

    override fun markSupported() = false

    override fun close() {
        if (closed) return
        closed = true
        val hash = try {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (read(buffer) >= 0) { /* only for the hash */ }
            (`in` as DigestInputStream).messageDigest.digest()
        } catch (e: IOException) {
            Log.w("HashedInputStream", "The end of the file can't be read", e)
            null
        }
        super.close()
        onHash(hash)
    }
}

/**
 * The file of the database as it was before the last save, still encrypted, in the private storage.
 * It is there for a save that breaks off, or that overwrites something.
 */
object PreviousVersion {

    private const val NAME = "previous.kdbx"

    fun file(context: Context) = File(folder(context), NAME)

    private fun candidate(context: Context) = File(folder(context), "$NAME.new")

    /** Its own, next to `files`: getBinaryDir() is emptied whenever a database is opened or closed */
    private fun folder(context: Context) = context.getDir("previous", Context.MODE_PRIVATE)

    /** Copies the file as it is now. Returns the copy and its hash, or null if the file can't be read. */
    fun prepare(context: Context, databaseUri: Uri): Pair<File, ByteArray>? {
        val copy = candidate(context)
        return try {
            val digest = fileDigest()
            val stream = context.contentResolver.getUriInputStream(databaseUri) ?: return null
            stream.use { input ->
                DigestOutputStream(copy.outputStream(), digest).use { input.copyTo(it) }
            }
            copy to digest.digest()
        } catch (e: Exception) {
            // Such as a cloud app that is offline: it can still take the new version
            Log.w("PreviousVersion", "The file can't be read before the save", e)
            copy.delete()
            null
        }
    }

    /** The prepared copy becomes the previous version */
    fun keep(context: Context) {
        val copy = candidate(context)
        if (copy.length() > 0 && !copy.renameTo(file(context)))
            throw IOException("The previous version can't be kept")
    }

    fun discardPrepared(context: Context) {
        candidate(context).delete()
    }

    /** For another database, or another master password: the old one must not open anything any more */
    fun delete(context: Context) {
        discardPrepared(context)
        file(context).delete()
    }
}
