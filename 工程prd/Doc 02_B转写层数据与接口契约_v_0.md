# Doc 02-B：转写层数据与接口契约 v0.1

## 1. 文档目的

本文件只定义“转写层”的数据与接口契约。

目标只有三个：

1. 在现有“录音并保存主记录”的基础上，补齐 transcript 这一层。
2. 保证转写失败不会影响已保存的梦记录。
3. 为后续 AI 标签、摘要、RAG 分析提供稳定输入层。

本文件不讨论 AI 标签、摘要生成、梦意象检索或云同步。

---

## 2. 本阶段范围

### 2.1 本阶段允许新增
- `dream_transcript`
- `processing_job`
- `TranscriptRepository`
- `ProcessingJobRepository`
- `AsrEngine`
- `TranscribeDreamUseCase`
- `RetryTranscriptionUseCase`（可选，占位也可）

### 2.2 本阶段禁止新增
- `dream_ai_result`
- `dream_tag`
- `dream_entry_tag_cross_ref`
- `dream_motif`
- `alarm_profile`
- AI 标签抽取
- 标题生成
- 摘要生成
- RAG
- 云同步
- 生物识别锁

### 2.3 本阶段目标链路
在现有主链路基础上，新增：

**录音保存成功 → 触发转写任务 → detail 页可见转写状态与结果**

注意：
历史页仍以已保存主记录为主，不要求展示 transcript 细节。

---

## 3. 设计原则

### 3.1 转写层是衍生层
主业务真相仍然是：
- `dream_entry`
- `dream_audio_asset`

`dream_transcript` 只是从音频衍生出来的文本结果，不应反向决定主记录是否存在。

### 3.2 转写层可失败
如果转写失败：
- 记录仍然存在
- 历史页仍然可见
- detail 页显示失败状态
- 用户可稍后重试

### 3.3 转写层可重跑
同一条梦记录可以有多个 transcript 版本。

### 3.4 转写层先本地接口，后具体实现
本阶段先把 `AsrEngine` 抽象定好，具体可接平台 ASR、本地引擎或后续云端引擎，但 feature 不允许感知这些实现差异。

### 3.5 不让处理状态污染主记录真相
`processing_job` 只负责追踪后台处理状态，不是业务真相层。

---

## 4. 新增数据表设计

## 4.1 dream_transcript

### 表作用
保存某条梦记录的一次转写结果，可多版本并存。

### 字段定义
- id: String，主键
- dream_entry_id: String，外键 -> dream_entry.id
- version: Int，版本号，从 1 开始递增
- transcript_text: String，原始转写文本
- transcript_text_normalized: String，清洗归一化后的文本
- language_code: String，例如 `zh-CN`
- engine_type: String，`platform` / `local` / `cloud`
- engine_name: String，具体引擎名
- confidence_avg: Float?，平均置信度
- status: String，`success` / `partial` / `failed`
- error_code: String?
- created_at: Long

### 约束
- `(dream_entry_id, version)` 唯一
- 一个 dream_entry 可拥有多条 transcript 版本

### 索引建议
- unique(dream_entry_id, version)
- index(dream_entry_id)
- index(status)
- index(created_at)

### 说明
`failed` 版本是否入库可根据实现选择。建议：
- 如果失败时没有有效文本，可不写 dream_transcript，只写 processing_job 失败状态
- 如果有 partial 文本，则允许入库 `status = partial`

---

## 4.2 processing_job

### 表作用
追踪后台处理任务状态。

### 字段定义
- id: String，主键
- dream_entry_id: String，外键
- job_type: String，当前阶段固定为 `transcribe`
- status: String，`queued` / `running` / `success` / `failed` / `canceled`
- attempt_count: Int
- error_code: String?
- error_message: String?
- scheduled_at: Long
- started_at: Long?
- finished_at: Long?

### 索引建议
- index(dream_entry_id)
- index(job_type)
- index(status)
- index(scheduled_at)

