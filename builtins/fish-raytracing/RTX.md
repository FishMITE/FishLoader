# Windows RTX 路径追踪 · H13 A–D（待编译与验收）

在 R196 视频设置中启用 Vulkan，选择「RTX 极限（实验性）」后重启。也可以用 JVM 参数启动实时档。

```text
-Dfish.renderer=vulkan -Dfish.rt.mode=rtx
```

拍照时使用下列参数，等待附近区块加载完成再按 F2。截图读回期间会暂停画面提交，分批补足采样。提高采样数会增加等待时间。

```text
-Dfish.renderer=vulkan -Dfish.rt.mode=rtx -Dfish.rtx.preset=photo -Dfish.rtx.captureSamples=512
```

检查日志中的 `FishLoader RTX KHR`。截图对应的记录含 `capture=true`，其中 `samples=512/4096` 表示已累积每像素 512 个样本，上限 4096。需要 Vulkan KHR Ray Query、加速结构和支持存储写入的 HDR 图像。硬件光追不可用且仍支持 Cinematic 时回退到 Cinematic。macOS 不提供这个档位。

| JVM 属性 | 实时档 extreme | 拍照档 photo | 作用 |
| --- | --- | --- | --- |
| `fish.rtx.spp` | 2 | 2 | 每帧每像素新增 1–8 个样本 |
| `fish.rtx.depth` | 8 | 16 | 最多 1–16 次反弹，反射和折射均计入，路径可提前终止 |
| `fish.rtx.samples` | 128 | 4096 | 每像素累积上限，范围 1–4096 |
| `fish.rtx.captureSamples` | 忽略 | 256 | 普通拍照读回的最低采样数，受累积上限约束 |
| `fish.rtx.debug` | 关闭 | 关闭 | 可选 `albedo`、`normal`、`coverage`、`material`、`lights`、`actors`、`pbr`、`restir`、`giReuse`、`wetness`、`transmission`、`localFog`、`motion`、`lod`，调试图不补采样 |
| `fish.rtx.denoise` | true | 仅预览 | 低采样像素使用边缘感知空间滤波和历史重投影 |
| `fish.rtx.lights` | true | true | 采样局部光源，需要 `fish.rt.spatialLights` |
| `fish.rtx.water` | true | true | 使用静水贴图的水面进入路径追踪，关闭后保留光栅水面 |
| `fish.rtx.glass` | true | true | 普通玻璃透明区域参与反射和折射，关闭后恢复镂空测试 |
| `fish.rtx.atmosphere` | true | true | 月光、夜间天空补光和远景大气衰减 |
| `fish.rtx.clouds` | true | true | 游戏开启云且相机低于 Y=128 时，使用体积云与云影。关闭恢复原天空云层 |
| `fish.rtx.shafts` | true | true | 在相机到首个命中点之间计算太阳光束 |
| `fish.rtx.caustics` | true | true | 静水内的日月直射使用折射、吸收和局部聚焦，需要开启静水 |
| `fish.rtx.adaptiveFilter` | true | 仅预览 | 低样本自适应降噪，需要开启 denoise。关闭返回原有 3 × 3 滤波 |

## H13.1–13.3 · 动态场景与移动光源

仅在 Windows Vulkan RTX 路径启用。以下功能处于源码开发阶段，尚未编译和实机验收。H12.13 测试包不包含这些改动。

| JVM 属性 | 默认 | 作用 |
| --- | --- | --- |
| `fish.rtx.entities` | true | 玩家、生物、装备、掉落物和方块实体的不透明或镂空模型参与路径追踪、反射和投影 |
| `fish.rtx.hand` | true | 主射线优先查询第一人称手部和物品，环境光、金属高光及反射使用世界场景 |
| `fish.rtx.dynamicLights` | true | 手持物、掉落物与燃烧实体提供移动光源，受 `fish.rtx.lights` 总开关控制 |
| `fish.rtx.dynamicStats` | false | 每隔约 120 帧记录动态三角形数、光源数、加速结构存储大小与 CPU 录制上传耗时。支持时间戳时另记 GPU 构建区间 |
| `fish.rtx.debug=actors` | 关闭 | 暗色地形、绿色世界模型、蓝色第一人称、橙色发光物品。用于识别进入光追的表面 |

