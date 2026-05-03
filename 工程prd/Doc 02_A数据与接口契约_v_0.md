# Doc 02：数据与接口契约 v0.1

## 1. 文档目的

本文件只解决两类问题：

1. 本地数据层应该存什么、怎么存、彼此如何关联。
2. 业务模块与基础能力模块之间，应该通过什么接口通信。

本文件不讨论页面视觉，也不讨论具体代码实现细节。

本文件应与《Doc 01：Android 项目模块依赖图与模块职责清单 v0.1》配套使用。

---

## 2. 数据契约总原则

### 2.1 原始音频优先
任何梦记录的第一真实来源是原始音频，而不是转写文本，也不是 AI 结果。

### 2.2 衍生层可重算
转写文本、标签、摘要、意象分析，都属于衍生层，允许重新计算、重新覆盖或多版本并存。

### 2.3 用户确认与 AI 候选分离
AI 生成的标题、摘要、标签候选，不能直接等同于用户最终确认结果。

### 2.4 本地闭环优先
MVP 阶段的数据结构必须保证：即使没有云端，也能独立完成录音、保存、回看、搜索。

### 2.5 状态必须可追踪
所有后台处理步骤都需要明确状态，不允许使用“隐式完成”逻辑。

---

## 3. 领域对象层级说明

项目中的数据对象分成四层：

### 3.1 Entity
用于数据库落表。

### 3.2 Domain Model
用于业务层与 use case。

### 3.3 UI Model
用于页面展示。

### 3.4 DTO（后续可选）
仅在未来接入云端同步或 RAG 服务时使用。

当前 v0.1 先保证 Entity 和 Domain Model 分离，不要求每个模块立即完整抽出 DTO。

---

## 4. 核心数据表设计

## 4.1 dream_entry

### 表作用
表示一条梦记录的主表，是所有业务对象的锚点。

### 字段定义
- id: String，主键，UUID
- created_at: Long，记录创建时间
- recorded_at: Long，录音开始时间
- updated_at: Long，最后更新时间
- source_type: String，来源类型，取值为 `manual` / `wake_alarm` / `quick_entry`
- title_final: String?，用户最终标题
- title_ai: String?，AI 候选标题
- summary_final: String?，用户最终摘要
- summary_ai: String?，AI 候选摘要
- user_note: String?，用户补充备注
- is_nightmare: Boolean，是否噩梦
- is_lucid_dream: Boolean，是否清醒梦
- vividness_score: Int?，1–5
- review_status: String，取值为 `unreviewed` / `partial` / `confirmed`
- processing_status: String，取值为 `pending` / `transcribing` / `ai_ready` / `failed` / `completed`
- transcript_version: Int，当前使用的转写版本号
- ai_result_version: Int，当前使用的 AI 结果版本号
- deleted_at: Long?，软删除时间

### 约束
- id 全局唯一
- `review_status` 必须来自固定枚举
- `processing_status` 必须来自固定枚举

### 索引建议
- index(recorded_at DESC)
- index(review_status)
- index(processing_status)
- index(deleted_at)

---

## 4.2 dream_audio_asset

### 表作用
保存与音频文件本身相关的元信息。

### 字段定义
- id: String，主键
- dream_entry_id: String，外键 -> dream_entry.id
- local_uri: String，本地文件路径
- file_format: String，`m4a` / `wav` / `pcm`
- duration_ms: Long
- sample_rate: Int
- channels: Int
- file_size_bytes: Long
- sha256: String，文件哈希
- encryption_state: String，`plain` / `encrypted`
- backup_state: String，`not_backed_up` / `queued` / `synced`
- created_at: Long

### 约束
- 一个 dream_entry 在 MVP 阶段只允许绑定一个主音频文件
- `dream_entry_id` 应唯一

### 索引建议
- unique(dream_entry_id)
- index(created_at)

---

## 4.3 dream_transcript

### 表作用
保存转写结果及其版本历史。

### 字段定义
- id: String，主键
- dream_entry_id: String，外键
- version: Int
- transcript_text: String，原始转写结果
- transcript_text_normalized: String，清洗归一化后的文本
- language_code: String，例如 `zh-CN`
- engine_type: String，`platform` / `mlkit` / `cloud`
- engine_name: String，具体实现名
- confidence_avg: Float?，平均置信度
- status: String，`success` / `partial` / `failed`
- error_code: String?
- created_at: Long

### 约束
- 一个 dream_entry 可对应多条 transcript 版本
- `(dream_entry_id, version)` 唯一

