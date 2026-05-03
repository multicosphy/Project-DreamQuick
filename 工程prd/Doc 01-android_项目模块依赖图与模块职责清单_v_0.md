# Android 项目模块依赖图与模块职责清单 v0.1

## 1. 文档目的

这份文档不是给产品讨论用的，而是给工程实施和 Cursor 执行用的。

目标只有三个：

1. 明确项目应该拆成哪些模块。
2. 明确每个模块负责什么、不负责什么。
3. 明确模块之间允许怎样依赖，避免 Cursor 生成跨层耦合代码。

本文件只解决“工程骨架”问题，不讨论页面细节和数据库字段细节。

---

## 2. 为什么必须拆文档，而不是给 Cursor 一个总 PRD

结论：必须拆。

原因不是“文档长就一定不好”，而是 Cursor 在面对一个混合了产品目标、交互说明、数据库、AI 设计、技术路线的大文档时，容易出现以下问题：

第一，它抓不到当前任务真正相关的边界。

第二，它会把产品描述误翻译成代码职责，导致 UI、AI、存储、调度混写。

第三，它会在没有明确依赖约束时，直接把逻辑写进页面层或 ViewModel。

因此后续应采用“文档包”结构，而不是单一总文档。

---

## 3. 推荐的 Cursor 文档包拆分方式

建议拆成 5 份核心文档：

### Doc 00：一页式总览
只保留：
- 产品一句话定义
- MVP 目标
- 技术主原则
- 本地/云端边界
- 当前开发阶段

作用：帮助 Cursor 知道它在做什么产品，但不承载细节。

### Doc 01：模块依赖图与模块职责清单
即本文件。

作用：约束目录结构、依赖方向、模块边界。

### Doc 02：数据与接口契约
内容包括：
- 数据表结构
- Repository 接口
- DTO / Entity / Domain Model 定义边界
- 状态枚举

作用：避免 Cursor 每轮生成不同字段与不同接口。

### Doc 03：页面状态机与交互契约
内容包括：
- 页面目标
- UI 状态
- 用户动作
- 成功/失败/空状态
- 页面不应承载的逻辑

作用：防止 Cursor 把业务写进 UI。

### Doc 04：Cursor 任务包
内容包括：
- 本次任务目标
- 修改范围
- 禁止改动范围
- 验收标准
- 回归检查项

作用：让 Cursor 一次只做一小块，减少发散。

### Doc 05：AI / RAG 增强设计（后续）
内容包括：
- 标签体系
- 梦意象知识库结构
- 检索接口
- 本地标签抽取与云端解释增强边界

作用：避免一开始把 RAG 误接到主链路里。

---

## 4. Android-first 工程总原则

### 4.1 工程分层原则
项目采用三层主结构：

- Presentation：页面、状态、导航、ViewModel
- Domain：UseCase、领域规则、业务协调
- Data / Infra：数据库、文件系统、录音、ASR、AI、闹钟、设置

### 4.2 模块原则
每个模块必须满足：

1. 有清晰职责边界。
2. 可单独测试。
3. 依赖方向单向。
4. 不通过“偷引用”跨层访问实现细节。

### 4.3 MVP 原则
在任何时刻，以下主链路必须优先保证：

唤醒 / 进入 → 录音 → 本地保存 → 历史可见

转写、AI 标签、摘要、RAG 分析都可以失败或延迟，但不能影响上面这条链路。

---

## 5. 推荐模块划分总览

项目建议拆分为以下模块：

### 壳层模块
- app

### 通用核心模块
- core-common
- core-model
- core-ui

### 基础能力模块
- core-database
- core-datastore
- core-security
- core-audio
- core-alarm
- core-asr
- core-ai

### 功能模块
- feature-home
- feature-wake
- feature-record
- feature-review
- feature-detail
- feature-history
- feature-settings

### 可选扩展模块
- sync-optional
- ai-rag-optional（后续可拆）

---

## 6. 模块依赖关系（文字版）

### 6.1 允许的依赖方向

#### app
可以依赖：
- 所有 feature 模块
- 必要的 core 模块

作用：组装应用，不承载业务细节。

#### feature-* 模块
可以依赖：
- core-ui
- core-model
- domain 接口（若单独抽出）
- 对应 repository/usecase 暴露接口

不应依赖：
- 其他 feature 的实现细节
- 数据库 DAO
- 文件系统实现类
- AI/ASR/Audio 的具体实现类

#### core-ai / core-asr / core-audio / core-alarm / core-security / core-database / core-datastore
可以依赖：
- core-common
- core-model

不应依赖：
- 任何 feature 模块

#### core-ui
可以依赖：
- core-common
- core-model

不应依赖：
- 业务模块实现
- DAO
- 设备能力实现

### 6.2 绝对禁止的依赖