### 说明
当前阶段 `job_type` 只需要支持 `transcribe`，但结构应允许未来扩展。

---

## 5. 现有主表需要的最小协同调整

## 5.1 dream_entry 协同字段
当前 `dream_entry` 已有：
- `processing_status`
- `transcript_version`

如果当前实现里还没有这两个字段，则本阶段可以补回，但必须保持最小化使用。

### 推荐语义
- `processing_status`：反映当前全局处理状态
- `transcript_version`：指向最新成功使用的转写版本

### 推荐取值
- `pending`
- `transcribing`
- `failed`
- `completed`

如果你希望保持与 Doc 02 主文一致，也可以继续沿用：
- `pending`
- `transcribing`
- `ai_ready`
- `failed`
- `completed`

但当前阶段不会使用 `ai_ready`。

---

## 6. 新增领域模型契约

## 6.1 TranscriptData

### 作用
领域层表示一条 transcript 数据。

### 必备字段
- id
- dreamEntryId
- version
- transcriptText
- transcriptTextNormalized
- languageCode
- engineType
- engineName
- confidenceAvg
- status
- errorCode
- createdAt

---

## 6.2 ProcessingJobData

### 作用
领域层表示一个处理任务。

### 必备字段
- id
- dreamEntryId
- jobType
- status
- attemptCount
- errorCode
- errorMessage
- scheduledAt
- startedAt
- finishedAt

---

## 6.3 AsrResult

### 作用
表示一次音频转写的标准输出。

### 必备字段
- text
- normalizedText
- languageCode
- confidenceAvg
- engineType
- engineName
- status
- errorCode

### 约束
feature 层只能消费 `AsrResult` 经过 use case 转换后的状态，不能直接操作底层实现。

---

## 7. Repository 接口契约

## 7.1 TranscriptRepository

### 职责
负责 transcript 版本存储与读取。

### 必须暴露的能力
- `saveTranscript(dreamEntryId, transcriptData)`
- `getLatest(dreamEntryId)`
- `getVersion(dreamEntryId, version)`
- `listVersions(dreamEntryId)`
- `getNextVersion(dreamEntryId)`
- `setLatestVersion(dreamEntryId, version)`

### 不负责
- 真正执行 ASR
- 更新页面状态

---

## 7.2 ProcessingJobRepository

### 职责
负责转写任务状态管理。

### 必须暴露的能力
- `enqueue(dreamEntryId, jobType)`
- `markRunning(jobId)`
- `markSuccess(jobId)`
- `markFailed(jobId, errorCode, errorMessage)`
- `getLatestJob(dreamEntryId, jobType)`
- `listPendingJobs(jobType)`

### 不负责
- 真正执行转写

---

## 7.3 DreamRepository 协同新增能力

当前 `DreamRepository` 建议补充以下能力：
- `updateProcessingState(dreamEntryId, processingStatus)`
- `setTranscriptVersion(dreamEntryId, version)`
- `getById(dreamEntryId)`

原因：
转写层需要与主记录状态联动，但不应绕过 DreamRepository 直接改 dream_entry。

---

## 8. 基础能力接口契约

## 8.1 AsrEngine

### 职责
抽象音频转文字能力。

### 必须暴露的能力
- `transcribe(audioInput, config): AsrResult`

### 输入约定
`audioInput` 至少应能表示：
- 本地音频路径/uri
- 音频格式
- 可选语言偏好

### 当前阶段实现要求
本阶段可以只提供：
- 接口
- 一个 fake / stub 实现
- 或一个最小本地平台实现

但 feature 层绝不能直接依赖平台 ASR 类。

---

## 9. UseCase 契约

## 9.1 TranscribeDreamUseCase

### 职责
对一条已保存的梦记录执行一次转写。

