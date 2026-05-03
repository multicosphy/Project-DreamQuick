# Doc 03.5-B：真实转写接入契约 v0.1

## 1. 文档目的

本文件只解决：如何把当前 transcript 层从 “Stub 可运行” 升级为 “真实可用”。

目标只有三个：

1. detail 页能手动触发真实转写
2. 用户能看到真实文本结果
3. transcript 失败不影响主记录与音频回放

本文件不讨论 AI 候选、RAG、云转写和自动后台任务。

---

## 2. 本阶段范围

### 2.1 本阶段允许新增或替换
- `RealAsrEngine`（真实实现）
- `AsrConfig`
- transcript 文本清洗层（最小版）
- detail 页手动触发真实转写

### 2.2 本阶段禁止新增
- AI 标签
- AI 摘要
- RAG
- 云转写
- WorkManager
- 自动后台转写调度
- 多轮重试系统

### 2.3 本阶段目标链路

**进入详情页 → 手动触发真实转写 → detail 页显示转写中 / 成功 / 失败 → 成功后展示真实 transcript 文本**

---

## 3. 设计原则

### 3.1 先要“真”，再要“准”
当前阶段的目标不是做到最优识别率，而是从 stub 过渡到真实可用。

### 3.2 transcript 失败不能影响音频回放
回放与转写必须解耦。

### 3.3 手动触发优先
在接入真实转写时，先保留手动触发，避免把调度、性能、失败恢复混在一起。

### 3.4 feature-detail 仍然不能直接依赖平台 ASR
不允许在 Screen / ViewModel 中直接接平台 ASR 类。

---

## 4. 基础能力接口契约

## 4.1 AsrEngine

### 当前阶段要求
保留统一接口，不改 feature 层调用方式。

### 必须返回
- `text`
- `normalizedText`
- `languageCode`
- `confidenceAvg`
- `engineType`
- `engineName`
- `status`
- `errorCode`

### 说明
可以替换底层实现，但不要改 UI 和 use case 层契约。

---

## 4.2 AsrConfig

### 作用
给真实转写提供最小配置。

### 建议字段
- `languageCode: String?`
- `preferOffline: Boolean`
- `maxDurationMs: Long?`
- `enableNormalization: Boolean`

### 当前阶段要求
只保留最小配置，不做复杂调优面板。

---

## 5. UseCase 契约

## 5.1 TranscribeDreamUseCase

### 当前阶段要求
保持现有对外接口不变，只替换底层 `AsrEngine` 为真实实现。

### 说明
这一步非常重要：
**不要因为换成真实 ASR 就把整个 use case 或 ViewModel 推翻。**

---

## 6. 文本清洗层（最小版）

## 6.1 当前阶段允许做的清洗
- 去掉明显连续空白
- 合并过短停顿
- 最小标点修复
- 保留原始文本和 normalized 文本两份

### 当前阶段禁止做的清洗
- 梦意象推理
- 标签抽取
- 复杂纠错
- 解释增强

---

## 7. 页面层输入输出契约

## 7.1 Detail 页

### 当前阶段必须支持
- 显示 transcript 当前状态
- 手动触发真实转写
- 失败后手动重试
- 成功后展示 transcript 文本

### 当前阶段不要求
- transcript 编辑器
- transcript diff 比较
- 版本切换 UI

---

## 8. 一致性规则

### 8.1 真实转写接入不能改变主记录保存语义
不能因为真实 ASR 接入，就回退成“先建草稿再说”。

### 8.2 真实转写实现替换不能突破抽象层
如果 Cursor 因为接真实 ASR 而让 feature-detail 直接依赖平台实现，视为架构错误。

### 8.3 transcript 失败仍不影响历史页可见性

---

## 9. 当前阶段推荐的最小实现范围

本轮 Cursor 只允许实现：

### 基础能力层
- `RealAsrEngine`
- `AsrConfig`
- 最小文本清洗逻辑

### 领域层
- 保持 `TranscribeDreamUseCase` 对外契约不变

### UI 层
- detail 页展示真实 transcript 文本
- detail 页重试按钮

### 当前不要求
- 自动转写
- 后台任务
- 更复杂失败恢复
- AI 候选
- RAG

---

## 10. 验收标准

1. 用户在 detail 页可以手动触发真实转写。
2. 转写成功后能看到真实文本，不再只是 stub 占位。
3. 转写失败后 detail 页能明确提示并允许重试。
4. feature-detail 没有直接依赖平台 ASR。
5. 回放能力不受 transcript 成败影响。

---

# 附录 B：Cursor Prompt 包（Doc 03.5-B）

## Prompt B1：将 transcript 层从 Stub 升级为真实可用

你现在开始把梦境速记 App 的 transcript 层从 Stub 升级为真实可用版本。

请严格遵守以下规则：

1. 本轮只做真实转写接入，不要扩展到 AI 候选、RAG、云同步、自动后台任务。
2. 保持 `AsrEngine` 抽象不变，不允许让 feature-detail 直接依赖平台 ASR。
3. 保持 `TranscribeDreamUseCase` 对外契约尽量不变，只替换底层实现。
4. 本轮只要求：
   - detail 页手动触发转写
   - 成功后展示真实 transcript 文本
   - 失败后可重试
5. 本轮禁止：
   - 自动转写
   - WorkManager
   - 云转写
   - AI 标签生成
   - RAG
6. 输出时请严格按以下结构：
   - 本轮目标
   - 受影响模块
   - 新增/替换的抽象或实现清单
   - 依赖关系说明
   - 风险点
   - 验收标准
   - 文件级改动建议

---

## Prompt B2：对真实转写接入做架构自检

请检查你刚刚输出的真实转写接入方案或代码，重点检查：

1. feature-detail 是否直接依赖平台 ASR
2. 替换真实 ASR 时是否破坏了 use case / ViewModel 契约
3. transcript 失败是否会影响主记录或回放
4. 是否把 AI / RAG 顺手一起加进来了
5. 文本清洗是否越界到标签或解释层

请输出：
A. 问题清单
B. 严重级别
C. 修复建议
D. 最应该先修的 3 个点

