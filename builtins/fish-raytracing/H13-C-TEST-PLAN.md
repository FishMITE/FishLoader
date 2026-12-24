# H13 C 测试计划 · Windows Vulkan RTX

**状态为待执行。** 本批覆盖 H13.7 湿地与积水、H13.8 玻璃及水的透光阴影、H13.9 局部体积光。目标机为 Windows Server 2022 x64、RTX 4090、2560 × 1440。功能边界见 [RTX.md](RTX.md)。Metal 保持现状。

## 1. 环境与构建

记录源码版本与未提交文件、JDK 25、显卡驱动、会话类型、资源包与预设。使用 R196 固定存档副本，玩家上方 24 格处需有已加载的空旷区域。保持桌面可见、帧缓冲为 2560 × 1440。先用默认方块图集，确认玻璃有透明内部。旧测试包不包含本批。以下 PowerShell 片段从项目根目录依次运行。

```powershell
.\gradlew.bat compileVulkanShaders benchmarkClasses checkRtxScene checkRendererModes :builtins:fish-raytracing:test
if ($LASTEXITCODE -ne 0) { throw 'Build or RTX probe failed' }
.\gradlew.bat launchTest --tests '*MixinTest*'
if ($LASTEXITCODE -ne 0) { throw 'Mixin probe failed' }
```

- [ ] 原生与 SDK 两份 SPIR-V 均编译，原描述符与相机偏移保持不变。[RtxSceneProbe](../../tests/graphics/lwjgl3/java/org/lwjglx/vulkan/RtxSceneProbe.java) 覆盖雨量、父开关、无光源、仅玻璃、仅水与 A/B 位保留。
- [ ] `benchmarkClasses` 包含 [RainProbe](../../tests/benchmark/java/worldprobe/mixin/RainProbe.java) 和读图工具。测试模组注入以实际启动路线为准。普通客户端不加载该模组。
- [ ] 出现设备丢失、着色器或注入错误、持续黑屏、实墙透光、跨世界历史污染时停止该组计时，先保留现场。构建通过、功能通过、性能达标分开记录。SDK 回退单列。

## 2. 固定场景与运行函数

`rainyard` 在客户端搭建石板庭院，中央是圆石路，侧面有木棚与透明玻璃棚，背后有三块萤石。固定世界时间 18000，镜头朝 +Z，俯角 10°。测试模组控制镜头的雨量并屏蔽雨丝和水花，避免光栅粒子污染读图。实际游戏中的雨丝和水花另测。

| 截图序号 | 触发帧 | 雨量 | 隔墙 | 重点 |
| --- | --- | --- | --- | --- |
| 1 | 200 | 0 | 无 | 干地、晴夜灯雾基线 |
| 2 | 300 | 1 | 无 | 中央湿地与两侧棚下干地，雨夜灯雾 |
| 3 | 390 | 1 | 玻璃 | 透光衰减，玻璃边框，墙前灯雾 |
| 4 | 465 | 1 | 石墙 | 阻断墙后灯光，保持露天湿地 |
| 5 | 535 | 0 | 无 | 恢复第一张布局，旧湿地和墙影消失 |

第 550 帧起恢复雨夜玻璃墙，600 帧预热结束后才计时。五张预热截图不代表计时期间切换天气的成本。测试场几何见 [LocalLightingScene](../../tests/benchmark/java/worldprobe/LocalLightingScene.java)。

