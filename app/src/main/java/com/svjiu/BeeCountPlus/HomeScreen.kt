package com.svjiu.BeeCountPlus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.HorizontalDivider

private const val REQUEST_SHIZUKU = 10086

private val OkColor = Color(0xFF34C759)
private val WarnColor = Color(0xFFFF9F0A)
private val ErrColor = Color(0xFFFF3B30)
private val GrayColor = Color(0xFF8E8E93)

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    // 设置项
    var trigger by remember { mutableStateOf(AppPrefs.isTriggerEnabled(ctx)) }
    var vibrateCompat by remember { mutableStateOf(AppPrefs.isVibrateCompatEnabled(ctx)) }
    var manualGuard by remember { mutableStateOf(AppPrefs.isManualGuardEnabled(ctx)) }
    var sourcePackage by remember { mutableStateOf(AppPrefs.isSourcePackageEnabled(ctx)) }
    var delayMs by remember { mutableStateOf(AppPrefs.getDelayMs(ctx)) }
    var maxEdge by remember { mutableStateOf(AppPrefs.getMaxEdge(ctx)) }
    var quality by remember { mutableStateOf(AppPrefs.getQuality(ctx)) }

    // 运行状态
    var tab by remember { mutableStateOf(0) }
    val appVersion = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0.4"
        } catch (e: Exception) {
            "1.0.4"
        }
    }
    var serviceEnabled by remember { mutableStateOf(ShotAccessibilityService.isServiceEnabled(ctx)) }
    var events by remember { mutableStateOf(ShotAccessibilityService.getEvents()) }
    var popupItem by remember { mutableStateOf(PermissionChecks.backgroundPopup(ctx)) }
    var dndItem by remember { mutableStateOf(PermissionChecks.dnd(ctx)) }
    var batteryItem by remember { mutableStateOf(PermissionChecks.battery(ctx)) }

    // 保活状态
    var guardEnabled by remember { mutableStateOf(AppPrefs.isGuardEnabled(ctx)) }
    var guardRunning by remember { mutableStateOf(false) }
    var rootOk by remember { mutableStateOf<Boolean?>(null) }
    var shizukuAlive by remember { mutableStateOf(false) }
    var shizukuGranted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf("") }
    var shizukuTick by remember { mutableStateOf(0) }

    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val primary = MiuixTheme.colorScheme.primary

    // 更新状态
    var updateBusy by remember { mutableStateOf(false) }
    var updateText by remember { mutableStateOf("") }
    var updateColor by remember { mutableStateOf(summaryColor) }
    var foundUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    fun checkUpdate(auto: Boolean = false) {
        if (updateBusy) return
        scope.launch {
            updateBusy = true
            if (!auto) {
                updateText = "正在检查更新…"
                updateColor = summaryColor
            }
            foundUpdate = null
            val result = withContext(Dispatchers.IO) { UpdateChecker.check(ctx) }
            updateBusy = false
            when (result) {
                is UpdateResult.Newer -> {
                    foundUpdate = result.info
                    showUpdateDialog = true
                    updateText = "发现新版本 v${result.info.version}（当前 v$appVersion · ${result.info.source}）"
                    updateColor = primary
                }
                UpdateResult.Latest -> {
                    updateText = if (auto) "" else "已是最新版本（v$appVersion）"
                    updateColor = OkColor
                }
                is UpdateResult.Failed -> {
                    updateText = if (auto) "" else "检查失败：${result.reason}"
                    updateColor = ErrColor
                }
            }
        }
    }

    // 每次启动自动检查一次更新（失败时静默）
    LaunchedEffect(Unit) {
        if (!UpdateAutoCheck.checkedThisProcess) {
            UpdateAutoCheck.checkedThisProcess = true
            checkUpdate(auto = true)
        }
    }

    // 每秒刷新服务状态、权限与日志
    LaunchedEffect(Unit) {
        while (true) {
            serviceEnabled = ShotAccessibilityService.isServiceEnabled(ctx)
            events = ShotAccessibilityService.getEvents()
            val snapshot = withContext(Dispatchers.IO) {
                Triple(
                    PermissionChecks.backgroundPopup(ctx),
                    PermissionChecks.dnd(ctx),
                    PermissionChecks.battery(ctx)
                )
            }
            popupItem = snapshot.first
            dndItem = snapshot.second
            batteryItem = snapshot.third
            delay(1000)
        }
    }

    // 初次进入：IO 线程检测 root / 守护 / Shizuku
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) {
            val root = KeepAlive.hasRoot()
            val running = KeepAlive.isGuardRunning()
            val alive = KeepAlive.isShizukuAlive()
            val granted = KeepAlive.isShizukuGranted()
            listOf(root, running, alive, granted)
        }
        rootOk = result[0] as Boolean
        guardRunning = result[1] as Boolean
        shizukuAlive = result[2] as Boolean
        shizukuGranted = result[3] as Boolean
    }

    // Shizuku 授权结果回调
    DisposableEffect(Unit) {
        val handler = Handler(Looper.getMainLooper())
        val listener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_SHIZUKU) {
                handler.post {
                    Toast.makeText(
                        ctx,
                        if (grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            "Shizuku 已授权，可开启后台守护"
                        } else {
                            "Shizuku 授权被拒绝"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                    shizukuTick++
                }
            }
        }
        try {
            Shizuku.addRequestPermissionResultListener(listener)
        } catch (_: Throwable) {
        }
        onDispose {
            try {
                Shizuku.removeRequestPermissionResultListener(listener)
            } catch (_: Throwable) {
            }
        }
    }

    LaunchedEffect(shizukuTick) {
        val pair = withContext(Dispatchers.IO) {
            KeepAlive.isShizukuAlive() to KeepAlive.isShizukuGranted()
        }
        shizukuAlive = pair.first
        shizukuGranted = pair.second
    }

    // ── 动作 ────────────────────────────────────────────────

    fun testShot() {
        if (!ShotAccessibilityService.triggerTestShot()) {
            Toast.makeText(ctx, "无障碍服务未开启，请先打开开关", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(ctx, "已请求截屏并发送", Toast.LENGTH_SHORT).show()
        }
    }

    fun startGuard() {
        if (busy.isNotEmpty()) return
        scope.launch {
            busy = "启动守护"
            val result = withContext(Dispatchers.IO) { KeepAlive.startGuard() }
            delay(800)
            val running = if (result.ok) {
                withContext(Dispatchers.IO) { KeepAlive.isGuardRunning() }
            } else {
                false
            }
            val root = withContext(Dispatchers.IO) { KeepAlive.hasRoot() }
            val pair = withContext(Dispatchers.IO) {
                KeepAlive.isShizukuAlive() to KeepAlive.isShizukuGranted()
            }
            rootOk = root
            shizukuAlive = pair.first
            shizukuGranted = pair.second
            busy = ""
            if (result.ok) {
                guardEnabled = true
                guardRunning = running
                AppPrefs.setGuardEnabled(ctx, true)
                AppPrefs.setGuardMode(ctx, result.mode)
                ShotAccessibilityService.addEvent("已启动后台守护（${result.mode}）")
                Toast.makeText(
                    ctx,
                    if (result.mode == "root") "Root 守护已启动" else "Shizuku 守护已启动",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                guardEnabled = false
                guardRunning = false
                AppPrefs.setGuardEnabled(ctx, false)
                AppPrefs.setGuardMode(ctx, "")
                Toast.makeText(ctx, result.message, Toast.LENGTH_LONG).show()
            }
            delay(600)
            serviceEnabled = ShotAccessibilityService.isServiceEnabled(ctx)
        }
    }

    fun stopGuard() {
        if (busy.isNotEmpty()) return
        scope.launch {
            busy = "停止守护"
            withContext(Dispatchers.IO) { KeepAlive.stopGuard() }
            guardEnabled = false
            guardRunning = false
            AppPrefs.setGuardEnabled(ctx, false)
            AppPrefs.setGuardMode(ctx, "")
            busy = ""
            ShotAccessibilityService.addEvent("后台守护已停止")
            Toast.makeText(ctx, "后台守护已停止", Toast.LENGTH_SHORT).show()
        }
    }

    fun repairNow() {
        if (busy.isNotEmpty()) return
        scope.launch {
            busy = "修复无障碍"
            val r = withContext(Dispatchers.IO) { KeepAlive.repair() }
            busy = ""
            val ok = r.code == 0 && r.out.contains("OK")
            Toast.makeText(
                ctx,
                if (ok) "已请求系统重新启用无障碍" else "修复失败：${r.out.take(80)}",
                Toast.LENGTH_LONG
            ).show()
            delay(700)
            serviceEnabled = ShotAccessibilityService.isServiceEnabled(ctx)
            rootOk = withContext(Dispatchers.IO) { KeepAlive.hasRoot() }
        }
    }

    fun refreshPermissions() {
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                Triple(
                    PermissionChecks.backgroundPopup(ctx),
                    PermissionChecks.dnd(ctx),
                    PermissionChecks.battery(ctx)
                )
            }
            popupItem = snapshot.first
            dndItem = snapshot.second
            batteryItem = snapshot.third
            Toast.makeText(ctx, "权限状态已刷新", Toast.LENGTH_SHORT).show()
        }
    }

    // ── 界面 ────────────────────────────────────────────────

    Scaffold(
        topBar = { TopAppBar(title = "BeeCountPlus") }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            SegmentedTabs(
                tabs = listOf("概览", "保活", "日志", "关于"),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 10.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (tab) {
                    0 -> {
                        // ① 运行状态
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .background(
                                                if (serviceEnabled) OkColor else ErrColor,
                                                CircleShape
                                            )
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = if (serviceEnabled) "无障碍服务运行中" else "无障碍服务未开启",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (serviceEnabled) {
                                                "轻敲背部（静音）→ 截屏 → 发给蜜蜂记账"
                                            } else {
                                                "开启后即可使用，蜜蜂记账无需常驻后台"
                                            },
                                            fontSize = 12.sp,
                                            color = summaryColor
                                        )
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                if (!serviceEnabled) {
                                    Button(
                                        text = "去开启无障碍服务",
                                        onClick = {
                                            try {
                                                ctx.startActivity(
                                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            } catch (_: Exception) {
                                            }
                                        },
                                        submit = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Android 13+ 若开关是灰色，请到 应用信息 → 右上角 ⋮ → 允许受限设置",
                                        fontSize = 11.sp,
                                        color = summaryColor,
                                        lineHeight = 16.sp
                                    )
                                } else {
                                    Button(
                                        text = "测试截屏并发送",
                                        onClick = { testShot() },
                                        submit = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "不走铃声，直接截当前屏幕并发给蜜蜂记账，用来验证无障碍与分享链路",
                                        fontSize = 11.sp,
                                        color = summaryColor,
                                        lineHeight = 16.sp
                                    )
                                }

                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.outline
                                )
                                Spacer(Modifier.height(6.dp))
                                InfoRow("目标应用", "蜜蜂记账（${AppPrefs.TARGET_PACKAGE}）")
                                InfoRow("当前参数", "${maxEdge}px · 质量 $quality · 延迟 ${delayMs}ms")
                            }
                        }

                        // ② 使用方法
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text("使用方法", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                GuideStep(
                                    title = "① 系统里把背部轻敲设为「静音」",
                                    body = "设置 → 更多设置 → 快捷手势 → 背部轻敲 → 轻敲两下 → 选择「静音」或「切换响铃、振动和静音」。"
                                )
                                GuideStep(
                                    title = "② 开启本应用的无障碍服务",
                                    body = "在本页点「去开启无障碍服务」，打开 BeeCountPlus 开关。之后不用再打开本应用，也无需给蜜蜂记账任何权限。"
                                )
                                GuideStep(
                                    title = "③ 建议开启权限",
                                    body = "授予「勿扰」权限（还原铃声需要）、省电设为无限制、允许自启动；HyperOS 可在最近任务里给本应用上锁，降低无障碍被系统关闭的概率。"
                                )
                                GuideStep(
                                    title = "触发前提",
                                    body = "触发前手机铃声需处于响铃或振动；手机本来就是静音时轻敲不会产生状态变化，不会触发。"
                                )
                            }
                        }

                        // ③ 触发与参数
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text("触发与参数", fontSize = 16.sp, fontWeight = FontWeight.Medium)

                                SuperSwitch(
                                    title = "启用静音触发",
                                    summary = if (trigger) "轻敲后自动截屏并发给蜜蜂记账" else "已暂停，轻敲不触发",
                                    checked = trigger,
                                    onCheckedChange = {
                                        trigger = it
                                        AppPrefs.setTriggerEnabled(ctx, it)
                                    },
                                    insideMargin = DpSize(0.dp, 12.dp)
                                )
                                SuperSwitch(
                                    title = "兼容振动触发",
                                    summary = "轻敲后铃声变成振动也算触发（部分小米机型静音动作实际落到振动）",
                                    checked = vibrateCompat,
                                    onCheckedChange = {
                                        vibrateCompat = it
                                        AppPrefs.setVibrateCompatEnabled(ctx, it)
                                    },
                                    insideMargin = DpSize(0.dp, 12.dp)
                                )
                                SuperSwitch(
                                    title = "防误触抑制",
                                    summary = "音量键或控制中心等系统界面操作导致的静音不触发",
                                    checked = manualGuard,
                                    onCheckedChange = {
                                        manualGuard = it
                                        AppPrefs.setManualGuardEnabled(ctx, it)
                                    },
                                    insideMargin = DpSize(0.dp, 12.dp)
                                )
                                SuperSwitch(
                                    title = "附带来源应用（默认关闭）",
                                    summary = "截屏分享时附带当前前台应用的包名（如微信、支付宝），供支持该字段的记账软件判断支付平台、补默认账户。只取包名，不读屏幕文字，不申请应用列表权限；接收方不支持时会直接忽略。",
                                    checked = sourcePackage,
                                    onCheckedChange = {
                                        sourcePackage = it
                                        AppPrefs.setSourcePackageEnabled(ctx, it)
                                    },
                                    insideMargin = DpSize(0.dp, 12.dp)
                                )

                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(thickness = 0.5.dp, color = MiuixTheme.colorScheme.outline)
                                Spacer(Modifier.height(12.dp))

                                Text("截屏延迟", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                val delayOptions = listOf(0, 100, 150, 300)
                                SegmentedTabs(
                                    tabs = delayOptions.map { "${it}ms" },
                                    selected = delayOptions.indexOf(delayMs).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        delayMs = delayOptions[idx]
                                        AppPrefs.setDelayMs(ctx, delayMs)
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "触发后等一小会儿再截屏，避免把系统音量条截进画面",
                                    fontSize = 11.sp,
                                    color = summaryColor,
                                    lineHeight = 16.sp
                                )

                                Spacer(Modifier.height(12.dp))
                                Text("压缩长边", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                val edgeOptions = listOf(1280, 1600, 2048)
                                SegmentedTabs(
                                    tabs = edgeOptions.map { it.toString() },
                                    selected = edgeOptions.indexOf(maxEdge).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        maxEdge = edgeOptions[idx]
                                        AppPrefs.setMaxEdge(ctx, maxEdge)
                                    }
                                )

                                Spacer(Modifier.height(12.dp))
                                Text("JPEG 质量", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                val qualityOptions = listOf(80, 85, 92)
                                SegmentedTabs(
                                    tabs = qualityOptions.map { it.toString() },
                                    selected = qualityOptions.indexOf(quality).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        quality = qualityOptions[idx]
                                        AppPrefs.setQuality(ctx, quality)
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "长边越大、质量越高，识图越准，但发送和 OCR 会稍慢",
                                    fontSize = 11.sp,
                                    color = summaryColor,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        // ④ 权限检查
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text("权限检查", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "点击任意一行可直接进入对应设置，返回后自动刷新。",
                                    fontSize = 12.sp,
                                    color = summaryColor,
                                    lineHeight = 17.sp
                                )
                                Spacer(Modifier.height(6.dp))

                                PermRow(
                                    label = "无障碍",
                                    text = if (serviceEnabled) "已开启" else "未开启",
                                    level = if (serviceEnabled) PermissionChecks.Level.OK else PermissionChecks.Level.BAD
                                ) {
                                    try {
                                        ctx.startActivity(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } catch (_: Exception) {
                                    }
                                }
                                PermRow(
                                    label = "勿扰权限",
                                    text = dndItem.text,
                                    level = dndItem.level
                                ) {
                                    try {
                                        ctx.startActivity(
                                            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } catch (_: Exception) {
                                    }
                                }
                                PermRow(
                                    label = "电池优化",
                                    text = batteryItem.text,
                                    level = batteryItem.level
                                ) { requestIgnoreBatteryOptimization(ctx) }
                                PermRow(
                                    label = "后台弹出界面",
                                    text = popupItem.text,
                                    level = popupItem.level
                                ) { openAppDetails(ctx) }
                                PermRow(
                                    label = "自启动",
                                    text = "需手动确认（系统不开放查询）",
                                    level = PermissionChecks.Level.WARN
                                ) { openAppDetails(ctx) }

                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        text = "重新检查",
                                        onClick = { refreshPermissions() },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        text = "应用详情",
                                        onClick = { openAppDetails(ctx) },
                                        submit = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        // 保活
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text("Shizuku 后台保活", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "HyperOS 清理后台后可能关闭无障碍服务。授权 Shizuku 后可开启后台守护：每 10 秒检查一次并写回无障碍开关，服务被关掉后自动恢复。有 Root 时优先走 Root（独立于 App 进程，开机自启）。",
                                    fontSize = 12.sp,
                                    color = summaryColor,
                                    lineHeight = 17.sp
                                )
                                Spacer(Modifier.height(10.dp))

                                StatusLine(
                                    label = "Shizuku",
                                    value = when {
                                        shizukuGranted -> "已授权"
                                        shizukuAlive -> "运行中，未授权"
                                        else -> "未运行"
                                    },
                                    color = when {
                                        shizukuGranted -> OkColor
                                        shizukuAlive -> WarnColor
                                        else -> ErrColor
                                    }
                                )
                                StatusLine(
                                    label = "Root",
                                    value = when (rootOk) {
                                        true -> "已授权"
                                        false -> "未检测到"
                                        null -> "检测中"
                                    },
                                    color = when (rootOk) {
                                        true -> OkColor
                                        null -> GrayColor
                                        else -> GrayColor
                                    }
                                )
                                StatusLine(
                                    label = "守护进程",
                                    value = when {
                                        guardRunning -> "运行中"
                                        guardEnabled -> "未运行"
                                        else -> "未开启"
                                    },
                                    color = when {
                                        guardRunning -> OkColor
                                        guardEnabled -> WarnColor
                                        else -> GrayColor
                                    }
                                )

                                Spacer(Modifier.height(12.dp))
                                if (busy.isNotEmpty()) {
                                    Text("$busy…", fontSize = 12.sp, color = primary)
                                    Spacer(Modifier.height(10.dp))
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        text = "授权 Shizuku",
                                        onClick = {
                                            try {
                                                if (KeepAlive.isShizukuAlive()) {
                                                    KeepAlive.requestShizukuPermission(REQUEST_SHIZUKU)
                                                } else {
                                                    Toast.makeText(
                                                        ctx,
                                                        "Shizuku 未运行，请先启动 Shizuku",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            } catch (_: Exception) {
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        text = if (guardRunning) "重启后台守护" else "开启后台守护",
                                        onClick = { startGuard() },
                                        submit = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        text = "停止守护",
                                        onClick = { stopGuard() },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        text = "立即修复无障碍",
                                        onClick = { repairNow() },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "说明：守护脚本位于 /data/local/tmp/beecountplus_guard.sh，只维护本应用自己的无障碍条目；停止守护会清理脚本与进程。Shizuku 在重启手机后需要重新激活。",
                                    fontSize = 11.sp,
                                    color = summaryColor,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    2 -> {
                        // 日志
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "诊断日志",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "复制",
                                        fontSize = 13.sp,
                                        color = primary,
                                        modifier = Modifier.clickable {
                                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("BeeCountPlus log", events.joinToString("\n")))
                                            Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Text(
                                        text = "清空",
                                        fontSize = 13.sp,
                                        color = primary,
                                        modifier = Modifier.clickable {
                                            EventLog.clear()
                                            events = ShotAccessibilityService.getEvents()
                                            Toast.makeText(ctx, "已清空", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "最近 20 条触发记录，仅保存在本机，自动清理 7 天前的日志。",
                                    fontSize = 11.sp,
                                    color = summaryColor,
                                    lineHeight = 16.sp
                                )
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(thickness = 0.5.dp, color = MiuixTheme.colorScheme.outline)
                                Spacer(Modifier.height(8.dp))

                                val shown = events.takeLast(20).reversed()
                                if (shown.isEmpty()) {
                                    Text(
                                        "暂无日志。触发一次轻敲或点「测试截屏并发送」后会出现记录。",
                                        fontSize = 12.sp,
                                        color = summaryColor
                                    )
                                } else {
                                    shown.forEach { line ->
                                        Text(
                                            text = line,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 17.sp,
                                            color = summaryColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        // 关于
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    text = "BeeCountPlus",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "蜜蜂截屏助手 · 第三方工具，非蜜蜂记账官方出品",
                                    fontSize = 12.sp,
                                    color = summaryColor
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "版本 v$appVersion · MIT License · 仅更新时联网，不收集或上传任何数据",
                                    fontSize = 12.sp,
                                    color = summaryColor
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "背部轻敲（静音）→ 自动截屏 → 定向分享给蜜蜂记账。平时不读取屏幕内容，也不常驻监控页面。",
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = summaryColor
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AboutPillButton(
                                        text = "项目主页",
                                        primary = false,
                                        onClick = { openWeb(ctx, AboutInfo.REPO_URL) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AboutPillButton(
                                        text = if (updateBusy) "检查中…" else "检查更新",
                                        primary = true,
                                        onClick = { checkUpdate() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (updateText.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = updateText,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            color = updateColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val info = foundUpdate
                                        if (info != null) {
                                            Text(
                                                text = "查看更新 ›",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = primary,
                                                modifier = Modifier
                                                    .clickable { showUpdateDialog = true }
                                                    .padding(start = 8.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "检查更新只访问 Gitee / GitHub Releases 获取版本号与更新说明，下载安装包时也仅访问对应 Release，不上传任何本机数据。",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = summaryColor
                                )
                            }
                        }

                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    text = "开源与更新",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "本应用以 MIT 协议开源，欢迎提交 Issue 与 PR。",
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = summaryColor
                                )
                                Spacer(Modifier.height(6.dp))
                                AboutLinkRow(
                                    label = "开源仓库",
                                    value = "github.com/mohanli1/BeeCountPlus",
                                    onClick = { openWeb(ctx, "https://github.com/mohanli1/BeeCountPlus") }
                                )
                                AboutLinkRow(
                                    label = "国内镜像",
                                    value = "gitee.com/mohanli1/bee-count-plus",
                                    onClick = { openWeb(ctx, "https://gitee.com/mohanli1/bee-count-plus") }
                                )
                                AboutLinkRow(
                                    label = "GitHub 下载",
                                    value = "最新版本与更新说明",
                                    onClick = { openWeb(ctx, "https://github.com/mohanli1/BeeCountPlus/releases") }
                                )
                                AboutLinkRow(
                                    label = "Gitee 下载",
                                    value = "国内镜像 Releases",
                                    onClick = { openWeb(ctx, "https://gitee.com/mohanli1/bee-count-plus/releases") }
                                )
                                AboutLinkRow(
                                    label = "问题反馈",
                                    value = "GitHub / Gitee Issues",
                                    onClick = { openWeb(ctx, "https://github.com/mohanli1/BeeCountPlus/issues") }
                                )
                                AboutLinkRow(
                                    label = "邮箱反馈",
                                    value = "mohanlii@qq.com",
                                    onClick = { openWeb(ctx, "mailto:mohanlii@qq.com") }
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "更新方式：点上方「检查更新」在 App 内下载并覆盖安装；也可以到 GitHub / Gitee 的 Releases 页面手动下载最新 APK（同一签名）。",
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = summaryColor
                                )
                            }
                        }

                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    text = "我的其他项目",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.height(4.dp))
                                AboutCreditRow(
                                    title = "LedgerBoost 记账增强",
                                    body = "通用版：支持多种记账软件、截屏分享与自定义目标包名",
                                    onClick = { openWeb(ctx, "https://github.com/mohanli1/LedgerBoost") }
                                )
                                AboutCreditRow(
                                    title = "QuickGesturePlus 快捷手势+",
                                    body = "HyperOS 快捷手势与静音触发基础工具",
                                    onClick = { openWeb(ctx, "https://github.com/mohanli1/QuickGesturePlus") }
                                )
                            }
                        }

                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    text = "特别致谢",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.height(4.dp))
                                AboutCreditRow(
                                    title = "XiaoMiBackTapHTTP",
                                    body = "JiXiangKing80（MIT）\n「背部轻敲绑定静音 → 无障碍监听铃声」的原始思路",
                                    onClick = { openWeb(ctx, "https://github.com/JiXiangKing80/XiaoMiBackTapHTTP") }
                                )
                                AboutCreditRow(
                                    title = "Miuix for Android",
                                    body = "HyperOS 风格的 Jetpack Compose 界面组件库",
                                    onClick = { openWeb(ctx, "https://github.com/miuix-kotlin-multiplatform/miuix") }
                                )
                                AboutCreditRow(
                                    title = "Shizuku",
                                    body = "RikkaApps（Apache-2.0）\n可选的后台保活授权框架",
                                    onClick = { openWeb(ctx, "https://github.com/RikkaApps/Shizuku") }
                                )
                                AboutCreditRow(
                                    title = "蜜蜂记账 BeeCount",
                                    body = "感谢其提供的图片识别与分享入口；本应用与其官方无关，也不修改其数据",
                                    onClick = null
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUpdateDialog) {
        val info = foundUpdate
        if (info != null) {
            UpdateDialog(
                info = info,
                currentVersion = appVersion,
                onDismiss = { showUpdateDialog = false }
            )
        }
    }
}

private fun openWeb(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(ctx, "没有可打开链接的应用", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun AboutPillButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (primary) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.surfaceContainerHigh
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            color = if (primary) Color.White else MiuixTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun AboutLinkRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(84.dp)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "›",
            fontSize = 18.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

@Composable
private fun AboutCreditRow(title: String, body: String, onClick: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (onClick != null) {
                Text(
                    text = "›",
                    fontSize = 16.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = body,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

@Composable
private fun SegmentedTabs(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MiuixTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(50))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        tabs.forEachIndexed { index, title ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) MiuixTheme.colorScheme.primary else Color.Transparent
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    color = if (active) Color.White else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(72.dp)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PermRow(label: String, text: String, level: PermissionChecks.Level, onClick: () -> Unit) {
    val color = when (level) {
        PermissionChecks.Level.OK -> OkColor
        PermissionChecks.Level.WARN -> WarnColor
        PermissionChecks.Level.BAD -> ErrColor
        PermissionChecks.Level.NA -> GrayColor
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 14.sp, modifier = Modifier.width(96.dp))
        Box(
            Modifier
                .size(7.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "›",
            fontSize = 18.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

@Composable
private fun StatusLine(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 14.sp, modifier = Modifier.width(76.dp))
        Box(
            Modifier
                .size(7.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            color = color,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun GuideStep(title: String, body: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(3.dp))
        Text(
            text = body,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

private fun openAppDetails(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
    }
}

private fun requestIgnoreBatteryOptimization(ctx: Context) {
    try {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
            Toast.makeText(ctx, "已忽略电池优化", Toast.LENGTH_SHORT).show()
            return
        }
        ctx.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}
