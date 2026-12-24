# H13 B 测试计划 · Windows Vulkan RTX

**状态为待执行。** 本轮检查 H13.4 PBR 材质、H13.5 ReSTIR DI 局部直接光、H13.6 漫反射 GI 方向引导。目标机为 Windows x64、RTX 4090、2560 × 1440。代码和开关见 [RTX.md](RTX.md)。动态场景仍按 [批次 A 计划](H13-A-TEST-PLAN.md) 回归。Metal 不在本轮范围内。

## 1. 判定规则

| 层次 | 通过条件 | 不能据此推断的内容 |
| --- | --- | --- |
| 构建 | 两个计算着色器、绑定探针、材质测试和注入检查通过 | 4090 已正确渲染 |
| 功能 | 日志、调试图和开关对照一致，切换资源和场景后无旧光残留 | 画质一定提高 |
| 画质 | 同机位、同曝光、同深度，与参考图对比并检查局部闪烁、漏光和拖影 | 性能达标 |
| 性能 | 同一实际后端、相同 SPP 三轮配对，帧时间与显存符合目标 | 换后端仍能得到相同帧率 |

出现设备丢失、着色器错误、持续黑屏、跨世界历史污染、封顶后仍有旧光、持续明显偏色或重复照明时，停止该组性能计时，先保留现场。SDK 回退单列。缺依赖、未执行、结果不可比较均不可填为通过。

## 2. 准备和构建

使用包含未提交文件的同一份源码、JDK 25、Gradle Wrapper、R196 客户端依赖和独立测试存档。存档上方需要空旷且区块已加载。保持可见桌面，确认实际帧缓冲为 2560 × 1440。记录版本、显卡驱动、会话类型和资源包顺序。默认开启 fish.rt.materials 与 fish.rt.materialMaps，确认本地没有覆盖这些开关。以下 PowerShell 片段从项目根目录依次运行。

```powershell
.\gradlew.bat compileVulkanShaders checkRtxScene checkRendererModes :builtins:fish-raytracing:test
if ($LASTEXITCODE -ne 0) { throw 'Build or RTX probe failed' }
.\gradlew.bat launchTest --tests '*MixinTest*'
if ($LASTEXITCODE -ne 0) { throw 'Mixin probe failed' }
java tests/benchmark/fixtures/MaterialFixture.java rtx
if ($LASTEXITCODE -ne 0) { throw 'Material fixture failed' }
```

- [ ] 两份 SPIR-V 的第 3 组描述符中，模型、上一帧、当前帧依次使用原生 6/7/8 和 SDK 16/17/18。检查 [RtxSceneProbe](../../tests/graphics/lwjgl3/java/org/lwjglx/vulkan/RtxSceneProbe.java) 的相机偏移、模型头、UV 旋转与镜像、退化 UV 和透明标志。
- [ ] [MaterialMapsTest](src/test/java/org/moddedmite/fishloader/builtin/raytracing/scene/MaterialMapsTest.java) 覆盖单平面与三平面、通道顺序、贴图优先级、缺图与 alpha 边界。确认任务没有显示 NO-SOURCE。
- [ ] [MaterialFixture](../../tests/benchmark/fixtures/MaterialFixture.java) 生成的 ZIP 只含测试用辅助贴图和元数据。未带 `rtx` 参数生成的是旧版对照包。

## 3. 公共运行函数

