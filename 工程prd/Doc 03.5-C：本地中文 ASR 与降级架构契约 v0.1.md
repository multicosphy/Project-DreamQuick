# Doc 03.5-C：本地中文 ASR 与降级架构契约 v0.1

## 1. 文档目的

本文件只解决一个问题：

**如何把当前 Android App 的 transcript 能力切换到 Sherpa-ONNX，并把它做成真正可用于中文梦境录音转写的本地能力。**

本文件不再讨论多方案选型，不再讨论 Vosk / Whisper / 平台 SpeechRecognizer。

本文件也不讨论 AI 标签、RAG、云端增强和自动后台任务。

---

## 2. 当前架构决策

### 2.1 唯一主线
当前版本的本地中文 ASR 主线固定为：

**Sherpa-ONNX**

### 2.2 当前不再维护的路线
以下路线全部从产品主线中移除，只保留历史参考意义：
- Android 平台 `SpeechRecognizer + EXTRA_AUDIO_SOURCE`
- Vosk
- whisper.cpp
- 云端 ASR

### 2.3 架构要求
即使切换到底层引擎，以下抽象层不得被破坏：
- `AsrEngine`
- `AsrResult`
- `TranscribeDreamUseCase`
- `feature-detail` 的调用方式

原则：
**替换引擎，不替换上层契约。**

---

## 3. 为什么现在切到 Sherpa-ONNX

当前平台 `SpeechRecognizer` 路线已经在真机测试中失败，说明“平台文件注入识别”不能作为产品级主能力。

Sherpa-ONNX 之所以被选为主线，是因为它符合当前项目最关键的四个约束：

1. 本地离线运行
2. Android 可集成
3. 中文模型可获取
4. 不依赖多模态/GenAI 大模型能力

因此后续所有 transcript 能力、真实转写测试、用户体验验证，都统一建立在 Sherpa-ONNX 路线上。

---

## 4. 本阶段范围

### 4.1 本阶段允许新增或替换
- `SherpaOnnxAsrEngine`
- `SherpaOnnxEngineConfig`
- `SherpaModelManager`
- `SherpaAssetInstaller`
- `SherpaTranscriptionSession`（可选）
- `AsrAvailabilityStatus`
- `AsrFailureReason`
- `TranscriptTextNormalizer`（继续保留并适配）
- detail 页“引擎不可用/模型未就绪”的错误态

### 4.2 本阶段禁止新增
- Vosk fallback
- Whisper fallback
- 云端 ASR fallback
- RAG
- AI 标签
- 自动后台调度
- WorkManager
- 多模型动态切换 UI

### 4.3 本阶段目标链路

**进入 detail 页 → 检查 Sherpa 模型是否就绪 → 用户手动触发转写 → 本地中文转写 → 保存 transcript → detail 页展示真实文本或明确错误原因**

---

## 5. 设计原则

### 5.1 先做可用，不先做智能
当前阶段目标不是最强识别率，而是让中文梦境录音在手机端能稳定、真实、离线地转成文本。

### 5.2 引擎初始化必须显式化
不要假设模型一定存在、文件一定完整、设备一定支持。所有这些都要显式检查。

### 5.3 降级不是“换另一个引擎”，而是“明确失败态”
你已决定不做多方案切换，因此这里的“降级”含义是：

- 不可用时明确告诉用户为什么不能转写
- 不影响主记录和音频回放
- 允许稍后重试
- 允许后续下载/修复模型资源

### 5.4 上层 UI 不感知底层推理细节
feature 层不应感知：
- ONNX Runtime
- 模型路径
- NDK / JNI
- 音频张量预处理
- 分块策略

### 5.5 模型管理必须独立于转写逻辑
模型安装、校验、加载、版本管理，不要和 `TranscribeDreamUseCase` 混写在一起。

---

## 6. 新增状态与错误契约

## 6.1 AsrAvailabilityStatus

### 推荐取值
- `Ready`
- `ModelMissing`
- `ModelCorrupted`
- `EngineInitFailed`
- `UnsupportedAbi`
- `InsufficientStorage`
- `PermissionDenied`
- `Unknown`

### 说明
这个状态用于判断“当前设备和当前安装状态下，Sherpa 是否可用”。

---

## 6.2 AsrFailureReason

### 推荐取值
- `NoAudioAsset`
- `AudioFileMissing`
- `AudioDecodeFailed`
- `ModelNotReady`
- `EngineRuntimeFailed`
- `RecognitionReturnedEmpty`
- `RecognitionTimedOut`
- `NormalizationFailed`
- `Unknown`

### 说明
这是一次“转写请求失败”的原因，不等同于引擎整体可用性状态。

---

