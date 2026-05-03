# Sherpa 真机验证前代码自检清单 v0.1

## 1. 文档目的

本清单用于在真机测试前，对 Sherpa-ONNX 本地中文 ASR 主线做最后一轮“工程正确性自检”。

这份清单不评估识别率高低，只评估：

1. 模型是否正确进入 APK 与运行时目录
2. Sherpa 引擎是否能正确初始化
3. 音频输入链路是否符合引擎要求
4. UI 是否能正确区分失败原因
5. 真机测试是否具备最小前置条件

---

## 2. 自检总原则

### 2.1 先验链路正确，再谈识别效果
如果链路错误，识别率讨论没有意义。

### 2.2 先区分“不可用”和“失败”
- 不可用：模型/引擎层面无法工作
- 失败：本次请求未成功返回文本

### 2.3 先保证“可定位”
如果失败发生后不能快速落到某一类错误，就说明错误契约还不够清楚。

---

## 3. 第一组：模型资源打包自检

## 3.1 资源路径一致性

### 检查项
- [ ] `app/src/main/assets/sherpa-onnx/sherpa-onnx-paraformer-zh-2023-09-14/` 路径与配置一致
- [ ] `model.int8.onnx` 文件名与配置一致
- [ ] `tokens.txt` 文件名与配置一致
- [ ] `README.txt` 中说明的目录名与实际代码一致

### 风险说明
最常见错误不是“没下载模型”，而是：
- 代码配置路径写错
- 目录名手误
- 文件名不一致
- assets 中层级多/少一层

---

## 3.2 APK 打包检查

### 检查项
- [ ] Gradle 打包后 APK 内确实包含 Sherpa 目录
- [ ] APK 内确实包含 `model.int8.onnx`
- [ ] APK 内确实包含 `tokens.txt`
- [ ] assets 打包没有被压缩/剥离/忽略

### 建议验证方式
- 使用 Android Studio APK Analyzer
- 或直接解压 APK 检查 assets 路径

### 风险说明
有时本地文件存在，但并未真正进入 APK。

---

## 3.3 首次安装复制链路

### 检查项
- [ ] `SherpaAssetInstaller.installIfNeeded()` 在首次使用前会触发
- [ ] assets 会被复制到 app 私有目录
- [ ] 私有目录中的文件结构与 assets 结构一致
- [ ] 半安装状态会被正确清理，不会误判成功

### 风险说明
如果只检查“目录存在”，很容易把半复制目录误判为可用。

---

## 4. 第二组：模型完整性与可用性检查

## 4.1 可用性状态判断

### 检查项
- [ ] `Ready` 只有在核心文件齐全且校验通过时才返回
- [ ] 缺少目录时返回 `ModelMissing`
- [ ] 缺少 `model.int8.onnx` 或 `tokens.txt` 时不会误判 `Ready`
- [ ] 文件损坏或大小异常时能进入 `ModelCorrupted` 或 `EngineInitFailed`
- [ ] `UnsupportedAbi` 与 `EngineInitFailed` 能区分开

### 风险说明
如果状态判断过于宽松，UI 会显示“可用”，用户一点击就失败，体验会非常差。

---

## 4.2 模型版本信息

### 检查项
- [ ] `SherpaModelManager.getModelVersion()` 能返回当前固定模型版本
- [ ] 版本信息来自单一来源，而不是散落在多个地方
- [ ] UI 如展示版本，不与目录名冲突

### 风险说明
后续更换模型时，如果没有版本归口，会很难定位兼容问题。

---

## 5. 第三组：JNI / ONNX / Native 初始化检查

## 5.1 引擎初始化链路

### 检查项
- [ ] `SherpaOnnxAsrEngine` 初始化失败时不会把异常直接抛到 feature 层
- [ ] 初始化失败会被统一翻译为 `EngineInitFailed`
- [ ] AppContainer 装配时不会提前硬初始化导致冷启动崩溃
- [ ] 真正的重型初始化放在首次需要时触发，而不是 Application 启动时

### 风险说明
如果在 App 启动阶段就初始化 Sherpa，很容易让整个 App 因 ASR 崩掉。

---

## 5.2 ABI / so 文件检查

### 检查项
- [ ] 当前 APK 包含目标 ABI 所需 native library
- [ ] 真机 ABI 与打包 ABI 一致
- [ ] 如果 ABI 不支持，能明确进入 `UnsupportedAbi`
- [ ] 不会出现“安装成功但 ASR 无法加载”的静默失败

### 风险说明
Android 真机上的 native 问题常常表现为：
- App 不崩
- 按钮也能点
- 但始终出不了结果

---

## 6. 第四组：音频输入链路检查

## 6.1 输入文件读取检查

### 检查项
- [ ] `dream_audio_asset.local_uri` 能成功映射到真实文件
- [ ] detail 页进入后若文件已丢失，会进入 `AudioFileMissing`
- [ ] 输入文件的读取错误不会误归类为模型错误

---

## 6.2 解码与重采样链路

### 检查项
- [ ] 当前录音格式能稳定解码
- [ ] 若 Sherpa 需要单声道/固定采样率，转换逻辑明确存在
- [ ] 解码失败能进入 `AudioDecodeFailed`
- [ ] 输入为空或全静音时不会误判为模型损坏

