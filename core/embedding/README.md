# 本地相似片段检索

本模块用 [多语言 MiniLM](https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2/tree/e8f8c211226b894fcb81acc59f3b34ba3efd5f42) 在手机上编码中英文原文。它适合帮助用户找回提到相近内容的句子。**它容易把地点和人物相近、结局却相反的片段排在一起**。应用应让用户主动查找、核对两段原文、保留或隐藏结果，避免自动推断梦的含义。

## 运行约定

- 应用先校验模型包。调用方在后台线程持有共享推理锁，传给 `MiniLmEngine` 的目录需包含原版 `tokenizer.json` 和 `model_qint8_arm64.onnx`。两份文件合计 127,493,916 字节。分词器按此版本的词表和规范化映射分配空间。换模型需要重新验证词表容量、语义索引版本、参考结果和许可证。
- 每次处理一条文本，含两个边界标记最多 128 个 token。用 `tokenCount` 预检长段，超长输入会截断。单条无补齐输入对 384 维各词向量求均值并进行 L2 归一化。用完关闭会话，释放原生资源。
- [ONNX Runtime Android 1.24.3](https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.24.3/) 的 AAR 校验值固定在 Gradle 脚本中。该 AAR 的两份 arm64 动态库合计约 25.94 MB。仓库检查器通过了 arm64 与 x86_64 的 LOAD 和 RELRO 对齐检查。最终安装包仍需另测 ZIP 对齐及真实 16 KB 设备。分词使用 Kotlin 实现和 Gson 流式读取，不依赖额外的原生分词库。

## 本机复验

仓库根目录执行 `.\gradlew.bat :core:embedding:testDebugUnitTest` 可运行不依赖权重的测试。另备 JDK 17、解包后的语义模型目录、[官方 JVM 1.24.3 JAR](https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime/1.24.3/onnxruntime-1.24.3.jar) 和本项目已有 Gradle 缓存。下面的 PowerShell 命令读取两个环境变量指向的本地文件，检验脚本自身不会联网，主机 JAR 不进入 Android 安装包。

```powershell
$inputs = @{
    ModelDir = $env:DREAMQUICK_MINILM_DIR
    HostJar = $env:DREAMQUICK_ORT_JAR
    GradleHome = $env:GRADLE_USER_HOME
}
foreach ($group in 'dev', 'test', 'explore') {
    & .\core\embedding\check-minilm.ps1 @inputs -EvalSplit $group -Cutoff 0.58
}
```

脚本核对模型、分词文件与主机 JAR 的 SHA-256。在 5 项单测之外，验证了 12 条 `@huggingface/tokenizers` 0.2.0 参考编码、截断边界、真实模型的 384 维单位向量以及关闭后拒绝推理。Windows JVM 的结果无法证明手机推理速度、内存压力或真实用户留存。

使用 `-CheckJournal` 时，脚本会加载 Gradle 生成的 `core/model`、`core/common` 和 `core/domain` 三个 JAR，调用真实分词器、推理引擎及应用的分段和排名逻辑。先执行 `.\gradlew.bat :core:domain:jar`。测试只使用虚构原文和内存仓库，覆盖跨语言查询、复用索引、隐藏与手动关联，以及改写一篇长文后的增量重算。它不覆盖 Android 数据库和设备性能。

## 固定样本结果

[66 道合成情节题](../../tools/eval/dream_pairs.tsv)在模型评分前划分为 36 道开发题、30 道保留题。分组为中文、英文和跨语言，各分组在同一划分内数量相等。174 段文本无重复。数据 SHA-256 为 `25a8f77fdf0d6135fa3bcd356c832f92d2fc71f572f43d3ef84f8d9d55aa8628`。另有 [15 道短查询](fixtures/explore.tsv)，在看到开发集结果后新增，供探索性检查，不参与阈值决策。各划分只使用自己的候选，不训练、不打乱。全程保持预设余弦阈值 0.58。

| 划分 | 正例分数高于同题反例 | 字词基线前 3 | 向量前 3 | 向量前 3 且过线 | 无匹配题中指定反例过线 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 开发集 | 0/24 | 2/24 | 15/24 | 3/24 | 11/12 |
| 保留集 | 2/18 | 2/18 | 12/18 | 4/18 | 9/12 |
| 探索性短查询 | 9/12 | 0/12 | 11/12 | 6/12 | 0/3 |

每题有一个困难反例，正例可留空。候选池分别是 60、48、27 段文本。排名取所有候选中预设正例的名次，并列按最靠后名次计算。字词基线用汉字单字和英文小写单词的集合计算 Jaccard 相似度。反例过线只看该题指定反例，其他候选没有逐项标注。以上为单段编码实验，没有包含多段取最大值、录音识别错误或用户手动标签的影响。

保留集 18 道有正例的题中，中文、英文、跨语言的前 3 且过线分别为 1/6、0/6 和 3/6。即便候选池里经常能找回一些相关句子，模型仍很难区分情节。开发集把阈值升到 0.75 后，全部 24 个正例均被滤掉，仍有 17/36 个困难反例过线。仅靠调高阈值难以解决该问题。