## 6.3 Detail 页新增错误态要求
当前 detail 页在 transcript 区域至少要区分：
- 尚未转写
- 转写中
- 转写成功
- 转写失败（可重试）
- 引擎不可用（模型缺失 / 初始化失败）

注意：
“转写失败”和“引擎不可用”必须区分开。

---

## 7. 基础能力层契约

## 7.1 AsrEngine

### 当前要求
保留既有接口，不修改上层契约。

### 行为约束
`AsrEngine.transcribe(...)` 必须返回标准化 `AsrResult`，而不是把底层异常直接抛给 feature 层。

---

## 7.2 SherpaOnnxAsrEngine

### 职责
Sherpa-ONNX 的唯一真实转写实现。

### 必须负责
- 加载模型
- 校验模型可用性
- 接收本地音频输入
- 进行必要的音频预处理
- 调用 Sherpa-ONNX 完成推理
- 输出 `AsrResult`

### 不负责
- 页面状态管理
- 数据库写入
- AI 标签抽取
- RAG 检索

---

## 7.3 SherpaOnnxEngineConfig

### 作用
封装 Sherpa 引擎的最小配置。

### 建议字段
- `modelDir: String`
- `tokensPath: String`
- `numThreads: Int`
- `sampleRate: Int`
- `featureDim: Int`
- `languageCode: String?`
- `enableInt8: Boolean`

### 说明
不要把配置项直接散落在 `AppContainer` 和 `RealAsrEngine` 实现里。

---

## 7.4 SherpaModelManager

### 职责
管理模型的安装状态、版本、完整性和可用性。

### 必须暴露的能力
- `checkAvailability(): AsrAvailabilityStatus`
- `getModelVersion(): String?`
- `getModelDir(): String?`
- `ensureInstalled()`
- `verifyIntegrity()`

### 不负责
- 真正转写
- UI 展示

---

## 7.5 SherpaAssetInstaller

### 职责
处理模型资源从 APK assets / 预置目录复制到 app 私有目录。

### 必须暴露的能力
- `installIfNeeded()`
- `copyAssetsToPrivateDir()`
- `cleanIncompleteInstall()`

### 说明
模型安装和转写引擎初始化不要混在同一个类中。

---

## 8. 音频输入契约

## 8.1 输入来源
Sherpa-ONNX 只处理已经保存完成的主音频资产，不处理“正在录音中的流”。

### 原因
当前产品链路是：
先录下来，再手动触发转写。

因此当前阶段不需要做流式实时识别。

---

## 8.2 音频预处理要求
若现有录音格式与 Sherpa 所需输入不一致，应在引擎内部完成预处理。

### 允许的预处理
- 解码
- 重采样
- 转单声道
- PCM 16-bit 归一化

### 禁止的预处理
- 标签抽取
- 文本解释
- 说话人分析

### 原则
这些预处理属于 `core-audio` / `SherpaOnnxAsrEngine` 的职责，不属于 feature 层。

---

## 9. UseCase 契约

## 9.1 TranscribeDreamUseCase

### 当前要求
对外接口保持不变。

### 内部流程建议
1. 读取主音频资产
2. 检查音频文件存在性
3. 检查 Sherpa 可用性
4. 更新 processing 状态为 `transcribing`
5. 调用 `SherpaOnnxAsrEngine.transcribe(...)`
6. 成功则保存 transcript
7. 失败则写入失败状态与错误原因

### 关键约束
- 不创建 dream_entry
- 不删除主记录
- 不影响音频回放

---

## 10. 模型资源策略

## 10.1 当前阶段推荐策略
采用“随 App 分发模型 + 首次启动或首次使用时安装到私有目录”的方式。

### 原因
你当前目标是先把本地体验做出来，而不是先做远程模型下载平台。

### 当前阶段不建议
- 首次联网下载模型
- 多模型在线切换
- 动态模型升级

---

## 10.2 模型版本管理要求
即使当前只押一个模型，也要保存：
- 模型版本号
- 安装状态
- 完整性校验状态

否则后面换模型时会非常混乱。

---

## 11. UI 层契约

## 11.1 Detail 页

### 当前阶段必须支持
- 显示“当前引擎是否可用”
- 模型未安装/不可用时的明确提示
- 用户手动触发转写
- 转写失败后的明确原因提示
- 重试按钮

### 当前阶段不要求
- 模型下载页
- 模型切换页
- 性能调优面板

---

## 11.2 错误提示文案策略
UI 不要只显示“转写失败”。

应至少区分：
- 模型未准备好
- 音频文件异常
- 引擎初始化失败
- 识别结果为空

这样用户和开发都更容易定位问题。

---

## 12. 一致性规则

### 12.1 Sherpa 不可用时，主记录和回放仍可正常工作

