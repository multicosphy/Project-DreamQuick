# Doc 03.5-G：Transcript 性能优化与标点恢复契约 v0.1

## 1. 文档目的

本文件只解决两个问题：

1. 当前本地中文转写速度偏慢，如何做最小性能优化与阶段性 profiling。
2. 当前 transcript 没有标点，如何先做不依赖大模型的可读性增强。

本文件不讨论 AI 标签、RAG 或云端增强。

---

## 2. 当前问题定义

根据真机测试，当前 transcript 层已具备：
- 可真实转写
- UI 流畅
- 手机不发热

但也暴露出两个真实问题：
- 10 多秒语音需要 10 多秒才能返回 transcript
- transcript 没有标点，可读性差

因此本阶段目标是：

**先让 transcript 更快、更容易读，而不是先追求更复杂智能能力。**

---

## 3. 本阶段范围

### 3.1 本阶段允许新增
- 转写链路耗时埋点
- 分段性能日志
- TranscriptPerformanceMetrics
- PunctuationRestorer
- 最小文本后处理器
- 用户词表纠错入口（仅预留或最小接入）

### 3.2 本阶段禁止新增
- RAG
- AI 标签抽取
- 云端转写
- 多模型切换
- 自动后台转写
- 大模型生成式润色

---

## 4. 设计原则

### 4.1 先观测，再优化
在没有分段耗时数据前，不要盲目优化模型或参数。

### 4.2 标点恢复优先于复杂语言增强
当前阶段最影响可读性的不是“语言理解不深”，而是“没有基本分句”。

### 4.3 后处理必须独立于 ASR 引擎
Sherpa 负责出原始 transcript，后处理负责：
- 文本清洗
- 标点恢复
- 最小词表纠错

不要把这些规则混写进 Sherpa 引擎实现中。

---

## 5. 性能观测契约

## 5.1 TranscriptPerformanceMetrics

### 建议字段
- `modelPreparationMs`
- `audioDecodeMs`
- `resampleMs`
- `inferenceMs`
- `normalizationMs`
- `totalMs`
- `audioDurationMs`
- `realTimeFactor`

### 说明
`realTimeFactor = totalMs / audioDurationMs`

这能让你量化：
- 是模型慢
- 是解码慢
- 还是整体都慢

---

## 5.2 当前阶段至少要采集的耗时段
- 模型准备耗时
- 音频预处理耗时
- Sherpa 推理耗时
- 文本后处理耗时
- 总耗时

### 当前阶段不要求
- 上报到远端
- 埋点平台接入

日志打印或本地调试可见即可。

---

## 6. 标点恢复契约

## 6.1 PunctuationRestorer

### 职责
在不依赖大模型的前提下，为 transcript 增加最基本可读性。

### 当前阶段允许的实现路线
- 规则式分句
- 轻量标点恢复模型
- 简单停顿/长度启发式

### 当前阶段禁止
- 引入大模型生成式改写
- 做语义解释
- 混入标签推断

---

## 6.2 当前阶段建议的最小目标
至少做到：
- 句末添加基本句号/问号
- 长句按最小规则断开
- 连续空白和重复空格清理

### 当前阶段不要求
- 非常优美的书面化表达
- 复杂标点精修
- 多语言高级格式化

---

## 7. 最小文本后处理契约

## 7.1 TextPostProcessor

### 当前阶段建议职责
- normalizeWhitespace
- restoreBasicPunctuation
- applyUserLexiconCorrections（可选）

### 当前阶段要求
这些能力不要放进 `SherpaOnnxAsrEngine` 本体里，而应作为独立后处理层。

---

## 8. 用户词表纠错（最小预留）

当前阶段可以不完整实现，但建议预留入口。

### 原因
你已经观察到：
- 吐字不清时效果明显下降
- 梦境内容往往包含高频私人词汇

后续用户词表能在不改动模型的情况下显著提升可用性。

### 当前阶段最小要求
允许先只保留接口，不做完整 UI。

---

## 9. 一致性规则

### 9.1 性能优化不能破坏 transcript 正确性

### 9.2 标点恢复不能覆盖原始 transcript
应保留：
- 原始 transcript
- 归一化 transcript

### 9.3 后处理失败不能让 transcript 整体消失
即使标点恢复失败，原始 transcript 仍应可见。

---

## 10. 当前阶段推荐的最小实现范围

本轮 Cursor 只允许实现：

### 性能侧
- 分段耗时采集
- `TranscriptPerformanceMetrics`
- 日志输出

### 文本侧
- `PunctuationRestorer`
- 最小 `TextPostProcessor`
- 标点恢复后的 transcript 展示

### 当前不要求
- 复杂模型压测
- 自动参数调优
- 云端评测系统
- AI 标签
- RAG

---

## 11. 验收标准

1. 能看到 transcript 各阶段耗时数据。
2. 能计算或至少推导出 real-time factor。
3. transcript 显示结果不再是完全无标点的一长串。
4. 后处理失败时仍保留原始 transcript。
5. 不因性能优化而破坏当前真机可用链路。

---

# 附录 B：Cursor Prompt 包（Doc 03.5-G）

## Prompt G1：实现 transcript 性能观测与标点恢复最小增强

你现在开始实现梦境速记 App 的 **transcript 性能优化与标点恢复最小增强**。

请严格遵守以下规则：

1. 本轮只做：
   - 分段耗时采集
   - TranscriptPerformanceMetrics
   - 最小标点恢复
   - 最小文本后处理
2. 本轮禁止：
   - AI 标签
   - RAG
   - 云端转写
   - 自动后台转写
   - 多模型切换
3. 不要把后处理逻辑混进 Sherpa 引擎实现里。
4. 必须保留原始 transcript，不允许只保留处理后文本。
5. 输出时请严格按以下结构：
   - 本轮目标
   - 受影响模块
   - 新增状态对象 / 工具类 / 指标对象清单
   - 依赖关系说明
   - 风险点
   - 验收标准
   - 文件级改动建议

---

## Prompt G2：对 transcript 性能与后处理实现做架构自检

请检查你刚刚输出的 transcript 性能优化与标点恢复方案或代码，重点检查：

1. 是否把后处理逻辑误写进 Sherpa 引擎本体
2. 是否丢失原始 transcript
3. 是否顺手把 AI / RAG 一起带进来了
4. 是否新增了过多复杂优化，超出“最小增强”范围
5. 是否破坏了当前真机可用链路

请输出：
A. 问题清单
B. 严重级别
C. 修复建议
D. 最应该先修的 3 个点

