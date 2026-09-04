# 梦境速记：当前工程实现状态

## 文档目的
这份文件记录“当前代码实际做到哪一步”，用于：
- 新对话快速恢复上下文
- 避免模型重复发明已做过的结构
- 明确哪些能力已完成、哪些能力仍不可视为稳定完成、哪些是当前已知架构债

---

## 1. 当前总体状态
项目已经从多模块骨架阶段进入“最小可用闭环 + Sherpa 真机验证前收口”阶段。

当前工程已具备：
- 录音保存
- 历史可见
- 详情页最小回放
- Sherpa-ONNX 本地中文 transcript 主线
- history / detail 的最小页面可用性
- transcript 性能指标与最小标点恢复
- AI 候选层与 review 页最小骨架

当前最重要的现实判断：
- transcript 正式主线已经不再是平台 recognizer，而是 `Sherpa-ONNX`
- 当前代码层面主链路已接通，模型也已打包进 APK
- 下一阶段重点不再是“是否切 Sherpa”，而是“持续真机验证兼容性、速度和识别质量”

---

## 2. 已完成的能力

### 2.1 主链路闭环
已完成：
- 首页 -> 录音页
- 开始录音
- 停止录音后保存 `dream_entry + dream_audio_asset`
- 历史页可见刚保存的记录

当前实现特点：
- 不再在开始录音时创建草稿
- 停止录音成功后才创建并保存 `dream_entry`
- `dream_entry + dream_audio_asset` 在仓储层事务保存
- 停止录音失败不会留下数据库脏数据

### 2.2 详情页音频回放闭环
已完成：
- 详情页可播放
- 可暂停
- 可显示进度和总时长
- 文件不存在时有错误提示
- 页面整体可滚动

当前边界：
- `feature-detail` 不直接依赖平台播放器实现
- 通过 `AudioPlaybackController` 抽象和播放相关 use case 驱动

### 2.3 history 页最小可用性
已完成：
- 历史列表可滚动
- 单条进入详情
- 单条删除
- 删除确认弹层
- 删除后立即刷新
- 空状态展示

当前边界：
- 删除仍通过 `DreamRepository` 进入数据层
- 没有批量删除、回收站、多选模式

### 2.4 transcript 层主链路
已完成：
- `dream_transcript`
- `processing_job`
- `TranscriptRepository`
- `ProcessingJobRepository`
- `AsrEngine`
- `TranscribeDreamUseCase`
- `GetAsrAvailabilityUseCase`
- detail 页展示 transcript 状态和结果

已实现的 detail 状态：
- 尚未转写
- 转写中
- 转写成功
- 转写失败，可重试
- 本地转写暂不可用
- 音频文件缺失

### 2.5 Sherpa-ONNX 主线
已完成：
- `SherpaOnnxAsrEngine`
- `SherpaOnnxEngineConfig`
- `SherpaModelManager`
- `SherpaAssetInstaller`
- `AsrAvailabilityStatus`
- `AsrFailureReason`

已完成的运行时保障：
- 模型可用性检查
- 模型安装到私有目录
- 模型完整性检查
- ABI 检查
- 音频存在性检查
- 长音频时长上限
- 推理 timeout
- `.onnx` 已 `noCompress`

当前固定模型：
- `sherpa-onnx-paraformer-zh-2023-09-14`
- `model.int8.onnx`
- `tokens.txt`

已验证的 APK 打包内容：
- Sherpa assets 已进入 APK
- `libsherpa-onnx-jni.so` 已进入 APK
- `libonnxruntime.so` 已进入 APK

### 2.6 transcript 性能与可读性最小增强
已完成：
- `TranscriptPerformanceMetrics`
- 分段耗时采集
- `PunctuationRestorer`
- `TextPostProcessor`
- 最小标点恢复
- 最小文本后处理

当前效果：
- Sherpa 输出原始 transcript
- use case 层执行独立后处理
- 数据层同时保留：
  - `transcriptText`：原始 transcript
  - `transcriptTextNormalized`：处理后 transcript
- detail 页优先展示处理后文本，必要时保留原始 transcript 可见

