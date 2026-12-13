package com.afrousapl.chargelab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Self-updater. Reads a small JSON manifest from any HTTPS address (GitHub release, your own
 * website, or a read-only Nextcloud share):
 *
 *   { "versionCode": 6, "versionName": "2.1", "apk": "ChargeLab.apk", "sha256": "…", "notes": "…" }
 *
 * "apk" may be relative to the manifest URL or absolute. Android itself refuses an APK that is
 * not signed with the same key as the installed app, so a tampered file can't be installed.
 */
object Updater {
    const val GITHUB_URL = "https://github.com/AfroUSApl/ChargeLab/releases/latest/download/update.json"
    const val ACTION_INSTALL = "com.afrousapl.chargelab.INSTALL_UPDATE"
    const val ACTION_CHECK = "com.afrousapl.chargelab.CHECK_UPDATE"
    private const val CH = "updates"
    private const val NOTIF_ID = 20

    class Info(val code: Long, val name: String, val apkUrl: String, val sha256: String, val notes: String)

    @Volatile
    var status = ""

    fun currentCode(ctx: Context): Long = try {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    } catch (_: Exception) {
        0L
    }

    fun currentName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    /** Opens a connection; supports https://user:pass@host/… (e.g. Nextcloud share token) as Basic auth. */
    private fun open(url: String): HttpURLConnection {
        var u = URL(url)
        var redirects = 0
        while (true) {
            val clean = if (u.userInfo != null) URL(u.protocol, u.host, u.port, u.file) else u
            val c = clean.openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "ChargeLab-Updater")
            u.userInfo?.let {
                val token = Base64.encodeToString(java.net.URLDecoder.decode(it, "UTF-8").toByteArray(), Base64.NO_WRAP)
                c.setRequestProperty("Authorization", "Basic $token")
            }
            val code = c.responseCode
            if (code in 300..399 && redirects < 6) {
                val loc = c.getHeaderField("Location") ?: throw Exception("Redirect without location")
                c.disconnect()
                u = URL(URL(clean.toString()), loc)   // cross-host redirects drop credentials
                redirects++
                continue
            }
            if (code !in 200..299) {
                c.disconnect()
                throw Exception("HTTP $code from ${clean.host}")
            }
            return c
        }
    }

    /** Fetches the manifest. Returns info (whether newer or not). Throws on error. */
    fun fetch(manifestUrl: String): Info {
        val c = open(manifestUrl)
        val text = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        c.disconnect()
        val o = JSONObject(text)
        val apk = o.optString("apkUrl").ifBlank { o.optString("apk", "ChargeLab.apk") }
        val base = URL(manifestUrl)
        val apkUrl = if (apk.startsWith("http")) apk else URL(base, apk).toString()
        return Info(
            o.optLong("versionCode", 0), o.optString("versionName", "?"), fixUserInfoUrl(apkUrl, base),
            o.optString("sha256", "").lowercase(), o.optString("notes", "")
        )
    }

    private fun fixUserInfoUrl(url: String, base: URL): String {
        if (base.userInfo == null) return url
        val u = URL(url)
        if (u.userInfo != null || u.host != base.host) return url
        val port = if (u.port > 0) ":${u.port}" else ""
        return "${u.protocol}://${base.userInfo}@${u.host}$port${u.file}"
    }

    fun apkFile(ctx: Context) = File(ctx.cacheDir, "update.apk")

    /** Downloads and verifies the APK. Throws on error. */
    fun download(ctx: Context, info: Info, progress: ((Int) -> Unit)? = null): File {
        val f = apkFile(ctx)
        val c = open(info.apkUrl)
        val total = c.contentLengthLong
        val md = MessageDigest.getInstance("SHA-256")
        c.inputStream.use { input ->
            f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var lastPct = -1
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    md.update(buf, 0, n)
                    done += n
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt()
                        if (pct != lastPct) { lastPct = pct; progress?.invoke(pct) }
                    }
                }
            }
        }
        c.disconnect()
        val hash = md.digest().joinToString("") { "%02x".format(it) }
        if (info.sha256.isNotEmpty() && hash != info.sha256) {
            f.delete()
            throw Exception("Checksum mismatch – download corrupted")
        }
        if (f.length() < 100_000) {
            f.delete()
            throw Exception("Downloaded file is too small – check the update address")
        }
        return f
    }

    /** Silent install through root. Returns null on success or the error text. The app restarts. */
    fun installRoot(ctx: Context, f: File): String? {
        val tmp = "/data/local/tmp/chargelab_update.apk"
        val out = Root.exec(
            "cp '${f.absolutePath}' $tmp && chmod 644 $tmp && pm install -r -i ${ctx.packageName} $tmp 2>&1; rm -f $tmp"
        ) ?: return "Root not available"
        val text = out.joinToString(" ").trim()
        return if (text.contains("Success")) null else text.ifBlank { "pm install failed" }
    }

    /** Standard Android installer (shows a confirmation the first time). Call from the foreground. */
    fun installSession(ctx: Context, f: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            f.inputStream().use { input ->
                s.openWrite("base.apk", 0, f.length()).use { out ->
                    input.copyTo(out)
                    s.fsync(out)
                }
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(
                ctx, id, Intent(ctx, InstallReceiver::class.java).setPackage(ctx.packageName), flags
            )
            s.commit(pending.intentSender)
        }
    }

    // ---- background check (called from MonitorService) ----

    fun backgroundCheck(ctx: Context, prefs: Prefs) {
        val url = prefs.updateUrl
        if (!prefs.updateAuto || url.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - prefs.lastUpdateCheck < 12 * 3_600_000L) return
        prefs.lastUpdateCheck = now
        Thread {
            try {
                val info = fetch(url)
                if (info.code <= currentCode(ctx)) {
                    status = "Up to date"
                    prefs.updateAvailCode = 0; prefs.updateAvailName = ""
                    return@Thread
                }
                prefs.updateAvailCode = info.code.toInt(); prefs.updateAvailName = info.name
                val f = download(ctx, info)
                if (prefs.updateAutoInstall && Root.available == true) {
                    notify(ctx, "Updating ChargeLab to ${info.name}…", info.notes, false)
                    val err = installRoot(ctx, f)
                    if (err != null) notify(ctx, "ChargeLab ${info.name} ready", "Auto-install failed – tap to install", true)
                } else {
                    notify(ctx, "ChargeLab ${info.name} is ready", "Tap to install" + if (info.notes.isNotBlank()) " · ${info.notes}" else "", true)
                }
                status = "Version ${info.name} downloaded"
            } catch (e: Exception) {
                status = "Last check failed: ${e.message}"
            }
        }.start()
    }

    fun notify(ctx: Context, title: String, text: String, tapToInstall: Boolean) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "App updates", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(ctx, MainActivity::class.java).setAction(if (tapToInstall) ACTION_INSTALL else Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, 21, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(NOTIF_ID, n)
    }
}

/** Receives the installer result; opens the system confirmation screen when Android asks for it. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    try {
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        Updater.notify(context, "ChargeLab update ready", "Tap to install", true)
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.status = "Updated ✓"
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unknown error"
                Updater.status = "Install failed: $msg"
                Updater.notify(context, "ChargeLab update failed", msg, false)
            }
        }
    }
}