世界和手部各合并为一个动态 BLAS，静态地形沿用区块缓存。姿态变化时重建相应批次，几何数组完全一致时复用。场景仅含游戏当帧实际提交的模型，视锥外的生物可能从反射和阴影中消失。第一人称不生成完整玩家身体，也不参与世界遮挡和反射。已接管的绘制继续写光栅深度，光追回退时保留原版绘制。附魔叠层、特殊混合、粒子和不支持的顶点布局继续光栅化。后绘制的半透明特效在手部附近可能有遮挡误差。

动态贴图使用第 0 级 BGRA 快照和最近邻采样，单边上限 2048，CPU 贴图镜像预算为 128 MiB。每帧世界与第一人称各限 65536 个三角形，纹理共约 419 万像素。超过预算的绘制保留光栅路径。金属工具按材质和像素颜色近似区分金属头与木柄。运动矢量按实体、绘制顺序、贴图和顶点数匹配，拓扑变化的模型可能出现短暂拖影。存在动态内容时停止精确跨帧累积，H13.11 允许内置滤波继续使用受限的历史，F2 拍照仍可在固定姿态下分批累积。DLSS 和 NRD 使用各自的历史。

移动光源独立于方块光源表，保留玩家手持光源后，在 40 格内优先选最近的光源，总计最多 16 个。每次命中按预估贡献抽样一个移动光源，最远照明 12 格。手持火把和熔岩桶的位置由模型包围盒估计，隐藏手部时使用相机偏移。亮度波动以游戏时间为基准。这些光照只影响画面，不影响刷怪与游戏亮度判定。

### 待执行的验收

完整步骤见 [H13 A 测试计划](H13-A-TEST-PLAN.md)，包含 Windows 2K 实机命令、五张截图的判读标准、重建与回退检查、性能对照和结果记录模板。

- `checkRtxScene` 覆盖动态四边形拆分、位姿、负坐标、可见性掩码、贴图子区域与光源上限。`launchTest --tests '*MixinTest*'` 覆盖新增注入点。
- 使用独立测试存档、`-PprofileRoute=actors`、`-PprofileResolution=2560x1440` 和 `-Dfish.rtx.dynamicStats=true`。五张预热截图依次为暗室空手、手持火把、熔岩桶、铁镐与掉落火把、空手与掉落火把。移动僵尸、水池和箱子保持在场。对照 `actors` 调试图与正常画面，检查阴影、火光、倒影及 HUD。
- 再关闭 entities、hand、dynamicLights 三项重复路线，检查回退、切换视角和退出世界后的资源回收。CPU 时间包含加速结构录制和属性上传。GPU 时间是命令区间，可能包含排队等待。存储统计不含临时构建缓冲和驱动开销。

## H13.4–13.6 · 材质和光照采样

仅接入 Windows Vulkan RTX。源码待构建和实机验收。[批次 B 测试计划](H13-B-TEST-PLAN.md) 包含材质包、开关对照、运动与封闭房间、重建后端和 2K 性能测试。

| JVM 属性 | extreme | photo | 调试视图 |
| --- | --- | --- | --- |
| `fish.rtx.pbr` | true | true | `fish.rtx.debug=pbr` 的 RGB 分别显示 AO、粗糙度、自发光强度 |
| `fish.rtx.restir` | true | 关闭 | `fish.rtx.debug=restir` 的 RGB 分别表示当前样本胜出、有历史参与、光路被挡 |
| `fish.rtx.giReuse` | true | 关闭 | `fish.rtx.debug=giReuse` 的 RGB 分别表示抽取引导分布、有历史方向、方向年龄 |

