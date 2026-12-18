<h1 align="center">梦境速记 · DreamQuick</h1>

<p align="center">一款中英双语的 Android 梦境日记。醒来时留住几句话，白天再找找以前梦见过什么。</p>

<p align="center">
  <a href="docs/README.en.md">English</a> ·
  <a href="docs/BUILD.md">构建与模型</a> ·
  <a href="docs/ARCHITECTURE.md">技术设计</a> ·
  <a href="tools/eval/README.md">检索实验</a>
</p>

![夜间界面设计稿，从录音到两篇原文对照，使用虚构梦记](docs/images/night.png)

> 我又回到那个车站。站台很长，两边都看不到头。广播在叫我。

有时候只记得这一句。点一下月亮开始录音，再点一下保存。身边有人熟睡，就选「写下来」。首页不展示旧梦，录音保存后也不用等转写。

### 醒来之后

- **回听和补写**　保留原声和原始转写。新录音结合停顿和上下文断句，长段落会换行。手改的正文优先显示。
- **翻旧梦**　搜原文，或写一句「一直赶不上车」，从中文和英文记录里找相近片段。在两篇原文之间来回读，决定要不要把它们连起来。
- **留在手机上**　可用指纹或设备密码锁住旧梦。录音、文字和索引存在应用私有目录。没有云备份，卸载前请留意本地数据。

### 从源码试用

项目处于 **0.2.2 体验阶段**。需要 JDK 17、Android SDK 36 和一台 Android 8.0 以上的 ARM64 手机。首次构建需联网获取编译依赖。

```powershell
# 轻量版，录音、回听、写梦、原文搜索和手动关联
.\gradlew.bat -PphonePreview=true -PlightPreview=true :app:assembleDebug

# 增强版，可再导入中英转写或语义检索模型
.\gradlew.bat -PphonePreview=true :app:assembleDebug
```

选其中一条即可。两种构建都生成 `app/build/outputs/apk/debug/app-debug.apk`。体验版共用独立包名，升级时请使用相同签名，保留已安装的应用。

| 需要的能力 | 可选文件 | 增加的模型空间 |
| --- | --- | ---: |
| 录音、写梦、回听和原文搜索 | 无 | 0 MB |
| 将中英文录音转成文字 | [Paraformer](docs/BUILD.md#离线模型) | 243.45 MB |
| 跨语言寻找相似梦境 | [多语言 MiniLM](docs/BUILD.md#离线模型) | 127.49 MB |

[如何准备模型、运行测试和构建商店包 →](docs/BUILD.md)

### 两次坐电梯，算同一个梦吗？

一台电梯冲过顶楼，所有按键都失灵。另一晚，电梯修好了，顺利到达顶楼。还有一晚，缆车越过终点，怎么拉刹车也停不下来。

人可能记得的是失控感。现在的模型更容易认出电梯。我们把这样的片段写成了[可以复跑的中英测试题](tools/eval/dream_pairs.tsv)，也保留了效果不理想的实验。

| 同一批 18 道困难题 | 把指定情节排在同场景干扰项之前 | 指定情节进入前三 |
| --- | ---: | ---: |
| [原文向量检索](core/embedding/README.md) | 2 | 12 |
| [取前五条交给多语言重排模型](tools/eval/mmarco/README.md) | 1 | 7 |

这里比较未按阈值过滤的排序。题目是人工设计的极端情况，不能代表个人日记的命中率。应用只在你主动查找时列出片段。也可以[换条线索](tools/eval/focus/README.md)，说清自己在意的细节。自动解梦尚未提供。

### 从哪里读代码

| 入口 | 可以看到什么 |
| --- | --- |
| [app](app/src/main/java/com/dreamquick/app) | 导航、隐私锁、后台任务与模型管理 |
| [feature](feature) | 录音、梦记列表、阅读、编辑和设置 |
| [core/audio](core/audio) · [core/embedding](core/embedding) | 音频恢复、离线转写、断句与语义向量 |
| [core/domain](core/domain) · [core/database](core/database) | 保存顺序、任务状态、检索规则和数据迁移 |
| [tools](tools) · [真机检查](docs/DEVICE_CHECKS.md) | 模型校验、可复现实验与 Android 验收步骤 |

图为界面设计稿，内容均为虚构。字体、模型和运行库见[第三方说明](docs/BUILD.md#来源与许可)。
