# 梦境速记 App MVP PRD v0.1

## 1. 产品概述

### 1.1 产品名称
梦境速记（暂定名）

### 1.2 产品一句话定义
一个围绕“醒来后 30 秒”设计的梦境捕捉工具：先用最低摩擦把梦抢下来，再用 AI 自动整理，帮助用户在梦境消散前完成记录。

### 1.3 产品愿景
让“记录梦”这件事从高负担、低坚持率的手工输入，变成接近本能反应的一次语音捕捉。

### 1.4 核心价值主张
不是泛泛做“解梦 App”，而是优先解决一个真实痛点：
用户刚醒时处于半清醒、低注意力、记忆快速衰减状态，来不及打字，也不想操作复杂界面。产品要做的是：

1. 尽快进入录音。
2. 稳定保存原始内容。
3. 自动整理成可回看、可搜索、可积累的梦境记录。

## 2. 目标用户与场景

### 2.1 目标用户
第一阶段目标用户包括三类：

第一类是经常记得梦、愿意长期记录的人。他们对模式追踪、梦境复盘、重复意象有兴趣。

第二类是偶尔记得梦，但总在彻底清醒后遗忘的人。他们最需要的是“抢记忆”的工具，而不是复杂分析。

第三类是对清醒梦、噩梦复盘、睡眠体验有兴趣的人，但当前阶段不把他们作为功能设计主导。

### 2.2 核心使用场景

#### 场景 A：早晨醒来后立即记录
用户被唤醒后，不希望输入文字，只想一键说出梦的内容。

#### 场景 B：半夜醒来时快速补记
用户梦到一半惊醒，希望快速留下一段音频，稍后再整理。

#### 场景 C：白天回看与整理
用户在完全清醒状态下，对昨晚梦境进行回听、修订、补充和检索。

## 3. 产品目标与边界

### 3.1 MVP 阶段目标
MVP 只验证以下问题：

1. 用户是否愿意在醒来瞬间使用本产品记录梦。
2. 语音优先的低摩擦流程是否显著优于手打记录。
3. AI 自动整理标签与摘要，是否能降低整理负担并提高留存。
4. 本地优先的隐私策略是否能提高用户信任度。

### 3.2 MVP 不做什么
MVP 阶段明确不做以下能力：

1. 梦境社交广场。
2. 公共社区讨论。
3. 大而全的睡眠追踪和医学化睡眠评分。
4. 复杂清醒梦训练体系。
5. 过重的 AI 解梦长文本输出。
6. 梦境图像生成与视频生成。
7. 多人协作、家庭共享、话题圈层。

原因是这些功能都不属于首要闭环，容易稀释“醒来即录”的主价值。

## 4. 关键产品原则

### 4.1 Capture First
先捕捉，再整理。任何 AI 分析、标签、摘要都不能阻塞录音开始。

### 4.2 Local First
默认本地存储，云端仅作为可选能力存在。

### 4.3 Audio is Source of Truth
原始音频始终保留，转写结果只是衍生层。

### 4.4 Confirm Instead of Fill
用户不需要从零填写表单，而是优先确认、删改 AI 给出的结构化结果。

### 4.5 Low Arousal Interaction
醒来后的交互必须极简，大按钮、大字体、低干扰、少步骤。

## 5. 典型用户旅程

### 5.1 睡前
用户打开 App，设置次日叫醒时间，或启用快速入口准备第二天醒来录梦。

### 5.2 醒来后 0–30 秒
App 通过自身闹钟或用户主动点击快捷入口进入录音页。
页面默认聚焦在“开始录音”按钮。
用户点击后直接说梦。

### 5.3 录音结束后 5–15 秒
系统本地保存音频。
系统进行初步语音转写。
AI 自动生成：
- 梦境标题
- 简要摘要
- 情绪标签
- 人物标签
- 场景标签
- 可能的重复意象

### 5.4 用户最小确认
用户只需做三类动作：
- 确认是否准确
- 删除错误标签
- 补充缺失标签

如果用户太困，可以直接点“稍后再看”。

### 5.5 白天整理
用户进入梦境详情页，查看完整文本、收听原始录音、补写细节、修正标题和标签。

## 6. 核心功能设计

### 6.1 唤醒与入口模块

#### 6.1.1 App 内轻量闹钟
支持设置单次/重复唤醒。
唤醒后直接进入梦境录制页。

#### 6.1.2 快速记录入口
支持桌面小组件、锁屏快捷入口、通知动作、手表端快捷启动（作为后续扩展）。

#### 6.1.3 半夜快速补记
支持无需设闹钟时直接从首页一键开始录音。

### 6.2 梦境录音模块

#### 6.2.1 核心要求
- 单击即可开始录音
- 可见录音时长
- 明显的结束按钮
- 低光模式友好
- 支持录音中断恢复

#### 6.2.2 录音数据
保留原始音频文件，作为后续转写与纠错依据。

### 6.3 语音转写模块

#### 6.3.1 实时粗转写
录音时或录音结束后尽快给出初步文本，目的是帮助用户确认内容大体是否完整。