### 风险说明
这一层是最容易出问题的地方。最常见现象是：
- 模型 Ready
- 引擎也初始化成功
- 但结果始终为空

真正原因往往不是识别器，而是音频预处理链路不对。

---

## 6.3 输入特征正确性

### 检查项
- [ ] 送给 Sherpa 的数据格式与模型要求一致
- [ ] 不会把原始容器格式直接送给推理层
- [ ] 长音频不会在预处理阶段 OOM 或无限等待

---

## 7. 第五组：AsrResult 与错误映射检查

## 7.1 统一错误映射

### 检查项
- [ ] Sherpa 底层异常被映射到统一 `AsrFailureReason`
- [ ] `TranscribeDreamUseCase` 不直接理解 Sherpa 私有错误码
- [ ] 引擎不可用与本次转写失败能区分

### 建议区分的错误
- `ModelNotReady`
- `AudioFileMissing`
- `AudioDecodeFailed`
- `EngineRuntimeFailed`
- `RecognitionReturnedEmpty`
- `RecognitionTimedOut`
- `NormalizationFailed`
- `Unknown`

### 风险说明
如果所有错误都被吞成一个 `Unknown`，你将很难判断问题发生在哪一层。

---

## 8. 第六组：UseCase 与数据库一致性检查

## 8.1 TranscribeDreamUseCase 链路

### 检查项
- [ ] 先检查主音频资产是否存在
- [ ] 先检查引擎可用性
- [ ] 再进入转写流程
- [ ] 失败时不会新建或删除 dream_entry
- [ ] 成功时会写入 transcript 并更新 transcriptVersion
- [ ] processing 状态更新顺序可解释、可追踪

### 风险说明
当前阶段允许 use case 串行协调，但必须保证语义上自洽。

---

## 8.2 可接受的一致性状态

### 当前阶段允许
- `dream_transcript` 已保存，但 detail 页需要重新刷新才能看到
- `processing_job` 与主记录状态有短暂延迟

### 当前阶段不允许
- transcript 成功后主记录仍永久停留在 `transcribing`
- transcript 失败后主记录状态没有变化
- 转写失败导致主记录消失

---

## 9. 第七组：UI 状态检查

## 9.1 Detail 页可用性状态

### 检查项
- [ ] 进入详情页时会检查引擎可用性
- [ ] `Ready` 时按钮可点击
- [ ] `ModelMissing` 时按钮禁用且提示明确
- [ ] `ModelCorrupted` 时按钮禁用且提示明确
- [ ] `EngineInitFailed` 时按钮禁用且提示明确
- [ ] `UnsupportedAbi` 时按钮禁用且提示明确

---

## 9.2 转写结果状态

### 检查项
- [ ] 转写中有明确 loading 态
- [ ] 成功后展示真实文本
- [ ] 失败后展示结构化失败原因
- [ ] 失败后允许重试
- [ ] transcript 失败不影响回放按钮使用

---

## 10. 第八组：真机测试前最小用例

## 10.1 正常路径

### 用例 1
- [ ] 打开详情页
- [ ] 显示 `Ready`
- [ ] 点击转写
- [ ] 成功生成 transcript
- [ ] transcript 文本可见

## 10.2 模型缺失路径

### 用例 2
- [ ] 临时改错模型目录或移走文件
- [ ] 详情页显示 `ModelMissing` 或 `ModelCorrupted`
- [ ] 按钮禁用或提示明确

## 10.3 音频异常路径

### 用例 3
- [ ] 删除已保存音频文件
- [ ] 进入详情页
- [ ] 点击转写
- [ ] 进入 `AudioFileMissing`

## 10.4 空结果路径

### 用例 4
- [ ] 使用非常短或无效音频
- [ ] 成功初始化引擎
- [ ] 转写返回空文本
- [ ] UI 显示 `RecognitionReturnedEmpty`

---

## 11. 当前阶段的通过标准

如果以下 5 条同时满足，就可进入“Sherpa 真机识别质量验证”：

- [ ] 模型资源确实进入 APK
- [ ] 首次使用能正确安装到私有目录
- [ ] detail 页能正确显示引擎可用性
- [ ] 手动触发真实转写能跑通一条成功路径
- [ ] 各类失败能落到明确错误态，不会只显示通用异常

---

## 12. 给 Cursor 的执行要求

你不需要现在就让 Cursor 写新功能。

你要让它做的是：

1. 按本清单逐项检查代码是否已覆盖
2. 输出未覆盖项
3. 对未覆盖项给出最小修补建议
4. 不得顺手引入新功能（AI / RAG / 自动后台任务）

---

# 附录 A：可直接给 Cursor 的 Prompt

请按《Sherpa 真机验证前代码自检清单 v0.1》执行一轮代码自检。

要求：

1. 不新增任何新功能。
2. 不扩展 AI / RAG / 自动转写。
3. 只检查并汇报以下方面：
   - 模型资源打包
   - 模型安装与完整性
   - JNI / ONNX 初始化
   - 音频解码与输入链路
   - AsrResult / AsrFailureReason 映射
   - TranscribeDreamUseCase 的一致性
   - detail 页状态机
4. 输出格式固定为：
   - 已覆盖项
   - 未覆盖项
   - 高风险项
   - 建议立即修补项
   - 不必现在处理的项
5. 如果发现问题，请优先给“最小修补建议”，不要擅自扩大范围。

