# LightVela 安卓客户端（非官方）

> **非官方个人客户端**。本 App 仅用 Android WebView 包装 LightVela 官方网页控制台（[lightvela.com](https://lightvela.com/) / [lightvela.ai](https://lightvela.ai/)），与腾讯及 LightVela 官方无关；不调用任何未公开接口，不经手、不存储任何账号密码或验证码，不内置任何 Token / API Key。仅供侧载自用，不上架应用商店。

- 包名：`com.duobee.lightvela`，显示名 `LightVela`
- Kotlin + Android WebView，单主 Activity（另有启动页、设置页），无重型框架
- minSdk 26 / targetSdk 35 / compileSdk 35

## 功能清单

| 模块 | 说明 | 代码 |
| --- | --- | --- |
| 主 WebView | 默认直达聊天页 `https://lightvela.com/agents/chat/`（未登录由站点自己跳登录）；JS / DOM Storage / Cookie / 第三方 Cookie 开启，Cookie 在页面加载完成与 App 切后台时 `flush()` 持久化；默认移动端 UA；顶部细进度条；主框架加载失败显示错误码 + 重试 | `MainActivity.kt` |
| 桌面版 UA | 设置页 / 更多菜单开关，切换后 reload（只替换 UA，页面是否切换为桌面布局取决于站点） | `UserAgents.kt` |
| 返回键 | WebView 可后退 → 后退；否则 2 秒内再按一次退出（首次提示“再按一次退出”） | `BackPolicy.kt` |
| 下拉刷新 | `SwipeRefreshLayout`；页面内部滚动容器未在顶部时不触发 | `MainActivity.kt` / `WebBridge.kt` |
| 长按 | 不拦截，走 WebView 系统默认菜单 | — |
| 登录兼容 | `weixin://`、`mqqapi://`、`intent://` 等外部 scheme 尝试拉起对应 App，失败 toast（`intent://` 优先用 `browser_fallback_url`），不会出现 ERR_UNKNOWN_URL_SCHEME 白屏；App 内无任何账号密码输入框 | `UrlPolicy.kt` / `ExternalLauncher.kt` |
| 上传 | `onShowFileChooser`，按 `accept` 过滤 MIME，支持多选 | `MainActivity.kt` |
| 下载 | http(s) 走系统 `DownloadManager`（带 Cookie/UA，文件名取 Content-Disposition / URL 猜测，完成后系统通知）；`blob:` / `data:` 由 App 写入系统“下载”目录并发通知 | `Downloads.kt` / `FileNames.kt` |
| 外链 | 见下方“URL 规则” | `UrlPolicy.kt` |
| 新窗口 | `onCreateWindow`：普通（GET）新窗口捕获 URL 后按 URL 规则在主 WebView 加载 / 跳浏览器 / 拉起 App；POST 表单新窗口由弹窗 WebView 盖在主页面上承载（保留请求体），返回键关闭 | `MainActivity.kt` |
| 启动页 | 纯色 + 应用名 + “非官方个人客户端”，600 ms，无广告 | `SplashActivity.kt` |
| 工具栏 | 底部可隐藏：后退、前进、刷新、首页（回对话页，选「官网首页」时回官网）、快捷导航、更多（在浏览器打开、清除缓存、桌面版、隐藏工具栏、设置）；隐藏后右下角小按钮恢复 | `activity_main.xml` |
| 快捷导航 | 工具栏网格按钮：对话 / 定时任务 / 技能 / 通道 / 应用连接器 / 探索·人设，跳转时沿用当前 LightVela 页面 URL 里的 `bot` 参数（有才带，不写死）；Bot 切换仍用网页自带竖栏 | `QuickNav.kt` |
| 语音 / 麦克风 | `onPermissionRequest`：仅 lightvela.com / lightvela.ai 页面的麦克风（及摄像头）请求；已有安卓权限直接 grant，没有则首次用到时才弹系统权限框，拒绝则 deny 并 toast；`mediaPlaybackRequiresUserGesture=false` 保证 Bot 语音能自动播放。摄像头权限只在网页请求视频时申请 | `MediaPermissions.kt` / `MainActivity.kt` |
| 深色模式 | 壳跟随系统 DayNight；不对网页强制反色，以页面自身样式为准 | `themes.xml` |
| 横竖屏 | `configChanges` 处理旋转不重建；其他重建场景 `saveState/restoreState` | `AndroidManifest.xml` |
| 设置页 | 站点国内版 / 国际版（返回主页即生效）、启动页（聊天页默认 / 官网首页 / 上次退出时的页面，下次启动生效）、桌面版 UA、清除 Cookie（提示需重新登录）、清除缓存、版本号与非官方声明 | `SettingsActivity.kt` |

启动图标使用 LightVela 官方图标，素材取自 `https://lightvela.com/lightvela-icon.svg`（矢量，画板 184×184），按 adaptive icon 拆成前景 / 背景两层，各密度 PNG 由该 SVG 渲染得到；主题图标的单色层取自同一 SVG 的轮廓路径。图标版权归 LightVela 官方所有，本 App 仍是非官方客户端。壳内图标为统一规格的线性图标（24dp 画板、2dp 线宽、圆头圆角），路径取自 Lucide（ISC License）。

### URL 规则（`UrlPolicy`）

1. **留在 WebView**：`http(s)` 且主机为以下域名本身或其子域：`lightvela.com`、`lightvela.ai`、`qq.com`、`tencent.com`、`tencentcloud.com`、`qcloud.com`、`myqcloud.com`、`tenpay.com`、`wechat.com`。主机按精确 / 子域匹配，`lightvela.com.evil.com` 之类仿冒域名不算。
2. **系统浏览器打开**：其余 `http(s)` 主框架导航（文档、第三方站点等）。iframe 内的子框架导航不拦截。任何页面也可通过“更多 → 在浏览器打开”手动跳转。
3. **拉起外部 App**：`intent://` 及 `weixin://`、`mqqapi://`、`alipays://`、`tel:`、`mailto:` 等非 Web scheme；失败 toast 提示。
4. **WebView 自行处理**：`about:`、`data:`、`blob:`、`javascript:`。
5. **阻止**：`file:`、`content:`、`chrome:`、`view-source:` 等本地 scheme 及无法解析的 URL。

## 应用内更新

- **数据源**：只读本仓库的 `https://api.github.com/repos/LiuDuobee/lightvela-android/releases/latest`，不带任何 Token。
- **检查时机**：冷启动自动查一次，距上次成功检查不足 6 小时不查；设置页「检查更新」可手动查。自动检查失败不提示，手动检查失败有提示。
- **版本比较**：`tag_name` 去掉 `v` 后按语义版本比较；解析不了的 tag、draft、prerelease 一律不当作新版。
- **安装包**：只认名为 `app-release.apk` 的资产，且地址必须是本仓库的 `https://github.com/LiuDuobee/lightvela-android/releases/download/...`。下载过程中的每一次跳转都必须是 https 的 `github.com`、`api.github.com` 或 `*.githubusercontent.com`。
- **下载**：只有点了「立即更新」才下载，带进度、可取消，文件放在 App 缓存目录。
- **校验**：大小必须等于资产 `size`；Release 说明里写了 `SHA-256`（或 API 返回了资产 `digest`）就校验哈希；包名必须是 `com.duobee.lightvela`。任何一项不过就删文件并提示。
- **安装**：通过 `FileProvider` 把文件交给系统安装器，由用户在系统确认页点安装。没开「允许安装未知应用」时，到这一步才引导去系统设置。
- **以后再说**：同一版本不再自动弹框，手动检查仍会提示。

发版时在 Release 说明里保留一行 `SHA-256` 加 64 位十六进制值（之前的 Release 表格格式即可），App 就会校验哈希；「证书 SHA-256」那一行不会被当成安装包哈希。

## 构建

需要 JDK 17+、Android SDK（platform 35、build-tools）。在 `local.properties` 写 `sdk.dir=...` 或设置 `ANDROID_HOME`。

```bash
./gradlew testDebugUnitTest   # 单元测试（URL 规则 / UA / 返回键 / 文件名）
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

`settings.gradle.kts` 优先使用阿里云 Maven 镜像，Gradle wrapper 使用华为云镜像，便于国内网络构建。

### release 签名

仓库**不包含任何正式签名密钥**。提供以下环境变量时 release 使用正式签名：

```bash
export LIGHTVELA_KEYSTORE=/path/to/release.jks
export LIGHTVELA_KEYSTORE_PASSWORD=...
export LIGHTVELA_KEY_ALIAS=...
export LIGHTVELA_KEY_PASSWORD=...
./gradlew assembleRelease
```

**未提供时 release APK 回退使用本机 debug 签名**（`~/.android/debug.keystore`），仅适合自用侧载。不同机器的 debug 签名不同，换签名后覆盖安装会失败，需先卸载（会清掉登录态）。

## 已知限制

- 扫码 / 一键登录需要手机已安装微信或 QQ；未安装时只会 toast 提示，可改用官方页面提供的其他登录方式（如另一台设备扫码）。
- 部分支付、授权页若跳到上述域名以外的站点，会按规则交给系统浏览器打开，在浏览器内完成的登录不会同步回 App。
- 桌面版 UA 只替换 User-Agent，LightVela 页面是响应式布局，视口宽度不变时仍可能显示移动布局。
- 通过 JS 刚写入的 Cookie 在下一次 `flush()`（页面加载完成或 App 切后台）前若进程被强杀，可能丢失；正常退出 / 切后台不受影响。
- 首次 `blob:` / `data:` 下载在 Android 13+ 会请求通知权限。文件在权限框出现时就已保存；点「允许」后补发这次的完成通知，点「不允许」（或之前已拒绝）则 toast 提示“文件已保存但不会有完成通知”。http(s) 下载的完成通知由系统 DownloadManager 发出，不受此权限影响。
- 手机 UA 下官方微信登录页只提供「复制链接，前往微信打开」，没有二维码；想用另一台手机扫码登录，需先在「更多」里打开桌面版 UA，登录后再关掉。
- 手机宽度（412dp）下站点自己切到移动布局：聊天输入框显示添加附件、模型选择、语音输入、打电话给 Bot、修改 Bot 声音、发送 6 个控件，「指令」「云电脑」按钮和「打开预览面板」入口未出现（指令可在输入框输入 `/` 使用）；技能页「已安装」页签不显示数量。页面无横向溢出。
- 快捷导航只沿用当前 URL 已有的 `bot` 参数；站点直接打开 `/agents/chat/` 时 URL 不带 bot（用默认 Bot），此时快捷入口也不带。
- 网页桌面端是三列布局（Bot 竖栏 + 导航栏 + 聊天列），壳不注入 CSS/JS 改站点布局，手机窄屏下的排版、右侧预览面板（桌面约 615px 宽）与代码块/长链接表现以站点自身响应式为准；页面缩放保持站点默认（宽视口 + 双指缩放）。
- 国际版 lightvela.ai 的聊天页等路径假定与国内版相同（`/agents/chat/` 等），未用国际版账号核实。
- POST 表单打开的新窗口（`target=_blank` 表单、`window.open` 后提交表单，常见于第三方授权 / 支付回传）由一个临时弹窗 WebView 承载以保住请求体。这个弹窗页不走外链规则（POST 无法转交系统浏览器），没有下拉刷新、进度条和错误页，不处理文件选择和麦克风请求（`blob:` / `data:` 下载可用，`blob:` 仅限 LightVela 域名页面）；工具栏按钮仍作用于主页面，返回键或主页面发生跳转时弹窗关闭。弹窗里之后的普通链接 / 302 跳转回到主 WebView。LightVela 自身登录流程未观察到此类 POST 弹窗，仅用测试表单验证。
- 表单 POST 的响应如果是附件下载（无论在主页面还是弹窗），WebView 只把 URL 交给下载回调，系统 DownloadManager 只能用 GET 重新请求，不带表单字段；只接受 POST 的下载接口因此下不到文件。这是 Android WebView `DownloadListener` 的限制，壳拿不到请求体也拿不到响应内容。壳会在 `shouldInterceptRequest` 里记下主框架请求的方法，下载地址是 POST 出来的就弹框说明，由用户选择取消或「仍用 GET 下载」，不再悄悄改成 GET。POST 后 302/303 跳到下载地址（包括跳回同一地址）时，`shouldOverrideUrlLoading` 会把跳转后的 GET 记下来，按普通下载处理，不弹框。
- 「上次退出时的页面」在 App 切后台 / 退出时记录； lightvela.com / lightvela.ai 页面，存于本机 SharedPreferences，清除应用数据即清空。
- 网页内容、登录方式与可用性完全取决于 LightVela 官方网站，官方改版可能影响壳的个别适配（如下拉刷新的滚动检测）。
- **应用内更新要求仓库公开**：仓库是 private 时，不带 Token 的 `releases/latest` 请求返回 404，App 查不到更新（自动检查静默，手动检查提示失败）。App 不内置 Token。
- **GitHub 匿名 API 限流**：未登录每 IP 每小时 60 次。共享出口网络下额度可能被别人用光，此时检查更新会失败（返回 403），过一会再试即可。
- **应用内更新依赖签名一致**：release 包目前是 debug 签名，新旧包必须用同一个 debug keystore 构建，否则系统安装器会拒绝覆盖安装。