#### 6.3.2 二次精修转写
在用户清醒后可手动触发更高质量识别。

#### 6.3.3 用户词表
允许用户维护私有词表，例如家人名字、常见地名、梦中高频人物、个人口头禅，用于后处理纠错。

### 6.4 AI 自动整理模块

#### 6.4.1 自动生成标题
根据转写内容自动生成一行可读标题，例如：
“在高中教室追赶迟到的考试梦”

#### 6.4.2 自动摘要
输出 1–3 句简要梳理，帮助用户快速回忆。

#### 6.4.3 自动标签
由 AI 先给出候选标签，用户确认或删改。初期仅做三类：

- 情绪：紧张、愉快、恐惧、困惑、怀旧等
- 人物：家人、同学、老师、陌生人、前任、名人等
- 场景：学校、办公室、家、交通工具、陌生城市、自然环境等

#### 6.4.4 自动抽取重复意象
识别可能重复出现的元素，例如“考试”“追赶”“迷路”“飞行”“掉落”“旧同学”等。

### 6.5 梦境详情页

#### 6.5.1 页面内容
- 标题
- 时间
- 原始音频播放器
- 转写文本
- AI 摘要
- 标签
- 用户补充备注

#### 6.5.2 编辑能力
- 修改标题
- 修改文本
- 增删标签
- 添加补充感受
- 标记是否噩梦/清醒梦/高记忆度

### 6.6 历史与检索模块

#### 6.6.1 时间线
按日期查看历史梦境。

#### 6.6.2 搜索
支持搜索关键词、人物、地点、标签。

#### 6.6.3 聚合浏览
支持查看“重复人物”“高频场景”“近期情绪倾向”。

## 7. 信息架构

### 7.1 首页
首页以最近一次梦境和“立即录梦”为中心，避免信息拥挤。

建议首页只包含：
- 立即录梦按钮
- 下次唤醒设置
- 最近一条记录
- 历史入口

### 7.2 一级页面
- 首页
- 录音页
- 历史页
- 单条详情页
- 设置页

### 7.3 录音页优先级
录音页是全产品最重要页面。
任何非必要元素都应删除。

## 8. 核心交互流程

### 8.1 主流程
睡前设置唤醒 → 到点唤醒 → 一键录音 → 自动保存 → 自动转写 → AI 给标签/摘要 → 用户确认或稍后处理 → 历史沉淀

### 8.2 低打扰原则
用户在刚醒阶段最多不应完成超过 3 次主要点击。

### 8.3 容错机制
如果语音转写失败，也必须完成：
录音保存成功 → 可稍后重新转写

如果 AI 标签抽取失败，也必须完成：
音频与文本保存成功 → 用户可后续手动补充

## 9. 数据结构（MVP）

### 9.1 梦境记录 DreamEntry
建议包含以下字段：
- id
- created_at
- recorded_at
- title
- raw_audio_path
- transcript_text
- summary_text
- emotion_tags
- character_tags
- scene_tags
- motifs
- user_note
- is_nightmare
- is_lucid_dream
- vividness_score
- transcription_status
- sync_status

### 9.2 用户词表 UserLexicon
- id
- phrase
- pronunciation_hint
- category
- frequency
- created_at

### 9.3 设备设置 UserSettings
- biometric_lock_enabled
- local_only_mode_enabled
- cloud_backup_enabled
- wake_alarm_enabled
- language_mode
- ai_processing_mode

## 10. 技术方案概述

### 10.1 总体架构
MVP 采用端侧优先架构：
- 本地录音
- 本地数据库
- 本地初步转写
- 本地或轻量 AI 后处理
- 云端能力后置为可选

### 10.2 存储策略
默认所有音频与文本保存在本地私有目录。
敏感内容加密。
支持生物识别解锁。

### 10.3 AI 能力部署建议
MVP 阶段可拆为两层：

第一层：轻量本地处理
用于标题、初步摘要、基础标签。

第二层：可选增强处理
仅在用户主动开启时使用更高质量模型做二次整理。

### 10.4 跨平台策略建议
第一阶段建议优先做 Android 或单平台验证，不必同步追求双端最完整能力。

如果以唤醒、快捷入口、灵活定制为主，Android 更适合作为先发平台。
如果以高端用户、隐私叙事、Apple Watch 联动为主，iOS 也有价值，但系统闹钟联动受限更明显。

## 11. 安全与隐私设计

### 11.1 默认策略
默认不开启云同步。
默认不做公开分享。
默认不上传原始音频。

### 11.2 用户可感知说明
在设置页明确写清：
- 数据默认只保存在本机
- 何时会调用 AI
- 哪些数据可能上传
- 用户如何彻底删除

### 11.3 安全能力
- App 启动可选生物识别
- 本地数据库加密
- 音频文件加密存储
- 导出/分享前二次确认

## 12. 关键页面草案

### 12.1 首页
标题区显示一句鼓励性但不打扰的文案，例如“醒来先把梦抓住”。
中心区域为“立即录梦”大按钮。
下方显示最近一次记录卡片。