```powershell
$fixture = 'C:\FishTest196\fixture'
if (!(Test-Path (Join-Path $fixture 'level.dat'))) { throw 'Missing R196 fixture' }
$results = Join-Path $PWD ('build\reports\h13-c\' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $results -Force | Out-Null
$shots = @{}
function Invoke-FishBatchC {
    param(
        [Parameter(Mandatory)][string]$Name,
        [string]$Route = 'rainyard',
        [string[]]$Extra = @(),
        [int]$Frames = 100,
        [int]$Spp = 2,
        [switch]$Timing
    )
    $log = Join-Path $results "$Name.log"
    if (Test-Path $log) { throw "Run already exists $Name" }
    $options = @(
        'benchmarkVulkanTerrain','--console=plain',"-PworldFixture=$fixture",
        '-PprofileWorld=capped',"-PprofileRoute=$Route","-PprofileFrames=$Frames",
        '-PprofileResolution=2560x1440','-PprofileDistance=1','-PprofileCap=120',
        '-Dfish.rt.mode=rtx',"-Dfish.rtx.spp=$Spp",'-Dfish.rtx.depth=8',
        '-Dfish.rtx.frameGeneration=false','-Dfish.rtx.hdr10=false'
    )
    if ($Route -eq 'rainyard') {
        $options += @('-Dfish.rtx.entities=false','-Dfish.rtx.hand=false','-Dfish.rtx.dynamicLights=false')
    }
    if (!$Timing) { $options += '-PprofileRtxFixedExposure' }
    $options += $Extra
    & .\gradlew.bat @options 2>&1 | Tee-Object -FilePath $log
    if ($LASTEXITCODE -ne 0) { throw "Run failed $Name" }
    $line = Select-String -Path $log -Pattern '^Archived (.+)$' | Select-Object -Last 1
    if (!$line) { throw "Missing archive $Name" }
    $dir = $line.Matches[0].Groups[1].Value.Trim()
    $shots[$Name] = Join-Path $dir 'screenshots'
    Add-Content (Join-Path $results 'archives.txt') "$Name $dir"
    if (@(Get-ChildItem -LiteralPath $shots[$Name] -Filter '*.png').Count -ne 5) { throw "Bad PNG count $Name" }
    Select-String -Path $log -Pattern 'Rainyard frame=|RTX KHR .*capture=true|evaluated=|disabling sampling'
}
$dry = '-Dfish.rtx.wetness=false'
$binary = '-Dfish.rtx.transmission=false'
$clear = '-Dfish.rtx.localFog=false'
$off = @($dry,$binary,$clear)
$pan = '-PprofileRtxMotion'
$photo = @('-Dfish.rtx.preset=photo','-Dfish.rtx.captureSamples=256')
```

串行执行。核对每组归档 `run.txt`、`profile.txt`、`frames.csv`、`trace.csv`、五张原始 PNG 和实际后端。若终端未转发日志，检查 `logs/latest.log`。任务失败时先另存 `build/world/benchmarkVulkanTerrain` 的证据，后续运行会清理工作目录。截图日志应有五条 `FishLoader RTX KHR`，含 `capture=true`。庭院的 `rain` 应依次为 0、1、1、1、0。调试图使用固定曝光、无摇镜，不加 SDK、拍照或 HDR10。

## 3. 自动读图与开关对照

```powershell
Invoke-FishBatchC W1 -Extra @('-Dfish.rtx.debug=wetness')
Invoke-FishBatchC X1 -Extra @('-Dfish.rtx.debug=transmission')
Invoke-FishBatchC X2 -Extra @('-Dfish.rtx.debug=transmission',$binary)
Invoke-FishBatchC F1 -Extra @('-Dfish.rtx.debug=localFog')
Invoke-FishBatchC F2 -Extra @('-Dfish.rtx.debug=localFog',$clear)
java tests/benchmark/java/worldprobe/CheckRtxRainyard.java ($shots['W1']) ($shots['X1']) ($shots['X2']) ($shots['F1']) ($shots['F2'])
if ($LASTEXITCODE -ne 0) { throw 'Inspect rainyard images and logs' }
```

[CheckRtxRainyard](../../tests/benchmark/java/worldprobe/CheckRtxRainyard.java) 按文件名排序，检查五组共 25 张原图。固定地面区域为 x 128–2431、y 900–1379，中心区域为 x 1080–1479、y 550–729。原点在左上角。以下阈值为待校准的 8 位显示值，不用于反推物理透过率。

- [ ] W1 的 `debug=10`。干地两帧地面 RGB 均值之和小于 1，雨中三帧红与蓝均值各大于 5，第二帧绿均值大于 0.1。人工确认蓝色确实对应两侧棚下，中央红黄区域随世界坐标固定。绿色不足时记录存档坐标和噪声分布。
- [ ] X1、X2 的 `debug=11`。检查相机前 8 格。无遮挡中心均值大于 100，玻璃开启时大于 5 且比二值对照低超过 0.5，石墙两组均小于 1。复查边框应挡光，透明区域有衰减。贴图不含透明内部时该组不可比较。
- [ ] F1、F2 的 `debug=12`。只显示放大 12 倍的局部单次散射。雨夜无墙中心比晴夜高超过 1，玻璃后仍有贡献，石墙中心小于 1，关闭后每张中心小于 1。检查 F1 的 `localFog=true` 和实测样本数。仅靠黑图不能判通过。

