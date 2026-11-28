package com.duobee.lightvela

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.io.File

/** 下载：http(s) 走系统 DownloadManager（完成后系统通知）；blob:/data: 由 App 写入“下载”目录并自己发通知。 */
class Downloads(private val context: Context) {

    fun guessName(url: String, contentDisposition: String?, mimeType: String?): String =
        // data: URL 没有路径，内容本身不能拿来猜文件名
        FileNames.sanitize(URLUtil.guessFileName(if (url.startsWith("data:", true)) "" else url, contentDisposition, mimeType))

    /** 返回最终文件名。 */
    fun enqueue(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?): String {
        val name = guessName(url, contentDisposition, mimeType)
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
            CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
            if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
            setTitle(name)
            setDescription(context.getString(R.string.app_name))
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
        return name
    }

    /** 把内存里的字节写进公共“下载”目录，成功后发“下载完成”通知。返回最终文件名。 */
    fun saveBytes(rawName: String, mimeType: String?, bytes: ByteArray): String {
        val mime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        val name = FileNames.ensureExtension(FileNames.sanitize(rawName), ext)
        val uri: Uri
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("openOutputStream failed")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            val base = if (name.contains('.')) name.substringBeforeLast('.') else name
            val dotExt = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
            var file = File(dir, name)
            var i = 1
            while (file.exists()) {
                file = File(dir, "$base($i)$dotExt")
                i++
            }
            file.writeBytes(bytes)
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            // API 26-28：登记到系统下载列表，并由系统发“下载完成”通知
            @Suppress("DEPRECATION")
            dm.addCompletedDownload(file.name, file.name, true, mime, file.absolutePath, bytes.size.toLong(), true)
            return file.name
        }
        notifyDone(name, uri, mime)
        return name
    }

    private class Done(val name: String, val uri: Uri, val mime: String)

    /** Android 13+ 还没拿到通知权限时暂存的完成通知，等授权结果出来后补发或丢弃。 */
    private val pendingNotifications = mutableListOf<Done>()

    val hasPendingNotifications: Boolean get() = pendingNotifications.isNotEmpty()

    private fun canNotify() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** 通知权限刚被授予：补发之前被跳过的完成通知。 */
    fun flushPendingNotifications() {
        if (!canNotify()) return
        val list = pendingNotifications.toList()
        pendingNotifications.clear()
        list.forEach { notifyDone(it.name, it.uri, it.mime) }
    }

    fun dropPendingNotifications() = pendingNotifications.clear()

    private fun notifyDone(name: String, uri: Uri, mime: String) {
        // 权限检查写在这里而不是复用 canNotify()，lint 的 MissingPermission 才能识别
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingNotifications += Done(name, uri, mime)
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.channel_downloads), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val pi = PendingIntent.getActivity(
            context, name.hashCode(), Intent.createChooser(open, name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(context.getString(R.string.download_done))
            .setContentText(name)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(name.hashCode(), n)
    }

    private companion object {
        const val CHANNEL_ID = "downloads"
    }
}
