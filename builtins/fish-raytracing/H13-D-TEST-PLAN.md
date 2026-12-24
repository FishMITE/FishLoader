# H13 D 测试计划 · Windows Vulkan RTX

**状态为待执行，未编译、未跑图。** 本计划覆盖 H13.10 区块流式加载、H13.11 动态重建、H13.12 游戏设置与成像，并串联 [A 动态场景](H13-A-TEST-PLAN.md)、[B 材质和采样](H13-B-TEST-PLAN.md)、[C 雨天和透光](H13-C-TEST-PLAN.md)。参数与功能边界见 [RTX.md](RTX.md)。每项分别记录通过、失败、环境阻塞或未测，不能用回退画面代替目标后端的结果。

## 1. 环境与构建

Windows x64、RTX 4090、JDK 25、R196 客户端和固定存档副本。记录代码版本及未提交改动、驱动、系统、HAGS、显示器或远程会话、桌面与实际帧缓冲尺寸。使用空白测试配置，保留原存档和个人设置。场景上方应有足够空地。稳定显示 2560 × 1440 后才做 2K 测量。HDR10 需要实际 HDR 输出，帧生成需要支持的驱动和调度条件。远程桌面能力不足时单列阻塞。

以下命令在项目根目录的同一 PowerShell 运行。先测无插件，再按 [原生构建说明](../../src/lwjgl3/native/rtx/README.md) 部署同一版本的 DLL 和生产版 Streamline 依赖。先保存旧版 DLL 用于兼容性测试。

```powershell
.\gradlew.bat compileVulkanShaders benchmarkClasses checkBuiltinBoundaries checkRtxScene checkRendererModes :builtins:fish-raytracing:test
if ($LASTEXITCODE -ne 0) { throw 'Build or scene probe failed' }
.\gradlew.bat :test --tests '*RtxOptionTest*'
if ($LASTEXITCODE -ne 0) { throw 'Video settings test failed' }
.\gradlew.bat launchTest --tests '*MixinTest*'
if ($LASTEXITCODE -ne 0) { throw 'Mixin test failed' }
cmake -S src/lwjgl3/native/rtx -B build/fish-rtx -A x64 -DNRD_SOURCE=C:/SDK/NRD-4.18.0 -DSTREAMLINE_SDK=C:/SDK/Streamline
if ($LASTEXITCODE -ne 0) { throw 'Configure failed' }
cmake --build build/fish-rtx --config Release --target FishRTX
if ($LASTEXITCODE -ne 0) { throw 'Native build failed' }
```

- [ ] 原生和 SDK 两种 SPIR-V、重建合成、内置滤波均编译。验证层单独跑启动、切世界、重建交换链和退出，检查图像格式、描述符上限、访问屏障、在途资源释放。计时关闭验证层。
- [ ] [场景探针](../../tests/graphics/lwjgl3/java/org/lwjglx/vulkan/RtxSceneProbe.java) 覆盖简化面、构建预算、常驻复用、动态顶点与相机参数。确认材质布局、预设匹配、开关依赖、语言资源和注入测试结果。
- [ ] 设备丢失、持续黑屏、显存持续增长、错误后端、世界切换后出现旧几何，立即停止该组并保留日志和原图。构建、画面和性能分别判定。

## 2. 可重复的运行与归档