### 12.2 模型安装失败不能污染主记录

### 12.3 transcript 失败不能回退成 platform recognizer 路线
你已经决定不做多引擎切换，因此失败时只允许进入明确错误态，不允许悄悄回退到旧路线。

### 12.4 上层 feature 不允许探测模型路径
模型路径、模型状态、安装逻辑都应通过 manager / use case 暴露，不允许 feature 直接探测文件。

---

## 13. 当前阶段推荐的最小实现范围

本轮 Cursor 只允许实现：

### 基础能力层
- `SherpaOnnxAsrEngine`
- `SherpaOnnxEngineConfig`
- `SherpaModelManager`
- `SherpaAssetInstaller`
- `AsrAvailabilityStatus`
- `AsrFailureReason`

### 领域层
- 保持 `AsrEngine` 抽象不变
- 保持 `TranscribeDreamUseCase` 对外契约尽量不变

### UI 层
- detail 页显示引擎可用性
- 模型缺失/初始化失败错误态
- 手动触发转写
- transcript 文本展示

### 当前不要求
- 自动后台转写
- 模型远程下载
- 多模型切换
- RAG
- AI 标签

---

## 14. 为什么现在还不做 RAG

因为当前真正缺的是：

1. 一条稳定可用的中文本地 transcript 主线
2. 一条用户可理解的失败态/降级态
3. 一条不会被底层引擎实现细节污染的上层契约

RAG 只能建立在“文本已经稳定可得”的前提上。

所以当前顺序必须是：

**Sherpa 本地转写稳定 → transcript 可用 → AI 候选层可验证 → 标签体系稳定 → RAG 再接入**

---

## 15. 验收标准

1. detail 页能明确显示 Sherpa 当前是否可用。
2. 若模型已就绪，用户可手动触发中文本地转写。
3. 转写成功后能看到真实 transcript 文本。
4. 转写失败时能看到明确失败原因，并允许重试。
5. 主记录与音频回放不受转写失败影响。
6. feature-detail 未直接依赖 Sherpa / ONNX / NDK 实现细节。

---

# 附录 A：Cursor Prompt 包

## Prompt C1：实现 Sherpa-ONNX 本地中文 ASR 主线

你现在开始将梦境速记 App 的 transcript 主线切换到 **Sherpa-ONNX**。

请严格遵守以下规则：

1. 不再实现多引擎切换，不再保留 Vosk / Whisper / platform recognizer 作为主路线。
2. 必须保留 `AsrEngine` 抽象，不允许让 feature-detail 直接依赖 Sherpa 具体实现。
3. 本轮允许新增：
   - `SherpaOnnxAsrEngine`
   - `SherpaOnnxEngineConfig`
   - `SherpaModelManager`
   - `SherpaAssetInstaller`
   - `AsrAvailabilityStatus`
   - `AsrFailureReason`
4. 本轮只要求：
   - detail 页可感知引擎可用性
   - 模型就绪后可手动触发中文本地转写
   - 成功后展示真实 transcript
   - 失败后明确提示并允许重试
5. 本轮禁止：
   - 多引擎 fallback
   - RAG
   - AI 标签
   - 自动后台转写
   - 模型远程下载
6. 输出时请严格按以下结构：
   - 本轮目标
   - 受影响模块
   - 新增/替换的抽象与实现清单
   - 依赖关系说明
   - 风险点
   - 验收标准
   - 文件级改动建议

---

## Prompt C2：对 Sherpa 主线实现做架构自检

请检查你刚刚输出的 Sherpa-ONNX 方案或代码，重点检查：

1. feature-detail 是否直接依赖 Sherpa 实现
2. 模型安装/校验逻辑是否和转写逻辑混写
3. transcript 失败是否会影响主记录或音频回放
4. 是否偷偷加入了多引擎 fallback
5. 是否把 RAG / AI 标签顺手带进来了
6. UI 是否能区分“引擎不可用”和“本次转写失败”

请输出：
A. 问题清单
B. 严重级别
C. 修复建议
D. 最应该先修的 3 个点

---

## Prompt C3：当 Cursor 开始把 Sherpa 路线做过头时的收束 Prompt

停止继续扩展功能。

你当前任务只实现 Sherpa-ONNX 本地中文 ASR 主线，不是实现完整语音平台。

请删除或推迟以下内容：
- 多引擎切换
- 云端下载模型
- 自动后台转写
- RAG
- AI 标签
- 模型调优面板
- 多模型选择 UI

请把当前方案收缩为：
**Sherpa 模型就绪检查 + detail 页手动转写 + transcript 展示 + 明确错误态**

并解释你删除了哪些扩展，以及为什么删除。