```powershell
$fixture = 'C:\FishTest196\fixture'
$pack = Join-Path $PWD 'build\reports\vulkan\h13-b\Fish-RTX-PBR.zip'
if (!(Test-Path (Join-Path $fixture 'level.dat'))) { throw 'Missing R196 fixture' }
if (!(Test-Path $pack)) { throw 'Missing RTX material pack' }
$results = Join-Path $PWD ('build\reports\h13-b\' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $results -Force | Out-Null
$shots = @{}
function Invoke-FishBatchB {
    param(
        [Parameter(Mandatory)][string]$Name,
        [Parameter(Mandatory)][string]$Route,
        [string[]]$Extra = @(),
        [int]$Frames = 100,
        [int]$Spp = 1,
        [switch]$Timing
    )
    $log = Join-Path $results "$Name.log"
    if (Test-Path $log) { throw "Run already exists $Name" }
    $options = @(
        'benchmarkVulkanTerrain','--console=plain',"-PworldFixture=$fixture",
        '-PprofileWorld=capped',"-PprofileRoute=$Route","-PprofileFrames=$Frames",
        '-PprofileResolution=2560x1440','-PprofileDistance=1','-PprofileCap=120',
        '-Dfish.rt.mode=rtx','-Dfish.rt.spatialLights=true',
        "-Dfish.rtx.spp=$Spp",'-Dfish.rtx.depth=8','-Dfish.rtx.frameGeneration=false',
        '-Dfish.rtx.hdr10=false'
    )
    if (!$Timing) { $options += '-PprofileRtxFixedExposure' }
    $options += $Extra
    & .\gradlew.bat @options 2>&1 | Tee-Object -FilePath $log
    if ($LASTEXITCODE -ne 0) { throw "Run failed $Name" }
    $line = Select-String -Path $log -Pattern '^Archived (.+)$' | Select-Object -Last 1
    if (!$line) { throw "No archive for $Name" }
    $dir = $line.Matches[0].Groups[1].Value.Trim()
    $shots[$Name] = Join-Path $dir 'screenshots'
    Add-Content (Join-Path $results 'archives.txt') "$Name $dir"
    Select-String -Path $log -Pattern 'material maps |RTX KHR .*capture=true|evaluated=|Recovery edit|disabling sampling'
}
$noDI = '-Dfish.rtx.restir=false'
$noGI = '-Dfish.rtx.giReuse=false'
$noPbr = '-Dfish.rtx.pbr=false'
$pan = '-PprofileRtxMotion'
$raw = '-Dfish.rtx.denoise=false'
$photo = @('-Dfish.rtx.preset=photo','-Dfish.rtx.captureSamples=256')
```

串行运行。每组核对归档中的 `run.txt`、`profile.txt`、`frames.csv`、`trace.csv` 和原始 PNG。若控制台未转发客户端日志，查看 `logs/latest.log`。失败后先另存 `build/world/benchmarkVulkanTerrain` 中的日志和截图，下一次运行会清理工作目录。常规截图触发帧依次为 200、300、390、465、535。恢复序列使用独立帧号。

检查 `FishLoader RTX KHR` 和实际输出尺寸。日志中 `reservoirHistory=true` 表示当帧允许读取历史，逐像素接受情况看调试图。原生静止时可能累积到上限，比较 1 SPP 时使用摇镜并核对每张截图的 samples。调试图关闭 SDK 和后处理，颜色只作通道判读，不从截图反推线性数值。

## 4. H13.4 · 材质与热重载

```powershell
$overlay = "-PprofileMaterialPack=$pack"
Invoke-FishBatchB P1 gallery -Extra @($overlay,$noDI,$noGI)
Invoke-FishBatchB P2 gallery -Extra @($overlay,$noDI,$noGI,$noPbr)
Invoke-FishBatchB P3 gallery -Extra @($overlay,'-Dfish.rtx.debug=pbr')
Invoke-FishBatchB P4 gallery -Extra @($overlay,'-Dfish.rtx.debug=material')
Invoke-FishBatchB P5 gallery -Extra @($overlay,'-Dfish.rtx.debug=pbr','-PprofileRtxGlass')
```

| 检查 | 预期 |
| --- | --- |
| P1、P2 | 第一张无覆盖包，第二、三张启用，第四、五张移除。对照同一组的首尾和同一帧的两组差异。启用覆盖包期间 P1 应读到 specular 和 emissive，P2 保留传统法线和 ORM |
| P3 | 红为 AO，绿为粗糙度，蓝为发光强度。金块两半的绿通道不同，黑曜石出现蓝色十字信号。铁块优先读取 ORM，不应出现与金块相同的半幅分割 |
| P4 | 反射率、粗糙度和漫反射占比应匹配金属与非金属分区。观察地面与背墙方向、对角线接缝和镜像面。P1 的普通画面检查青色发光与金属高光 |
| P5 | 玻璃透明区域在 PBR 调试图中为黑，边框按实际命中显示。移除资源包后无旧十字、错位或全局黑屏 |