### H13.4 方块材质

保留已有材质表、轴对齐面和 32 × 32 基础切片。H13.12 支持近处的高分辨率切片。启用 `fish.rt.materials` 与 `fish.rt.materialMaps` 后，从同名方块贴图旁读取辅助图。实际三角形的 UV 决定法线的 +U 和 −V 朝向，退化或倾斜基底使用几何法线。法线在 10–16 格淡出，反射参数与 AO 在 24–48 格过渡回预设。AO 只衰减间接漫反射。金属预设和窄高光使用 RTX 专用参数。

| 文件 | 读取通道及优先级 |
| --- | --- |
| `_n.png` | RG 为切线空间法线。配合下方的 _s 格式时 B 为 AO |
| `_orm.png` | RGB 分别为 AO、粗糙度、金属度，优先于 _s |
| `_s.png` | 支持部分 LabPBR 通道。R 为光滑度，G 为介质 F0 或金属代码，230–237 使用近似金属反射色，238–255 使用底色。A 为发光强度，255 关闭 |
| `_e.png` | RGB 转线性颜色后乘 alpha，覆盖 _s 的发光通道 |

发光只参与渲染。自定义发光贴图不会自动加入局部光源表，主要通过直接可见、反射或间接命中贡献能量。高度视差只改变采样坐标，不改变轮廓或投射实际几何阴影。没有清漆层或次表面散射。动态模型沿用 A 批次的材质分类。关闭 `fish.rtx.pbr` 保留原来的法线和 ORM 读取。

### H13.5 ReSTIR DI

对首个地形命中的方块光源做时空重采样。每个 8 格单元最多 12 盏灯，当前候选与上一帧的重投影像素及一个邻居合并。只接受候选集合相同的记录，每条历史最多按四份估计计权。保留光源编号、12 位端点种子和归一化权重。选定样本后在当前场景重算可见性。有限样本、候选裁剪和重复使用相关历史可能产生偏差或闪烁。需要开启 `fish.rtx.lights` 和 `fish.rt.spatialLights`。手持与移动光源仍独立采样。

### H13.6 漫反射 GI 方向引导

记录首跳漫反射方向和后续路径贡献的亮度。在粗糙度至少 0.4、漫反射占比大于一半的地形上，最多沿用五帧历史方向。有有效引导时，35% 按该方向附近的余弦幂分布采样，65% 按表面余弦分布采样，通过混合概率密度修正权重。每帧仍在当前场景重新追踪，未实现完整 ReSTIR GI 路径重连。

两项复用只处理每帧每像素的第一个样本，首个命中距离须小于 64 格。历史还要通过原点、镜头、光源表、区块编辑、材质、法线和位置检查。两张历史图按内部追踪尺寸分配，合计每像素 64 字节，原生 2560 × 1440 约 225 MiB。关闭两项或进入拍照档后只绑定占位图。分配失败时尝试关闭两项复用。原生与 SDK 着色器分别使用同一套采样逻辑，历史与降噪器独立。调试模式 8、9 每帧固定一个样本。

## H13.7–13.9 · 雨天、透光阴影与局部体积光

仅 Windows Vulkan RTX，源码待构建和实机验收。见 [批次 C 测试计划](H13-C-TEST-PLAN.md)。实时与拍照默认开启三项。原生与 SDK 共用同一份着色器逻辑，不增加描述符或历史图。

| JVM 开关 | 调试视图 | 判读 |
| --- | --- | --- |
| `fish.rtx.wetness` | `fish.rtx.debug=wetness`（10） | 红为湿润程度，绿为积水覆盖，蓝为有顶遮挡。无雨或非候选面为黑 |
| `fish.rtx.transmission` | `fish.rtx.debug=transmission`（11） | 从相机沿像素方向测量前 8 格的直线透过率，实心遮挡为黑，空旷为白 |
| `fish.rtx.localFog` | `fish.rtx.debug=localFog`（12） | 局部光单次散射乘 12，保留低采样噪声，静止可累积 |