### 12.2 录音页
只保留：
- 录音状态
- 时间计数
- 暂停/结束按钮
- 一句弱提示文案：“直接说，不用组织语言”

### 12.3 AI 整理结果页
展示：
- 自动标题
- 自动摘要
- 三类标签候选
- “准确 / 删除 / 编辑 / 稍后再说”操作

### 12.4 历史页
按时间倒序展示梦境卡片。
支持按标签筛选。

## 13. 埋点与验证指标

### 13.1 核心北极星指标
7 日内完成至少 3 次有效录梦的用户占比。

### 13.2 一级指标
- 从唤醒到开始录音的中位时间
- 单次录音成功保存率
- 转写成功率
- AI 标签确认率
- 录音后 24 小时内回看率
- 7 日留存

### 13.3 质量指标
- 单次记录平均字数
- 原音频回放率
- 标签修改率
- 语音转写二次修正率

如果标签确认率高、修改率适中，说明 AI 候选标签方向正确。
如果标签删除率高，说明抽取质量不足。

## 14. 风险与难点

### 14.1 平台级风险
系统闹钟深度联动能力受平台限制，不应作为 MVP 关键依赖。

### 14.2 识别准确率风险
刚睡醒的语音模糊、停顿多、句子不完整，可能导致转写质量波动。

### 14.3 交互负担风险
如果 AI 给出的整理结果过多、过复杂，会破坏“低摩擦记录”体验。

### 14.4 隐私风险
梦境内容非常私密，任何默认上传、默认分享、默认社交都可能降低信任。

## 15. MVP 版本范围

### 15.1 必做
- App 内轻量闹钟
- 一键录音
- 原始音频本地保存
- 初步语音转写
- AI 自动标题
- AI 自动摘要
- AI 自动三类标签候选
- 用户确认/删改
- 历史查看与搜索
- 本地加密与生物识别锁

### 15.2 可延后
- 云备份
- Apple Watch / Wear OS 快捷入口
- 高级梦境模式分析
- 清醒梦训练
- AI 深度解读
- 梦境可视化

## 16. 后续版本路线图

### V0.2
优化录音体验、转写稳定性、AI 标签准确率；加入用户词表。

### V0.3
加入可选云端加密备份、跨设备同步。

### V0.4
加入重复意象分析、周期性趋势分析、噩梦专题模式。

### V1.0
探索更完整的睡眠入口联动、手表端快速录梦、个性化梦境知识图谱。

## 17. 最终产品判断

MVP 的成功，不取决于它是否“解释梦”，而取决于它是否成功抢救了原本会消失的梦境内容。

因此本产品在最初阶段的判断标准只有一句话：

**当用户醒来时，他会不会本能地先点开它，把梦说出来。**

## 18. 页面级交互稿（Page-level Interaction Draft）

### 18.1 总体交互原则
页面设计围绕三个状态展开：

第一状态是“刚醒来，认知负荷最低”，此时页面必须极简。

第二状态是“半清醒，可做轻微确认”，此时允许 AI 给出候选标签和摘要。

第三状态是“完全清醒，可做复盘和整理”，此时允许完整编辑、检索和统计。

因此页面不是同一复杂度，而是按清醒程度逐层展开。

---

### 18.2 页面 01：首页（Home）

#### 页面目标
让用户在 1 秒内完成两个判断：
- 现在立刻录梦
- 查看最近一次记录

#### 页面信息结构
顶部区域：
- 问候语/轻提示文案
- 当前时间
- 下一次唤醒时间（若已开启）

中间主区域：
- 主按钮：立即录梦
- 次按钮：设置唤醒

下方内容区：
- 最近一次梦境卡片（标题、时间、三枚标签）
- 历史入口

底部导航：
- 首页
- 历史
- 设置

#### 交互规则
点击“立即录梦”后直接跳转录音页，不弹多余确认框。

点击“设置唤醒”进入唤醒设置页。

点击最近一次卡片进入详情页。

#### 状态设计
空状态：显示“今晚开始，先把梦抓住”。

有内容状态：显示最近一次梦境。

隐私锁状态：进入首页后若开启生物识别，则先解锁，再展示内容。

---

### 18.3 页面 02：唤醒设置页（Wake Setup）

#### 页面目标
帮助用户在睡前快速设置一个“可进入录梦流程”的唤醒。

#### 页面信息结构
- 时间选择器
- 单次 / 工作日重复 / 自定义重复
- 铃声选择
- 是否唤醒后直接进入录音页
- 是否同时显示锁屏快捷录音入口
- 保存按钮

#### 交互规则
保存后回到首页，并更新下一次唤醒信息。

如权限不足，则在保存时引导用户开启必要权限。

#### 异常状态
如果 exact alarm 权限未开：
提示用户开启，并允许先保存草稿。

如果用户拒绝：
保留“仅创建普通提醒，不保证精确唤醒”的降级模式。

---

### 18.4 页面 03：录音页（Record）