### 2.7 AI 候选层最小闭环
已完成：
- `dream_ai_result`
- `AiResultRepository`
- `AiPostProcessor`
- `GenerateAiCandidatesUseCase`
- `ConfirmReviewUseCase`
- `feature-review`

已实现的 review 状态：
- 尚未生成候选
- 候选生成中
- 候选生成成功
- 候选生成失败，可重试

已实现的 review 内容：
- 建议标题
- 建议摘要
- 情绪标签
- 人物标签
- 场景标签

### 2.8 transcript / AI 写入事务收口
已完成：
- `TranscriptionWorkflowRepository`
- `AiCandidateWorkflowRepository`
- `RoomTranscriptionWorkflowRepository`
- `RoomAiCandidateWorkflowRepository`

当前收口范围：
- 转写开始时，`processing_job` 创建/置为 running 与 `dream_entry.processing_status = transcribing` 在同一 Room transaction 内完成
- 转写成功时，`dream_transcript` 写入、`dream_entry.transcript_version`、`dream_entry.processing_status = completed`、`processing_job = success` 在同一 Room transaction 内完成
- 转写失败时，`dream_entry.processing_status = failed` 与 `processing_job = failed` 在同一 Room transaction 内完成
- AI 候选生成成功后，`dream_ai_result` 写入、`dream_entry.title_ai / summary_ai / ai_result_version`、`review_status = unreviewed` 在同一 Room transaction 内完成

### 2.9 detail 聚合读取层
已完成：
- `DreamDetailState`
- `GetDreamDetailStateUseCase`

当前收口范围：
- `feature-detail` 不再直接依赖 `DreamRepository` / `AudioRepository` / `TranscriptRepository` / `ProcessingJobRepository`
- `DetailEditorViewModel` 和保留的 `DetailViewModel` 都通过 `GetDreamDetailStateUseCase` 读取详情页所需的主记录、主音频、音频文件存在性、latest transcript、latest processing job
- 详情页仍单独读取 `GetAsrAvailabilityUseCase`，因为引擎可用性属于运行时能力状态，不是 dream detail 数据快照的一部分

---

## 3. 当前不可视为稳定可用的能力

### 3.1 Sherpa transcript
当前代码已经具备真实转写主链路，但仍不应直接对外包装成“多机型已稳定验证完成”。

当前结论：
- 主链路已接通
- 模型打包、安装、初始化、手动触发、失败分型都已落地
- 但仍需继续真机观察：
  - 多机型 ABI / JNI 兼容性
  - 速度与 real-time factor
  - 识别质量
  - 规则式标点恢复效果

### 3.2 review 与 AI 候选
当前可运行，但仍属于“结构已搭好、体验未打磨”的阶段。

还不适合宣称完成的点：
- 候选质量
- 中文语义自然度
- 用户确认流的顺手程度
- 事务一致性

---

## 4. 当前正式推荐路线

### 4.1 transcript 主线
正式主线：
- `Sherpa-ONNX`

不再建议作为正式主线继续投入：
- 平台 recognizer 文件注入转写
- `Vosk`
- `whisper.cpp`
- ML Kit GenAI Speech Recognition
- 云转写

理由：
- 当前项目更需要“本地可控 + 中文可用 + 架构稳定”
- 现在的工程重点已经转为“验证 Sherpa 主线”，而不是继续做多路线兜底

### 4.2 功能推进顺序
建议顺序：
1. 持续验证 Sherpa transcript 主线
2. 收紧 transcript 一致性与 detail 聚合读取层
3. transcript 质量和速度稳定后，再继续 review / AI 候选增强
4. 最后再考虑解释层、RAG、知识库

---

## 5. 当前已知架构债

### 5.1 transcript 一致性已完成最小事务收口
当前已不再由 `TranscribeDreamUseCase` 串行协调多个 repository 写入，而是通过 `TranscriptionWorkflowRepository` 进入数据层事务。

仍需注意：
- 这只是写入一致性收口，不等于 Sherpa 多机型真机验证完成
- 自动后台转写、取消、重试队列还没有正式设计

