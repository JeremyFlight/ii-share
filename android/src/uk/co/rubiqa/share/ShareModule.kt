/**
 * uk.co.rubiqa.share: the system share sheet for Titanium. Hands a file (a video, an image, a PDF) to whatever the
 * user picks, such as WhatsApp, Gmail or Drive. The file goes straight from the device: nothing passes through the
 * app's own server. Same JavaScript API as the iOS half.
 *
 * share({path, fileName, mimeType, title, subject, text}, callback) → {success} | {success: false, error}
 *   path      the file: a Ti.Filesystem.File's nativePath, or a plain path
 *   fileName  the name it arrives with ("Fred Bloggs - Batting.mp4"). The file's own extension is added if this
 *             doesn't end with it. Characters files can't have are left out. Nothing on disk is renamed or copied: ShareFileProvider
 *             just gives the receiving app this name
 *   mimeType  e.g. "video/mp4"; worked out from the file's extension if left out
 *   title     the chooser's heading ("Share video")
 *   subject   the subject line, for email apps
 *   text      a short message, which apps use as the email body or the caption
 * exclude (iOS) is ignored: Android's chooser lists the installed apps, with no built-in actions of its own to remove.
 * Android doesn't say what the user did with the chooser, so success means it was shown.
 *
 * Other apps can't read the app's private files directly, so the file is handed over through ShareFileProvider as a
 * content:// address, with permission to read that one file only
 */

package uk.co.rubiqa.share

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import org.appcelerator.kroll.KrollDict
import org.appcelerator.kroll.KrollFunction
import org.appcelerator.kroll.KrollModule
import org.appcelerator.kroll.annotations.Kroll
import org.appcelerator.kroll.common.Log
import org.appcelerator.titanium.TiApplication
import java.io.File

@Kroll.module(name = "Share", id = "uk.co.rubiqa.share")
class ShareModule : KrollModule() {

	companion object {
		private const val LCAT = "RubiqaShare"
	}//companion

	@Kroll.method
	fun share(params: KrollDict, @Kroll.argument(optional = true) callback: KrollFunction?) {

		val file = fileFrom(params.optString("path", ""))

		if (null == file || !file.exists()) {
			reply(callback, failure("The file isn't there"))
			return
		}//if

		val activity = TiApplication.getAppCurrentActivity()

		if (null == activity) {
			reply(callback, failure("No screen to show the share sheet on"))
			return
		}//if

		try {

			val strName = sharedName(params.optString("fileName", ""), file)
			val uri = ShareFileProvider.uriFor(activity.applicationContext, file, strName)
			val strMimeType = params.optString("mimeType", "").ifEmpty { ShareFileProvider.mimeTypeOf(strName) }

			val intent = Intent(Intent.ACTION_SEND).apply {
				type = strMimeType
				putExtra(Intent.EXTRA_STREAM, uri)
				//The ClipData carries the read permission through the chooser to the app picked
				clipData = ClipData.newUri(activity.contentResolver, strName, uri)
				addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
				params.optString("subject", "").takeIf { it.isNotEmpty() }?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
				params.optString("text", "").takeIf { it.isNotEmpty() }?.let { putExtra(Intent.EXTRA_TEXT, it) }
			}//apply

			val chooser = Intent.createChooser(intent, params.optString("title", "").ifEmpty { null })
			activity.startActivity(chooser)

			reply(callback, KrollDict().apply { put("success", true) })

		} catch (e: Exception) {
			Log.e(LCAT, "Share failed: " + e.message)
			reply(callback, failure(e.message ?: "The share sheet couldn't be shown"))
		}//try

	}//fun

	//fileName without the characters files can't have, with the file's own extension; or the file's own
	//name, with no fileName
	private fun sharedName(strFileName: String, file: File): String {

		var strName = strFileName.replace(Regex("[/\\\\:*?\"<>|\\p{Cntrl}]"), "").trim()

		if (strName.isEmpty()) {
			return file.name
		}//if

		//The file's own extension, unless it's there already (a full stop alone doesn't count: "J. Smith - Batting")
		if (file.extension.isNotEmpty() && !strName.lowercase().endsWith("." + file.extension.lowercase())) {
			strName += "." + file.extension
		}//if

		return strName

	}//fun

	//A nativePath (file:///…) or a plain path
	private fun fileFrom(strPath: String): File? {

		if (strPath.isEmpty()) {
			return null
		}//if

		if (strPath.startsWith("file:")) {
			return Uri.parse(strPath).path?.let { File(it) }
		}//if

		return File(strPath)

	}//fun

	private fun failure(strError: String): KrollDict {

		return KrollDict().apply {
			put("success", false)
			put("error", strError)
		}//apply

	}//fun

	//Back to JavaScript on its own thread
	private fun reply(callback: KrollFunction?, dict: KrollDict) {

		callback?.callAsync(getKrollObject(), arrayOf<Any>(dict))

	}//fun

}//class
