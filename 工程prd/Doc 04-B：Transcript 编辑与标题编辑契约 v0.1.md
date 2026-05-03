# Doc 04-B：Transcript 编辑与标题编辑契约 v0.1

## 1. 文档目的

本文件只解决两个问题：

1. 用户如何修正 transcript 文本。
2. 用户如何编辑每条梦记录的标题，而不是操作底层音频文件名。

本文件不讨论标签体系、RAG、云端版本同步。

---

## 2. 核心产品判断

### 2.1 用户操作的是“梦记录”，不是“录音文件”

因此当前阶段不应提供“重命名录音文件”的技术式交互，而应提供：

**编辑梦记录标题（Dream Entry Title）**

### 2.2 transcript 编辑是产品核心能力

当前 transcript 仍可能有误识别，因此“用户修改文本”不是附加能力，而是当前阶段非常重要的主能力。

---

## 3. 本阶段范围

### 3.1 本阶段允许新增

- `transcript_text_edited`
- `title_user` 或统一 `title_final`
- Transcript 编辑 UI
- 标题编辑 UI
- `UpdateTranscriptUseCase`
- `UpdateDreamTitleUseCase`

### 3.2 本阶段禁止新增

- 协同编辑
- 编辑历史 diff UI
- 云端版本同步
- 自动标题重写建议系统

---

## 4. 数据结构契约

## 4.1 transcript 三层语义

建议至少明确这三层中的两层：

- `transcript_text_raw`：Sherpa 原始输出
- `transcript_text_normalized`：后处理输出
- `transcript_text_edited`：用户最终修正版

### 当前阶段建议

如果不想一次性改太多，至少补：

- raw
- edited

并把 normalized 作为内部处理中间层保留或映射。

---

## 4.2 标题字段语义

建议明确：

- `title_ai`：系统候选标题
- `title_final`：用户最终标题

当前阶段如果 AI 标题还不成熟，也可以允许：

- 默认时间标题
- 用户手动编辑为最终标题

---

## 5. UseCase 契约

## 5.1 UpdateTranscriptUseCase

### 职责

保存用户修正后的 transcript。

### 原则

- 不覆盖原始 transcript
- 修改应落到 final/edited 层
- 后续 AI 读取优先用用户修正版

---

## 5.2 UpdateDreamTitleUseCase

### 职责

保存用户编辑后的梦记录标题。

### 原则

- 不要求用户每次录音结束立即命名
- 可在详情页和历史页中修改
- 历史页显示的是用户最终标题或系统默认标题

---

## 6. 页面层契约

## 6.1 详情页

### 当前阶段必须支持

- 编辑标题
- 编辑 transcript 文本
- 保存修改
- 明确区分“未保存”和“已保存”状态

### 当前阶段不要求

- 多版本文本对比
- 撤销/重做系统

---

## 6.2 历史页

### 当前阶段建议支持

- 查看标题
- 修改标题快捷入口（轻量）

### 当前阶段不建议支持

- 在历史页直接编辑 transcript 正文

原因：
transcript 编辑属于重操作，应放在详情页。

---

## 7. 一致性规则

### 7.1 AI 候选层未来读取逻辑

后续如果进入 AI 候选层，应按以下优先级读取文本：

1. `transcript_text_edited`
2. `transcript_text_normalized`
3. `transcript_text_raw`

### 7.2 标题显示优先级

建议：

1. `title_final`
2. `title_ai`
3. 默认时间标题

---

## 8. 验收标准

1. 用户可以在详情页编辑并保存 transcript。
2. 用户可以在详情页编辑并保存标题。
3. 原始 transcript 不被覆盖。
4. 历史页展示的是用户最终标题或合理默认标题。
5. 当前阶段不引入复杂版本管理。

---

# 附录 B：Cursor Prompt（Doc 04-B）

请根据《Doc 04-B：Transcript 编辑与标题编辑契约 v0.1》实现最小编辑能力。

要求：

1. 用户操作的是梦记录标题，不是底层音频文件名。
2. transcript 编辑不得覆盖原始 transcript。
3. 详情页支持标题与 transcript 文本编辑。
4. 历史页只支持轻量标题修改，不直接编辑正文。
5. 输出格式：
  - 本轮目标
  - 受影响模块
  - 新增字段/用例/页面改造清单
  - 依赖关系说明
  - 风险点
  - 验收标准
  - 文件级改动建议

---

