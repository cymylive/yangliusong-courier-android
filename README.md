# 杨柳送配送员 Android App

> 瓮洞镇农产品平台 · 配送员接单提醒 App v1.0.0
>
> 仓库：<https://github.com/cymylive/yangliusong-courier-android>

一个给配送员用的轻量安卓 App：**登录一次长期有效**，登录后直接使用现有 `/delivery/` 配送页；App 在后台每 20 秒检查一次新订单，**有新订单立即响铃并震动通知**，点通知直接打开配送单。

## 下载安装

到 GitHub Releases 下载最新 APK：

<https://github.com/cymylive/yangliusong-courier-android/releases/latest>

- 文件名：`YangLiuSong-Courier-v1.0.0.apk`
- 要求：Android 7.0 及以上（minSdk 24）
- 手机上打开 APK 时需允许「安装未知来源应用」
- 首次登录请**允许通知权限**；为了锁屏后仍能收提醒，请在系统设置中允许本应用「自启动」、关闭「电池优化 / 省电限制」

## 功能

| 功能 | 说明 |
|---|---|
| 持久登录 | 登录一次后，令牌保存在 App 私有存储（不保存口令）；配送员会话默认 **30 天**有效，App 在线时每 12 小时自动续期，正常使用无需反复输入手机号和口令 |
| 后台盯单 | 登录后启动前台服务（状态栏常驻「杨柳送配送 · 正在为您盯单」），每 **20 秒**请求一次 `/api/deliveries` |
| 新订单提醒 | 发现新的待配送/配送中订单时立即发通知：高优先级、默认提示音 + 震动（`0,400,200,400` 毫秒），通知内显示买家、件数、金额、货到应收；点击通知打开配送单 |
| 配送功能复用 | 登录后 WebView 打开现有配送员页面：待处理 / 历史配送 / 订单金额 / 开始配送 / 确认送达 / 退出登录 |
| 原生登录页 | 配送员手机号 + 口令登录；服务器地址默认 `http://132.232.154.44`，可在登录页修改，默认服务器地址与上次手机号会记住 |
| 重启自动恢复 | 手机重启或 App 覆盖安装后，如仍处于登录状态，会自动恢复后台盯单 |
| 安全退出 | 在配送页点「退出」会同时清除 App 本地令牌、停止后台盯单并回到原生登录页；管理员重置口令或停用账号后旧令牌立即失效 |

## 通知机制说明

这台 App 没有使用微信/厂商推送通道，而是通过**前台服务轮询**实现：

1. 登录成功后启动前台服务（Android 8+ 会显示一条常驻通知，这是系统要求，不会发出提示音）；
2. 首次轮询只记录当前已有订单，不会突然响一堆通知；
3. 之后每次轮询发现新的订单 ID（之前没见过的）就立即发通知；
4. 订单完成后会从轮询列表消失，记录随之清除；同一订单不会重复提醒；
5. 如果手机手动「强行停止」App、关闭通知权限、或系统彻底清理后台，提醒会暂停，重新打开 App 即可恢复。

**建议在配送员手机上：**

- 系统设置 → 应用 → 杨柳送配送员 → 通知：允许通知，开启声音与震动
- 电池：设为「不受限制 / 不优化」
- 自启动：允许（小米、华为、荣耀、OPPO、vivo 等尤其重要）
- 最近任务列表里可给 App 加锁，防止一键清理把后台清掉

## 服务器要求

App 依赖以下后端能力（已经包含在杨柳送主项目的 `server/app.py` 中，并已部署到 `http://132.232.154.44`）：

| 接口 | 说明 |
|---|---|
| `POST /api/courier/login` | 登录，返回 `token`、`expires_hours`（配送员会话默认 720 小时 = 30 天） |
| `GET /api/deliveries` | 当前指派给该配送员的待处理订单（待配送 / 配送中），需要 `X-Yls-Token` |
| `POST /api/courier/refresh` | 用有效令牌换取新的 30 天令牌，供 App 每 12 小时自动续期 |
| `GET /api/courier/refresh` 之外的 `401` 处理 | 口令被重置、账号被停用、令牌过期时 App 停止轮询并提示重新登录 |

