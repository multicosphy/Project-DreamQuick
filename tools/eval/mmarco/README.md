# 用第二个模型重排，能找回更相近的梦吗？

这次测试的 [mMARCO MiniLMv2](https://huggingface.co/cross-encoder/mmarco-mMiniLMv2-L12-H384-v1/tree/1427fd652930e4ba29e8149678df786c240d8825) 没有改善情节检索。它会让手机多存至少 118.62 MB 权重。原保留题里，正确片段进入前三的次数从 12 次降到 7 次。独立新题上也从 19 次降到 16 次。应用没有打包这个模型。

[第 14 题](../dream_pairs.tsv#L14)讲的是电梯冲过顶楼，按键都失灵了。另一晚的缆车也冲过终点，紧急制动失灵。原模型把这段排在第二，排在第一的是维修后正常运行的电梯。重排后，缆车掉到第四，正常电梯仍是第一。这个例子说明，检索到同一件物品和检索到相似的经历有时会相互冲突。

## 实测结果

以下结果来自 Windows x64、JDK 17、ONNX Runtime 1.24.3 的本地 CPU 实验。每格依次列出**胜过指定干扰项、排在首位、进入前三**的题数。分母是有正例的题数。所有方法都不设展示阈值。

| 题集 | 有正例 | 余弦前五中有正例 | 原余弦 | 重排前五 | 全池重排 |
|---|---:|---:|---:|---:|---:|
| [开发题](../dream_pairs.tsv) | 24 | 16 | 0 / 0 / 15 | 0 / 0 / 10 | 1 / 1 / 6 |
| [原保留题](../dream_pairs.tsv) | 18 | 13 | 2 / 2 / 12 | 1 / 1 / 7 | 1 / 1 / 7 |
| [独立新题](../contrast_pairs.tsv) | 24 | 21 | 4 / 4 / 19 | 2 / 2 / 16 | 2 / 2 / 11 |

[主机复验程序](MmarcoProbe.java)使用以下规则。

- 各划分单独取所有正例和指定干扰项组成候选池，分别有 60、48 和 54 条。每个划分只在自己的候选池内比较。所有片段均为虚构的中英文短文，没有用户数据。
- 原余弦使用应用的 [MiniLM 编码器](../../../core/embedding/README.md)。重排前五先按余弦取五条，再将查询和各条候选分别合并输入交叉编码器，按原始输出分数从高到低排列。全池重排直接用交叉编码器排所有候选，检验第一步漏选的影响。程序为对比两个实验组，对全部 5,220 对文本计算一次分数，再分别计数。
- 前五中没有正例就计失败，输出中用 `reranked=0` 标记。若正例入围而指定干扰项未入围，正例胜出。同分取靠后的名次。未标注的其他片段不一定都与查询无关。
- 模型、候选数和排序方法均固定，没有训练、随机抽样或按题目调参。原保留题的余弦结果先前已知，仅用作历史对照。各题细节与独立新题来源见[题集说明](../README.md)。
- 交叉编码器的分数与余弦分数刻度不同。没有对拒绝推荐的门槛做校准，因此无正例题的干扰项参与候选排名，无正例题本身不计入表格。该实验不能估计实际用户命中率、手机延迟或电量消耗。

## 离线复验

在项目根目录按 [MiniLM 本机复验说明](../../../core/embedding/README.md)准备 JDK 17、PowerShell、Gradle 依赖缓存和 ONNX Runtime 1.24.3 主机 JAR。额外准备[官方 ARM64 INT8 权重](https://huggingface.co/cross-encoder/mmarco-mMiniLMv2-L12-H384-v1/blob/1427fd652930e4ba29e8149678df786c240d8825/onnx/model_qint8_arm64.onnx)，将文件的绝对路径放入环境变量 `DREAMQUICK_MMARCO_ONNX`。两个模型的权重文件同名，请分目录保存。

[官方模型卡](https://huggingface.co/cross-encoder/mmarco-mMiniLMv2-L12-H384-v1)标注 Apache-2.0。使用的修订为 `1427fd652930e4ba29e8149678df786c240d8825`，权重共 118,620,017 字节，SHA-256 为 `1825907d6c1a9001ff78124780bbde20a614a8c3df3b63409cf3c72c6fe5c8b4`。

已用该修订的[原版分词文件](https://huggingface.co/cross-encoder/mmarco-mMiniLMv2-L12-H384-v1/blob/1427fd652930e4ba29e8149678df786c240d8825/tokenizer.json)及 `@huggingface/tokenizers` 0.2.0 独立编码全部 258 段文本。程序核对应用分词器的输出与这批参考 ID 的摘要，按 XLM-R 双句格式组合。只有这些固定样本验证过两者一致。复跑不需要额外安装分词库。

```powershell
& .\core\embedding\check-minilm.ps1 -ModelDir $env:DREAMQUICK_MINILM_DIR -HostJar $env:DREAMQUICK_ORT_JAR -GradleHome $env:GRADLE_USER_HOME
$cache = Join-Path $env:GRADLE_USER_HOME 'caches/modules-2/files-2.1'
$jars = @(
    'core/embedding/build/hostProbe/probe.jar'
    $env:DREAMQUICK_ORT_JAR
    (Get-Item "$cache/org.jetbrains.kotlin/kotlin-stdlib/1.9.24/*/kotlin-stdlib-1.9.24.jar").FullName
    (Get-Item "$cache/com.google.code.gson/gson/2.11.0/*/gson-2.11.0.jar").FullName
)
java -Xmx256m '-XX:TieredStopAtLevel=1' '-Dfile.encoding=UTF-8' -cp ($jars -join [IO.Path]::PathSeparator) tools/eval/mmarco/MmarcoProbe.java $env:DREAMQUICK_MINILM_DIR $env:DREAMQUICK_MMARCO_ONNX
```

第一步校验应用权重、分词器与主机 JAR，编译已有的主机测试包。第二步在加载交叉编码器前核对其 SHA-256、两份题集和分词结果，逐题打印三种名次与各划分汇总。