#### 页面目标
这是全产品第一核心页，唯一任务是抢下梦内容。

#### 页面信息结构
主视觉区：
- 录音状态动画
- 已录时长
- 波形或音量反馈

主操作区：
- 开始录音 / 暂停 / 继续 / 结束

辅助提示区：
- 一句提示：“直接说，不用组织语言”
- 一句弱提示：“停顿也没关系，之后可以再补”

#### 交互规则
进入页面后默认聚焦主按钮。

首次点击立即开始录音。

暂停后可继续。

点击结束后进入“处理中”页面。

#### 页面状态
状态 A：待录音
显示大按钮“开始说梦”。

状态 B：录音中
显示计时器、波形、结束按钮。

状态 C：暂停中
显示继续与结束。

状态 D：恢复录音
拼接为同一条记录，而不是新建第二条记录。

#### 失败兜底
若转写失败，也必须先提示“录音已保存”。

若 App 中断退出，再次打开时可恢复到“未处理录音草稿”。

---

### 18.5 页面 04：处理中页（Processing）

#### 页面目标
降低等待焦虑，并明确告知“音频已安全保存”。

#### 页面信息结构
- 状态提示：“已保存录音，正在整理”
- 进度分段：转写中 / 整理标题 / 生成标签
- 跳过按钮：稍后再看
- 完成后自动跳转 AI 整理结果页

#### 交互规则
如果处理时间在 2–5 秒内，允许自动过渡。

如果处理超时，则允许用户稍后查看，并将任务转为后台状态。

---

### 18.6 页面 05：AI 整理结果页（Review AI Output）

#### 页面目标
把“填写表单”改成“确认 AI 候选结果”。

#### 页面信息结构
- 自动标题
- 自动摘要
- 三类标签候选：情绪 / 人物 / 场景
- 几个重复意象候选
- 主按钮：保存并完成
- 次按钮：稍后再整理

#### 标签交互
每个标签胶囊支持三种操作：
- 点击确认
- 左滑删除
- 点击编辑文本

底部支持“添加一个新标签”。

#### 页面规则
默认不要求用户全部确认。

用户可以直接点“保存并完成”，系统将 AI 候选以未确认状态保存。

#### 页面状态
状态 A：快速确认模式
只展示标题、摘要和三类标签，不展示完整文本。

状态 B：展开编辑模式
展示完整转写、可编辑文本、更多字段。

---

### 18.7 页面 06：梦境详情页（Dream Detail）

#### 页面目标
支持用户在完全清醒后做完整复盘和编辑。

#### 页面信息结构
- 标题
- 创建时间
- 原始音频播放器
- 完整转写文本
- AI 摘要
- 标签区
- 用户备注区
- 开关项：噩梦 / 清醒梦 / 记忆清晰度

#### 可编辑能力
- 改标题
- 改转写文本
- 删改标签
- 追加补充笔记
- 重新触发转写
- 重新触发 AI 整理

#### 交互细节
点击文本进入编辑模式。

点击音频可倍速播放。

点击“重新整理”时保留旧结果版本，以便回退。

---

### 18.8 页面 07：历史页（History）

#### 页面目标
让用户按时间和结构快速回看过去的梦。

#### 页面信息结构
顶部：
- 搜索框
- 筛选按钮

主体：
- 按日期倒序展示梦境卡片
- 每张卡片含标题、时间、摘要一句、三枚标签

筛选维度：
- 情绪
- 人物
- 场景
- 噩梦/清醒梦
- 是否未完成整理

#### 交互规则
支持输入关键词全文搜索。

支持点击标签进入同类聚合结果。

---

### 18.9 页面 08：设置与隐私页（Settings & Privacy）

#### 页面目标
把权限、隐私和高级选项集中管理。

#### 页面信息结构
- 生物识别锁开关
- 本地优先模式开关
- 云端增强开关（默认关闭）
- 云备份开关（默认关闭）
- 用户词表管理
- 导出数据
- 删除所有数据
- 关于与隐私说明

#### 特别说明
凡是涉及上传、云处理、备份的功能，都必须二次确认，并展示简短说明。

## 19. 字段级数据结构（Field-level Data Schema）

### 19.1 设计原则
数据结构遵循以下原则：

1. 原始音频与衍生文本分离。
2. AI 生成结果与用户最终确认结果分离。
3. 可支持重跑转写与重跑整理。
4. 所有隐私敏感字段默认只落本地。

### 19.2 核心实体关系图（逻辑层）
- DreamEntry：一条梦记录主表
- DreamAudioAsset：音频资源表
- DreamTranscript：转写结果表
- DreamAiResult：AI 整理结果表
- DreamTag：标签字典表
- DreamEntryTagCrossRef：梦与标签多对多关系表
- DreamMotif：重复意象表
- UserLexicon：用户私有词表
- AlarmProfile：唤醒配置表
- AppSettings：应用设置表
- ProcessingJob：处理任务状态表

---

### 19.3 表 01：dream_entry

#### 作用
存储一条梦境记录的主索引信息。