### 推荐流程
1. 根据 dreamEntryId 读取主音频资产
2. 创建/写入 `processing_job(status = queued)`
3. 将 job 标记为 `running`
4. 更新 `dream_entry.processing_status = transcribing`
5. 调用 `AsrEngine.transcribe(...)`
6. 若成功：
   - 获取下一个 transcript version
   - 保存 `dream_transcript`
   - 更新 `dream_entry.transcript_version`
   - 更新 `dream_entry.processing_status = completed`
   - 标记 job success
7. 若失败：
   - 更新 `dream_entry.processing_status = failed`
   - 标记 job failed
   - 不删除主记录

### 约束
不允许在本 UseCase 中创建新的 dream_entry。

---

## 9.2 RetryTranscriptionUseCase（可选）

### 职责
对失败或需要重跑的 transcript 再执行一次转写。

### 当前阶段建议
可以先只定义接口或简单复用 `TranscribeDreamUseCase`。

---

## 10. 页面层输入输出契约

## 10.1 History 页
本阶段不强制 History 页展示 transcript 文本。

允许：
- 继续只展示标题占位、时间、保存状态

不要求：
- 展示转写摘要
- 展示 AI 标签

---

## 10.2 Detail 页

### 输入
- dreamEntry
- mainAudioAsset
- latestTranscript（可空）
- latestProcessingJob（可空）

### 需要展示的状态
至少支持：
- `尚未转写`
- `转写中`
- `转写成功`
- `转写失败，可重试`

### 允许动作
- 手动触发转写
- 转写失败后重试
- 查看最新 transcript 文本

### 禁止动作
- detail 页直接调用平台 ASR
- detail 页直接读写 DAO

---

## 11. 状态流转契约

## 11.1 dream_entry.processing_status

### 初始状态
录音保存成功后：
- `pending`

### 转写开始
- `transcribing`

### 转写成功
- `completed`

### 转写失败
- `failed`

### 说明
当前阶段 `completed` 仅表示“转写层已完成”，不表示 AI 层已完成。

---

## 11.2 processing_job.status

### 流转
- `queued` → `running` → `success`
- `queued` → `running` → `failed`

### 当前不要求
- `canceled` 的完整取消流

---

## 12. 一致性规则

### 12.1 主记录先于 transcript 存在
任何 transcript 必须依附于已存在的 `dream_entry` 和 `dream_audio_asset`。

### 12.2 transcript 失败不影响历史页可见性
历史页是否可见，只取决于主记录是否完整保存，不取决于转写是否成功。

### 12.3 processing_job 失败不删除主数据
失败只更新状态，不清除主记录。

### 12.4 transcript_version 只指向“当前采用版本”
不要让 UI 自己推断最新版本。

---

## 13. 当前阶段推荐的最小实现范围

本轮 Cursor 只允许实现：

### 数据层
- `DreamTranscriptEntity`
- `ProcessingJobEntity`
- 对应 DAO
- `TranscriptRepository`
- `ProcessingJobRepository`

### 领域层
- `AsrEngine`
- `AsrResult`
- `TranscriptData`
- `ProcessingJobData`
- `TranscribeDreamUseCase`

### 装配层
- 在 `app` 装配上述仓储与 use case

### UI 层
- `feature-detail` 增加 transcript 状态展示与手动触发入口

### 当前不要求
- 自动在录音结束后立刻后台转写
- WorkManager
- 服务进程
- 云端引擎
- 复杂失败恢复

建议先做“手动触发转写”版本，再扩到自动触发。

---

## 14. 为什么当前阶段不先上自动转写

因为当前真正要验证的是：

1. transcript 数据结构是否合理
2. AsrEngine 抽象是否稳定
3. detail 页状态机是否清晰
4. 转写失败是否不污染主链路

如果一上来就把自动转写、后台调度、WorkManager 一起上，会把问题混在一起。

因此当前阶段推荐路线是：

**先手动触发转写 → 再自动触发转写 → 再后台调度**

---

# 附录 A：Cursor Prompt 包

## Prompt 01：实现转写层最小数据契约

