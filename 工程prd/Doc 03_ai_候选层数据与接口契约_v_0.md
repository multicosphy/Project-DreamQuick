# Doc 03：AI 候选层数据与接口契约 v0.1

## 1. 文档目的

本文件只定义“AI 候选层”的数据与接口契约。

目标只有三个：

1. 在现有 transcript 层之上，生成结构化 AI 候选结果。
2. 让用户在 review 页做“确认 / 删除 / 修改”，而不是从零填写。
3. 为后续 RAG 解释增强预留接口，但不在本阶段接入。

本文件不讨论云端 RAG、梦意象知识库检索、自动解释生成，也不讨论多轮 Agent 编排。

---

## 2. 本阶段范围

### 2.1 本阶段允许新增
- `dream_ai_result`
- `AiResultRepository`
- `AiPostProcessor`
- `AiCandidateTag`
- `AiCandidateSummary`
- `AiCandidateTitle`
- `GenerateAiCandidatesUseCase`
- `ConfirmReviewUseCase`
- `feature-review`

### 2.2 本阶段禁止新增
- `dream_tag` 正式标签字典全量体系（可只做最小绑定结构）
- `dream_entry_tag_cross_ref` 全量扩展实现
- `dream_motif` 独立知识图谱化实现
- RAG
- 梦意象知识库检索
- 云端增强分析
- 自动解释长文本
- 多轮 Agent
- 自动后台 AI 调度系统

### 2.3 本阶段目标链路

**主记录已保存 → transcript 已可用 → 手动触发 AI 候选生成 → review 页展示标题/摘要/标签候选 → 用户确认或删改 → final 层落盘**

当前阶段推荐“手动触发候选生成”，而不是录完自动生成。

---

## 3. 设计原则

### 3.1 AI 层是候选层，不是真相层
AI 输出永远是候选，不直接等同于用户最终结果。

### 3.2 用户确认层必须存在
任何标题、摘要、标签，在进入 final 字段前必须经过用户确认或明确选择“暂不处理”。

### 3.3 AI 失败不能影响主记录和 transcript
如果 AI 候选生成失败：
- 梦记录仍存在
- transcript 仍存在
- review 页可显示“未生成候选”或“生成失败，可重试”

### 3.4 当前阶段不做解释型 AI
当前阶段只做：
- 标题候选
- 摘要候选
- 标签候选

不做：
- 原因解释
- 心理学解读
- 梦意象知识增强
- RAG 检索回答

### 3.5 当前阶段优先本地可控实现
当前阶段允许 AI 候选由：
- 规则引擎
- 模板
- 轻量本地模型
- 假实现/stub

生成，但 feature 层不能感知底层实现差异。

---

## 4. 新增数据表设计

## 4.1 dream_ai_result

### 表作用
存储某条梦记录的一次 AI 候选输出结果，可多版本并存。

### 字段定义
- id: String，主键
- dream_entry_id: String，外键 -> dream_entry.id
- version: Int
- title_candidate: String?
- summary_candidate: String?
- emotion_candidates_json: String
- character_candidates_json: String
- scene_candidates_json: String
- motif_candidates_json: String
- model_type: String，`rule` / `local_model` / `cloud_model` / `stub`
- model_name: String
- status: String，`success` / `partial` / `failed`
- error_code: String?
- created_at: Long

### 约束
- `(dream_entry_id, version)` 唯一
- 一个 dream_entry 可拥有多条 ai_result 版本

### 索引建议
- unique(dream_entry_id, version)
- index(dream_entry_id)
- index(status)
- index(created_at)

### 说明
当前阶段允许只实现 3 类标签：
- 情绪 emotion
- 人物 character
- 场景 scene

`motif_candidates_json` 可先作为可选字段保留，不要求真正发挥作用。

---

## 5. 对现有主表的最小协同调整

## 5.1 dream_entry
建议补齐或启用以下字段：
- `title_final`
- `title_ai`
- `summary_final`
- `summary_ai`
- `review_status`
- `ai_result_version`

