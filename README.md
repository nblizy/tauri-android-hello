# tauri-android-hello

一个最小可运行的 **Tauri v2 + Android** Hello World 示例，通过 **GitHub Actions** 自动构建 Debug APK。

- 前端：纯 HTML / CSS / JS（无打包器，零额外依赖）
- 后端：Rust（提供一个 `greet` 命令，演示 JS ↔ Rust IPC）
- 移动端：Tauri v2 Android（Gradle / Kotlin 工程由 `tauri android init` 自动生成，不提交到仓库）
- CI：`.github/workflows/android.yml`，push 到 `main` 或手动触发即可产出 APK

## 功能

| 功能 | 说明 |
| --- | --- |
| 调用 Rust | 输入名字点击按钮，通过 `invoke("greet")` 调用 `src-tauri/src/lib.rs` 里的 Rust 函数 |
| 前端计数 | 纯前端交互，验证 WebView 正常 |
| 环境检测 | 页脚显示是否运行在 Android / Tauri 运行时，以及 UA |

## 目录结构

```
.
├── .github/workflows/android.yml   # GH Actions：构建 Android Debug APK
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
    └── src/
        ├── lib.rs                  # 入口 + greet 命令
        └── main.rs
```

## GitHub Actions 用法

1. 把代码推到 GitHub（`main` 分支）。
2. 打开仓库的 **Actions → Build Android APK**，push 会自动触发；也可以在页面点击 **Run workflow** 手动触发。
3. 构建完成后，在该次运行页面底部的 **Artifacts** 下载 `tauri-android-hello-debug-apk`，解压得到 `app-universal-debug.apk`。
4. 安装到手机（需允许「安装未知来源应用」）：

   ```bash
   adb install app-universal-debug.apk
   ```

Workflow 做了什么：

| 步骤 | 说明 |
| --- | --- |
| Setup Node.js 22 / Rust stable | Rust 只添加 `aarch64-linux-android` 目标，并缓存 Cargo 依赖 |
| Setup Java 17 | Tauri v2 的 Android 模板使用 AGP 9.x，需要 JDK 17+ |
| Android SDK / NDK | 复用 runner 预装的 SDK 命令行工具，安装 `platforms;android-37.0`、`build-tools;37.0.0`、`ndk;27.2.12479018`（与 Tauri 2.13 生成的模板 `compileSdk = 37` 匹配） |
| `npm ci` + `tauri android init --ci` | 在 CI 中生成 `src-tauri/gen/android` 工程 |
| 生成 debug keystore | 保证 Gradle debug 签名可用 |
| `tauri android build --apk --debug --target aarch64` | 只编 arm64 单架构，速度快；产物在 `src-tauri/gen/android/app/build/outputs/apk/` |
| `actions/upload-artifact@v4` | 上传 APK，保留 30 天 |

> Debug APK 使用 Android 默认 debug 签名，仅用于测试；上架需要配置自己的 release keystore。

## 本地开发（可选）

前置：JDK 17+、Android SDK（含 NDK 27）、Rust stable。

```bash
# 1. 安装 Rust Android 目标（或由 tauri android init 自动安装）
rustup target add aarch64-linux-android

# 2. 环境变量（按本机路径调整）
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
export NDK_HOME=$ANDROID_HOME/ndk/27.2.12479018

# 3. 安装依赖、生成 Android 工程、构建 Debug APK
npm install
npm run android:init
npm run android:build
```

也可以把 `src/` 当普通网页在浏览器里打开，此时页面会自动降级为「浏览器预览模式」。

## 常见改动

- **多架构**：修改 `package.json` 的 `android:build`，例如 `--target aarch64 armv7 x86_64`，或在 workflow 中给 `dtolnay/rust-toolchain` 补上对应 target。
- **Release 签名**：在 `src-tauri/gen/android/app/build.gradle.kts` 中配置 signingConfig（或使用 `tauri android build --aab` 配合 Google Play 签名），并用 GitHub Secrets 注入 keystore 与密码。
- **改应用名 / 包名**：编辑 `src-tauri/tauri.conf.json` 的 `productName` 与 `identifier`（后续 `init` 会重新生成 Android 工程）；`tauri.android.versionCode/versionName` 也可在配置中调整。
- **换图标**：替换 `app-icon.png` 后执行 `npx tauri icon app-icon.png`。
