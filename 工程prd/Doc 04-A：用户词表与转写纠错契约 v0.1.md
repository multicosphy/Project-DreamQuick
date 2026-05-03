# Doc 04-A：用户词表与转写纠错契约 v0.1

## 1. 文档目的

本文件只解决一个问题：

**如何通过“用户词表 + 最小纠错层”提升 transcript 的可读性和个人化准确率。**

本文件不讨论 AI 标签、RAG、自动解释，也不讨论云端同步。

---

## 2. 为什么现在要做用户词表

当前 transcript 主线已经可以：
- 本地转写
- 输出真实文本
- 做最小标点恢复

但真机反馈已经暴露出两个现实问题：
- 吐字不清时准确率明显下降
- 常见私人词汇、专有名词、口头表达容易识别错

这些问题如果现在不处理，后续 AI 候选层和解释层都会建立在不稳定文本上。

因此用户词表的定位非常明确：

**先提升 transcript 质量，再为 AI 提供更干净的输入。**

---

## 3. 本阶段范围

### 3.1 本阶段允许新增
- `UserLexiconItem`
- `LexiconRepository`
- `LexiconCorrector`
- `ApplyLexiconCorrectionUseCase`
- 词表管理最小 UI
- 在 transcript 后处理链中接入用户词表

### 3.2 本阶段禁止新增
- 标签知识库
- RAG 检索
- 自动解释
- 多用户共享词表
- 云端词表同步

---

## 4. 设计原则

### 4.1 用户词表优先服务于“纠错”，不是“解梦”
当前阶段，用户词表不直接承担象征意义解释，只承担：
- 人名纠错
- 地名纠错
- 专有名词纠错
- 常用短语规范化

### 4.2 用户词表不覆盖原始 transcript
用户词表应用后，只影响：
- `transcript_text_normalized`
- 后续 AI 候选输入

不回写覆盖原始 transcript。

### 4.3 用户词表要简单易维护
当前阶段不做复杂词库管理系统，只做：
- 增加
- 修改
- 删除
- 启用/停用（可选）

### 4.4 词表纠错必须是独立层
不要把纠错逻辑写进 Sherpa 引擎本体。

---

## 5. 数据结构契约

## 5.1 UserLexiconItem

### 字段定义
- `id: String`
- `phrase: String` —— 用户最终希望看到的标准词
- `normalizedPhrase: String`
- `aliases: List<String>` —— 可选，常见误识别或口语变体
- `category: String` —— `person` / `place` / `organization` / `custom`
- `enabled: Boolean`
- `weight: Float` —— 当前阶段可选，默认 1.0
- `createdAt: Long`
- `updatedAt: Long`

### 说明
当前阶段 `aliases` 可以先简化为一个字符串列表或 JSON 存储，不要求复杂匹配图。

---

## 5.2 Transcript 与词表关系

### 当前阶段要求
用户词表作用于：
- `transcript_text_normalized`
- 后续 AI 候选输入文本

### 当前阶段不要求
- 重新生成 `transcript_text` 原始值
- 对历史 transcript 自动全量回填重算

---

## 6. Repository 契约

## 6.1 LexiconRepository

### 职责
管理用户私有词表。

### 必须暴露的能力
- `add(item)`
- `update(item)`
- `delete(id)`
- `listAll()`
- `listEnabled()`
- `search(query)`

### 当前阶段不负责
- 云同步
- 词频学习
- 自动推荐新词

---

## 7. 基础能力接口契约

## 7.1 LexiconCorrector

### 职责
将 transcript 文本根据用户词表进行最小纠错。

### 必须暴露的能力
- `correct(rawText, lexicon): CorrectedTextResult`

### CorrectedTextResult 建议字段
- `correctedText: String`
- `appliedReplacements: List<AppliedReplacement>`

### AppliedReplacement 建议字段
- `from: String`
- `to: String`
- `position: Int?`

### 说明
当前阶段不用做复杂 NLP，只需支持最小规则替换。

---

## 8. UseCase 契约

## 8.1 ApplyLexiconCorrectionUseCase

### 职责
在 transcript 后处理链中调用用户词表纠错。

### 当前阶段推荐位置
它应位于：
- 标点恢复之后
- AI 候选层之前

原因：
先让文本成句，再做词级修正，最后把更干净的文本交给 AI。

---

## 9. 页面层契约

## 9.1 设置页/词表管理页（最小版）

### 当前阶段只需支持
- 查看已有词条
- 新增词条
- 删除词条
- 修改标准词
- 修改 alias（可选）

### 当前阶段不要求
- 导入导出
- 分组排序
- 推荐词条
- 复杂筛选

---

## 10. 验收标准

1. 用户可以新增、修改、删除词表项。
2. transcript 后处理链能应用用户词表纠错。
3. 原始 transcript 不被覆盖。
4. 修正后的文本可作为后续 AI 候选输入。
5. 当前阶段不引入云同步和复杂推荐。

---

# 附录 A：Cursor Prompt（Doc 04-A）

请根据《Doc 04-A：用户词表与转写纠错契约 v0.1》实现最小用户词表能力。

要求：
1. 只做用户词表与 transcript 纠错，不扩展到 AI / RAG / 云同步。
2. 原始 transcript 不能被覆盖。
3. 用户词表只需支持最小 CRUD。
4. 纠错层必须独立于 Sherpa 引擎。
5. 输出格式：
   - 本轮目标
   - 受影响模块
   - 新增实体/仓储/用例/页面清单
   - 依赖关系说明
   - 风险点
   - 验收标准
   - 文件级改动建议

---