### 索引建议
- unique(dream_entry_id, version)
- index(status)
- index(created_at)

---

## 4.4 dream_ai_result

### 表作用
保存 AI 自动整理的候选结果，支持多版本。

### 字段定义
- id: String，主键
- dream_entry_id: String，外键
- version: Int
- title_candidate: String?
- summary_candidate: String?
- emotion_candidates_json: String，JSON 数组
- character_candidates_json: String，JSON 数组
- scene_candidates_json: String，JSON 数组
- motif_candidates_json: String，JSON 数组
- model_type: String，`local_rule` / `local_model` / `cloud_model`
- model_name: String
- status: String，`success` / `partial` / `failed`
- created_at: Long

### 约束
- `(dream_entry_id, version)` 唯一

### 候选 JSON 项格式约定
每个候选对象应包含：
- value: String
- confidence: Float
- source_span_start: Int?
- source_span_end: Int?
- confirmed: Boolean

### 索引建议
- unique(dream_entry_id, version)
- index(status)

---

## 4.5 dream_tag

### 表作用
标签字典表。

### 字段定义
- id: String，主键
- tag_type: String，`emotion` / `character` / `scene` / `motif`
- tag_value: String
- normalized_value: String
- created_by: String，`system` / `user` / `ai`
- created_at: Long

### 约束
- `(tag_type, normalized_value)` 唯一

### 索引建议
- unique(tag_type, normalized_value)
- index(tag_type)

---

## 4.6 dream_entry_tag_cross_ref

### 表作用
梦记录与标签的多对多关联表。

### 字段定义
- dream_entry_id: String
- tag_id: String
- source: String，`ai` / `user` / `imported`
- confidence: Float?
- confirmed: Boolean
- created_at: Long

### 约束
- 联合主键 `(dream_entry_id, tag_id)`

### 索引建议
- index(tag_id)
- index(confirmed)

---

## 4.7 dream_motif

### 表作用
存储单条梦中抽取出的意象项。

### 字段定义
- id: String，主键
- dream_entry_id: String
- motif_value: String
- normalized_value: String
- confidence: Float?
- confirmed: Boolean
- created_at: Long

### 说明
motif 在 MVP 阶段既可独立存储，也可映射为 `tag_type = motif` 的标签；但为了后续扩展，建议单独保留一张表。

---

## 4.8 user_lexicon

### 表作用
用户私有词表，用于转写纠错与语义增强。

### 字段定义
- id: String，主键
- phrase: String
- normalized_phrase: String
- category: String，`person` / `place` / `slang` / `custom`
- pronunciation_hint: String?
- weight: Float
- created_at: Long
- updated_at: Long

### 约束
- `normalized_phrase` 唯一

### 索引建议
- unique(normalized_phrase)
- index(category)

---

## 4.9 alarm_profile

### 表作用
保存唤醒配置。

### 字段定义
- id: String，主键
- enabled: Boolean
- hour: Int
- minute: Int
- repeat_rule_json: String
- ringtone_uri: String?
- direct_to_record: Boolean
- precision_mode: String，`exact` / `inexact`
- created_at: Long
- updated_at: Long

### 说明
MVP 阶段允许只有一份启用中的 alarm profile，但结构上保留多条能力。

---

## 4.10 app_settings

### 表作用
存储应用级设置。

### 字段定义
- id: String，固定单行
- biometric_lock_enabled: Boolean
- local_only_mode_enabled: Boolean
- cloud_enhancement_enabled: Boolean
- cloud_backup_enabled: Boolean
- use_on_device_asr_only: Boolean
- auto_reprocess_on_wifi: Boolean
- theme_mode: String
- language_mode: String
- created_at: Long
- updated_at: Long

---

## 4.11 processing_job

### 表作用
跟踪后台处理任务状态。

### 字段定义
- id: String，主键
- dream_entry_id: String
- job_type: String，`transcribe` / `ai_extract` / `backup` / `reprocess`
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

---

## 5. 全文搜索契约

### 5.1 FTS 搜索表
建议单独维护 `dream_entry_fts`。

### 5.2 收录字段
- title_final
- title_ai
- summary_final
- summary_ai
- transcript_text_normalized
- user_note

### 5.3 原则
FTS 只作为搜索加速层，不作为主数据源。

---

## 6. 状态枚举契约

## 6.1 ReviewStatus
取值固定为：
- `unreviewed`
- `partial`
- `confirmed`

## 6.2 ProcessingStatus
取值固定为：
- `pending`
- `transcribing`
- `ai_ready`
- `failed`
- `completed`

