# 梦境速记：新对话启动入口

## 使用方式
每次开始新对话时，优先让模型先阅读以下 2 个文件：

1. `@工程prd/NEXT_CHAT_BOOTSTRAP.md`
2. `@工程prd/IMPLEMENTATION_STATUS.md`

然后再按本轮任务补充阅读对应契约文档。

## 必读基础文档
- `@工程prd/Doc 01-android_项目模块依赖图与模块职责清单_v_0.md`
- `@工程prd/Doc_02_数据与接口契约_v_0.md`

## 按任务补读的阶段文档
- 转写层：`@工程prd/Doc_02_b_转写层数据与接口契约_v_0.md`
- AI 候选层：`@工程prd/Doc_03_ai_候选层数据与接口契约_v_0.md`
- 详情页音频回放：`@工程prd/Doc 03.5-A：音频回放与详情页可用性契约 v0.1.md`
- 真实转写接入：`@工程prd/Doc 03.5-B：真实转写接入契约 v0.1.md`
- Sherpa 主线：`@工程prd/Doc 03.5-C：本地中文 ASR 与降级架构契约 v0.1.md`
- 页面可用性：`@工程prd/Doc 03.5-F：历史页删除与页面可用性契约 v0.1.md`
- transcript 性能与标点：`@工程prd/Doc 03.5-G：Transcript 性能优化与标点恢复契约 v0.1.md`

## 当前工程阶段
当前工程已经进入“真实可用闭环 + 真机验证前收口”的阶段。

当前优先级：
1. 稳定主链路与详情页可用性
2. 验证并收紧 `Sherpa-ONNX` 本地中文转写主线
3. 再逐步增强 review 和 AI 候选层

## 当前已完成闭环
- 首页 -> 录音页 -> 停止录音 -> 本地保存 `dream_entry + dream_audio_asset` -> 历史页可见
- 历史页可进入详情页
- 详情页已具备最小音频回放闭环：
  - 可播放
  - 可暂停
  - 可显示进度和总时长
  - 文件缺失时可报错
- history 页已具备最小可用性：
  - 列表可滚动
  - 单条删除
  - 删除确认
  - 删除后立即刷新
- detail 页已具备最小可用性：
  - 整体可滚动
  - transcript 长文本可完整查看
- transcript 层的数据结构、Repository、UseCase、detail 页状态机已落地
- `Sherpa-ONNX` 主线已接入：
  - `SherpaOnnxAsrEngine`
  - `SherpaOnnxEngineConfig`
  - `SherpaModelManager`
  - `SherpaAssetInstaller`
  - `GetAsrAvailabilityUseCase`
  - `AsrAvailabilityStatus`
  - `AsrFailureReason`
- Sherpa 中文模型已固定并打入 assets：
  - `sherpa-onnx-paraformer-zh-2023-09-14`
  - `model.int8.onnx`
  - `tokens.txt`
- APK 已验证包含：
  - Sherpa assets
  - `libsherpa-onnx-jni.so`
  - `libonnxruntime.so`
- transcript 性能与可读性最小增强已接入：
  - `TranscriptPerformanceMetrics`
  - 分段耗时日志
  - 规则式最小标点恢复
  - 原始 transcript 与处理后 transcript 并存
- AI 候选层与 `feature-review` 最小闭环已落地
- detail / review 可见文案已完成首轮去工程态收敛，用户侧不再展示 `Transcript` / `Review` / `AI 标题` / `引擎不可用` 这类实现层措辞

## 当前最关键的现实结论
- 平台 recognizer / 文件注入转写路线已退出正式主线
- transcript 正式主线已切到 `Sherpa-ONNX`
- 当前代码已具备：
  - 模型可用性判断
  - 模型安装与完整性检查
  - 手动触发本地中文转写
  - 明确失败分型
  - 最小标点恢复与性能指标
- 但 Sherpa 主线仍应视为“已接通、待持续真机验证”的阶段：
  - 需要继续观察多机型兼容性
  - 需要继续观察速度与识别质量

## 当前推荐技术路线
- 正式主线：`Sherpa-ONNX`
- 不再维护为正式主线：
  - `SpeechRecognizer + EXTRA_AUDIO_SOURCE`
  - `Vosk`
  - `whisper.cpp`
  - ML Kit / 云转写

## 新对话必须遵守的工程约束
- 必须继续遵守 `Doc 01` 的模块边界
- `feature-*` 不得直接依赖 DAO、文件系统实现类、平台录音/播放/ASR 实现类
- 优先保住：
  - 主记录存在
  - 音频可回放
  - 历史页可见
- transcript / AI / review 失败都不能反向破坏主记录
- 不要把 review 逻辑塞回 detail 页
- 不要把文本后处理、标点恢复逻辑混进 `SherpaOnnxAsrEngine`
- 必须保留：
  - 原始 transcript
  - 处理后 transcript
- 不要在没有任务文档授权时扩展到：
  - RAG
  - 云同步
  - 自动后台任务
  - 知识库解释

## 当前最重要的已知架构债
- transcript 写入、`processing_status`、`transcript_version` 已通过 `TranscriptionWorkflowRepository` 完成最小事务收口
- AI 候选写入、AI 快照回写、`review_status = unreviewed` 已通过 `AiCandidateWorkflowRepository` 完成最小事务收口
- `feature-detail` 已通过 `GetDreamDetailStateUseCase` 完成第一步收薄，后续不应重新横向堆 repository
- detail / review 仍是最小 UI 闭环，后续应优先补空态、错误态、长文本和候选确认交互，而不是回退到工程占位说明
- Sherpa transcript 性能指标当前只做本地日志，不做持久化
- 当前标点恢复只是规则式最小实现，可读性提升有限
- 长音频当前通过“时长上限 + timeout”保护，不是最终形态
- 历史页删除当前是最小可用删除，不含恢复、回收站、批量管理

## P1 后续问题
- 用户反馈 Codex 压缩上下文时反复出现 `stream url connection` 问题。该问题在当前 DreamQuick 主线任务完成验收后再处理；除非后续有 app 内复现证据，否则先按 Codex/网络/上下文压缩链路问题排查，不要误判为 DreamQuick App 内部功能缺陷。
- 已有第一版排查记录：`工程prd/P1_codex_stream_url_connection_diagnostics.md`。目前证据显示失败 endpoint 是 `/backend-api/codex/responses/compact`，失败请求约 0.9-1.0 MB / 20-23 万 tokens，并经由 `127.0.0.1:7897` 的 Clash Verge / mihomo 代理链路。

## 新对话建议启动模板
可直接把下面这段发给新对话：

“先阅读 `@工程prd/NEXT_CHAT_BOOTSTRAP.md`、`@工程prd/IMPLEMENTATION_STATUS.md`、`@工程prd/Doc 01-android_项目模块依赖图与模块职责清单_v_0.md`、`@工程prd/Doc_02_数据与接口契约_v_0.md`，再根据本轮任务阅读对应契约文档。请严格遵守模块边界，不要自由扩展到未授权层级。当前 transcript 正式主线已切到 Sherpa-ONNX，历史页删除、detail 滚动、transcript 性能指标与最小标点恢复已落地，detail / review 可见文案已完成首轮去工程态收敛。”