你现在开始实现梦境速记 App 的 **转写层最小闭环**。

请严格遵守以下规则：

1. 继续遵守《Doc 01：模块依赖图与模块职责清单》以及《Doc 02：数据与接口契约 v0.1》。
2. 本轮只处理 transcript 层，不允许扩展到 AI 标签、摘要、RAG、云同步。
3. 本轮允许新增：
   - `dream_transcript`
   - `processing_job`
   - `TranscriptRepository`
   - `ProcessingJobRepository`
   - `AsrEngine`
   - `TranscribeDreamUseCase`
4. 本轮禁止新增：
   - `dream_ai_result`
   - `dream_tag`
   - `dream_entry_tag_cross_ref`
   - `dream_motif`
   - AI 标签生成
   - RAG
   - 云同步
5. 转写失败不能影响已保存的主记录可见性。
6. feature-detail 只能通过 UseCase / Repository 消费 transcript 状态，不允许直接依赖 DAO 或平台 ASR 实现。
7. 请优先实现“手动触发转写”版本，不要先上自动后台调度。
8. 输出时请严格按以下结构：
   - 本轮目标
   - 受影响模块
   - 新增 Entity / DAO / Repository / UseCase 清单
   - 依赖关系说明
   - 风险点
   - 验收标准
   - 文件级改动建议

---

## Prompt 02：实现手动触发转写的 detail 页状态机

请只围绕 `feature-detail` 实现 transcript 状态展示，不要扩展到 AI 层。

要求：
1. detail 页至少支持以下状态：
   - 尚未转写
   - 转写中
   - 转写成功
   - 转写失败，可重试
2. detail 页只能通过 ViewModel 消费状态。
3. ViewModel 只能调用 use case / repository 接口，不得直接调用平台 ASR。
4. 不要把 transcript 文本直接塞进 History 页。
5. 不要在本轮加入标签、摘要、梦意象分析。

请输出：
- detail 页状态对象设计
- ViewModel 需要的最小输入输出
- 受影响文件清单
- 可能违反分层的风险点

---

## Prompt 03：让 Cursor 对 transcript 层实现做架构自检

请扮演本项目的 Android 架构审查助手，检查你刚刚输出的 transcript 层方案或代码，检查维度只包括：

1. 是否违反模块依赖边界
2. 是否有 feature-detail 直接依赖 DAO 或平台 ASR 实现
3. 是否让 transcript 失败影响主记录可见性
4. 是否让 processing_job 变成业务真相层
5. 是否在本轮偷偷加入 AI / RAG / 云同步
6. 是否让 UI 自己推断 transcript 最新版本

请输出：
A. 问题清单
B. 严重级别（High / Medium / Low）
C. 修复建议
D. 最应该先修的 3 个点

---

## Prompt 04：当 Cursor 开始把转写层做过头时的收束 Prompt

停止继续扩展功能。

你当前任务只实现 transcript 层，不是实现整个“懂梦”的系统。

请删除或推迟以下内容：
- AI 标签
- 标题生成
- 摘要生成
- RAG 检索
- 云端增强
- 自动后台调度
- WorkManager
- 复杂重试系统

请把当前方案收缩为：
**主记录存在 + 手动触发转写 + detail 页可见状态**

并解释你删掉了哪些扩展，以及为什么删掉。

---

## Prompt 05：给 Cursor 的禁止事项模板（转写层专用）

请严格禁止以下行为：

1. 不要在 feature-detail 中直接调用平台 ASR。
2. 不要让 feature 层直接依赖 transcript DAO。
3. 不要在本轮实现 AI 标签、摘要、RAG。
4. 不要让 transcript 失败导致主记录消失。
5. 不要让 processing_job 替代 dream_entry / dream_transcript 成为主真相层。
6. 不要在本轮加入自动后台任务系统。
7. 如果某处契约不明确，请先提出最小接口建议，而不是自由发挥扩展实现。

