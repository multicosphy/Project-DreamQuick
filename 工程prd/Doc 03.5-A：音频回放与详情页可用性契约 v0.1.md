# Doc 03.5-A：音频回放与详情页可用性契约 v0.1

## 1. 文档目的

本文件只解决两个问题：

1. 用户录完梦之后，能不能在详情页稳定回放。
2. 详情页是否已经具备“最低可用性”，能承担当前阶段的真实使用。

本文件不讨论 transcript、AI 候选、RAG，也不讨论云同步。

---

## 2. 为什么这一层要先做

当前工程闭环已经成立：
- 能录音
- 能保存主记录
- 能在历史页可见

但用户价值闭环仍未成立，因为用户录完之后还不能做最基本的确认行为：
- 听一遍刚才录下的内容
- 判断录得是否完整
- 判断是否需要保留

因此在 transcript 和 AI 真正可用之前，**音频回放就是当前阶段最重要的用户确认机制**。

---

## 3. 本阶段范围

### 3.1 本阶段允许新增
- `PlaybackState`
- `AudioPlaybackController`（抽象）
- `DetailPlaybackUiState`
- `ObservePlaybackStateUseCase`（可选）
- `PlayAudioUseCase`
- `PauseAudioUseCase`
- `SeekAudioUseCase`（可选）
- `feature-detail` 的播放控制 UI

### 3.2 本阶段禁止新增
- AI 标签
- AI 摘要
- review 页增强
- RAG
- 自动后台转写
- 云端音频同步
- 波形分析深度功能

### 3.3 本阶段目标链路

**历史页进入详情页 → 详情页展示音频存在状态 → 用户可播放 / 暂停 / 查看进度 → 明确回放异常状态**

---

## 4. 设计原则

### 4.1 音频是真相层
当前阶段，音频是用户最可信赖的记录源。

### 4.2 详情页必须从“状态页”变成“可操作页”
现在 detail 页不能只是展示记录信息，还必须允许用户完成最基本的操作闭环。

### 4.3 播放能力必须是抽象接口
feature-detail 不能直接依赖 `MediaPlayer` / `ExoPlayer` / 平台实现类。

### 4.4 异常状态必须显式可见
用户需要明确知道：
- 文件存在但不可播放
- 当前未准备好
- 正在播放
- 暂停
- 播放失败

### 4.5 当前阶段不追求复杂音频体验
只做最低可用：
- 播放
- 暂停
- 进度
- 时长
- 错误提示

不做：
- 倍速
- 波形拖拽
- 多段拼接
- 后台播放优化

---

## 5. 状态对象契约

## 5.1 PlaybackState

### 推荐取值
- `Idle`
- `Preparing`
- `Ready`
- `Playing`
- `Paused`
- `Completed`
- `Error`

### 说明
`Idle`：尚未绑定或尚未准备音频

`Preparing`：正在准备播放器

`Ready`：已准备好但未播放

`Playing`：正在播放

`Paused`：用户主动暂停

`Completed`：播放结束

`Error`：无法播放或文件异常

---

## 5.2 DetailPlaybackUiState

### 必备字段
- `audioExists: Boolean`
- `durationMs: Long`
- `positionMs: Long`
- `playbackState: PlaybackState`
- `isLoadingAudio: Boolean`
- `canPlay: Boolean`
- `errorMessage: String?`

### 说明
该状态对象只描述“回放能力”，不和 transcript/AI 状态混在一起。

---

## 6. 基础能力接口契约

## 6.1 AudioPlaybackController

### 职责
抽象详情页所需的音频播放能力。

### 必须暴露的能力
- `prepare(uri)`
- `play()`
- `pause()`
- `seekTo(positionMs)`
- `stop()`
- `release()`
- `currentPosition()`
- `duration()`
- `stateFlow()` 或等价状态订阅能力

### 约束
feature-detail 不得直接依赖平台播放器实现。

---

## 7. UseCase 契约

## 7.1 PlayAudioUseCase
职责：触发播放。

## 7.2 PauseAudioUseCase
职责：触发暂停。

## 7.3 ObservePlaybackStateUseCase（可选）
职责：将底层播放状态转换为 UI 可消费状态。

### 当前阶段建议
如果当前实现较轻量，可不单独抽 use case，而由 ViewModel 通过抽象控制器消费状态；但不要让 ViewModel 直接持有平台播放器实现。

---

## 8. 页面层输入输出契约

## 8.1 Detail 页当前阶段的职责
当前 detail 页至少应承担四块内容：

1. 展示主记录基本信息
2. 展示音频是否存在
3. 提供播放/暂停入口
4. 在 transcript/AI 尚不可用时，承担“确认这条录音是否有价值”的主要交互

### 允许展示
- 播放按钮
- 暂停按钮
- 当前播放时间
- 总时长
- 错误提示

### 禁止直接承担
- review 交互
- transcript 生成逻辑
- AI 候选生成逻辑

---

## 9. 一致性规则

### 9.1 没有主音频资产，不允许展示可播放态

### 9.2 播放失败不影响记录存在
回放失败只能影响用户体验，不能反向修改 dream_entry。

### 9.3 详情页不能假定音频文件一定存在
即使数据库里有 `dream_audio_asset`，也必须在进入 detail 时校验文件是否可访问。

---

## 10. 当前阶段推荐的最小实现范围

本轮 Cursor 只允许实现：

### 领域/抽象层
- `PlaybackState`
- `AudioPlaybackController`

### UI 层
- detail 页播放按钮
- detail 页暂停按钮
- detail 页进度/时长展示
- detail 页错误提示

### 当前不要求
- 倍速
- seek 拖动优化
- 锁屏控制
- 后台播放
- 多音频段支持

---

## 11. 验收标准

1. 历史页进入详情页后，如果该记录有主音频资产，用户能点击播放。
2. 播放过程中可看到播放态和进度变化。
3. 用户可以暂停。
4. 文件丢失或播放失败时，有明确错误提示。
5. feature-detail 不直接依赖平台播放器实现。

---

# 附录 A：Cursor Prompt 包（Doc 03.5-A）

## Prompt A1：实现详情页最小回放闭环

你现在开始实现梦境速记 App 的 **详情页音频回放最小闭环**。

请严格遵守以下规则：

1. 本轮只实现音频回放与 detail 页可用性，不要扩展到 transcript、AI、RAG。
2. feature-detail 不能直接依赖平台播放器实现，必须通过抽象控制器或等价接口。
3. 本轮只要求：
   - 详情页可播放
   - 可暂停
   - 可显示进度和总时长
   - 文件不存在时有错误提示
4. 本轮禁止：
   - 倍速
   - 波形
   - 后台播放
   - review 页增强
5. 输出时请严格按以下结构：
   - 本轮目标
   - 受影响模块
   - 新增状态对象 / 抽象接口 / UI 变更清单
   - 依赖关系说明
   - 风险点
   - 验收标准
   - 文件级改动建议

---

## Prompt A2：对回放层实现做架构自检

请检查你刚刚输出的回放层方案或代码，重点检查：

1. feature-detail 是否直接依赖平台播放器实现
2. 播放失败是否会影响主记录存在
3. 详情页是否承担了不属于本阶段的 transcript / AI / review 逻辑
4. 回放状态对象是否和 transcript / AI 状态混写

请输出：
A. 问题清单
B. 严重级别
C. 修复建议
D. 最应该先修的 3 个点

---