另测 `fish.rt.materialMaps=false`、纯色材质包、损坏 PNG、宽度超过 1024 的辅助图及资源重载五次。检查缺图回退和显存稳定性。普通材质关闭时保留基础着色。自发光贴图不会新增游戏亮度或自动注册为 LightGrid 光源。

## 5. H13.5 · ReSTIR DI

```powershell
Invoke-FishBatchB D1 cabin -Extra @($pan,$raw,$noGI,$noDI)
Invoke-FishBatchB D2 cabin -Extra @($pan,$raw,$noGI)
Invoke-FishBatchB D3 cabin -Extra @($pan,$noGI,'-Dfish.rtx.debug=restir')
Invoke-FishBatchB D4 cabin -Extra @($pan,$noGI,$noDI,'-Dfish.rtx.debug=restir')
Invoke-FishBatchB D5 cabin -Extra ($photo + @($pan))
Invoke-FishBatchB D6 actors -Extra @($pan)
```

- [ ] D1、D2、D5 使用相同摇镜与曝光。中间火把依次为开、关、开、开、开，第四张有挡墙，第五张撤墙。两侧固定灯保留。检查灯灭后的旧亮斑、墙后漏光、墙边随机亮点和光源重新出现时的闪变。
- [ ] D3 中红色表示保留当前样本，绿色表示有历史参与，蓝色叠加表示最终样本被挡。黄色表示历史参加但新样本胜出，单独绿色表示历史胜出且可见。D4 的地形应无 DI 调试信号。黑色也可能来自没有候选的表面，以有灯照亮的同一块地面作判断。
- [ ] D6 核对移动火把、掉落物和僵尸。移动光独立抽样，检查移动阴影和手部没有滞留历史。另用 `mine` 做熔岩密集光源对照，关闭 `fish.rtx.lights` 后应见 `restir=false`。

## 6. H13.6 · 间接光与历史失效

```powershell
Invoke-FishBatchB G1 cornell -Extra @($pan,$raw,$noDI,$noGI)
Invoke-FishBatchB G2 cornell -Extra @($pan,$raw,$noDI)
Invoke-FishBatchB G3 cornell -Extra @($pan,$noDI,'-Dfish.rtx.debug=giReuse')
Invoke-FishBatchB G4 cornell -Extra ($photo + @($pan))
Invoke-FishBatchB G5 alcove -Extra @($noDI,$noGI,'-PprofileLightSequence=recovery')
Invoke-FishBatchB G6 alcove -Extra @($noDI,'-PprofileLightSequence=recovery')
Invoke-FishBatchB G7 cornell -Extra $photo
java tests/benchmark/java/worldprobe/CheckRtxRoom.java ($shots['G7'])
if ($LASTEXITCODE -ne 0) { throw 'Cornell photo check failed' }
```

- [ ] G1–G4 检查白墙间接染色随红蓝墙交换，第三张封顶应暗，第四张开窗应恢复，第五张为正午。G3 绿色表示找到可用方向，红色表示选择引导分布，蓝色表示历史年龄。无可用历史或被排除的表面应黑。另关闭 giReuse 重跑 G3，检查信号消失。
- [ ] G5、G6 对比编辑后第 1、2、8、24、88 帧的 `recovery-*.png` 和 `Recovery edit` 日志，重点检查层板下方的旧色与暗部 MAE。该序列只覆盖换色恢复，封顶另看常规截图。
- [ ] G7 为固定机位的独立拍照回归。要求五张图均至少 256 SPP，日志显示两项采样复用关闭。第三张 RGB 全零，其他各张至少四分之一像素非黑。若失败，先排除 HUD、发光贴图、实体、视角偏差和场景未封闭。

## 7. 画质比较和后端回归

```powershell
java tests/benchmark/java/worldprobe/CheckRtxMotion.java ($shots['D1']) ($shots['D2']) ($shots['D5'])
$diResult = $LASTEXITCODE
java tests/benchmark/java/worldprobe/CheckRtxMotion.java ($shots['G1']) ($shots['G2']) ($shots['G4'])
$giResult = $LASTEXITCODE
```

