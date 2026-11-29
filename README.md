# DeepSeek 余额查询

一个轻量的 Android 小工具，用来查询 DeepSeek 账户的 API 余额（赠送额度 / 充值额度），并支持桌面小组件实时刷新，省去每次打开网页后台的麻烦。

## 功能特性

- **查询 API 余额**：实时获取账户总余额、赠送余额、充值余额（支持多币种，默认 CNY）。
- **用量明细**：每日用量柱状图（近 7/30 天、本月、上月、自定义范围），以及按模型 / 按 API Key 拆解与概览（累计消费、请求次数、Tokens）。
- **网页一键登录**：设置页内置 WebView，登录 DeepSeek 网页端后自动抓取令牌，免去手动复制；令牌过期后主界面会主动提示，可直接一键重新登录。
- **检查更新**：设置页「关于」一键检查 GitHub 最新版本，发现新版本可直接下载安装。
- **桌面小组件**：一键添加到桌面，后台定时刷新，显示余额 + 总 Tokens + 最新 UTC+0 日 Tokens。
- **余额预警**：设置阈值，余额低于设定值时给出提醒。
- **液态玻璃 UI**：全新液态玻璃设计 —— 底部导航栏胶囊滑块（阻尼拖拽 / 磁吸档位 / 按压果冻）、全 App 玻璃卡片、多彩环境光斑（或自定义图片）背景下折射呈现。
- **导航栏玻璃效果可调**：设置页可实时调节边缘扭曲（带宽/强度）、背景模糊、玻璃底色、胶囊磨砂、按住外移、边缘模糊、彩虹色散，以及切换粘滞/量化/震动等手感参数。
- **亮度自适应可调**：玻璃按背景明暗/杂乱度自动调整提亮、模糊与文字深浅，实验页提供「提亮强度」「基础模糊」「模糊自适应强度」「提亮起效亮度」「文字反转点」「文字描边粗细」等滑块实时调节；关闭自适应时文字颜色可选「跟随系统 / 深色字 / 浅色字」；全站文字统一黑白两色并带反色实心描边（深字配浅边、浅字配深边），改善深色壁纸局部压字可读性。
- **流畅体验**：锁定 120Hz 高刷新率，页面切换与滚动均做了性能优化（冷启动、滑动、动画全场景稳定不卡顿）；冷启动首帧即渲染余额与用量卡片框架，余额优先显示上次查询的缓存值，数据到达后原地更新，不会等接口返回才"蹦出"整块卡片。
- **本地配置**：API Key 与网页令牌仅保存在本机，不依赖任何云端账户。

## 界面展示

| 主界面 | 设置页 | 桌面小组件 |
|:---:|:---:|:---:|
| ![主界面](screenshots/main_screen.jpg) | ![设置页](screenshots/settings_screen.jpg) | ![桌面小组件](screenshots/widget.jpg) |

## 应用图标

<img src="screenshots/app_icon.png" width="128" alt="应用图标">

## 使用方法

1. （可选，推荐）在 [platform.deepseek.com/api_keys](https://platform.deepseek.com/api_keys) 获取你的 API Key——余额走官方接口，网页令牌过期后小组件仍能刷新。
2. 打开 App，在「设置」页填入 API Key，或点「网页一键登录」（不填 Key 时余额通过网页令牌查询）。
3. 返回主界面即可查看余额；如需桌面小组件，长按桌面空白处添加即可。

## 隐私与安全

本项目的设计目标是「**数据完全本地可控**」：

- **API Key / 网页令牌只存本地**：保存在 App 私有目录（加密的 `SharedPreferences`，密钥在 Android Keystore，仅本应用可读），不会上传到任何第三方服务器。
- **网络请求仅发往 DeepSeek 官方**：余额走官方接口 `https://api.deepseek.com/user/balance`（API Key 鉴权）；用量数据走官方网页接口 `platform.deepseek.com`（网页令牌鉴权）。项目内**没有任何**统计、崩溃上报或广告 SDK（无 Firebase / 友盟 / Bugly 等）。
- **可自行验证**：用抓包工具（如 HttpCanary、Charles）查看 App 流量，只会看到发往 `api.deepseek.com` 与 `platform.deepseek.com` 的请求，不会看到其他域名。

> 说明：API Key 与网页令牌通过 `EncryptedSharedPreferences` 加密存储（密钥保存在 Android Keystore），并已关闭应用备份（`allowBackup=false` + `dataExtractionRules`），不会随云备份或设备迁移导出。旧版本的明文数据会在首次启动时自动迁移到加密文件。设备已 root 时仍存在被读取的理论风险，建议为本 App 单独创建一把 API Key，泄露时直接吊销即可。

## 构建

环境要求：

- Android Studio（或 JDK 21+）
- `compileSdk = 37`，`minSdk = 26`
- Kotlin 2.3.21 / AGP 9.4.0 / Gradle 9.6.0

构建 Release 包：

```bash
./gradlew assembleRelease
# 产物位于 app/build/outputs/apk/release/app-release.apk
```

> 默认使用 debug 签名以便本地安装测试；正式分发请自行配置签名。

## 开源

本仓库包含完整的项目源码。任何人都可以审阅 `app/src/main/java/com/deepseek/balance/network/ApiClient.kt`（网络请求）与 `MainActivity.kt` / `WidgetRefresh.kt`（存储逻辑），确认没有任何数据上传行为。

本项目以 [MIT 许可证](LICENSE) 开源，欢迎自由使用、修改与分发。
