<div align="center">

<img src="assets/images/app_icon.png" width="88" height="88" alt="元宝助手 Logo" />

# 元宝助手 · YuanBao DailyHelper

基于 Android 原生无障碍服务的腾讯元宝每日积分与自动兑换助手 · 纯净开源 · 本地运行

<p align="center" style="display: flex; justify-content: center; align-items: center; gap: 6px; flex-wrap: wrap;">
  <a href="https://github.com/nowaytower/YuanBao-DailyHelper/releases/latest"><img src="https://img.shields.io/badge/Version-v1.0.72-3B82F6?style=flat-square" height="20" alt="Version" style="display: inline-block; vertical-align: middle;" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-22C55E?style=flat-square" height="20" alt="License: MIT" style="display: inline-block; vertical-align: middle;" /></a>
  <a href="https://linux.do/"><img src="https://img.shields.io/badge/Community-LINUX%20DO-06B6D4?style=flat-square" height="20" alt="LINUX DO" style="display: inline-block; vertical-align: middle;" /></a>
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-A78BFA?style=flat-square" height="20" alt="Platform" style="display: inline-block; vertical-align: middle;" />
  <img src="https://img.shields.io/badge/Target-腾讯元宝%202.98.0-06B6D4?style=flat-square" height="20" alt="Target App" style="display: inline-block; vertical-align: middle;" />
  <img src="https://img.shields.io/badge/Build-Native%20Java%20·%20Zero%20SDK-F59E0B?style=flat-square" height="20" alt="Native Java" style="display: inline-block; vertical-align: middle;" />
</p>