1. feature-record 直接依赖 Room DAO。
2. feature-review 直接操作 AI 引擎实现类。
3. feature-home 直接读写 AlarmManager。
4. feature-detail 直接操作音频文件系统路径。
5. core-ai 依赖 feature-review。
6. core-asr 依赖 feature-record。

如果 Cursor 生成了上述结构，应视为架构错误，而不是“能跑就行”。

---

## 7. 各模块职责清单

### 7.1 app

#### 职责
- Application 入口
- DI 初始化
- 全局导航组装
- 主题与全局配置
- 将多个 feature 模块装配为一个完整 App

#### 不负责
- 业务规则
- 录音逻辑
- AI 逻辑
- 数据库读写细节

---

### 7.2 core-common

#### 职责
- 通用工具
- Result / Error 封装
- 时间与格式工具
- 公共常量
- Dispatcher / Logger 抽象

#### 不负责
- 业务模型
- UI
- 数据库

---

### 7.3 core-model

#### 职责
- 领域模型定义
- 枚举定义
- 轻量 DTO / VO / 状态对象

示例：
- DreamEntrySummary
- TranscriptData
- AiCandidateTag
- ProcessingStatus
- ReviewStatus

#### 不负责
- 持久化实现
- 页面逻辑

---

### 7.4 core-ui

#### 职责
- 公共 Compose 组件
- 公共主题、颜色、字体、间距
- 通用页面 Scaffold
- 标签胶囊、加载态、空态、错误态组件

#### 不负责
- 任何具体业务页面逻辑
- 数据读写

---

### 7.5 core-database

#### 职责
- Room Database
- DAO
- Entity 定义
- 类型转换器
- FTS 索引实现
- 本地查询实现

#### 不负责
- ViewModel
- 页面事件
- 直接面向 UI 的返回结构

说明：
该模块只负责“怎么存”和“怎么查”，不负责“为什么查”。

---

### 7.6 core-datastore

#### 职责
- 用户轻量设置持久化
- 开关项、主题项、语言项、本地/云端偏好

#### 不负责
- 复杂业务数据
- 音频文件
- 梦记录实体

---

### 7.7 core-security

#### 职责
- 生物识别锁封装
- 本地加密工具封装
- 密钥管理抽象
- 删除与导出前安全校验

#### 不负责
- 页面呈现
- 业务决策

---

### 7.8 core-audio

#### 职责
- 录音引擎抽象
- 录音控制器
- 音频文件保存
- 音频元数据读取
- 音频播放抽象
- unfinished recording 恢复扫描

#### 不负责
- 转写
- AI 标签
- 页面导航

#### 核心边界
core-audio 只关心“音频”，不关心“梦境业务语义”。

---

### 7.9 core-alarm

#### 职责
- 唤醒调度抽象
- Alarm 配置读写协调
- 权限状态检查
- 精确/非精确唤醒降级逻辑
- 唤醒触发事件派发

#### 不负责
- 录音页 UI
- 具体录音逻辑
- 梦数据保存

#### 核心边界
它负责“什么时候触发”，不负责“触发后具体业务细节”。

---

### 7.10 core-asr

#### 职责
- ASR 统一接口
- 平台识别引擎适配
- 可选 MLKit 识别引擎适配
- 识别结果标准化
- 文本清洗与用户词表后处理

#### 不负责
- 标签解释
- 梦意象分析
- 页面逻辑

#### 核心边界
它只负责“把音频变成文本”。

---

### 7.11 core-ai

#### 职责
- 标题生成
- 摘要生成
- 标签候选抽取
- 意象候选抽取
- AI 结果版本化保存前的数据准备
- 预留 RAG 检索接口

#### 不负责
- 录音
- ASR
- 页面状态管理
- 数据库底层操作

#### 核心边界
core-ai 负责“文本 → 结构化候选结果”，不负责“最后用户是否确认”。

---

### 7.12 feature-home

#### 职责
- 首页渲染
- 展示最近记录摘要
- 触发立即录梦
- 进入唤醒设置
- 进入历史页

#### 不负责
- 录音实现
- 闹钟实现
- 数据库操作细节

---

### 7.13 feature-wake

#### 职责
- 唤醒设置页
- 时间选择、重复规则设置
- 精确/非精确提示
- 保存唤醒配置

#### 不负责
- 真正的唤醒实现细节

说明：
设置页属于 feature，调度实现属于 core-alarm。

---

### 7.14 feature-record

#### 职责
- 录音页状态管理
- 开始/暂停/继续/结束操作
- 显示录音状态、时长、波形
- 结束后触发保存与后续处理链

#### 不负责
- 音频文件底层读写
- 转写实现
- AI 实现

#### 核心边界
feature-record 只负责组织录音交互，不直接操作底层设备 API。