## 6.3 JobStatus
取值固定为：
- `queued`
- `running`
- `success`
- `failed`
- `canceled`

## 6.4 SourceType
取值固定为：
- `manual`
- `wake_alarm`
- `quick_entry`

---

## 7. Repository 接口契约

## 7.1 DreamRepository

### 职责
负责 dream_entry 主表的业务访问。

### 必须暴露的能力
- createDraft(sourceType, recordedAt)
- getById(id)
- getRecent(limit)
- search(query, filters)
- updateReviewState(id, reviewStatus)
- updateProcessingState(id, processingStatus)
- updateFinalContent(id, title, summary, note)
- markDeleted(id)

### 不负责
- 直接处理音频文件
- 直接做 ASR
- 直接做 AI

---

## 7.2 AudioRepository

### 职责
负责音频文件元数据存取。

### 必须暴露的能力
- saveMainAudio(dreamEntryId, audioMeta)
- getMainAudio(dreamEntryId)
- verifyAudioExists(dreamEntryId)
- deleteAudio(dreamEntryId)

### 不负责
- 页面播放控制
- 设备录音 API

---

## 7.3 TranscriptRepository

### 职责
负责转写版本读写。

### 必须暴露的能力
- saveTranscript(dreamEntryId, transcriptVersionData)
- getLatest(dreamEntryId)
- getVersion(dreamEntryId, version)
- listVersions(dreamEntryId)
- setLatestVersion(dreamEntryId, version)

---

## 7.4 AiResultRepository

### 职责
负责 AI 候选结果的版本读写。

### 必须暴露的能力
- saveAiResult(dreamEntryId, aiResultVersionData)
- getLatest(dreamEntryId)
- getVersion(dreamEntryId, version)
- setLatestVersion(dreamEntryId, version)

---

## 7.5 TagRepository

### 职责
负责标签字典与梦-标签关系管理。

### 必须暴露的能力
- upsertTag(tagType, value)
- bindTagToDream(dreamEntryId, tagId, source, confidence, confirmed)
- unbindTagFromDream(dreamEntryId, tagId)
- listTagsByDream(dreamEntryId)
- searchTags(query, type)

---

## 7.6 LexiconRepository

### 职责
负责用户私有词表管理。

### 必须暴露的能力
- addPhrase(item)
- updatePhrase(item)
- deletePhrase(id)
- listAll()
- search(query)

---

## 7.7 AlarmRepository

### 职责
负责保存唤醒配置，不直接触发系统闹钟。

### 必须暴露的能力
- saveProfile(profile)
- getActiveProfile()
- disableProfile(id)
- listProfiles()

---

## 7.8 SettingsRepository

### 职责
负责应用设置读写。

### 必须暴露的能力
- getSettings()
- updateBiometricLock(enabled)
- updateLocalOnlyMode(enabled)
- updateCloudEnhancement(enabled)
- updateLanguageMode(mode)

---

## 7.9 ProcessingJobRepository

### 职责
负责后台处理任务记录。

### 必须暴露的能力
- enqueue(dreamEntryId, jobType)
- markRunning(jobId)
- markSuccess(jobId)
- markFailed(jobId, errorCode, errorMessage)
- listPendingJobs()

---

## 8. 基础能力接口契约

## 8.1 AudioRecorder

### 职责
抽象录音设备能力。

### 必须暴露的能力
- start(outputTarget)
- pause()
- resume()
- stop()
- cancel()
- currentState()

### 约束
UI 层不得直接引用平台录音实现类，只能依赖该抽象接口。

---

## 8.2 AudioPlayer

### 职责
抽象音频播放能力。

### 必须暴露的能力
- prepare(uri)
- play()
- pause()
- seekTo(positionMs)
- stop()
- currentPosition()

---

## 8.3 AlarmScheduler

### 职责
抽象系统唤醒调度能力。

### 必须暴露的能力
- schedule(profile)
- cancel(profileId)
- canScheduleExact()
- getSchedulerMode()

### 约束
Feature 模块不能直接接触 AlarmManager。

---

## 8.4 AsrEngine

### 职责
抽象音频转文本能力。

### 必须暴露的能力
- transcribe(audioInput, config)

### 返回结果契约
返回对象至少包含：
- text
- normalizedText
- languageCode
- confidenceAvg
- engineType
- engineName
- status
- errorCode

---

## 8.5 AiPostProcessor

### 职责
抽象文本到候选结构化结果的处理能力。

### 必须暴露的能力
- process(transcriptData)

