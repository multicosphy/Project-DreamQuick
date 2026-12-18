# Host-side deterministic JNI probe. Reads artifacts only from disk; no network.
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$ModelDir,
    [Parameter(Mandatory = $true)][string]$HostJar,
    [string]$GradleHome = $env:GRADLE_USER_HOME,
    [string]$EvalSplit,
    [string]$Cutoff = '0.58',
    [switch]$CheckJournal
)
$ErrorActionPreference = 'Stop'
$cache = Join-Path $GradleHome 'caches/modules-2/files-2.1'
function Resolve-CacheJar([string]$group, [string]$artifact, [string]$version) {
    $folder = Join-Path $cache "$group/$artifact/$version"
    $files = @(Get-ChildItem -LiteralPath $folder -Recurse -File -Filter "$artifact-$version.jar")
    if ($files.Count -ne 1) { throw "Expected one cached artifact at $folder" }
    return $files[0].FullName
}
function Assert-Digest([string]$file, [string]$expected) {
    if ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $expected) {
        throw "Unexpected SHA-256 at $file"
    }
}
Assert-Digest $HostJar 'ca7664d1bec1527606629cdae0803beb124ef47cadd90e2f0201b092141ec107'
Assert-Digest (Join-Path $ModelDir 'model_qint8_arm64.onnx') '783fea82d71a58179b830a4dbd2d58447e640609e98eedf9ffa12622d375a672'
Assert-Digest (Join-Path $ModelDir 'tokenizer.json') '2c3387be76557bd40970cec13153b3bbf80407865484b209e655e5e4729076b8'
$sep = [IO.Path]::PathSeparator
$stdlib = Resolve-CacheJar 'org.jetbrains.kotlin' 'kotlin-stdlib' '1.9.24'
$compiler = @(
    $stdlib
    Resolve-CacheJar 'org.jetbrains.kotlin' 'kotlin-compiler-embeddable' '1.9.24'
    Resolve-CacheJar 'org.jetbrains.kotlin' 'kotlin-script-runtime' '1.9.24'
    Resolve-CacheJar 'org.jetbrains.kotlin' 'kotlin-reflect' '1.6.10'
    Resolve-CacheJar 'org.jetbrains.intellij.deps' 'trove4j' '1.0.20200330'
    Resolve-CacheJar 'org.jetbrains' 'annotations' '13.0'
) -join $sep
$classpath = @(
    $stdlib
    $HostJar
    Resolve-CacheJar 'com.google.code.gson' 'gson' '2.11.0'
    Resolve-CacheJar 'junit' 'junit' '4.13.2'
    Resolve-CacheJar 'org.hamcrest' 'hamcrest-core' '1.3'
) -join $sep
$build = Join-Path $PSScriptRoot 'build/hostProbe'
[void][IO.Directory]::CreateDirectory($build)
$output = Join-Path $build 'probe.jar'
$source = Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -File -Recurse -Filter '*.kt' | ForEach-Object FullName
if ($CheckJournal) {
    foreach ($module in 'model','common','domain') {
        $jar = Get-Item -LiteralPath (Join-Path $PSScriptRoot "../$module/build/libs/$module.jar")
        $classpath += $sep + $jar.FullName
    }
    $classpath += $sep + (Resolve-CacheJar 'org.jetbrains.kotlinx' 'kotlinx-coroutines-core-jvm' '1.9.0')
    $source += (Get-Item -LiteralPath (Join-Path $PSScriptRoot '../../tools/eval/JournalSmoke.kt')).FullName
}
& java -Xmx512m '-Dfile.encoding=UTF-8' -cp $compiler org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 17 -classpath $classpath -d $output @source
if ($LASTEXITCODE) { throw 'Kotlin compilation failed' }
& java -Xmx256m -cp "$output$sep$classpath" org.junit.runner.JUnitCore com.dreamquick.core.embedding.MiniLmTest
if ($LASTEXITCODE) { throw 'Unit tests failed' }
& java -Xmx128m -cp "$output$sep$classpath" com.dreamquick.core.embedding.MiniLmOfflineProbe $ModelDir
if ($LASTEXITCODE) { throw 'MiniLM real model check failed' }
if ($CheckJournal) {
    & java -Xmx128m -cp "$output$sep$classpath" JournalSmokeKt $ModelDir
    if ($LASTEXITCODE) { throw 'Journal integration check failed' }
}
if ($EvalSplit) {
    if ($EvalSplit -eq 'explore') {
        $pairs = Join-Path $PSScriptRoot 'fixtures/explore.tsv'
    } else {
        $pairs = Join-Path $PSScriptRoot '../../tools/eval/dream_pairs.tsv'
    }
    & java -Xmx128m -cp "$output$sep$classpath" com.dreamquick.core.embedding.MiniLmRetrievalProbe $ModelDir $pairs $EvalSplit $Cutoff
    if ($LASTEXITCODE) { throw 'MiniLM retrieval evaluation failed' }
}