### 说明
- `title_ai` / `summary_ai`：用于存最新 AI 候选快照（方便历史页/详情页读取）
- `title_final` / `summary_final`：用户最终确认结果
- `review_status`：反映是否确认过
- `ai_result_version`：指向当前采用的候选结果版本

### 推荐 review_status 取值
- `unreviewed`
- `partial`
- `confirmed`

---

## 6. 候选对象契约

## 6.1 AiCandidateTag

### 字段定义
- value: String
- type: String，`emotion` / `character` / `scene` / `motif`
- confidence: Float
- sourceSpanStart: Int?
- sourceSpanEnd: Int?
- confirmed: Boolean

### 说明
当前阶段 `confirmed` 仅代表 UI 层已选择，不代表已进入最终标签体系。

---

## 6.2 AiCandidateTitle

### 字段定义
- value: String
- confidence: Float?
- generatedBy: String

---

## 6.3 AiCandidateSummary

### 字段定义
- value: String
- confidence: Float?
- generatedBy: String

---

## 6.4 AiExtractionResult

### 字段定义
- titleCandidate: AiCandidateTitle?
- summaryCandidate: AiCandidateSummary?
- emotionCandidates: List<AiCandidateTag>
- characterCandidates: List<AiCandidateTag>
- sceneCandidates: List<AiCandidateTag>
- motifCandidates: List<AiCandidateTag>
- modelType: String
- modelName: String
- status: String
- errorCode: String?

---

## 7. Repository 接口契约

## 7.1 AiResultRepository

### 职责
负责 ai_result 版本存储与读取。

### 必须暴露的能力
- `saveAiResult(dreamEntryId, aiResultData)`
- `getLatest(dreamEntryId)`
- `getVersion(dreamEntryId, version)`
- `listVersions(dreamEntryId)`
- `getNextVersion(dreamEntryId)`
- `setLatestVersion(dreamEntryId, version)`

### 不负责
- 真正生成 AI 候选
- 用户确认逻辑

---

## 7.2 DreamRepository 协同新增能力

当前阶段建议补充：
- `updateAiSnapshot(dreamEntryId, titleAi, summaryAi, aiResultVersion)`
- `updateFinalReview(dreamEntryId, titleFinal, summaryFinal, reviewStatus)`
- `updateReviewStatus(dreamEntryId, reviewStatus)`

原因：
AI 候选层需要修改主记录中的快照和 final 字段，但不应绕过 DreamRepository。

---

## 8. 基础能力接口契约

## 8.1 AiPostProcessor

### 职责
抽象 transcript → AI 候选结果 的处理能力。

### 必须暴露的能力
- `process(transcriptData): AiExtractionResult`

### 输入要求
当前阶段仅依赖：
- 最新 transcript 文本
- 可选 languageCode
- 可选用户词表（后续增强）

### 当前阶段实现要求
允许使用：
- stub 实现
- 规则引擎
- 模板式生成
- 轻量本地模型

但不允许 feature 层直接感知具体实现类型。

---

## 8.2 SymbolKnowledgeRetriever（仅预留）

### 作用
作为未来 RAG 检索入口的抽象接口。

### 当前阶段要求
只定义接口，不实现，不注入主链路。

### 必须暴露的能力
- `retrieveByTerms(...)`
- `retrieveByTranscript(...)`

### 当前阶段禁止事项
- 不要在 `GenerateAiCandidatesUseCase` 中调用它
- 不要让 feature-review 展示检索解释

---

## 9. UseCase 契约

## 9.1 GenerateAiCandidatesUseCase

### 职责
基于最新 transcript 生成一组 AI 候选结果。

### 推荐流程
1. 根据 dreamEntryId 读取最新 transcript
2. 如果无 transcript，则直接返回失败或 no-op
3. 调用 `AiPostProcessor.process(...)`
4. 生成 ai_result 新版本
5. 保存 `dream_ai_result`
6. 更新 `dream_entry.title_ai` / `summary_ai` / `ai_result_version`
7. 维持 `review_status = unreviewed`