[下载最新版本](https://github.com/nowaytower/YuanBao-DailyHelper/releases/latest) · [界面展示](#界面展示) · [快速上手](#快速上手) · [本地构建](#本地从源码构建)

</div>

---

## 界面展示

> 采用 **Frutiger Aero** 磨砂玻璃与机械拟物开关设计，零第三方臃肿依赖，点击卡片即可原地弹性展开。

| 主页 · 4 卡磁悬浮仪表盘 | 积分兑换 · 38 款商品独立配置 |
| :---: | :---: |
| <img src="assets/images/01-home.jpg" width="260" alt="主页仪表盘" /> | <img src="assets/images/02-redeem.png" width="260" alt="积分兑换配置" /> |

| 我的 · 微信 / QQ 双号管理 | 系统与定时 · 权限自检与更新 |
| :---: | :---: |
| <img src="assets/images/03-mine.png" width="260" alt="双号管理" /> | <img src="assets/images/04-permissions.png" width="260" alt="系统权限与更新" /> |

---

## 核心功能

- **一键跑完 7 大每日积分任务**
  - 自动完成 **每日提问、同款模版、趣味问答、体验功能、写作主题、拍题案例、P 图模板**，实时识别已完成与未上架项，不重复白跑。
  - 自动关闭积分奖励弹窗与引导提示；内置动效/视频模版安检与忽略名单，遇到会卡死的视频模版自动跳过换卡。
- **积分商城自动兑换（低价优先 · 稳健策略）**
  - 内置 **38 款兑换商品**（8 大应用分类 + 实时搜索 + 多选勾选），任务完成后自动读取最新积分余额并按**低价优先**自动兑换与使用。
  - 自动识别「今日已达上限」「补货中」；遇到首次需手动绑定账号的奖品时自动退回并弹窗提醒。
- **微信 / QQ 双号独立管理与安全切号**
  - 支持 **0 → 1 → 2** 账号槽位渐进管理，微信与 QQ 各自拥有独立的积分记录、任务统计与兑换清单，互不串号。
  - 切号时支持元宝协议、全屏/半屏登录页与外部授权识别，身份核验通过后才会继续执行下一账号任务，切号中断或取消时安全保留现场。
- **元宝分身应用（元宝2、元宝3…）顺序运行**
  - 自动识别桌面上的元宝分身应用（名称形如「元宝2」「元宝3」… 的克隆包），在「我的 → 元宝分身应用」逐个开关。
  - 开启后每次运行按 **元宝 → 元宝2 → 元宝3 …** 顺序依次完成各自账号的每日任务，进度/积分按分身分开记录，互不串号；报告里一人一行汇总。
  - 分身运行使用独立的「c:<包名>」状态键，不占用主元宝的微信/QQ 双号槽位，也不会清空主账号进度；分身内不执行双号切换与自动兑换，只跑任务。
  - 只扫描本机当前用户空间里可被无障碍服务访问的包；系统「应用双开/应用分身」若把分身隔离在另一个 Android 用户空间，则无法被本助手看到。
- **每日定时唤醒与贴边实时日志**
  - 支持设定每日定时自动运行；任务期间在屏幕右侧边缘以极窄小耳朵悬浮显示，轻点即可查看实时日志或一键终止。
  - 运行记录自动按次归档，支持一键复制最近一次或近 7 天全部记录，遇到适配问题可快速反馈。
- **纯净原生 · 隐私全留本机**
  - 纯 Android 原生 Java 编写，无广告、无遥测、无第三方统计 SDK。
  - **所有账号状态与偏好配置仅保存在本机**，不上传任何服务器；内置 GitHub Releases 静默检查更新。

---

## 快速上手

1. 前往 [Releases](https://github.com/nowaytower/YuanBao-DailyHelper/releases/latest) 下载最新的 `YuanBao-DailyHelper_v*.apk` 并安装（支持 **Android 8.0+**）。
2. 打开「元宝助手」，点击主页 **「系统权限」** 卡片，按需开启权限：

| 权限 | 是否必选 | 用途说明 |
| :--- | :---: | :--- |
| **无障碍服务** | 必选 | 读取腾讯元宝界面节点并模拟点击执行任务 |
| **后台省电白名单** | 推荐 | 防止系统在后台杀掉定时任务与运行服务 |
| **悬浮窗权限** | 可选 | 显示贴边实时日志小耳朵与切号授权提醒 |

3. 返回 **「主页」**，按需勾选要兑换的商品或开启定时，点击顶部 **「运行」** 即可自动开始。
4. 装了元宝分身（元宝2、元宝3…）的机型：进入 **「我的」** 页面底部的 **「元宝分身应用」** 卡片，打开要一起跑的分身开关即可，之后每次运行都会按顺序连跑。

---

## 本地从源码构建

本项目无需 Gradle 或 Android Studio，采用纯 Python + 官方 Android SDK 命令行工具构建，只需本机安装 **JDK 17+**、**Python 3.9+** 与 **Android SDK**：

```bash
# 构建调试版 APK（允许 adb run-as 调试）
python build.py

# 构建正式发布版 APK（自动关闭 debuggable，使用本机 release.keystore 签名）
python build.py --release

# 运行全量离线单元测试（653 项逻辑断言与快照回放检查）
python test.py
```

> **签名提示**：`release.keystore` 仅保存在本地且已加入 `.gitignore`，请妥善备份自己的私钥文件，确保后续版本可无缝覆盖升级。

---

## 鸣谢

- 感谢 [LINUX DO](https://linux.do/) 社区的支持与交流。

---

## 开源协议与免责声明

- 本项目基于 [MIT License](LICENSE) 开源，内嵌开源字体 `Noto Sans SC` 遵循 SIL Open Font License 1.1。
- 如在特定机型或元宝新版本上遇到界面适配问题，欢迎附带「运行记录 → 一键复制」日志提交 Issue 或 PR。
- 本项目仅供个人学习 Android 无障碍服务与 UI 自动化技术之用，请遵守目标应用的用户协议与活动规则，因使用本项目产生的任何风险由使用者自行承担。
- **账号风控提示**：本项目原理接近基于 Android 无障碍服务的定时连点器，通过模拟常规点击与输入执行日常任务。目前作者自用账号尚未触发异常或封禁，但是否会引起平台风控、限制领奖或封号的概率未知，请各位自行评估风险、酌情使用。