[CheckRtxMotion](../../tests/benchmark/java/worldprobe/CheckRtxMotion.java) 比较三组各五张 PNG 的 8 位 RGB RMSE。工具沿用旧版 adaptive 命名，本轮第二组代表启用待测功能。先确认五组机位一一对应、参考图达到 256 SPP、没有缺图或退回 Cinematic。非零退出码需区分读图失败和平均误差未下降。记录逐图与平均值。平均值下降且未引入明显偏色、拖影或局部闪烁，才可报告该场景画质改善。该比较不能单独证明时序稳定性。

- [ ] 在 `gallery`、`cabin`、`cornell` 用默认滤波全开重跑，同一组分别关闭三项功能。追加 `pool`、`grove` 和 [批次 A 动态路线](H13-A-TEST-PLAN.md) 检查透光、植被、实体和手部。单独启动 Cinematic 检查回退。
- [ ] 在可用的 DLSS SR、RR、NRD 后端分别重跑 `cabin` 和 `actors`。核对实际 `evaluated=true`、输入输出尺寸和后端名称。SDK 试验不用 debug 或 photo。手动急转超过 30°、跨 16 格边界、传送、调整分辨率、退出再进世界，观察是否出现上一场景的亮斑。
- [ ] 单独运行启用 Vulkan 验证层的客户端，检查渲染、重建、切换窗口和退出时的描述符、布局与读写同步报错。性能任务不允许加 `-PvulkanValidation`。

## 8. 2K 性能与记录

```powershell
function Measure-FishBatchB {
    param([string]$Backend,[int]$Spp,[string[]]$Sdk = @())
    foreach ($i in 1..3) {
        $order = if ($i -eq 2) { @('full','off') } else { @('off','full') }
        foreach ($mode in $order) {
            $flags = @($pan) + $Sdk
            if ($mode -eq 'off') { $flags += @($noPbr,$noDI,$noGI) }
            Invoke-FishBatchB "T-$Backend-$mode-$i" cabin -Frames 1200 -Timing -Spp $Spp -Extra $flags
        }
    }
}
Measure-FishBatchB native 2
```

确认可用 [FishRTX](../../src/lwjgl3/native/rtx/README.md) 后，按实际路径执行 RR 组。

```powershell
$rr = @('-Dfish.rtx.library=C:/FishRTX/FishRTX.dll','-Dfish.rtx.streamline=C:/FishRTX/sl214',
        '-Dfish.rtx.dlss=quality','-Dfish.rtx.rr=true')
Measure-FishBatchB rr 1 $rr
```

每轮检查 1200 个有效计时帧，记录预热以外的 wall、CPU 和 GPU P50/P95/P99、1% low 和峰值显存。比较同一后端三轮中位数，上限 120 FPS 时重点看 GPU 时间。开关合计差值含材质和两项复用成本，异常时单独关一项重跑。历史图预算为内部宽 × 高 × 64 字节，原生 2K 约 225 MiB，另有分配对齐和驱动开销。反复调整分辨率后检查显存能否稳定。RR Quality 1 SPP 的建议目标沿用 A 批次，wall P95 ≤ 16.67 ms、1% low ≥ 45 FPS。该值待实测校准。

| 组别 | 版本 / 后端 / 内部尺寸 | 配置与证据路径 | 期望与实际差异 | 结论与复测 |
| --- | --- | --- | --- | --- |
| 构建与探针 | — | — | — | 未执行 |
| P1–P5 | — | — | — | 未执行 |
| D1–D6 | — | — | — | 未执行 |
| G1–G7 | — | — | — | 未执行 |
| SDK 与历史失效 | — | — | — | 未执行 |
| 性能 | — | — | — | 未执行 |

| 场景 / 轮次 | 基线和开启组 RMSE | MAE / 拖影帧数 | wall / CPU / GPU P95 ms | 1% low FPS | 峰值显存 MiB |
| --- | --- | --- | --- | --- | --- |
| — | — | — | — | — | — |