### 返回结果契约
至少包含：
- titleCandidate
- summaryCandidate
- emotionCandidates
- characterCandidates
- sceneCandidates
- motifCandidates
- modelType
- modelName
- status

---

## 8.6 SymbolKnowledgeRetriever（后续预留）

### 职责
抽象梦意象知识检索能力，用于 RAG 增强。

### 必须暴露的能力
- retrieveByTerms(terms)
- retrieveByTranscript(transcriptData)

### 返回结果契约
检索结果至少包含：
- sourceId
- title
- snippet
- score
- sourceType

### 说明
v0.1 不要求真正实现，但接口必须预留。

---

## 8.7 DreamAnalysisService（后续预留）

### 职责
将 transcript、AI 候选、知识检索结果组合成更完整分析。

### 必须暴露的能力
- analyze(dreamContext)

### 说明
该接口不进入 MVP 主链路，只作为后续扩展点。

---

## 9. Domain UseCase 契约

## 9.1 StartRecordingUseCase
职责：开始录音前创建草稿 dream_entry。

## 9.2 StopRecordingUseCase
职责：停止录音，保存音频资产，写 processing_job。

## 9.3 TranscribeDreamUseCase
职责：从主音频读取并生成 transcript 新版本。

## 9.4 GenerateAiCandidatesUseCase
职责：根据最新 transcript 生成 AI 候选结果。

## 9.5 ConfirmReviewUseCase
职责：将用户确认后的标题、摘要、标签写回 final 层。

## 9.6 SearchDreamsUseCase
职责：根据 query 和 filter 返回历史页结果。

## 9.7 RetryProcessingUseCase
职责：在失败情况下重新入队转写或 AI 任务。

---

## 10. 页面层输入输出契约

## 10.1 首页
输入：最近记录摘要、是否有启用中的 alarm profile
输出动作：进入录音、进入唤醒设置、进入历史、进入详情

## 10.2 录音页
输入：当前录音状态
输出动作：开始 / 暂停 / 继续 / 结束

## 10.3 AI 审核页
输入：最新 AI 候选结果、最新 transcript
输出动作：确认标题、确认摘要、确认/删除/新增标签、稍后再看

## 10.4 详情页
输入：主记录、主音频、最新 transcript、最新 AI 结果、标签列表
输出动作：编辑、回放、重试转写、重跑 AI

---

## 11. 关键一致性规则

### 11.1 音频保存成功后，dream_entry 必须可见
哪怕转写失败、AI 失败、Review 未完成，这条记录也必须在历史页出现。

### 11.2 最新版本指针必须集中管理
`dream_entry.transcript_version` 和 `dream_entry.ai_result_version` 是主指针，不允许 UI 自行猜测最新版本。

### 11.3 AI 候选不能直接覆盖 final 字段
只有用户确认后，才允许写入 `title_final` / `summary_final` 与最终标签关联。

### 11.4 删除逻辑优先软删除
MVP 阶段先做软删除；真正物理删除可在后续批量清理。

---

## 12. 当前阶段最小落地范围

在第一轮 Cursor 实现中，只要求落地以下部分：

- dream_entry
- dream_audio_asset
- app_settings（最小字段）
- DreamRepository
- AudioRepository
- StartRecordingUseCase
- StopRecordingUseCase
- 首页 / 录音页 / 历史页最小链路

暂不要求：
- transcript 表
- ai_result 表
- tag 体系
- alarm_profile
- processing_job
- RAG 预留实现

原因：第一轮目标是打通“录音并落本地可见”的最小闭环。

---

# 附录 A：Cursor Prompt 包

## Prompt 01：基于 Doc 01 搭建 Android 多模块工程骨架

你正在为一个 Android-first 的梦境速记 App 搭建项目骨架。

请严格遵守以下规则：

1. 只根据《Doc 01：Android 项目模块依赖图与模块职责清单 v0.1》生成工程骨架。
2. 本轮任务目标仅为：创建多模块项目结构、Gradle 配置、基础依赖、空的占位类和最小可编译结构。
3. 本轮不要实现任何业务逻辑。
4. 不要把录音、数据库、ASR、AI 逻辑写进 feature 模块。
5. feature 模块只允许依赖抽象接口或后续将暴露的 use case / repository 接口，不要直接依赖 DAO 或平台实现类。
6. 请输出：
   - 推荐目录树
   - settings.gradle.kts
   - 根 build.gradle.kts 的建议结构
   - libs.versions.toml 的建议结构
   - 每个模块的 build.gradle.kts 建议
   - 每个模块至少一个占位类/文件名建议
