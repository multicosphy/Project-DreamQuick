# 构建与验证

[返回首页](../README.md) · [技术设计](ARCHITECTURE.md) · [真机检查](DEVICE_CHECKS.md)

## 第一次运行

使用 JDK 17、Android SDK 36、Android SDK Build Tools 35.0.0 和本仓库的 Gradle Wrapper。以 `JAVA_HOME`、`ANDROID_HOME` 指向本机安装，或在 Android Studio 中配置 JDK 和 SDK。下文以 Windows PowerShell 为例，macOS 和 Linux 可换成 `./gradlew`。

| 目标 | 命令 | 输出 |
| --- | --- | --- |
| 轻量体验版 | `.\gradlew.bat -PphonePreview=true -PlightPreview=true :app:assembleDebug` | arm64，省去推理原生库 |
| 增强体验版 | `.\gradlew.bat -PphonePreview=true :app:assembleDebug` | arm64，含推理原生库 |
| 开发调试 | `.\gradlew.bat :app:assembleDebug` | arm64-v8a、armeabi-v7a、x86_64 |

调试 APK 在 `app/build/outputs/apk/debug/app-debug.apk`。下一次构建会覆盖同名文件。两款体验版使用 `com.dreamquick.app.preview`，与开发调试和商店包 `com.dreamquick.app` 隔离。优先使用体验版，以免与已有安装冲突。轻量版和增强版都能在没有权重的情况下构建，首次编译仍会下载依赖。

## 离线模型

普通 APK 不带权重。使用 Python 3.9+，从项目根目录运行。下列操作在电脑上进行。

```powershell
# 只准备语音包
python tools/fetch_models.py speech
python tools/build_offline_packs.py build/offline --only speech

# 只准备相似梦包
python tools/fetch_models.py semantics
python tools/build_offline_packs.py build/offline --only semantics
```

[下载工具](../tools/fetch_models.py)只从固定版本的 Hugging Face 仓库读取文件，逐一检查字节数与 SHA-256。已有文件通过校验就直接复用，冲突则停止。需要支持硬链接的本地文件系统。两份都要时，可用 `python tools/fetch_models.py all` 和 `python tools/build_offline_packs.py build/offline`。

将所需的 `DreamQuick-speech.zip` 或 `DreamQuick-semantics.zip` 复制到手机，在增强体验版「设置 → 离线模型和存储」中直接选 ZIP。导入时请为模型和压缩包各留一份空间。侧载体验版不提供应用内联网下载，商店构建使用 Google Play 按需交付。尚未验证商店环境的完整下载流程。

## 验证

```powershell
.\gradlew.bat --max-workers=1 :core:common:test :core:domain:test :core:audio:testDebugUnitTest :core:embedding:testDebugUnitTest :core:database:testDebugUnitTest :core:datastore:testDebugUnitTest
.\gradlew.bat --max-workers=1 -PphonePreview=true :app:testDebugUnitTest :feature:record:testDebugUnitTest :feature:history:testDebugUnitTest :feature:detail:testDebugUnitTest :feature:review:testDebugUnitTest :app:assembleDebugAndroidTest
python -m unittest discover -s tools -p "test_*.py"
```

[真实向量推理](../core/embedding/README.md)另需主机版 ONNX Runtime。AndroidTest 编译仅检查测试包能否生成。数据库升级、解锁、通知停录、锁屏后调度和麦克风行为需要单独做[真机检查](DEVICE_CHECKS.md)。

## 商店构建

先备齐两个模型。构建前会复核模型文件，构建后再检查最终位置、校验值和原生库对齐。

```powershell
python tools/fetch_models.py all
.\gradlew.bat --max-workers=1 :app:verifyModelInputs :app:assembleRelease :app:bundleRelease :app:lintRelease
$apk = "app/build/outputs/apk/release/app-release-unsigned.apk"
$aab = "app/build/outputs/bundle/release/app-release.aab"
python tools/build_offline_packs.py build/offline --check $apk $aab
python tools/check_native_alignment.py $apk --zipalign "$env:ANDROID_HOME/build-tools/35.0.0/zipalign.exe"
python tools/check_native_alignment.py $aab
```

商店构建面向 arm64-v8a。未签名的产物不可直接发布。不要把签名材料放进仓库。静态对齐检查不能代替 16 KB 内存页设备测试。

## 来源与许可

- 中英转写使用 [Paraformer](https://huggingface.co/csukuangfj/sherpa-onnx-paraformer-zh-2023-09-14/tree/def027084691107096b5ebba69785756d63de6c5) 与 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/tree/v1.13.8)，语义检索使用[多语言 MiniLM](https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2/tree/e8f8c211226b894fcb81acc59f3b34ba3efd5f42) 与 [ONNX Runtime](https://github.com/microsoft/onnxruntime/tree/v1.24.3)。版本、来源和第三方声明见 [model_notices](../app/src/base/assets/model_notices)。
- 标题字由 [Noto Serif SC](https://github.com/google/fonts/tree/main/ofl/notoserifsc) 生成子集并重命名为 Lake Serif。见[字体制作脚本](../tools/subset_book_font.py)和 [SIL Open Font License](../app/src/base/assets/licenses/NotoSerifSC-OFL.txt)。
- 第三方许可仅适用于其各自的组件。项目自身尚未指定开源许可证。