### H13.7 湿地与积水

使用客户端镜头雨量。对前两次命中中处在空气一侧、可识别的朝上地形，向上查询已加载的地形遮挡。启用玻璃追踪时透明玻璃顶也会挡雨。积水分布使用世界坐标噪声，水平周期为 4096 格。随湿度降低粗糙度与漫反射，积水区域压平法线并调整 F0。粗糙度等参数同步进入重建引导。32–48 格按路径长度淡出。需要 `fish.rt.materials`，不依赖辅助贴图。跳过动态模型、金属、雪块和预设发光方块。只模拟表面水膜，雨停即干，不模拟水位或各生物群系的降水差异。

### H13.8 玻璃和水的透光阴影

太阳、月亮、方块灯、移动灯、太阳光束与局部光雾共用沿直线的透过率。按顺序查询最多 8 个透明界面，每次计算菲涅耳损失与分色吸收。实墙、玻璃不透明边框或第 9 个界面会阻断这段光。直射阴影保持采样端点不动。视线折射保留，玻璃改为按内部路程吸收，单段介质吸收计至 32 格。静水焦散在出水点继续算空气段。关闭开关后恢复二值阴影与原有玻璃逐面染色。受 `fish.rtx.glass` 和 `fish.rtx.water` 约束，仍只跟踪一层介质，不支持嵌套介质或玻璃焦散。

### H13.9 局部光源体积散射

从相机到首个表面，最多 24 格。每个路径样本分两段，在每段内按贡献从附近方块灯与移动灯中选一盏，测试到灯面的可见性。雨量增大时增强散射。需要 `fish.rtx.atmosphere`、`fish.rtx.lights` 和可用光源，方块灯还需 `fish.rt.spatialLights`。不模拟多次散射和玻璃背后的第二段雾。夜空仍按原版天空混合权重合成，天空背景上的光雾可能不明显。

日志 `rain` 为输入雨量。`wetness`、`transmission`、`localFog` 表示当帧启用条件，不能证明每个像素都有贡献。SDK 在相邻帧雨量跳变超过 0.05 时请求重置。调试图绕过 SDK 和 RTX 后处理，仍经过原有显示曲线。10、11 使用像素中心单样本，12 可在静止时渐进累积。

## H13.10–13.12 · 远景、动态重建与游戏设置

[批次 D 测试计划和 H13 总回归](H13-D-TEST-PLAN.md) 包含构建、固定场景、录像、性能目标与证据要求。这些功能尚未在 4090 上验收。

### H13.10 区块流式加载

后台按显示列表准备几何，替换和删除时取消旧任务。队列满时由提交线程处理，近景和透明层需要就绪才能提交，快速跑图仍可能等待。相同网格复用 BLAS，按在途帧引用回收。下表属性均以 `fish.rtx.` 为前缀。

| 属性 | 默认值 | 行为 |
| --- | ---: | --- |
| `streaming` | true | 先加载距相机区块原点各轴不超过 32 格的地形和透明层，再按距离处理远处不透明地形。关闭、拍照模式或 coverage 调试时使用完整地形 |
| `builds` / `buildTriangles` | 8 / 65536 | 每帧新建远景 BLAS 数量和三角形软上限。允许首块超限，优先层另计。预算按工作量分配，没有 GPU 耗时硬上限 |
| `sceneMiB` | 512 | 按地形三角形、表和区块开销估算。优先层允许超过预算，未包含动态模型、临时空间、SDK、历史图及整卡其他分配 |
| `lod` | 96 | 达到该距离后，使用连续同向、颜色和 UV 规则一致的方块面合并结果，按格重铺纹理。节省不足 10% 时保留原网格。`debug=lod` 橙色标记合并面 |
| `dynamicStats` | false | 记录 CPU 等待项、远景 BLAS 队列、裁剪数、简化区块、估算值、AS 存储量和构建统计 |

