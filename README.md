# 蜜蜂截屏助手 BeeCountPlus

**第三方 Android 小工具：敲两下手机背面，自动截屏并分享给蜜蜂记账识别。**

> **非蜜蜂记账官方出品。** 本应用与蜜蜂记账（BeeCount）官方无隶属或合作关系，不修改蜜蜂记账的数据，只通过系统分享入口把截图交给 `com.svjiu.beecount`。

核心功能纯本地运行；仅在检查更新 / 下载安装包时访问 GitHub / Gitee Releases 联网（为此申请 `INTERNET` 权限），不上传截图或任何本机数据。

## 它解决什么问题

小米 / Redmi 等系统可以把「背部轻敲」设为「静音」，但不能直接设为「打开应用」。正常情况下，记一笔需要：

> 截屏 → 打开相册/通知栏 → 分享 → 选蜜蜂记账 → 等待识别 → 确认

使用本工具后：

> 把背部轻敲设为「静音」→ 敲两下背部 → 自动截屏并定向分享给蜜蜂记账 → 确认入账

## 工作原理

1. 系统背部轻敲触发铃声模式切换为静音（或振动）
2. 辅助服务收到系统铃声广播
3. 判断不是手动静音：最近 1.2 秒内没有按音量键，最近 0.8 秒内没有出现系统音量条/控制中心
4. 把铃声还原为原来的模式
5. 延迟一小会儿（默认 150ms，等音量条消失），调用系统 `takeScreenshot()` 截屏
6. 压缩成 JPEG，保存到应用缓存，只保留最近 3 张
7. 通过 `ACTION_SEND` 把图片定向分享给蜜蜂记账（`com.svjiu.beecount`）

平时不读取屏幕内容，也不常驻监控页面；无障碍服务只监听铃声广播、判断系统界面包名、接收截屏回调。

## 安装与配置

1. 下载 APK 并安装
2. 系统设置 → 背部轻敲 → 设为「静音」
3. 打开 BeeCountPlus，按页面引导开启：
   - 无障碍服务
   - 勿扰权限（用于还原铃声）
   - 后台弹出界面 / 电池优化 / 自启动（按机型需要）
4. 点「测试截屏并发送」，确认蜜蜂记账能收到

## 功能

- 背部轻敲（静音 / 振动兼容模式）触发自动截屏
- 防误触：过滤音量键操作、系统音量条与控制中心
- 触发后自动还原铃声
- 截屏延迟、压缩长边、JPEG 质量可调
- 截图只保留最近 3 张
- 可选 Shizuku / Root 保活（不授权也能用基础功能）
- 诊断日志：记录铃声广播、截屏、分享结果与失败原因
- 可选开机恢复无障碍服务

## 权限与隐私

- `INTERNET` 权限仅用于 App 内检查更新和下载安装包（访问 GitHub / Gitee Releases），不上传截图或任何数据
- `REQUEST_INSTALL_PACKAGES` 仅用于下载更新后调起系统安装器，需要用户授权「安装未知应用」
- 无障碍用途：
  - 接收系统铃声模式变化广播
  - 调用系统截屏接口
  - 记录音量键与系统界面窗口变化，用于防误触
  - `canRetrieveWindowContent=false`，不读取屏幕文本内容
- 截图保存在应用缓存目录，只通过系统 `FileProvider` 临时授权给蜜蜂记账读取
- 除系统分享给蜜蜂记账外，不向其他 App 发送图片

## 限制

- 需要 Android 11 及以上才能调用系统截屏接口（`minSdk 26`，截屏功能要求 API 30+）
- 密码页、支付保护页等系统安全页面无法截屏
- 仅适用于能把背部轻敲设为静音/振动的机型，主要适配小米 / Redmi HyperOS
- 识别结果取决于蜜蜂记账自身模型与网络，本工具只负责截屏与传递图片
- 与 LedgerBoost 等静音监听工具同时开启会重复触发，二选一即可
- 当前版本不包含超级岛、账单解析、写入账本等功能

## 和 LedgerBoost 的关系

