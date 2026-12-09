/**
 * Hands files to other apps for ShareModule, as content://<package>.rubiqashare/<token>/<name> addresses. The name is
 * the one the receiving app is told (it needn't be the file's own).
 *
 * Only files ShareModule has registered can be read (each under its own random token), read-only, and only by an app
 * given permission through the share. A file registered here lasts until the app's process ends.
 *
 * Our own small provider rather than AndroidX's FileProvider: that one needs an XML resource listing the folders it
 * may serve, and the app's files are in Titanium's own data folder, which isn't one of FileProvider's standard places
 */

package uk.co.rubiqa.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ShareFileProvider : ContentProvider() {

	companion object {

		//Matches android:authorities in timodule.xml: ${applicationId}.rubiqashare
		private const val AUTHORITY_SUFFIX = ".rubiqashare"

		//Each shared file, and the name it's shared under, by token
		private val filesByToken = ConcurrentHashMap<String, Pair<File, String>>()

		//Register a file and return the address other apps read it through. strName is the name they're told
		fun uriFor(context: Context, file: File, strName: String = file.name): Uri {

			val strToken = UUID.randomUUID().toString()
			filesByToken[strToken] = Pair(file, strName)

			return Uri.Builder()
				.scheme("content")
				.authority(context.packageName + AUTHORITY_SUFFIX)
				.appendPath(strToken)
				.appendPath(strName)
				.build()

		}//fun

		//From a file name's extension
		fun mimeTypeOf(strName: String): String {

			return MimeTypeMap.getSingleton().getMimeTypeFromExtension(strName.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

		}//fun

		private fun sharedFor(uri: Uri): Pair<File, String>? {

			return uri.pathSegments.firstOrNull()?.let { filesByToken[it] }

		}//fun

		private fun fileFor(uri: Uri): File? {

			return sharedFor(uri)?.first

		}//fun

	}//companion

	override fun onCreate(): Boolean {
		return true
	}//fun

	override fun getType(uri: Uri): String? {
		return sharedFor(uri)?.let { mimeTypeOf(it.second) }
	}//fun

	override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {

		val file = fileFor(uri) ?: throw FileNotFoundException("Not shared: $uri")

		if ("r" != mode) {
			throw SecurityException("Shared files are read-only")
		}//if

		return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

	}//fun

	//The file's name and size: apps show them, and some (Gmail) check the size before attaching
	override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {

		val shared = sharedFor(uri) ?: return null
		val file = shared.first
		val arrColumns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)

		val arrNames = mutableListOf<String>()
		val arrValues = mutableListOf<Any>()

		arrColumns.forEach { strColumn ->
			when (strColumn) {
				OpenableColumns.DISPLAY_NAME -> {
					arrNames.add(strColumn)
					arrValues.add(shared.second)
				}
				OpenableColumns.SIZE -> {
					arrNames.add(strColumn)
					arrValues.add(file.length())
				}
			}//when
		}//forEach

		return MatrixCursor(arrNames.toTypedArray(), 1).apply { addRow(arrValues.toTypedArray()) }

	}//fun

	override fun insert(uri: Uri, values: ContentValues?): Uri? {
		throw UnsupportedOperationException("Read-only")
	}//fun

	override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
		throw UnsupportedOperationException("Read-only")
	}//fun

	override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
		throw UnsupportedOperationException("Read-only")
	}//fun

}//class