配送员会话默认有效期 30 天，可通过服务器环境变量 `YLS_COURIER_SESSION_DAYS` 调整（例如 `YLS_COURIER_SESSION_DAYS=60`）；管理员与供货商端的会话仍保持 24 小时不变。

> 上线新服务器时，请记得同时部署带「配送员长会话 + 令牌续期 + 配送页安卓桥接（`YlsAndroid`）」的 `server/app.py` 与 `delivery/index.html`，否则 App 无法自动登录或续期。

## 自行编译

本仓库使用 **纯 Java + Android 框架 API**，无第三方库依赖，构建简单。

需要：JDK 17、Android SDK（Platform 34 / Build-Tools 34）、Gradle 8.7（或直接用 GitHub Actions）。

```bash
# 在仓库根目录
gradle assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

GitHub Actions 工作流位于 `.github/workflows/build-apk.yml`：推送到 `main` 或手动运行后会自动编译 `assembleRelease`，上传产物并创建/更新 `v1.0.0` Release（APK + `SHA256SUMS.txt`）。

## 版本与签名

- 版本：`1.0.0`（versionCode 1），包名 `com.yangliusong.courier`
- 签名：`keystore/yls-courier.p12` 是**试点分发的自签名密钥**（密码写在 `app/build.gradle` 中，公开可见），目的是保证后续版本可以覆盖安装升级（不会因每次 CI 重新生成 debug 密钥而变化）。
- 正式上架应用商店或对签名安全有要求时：请替换为您自己保管的正式签名密钥，并把密钥放入私有仓库或 GitHub Actions Secrets，不要放在公开仓库。
- App 当前允许 HTTP 明文访问（因为服务器目前是 `http://132.232.154.44`）。以后启用正式域名 + HTTPS 后，可在登录页把服务器地址改成 `https://你的域名`，App 无需重新编译。

## 安全提示

- 登录令牌保存在 App 私有的 SharedPreferences 中，不保存明文口令；退出登录会清除令牌。
- 当前使用 HTTP + IP，传输链路未加密；正式运营建议尽快配置域名 + HTTPS。
- 请勿把 GitHub 个人访问令牌、服务器密码、SSH 私钥等写入本仓库或任何提交记录。
- 本仓库为公开仓库，仅包含 App 源代码与试点签名密钥，不含任何服务器密钥、数据库或用户数据。

## 目录结构

```
.
├── .github/workflows/build-apk.yml   # GitHub Actions：编译 + 发布 APK
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/yangliusong/courier/
│       │   ├── MainActivity.java     # 原生登录页 + WebView + JS 桥接
│       │   ├── PollService.java      # 后台每 20 秒轮询 + 自动续期
│       │   ├── Notifier.java         # 通知渠道 / 新订单响铃震动 / 常驻通知
│       │   ├── ApiClient.java        # HttpURLConnection 极简客户端
│       │   ├── AppConfig.java        # 本地登录态与配置
│       │   └── BootReceiver.java     # 重启后恢复盯单
│       └── res/                      # 图标、通知图标、主题、应用名
├── keystore/yls-courier.p12          # 试点签名证书
├── build.gradle
├── settings.gradle
├── gradle.properties
└── README.md
```

## 与主项目的关系

主项目「杨柳送」的源代码归档（`杨柳送-源代码-*.zip`）与本仓库的 App 工程相互独立：

- 本仓库 = 配送员安卓 App；
- 主项目 = 后端 + 管理后台 + H5 + 配送员网页 + 供货商端 + 小程序。

配送员页面 `delivery/index.html` 中新增了 `window.YlsAndroid` 原生桥接兼容代码：在普通浏览器中没有该对象，仍然使用 localStorage 登录；在 App WebView 中则通过 `YlsAndroid.getToken()` 获取令牌，退出和 401 失效会通知原生端处理。