- **BeeCountPlus**：蜜蜂记账专属精简版，固定分享图片给 `com.svjiu.beecount`
- **LedgerBoost**：[通用版](https://github.com/mohanli1/LedgerBoost)，支持多种记账软件、截屏分享与自定义目标包名

只用蜜蜂记账的话装 BeeCountPlus 即可；需要适配其他记账软件时用 LedgerBoost。

## 下载

- GitHub Releases：https://github.com/mohanli1/BeeCountPlus/releases
- Gitee 镜像：https://gitee.com/mohanli1/bee-count-plus
- Gitee Releases：https://gitee.com/mohanli1/bee-count-plus/releases

当前版本：`v1.0.6`  
APK SHA-256：`9c6189503e2bdf4f349b1be8940b67f1671ff19dd2dc25e592d72c2a09c8b9a1`

## 更新方式

- **App 内更新**：打开「关于」页 → 点「检查更新」→ 发现新版本后点「App 内下载」，下载完成自动调起系统安装器（首次需要允许「安装未知应用」）
- 启动 App 时也会自动检查一次更新，发现新版本才弹窗，检查失败时静默
- 也可以点「GitHub 下载 / Gitee 下载」用浏览器打开 Releases，或手动下载新版 APK 覆盖安装（同一签名）
- 检查更新只访问 Gitee / GitHub Releases，不上传任何本机数据

## 更新日志

### v1.0.6 (7)

- 修复「附带来源应用」在 MIUI / HyperOS 上取到截图预览系统包名（`miui.systemui.plugin`）的问题
  - `SYSTEM_UI_PACKAGES` 增加 `miui.systemui.plugin`
  - `isUsefulSourcePackage()` 增加兜底：包名包含 `systemui` 一律不作为来源，避免系统界面覆盖原始应用包名

### v1.0.5 (6)

- 修复 App 内更新：
  - 安装包按版本分别缓存，不再把旧版本缓存当成新版本安装
  - 已下载后新增「重新下载安装包」，可清除缓存重新下载

### v1.0.4 (5)

- 调整「附带来源应用」的说明文案，改为通用表述，不再指向特定记账软件；功能不变

### v1.0.3 (4)

- 新增「附带来源应用（默认关闭）」开关：
  - 开启后，截屏分享时附带当前前台应用包名（extra：`beecount_source_package`），供支持该字段的记账软件判断支付平台并兜底默认账户
  - 只记录窗口切换时的包名，不读取屏幕内容，不申请应用列表权限
  - 自动过滤系统界面、桌面、输入法、相册 / 文件管理器；未知包名照传，由接收端白名单决定是否使用
  - 不支持的记账软件会直接忽略该 extra，不开启时行为与之前完全一致

### v1.0.2 (3)

- 新增 App 内检查更新与下载安装：
  - 关于页「检查更新」，可 App 内下载并调起系统安装器
  - 启动时自动检查一次（失败时静默）
  - 保留「项目主页」「GitHub / Gitee 下载」入口
- 权限变化：新增 `INTERNET`（仅更新用）与 `REQUEST_INSTALL_PACKAGES`
- 清理与通用版相关的多余文案（本应用为蜜蜂记账专版）

### v1.0.1 (2)

- 新增「关于」页：
  - 版本号、MIT 协议与联网说明
  - GitHub 与 Gitee 仓库、Releases 下载、Issues、邮箱反馈链接
  - 更新方式说明
  - 致谢（XiaoMiBackTapHTTP、Miuix、Shizuku、蜜蜂记账）
  - 作者其他项目：LedgerBoost、QuickGesturePlus

### v1.0.0 (1)

- 首个公开版本

## 签名校验

v1.0.0 使用作者签名（与 QuickGesturePlus 相同证书）：

- 证书 DN：`CN=mohanli1, OU=QuickGesturePlus, O=mohanli1, L=Hangzhou, ST=Zhejiang, C=CN`
- 证书 SHA-256：`a511d458487825b9daa9185720ce8a9478fb2ec6dace61519e0f0aeb6ce2b23d`

```bash
apksigner verify --print-certs BeeCountPlus-v1.0.6-release.apk
sha256sum BeeCountPlus-v1.0.6-release.apk
```

仓库不包含签名密钥。自行构建时请在本地创建 `keystore.properties`；没有该文件时构建出的 APK 未签名。

## 构建

- Android Studio / Gradle 8.2.2、AGP 8.2.2、Kotlin 2.0.21
- compileSdk 34，minSdk 26，targetSdk 34

```bash
gradle assembleRelease
```

依赖：AndroidX Compose、Miuix、Shizuku API。

## 许可

[MIT License](LICENSE)。第三方依赖遵循各自许可，详见 `THIRD-PARTY-NOTICES.md`。