#### 字段定义
- id: String，主键，UUID
- created_at: Long，记录创建时间戳
- recorded_at: Long，录音开始时间戳
- updated_at: Long，最后更新时间戳
- source_type: String，来源类型，取值如 manual / wake_alarm / quick_entry
- title_final: String?，用户最终标题
- title_ai: String?，AI 候选标题
- summary_final: String?，用户最终摘要
- summary_ai: String?，AI 候选摘要
- user_note: String?，用户补充内容
- is_nightmare: Boolean，是否噩梦
- is_lucid_dream: Boolean，是否清醒梦
- vividness_score: Int?，1–5，记忆清晰度
- review_status: String，unreviewed / partial / confirmed
- processing_status: String，pending / transcribing / ai_ready / failed / completed
- transcript_version: Int，当前转写版本号
- ai_result_version: Int，当前 AI 结果版本号
- deleted_at: Long?，软删除时间

#### 索引建议
- index(recorded_at DESC)
- index(review_status)
- index(processing_status)
- full-text index（通过额外 FTS 表）

---

### 19.4 表 02：dream_audio_asset

#### 作用
存储音频文件元数据。

#### 字段定义
- id: String，主键
- dream_entry_id: String，外键
- local_uri: String，本地文件路径
- file_format: String，m4a / wav / pcm
- duration_ms: Long，时长
- sample_rate: Int，采样率
- channels: Int，声道数
- file_size_bytes: Long，文件大小
- sha256: String，文件哈希
- encryption_state: String，plain / encrypted
- backup_state: String，not_backed_up / queued / synced
- created_at: Long

#### 约束
一个 DreamEntry 在 MVP 阶段只绑定一个主音频文件。

---

### 19.5 表 03：dream_transcript

#### 作用
记录转写文本与版本历史。

#### 字段定义
- id: String，主键
- dream_entry_id: String，外键
- version: Int，版本号
- transcript_text: String，全文转写
- transcript_text_normalized: String，清洗归一化文本
- language_code: String，zh-CN / zh-HK / en-US 等
- engine_type: String，platform / mlkit / cloud
- engine_name: String，具体实现名
- confidence_avg: Float?，平均置信度
- status: String，success / partial / failed
- error_code: String?
- created_at: Long

#### 说明
允许多版本并存，当前版本由 dream_entry.transcript_version 指向。

---

### 19.6 表 04：dream_ai_result

#### 作用
存储 AI 自动整理输出。

#### 字段定义
- id: String，主键
- dream_entry_id: String，外键
- version: Int
- title_candidate: String?
- summary_candidate: String?
- emotion_candidates_json: String，JSON 数组
- character_candidates_json: String，JSON 数组
- scene_candidates_json: String，JSON 数组
- motif_candidates_json: String，JSON 数组
- model_type: String，local_rule / local_model / cloud_model
- model_name: String
- status: String
- created_at: Long

#### JSON 数组项结构建议
每个候选标签项包含：
- value: String
- confidence: Float
- source_span_start: Int?
- source_span_end: Int?
- confirmed: Boolean

---

### 19.7 表 05：dream_tag

#### 作用
标签字典表。

#### 字段定义
- id: String，主键
- tag_type: String，emotion / character / scene / motif
- tag_value: String
- normalized_value: String
- created_by: String，system / user / ai
- created_at: Long

#### 唯一约束
unique(tag_type, normalized_value)

---

### 19.8 表 06：dream_entry_tag_cross_ref

#### 作用
记录梦境与标签的关联关系。

#### 字段定义
- dream_entry_id: String
- tag_id: String
- source: String，ai / user / imported
- confidence: Float?
- confirmed: Boolean
- created_at: Long

#### 联合主键
(dream_entry_id, tag_id)

---

### 19.9 表 07：dream_motif

#### 作用
存储单条梦中识别出的意象或主题。

#### 字段定义
- id: String
- dream_entry_id: String
- motif_value: String
- normalized_value: String
- confidence: Float?
- confirmed: Boolean
- created_at: Long

---

### 19.10 表 08：user_lexicon

#### 作用
用户私有词表，用于识别和后处理纠错。

#### 字段定义
- id: String
- phrase: String
- normalized_phrase: String
- category: String，person / place / slang / custom
- pronunciation_hint: String?
- weight: Float，默认 1.0
- created_at: Long
- updated_at: Long

#### 索引建议
- unique(normalized_phrase)
- index(category)

---

### 19.11 表 09：alarm_profile

#### 作用
存储唤醒配置。

#### 字段定义
- id: String
- enabled: Boolean
- hour: Int
- minute: Int
- repeat_rule_json: String
- ringtone_uri: String?
- direct_to_record: Boolean
- precision_mode: String，exact / inexact
- created_at: Long
- updated_at: Long

---

### 19.12 表 10：app_settings

#### 作用
应用级开关与隐私配置。

#### 字段定义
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

### 19.13 表 11：processing_job

#### 作用
记录后台处理任务状态。