## 4. 正常成像与单项回归

```powershell
Invoke-FishBatchC C0 -Extra $off
Invoke-FishBatchC C1
Invoke-FishBatchC W2 -Extra @($dry)
Invoke-FishBatchC X3 -Extra @($binary)
Invoke-FishBatchC F3 -Extra @($clear)
Invoke-FishBatchC W3 -Extra @('-Dfish.rt.materials=false','-Dfish.rtx.debug=wetness')
Invoke-FishBatchC X4 -Route pool -Extra @('-Dfish.rtx.debug=transmission')
Invoke-FishBatchC X5 -Route pool
Invoke-FishBatchC X6 -Route pool -Extra @($binary)
Invoke-FishBatchC X7 -Route pool -Extra @('-Dfish.rtx.caustics=false')
Invoke-FishBatchC X8 -Route gallery -Extra @('-PprofileRtxGlass','-Dfish.rtx.glass=false')
Invoke-FishBatchC X9 -Route gallery -Extra @('-PprofileRtxGlass')
Invoke-FishBatchC F4 -Route actors -Extra @('-Dfish.rtx.debug=localFog','-Dfish.rt.spatialLights=false')
Invoke-FishBatchC F5 -Route actors -Extra @('-Dfish.rtx.debug=localFog','-Dfish.rt.spatialLights=false','-Dfish.rtx.dynamicLights=false')
Invoke-FishBatchC F6 -Extra @('-Dfish.rtx.debug=localFog','-Dfish.rtx.atmosphere=false')
Invoke-FishBatchC F7 -Extra @('-Dfish.rtx.debug=localFog','-Dfish.rtx.lights=false')
```

| 组 | 判定 |
| --- | --- |
| C0、C1、W2、W3 | 对比同为雨夜的第二张。湿地有局部灯光倒影，保留砖缝和材质色。关闭湿地后两侧棚下仍与开启组接近。W3 调试图应黑。观察第五张是否恢复干地 |
| X3–X7 | 检查玻璃墙前地面和水池 1、3、6 格三档深度。X4 只量镜头前 8 格，命中实体池底的像素为黑。正常画面关注水程分色、岸线漏光、灯柱投影、焦散重复吸收。关闭焦散仍应有视线折射 |
| X8、X9 | 关闭玻璃后透明处按镂空测试，开启后能看到折射与反射，边框始终可见。再用 `water=false` 和 `glass=false` 同时关闭，确认 `transmission=false` |
| F3–F5 | F3 保留表面受光。F4 只留移动灯，按 [A 批次](H13-A-TEST-PLAN.md) 核对空手、火把、熔岩桶和掉落物，检查 `movingLights`。F5 无两类灯时应黑 |
| F6、F7 | 两个父开关各自能禁用局部光雾，`localFog=false` 且调试图为黑 |

手动进入普通客户端，在雨天走过木棚和玻璃棚、切换视角、穿过负坐标和区块边界，检查积水图案有无漂移和拼缝。拆盖屋顶、放置和移除玻璃、熄灭火把，记录旧亮斑持续帧数。用间隔一格的四道玻璃测试八个界面，增加第五道后直射阴影应保守阻断。实际游戏雨粒子、手持物、玻璃边缘和夜空背景需单独观察。记录水下视角已有回退行为。

## 5. 高采样、历史与 SDK

```powershell
Invoke-FishBatchC M1 -Extra @($pan,'-Dfish.rtx.denoise=false')
Invoke-FishBatchC M2 -Extra @($pan)
Invoke-FishBatchC M3 -Extra ($photo + @($pan))
Invoke-FishBatchC M4 -Route cornell -Extra $photo
java tests/benchmark/java/worldprobe/CheckRtxRoom.java ($shots['M4'])
if ($LASTEXITCODE -ne 0) { throw 'Sealed room regression' }
java tests/benchmark/java/worldprobe/CheckRtxMotion.java ($shots['M1']) ($shots['M2']) ($shots['M3'])
$motionResult = $LASTEXITCODE
```

