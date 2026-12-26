# 蜜蜂截屏助手 BeeCountPlus

**第三方 Android 小工具：敲两下手机背面，自动截屏并分享给蜜蜂记账识别。**

> **非蜜蜂记账官方出品。** 本应用与蜜蜂记账（BeeCount）官方无隶属或合作关系，不修改蜜蜂记账的数据，只通过系统分享入口把截图交给 `com.svjiu.beecount`。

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

- **没有 `INTERNET` 权限**，不联网、不上传截图或任何数据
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
- **LedgerBoost**：[通用版](https://github.com/mohanli1/LedgerBoost)，支持 Like记账快捷指令、截屏分享、自定义目标包名

只用蜜蜂记账的话装 BeeCountPlus 即可；需要多记账 App 或 Like记账，用 LedgerBoost。

## 下载

- GitHub Releases：https://github.com/mohanli1/BeeCountPlus/releases
- Gitee 镜像：https://gitee.com/mohanli1/bee-count-plus
- Gitee Releases：https://gitee.com/mohanli1/bee-count-plus/releases

当前版本：`v1.0.1`  
APK SHA-256：`620584eab15756f1f63f1c9eef1986b653484366c69103d5e54a5c37de8ab0e5`

## 更新方式

- **直接在 App 里更新**：打开「关于」页 → 点「GitHub 下载」或「Gitee 下载」→ 在系统浏览器打开 Releases 页面，下载最新 APK 覆盖安装
- **手动更新**：到上方的 Releases 页面下载新版 APK 覆盖安装（同一签名，不需要卸载旧版）
- 本应用不申请 `INTERNET` 权限，因此**不在 App 内联网检查更新**

## 更新日志

### v1.0.1 (2)

- 新增「关于」页：
  - 版本号、MIT 协议、无网络权限说明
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
apksigner verify --print-certs BeeCountPlus-v1.0.1-release.apk
sha256sum BeeCountPlus-v1.0.1-release.apk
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