#### 字段定义
- id: String
- dream_entry_id: String
- job_type: String，transcribe / ai_extract / backup / reprocess
- status: String，queued / running / success / failed / canceled
- attempt_count: Int
- error_code: String?
- error_message: String?
- scheduled_at: Long
- started_at: Long?
- finished_at: Long?

---

### 19.14 FTS 搜索表建议

#### 表名
 dream_entry_fts

#### 收录字段
- title_final
- title_ai
- summary_final
- summary_ai
- transcript_text_normalized
- user_note

用于本地全文搜索。

## 20. 技术实现方案 v0.1（Technical Implementation v0.1）

### 20.1 总体技术策略
v0.1 采取 Android-first、本地优先、模块化架构。

核心原则是：

1. 没有云也能完整完成核心闭环。
2. 所有“抢录梦”关键路径必须本地执行。
3. 云端增强只能提升质量，不能成为关键依赖。
4. 原始音频保存成功优先于一切高级处理。

---

### 20.2 哪些能力必须本地完成
以下能力属于本地强依赖模块：

#### 20.2.1 唤醒调度
- 闹钟调度
- 权限检查
- 唤醒入口跳转
- 失败降级提醒

#### 20.2.2 录音与文件落盘
- 麦克风采集
- 音频编码
- 音频文件保存
- 音频哈希校验

#### 20.2.3 本地数据库与索引
- Room 数据库写入
- FTS 检索索引
- 设置项持久化

#### 20.2.4 基础转写
- 端侧 ASR 封装
- 转写状态写回
- 用户词表后处理纠错

#### 20.2.5 基础 AI 整理
- 标题候选生成
- 标签候选生成
- 基础摘要生成

#### 20.2.6 安全与隐私
- 生物识别锁
- 本地加密存储
- 删除与导出

这些都是离线也必须可用的。

---

### 20.3 哪些能力允许后续做可选云端增强
以下能力不进入 v0.1 核心闭环，但预留接口：

#### 20.3.1 云端高精度转写
适用于用户主动触发的“重新识别”。

#### 20.3.2 云端高质量摘要与标签增强
适用于更强上下文理解、更细致摘要与更准标签。

#### 20.3.3 云端加密备份
用于换机恢复、跨设备同步。

#### 20.3.4 云端知识图谱与长期模式分析
比如梦境人物网络、主题时间序列、反复意象聚类。

#### 20.3.5 多端同步
手机与平板、手表间同步。

重要原则是：
用户未开启时，这些模块完全不运行。

---

### 20.4 客户端代码语言与技术选型（Android v0.1）

#### 20.4.1 主语言
Kotlin

#### 20.4.2 UI 层
Jetpack Compose

#### 20.4.3 架构模式
推荐使用：
- Clean Architecture 分层
- Presentation 层采用 MVI 或 MVVM + StateFlow
- Data 层 Repository 模式
- DI 使用 Hilt

#### 20.4.4 并发与异步
- Kotlin Coroutines
- Flow / StateFlow
- WorkManager 用于后台任务

#### 20.4.5 本地存储
- Room：结构化数据
- DataStore：轻量设置
- App-specific internal storage：音频文件
- FTS：本地全文搜索

#### 20.4.6 音频相关
- MediaRecorder：MVP 阶段主录音实现
- MediaPlayer / ExoPlayer：回放

#### 20.4.7 安全相关
- Android Keystore：密钥管理
- EncryptedFile 或等效文件加密封装：敏感文件保护
- BiometricPrompt：生物识别解锁

#### 20.4.8 唤醒调度
- AlarmManager
- BroadcastReceiver
- Foreground Service（仅在必须持续前台工作时使用）

#### 20.4.9 识别相关
优先封装为接口，不直接绑定单一厂商能力：
- PlatformSpeechRecognizerAdapter
- MlKitAsrAdapter
- CloudAsrAdapter（预留）

#### 20.4.10 AI 整理相关
MVP 阶段建议本地实现为规则引擎 + 轻量文本处理流水线，而不是强依赖端侧大模型。

原因是：
- 兼容更多 Android 机型
- 延迟更可控
- 内存占用更低
- 更容易调试与回归测试

---

### 20.5 推荐代码分层与模块目录

#### 20.5.1 顶层模块建议
- app
- core-common
- core-model
- core-ui
- core-database
- core-datastore
- core-audio
- core-alarm
- core-security
- core-asr
- core-ai
- feature-home
- feature-wake
- feature-record
- feature-review
- feature-detail
- feature-history
- feature-settings
- sync-optional

#### 20.5.2 Clean Architecture 分层

##### Presentation 层
负责页面状态、事件分发、UI 渲染。

##### Domain 层
负责 use case：
- StartRecordingUseCase
- StopRecordingUseCase
- SaveDreamEntryUseCase
- TranscribeDreamUseCase
- GenerateAiCandidatesUseCase
- ConfirmTagsUseCase
- SearchDreamsUseCase

##### Data 层
负责数据源与 Repository：
- DreamRepository
- AudioRepository
- TranscriptRepository
- TagRepository
- AlarmRepository
- SettingsRepository