```powershell
$fixture = 'C:\FishTest196\fixture'
if (!(Test-Path (Join-Path $fixture 'level.dat'))) { throw 'Missing R196 fixture' }
$results = Join-Path $PWD ('build\reports\h13-d\' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $results -Force | Out-Null
$archive = @{}
function Invoke-FishBatchD {
    param([Parameter(Mandatory)][string]$Name, [string]$Route = 'landscape',
          [string[]]$Extra = @(), [int]$Frames = 100, [string]$Size = '2560x1440',
          [int]$Distance = 1, [switch]$Timing, [switch]$Auto)
    $log = Join-Path $results "$Name.log"
    if (Test-Path $log) { throw "Duplicate name $Name" }
    $argsD = @('benchmarkVulkanTerrain','--console=plain',"-PworldFixture=$fixture",
        '-PprofileWorld=capped',"-PprofileRoute=$Route","-PprofileFrames=$Frames",
        "-PprofileResolution=$Size","-PprofileDistance=$Distance",'-PprofileCap=120',
        '-Dfish.rt.mode=rtx')
    if (!$Timing) {
        $argsD += '-Dfish.rtx.dynamicStats=true'
        if (!$Auto) { $argsD += '-PprofileRtxFixedExposure' }
    }
    $argsD += $Extra
    & .\gradlew.bat @argsD 2>&1 | Tee-Object -FilePath $log
    if ($LASTEXITCODE -ne 0) { throw "Run failed $Name" }
    $line = Select-String -Path $log -Pattern '^Archived (.+)$' | Select-Object -Last 1
    if (!$line) { throw "Missing archive $Name" }
    $dir = $line.Matches[0].Groups[1].Value.Trim()
    $archive[$Name] = $dir
    Add-Content (Join-Path $results 'archives.txt') "$Name $dir $argsD"
    foreach ($f in 'run.txt','profile.txt','trace.csv','frames.csv','rtx.csv') {
        if (!(Test-Path (Join-Path $dir $f))) { throw "Missing $f for $Name" }
    }
    if (@(Get-ChildItem (Join-Path $dir 'screenshots') -Filter '*.png').Count -ne 5) { throw "Bad PNG count $Name" }
    Select-String -Path $log -Pattern 'RTX KHR .*capture=true|RTX dynamic|evaluated=|FG presented=|disabling sampling'
}
$pan = '-PprofileRtxMotion'
$lib = '-Dfish.rtx.library=C:/FishRTX/FishRTX.dll'
$nrd = @($lib,'-Dfish.rtx.nrd=true')
$sr = @($lib,'-Dfish.rtx.streamline=C:/FishRTX/sl214','-Dfish.rtx.dlss=quality')
$rr = $sr + '-Dfish.rtx.rr=true'
$photo = @('-Dfish.rtx.preset=photo','-Dfish.rtx.captureSamples=256')
```

串行执行。日志未转发时读归档的 `logs/latest.log`。失败后先复制 `build/world/benchmarkVulkanTerrain`，再启动下一轮。标准预热 600 帧，在第 200、300、390、465、535 帧截图。检查五条 `capture=true` 和图片尺寸。**截图会等待几何，不能据此判定实时无空洞或无拖影。** 功能组另录连续画面并保留帧号，计时组关闭录像、验证层、诊断输出和帧生成。

## 3. H13.10 跑图、远景与资源回收

```powershell
Invoke-FishBatchD D10Full -Distance 0 -Extra @('-Dfish.rtx.streaming=false')
Invoke-FishBatchD D10Lod -Distance 0 -Extra @('-Dfish.rtx.lod=48','-Dfish.rtx.debug=lod')
Invoke-FishBatchD D10Near -Distance 0 -Extra @('-Dfish.rtx.lod=48')
Invoke-FishBatchD D10Slow travel -Distance 0 -Frames 1200 -Extra @('-Dfish.rtx.builds=1','-Dfish.rtx.buildTriangles=1024')
Invoke-FishBatchD D10Trim travel -Distance 0 -Frames 1200 -Extra @('-Dfish.rtx.sceneMiB=32')
Invoke-FishBatchD D10Photo landscape -Extra $photo
```

- [ ] 在大面积同色平墙和长地面上看到橙色简化面且 `lodSections>0`。跨阈值来回移动，对照全精度，检查纹理逐格重复、负坐标接缝、朝向、顶点颜色与阴影。没有可简化几何时换场景重测。
- [ ] 低预算时制造新的远处不透明区块，观察 `pendingCpu`、`pendingBlas` 先增加后在静止时归零。近景与透明层优先，允许首块超过三角形限额。`terrainBuilds` 含优先项，不能直接与远处上限比较。记录 `asRecordAndUploadUs` 和 `asGpuIntervalUs`，前者为 CPU 录制与上传。
- [ ] 确认 `trimmed>0` 才判定覆盖裁剪分支。观察山体、桥、树和水岸，已有光栅前景不应突然变为天空。检查镜面中缺失的远景并单列。普通 F2 应排空队列，允许仍有裁剪。拍照模式 `streaming=false`，比较同机位全精度。
- [ ] 连续跑图至少 10 分钟，穿越区块边界、反复折返、快速放置和破坏同一方块、重载资源、切世界 5 次。不能复活旧网格或留下黑块。回到小场景静置至少 300 帧，检查 AS 释放、属性缓冲回收、队列收敛及重复往返后的内存平台。性能记录中的 VMA 每 30 帧采样一次，可能漏掉短时尖峰。VMA 分配量与 AS 可能重叠，不能相加当作整卡显存。

## 4. H13.11 动态重建与 NVIDIA 分支