---

### 7.15 feature-review

#### 职责
- 展示 AI 生成的标题、摘要、标签候选
- 用户确认/删除/编辑标签
- 保存 review 状态

#### 不负责
- 直接调用模型
- 直接读写数据库 DAO

#### 核心边界
它是“候选结果确认层”，不是 AI 引擎本身。

---

### 7.16 feature-detail

#### 职责
- 单条梦详情展示
- 播放原始音频
- 展示完整转写
- 展示 AI 摘要与标签
- 支持重试转写 / 重跑 AI
- 支持补充用户备注

#### 不负责
- 真正执行转写与 AI 的实现细节

---

### 7.17 feature-history

#### 职责
- 历史列表页
- 搜索页
- 标签筛选
- 时间聚合

#### 不负责
- FTS 实现细节
- 数据库存储细节

---

### 7.18 feature-settings

#### 职责
- 隐私与安全设置
- 生物识别开关
- 本地优先开关
- 云增强开关
- 用户词表入口
- 删除与导出入口

#### 不负责
- 加密实现本身
- 真正的备份实现

---

### 7.19 sync-optional

#### 职责
- 云备份
- 可选同步任务
- 远端状态协调

#### 不负责
- 本地主链路录音保存

说明：
这个模块不进入 v0.1 核心闭环，但可提前占位。

---

### 7.20 ai-rag-optional（后续）

#### 职责
- 梦意象知识库检索
- 向量索引 / 文本检索封装
- RAG 解释增强
- 分析增强输出

#### 不负责
- 主链路标签最低保底
- 音频保存
- 基础转写

说明：
它只能增强分析，不得成为保存记录的前置依赖。

---

## 8. ViewModel 与模块边界规则

### 8.1 ViewModel 允许做什么
- 持有页面状态
- 响应用户事件
- 调用 UseCase
- 将结果映射为 UI State

### 8.2 ViewModel 不允许做什么
- 直接访问 DAO
- 直接操作文件系统
- 直接调用 AlarmManager / MediaRecorder / SpeechRecognizer
- 直接拼 AI 提示词或写复杂文本处理规则

如果 Cursor 在 ViewModel 里做了这些事，应判定为实现越界。

---

## 9. 模块边界的典型错误示例

### 错误 1
在 `RecordViewModel` 中直接写 MediaRecorder 操作。

为什么错：
UI 层耦合了设备实现，后续无法替换录音引擎，也不利于测试。

### 错误 2
在 `ReviewScreen` 中直接调用 AI 模块做标签生成。

为什么错：
页面层不应承担业务执行逻辑，只应呈现 ViewModel 提供的状态。

### 错误 3
在 `feature-history` 里直接引用 Room DAO 做搜索。

为什么错：
Feature 不应感知数据库实现，应该通过 Repository / UseCase 获取结果。

### 错误 4
把 RAG 检索写进主录音完成流程。

为什么错：
一旦 RAG 慢或失败，会拖垮最核心的“先保存”链路。

---

## 10. 当前阶段建议的最小实现范围

在项目真正开工时，第一阶段只启用这些模块：

- app
- core-common
- core-model
- core-ui
- core-database
- core-datastore
- core-audio
- feature-home
- feature-record
- feature-history
- feature-detail

暂不启用：
- core-alarm
- core-asr
- core-ai
- sync-optional
- ai-rag-optional
- feature-review
- feature-settings（可后置）

原因：
第一阶段目标只是打通“录音并可见于历史”的垂直切片。

---

## 11. Cursor 使用建议（针对本文件）

当你把这份文档给 Cursor 时，不要让它“根据本文生成整个项目”。

正确方式是让它执行如下类型任务：

### 示例任务 A
根据本文创建 Android 多模块工程骨架，只生成模块目录、Gradle 配置和空的占位类，不写业务实现。

### 示例任务 B
根据本文，为 `feature-record`、`core-audio`、`core-database` 搭建最小依赖关系，确保 feature-record 不直接依赖 DAO 和录音设备实现。

### 示例任务 C
根据本文检查现有工程目录树是否存在越界依赖，并输出问题清单。

---

## 12. 本文档的地位

这份文档是“工程总骨架文档”。

它的作用不是描述所有细节，而是先把“房子的承重墙”定好。

在此基础上，后续每一份 Cursor 任务包都必须显式引用本文件，并声明：

- 本次任务涉及哪些模块
- 不得改动哪些模块边界
- 如需新增模块，必须先修改本文件

---

## 13. 当前结论

对于这个梦境速记 App，最正确的工程启动方式不是“先生成代码”，而是先把模块边界钉死。

因此当前最重要的架构结论只有一句：

**先搭多模块骨架，再做第一条垂直切片；所有高级能力都必须在不破坏主链路的前提下逐步接入。**