### 约束
- 不允许创建或修改 transcript
- 不允许做 RAG 检索
- 不允许直接写 UI 状态

---

## 9.2 ConfirmReviewUseCase

### 职责
处理用户对 AI 候选的确认结果。

### 推荐输入
- dreamEntryId
- finalTitle
- finalSummary
- confirmedTags
- reviewStatus

### 推荐流程
1. 写入 `title_final` / `summary_final`
2. 更新 `review_status`
3. 将用户确认标签保存到最小 final 层结构

### 当前阶段建议
如果你们还不想完整引入 `dream_tag` 和 cross_ref，可先采用“轻量 final 标签 JSON”暂存策略，但必须明确这是过渡方案。

---

## 10. 页面层输入输出契约

## 10.1 Review 页

### 输入
- dreamEntry
- latestTranscript
- latestAiResult（可空）

### 必须支持的状态
- 尚未生成候选
- 候选生成中
- 候选生成成功
- 候选生成失败，可重试

### 必须展示的内容
- 标题候选
- 摘要候选
- 情绪标签候选
- 人物标签候选
- 场景标签候选

### 允许的动作
- 确认标题
- 编辑标题
- 确认摘要
- 编辑摘要
- 删除候选标签
- 补充新标签
- 稍后处理
- 保存本次确认结果

### 禁止动作
- review 页直接调用 AI 引擎
- review 页直接调用 DAO
- review 页展示 RAG 解释文本

---

## 10.2 Detail 页与 Review 页边界

### Detail 页职责
- 看主记录
- 看 transcript
- 触发 AI 候选生成入口
- 跳转到 review 页

### Review 页职责
- 看候选结果
- 确认和修正
- 保存 final 层

### 原则
不要让 detail 页直接承担 review 交互。

---

## 11. 状态流转契约

## 11.1 review_status

### 初始状态
- `unreviewed`

### 用户部分确认
- `partial`

### 用户明确确认完成
- `confirmed`

---

## 11.2 AI 候选生成状态
本阶段不新增全局 processing_status 枚举，而是允许通过：
- 最新 `dream_ai_result.status`
- 是否存在 `ai_result_version`
- review 页局部状态

来表达当前 AI 候选层状态。

### 说明
这样可以避免在当前阶段过早污染主记录状态机。

---

## 12. 一致性规则

### 12.1 transcript 是 AI 层前置条件
没有 transcript，不允许生成 AI 候选。

### 12.2 AI 失败不影响 transcript 存在
AI 失败时，主记录与 transcript 都必须可继续查看。

### 12.3 ai_result_version 只指向当前采用版本
UI 不允许自行推断“最新候选版本”。

### 12.4 AI 候选与用户最终结果不能混写
候选层写 `title_ai` / `summary_ai`，用户最终确认才写 `title_final` / `summary_final`。

---

## 13. 当前阶段推荐的最小实现范围

本轮 Cursor 只允许实现：

### 数据层
- `DreamAiResultEntity`
- `AiResultDao`
- `AiResultRepository`

### 领域层
- `AiCandidateTag`
- `AiCandidateTitle`
- `AiCandidateSummary`
- `AiExtractionResult`
- `AiPostProcessor`
- `GenerateAiCandidatesUseCase`
- `ConfirmReviewUseCase`

### UI 层
- `feature-review` 最小页面
- review 页状态对象
- 从 detail 页进入 review 页

### 当前不要求
- RAG
- 知识库
- 自动生成解释长文
- motif 正式知识图谱化
- 自动后台 AI 任务

建议先做“手动生成候选 + 手动确认”版本。

---

## 14. 为什么当前阶段不先做 RAG

因为当前最该验证的是：

1. transcript → candidate 的基础转换是否成立
2. review 页状态机是否清楚
3. 候选与 final 是否真正分离
4. 用户确认流是否顺手

RAG 属于“解释增强层”，不是“候选生成层”的必要前置条件。

因此当前阶段推荐路线是：

**先有候选 → 再有确认 → 最后再加解释增强**

---

# 附录 A：Cursor Prompt 包