区块排队或裁剪时，主光线可借用光栅前景深度和颜色近似补足远处不透明地形。反射、阴影和间接光仍依赖已提交的几何。普通 F2 等待已提交的预处理和预算内构建，仍受场景预算限制。拍照使用 `preset=photo`，仍需游戏完成区块加载，并满足设备资源上限。

### H13.11 动态重建

`motion=true` 时，SDK 和 `debug=motion` 记录首命中的深度、法线、底色和表面类型。上一帧模型顶点用于重投影，水平水面按两组波相位估计位移。区块编辑、遮挡解除、部件失配和越界会降低历史可信度。调试图的红、绿、蓝依次表示不可信程度、位移幅度、透明面或模型。内置滤波使用独立的历史图和运动时更紧的颜色限制。关闭 motion 恢复保守的动态场景历史策略。实时水波和动态云更新时不继续叠加静态均值。

新版 FishRTX 支持 `nrdSpecular=true`，分开处理漫反射与镜面信号并合成，双通道共享可信度。RR 使用独立反射射线的命中距离。`reflex=false` 或请求 HDR10 时不启动帧生成。Reflex 目前随帧生成启用，未提供独立低延迟模式。`FG ready` 表示可用，`FG + Reflex` 需要实际呈现计数大于 1。

### H13.12 画质预设与成像

Windows 下在视频设置选择 Vulkan 与 RTX。点击预设或单项向前切换，按住 Shift 反向。应用保存至 `config/fish-video.json` 的 `rtx` 分类，重启后生效。启动时显式提供的 JVM 值优先并锁定对应选项。预设保留现有 SDK、HDR、曝光补偿和镜头参数，实际重建仍依赖本地 DLL 与设备能力。仅 `extreme`、`photo` 是底层 `preset` 值，高与电影由设置页组合参数。

| 游戏预设 | 每帧样本 / 反弹上限 | 近景材质 | 简化距离 | 差异 |
| --- | --- | --- | --- | --- |
| 高 | 1 / 6 | 32 | 64 格 | 关闭视差、太阳光束、局部光雾 |
| 极限 | 2 / 8 | 64 | 96 格 | 默认实时档 |
| 电影 | 2 / 16 | 128 | 128 格 | 保留实时重建选择 |
| 拍照 | 2 / 16 | 128 | 关闭 | 关闭 SDK 与采样复用，F2 补样 |

- `materialResolution=32|64|128` 指辅助贴图分辨率。PBR 开启时近处使用可选高精度平面，远处回到 32。`parallax=true` 读取具有高度变化的 `_n.png` Alpha，最多 12 步，6–12 格淡出。
- `weather=false` 令 RTX 接收的雨量归零并停止云层位移，不改变游戏天气。开启时实时云和云影周期运动，拍照和调试固定云层。
- `autoExposure=false` 固定曝光基准，后处理可调 `ev`。`grade=false` 选择自然色彩，开启使用电影调色。HDR10 与 F2 输出方式见下文。
- 拍照用 `aperture` 控制镜头半径，单位为格，默认 0，范围 0–0.25。`focus` 为沿光轴的焦平面距离，默认 6 格，范围 0.25–256。实时或调试模式不启用景深。
- 诊断栏区分当前运行后端和待重启设置，显示帧耗时、VMA 分配、AS 存储、排队量及裁剪数。分配统计并非整卡显存，帧率不包括生成帧。RTX 基准另存 `rtx.csv`，可按 `frame,submission` 对照耗时。

## H12.12 · NVIDIA 重建

Windows x64 实时地形使用可选的 [FishRTX 原生插件](../../src/lwjgl3/native/rtx/README.md)。已有测试包可解压到 C:\FishRTX，在现有 R196 客户端使用同一版本的 all 和 lwjgl3 JAR，保留原有 Minecraft 资源和依赖。使用 Java 25，在启动器的 JVM 参数中加入下列一行。路径有空格时把整个参数放在双引号内。