- [ ] M1、M2 五张图各为 2 SPP，M3、M4 逐张至少 256 SPP，深度均为 8。M4 第三张封顶应全黑。M1–M3 比较的是同样开启 C 时滤波对误差的影响，不能用来证明 C 提升了物理准确度。记录每张与平均 RGB RMSE，区分读图失败和平均误差未下降。湿地低粗糙度区域可能跳过滤波。
- [ ] 在 [B 批次](H13-B-TEST-PLAN.md) 的 gallery 材质包、cabin 摇镜、cornell 和 alcove 恢复序列上复测，检查 PBR、DI、GI 的调试视图。注意天气跳变和玻璃编辑后历史残影。复测 A 的 actors 五张正常画面及手持灯倒影。
- [ ] 调整分辨率、退出再进世界、切换资源包，检查显存、漏光和跨场景污染。单独在启用 Vulkan 验证层的客户端检查读写同步与资源回收。性能任务不加 `-PvulkanValidation`。另启 Cinematic 确认不会使用 RTX 着色器和 C 开关。

确认 [FishRTX](../../src/lwjgl3/native/rtx/README.md) 的实际路径后，执行可用后端。无插件时标记为未执行。

```powershell
$lib = '-Dfish.rtx.library=C:/FishRTX/FishRTX.dll'
$sr = @($lib,'-Dfish.rtx.streamline=C:/FishRTX/sl214','-Dfish.rtx.dlss=quality')
$rr = $sr + @('-Dfish.rtx.rr=true')
$nrd = @($lib,'-Dfish.rtx.nrd=true')
Invoke-FishBatchC S1 -Spp 1 -Extra ($sr + @($pan))
Invoke-FishBatchC S2 -Spp 1 -Extra ($rr + @($pan))
Invoke-FishBatchC S3 -Spp 1 -Extra ($nrd + @($pan))
```

核对实际 `DLSS SR`、`DLSS RR`、`NRD RELAX`、`evaluated=true` 和内外分辨率。记录雨量突然变化、玻璃变实墙、撤墙时的拖影和曝光跳变。五帧截图只能观察稳定后结果，瞬态需另录连续帧。调试图与拍照模式均不能验证 SDK。

## 6. 2K 性能

```powershell
function Measure-FishBatchC {
    param([string]$Backend,[int]$Spp,[string[]]$Sdk = @())
    foreach ($i in 1..3) {
        $order = if ($i -eq 2) { @('full','off') } else { @('off','full') }
        foreach ($mode in $order) {
            $flags = @($pan) + $Sdk
            if ($mode -eq 'off') { $flags += $off }
            Invoke-FishBatchC "T-$Backend-$mode-$i" -Frames 1200 -Timing -Spp $Spp -Extra $flags
        }
    }
}
Measure-FishBatchC native 2
# 仅当 S2 已确认使用 RR 时运行
Measure-FishBatchC rr 1 $rr
```

每轮 1200 个有效计时帧，雨夜玻璃墙摇镜，8 次反弹上限、120 FPS 上限、SDR、无帧生成。每个后端分别取三轮中位数，比较三项全关与全开的差值。记录 wall、CPU、GPU、trace GPU 的 P50/P95/P99、1% low 和峰值显存。触顶时重点看 GPU 时间。若开销异常，固定其他参数，分别单关每项定位。沿用 A/B 的建议目标，RR Quality 1 SPP 的 wall P95 ≤ 16.67 ms、1% low ≥ 45 FPS。该值未实测。

| 组别 | 版本、实际后端、内部尺寸 | 证据目录 | 实测与差异 | 结论 |
| --- | --- | --- | --- | --- |
| 构建和注入 | — | — | — | 未执行 |
| W1–W3 及 C0/C1 | — | — | — | 未执行 |
| X1–X9 | — | — | — | 未执行 |
| F1–F7 | — | — | — | 未执行 |
| M1–M4 及 A/B 回归 | — | — | — | 未执行 |
| S1–S3 及回退 | — | — | — | 未执行 |
| 2K 性能与显存 | — | — | — | 未执行 |

| 后端与轮次 | 基线 / 开启 wall P95 ms | GPU / trace P95 ms | 1% low FPS | 峰值显存 MiB | 备注 |
| --- | --- | --- | --- | --- | --- |
| — | — | — | — | — | — |
