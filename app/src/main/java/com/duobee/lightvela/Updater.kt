package com.duobee.lightvela

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 应用内更新：查本仓库 GitHub Releases 的最新版 → 用户点「立即更新」才下载 → 校验 → 交给系统安装器。
 * 不静默安装、不后台下载；安装确认页和「允许安装未知应用」都由系统自己弹。
 * 必须在 Activity.onCreate 里构造（要注册 ActivityResult）。
 */
class Updater(private val activity: ComponentActivity) {
    private val prefs = Prefs(activity)
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var checking = false
    private var cancelDownload: AtomicBoolean? = null
    private var dialog: AlertDialog? = null
    private var pendingApk: File? = null

    private val unknownSources =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val apk = pendingApk ?: return@registerForActivityResult
            if (activity.packageManager.canRequestPackageInstalls()) launchInstaller(apk)
            else toast(R.string.update_install_denied)
        }

    /** 启动时的自动检查：6 小时内查过就不查；失败不提示；用户选过「以后再说」的版本不弹。 */
    fun autoCheck() {
        // 上次下载留下的安装包（已装完或没装）不再有用
        io.execute { File(activity.cacheDir, "updates").listFiles()?.forEach { it.delete() } }
        if (UpdateLogic.shouldAutoCheck(prefs.lastUpdateCheck, System.currentTimeMillis())) check(manual = false)
    }

    /** 设置页的手动检查：结果都给提示，也不受「以后再说」影响。 */
    fun manualCheck() = check(manual = true)

    fun destroy() {
        cancelDownload?.set(true)
        dialog?.dismiss()
        dialog = null
        io.shutdownNow()
    }

    private fun check(manual: Boolean) {
        if (checking || cancelDownload != null) return
        checking = true
        if (manual) toast(R.string.update_checking)
        io.execute {
            val result = runCatching { fetchLatest() }
            main.post {
                checking = false
                if (activity.isFinishing || activity.isDestroyed) return@post
                result.onFailure { if (manual) toast(R.string.update_check_failed) }
                result.onSuccess { release ->
                    prefs.lastUpdateCheck = System.currentTimeMillis()
                    when {
                        release == null || !UpdateLogic.isNewer(release.tag, BuildConfig.VERSION_NAME) ->
                            if (manual) toast(activity.getString(R.string.update_none, BuildConfig.VERSION_NAME))
                        manual || prefs.skippedUpdate != release.tag -> showUpdateDialog(release)
                    }
                }
            }
        }
    }

    /** null 表示最新 Release 不可安装（没有 app-release.apk 等）。网络 / HTTP 错误抛异常。 */
    private fun fetchLatest(): ReleaseInfo? {
        val conn = open(UpdateLogic.LATEST_URL)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val json = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_JSON_BYTES) throw IOException("response too large")
                }
                out.toString("UTF-8")
            }
            return UpdateLogic.parseRelease(json)
        } finally {
            conn.disconnect()
        }
    }

    private fun showUpdateDialog(release: ReleaseInfo) {
        dialog?.dismiss()
        dialog = ShellDialog.show(
            activity,
            title = activity.getString(R.string.update_found, release.tag.trimStart('v', 'V')),
            subtitle = activity.getString(R.string.update_current, BuildConfig.VERSION_NAME),
            showIcon = true,
            message = UpdateLogic.summary(release.notes).ifEmpty { activity.getString(R.string.update_no_notes) },
            positive = activity.getString(R.string.update_now),
            onPositive = { startDownload(release) },
            negative = activity.getString(R.string.update_later),
            onNegative = { prefs.skippedUpdate = release.tag },
        )
    }

    private fun startDownload(release: ReleaseInfo) {
        val cancelled = AtomicBoolean(false)
        cancelDownload = cancelled
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_update_progress, null)
        val bar = view.findViewById<LinearProgressIndicator>(R.id.update_progress)
        val text = view.findViewById<TextView>(R.id.update_progress_text)
        text.text = activity.getString(R.string.update_progress, 0, mb(0), mb(release.apkSize))
        dialog = ShellDialog.show(
            activity,
            title = activity.getString(R.string.update_downloading, release.tag.trimStart('v', 'V')),
            content = view,
            showIcon = true,
            cancelable = false,
            negative = activity.getString(R.string.update_cancel),
            onNegative = { cancelled.set(true) },
        )

        val target = File(File(activity.cacheDir, "updates").apply { mkdirs() }, UpdateLogic.APK_NAME)
        io.execute {
            val error: Int? = try {
                val sha = download(release, target, cancelled) { done ->
                    main.post {
                        val pct = (done * 100 / release.apkSize).toInt().coerceIn(0, 100)
                        bar.setProgressCompat(pct, true)
                        text.text = activity.getString(R.string.update_progress, pct, mb(done), mb(release.apkSize))
                    }
                }
                val mismatch = UpdateLogic.verify(release, target.length(), sha)
                when {
                    cancelled.get() -> R.string.update_cancelled
                    mismatch == "size" -> R.string.update_bad_size
                    mismatch != null -> R.string.update_bad_hash
                    !isOurPackage(target) -> R.string.update_bad_package
                    else -> null
                }
            } catch (e: Exception) {
                if (cancelled.get()) R.string.update_cancelled else R.string.update_download_failed
            }
            if (error != null) target.delete()
            main.post {
                cancelDownload = null
                dialog?.dismiss()
                dialog = null
                if (activity.isFinishing || activity.isDestroyed) return@post
                if (error != null) toast(error) else install(target)
            }
        }
    }

    /** 下载到 target，返回 SHA-256。每一跳都必须是 https 的 GitHub 官方域名；超过资产大小立即中止。 */
    private fun download(release: ReleaseInfo, target: File, cancelled: AtomicBoolean, onProgress: (Long) -> Unit): String {
        var url = release.apkUrl
        var conn = open(url)
        var hops = 0
        while (conn.responseCode in 301..308) {
            val next = conn.getHeaderField("Location")?.let { URL(URL(url), it).toString() }
            conn.disconnect()
            if (next == null || ++hops > MAX_REDIRECTS) throw IOException("bad redirect")
            url = next
            conn = open(url)
        }
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var lastReport = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled.get()) throw IOException("cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        done += n
                        if (done > release.apkSize) throw IOException("larger than asset size")
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        if (done - lastReport >= 128 * 1024 || done == release.apkSize) {
                            lastReport = done
                            onProgress(done)
                        }
                    }
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        if (!UpdateLogic.isAllowedUrl(url)) throw IOException("host not allowed")
        return (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "LightVela-Android/${BuildConfig.VERSION_NAME}")
        }
    }

    /** 下载到的必须是本 App 的安装包（签名是否一致由系统安装器把关）。 */
    private fun isOurPackage(apk: File): Boolean =
        activity.packageManager.getPackageArchiveInfo(apk.path, 0)?.packageName == activity.packageName

    private fun install(apk: File) {
        if (activity.packageManager.canRequestPackageInstalls()) return launchInstaller(apk)
        // 第一次点安装时才引导去开「允许安装未知应用」
        pendingApk = apk
        dialog = ShellDialog.show(
            activity,
            title = activity.getString(R.string.update_allow_title),
            message = activity.getString(R.string.update_allow_message),
            showIcon = true,
            positive = activity.getString(R.string.update_allow_go),
            onPositive = {
                unknownSources.launch(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")),
                )
            },
            negative = activity.getString(R.string.update_cancel),
        )
    }

    private fun launchInstaller(apk: File) {
        pendingApk = null
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { activity.startActivity(intent) }.onFailure { toast(R.string.update_install_failed) }
    }

    private fun mb(bytes: Long) = "%.1f".format(bytes / 1048576.0)
    private fun toast(res: Int) = toast(activity.getString(res))
    private fun toast(msg: String) = Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()

    private companion object {
        const val MAX_JSON_BYTES = 1024 * 1024
        const val MAX_REDIRECTS = 5
    }
}