```text
--enable-native-access=ALL-UNNAMED -Dfish.renderer=vulkan -Dfish.rt.mode=rtx -Dfish.rtx.spp=1 -Dfish.rtx.library=C:/FishRTX/FishRTX.dll -Dfish.rtx.streamline=C:/FishRTX/sl214 -Dfish.rtx.dlss=quality -Dfish.rtx.rr=true
```

| 选择 | 参数及行为 |
| --- | --- |
| DLSS Ray Reconstruction | 上述配置。按 SDK 推荐尺寸发射主射线，输入首命中的几何与材质、非抖动运动矢量和单独镜面射线的命中距离 |
| DLSS Super Resolution | 删除 `-Dfish.rtx.rr=true`。仅超分，低采样路径噪声可能明显。两条 DLSS 路径均支持 `performance`、`balanced`、`quality`、`dlaa` |
| NRD | 保留 library，移除 Streamline、DLSS 和 RR 参数，加 `-Dfish.rtx.nrd=true`。原生分辨率下默认请求 RELAX_DIFFUSE_SPECULAR。旧 DLL 或 `fish.rtx.nrdSpecular=false` 使用 RELAX_DIFFUSE。若同时指定，NRD 优先 |
| 内置滤波 | 不指定插件。维持原有渐进采样与滤波。拍照及材质调试绕过 SDK 重建 |
| 实验性帧生成 | 在 DLSS 配置追加 `-Dfish.rtx.frameGeneration=true`。默认关闭，需驱动、硬件调度和 Reflex 检查通过，且当前只支持 SDR。日志中应检查实际呈现计数 |

检查日志中的 `FishLoader RTX DLSS RR`、`DLSS SR` 或 `NRD RELAX` 和 `evaluated=true`。SDK 实时路径每帧重新追踪并由对应 SDK 管理历史。仅有 `KHR` 日志不能证明重建生效。RR 不可用时尝试 SR，初始化时未获得可用后端则使用原有路径。单帧求值失败时用该帧的原始采样补齐画面。H13 A 为采集到的模型增加了按部件匹配的上一帧位置。

## H12.13 · HDR 成像

RTX 默认使用线性 FP16 中间图。32 × 32 亮度采样生成 128 桶直方图，去掉过暗和过亮的尾部后在曝光档位上平滑过渡。Bloom 在半、四分之一、八分之一和十六分之一尺寸提取与合成高光。随后执行带亮度保护的电影曲线和内置 17³ 三线性调色表。调试视图跳过这套后处理。

| JVM 参数 | 作用 |
| --- | --- |
| `-Dfish.rtx.post=false` | 恢复原有曝光和色调映射 |
| `-Dfish.rtx.bloom=false` | 关闭四级泛光 |
| `-Dfish.rtx.grade=false` | 关闭内置冷阴影、暖高光调色 |
| `-Dfish.rtx.ev=-0.5` | 降低半档曝光，默认 0，范围 −5 到 +5 |
| `-Dfish.rtx.hdr10=true` | 请求 10 位 ST2084 交换链。支持时在 FP16 上合成界面，再转到 BT.2020 和 PQ，纸白 203 nit，峰值 1000 nit。支持元数据扩展时提交 HDR 元数据 |

HDR10 需显示链路提供对应格式。日志 `presenter HDR10` 表示已选择 HDR10，`HDR10 unavailable on surface, using SDR` 表示实际仍是 SDR。F2 保持 SDR PNG，超过纸白的部分截断，不能用于验证显示器的 PQ 输出。

## 实现与边界