##### Infra 层
负责具体实现：
- Room DAO
- FileStore
- RecorderEngine
- AlarmScheduler
- AsrEngine
- AiProcessor

---

### 20.6 客户端核心数据流

#### 20.6.1 主链路
Wake Trigger → Record Screen → Audio Save → DreamEntry Create → Transcription Job → AI Extraction Job → Review Screen → User Confirm → Persist Final Result

#### 20.6.2 异步任务链
1. 录音结束后立即写 dream_entry 和 dream_audio_asset。
2. 创建 processing_job(transcribe)。
3. 转写成功后创建 processing_job(ai_extract)。
4. AI 结果落表到 dream_ai_result。
5. UI 监听 processing 状态并刷新到 Review 页。

#### 20.6.3 失败链路
如果转写失败：
- processing_status = failed
- 但 dream_entry 保留
- 用户可在详情页点“稍后重试”

如果 AI 整理失败：
- 允许用户直接看转写文本
- 标签为空，但记录完整存在

---

### 20.7 音频模块实现细节

#### 20.7.1 MVP 录音格式建议
优先使用 m4a(AAC) 作为主存储格式。

原因：
- 文件小
- 回放兼容性好
- 足够满足梦境语音场景

#### 20.7.2 音频保存流程
- 生成 dream_entry_id
- 创建本地文件路径
- 启动 MediaRecorder
- 停止后计算时长、大小、哈希
- 写 dream_audio_asset 表

#### 20.7.3 录音中断恢复
采用草稿状态：
- 若录音异常终止
- 下次启动时扫描 unfinished recordings
- 引导用户恢复或删除

---

### 20.8 ASR 模块实现细节

#### 20.8.1 ASR 抽象接口
定义统一接口：

```
interface AsrEngine {
    suspend fun transcribe(input: AudioInput, config: AsrConfig): AsrResult
}
```

#### 20.8.2 实现类
- PlatformSpeechRecognizerEngine
- MlKitSpeechRecognitionEngine
- CloudSpeechRecognitionEngine

#### 20.8.3 文本后处理流水线
转写返回后进入文本清洗链：
- 标点修复
- 停顿归并
- 口头语清理
- 用户词表纠错
- 常见标签预标准化

#### 20.8.4 用户词表纠错器
可设计如下接口：

```
interface LexiconCorrector {
    fun correct(text: String, lexicon: List<UserLexiconItem>): String
}
```

MVP 阶段先实现基于词典和编辑距离的后处理。

---

### 20.9 AI 整理模块实现细节

#### 20.9.1 MVP 实现策略
MVP 不建议一开始上复杂 agent 编排系统。

推荐先做可解释、可控的流水线：
- TextNormalizer
- SentenceSplitter
- EntityExtractor
- EmotionTagger
- CharacterTagger
- SceneTagger
- MotifExtractor
- TitleGenerator
- SummaryGenerator

#### 20.9.2 推荐接口

```
interface AiPostProcessor {
    suspend fun process(transcript: TranscriptData): AiExtractionResult
}
```

#### 20.9.3 标签抽取策略
第一阶段用三层混合策略：

第一层：规则词典
快速匹配高频情绪、人称、场景词。

第二层：模板与上下文规则
例如“我在学校”“老师出现了”“和妈妈一起”等。

第三层：轻量分类器或可替换模型接口
后续可接入本地小模型或云端模型。

#### 20.9.4 标题生成策略
MVP 阶段用模板式生成更稳：
- 在{场景}里与{人物}经历{事件}
- 梦到{核心意象}并感到{情绪}

#### 20.9.5 摘要生成策略
MVP 阶段先做抽取式摘要，而非自由生成。

原因：
- 可控
- 更快
- 错误更少

---

### 20.10 搜索与历史模块实现细节

#### 20.10.1 本地搜索
采用 SQLite FTS。

索引来源：
- 标题
- 摘要
- 转写全文
- 用户备注

#### 20.10.2 标签聚合
通过 tag cross ref 进行聚合查询：
- 最近 30 天高频人物
- 最近 30 天高频场景
- 高频情绪

#### 20.10.3 性能策略
历史页首屏只加载分页结果。
详情页按需读取全文与音频。

---

### 20.11 安全与隐私模块实现细节

#### 20.11.1 生物识别锁
进入 App 时先判断是否开启隐私锁。
若开启，则使用 BiometricPrompt。

#### 20.11.2 文件加密
音频文件在落盘后进入加密封装层。

#### 20.11.3 删除策略
支持三种删除：
- 删除单条记录
- 删除全部本地内容
- 删除并清理可选云端备份

#### 20.11.4 审计与可追踪性
本地记录重要隐私操作事件：
- 开启云增强
- 开启云备份
- 导出数据
- 删除所有数据

---

### 20.12 可选云端增强方案（Future Optional Cloud Layer）

#### 20.12.1 何时引入云端
只有当以下条件出现时才建议接入：
- 端侧转写准确率达不到目标
- 用户强烈需要跨设备同步
- 用户愿意为更强 AI 分析付费