```powershell
foreach ($route in 'actors','pool','gallery','cabin') {
    $move = @($pan)
    if ($route -eq 'gallery') { $move += '-PprofileRtxGlass' }
    Invoke-FishBatchD "MV-$route" $route -Extra ($move + '-Dfish.rtx.debug=motion')
    Invoke-FishBatchD "Legacy-$route" $route -Extra ($move + '-Dfish.rtx.motion=false')
    Invoke-FishBatchD "Filter-$route" $route -Extra $move
    Invoke-FishBatchD "D-$route" $route -Extra ($move + $nrd + '-Dfish.rtx.nrdSpecular=false')
    Invoke-FishBatchD "DS-$route" $route -Extra ($move + $nrd)
    Invoke-FishBatchD "SR-$route" $route -Extra ($move + $sr)
    Invoke-FishBatchD "RR-$route" $route -Extra ($move + $rr)
}
Invoke-FishBatchD OldDll actors -Extra @($pan,'-Dfish.rtx.library=C:/FishRTX/legacy/FishRTX.dll','-Dfish.rtx.nrd=true')
Invoke-FishBatchD Missing actors -Extra @('-Dfish.rtx.library=C:/FishRTX/missing.dll','-Dfish.rtx.nrd=true')
$fg = $rr + '-Dfish.rtx.frameGeneration=true'
Invoke-FishBatchD FG actors -Extra ($fg + $pan) -Frames 600
Invoke-FishBatchD NoReflex actors -Extra ($fg + '-Dfish.rtx.reflex=false')
Invoke-FishBatchD HdrFG actors -Extra ($fg + '-Dfish.rtx.hdr10=true')
```

- [ ] 运动调试图红色为历史不可信程度，绿色为位移幅度，蓝色标透明面，较暗蓝色标模型。检查手臂摆动、切换物品、实体交叉、走出墙后、水面波纹和玻璃边缘。新露出的区域应快速拒绝历史，静止不透明背景应恢复稳定。转身、传送、换世界、资源重载和雨量突变后检查重置。水面跨 40 秒时钟回绕不能跳变。
- [ ] 对照同机位连续帧和无 SDK 的高采样参考图，逐帧记录轮廓重影持续帧数、水面和金属高光漂移、树叶闪烁与细线丢失。实体经过后背景连续 3 帧仍出现明显旧轮廓，或静止画面持续闪烁，标成缺陷。将运动调试图和正常渲染分开采集。
- [ ] 新 DLL 要求 `NRD RELAX`、`evaluated=true`、`split=true` 和 `NRD D+S`。关镜面或使用只支持旧接口的 DLL 应为 `split=false`、`NRD D`。检查黑色金属、白墙亮度、镜面能量和水面噪声，避免重复叠加。缺 DLL 应有回退证据且可继续游戏。
- [ ] SR 和 RR 各自要求对应日志及 `evaluated=true`，记录内部尺寸。RR 降为 SR、求值失败或回退 KHR 均单列。切换分辨率、最小化恢复和退出不得丢设备。
- [ ] FG 需连续出现 `FishLoader FG presented=` 大于 1 的记录，并检查 `FG + Reflex`、HUD 与菜单边缘。`FG ready` 仅代表可用。关 Reflex 或请求 HDR10 时不能生成帧。单独记录真实渲染 FPS 和实际呈现计数，不根据标记推断端到端延迟。

## 5. H13.12 设置、材质与成像

```powershell
java tests/benchmark/fixtures/MaterialFixture.java relief
if ($LASTEXITCODE -ne 0) { throw 'Material fixture failed' }
$pack = (Resolve-Path 'build/reports/vulkan/h13-d/Fish-Relief.zip').Path
foreach ($n in 32,64,128) {
    Invoke-FishBatchD "Detail$n" gallery -Extra @("-PprofileMaterialPack=$pack","-Dfish.rtx.materialResolution=$n")
}
Invoke-FishBatchD Flat gallery -Extra @("-PprofileMaterialPack=$pack",'-Dfish.rtx.materialResolution=128','-Dfish.rtx.parallax=false')
Invoke-FishBatchD Weather rainyard
Invoke-FishBatchD Dry rainyard -Extra @('-Dfish.rtx.weather=false')
Invoke-FishBatchD Auto cabin -Auto
Invoke-FishBatchD Fixed cabin -Auto -Extra @('-Dfish.rtx.autoExposure=false')
Invoke-FishBatchD Natural gallery -Extra @('-Dfish.rtx.grade=false','-Dfish.rtx.bloom=false')
Invoke-FishBatchD Pin gallery -Extra $photo
Invoke-FishBatchD Near gallery -Extra ($photo + @('-Dfish.rtx.aperture=0.12','-Dfish.rtx.focus=4'))
Invoke-FishBatchD Far gallery -Extra ($photo + @('-Dfish.rtx.aperture=0.12','-Dfish.rtx.focus=16'))
```