## Prompt 01：实现 AI 候选层最小数据契约

你现在开始实现梦境速记 App 的 **AI 候选层最小闭环**。

请严格遵守以下规则：

1. 继续遵守《Doc 01》《Doc 02》《Doc 02-B》的模块边界与数据契约。
2. 本轮只实现 AI 候选层，不允许扩展到 RAG、梦意象知识库、云同步或自动解释。
3. 本轮允许新增：
   - `dream_ai_result`
   - `AiResultRepository`
   - `AiPostProcessor`
   - `AiCandidateTag`
   - `AiCandidateTitle`
   - `AiCandidateSummary`
   - `GenerateAiCandidatesUseCase`
   - `ConfirmReviewUseCase`
   - `feature-review`
4. 本轮禁止新增：
   - RAG
   - 知识库检索
   - 自动长文解释
   - 云端分析
   - 自动后台 AI 调度
5. AI 候选生成必须以 transcript 为输入前提。
6. AI 失败不能影响主记录和 transcript 的存在。
7. feature-review 不能直接依赖 DAO 或 AI 实现类。
8. 输出时请严格按以下结构：
   - 本轮目标
   - 受影响模块
   - 新增 Entity / Repository / UseCase / UI 状态对象清单
   - 依赖关系说明
   - 风险点
   - 验收标准
   - 文件级改动建议

---

## Prompt 02：实现 review 页状态机

请只围绕 `feature-review` 实现候选确认层，不要扩展到 RAG 或解释层。

要求：
1. review 页至少支持以下状态：
   - 尚未生成候选
   - 候选生成中
   - 候选生成成功
   - 候选生成失败，可重试
2. review 页展示：
   - 标题候选
   - 摘要候选
   - 情绪/人物/场景标签候选
3. review 页只通过 ViewModel 调用 use case，不得直接调用 AI 实现或 DAO。
4. 当前阶段不要展示知识库解释或梦意象来源。
5. 当前阶段不要把 review 逻辑塞回 detail 页。

请输出：
- review 页状态对象设计
- ViewModel 输入输出
- 受影响文件清单
- 可能违反分层的风险点

---

## Prompt 03：对 AI 候选层实现做架构自检

请扮演本项目的 Android 架构审查助手，检查你刚刚输出的 AI 候选层方案或代码，检查维度只包括：

1. 是否违反模块依赖边界
2. 是否有 feature-review 直接依赖 DAO 或 AI 实现
3. 是否让 AI 失败影响 transcript 或主记录可见性
4. 是否混淆 AI 候选与用户最终结果
5. 是否偷偷把 RAG、云端分析、解释层一起做了
6. 是否让 UI 自己推断 ai_result 最新版本

请输出：
A. 问题清单
B. 严重级别（High / Medium / Low）
C. 修复建议
D. 最应该先修的 3 个点

---

## Prompt 04：当 Cursor 开始把 AI 候选层做过头时的收束 Prompt

停止继续扩展功能。

你当前任务只实现 AI 候选层，不是实现完整梦境解释系统。

请删除或推迟以下内容：
- RAG
- 梦意象知识库检索
- 云端增强分析
- 自动解释长文
- 多轮 Agent
- 自动后台 AI 调度

请把当前方案收缩为：
**transcript 已存在 + 手动生成候选 + review 页确认 + final 层写回**

并解释你删掉了哪些扩展，以及为什么删掉。

---

## Prompt 05：给 Cursor 的禁止事项模板（AI 候选层专用）

请严格禁止以下行为：

1. 不要在 feature-review 中直接调用 AI 引擎实现。
2. 不要让 feature-review 直接依赖 ai_result DAO。
3. 不要在本轮加入 RAG、知识库检索、解释层。
4. 不要让 AI 失败影响 transcript 或主记录显示。
5. 不要让 AI 候选直接覆盖用户 final 字段。
6. 不要在本轮加入自动后台 AI 任务系统。
7. 如果某处契约不明确，请先提出最小接口建议，而不是自由发挥扩展实现。