7. 本轮验收标准：项目结构清晰、依赖方向符合 Doc 01、没有跨层越界。
8. 如果你发现某个模块现在不需要真实代码，请只生成空占位或 TODO 注释，不要擅自补业务实现。

请先输出：
A. 目录树
B. 模块依赖说明
C. 每个模块需要的最小文件清单
D. 你认为可能违反 Doc 01 的高风险点

---

## Prompt 02：基于 Doc 01 + Doc 02 生成第一轮数据层与最小业务闭环骨架

你正在继续实现 Android-first 梦境速记 App。

请严格遵守以下规则：

1. 同时遵守《Doc 01：Android 项目模块依赖图与模块职责清单 v0.1》和《Doc 02：数据与接口契约 v0.1》。
2. 本轮目标只实现第一条垂直切片的最小数据闭环：
   首页 -> 录音页 -> 停止录音 -> 本地保存音频元数据 -> 历史页可见。
3. 本轮只允许实现以下对象：
   - dream_entry
   - dream_audio_asset
   - app_settings（最小必要字段即可）
   - DreamRepository
   - AudioRepository
   - StartRecordingUseCase
   - StopRecordingUseCase
4. 本轮不要实现：
   - transcript
   - ai_result
   - tag 体系
   - alarm_profile
   - processing_job
   - RAG
5. 录音主链路要求：
   - 开始录音前必须创建 dream_entry 草稿
   - 停止录音后必须保存 audio asset 元信息
   - 即使后续处理没接，历史页也必须能看到这条记录
6. 严禁：
   - feature-record 直接依赖 DAO
   - ViewModel 直接操作文件系统
   - UI 层直接调用平台录音实现类
7. 请输出：
   A. 需要新增的 Entity / DAO / Repository 接口清单
   B. Domain use case 清单
   C. 推荐的数据流
   D. 需要的最小页面状态对象
   E. 你准备修改哪些模块，为什么
8. 最后请附一份“架构自检清单”，确认本轮实现没有违反 Doc 01 和 Doc 02。

---

## Prompt 03：让 Cursor 对其自己输出做架构自检

请你扮演本项目的 Android 架构审查助手。

现在请你检查你刚刚输出的工程方案或代码方案，检查维度只包括：

1. 是否违反《Doc 01：模块依赖边界》
2. 是否违反《Doc 02：数据与接口契约》
3. 是否有 feature 模块直接依赖 DAO、文件系统、平台实现类
4. 是否有 AI / ASR / Audio / Alarm 逻辑误写进 ViewModel 或 Screen
5. 是否有字段命名与契约不一致
6. 是否把 AI 候选与用户最终结果混用
7. 是否存在“转写/AI 没做完就导致记录不可见”的风险

请输出：
A. 问题清单
B. 严重级别（High / Medium / Low）
C. 修复建议
D. 你认为本轮最应该先修的 3 个点

---

## Prompt 04：当 Cursor 开始发散时的收束 Prompt

停止继续扩展功能。

你当前的任务不是把整个 App 一次性实现，而是严格完成当前这一个垂直切片。

请重新对照《Doc 01》和《Doc 02》，只保留本轮必需内容，删除或推迟以下内容：
- ASR
- AI 标签
- RAG
- 云同步
- 闹钟调度
- 复杂设置
- 额外页面

请输出一个“缩减后的最小实现方案”，只保留能支持：
首页 -> 录音页 -> 本地保存 -> 历史页可见

并解释你删除了哪些内容、为什么删除。

---

## Prompt 05：给 Cursor 的结果输出格式要求

你后续每轮输出都必须严格按以下顺序组织：

1. 本轮目标
2. 受影响模块
3. 新增对象清单
4. 依赖关系说明
5. 风险点
6. 验收标准
7. 如果是代码方案，再附文件级改动建议

不要跳过“依赖关系说明”和“风险点”。

---

## Prompt 06：给 Cursor 的禁止事项模板

请严格禁止以下行为：

1. 不要把数据库实现直接暴露给 UI 层。
2. 不要把平台录音实现直接注入 Screen。
3. 不要在 ViewModel 中写复杂文本处理规则。
4. 不要在 feature 模块之间直接相互调用实现类。
5. 不要在第一轮实现中擅自加入 ASR、AI、RAG、云同步。
6. 不要擅自修改已经在 Doc 02 中定义的字段名和状态枚举。
7. 如果某处契约不明确，请先提出占位接口建议，而不是自由发挥实现。