- [ ] Windows 视频设置选择 Vulkan 和 RTX，分别以中文和英文、最小窗口和 2K 查看滚动、提示、分组和诊断栏。逐个循环高、极限、电影、拍照，按 Shift 反向。修改单项出现自定义，取消不落盘，应用后重启生效，恢复默认后重启回极限。核对 `config/fish-video.json`，保留其他模组配置。用 `-Dfish.rtx.spp=3` 重启，确认预设与重置无法覆盖启动项，移除参数后恢复已保存的值。
- [ ] 测试 PBR、天气、灯光、NRD、DLSS、HDR10 和拍照模式的父子开关。诊断栏显示运行中的后端、队列与分配量，不能把待重启选项当成已运行。非 RTX、OpenGL 及 macOS 不显示该组。
- [ ] 资源包只在第 2、3 张启用。用斜视角检查高度、纹理方向和边缘，平坦贴图无偏移。走过 6、12、16、48 格观察过渡。第 4、5 张应恢复原始材质。开关天气对比雨量与湿地，另在露天录制超过 40 秒检查云影循环。
- [ ] 室内外移动测自动曝光，关自动后仍可调 EV。亮灯开关检查 Bloom 与调色，暗部不能持续发灰。HDR10 必须另查实际交换链色彩空间、亮度和显示器状态，SDR PNG 仅作构图参考。
- [ ] F2 拍照确认 `capture=true`、深度 16、采样至少 256、无 SDK 和流式简化。焦点从近移远，清晰区域应随之移动，零光圈回到针孔相机。4K 单独测等待时间与峰值内存，超时保留现场，不降分辨率代报。

## 6. 性能、回归与交付

```powershell
$high = @('-Dfish.rtx.spp=1','-Dfish.rtx.depth=6','-Dfish.rtx.lod=64','-Dfish.rtx.materialResolution=32','-Dfish.rtx.parallax=false','-Dfish.rtx.shafts=false','-Dfish.rtx.localFog=false')
$film = @('-Dfish.rtx.spp=2','-Dfish.rtx.depth=16','-Dfish.rtx.lod=128','-Dfish.rtx.materialResolution=128')
foreach ($i in 1..3) {
    Invoke-FishBatchD "High$i" travel -Timing -Frames 3000 -Extra ($high + $rr)
    Invoke-FishBatchD "Extreme$i" travel -Timing -Frames 3000 -Extra $rr
    Invoke-FishBatchD "Film$i" travel -Timing -Frames 3000 -Extra ($film + $rr)
    Invoke-FishBatchD "UHD$i" travel -Timing -Frames 3000 -Size '3840x2160' -Extra $rr
}
Invoke-FishBatchD Photo4K gallery -Size '3840x2160' -Extra ($photo + '-Dfish.rtx.materialResolution=128')
```

用同一存档、同一驱动和相同重建档位另测 H12.13 基线、当前无 SDK、关闭流式三组。`travel` 为短距离往返，另测真实连续跑图、原地 180° 转身和固定机位。按 `frame,submission` 对齐 `frames.csv`、`trace.csv` 和 `rtx.csv`。计时只用 `frames.csv` 的 `wall_ns`，平均 FPS 为 10⁹ 除以均值，1% low 为 10⁹ 除以最慢向上取整 1% 帧的平均耗时。另报 P95、P99、超过 33.3 ms 和 50 ms 的帧数、峰值 AS 与 VMA、队列收敛时间及实际后端。每档保留三次原始值，取中位数。120 FPS 封顶时标注受限。

| 目标，均不计生成帧 | 平均 FPS | 1% low |
| --- | ---: | ---: |
| 高 2K | 100 | 65 |
| 极限 2K | 75 | 50 |
| 电影 2K | 60 | 40 |
| 极限 4K | 60 | 40 |
| 拍照 4K | 离线 | 记录秒数 |

以上是目标，尚无实测结论。最后逐项复跑 A、B、C 的原始用例。旧计划中涉及动态历史、材质尺寸及 NRD 的预期以本批为准。明确区分当前的 GI 方向引导和完整 ReSTIR GI。水下与多层介质、流动水和冰、植被风动、粒子追踪等原构思没有对应的完整实现，不计入本批通过项。

| 用例 | 提交与环境 | 请求 / 实际后端 | 图像或日志路径 | 平均 / 1% low | 状态与缺陷 |
| --- | --- | --- | --- | --- | --- |
| D10 / D11 / D12 / A–C 回归（逐项复制） | 待填 | 待填 | 待填 | 待填 | 未测 |