- H12.4 将线性颜色、深度、材质和底色保存在两张独立的历史图中。视角改变后用前一帧矩阵重投影，检查深度、材质、底色、区块更新与光源变化，用邻域颜色约束历史。水、玻璃、低粗糙度材质和植被跳过降噪。24 样本后使用原始均值。拍照读回始终使用原始均值，降噪结果不进入路径累积。
- H12.5 使用 8 格宽的光源单元。每次命中最多检查 12 个候选，按预估贡献选一个，向灯面或火焰发遮挡射线。候选来自相机区块附近的 128 格窗口。小型光源密集或快速切换时仍可能有噪点。方块发光亮度按游戏光源类型估算。
- H12.6 使用 GGX 镜面和漫反射混合采样。复用方块材质表和 32 × 32 的 `_n`、`_orm` 切片，缺图时使用预设和由颜色衍生的法线。只有匹配图集贴图的轴对齐面读取材质切片，未匹配面使用默认材质。可通过 `fish.rt.materialMaps=false` 禁用切片。
- H12.7 从地形两遍显示列表提取网格。静水使用折射率 1.333、波纹和按水程计算的分色吸收。普通玻璃使用折射率 1.5 并保留边框。只记录一层介质。H13.8 关闭时，直射遮挡将透光部分视为通透。流水和冰保留原绘制方式。水下视角、嵌套介质、玻璃焦散、实体和手持物仍有限制。
- H12.8 夜间天空和月光受月相及降雨影响。远景大气使用地形的天空光强度控制，封闭室内保持暗部。单段射线最远 256 格，未编译地形不参与遮挡。视角、环境、光源或地形快照变化会重置精确累积，动态纹理尚未逐帧跟踪。
- H12.9 使用锚定在世界坐标的 144–182 格高云层，水平方向每 4096 格重复。可见天空和镜面路径最多积分 12 步，地面直射和体积光用同一云场的四点近似计算透过率。降雨会改变云量。H13.12 对实时云层和云影增加周期性位移，间接漫反射仍使用原有天空模型，夜间保留游戏星空。
- H12.10 对首个命中前最多 72 格空气做两段分层采样，向太阳发射 KHR 遮挡射线。远处降低非迎光方向的散射以保留山脊对比度。该项仅估计直射单次散射，依赖已加载地形，未模拟火把光束和多次散射。
- H12.11 对静水中的接收点先求平坦水面的折射方向，迭代三次估算波面交点，通过加速结构复查水面高度及水中遮挡。用折射落点相对水面坐标的面积变化估计聚光，并按水程计算分色衰减。仅支持近水平水面与单条折射解，聚光最高四倍，未实现多条焦散路径的能量合并。关闭后保留视线折射与波纹，恢复原有直射光。
- 内置滤波预览在 1–4 样本时扩大到 5 × 5 邻域，用有界的底色比值补偿纹理差异。重投影在四个相邻像素上独立检查深度、材质和底色，按有效历史长度加权。区块或光源变化仍受历史失效条件约束。远景、镂空叶片和高光可能残留噪点。

日志中 `filter` 表示当前帧运行了预览滤波，`temporal` 表示允许历史重投影，实际复用还需逐像素通过检查。`options` 的低四位依次代表水、玻璃、局部光和大气。第 4、5、6 位分别代表体积云、光束与静水聚光，全部开启时为 127。位值表示已配置的选项，实际生效还需满足场景条件。`adaptive` 表示使用新版预览滤波。性能报告的 `native water` 只统计原来的独立水面反射调度，RTX 将水面合入地形路径。

## 验证

运行 `./gradlew checkRtxScene checkRendererModes :builtins:fish-raytracing:test` 检查网格拆分、材质表更新和渲染器选择。硬件验证另用 Windows 地形测试场景。

