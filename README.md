# 电池信息（Battery Info）

一个用 **Tauri v2 + Android** 写的电池信息查看应用，通过 **GitHub Actions** 自动构建 Release APK（arm64，约 11 MB）。页面里的实时数据由本地 Kotlin 插件直接调用 Android `BatteryManager` 获取。

- 前端：纯 HTML / CSS / JS（无打包器，零额外依赖）
- 后端：Rust 命令 `get_battery_info`，桥接本地插件 `src-tauri/plugins/tauri-plugin-battery-info`
- 移动端：Gradle / Kotlin 工程由 `tauri android init` 自动生成，不提交到仓库
- CI：`.github/workflows/android.yml`，push 到 `main` 或手动触发即可产出 APK

## 页面展示

| 区块 | 内容 |
| --- | --- |
| 电量环 | 剩余电量、充电/放电状态、估算功率（电流 × 电压） |
| 实时参数 | 电池温度、电压、瞬时电流、最大/平均电流 |
| 电池健康 | 健康状态枚举、健康度百分比（Android 16+ 且厂商上报）、充电循环次数（Android 14+ 且厂商上报） |
| 详细信息 | 电量计剩余电荷、剩余能量、平均电流、预计充满时间、充电来源、电池技术、Android/系统版本 |
| 红米提示 | 拨号 `*#*#6485#*#*` 查看 `MF_05 / MF_06`（容量）与 `MF_02`（循环） |

> 健康度百分比、循环次数、设计容量受厂商限制：普通 App 只能读取系统上报的值，取不到时页面显示「不支持」。震动/root/Shizuku 才能读取 `sysfs` 里的完整电池数据。

## 目录结构

```
.
├── .github/workflows/android.yml   # GH Actions：构建并签名 Android Release APK
├── app-icon.png                    # 图标源图（1024×1024），用于重新生成 src-tauri/icons
├── package.json                    # 仅含 @tauri-apps/cli 与脚本
├── push-to-github.sh               # 一键创建 GitHub 仓库并推送
├── src/                            # 前端页面（frontendDist）
│   ├── index.html
│   ├── main.js
│   └── styles.css
└── src-tauri/
    ├── Cargo.toml
    ├── build.rs
    ├── tauri.conf.json
    ├── capabilities/default.json
    ├── icons/                      # 由 `tauri icon` 生成，含 Android mipmap
    ├── src/
    │   ├── lib.rs                  # 入口 + get_battery_info 命令
    │   └── main.rs
    └── plugins/tauri-plugin-battery-info/
        ├── Cargo.toml
        ├── build.rs
        ├── src/                    # Rust 侧插件，注册 Android 插件并转发调用
        └── android/                # Kotlin 插件：BatteryPlugin.getInfo
```

## 为什么 APK 很小（对比 Debug 包）

| 构建类型 | 体积（arm64） | 原因 |
| --- | --- | --- |
| Debug | ~130 MB | Rust 未优化编译，且完整保留调试符号 |
| Release | ~11 MB | 开启优化并剔除调试符号，再经 zipalign + apksigner 签名 |

## GitHub Actions 用法

1. 把代码推到 GitHub（`main` 分支）。
2. 打开仓库的 **Actions → Build Android APK**，push 会自动触发；也可以在页面点击 **Run workflow** 手动触发。
3. 构建完成后，在该次运行页面底部的 **Artifacts** 下载 `battery-info-apk`，解压得到 `app-universal-release.apk`。
4. 安装到手机（需允许「安装未知来源应用」）：

   ```bash
   adb install app-universal-release.apk
   ```

Workflow 做了什么：

| 步骤 | 说明 |
| --- | --- |
| Setup Node.js 22 / Rust stable | Rust 只添加 `aarch64-linux-android` 目标，并缓存 Cargo 依赖 |
| Setup Java 17 | Tauri v2 的 Android 模板使用 AGP 9.x，需要 JDK 17+ |
| Android SDK / NDK | 复用 runner 预装的 SDK 命令行工具，安装 `platforms;android-37.0`、`build-tools;37.0.0`、`ndk;27.2.12479018`（与 Tauri 2.13 模板的 `compileSdk = 37` 匹配） |
| Configure Maven Central mirror | 优先使用 Google 的 Maven Central 镜像，避免 GitHub 共享出口 IP 偶发 429 |
| `npm ci` + `tauri android init --ci` | 在 CI 中生成 `src-tauri/gen/android` 工程（会自动接入本地插件模块） |
| Create signing keystore | 生成 debug keystore 供后续给 Release APK 签名 |
| `tauri android build --apk --target aarch64` | Release 构建（未优化符号已剔除），产物为 `app-universal-release-unsigned.apk` |
| zipalign + apksigner | 用 debug keystore 签名，输出可安装的 `app-universal-release.apk` |
| `actions/upload-artifact@v7` | 上传 APK，保留 30 天 |

> CI 中的 Release APK 用 debug keystore 签名，方便直接安装测试；正式分发请替换成你自己的 release keystore（见下方「常见改动」）。

## 本地开发（可选）

前置：JDK 17+、Android SDK（含 NDK 27）、Rust stable。

```bash
# 1. 安装 Rust Android 目标
rustup target add aarch64-linux-android

# 2. 环境变量（按本机路径调整）
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
export NDK_HOME=$ANDROID_HOME/ndk/27.2.12479018

# 3. 安装依赖、生成 Android 工程
npm install
npm run android:init

# 4a. 构建 Debug APK（可直接安装，体积较大）
npm run android:build:debug

# 4b. 构建 Release APK（体积小，产物未签名，需自行用 apksigner 签名）
npm run android:build
```

把 `src/` 当普通网页在浏览器里打开时，页面会提示「浏览器预览模式」，不会显示真实数据。

## 常见改动

- **多架构**：修改 `package.json` 的 `android:build`，例如 `--target aarch64 armv7 x86_64`，或在 workflow 中给 `dtolnay/rust-toolchain` 补上对应 target；同时调整签名步骤里的产物路径。
- **正式 Release 签名**：把 keystore 存为 GitHub Secrets（如 base64 编码的 `ANDROID_KEYSTORE_BASE64`、密码、alias），在 workflow 的 `Sign release APK` 步骤改用 `secrets` 解码出的 keystore 即可。
- **AAB（上架 Google Play）**：`npx tauri android build --aab --target aarch64`。
- **改应用名 / 包名**：编辑 `src-tauri/tauri.conf.json` 的 `productName` 与 `identifier`（下次 `init` 会重新生成 Android 工程）。
- **换图标**：替换 `app-icon.png` 后执行 `npx tauri icon app-icon.png`。