### 5.2 AI 候选一致性已完成最小事务收口
当前候选生成后的 `dream_ai_result` 保存、AI 快照回写和 `review_status` 回写已通过 `AiCandidateWorkflowRepository` 进入同一数据层事务。

仍需注意：
- `title_final / summary_final / confirmed_tags / review_status` 用户确认写回本身已经是单条 DAO update
- 更复杂的 review 流、部分确认、多轮候选选择尚未设计

### 5.3 detail 页偏厚已完成第一步收薄
当前 `feature-detail` 已不再横向依赖多路 repository 读取详情页数据，读取入口已经收敛为 `GetDreamDetailStateUseCase`。

结论：
- 当前不阻塞
- 下一阶段不要重新加回多路 repository
- 后续如进入实时刷新或后台转写观察，再考虑 `ObserveDreamDetailStateUseCase`

### 5.4 transcript 性能与后处理仍是最小实现
当前仍属于“先观测、先可读”的阶段：
- `TranscriptPerformanceMetrics` 只做本地日志，不做持久化
- 标点恢复是规则式最小实现
- 还没有用户词表正式接入
- 长音频当前靠时长上限与 timeout 保护，不是最终性能方案

### 5.5 页面可用性改造仍是最小实现
当前已经脱离“工程占位页”，detail / review 可见文案已完成首轮去工程态收敛，但仍未进入正式产品化 UI 阶段：
- history 删除没有恢复能力
- detail / review 的空态、错误态、长文本状态还没有统一设计体系
- 候选确认流程仍是最小闭环，尚未做多轮候选选择与更细的部分确认交互

---

## 6. 当前模块真实状态

### app
已承担：
- Application 入口
- 多模块装配
- repository / use case / 控制器注入
- Sherpa 模型与后处理装配

### core-audio
已承担：
- 录音实现
- 音频回放实现
- Sherpa-ONNX ASR 实现
- transcript 文本后处理实现
- 最小标点恢复实现

### core-database
已承担：
- 主记录
- 音频资产
- transcript
- processing job
- ai result
- history 单条删除的数据层实现

### feature-home
当前仍偏占位

### feature-record
已具备最小录音闭环

### feature-history
已具备：
- 历史列表可见性
- 单条进入详情
- 单条删除
- 删除确认
- 删除后刷新

### feature-detail
已具备：
- 主记录展示
- 音频回放
- 转写状态展示
- transcript 手动触发入口
- 本地转写可用性展示
- 长文本展示
- 页面整体滚动
- 进入 review 页入口

### feature-review
已具备最小候选确认层

---

## 7. 新对话接手时的默认动作
建议新对话模型按这个顺序进入状态：

1. 先读 `NEXT_CHAT_BOOTSTRAP.md`
2. 再读本文件 `IMPLEMENTATION_STATUS.md`
3. 再读：
   - `Doc 01`
   - `Doc_02`
4. 根据本轮目标补读阶段文档
5. 明确：
   - 当前哪些能力已可用
   - 当前哪些能力仍需真机验证
   - 当前正式主线是什么

---

## 8. 当前最值得优先推进的事项
如果没有新的更高优先级任务，建议默认优先做下面 3 件事：

1. 继续做 Sherpa transcript 真机验证与小步收口
2. 在不破坏主链路的前提下，逐步减少页面工程态信息与交互摩擦
3. 按真机条件验证 Sherpa 速度、识别质量与失败分型

## 9. P1 后续问题
- 用户反馈 Codex 压缩上下文时反复出现 `stream url connection` 问题。该问题先作为 P1 记录，只有在当前 DreamQuick 主线任务完成验收后再开展；目前不要把它混同为 DreamQuick App 运行时问题，除非后续能复现出 app 内部的 stream URL 失败链路。
- 初步排查记录已落到 `工程prd/P1_codex_stream_url_connection_diagnostics.md`。当前证据指向 Codex Desktop 的 `/backend-api/codex/responses/compact` 远程压缩请求在本机 Clash Verge / mihomo 代理链路上约 60 秒后断开，不是 DreamQuick App 内部缺陷。
