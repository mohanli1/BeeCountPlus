package com.svjiu.BeeCountPlus

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * 核心链路：
 *   背部轻敲（系统静音）→ 铃声广播变为 静音（或兼容模式下的振动）→ 还原铃声
 *   → 等一小会儿（默认 150ms，等音量条消失）→ takeScreenshot() 截屏
 *   → 压缩为 JPEG → ACTION_SEND 定向发给蜜蜂记账（com.svjiu.beecount）。
 *
 * 只使用系统截屏接口，不读取窗口文本（canRetrieveWindowContent=false），
 * 不申请网络权限；同时记录音量键与系统界面窗口，用来区分「手动静音」的误触。
 */
class ShotAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "BeeCountPlus"

        /** 触发冷却：防止短时间重复触发 */
        private const val COOLDOWN_MS = 1500L

        /** 防误触时间窗：铃声变化前这段时间内出现音量键 / 系统界面操作，判定为手动 */
        private const val MANUAL_KEY_WINDOW_MS = 1200L
        private const val MANUAL_UI_WINDOW_MS = 800L

        /** 保留最近几张截图文件 */
        private const val KEEP_SHOTS = 3

        /** 这些包名出现窗口变化，说明用户在系统界面里操作（音量条、控制中心、电源菜单、锁屏） */
        private val SYSTEM_UI_PACKAGES = setOf(
            "com.android.systemui",
            "com.miui.securitycenter",
            "com.miui.powerkeeper"
        )

        /** 服务实例是否存活 */
        @Volatile
        var isRunning = false
            private set

        @Volatile
        private var instance: ShotAccessibilityService? = null

        fun addEvent(msg: String) = EventLog.add(msg)

        fun getEvents(): List<String> = EventLog.recent()

        /** 检查无障碍服务是否已启用 */
        fun isServiceEnabled(context: Context): Boolean {
            if (isRunning) return true

            try {
                val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE)
                        as AccessibilityManager
                val enabledServices = am.getEnabledAccessibilityServiceList(
                    AccessibilityServiceInfo.FEEDBACK_ALL_MASK
                )
                val found = enabledServices.any {
                    it.resolveInfo.serviceInfo.packageName == context.packageName &&
                            it.resolveInfo.serviceInfo.name == ShotAccessibilityService::class.java.name
                }
                if (found) return true
            } catch (_: Exception) {
            }

            try {
                val raw = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                val myComponent = "${context.packageName}/${ShotAccessibilityService::class.java.name}"
                return raw.contains(myComponent)
            } catch (_: Exception) {
            }

            return false
        }

        /**
         * 「测试截屏并发送」：不经过铃声，直接走截屏 → 分享链路。
         * 服务未连接时返回 false。
         */
        fun triggerTestShot(): Boolean {
            val svc = instance ?: return false
            svc.mainHandler.post { svc.captureAndShare() }
            return true
        }
    }

    private lateinit var audioManager: AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()

    /** 最近一次稳定状态下的铃声模式，用于还原触发前的状态 */
    private var lastRingerMode = AudioManager.RINGER_MODE_NORMAL

    /** 是否是本服务自己还原铃声引起的广播 */
    private var isSelfReverting = false

    private var lastTriggerAt = 0L

    @Volatile private var lastVolumeKeyTime = 0L
    @Volatile private var lastSystemUiWindowTime = 0L
    @Volatile private var lastSystemUiPkg = ""

    /** 正在截屏/处理，防重入 */
    @Volatile private var inFlight = false

    private var ringerReceiver: BroadcastReceiver? = null

    private val captureRunnable = Runnable { captureAndShare() }

    // ═══════════════════════════════════════════════════════════
    // 生命周期
    // ═══════════════════════════════════════════════════════════

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        instance = this
        EventLog.init(applicationContext)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        lastRingerMode = audioManager.ringerMode

        registerRingerModeReceiver()
        addEvent("服务已连接，当前铃声模式=${modeName(lastRingerMode)}")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        unregisterRingerModeReceiver()
        mainHandler.removeCallbacks(captureRunnable)
        isRunning = false
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        if (instance === this) instance = null
        unregisterRingerModeReceiver()
        mainHandler.removeCallbacks(captureRunnable)
        addEvent("服务已销毁")

        // 开启了后台守护时，服务被系统回收的瞬间再尝试修复一次
        if (AppPrefs.isGuardEnabled(this)) {
            Thread {
                val r = KeepAlive.repair()
                Log.i(TAG, "onDestroy 尝试修复无障碍: code=${r.code} out=${r.out}")
            }.start()
        }
    }

    override fun onInterrupt() {
        addEvent("服务被中断")
    }

    /**
     * 只记录窗口切包与音量键，用于区分「手动静音 / 系统界面操作」；
     * 不读取任何窗口内容。
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in SYSTEM_UI_PACKAGES) {
            lastSystemUiWindowTime = SystemClock.elapsedRealtime()
            lastSystemUiPkg = pkg
        }
    }

    /** 记录音量键按下（配置里声明 flagRequestFilterKeyEvents）；只观察，不拦截按键 */
    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event != null && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE -> lastVolumeKeyTime = SystemClock.elapsedRealtime()
            }
        }
        return false
    }

    // ═══════════════════════════════════════════════════════════
    // 铃声广播 → 触发判定
    // ═══════════════════════════════════════════════════════════

    private fun modeName(mode: Int): String = when (mode) {
        AudioManager.RINGER_MODE_SILENT -> "静音"
        AudioManager.RINGER_MODE_VIBRATE -> "振动"
        AudioManager.RINGER_MODE_NORMAL -> "响铃"
        else -> "未知($mode)"
    }

    private fun registerRingerModeReceiver() {
        ringerReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != AudioManager.RINGER_MODE_CHANGED_ACTION) return

                val extra = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)
                val newMode = if (extra >= 0) extra else audioManager.ringerMode
                addEvent("铃声广播: ${modeName(lastRingerMode)} → ${modeName(newMode)} (extra=$extra)")

                // ① 触发开关关闭 → 只记录，不触发
                if (!AppPrefs.isTriggerEnabled(context)) {
                    lastRingerMode = newMode
                    addEvent("触发已关闭，忽略")
                    return
                }

                // ② 本服务自己还原铃声引起的 → 丢弃一次
                if (isSelfReverting) {
                    isSelfReverting = false
                    lastRingerMode = newMode
                    return
                }

                // ③ 只认「变成静音」；兼容模式下「变成振动」也算触发
                val isSilent = newMode == AudioManager.RINGER_MODE_SILENT
                val isVibrate = newMode == AudioManager.RINGER_MODE_VIBRATE &&
                        AppPrefs.isVibrateCompatEnabled(context)
                if (!isSilent && !isVibrate) {
                    lastRingerMode = newMode
                    return
                }

                val now = SystemClock.elapsedRealtime()

                // ④ 防误触：刚按过音量键 / 系统界面（音量条、控制中心）刚出现 → 手动静音
                if (AppPrefs.isManualGuardEnabled(context)) {
                    if (now - lastVolumeKeyTime < MANUAL_KEY_WINDOW_MS) {
                        lastRingerMode = newMode
                        addEvent("检测到音量键操作，判定为手动，忽略")
                        return
                    }
                    if (now - lastSystemUiWindowTime < MANUAL_UI_WINDOW_MS) {
                        lastRingerMode = newMode
                        addEvent("检测到系统界面(${lastSystemUiPkg})，判定为手动，忽略")
                        return
                    }
                }

                // ⑤ 冷却期
                if (now - lastTriggerAt < COOLDOWN_MS) {
                    lastRingerMode = newMode
                    addEvent("冷却期内，忽略")
                    return
                }

                // ⑥ 触发：还原铃声 → 延迟截屏分享
                lastTriggerAt = now
                val restoreTo = if (lastRingerMode == AudioManager.RINGER_MODE_SILENT) {
                    AudioManager.RINGER_MODE_NORMAL
                } else {
                    lastRingerMode
                }
                addEvent("触发！还原为 ${modeName(restoreTo)}")
                restoreRingerMode(restoreTo)
                lastRingerMode = audioManager.ringerMode
                scheduleCapture()
            }
        }

        val filter = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(ringerReceiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(ringerReceiver, filter)
        }
    }

    private fun unregisterRingerModeReceiver() {
        ringerReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
        ringerReceiver = null
    }

    /** 还原铃声；没有勿扰权限时 setRingerMode 会抛 SecurityException */
    private fun restoreRingerMode(mode: Int) {
        isSelfReverting = true
        try {
            audioManager.ringerMode = mode
            addEvent("铃声已还原为 ${modeName(mode)}")
            // 兜底：若铃声模式没变、系统没有回调广播，400ms 后自动清除标记
            mainHandler.postDelayed({ isSelfReverting = false }, 400L)
        } catch (e: Exception) {
            isSelfReverting = false
            addEvent("还原铃声失败: ${e.javaClass.simpleName} ${e.message}（需授予勿扰权限）")
        }
    }

    // ═══════════════════════════════════════════════════════════
    // 截屏 → 压缩 → 定向分享
    // ═══════════════════════════════════════════════════════════

    private fun scheduleCapture() {
        val delayMs = AppPrefs.getDelayMs(this)
        mainHandler.removeCallbacks(captureRunnable)
        if (delayMs <= 0) {
            mainHandler.post(captureRunnable)
        } else {
            mainHandler.postDelayed(captureRunnable, delayMs.toLong())
        }
    }

    private fun captureAndShare() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            addEvent("截屏失败：需要 Android 11 及以上")
            toast("截屏需要 Android 11+")
            return
        }
        if (inFlight) {
            addEvent("上一次截屏尚未完成，忽略")
            return
        }
        inFlight = true
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        handleScreenshot(result)
                    }

                    override fun onFailure(errorCode: Int) {
                        inFlight = false
                        addEvent("截屏失败（错误码 $errorCode，安全页面无法截屏）")
                        toast("截屏失败（错误码 $errorCode）")
                    }
                }
            )
        } catch (e: Exception) {
            inFlight = false
            addEvent("截屏调用失败: ${e.javaClass.simpleName} ${e.message}")
        }
    }

    private fun handleScreenshot(result: AccessibilityService.ScreenshotResult) {
        val hw = result.hardwareBuffer
        var bmp: Bitmap? = null
        try {
            bmp = Bitmap.wrapHardwareBuffer(hw, result.colorSpace)
                ?.copy(Bitmap.Config.ARGB_8888, false)
        } catch (e: Exception) {
            addEvent("截屏处理失败: ${e.javaClass.simpleName} ${e.message}")
        } finally {
            try {
                hw.close()
            } catch (_: Exception) {
            }
        }

        val bitmap = bmp
        if (bitmap == null) {
            inFlight = false
            addEvent("截屏失败：无法读取画面")
            toast("截屏失败")
            return
        }

        val maxEdge = AppPrefs.getMaxEdge(this)
        val quality = AppPrefs.getQuality(this)

        worker.execute {
            try {
                val scaled = scaleDown(bitmap, maxEdge)
                val dir = File(cacheDir, "shots").apply { mkdirs() }
                val file = File(dir, "shot_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                }
                if (scaled !== bitmap) scaled.recycle()
                bitmap.recycle()
                pruneOldShots(dir)
                mainHandler.post { shareToBeeCount(file) }
            } catch (e: Exception) {
                inFlight = false
                addEvent("截屏保存失败: ${e.javaClass.simpleName} ${e.message}")
            }
        }
    }

    /** 长边超过 maxEdge 时按比例缩小，否则原样返回 */
    private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longEdge = maxOf(w, h)
        if (longEdge <= maxEdge) return src
        val ratio = maxEdge.toFloat() / longEdge
        return Bitmap.createScaledBitmap(
            src, (w * ratio).roundToInt().coerceAtLeast(1), (h * ratio).roundToInt().coerceAtLeast(1), true
        )
    }

    /** 只保留最近 KEEP_SHOTS 张截图 */
    private fun pruneOldShots(dir: File) {
        try {
            val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") }
                ?: return
            if (files.size <= KEEP_SHOTS) return
            files.sortedBy { it.lastModified() }
                .take(files.size - KEEP_SHOTS)
                .forEach { it.delete() }
        } catch (_: Exception) {
        }
    }

    private fun shareToBeeCount(file: File) {
        val uri: Uri = try {
            FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        } catch (e: Exception) {
            inFlight = false
            addEvent("生成分享链接失败: ${e.javaClass.simpleName} ${e.message}")
            return
        }

        val popup = PermissionChecks.backgroundPopup(this)
        if (popup.level == PermissionChecks.Level.BAD || popup.level == PermissionChecks.Level.WARN) {
            addEvent("权限检查：后台弹出界面 ${popup.text}，拉起蜜蜂记账可能被系统拦截")
        }

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("screenshot", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage(AppPrefs.TARGET_PACKAGE)
        }
        try {
            startActivity(send)
            addEvent("已发送给蜜蜂记账: ${file.name}（${file.length() / 1024} KB）")
        } catch (e: Exception) {
            addEvent("未找到蜜蜂记账（${AppPrefs.TARGET_PACKAGE}）或启动失败: ${e.javaClass.simpleName}")
            toast("未安装蜜蜂记账，或后台弹出被拦截")
        } finally {
            inFlight = false
        }
    }

    private fun toast(text: String) {
        try {
            mainHandler.post {
                Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
        }
    }
}
