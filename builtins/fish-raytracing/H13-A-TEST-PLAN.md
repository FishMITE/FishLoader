# H13 A 测试计划 · Windows Vulkan RTX

**状态为待执行。** 本文覆盖 H13.1 动态场景、H13.2 实体与方块实体、H13.3 第一人称与移动光源。目标机器为 Windows Server 2022 x64、RTX 4090、2560 × 1440。Metal 不在本轮范围内。实现边界与参数见 [RTX.md](RTX.md#h131133--动态场景与移动光源)。

## 1. 执行顺序与判定

| 顺序 | 要回答的问题 | 通过条件 |
| --- | --- | --- |
| A · 构建 | 两个着色器变体、Java 和 R196 注入点能否一起工作 | 构建与指定探针通过，测试有实际执行记录 |
| B · 接入 | 哪些物体真正进入光追 | 正常图、分类图、截图日志三者对应，三个独立开关和全部关闭均符合预期 |
| C · 画质 | 动态模型、光照、倒影和运动是否可信 | 五组固定机位对照及手动场景无可复现的明显错误 |
| D · 重建与稳定性 | 重建、回退、世界切换和超预算时是否稳定 | 记录实际后端，回退保留可见模型，无崩溃、残影累积或持续资源增长 |
| E · 性能 | 2K 下的帧时间和新增开销是多少 | 同配置三轮可比较，分别报告原生和重建结果 |

A 失败时先修复构建。B 未确认 KHR 或缺少关键模型时暂停画质和性能结论。每项填写 **通过 / 失败 / 阻塞 / 未执行**。缺依赖、未得到目标后端或证据不足时标为阻塞。已知限制单列，保留复现证据。只有目标配置完成对应测试后，才对该配置给出结论。

## 2. 环境与构建

- 使用含 H13 A 的同一份源码、JDK 25、项目 Gradle Wrapper、R196 游戏依赖和固定资源包。记录 Git 版本与工作树差异，未提交文件随源码一同保存。旧 H12.13 客户端不能验证 H13 A。
- 在 4090 所在的 Windows 交互桌面内运行。保持会话、分辨率、显示缩放、驱动、电源配置及后台负载一致。记录游戏选中的 Vulkan 设备和实际输出尺寸。保留游戏原始 PNG，远程桌面截图仅用于说明操作。
- 使用含 `level.dat` 的独立存档副本，放在基准工作目录外。下文示例为 `C:\FishTest196\fixture`。确认主世界内玩家安全存活。所有 PowerShell 命令均从仓库根目录执行。
- 主对照使用 SDR、关闭帧生成，固定视距参数 1、帧率上限 120、每帧 2 SPP、最大反弹深度 8。记录资源包、实际输入与输出尺寸。先跑内置滤波，再单独加载 SDK。

### A · 本地构建与探针

```powershell
.\gradlew.bat compileVulkanShaders checkRtxScene checkRendererModes :builtins:fish-raytracing:test
if ($LASTEXITCODE -ne 0) { throw 'H13 A build or probe failed' }
.\gradlew.bat launchTest --tests '*MixinTest*'
if ($LASTEXITCODE -ne 0) { throw 'R196 Mixin probe failed' }
```

在 macOS 做源码检查时可将命令入口换成 `./gradlew`。两条命令分别运行。保留构建日志与测试报告，检查任务是否被跳过或显示 `NO-SOURCE`。首次验收需要重新执行时加 `--rerun-tasks`。

- [ ] `rtx.comp`、`rtx-sdk.comp` 均生成 SPIR-V，动态模型缓冲区布局与 CPU 写入一致。
- [ ] [RtxSceneProbe](../../tests/graphics/lwjgl3/java/org/lwjglx/vulkan/RtxSceneProbe.java) 覆盖四边形拆分、负坐标、前后姿态、可见性掩码、贴图子区域和光源上限。
- [ ] 渲染器选择探针通过。R196 客户端的实体、方块实体、阴影、第一人称注入点命中，服务端启动无客户端类加载异常。

## 3. 固定场景与可复用命令

以下函数仅在当前 PowerShell 会话中定义。每次调用启动独立进程。先执行 B 组，再按需运行后续各组。主机没有源码和 Gradle 依赖时，先准备开发环境，单独的客户端发布包无法运行这些任务。

```powershell
$fixture = 'C:\FishTest196\fixture'
if (!(Test-Path (Join-Path $fixture 'level.dat'))) { throw 'Missing R196 fixture' }
$results = Join-Path $PWD ('build\reports\h13-a\' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $results -Force | Out-Null

function Invoke-FishActors {
    param(
        [Parameter(Mandatory)][string]$Name,
        [string[]]$Extra = @(),
        [int]$Frames = 100,
        [int]$Spp = 2,
        [switch]$Timing
    )
    $log = Join-Path $results "$Name.log"
    if (Test-Path $log) { throw "Run already exists: $Name" }
    $options = @(
        'benchmarkVulkanTerrain', '--console=plain', "-PworldFixture=$fixture",
        '-PprofileWorld=capped', '-PprofileRoute=actors', "-PprofileFrames=$Frames",
        '-PprofileResolution=2560x1440', '-PprofileDistance=1', '-PprofileCap=120',
        '-Dfish.rt.mode=rtx', '-Dfish.rt.spatialLights=true', '-Dfish.rtx.lights=true',
        "-Dfish.rtx.spp=$Spp", '-Dfish.rtx.depth=8', '-Dfish.rtx.water=true',
        '-Dfish.rtx.frameGeneration=false', '-Dfish.rtx.hdr10=false'
    )
    if (!$Timing) { $options += '-Dfish.rtx.dynamicStats=true' }
    $options += $Extra
    & .\gradlew.bat @options 2>&1 | Tee-Object -FilePath $log
    if ($LASTEXITCODE -ne 0) { throw "Benchmark failed: $Name" }
    Select-String -Path $log -Pattern 'Archived |FishLoader RTX KHR .*capture=true|evaluated='
}
```

每次成功后把控制台 `Archived` 指向的目录与同名日志配对。归档位于 `build/reports/vulkan/benchmarkVulkanTerrain-actors-*`，含 `run.txt`、`profile.txt`、`frames.csv`、`trace.csv` 和截图，另检查是否有 `logs/latest.log`。失败时先复制 `build/world/benchmarkVulkanTerrain/` 内的日志和截图再重跑，下一次启动会清理工作目录中的旧截图。避免并发跑同一任务。

### B · 最小对照矩阵

```powershell
$off = @('-Dfish.rtx.entities=false','-Dfish.rtx.hand=false','-Dfish.rtx.dynamicLights=false')
Invoke-FishActors -Name B1-full
Invoke-FishActors -Name B2-mask -Extra @('-Dfish.rtx.debug=actors')
Invoke-FishActors -Name B3-no-entities -Extra @('-Dfish.rtx.entities=false')
Invoke-FishActors -Name B4-no-hand -Extra @('-Dfish.rtx.hand=false')
Invoke-FishActors -Name B5-no-lights -Extra @('-Dfish.rtx.dynamicLights=false')
Invoke-FishActors -Name B6-off -Extra $off
```

| 组 | 查看五条 `FishLoader RTX KHR` 且 `capture=true` 的记录 | 图像判定 |
| --- | --- | --- |
| B1 | `debug=0`，`modelTriangles>0`，持物时 `handTriangles>0`，标准场景 `rejectedDraws=0` | 模型没有双层、穿帮或整块黑贴图，水面反射与实体位置对应 |
| B2 | `debug=6`，几何计数与 B1 同量级 | 暗色地形、绿色世界模型、蓝色手部或普通工具、橙色发光物。发光色优先，HUD 和光栅叠层不参与分类 |
| B3 | `actors=0`、`modelTriangles=0`，持物仍可有手部三角形和光源 | 世界实体仍由光栅绘制，模型的光追投影与倒影消失 |
| B4 | `handTriangles=0`，世界模型和移动光源保留 | 手持物仍可见，手持照明使用相机偏移，光源位置允许变化 |
| B5 | `movingLights=0`，模型与手部几何保留 | 手持和掉落物不再提供动态照明。暗室可能很暗，用 B2 或额外的材质图判断几何 |
| B6 | 上述动态计数均为零，地形仍有 KHR 记录 | 保留光栅实体和手部，地形光追正常。此组是同版本功能关闭对照 |

检查每组恰有五张 2560 × 1440 PNG，按生成顺序与日志配对。若实际尺寸不符或回退到 Cinematic，记录原因后重跑。不要仅凭 `RTX requested`、`options` 或桌面 GPU 利用率认定动态光追生效。

### C · 五张截图的判读

取自 [ShadowScene](../../tests/benchmark/java/worldprobe/ShadowScene.java) 和 [DynamicScene](../../tests/benchmark/java/worldprobe/DynamicScene.java)。帧号表示预热期间的截图触发点。僵尸持续横移，优先比较**同一帧号**的不同配置。

| 序号 / 帧 | 画面 | 预期移动光源数¹ | 必看区域 |
| --- | --- | --- | --- |
| 1 / 200 | 空手 | 0 | 暗室基线，B2 中确认僵尸、箱子和手部轮廓。不能仅凭正常图偏暗判错 |
| 2 / 300 | 手持火把 | 1 | 与 B5 同帧对照近处地面和石壁，检查火光、遮挡、僵尸阴影及水面倒影 |
| 3 / 390 | 熔岩桶 | 1 | 桶口与附近表面有暖光响应，切换后无另一支悬空火把或旧光斑 |
| 4 / 465 | 铁镐与掉落火把 | 1 | 金属头和木柄高光有区分，地面光斑跟随掉落物，铁镐不额外发光 |
| 5 / 535 | 空手与掉落火把 | 1 | 铁镐消失，掉落物和照明保留，手部无旧工具轮廓 |

¹ 仅计脚本光源。若存档另有燃烧实体或发光掉落物，先排除干扰再做精确计数。第 550 帧起手持火把与掉落火把同时存在，预期 2 个，查后续 `FishLoader RTX dynamic`。自动曝光会改变整帧亮度，比较相同石壁区域、阴影边界与位置，避免用全图平均亮度判断光源强度。

**拍照参考与运动对照**

```powershell
Invoke-FishActors -Name C1-photo -Spp 1 -Extra @('-Dfish.rtx.preset=photo','-Dfish.rtx.captureSamples=256')
Invoke-FishActors -Name C2-pan -Extra @('-PprofileRtxMotion')
```

C1 的五条截图记录应为 `debug=0`、`samples` 分子至少 256。检查同一张图内的手、僵尸、倒影没有多重轮廓。拍照耗时单记。C2 检查摇镜时手部仍相对屏幕稳定。离散截图无法判断连续拖影，另在交互客户端录制同配置的转身、挥镐、切物品和遮挡揭露过程。逐帧看手边、僵尸轮廓和水面，不接受稳定复现的双影、错位或光源滞留。

## 4. D · 实机补测

### 重建后端

仅在对应插件已安装时运行。下例使用 [FishRTX](../../src/lwjgl3/native/rtx/README.md) 示例目录，替换为实机路径。先用同为 1 SPP 的内置滤波做对照。

```powershell
$dll = '-Dfish.rtx.library=C:/FishRTX/FishRTX.dll'
$sr = @($dll,'-Dfish.rtx.streamline=C:/FishRTX/sl214','-Dfish.rtx.dlss=quality')
$rr = $sr + @('-Dfish.rtx.rr=true')
$nrd = @($dll,'-Dfish.rtx.nrd=true')
Invoke-FishActors -Name D1-internal -Spp 1
Invoke-FishActors -Name D2-sr -Spp 1 -Extra $sr
Invoke-FishActors -Name D3-rr -Spp 1 -Extra $rr
Invoke-FishActors -Name D4-nrd -Spp 1 -Extra $nrd
```

- [ ] D2、D3、D4 分别找到 `DLSS SR`、`DLSS RR`、`NRD RELAX` 与 `evaluated=true`，记录输入、输出尺寸和求值失败日志。RR 回退到 SR 时可记录回退成功，RR 仍为未验收。
- [ ] 分别追加 `-PprofileRtxMotion` 做同机位运动对照。检查抖动、拖影、脱离物体的阴影、暴露背景的残留和切换物品后的历史。调试图与拍照绕过 SDK，不能证明重建成功。
- [ ] 用不存在的测试 DLL 路径单独启动模拟插件缺失，无需移动已安装文件。预期仍有 KHR、内置滤波和正常画面。另在确实不支持 KHR 且支持 Cinematic 的环境检查整条路径回退，缺少设备则标为阻塞。

### 手动场景清单

使用独立测试世界。保留每项的短视频或前后截图及同段日志。以下行为不会被五张固定截图完整覆盖。

| 编号 | 操作 | 通过标准 |
| --- | --- | --- |
| D5 | 第一、第三人称来回切换，穿脱盔甲，开合箱子，拾取掉落物 | 无双重身体或重复椭圆影，装备与箱盖随姿态变化，消失物体不再投影 |
| D6 | 持火把贴墙、挥动、切空手、丢弃再拾取。让燃烧生物经过实体墙并熄灭 | 光源随动作更新，墙后无明显直射穿透，熄灭后不残留。核对物品数量与方块光照值不受渲染开关改变 |
| D7 | 横跨正负坐标和 16 格边界，快速转身、改变 FOV、调整窗口大小 | 模型不瞬移、手部不异常缩放、HUD 可读，重新稳定后无持久残影 |
| D8 | 在 40 格内放置超过 16 个独立发光掉落实体，避免合堆，玩家同时持火把。逐步移走近处光源 | `movingLights≤16`，手持光源保留，远近候选能替换。区分 40 格候选范围与 12 格直接照明距离 |
| D9 | 逐步增加模型或使用大贴图，直到触发预算，随后恢复标准场景 | 世界与手部各不超过 65536 个三角形。发生批次拒绝时 `rejectedDraws` 增加，超预算模型仍走光栅。缺贴图镜像也可能直接回退，不强求计数增加 |
| D10 | 同进程连续进出同一世界 5 次，重载资源包，再持续游玩 15 分钟 | 无设备丢失、崩溃、跨世界旧贴图或旧光源。每轮同机位预热后记录显存、进程内存、`asStorageBytes`。持续单向增长时延长复测并定位 |
| D11 | 关闭三项动态功能，按 [H12 回归步骤](RTX.md#验证) 重跑 cornell、pool 和 cabin，另启动一次 Cinematic | 封闭房间无漏光，静水反射与地形遮挡正常，非 RTX 路径仍显示实体与手部 |

**已知边界**　视锥外未提交的模型可能从阴影和反射中消失。第一人称手部不参与世界反射与遮挡。附魔、粒子和特殊混合层保留光栅。记录这些限制的可见程度，将视野内模型丢失、双重绘制和持续拖影单独列为缺陷。

## 5. E · 2K 性能与准入

`actors` 先预热 600 帧，五张截图发生在预热期。正式样本覆盖移动僵尸、手持火把和掉落火把同时存在的负载，无法据此推算单次换物品的开销。正式计时关闭额外动态统计，另用 B1 诊断日志定位构建成本。保持窗口可见，在同一会话串行执行。

```powershell
function Measure-FishActors {
    param([string]$Backend, [int]$Spp, [string[]]$BackendFlags = @())
    foreach ($i in 1..3) {
        $order = if ($i -eq 2) { @('full','off') } else { @('off','full') }
        foreach ($mode in $order) {
            $flags = $BackendFlags
            if ($mode -eq 'off') { $flags = $BackendFlags + $off }
            Invoke-FishActors -Name "E-$Backend-$mode-$i" -Frames 1200 -Timing -Spp $Spp -Extra $flags
        }
    }
}
Measure-FishActors -Backend native -Spp 2
```

D3 已确认 RR 后，再执行下面的 RR 对照。若采用 SR 或 NRD，独立命名并保持组内 SPP 一致。不要跨不同后端计算动态功能开销。

```powershell
Measure-FishActors -Backend rr -Spp 1 -BackendFlags $rr
```

1. 读取 `profile.txt` 的 wall、CPU、GPU P50/P95/P99 和 1% low FPS。核对 `frames.csv` 有 1200 条有效样本，缺失 GPU 时间标为不可用。报告三轮各值和各指标中位数，保留异常轮并记录原因。
2. 比较同一后端的开启组与关闭组。P95 增量为两组 P95 中位数之差，相对增幅为增量除以关闭组 P95 中位数。关闭组可能恢复静态累积和历史滤波，差值反映整体影响。120 FPS 上限附近同时看 GPU 时间，避免把限帧误判为没有开销。
3. 单列 B1 的 `asRecordAndUploadUs`、`asGpuIntervalUs`、`asStorageBytes`、`dynamicBytes` 和拒绝数。CPU 包含属性上传，GPU 区间可能含等待，显存统计不含驱动及全部临时缓冲。日志单位 µs 除以 1000 转 ms。无时间戳时留空。
4. **建议目标，待实测校准**　以 2K、RR Quality、1 SPP、深度 8、关闭帧生成为实时目标档，wall P95 ≤ 16.67 ms、1% low ≥ 45 FPS。未达到时记录实际值和瓶颈。原生 2 SPP 单独报告。功能通过与性能达标分开判定。

## 6. 结果记录模板

每轮复制本节到测试报告。附上归档路径、原始 PNG、录屏和控制台日志。提交缺陷时保留最小复现命令和有问题的帧号。

- 日期 / 测试人 / Git 版本及未提交差异 / JDK / Windows / 驱动 / GPU
- 存档副本 / 资源包 / 视距 / 显示会话 / 输出与内部尺寸 / 实际后端
- 构建与探针结果 / 功能结论 / 性能结论 / 已知限制 / 阻塞项

| 编号 | 配置与证据路径 | 期望 | 实际 | 状态 | 缺陷与复测 |
| --- | --- | --- | --- | --- | --- |
| A | — | 构建及探针通过 | — | 未执行 | — |
| B1–B6 | — | 五图、日志、开关一致 | — | 未执行 | — |
| C1–C2 | — | 拍照与运动正确 | — | 未执行 | — |
| D1–D11 | — | 按项填写后端与回退 | — | 未执行 | — |
| E | — | 同配置三轮有效 | — | 未执行 | — |

| 后端 / 开关 / 轮次 | SPP | wall P50 / P95 / P99 ms | CPU / GPU P95 ms | 1% low FPS | 峰值显存 MiB | 归档 |
| --- | --- | --- | --- | --- | --- | --- |
| — | — | — | — | — | — | — |
