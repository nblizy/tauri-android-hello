# tauri-android-hello

一个最小可运行的 **Tauri v2 + Android** Hello World 示例，通过 **GitHub Actions** 自动构建 Release APK（arm64，约 11 MB）。

- 前端：纯 HTML / CSS / JS（无打包器，零额外依赖）
- 后端：Rust（提供一个 `greet` 命令，演示 JS ↔ Rust IPC）
- 移动端：Tauri v2 Android（Gradle / Kotlin 工程由 `tauri android init` 自动生成，不提交到仓库）
- CI：`.github/workflows/android.yml`，push 到 `main` 或手动触发即可产出 APK

## 功能

| 功能 | 说明 |
| --- | --- |
| 调用 Rust | 输入名字点击按钮，通过 `invoke("greet")` 调用 `src-tauri/src/lib.rs` 里的 Rust 函数 |
| 前端计数 | 纯前端交互，验证 WebView 正常 |
| 环境检测 | 页脚显示是否运行在 Android / Tauri 运行时 |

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
    └── src/
        ├── lib.rs                  # 入口 + greet 命令
        └── main.rs
```

## 为什么 APK 很小（对比 Debug 包）

| 构建类型 | 体积（arm64） | 原因 |
| --- | --- | --- |
| Debug | ~132 MB | Rust 未优化编译，且完整保留调试符号；`libtauri_android_hello_lib.so` 单个文件就有 ~116 MB |
| Release | ~11 MB | 开启优化并剔除调试符号，SO 压缩到几 MB；再经 zipalign + apksigner 签名 |

## GitHub Actions 用法

1. 把代码推到 GitHub（`main` 分支）。
2. 打开仓库的 **Actions → Build Android APK**，push 会自动触发；也可以在页面点击 **Run workflow** 手动触发。
3. 构建完成后，在该次运行页面底部的 **Artifacts** 下载 `tauri-android-hello-apk`，解压得到 `app-universal-release.apk`。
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
| `npm ci` + `tauri android init --ci` | 在 CI 中生成 `src-tauri/gen/android` 工程 |
| Create signing keystore | 生成 debug keystore 供后续给 Release APK 签名 |
| `tauri android build --apk --target aarch64` | Release 构建（未优化符号已剔除），产物为 `app-universal-release-unsigned.apk` |
| zipalign + apksigner | 用 debug keystore 签名，输出可安装的 `app-universal-release.apk` |
| `actions/upload-artifact@v7` | 上传 APK，保留 30 天 |

> CI 中的 Release APK 用 debug keystore 签名，方便直接安装测试；正式分发请替换成你自己的 release keystore（见下方「常见改动」）。

## 本地开发（可选）

前置：JDK 17+、Android SDK（含 NDK 27）、Rust stable。

```bash
# 1. 安装 Rust Android 目标（或由 tauri android init 自动安装）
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

也可以用 `npx tauri android dev` 连真机/模拟器热更新调试。把 `src/` 当普通网页在浏览器里打开时，页面会自动降级为「浏览器预览模式」。

## 常见改动

- **多架构**：修改 `package.json` 的 `android:build`，例如 `--target aarch64 armv7 x86_64`，或在 workflow 中给 `dtolnay/rust-toolchain` 补上对应 target；同时调整签名步骤里的产物路径（多 ABI 时可能启用 `--split-per-abi`）。
- **正式 Release 签名**：把 keystore 存为 GitHub Secrets（如 base64 编码的 `ANDROID_KEYSTORE_BASE64`、密码、alias），在 workflow 的 `Sign release APK` 步骤改用 `secrets` 解码出的 keystore 即可。
- **AAB（上架 Google Play）**：`npx tauri android build --aab --target aarch64`。
- **改应用名 / 包名**：编辑 `src-tauri/tauri.conf.json` 的 `productName` 与 `identifier`（下次 `init` 会重新生成 Android 工程）。
- **换图标**：替换 `app-icon.png` 后执行 `npx tauri icon app-icon.png`。