#### 20.12.2 云端代码语言建议
Python

原因：
- 适合 ASR / NLP / LLM 生态
- 适合快速迭代 Prompt 与模型路由
- 与后续 AI agent 编排兼容性更好

#### 20.12.3 云端服务建议
- FastAPI：HTTP API
- PostgreSQL：元数据
- Redis：任务队列/缓存
- Celery / Arq / Dramatiq：异步任务
- S3 兼容对象存储：加密音频备份

#### 20.12.4 云端模块拆分
- api-gateway
- auth-service
- transcription-service
- ai-enrichment-service
- backup-service
- key-management-service（后续）

#### 20.12.5 云端任务流
上传音频（用户确认） → 任务入队 → 高精转写 → 高质量摘要/标签 → 返回设备 → 用户确认覆盖或另存版本

#### 20.12.6 云端增强原则
必须是：
- 用户主动开启
- 粒度可控
- 可回退
- 可彻底删除

---

### 20.13 Android 客户端推荐代码骨架示意

#### 20.13.1 feature-record 模块结构
- RecordScreen.kt
- RecordViewModel.kt
- RecordUiState.kt
- RecordAction.kt
- RecordEvent.kt
- StartRecordingUseCase.kt
- StopRecordingUseCase.kt
- RecorderController.kt

#### 20.13.2 core-audio 模块结构
- AudioRecorder.kt
- MediaRecorderAudioRecorder.kt
- AudioFileStore.kt
- AudioHashCalculator.kt
- AudioMetadataReader.kt

#### 20.13.3 core-asr 模块结构
- AsrEngine.kt
- PlatformSpeechRecognizerEngine.kt
- MlKitSpeechRecognitionEngine.kt
- AsrResult.kt
- AsrConfig.kt
- TranscriptNormalizer.kt
- LexiconCorrector.kt

#### 20.13.4 core-ai 模块结构
- AiPostProcessor.kt
- RuleBasedAiPostProcessor.kt
- EmotionTagger.kt
- CharacterTagger.kt
- SceneTagger.kt
- MotifExtractor.kt
- TitleGenerator.kt
- SummaryGenerator.kt

---

### 20.14 关键接口伪代码示意

#### 20.14.1 录音保存 UseCase

```kotlin
class StopRecordingUseCase(
    private val recorder: AudioRecorder,
    private val audioRepository: AudioRepository,
    private val dreamRepository: DreamRepository,
    private val jobRepository: ProcessingJobRepository,
) {
    suspend operator fun invoke(dreamEntryId: String): Result<Unit> {
        val audioFile = recorder.stop()
        audioRepository.save(dreamEntryId, audioFile)
        dreamRepository.markProcessing(dreamEntryId, "pending")
        jobRepository.enqueue(dreamEntryId, "transcribe")
        return Result.success(Unit)
    }
}
```

#### 20.14.2 AI 整理 UseCase

```kotlin
class GenerateAiCandidatesUseCase(
    private val transcriptRepository: TranscriptRepository,
    private val aiPostProcessor: AiPostProcessor,
    private val aiResultRepository: AiResultRepository,
) {
    suspend operator fun invoke(dreamEntryId: String): Result<Unit> {
        val transcript = transcriptRepository.getLatest(dreamEntryId)
        val result = aiPostProcessor.process(transcript)
        aiResultRepository.save(dreamEntryId, result)
        return Result.success(Unit)
    }
}
```

---

### 20.15 测试策略

#### 20.15.1 单元测试
覆盖：
- 文本清洗
- 标签提取
- 用户词表纠错
- UseCase 逻辑

#### 20.15.2 仓储层测试
覆盖 Room DAO、Repository 映射。

#### 20.15.3 UI 测试
覆盖首页、录音页、AI 整理页主流程。

#### 20.15.4 稳定性测试
重点覆盖：
- 录音中断
- 权限被拒
- 处理失败恢复
- 大量历史数据下搜索性能

---

### 20.16 v0.1 技术落地顺序建议

第一阶段先打通最小闭环：
首页 → 录音页 → 本地音频保存 → 本地数据库写入 → 历史查看

第二阶段接入基础 ASR：
音频 → 转写 → 文本保存 → 详情页展示

第三阶段接入基础 AI 整理：
标题 / 摘要 / 三类标签候选 → 用户确认

第四阶段再做唤醒联动与安全增强：
唤醒设置 → 生物识别 → 删除 / 导出 → 本地加密

第五阶段最后评估是否接入云端增强。

## 21. Infra 架构师结论

对于这个产品，最重要的架构判断不是“怎么把 AI 做得更炫”，而是“怎么让任何高级能力失效时，录音仍然可靠保存”。

因此 v0.1 的底线架构是：

- 唤醒本地化
- 录音本地化
- 存储本地化
- 检索本地化
- 基础识别本地化
- AI 结果允许降级
- 云端永远不是录梦主链路的前置条件

这才是梦境速记类产品能长期成立的工程底座。

