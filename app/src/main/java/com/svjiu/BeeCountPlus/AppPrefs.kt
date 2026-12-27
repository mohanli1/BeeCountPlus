package com.svjiu.BeeCountPlus

import android.content.Context

/**
 * 全局配置：界面与无障碍服务读写同一份 SharedPreferences。
 */
object AppPrefs {

    /** 蜜蜂记账包名（固定目标，不开放修改） */
    const val TARGET_PACKAGE = "com.svjiu.beecount"

    private const val PREFS_NAME = "beecountplus_config"
    private const val KEY_TRIGGER_ENABLED = "trigger_enabled"
    private const val KEY_VIBRATE_COMPAT = "vibrate_compat"
    private const val KEY_MANUAL_GUARD = "manual_guard"
    private const val KEY_SOURCE_PACKAGE = "source_package_enabled"
    private const val KEY_DELAY_MS = "screenshot_delay_ms"
    private const val KEY_MAX_EDGE = "max_long_edge"
    private const val KEY_QUALITY = "jpeg_quality"
    private const val KEY_GUARD_ENABLED = "guard_enabled"
    private const val KEY_GUARD_MODE = "guard_mode"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── 触发开关 ──
    fun isTriggerEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TRIGGER_ENABLED, true)

    fun setTriggerEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_TRIGGER_ENABLED, enabled).apply()
    }

    // ── 兼容模式：轻敲后变成「振动」也算触发（部分 HyperOS 机型的静音动作实际落到振动） ──
    fun isVibrateCompatEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_VIBRATE_COMPAT, true)

    fun setVibrateCompatEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_VIBRATE_COMPAT, enabled).apply()
    }

    // ── 防误触：音量键 / 系统界面操作导致的静音不算触发 ──
    fun isManualGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MANUAL_GUARD, true)

    fun setManualGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MANUAL_GUARD, enabled).apply()
    }

    // ── 附带来源应用：截屏时把前台应用包名带给蜜蜂（默认关闭） ──
    fun isSourcePackageEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SOURCE_PACKAGE, false)

    fun setSourcePackageEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SOURCE_PACKAGE, enabled).apply()
    }

    // ── 截屏延迟：等音量条消失，避免截进系统弹窗 ──
    fun getDelayMs(context: Context): Int =
        prefs(context).getInt(KEY_DELAY_MS, 150).coerceIn(0, 1000)

    fun setDelayMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(KEY_DELAY_MS, ms.coerceIn(0, 1000)).apply()
    }

    // ── 压缩长边 ──
    fun getMaxEdge(context: Context): Int =
        prefs(context).getInt(KEY_MAX_EDGE, 1600).coerceIn(320, 4096)

    fun setMaxEdge(context: Context, edge: Int) {
        prefs(context).edit().putInt(KEY_MAX_EDGE, edge.coerceIn(320, 4096)).apply()
    }

    // ── JPEG 质量 ──
    fun getQuality(context: Context): Int =
        prefs(context).getInt(KEY_QUALITY, 85).coerceIn(30, 100)

    fun setQuality(context: Context, quality: Int) {
        prefs(context).edit().putInt(KEY_QUALITY, quality.coerceIn(30, 100)).apply()
    }

    // ── 后台守护（Shizuku / Root） ──
    fun isGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GUARD_ENABLED, false)

    fun setGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GUARD_ENABLED, enabled).apply()
    }

    fun getGuardMode(context: Context): String =
        prefs(context).getString(KEY_GUARD_MODE, "") ?: ""

    fun setGuardMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_GUARD_MODE, mode).apply()
    }
}