- `cornell` 交换两侧墙色，观察白墙反射色是否随之改变。封顶检查漏光，再开天窗检查累积重置。
- `grove` 用 `-Dfish.rtx.debug=coverage` 比较像素中心的光栅与光追深度。绿色表示相差小于 0.02 格，黄色表示超出或等于该阈值，红色仅光栅命中，蓝色仅光追命中，黑色均未命中。
- `landscape` 分别记录实时档和拍照档，连同实际样本数检查树叶、雪地及夜景。预热结束后的帧耗时不包含拍照补采样。
- `cabin` 配合 `-PprofileRtxMotion` 使用固定帧序列水平摇镜。以 `fish.rtx.spp=2` 分别开关降噪，再用 `photo` 拍摄同机位参考图，三组均固定 `fish.rtx.depth=8`。比较五帧输出图的 RGB 均方根误差，分别记录运动过程的整帧和 GPU 耗时。
- `gallery` 配合 `-PprofileRtxGlass` 在展厅加入玻璃墙。用 `material` 调试图检查青色玻璃和金属区域，再用相同采样数开关玻璃折射。无玻璃时可检查灯光开关和遮挡。
- `pool` 的三段水深分别为 1、3 和 6 格。开关 `fish.rtx.water` 对比池底砖缝和灯柱倒影。

Gradle 地形测试使用已有的 R196 测试存档副本。以下命令在 Windows 上运行，替换存档路径即可。

```powershell
.\gradlew.bat benchmarkVulkanTerrain -PworldFixture=C:\FishTest196\fixture -PprofileWorld=capped -PprofileRoute=cabin -PprofileRtxMotion -PprofileFrames=100 -PprofileDistance=1 -PprofileResolution=1920x1080 "-Dfish.rt.mode=rtx" "-Dfish.rtx.spp=2"
```

封闭房间回归测试使用固定资源和五张无界面原图。先确认日志中有五条 `FishLoader RTX KHR` 截图记录，均包含 `capture=true`、`debug=0` 和至少 256 个样本。检查程序按文件名顺序读取图片，要求第三张封顶图的 RGB 全为零，其他四张开窗图至少四分之一像素有光，避免把持续黑屏当成通过。位置坐标从左上角的 (0, 0) 开始。

```powershell
.\gradlew.bat benchmarkVulkanTerrain -PworldFixture=C:\FishTest196\fixture -PprofileWorld=capped -PprofileRoute=cornell -PprofileFrames=100 -PprofileDistance=1 -PprofileResolution=1920x1080 "-Dfish.rt.mode=rtx" "-Dfish.rtx.preset=photo" "-Dfish.rtx.spp=1" "-Dfish.rtx.captureSamples=256"
java tests/benchmark/java/worldprobe/CheckRtxRoom.java build/world/benchmarkVulkanTerrain/screenshots
```


### H12.9–12.12 对照复测

保留同一份场景存档、视距、曝光策略和分辨率，每次运行后将截图目录单独保存。拍照组设置 `fish.rtx.preset=photo`、`fish.rtx.spp=1`、`fish.rtx.captureSamples=256`，分别在全开配置和下列单项关闭配置下拍摄。

| 场景 | 单项关闭 | 观察点 |
| --- | --- | --- |
| landscape | `-Dfish.rtx.clouds=false` | 日落云边、雪山向阳面 |
| landscape、cornell | `-Dfish.rtx.shafts=false` | 树冠逆光、正午山脊、天窗与封顶 |
| pool | `-Dfish.rtx.caustics=false` | 从左到右 1、3、6 格水深，注意第三帧恢复正午 |

运动回归使用前面的 cabin 摇镜命令。第一组追加 `-Dfish.rtx.adaptiveFilter=false`，第二组使用默认值，第三组使用上述拍照参数并设 `-Dfish.rtx.depth=8`。三组保留 `-PprofileRtxMotion`，检查截图日志分别为 2、2、256 SPP。按顺序传入三个只含五张截图的目录。工具计算每张图与参考的 8 位 RGB 均方根误差，并要求第二组平均值低于第一组。

```powershell
java tests/benchmark/java/worldprobe/CheckRtxMotion.java old/screenshots adaptive/screenshots reference/screenshots
```
