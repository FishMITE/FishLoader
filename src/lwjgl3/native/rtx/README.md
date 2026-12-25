# FishRTX · Windows x64

本目录提供可选的 Java 25 FFM 动态库。它只在 Windows RTX 档指定本地 DLL 时加载。NRD 静态链接，仅在请求 DLSS 时加载并校验 NVIDIA 的 Streamline interposer。使用可信、不可被其他用户写入的安装目录。请保留各 SDK 的许可及第三方声明。

## 编译

使用 CMake 3.30 以上、Visual Studio 2022 x64 C++ 工具链、Windows 10 以上 SDK、Vulkan SDK 和支持 SPIR-V 的 DXC。将 [NRD 4.18.0](https://github.com/NVIDIA-RTX/NRD/tree/v4.18.0) 源码和 [Streamline 2.14.16](https://github.com/NVIDIA-RTX/Streamline/releases/tag/v2.14.16) SDK 解压后，在仓库根目录执行以下命令。首次配置时 NRD 会下载 ShaderMake 和 MathLib。

```powershell
cmake -S src/lwjgl3/native/rtx -B build/fish-rtx -A x64 -DNRD_SOURCE=C:/SDK/NRD-4.18.0 -DSTREAMLINE_SDK=C:/SDK/Streamline
cmake --build build/fish-rtx --config Release --target FishRTX
.\gradlew.bat shadowJar lwjgl3Jar checkRtxScene
```

打包时只使用本次构建的 `FishRTX.dll`，与同版的 all、lwjgl3 JAR 一起发布。确认 DLL 导出 `fishHudless`、`fishNrdCreateSplit` 和 `fishNrdRunSplit`。启动参数直接指向 `-Dfish.rtx.library=C:/FishRTX/FishRTX.dll`。

将生成的 FishRTX.dll 放在 C:\FishRTX 下。将 Streamline SDK 的 bin\x64 生产版中的下列文件放在 C:\FishRTX\sl214 下，保留原文件名。使用同一版本的完整组合，不要混入 development 目录内的文件。

- sl.interposer.dll、sl.common.dll、sl.dlss.dll、sl.dlss_d.dll
- nvngx_dlss.dll、nvngx_dlssd.dll
- 帧生成还需 sl.dlss_g.dll、nvngx_dlssg.dll、sl.reflex.dll、sl.pcl.dll、NvLowLatencyVk.dll

## 数据约定

- Java 在创建 Vulkan 实例前初始化 Streamline，SDL 和 LWJGL 使用同一个 interposer。命令缓冲区的计算管线、描述符和推送常量在原生调用后显式重绑。设备销毁前释放资源并关闭 Streamline。
- Bridge.h 固定 704 字节，图像顺序为输入、输出、深度、运动、法线和粗糙度、漫反射底色、镜面底色、镜面距离、线性视深。颜色为线性 FP16，深度为 0 到 1 的非反转 Vulkan 深度。运动为前一帧 UV 减当前 UV，投影矩阵不带采样偏移。
- NRD 使用 RELAX_DIFFUSE 或 RELAX_DIFFUSE_SPECULAR，法线编码 2、粗糙度编码 1，禁用 quad intrinsics。SPIR-V 绑定偏移 S/B/U/T 为 0/2/3/20。每个帧槽独立分配常量和描述符，历史纹理由同一 graphics queue 排序。
- H13.11 新增可选导出 `fishNrdCreateSplit`、`fishNrdRunSplit`。双通道模式保留 704 字节结构，通过附加参数传入镜面输入视图，复用索引 6 作镜面输出、索引 7 作两路历史可信度。缺少任一导出时 Java 使用原来的单通道接口。部署新版时需同步更新两个 JAR 和着色器。
- Streamline SR、RR 和 NRD 是三条独立路径。FG 请求依赖 SR 或 RR 和 Reflex，当前只在 SDR 下提交 UI 前的场景副本。根据首个正交绘制估计 UI 起点，没有独立的 UI Alpha 通道。当前延迟标记围绕渲染提交，未覆盖游戏逻辑，不能用于端到端输入延迟测量。
- Streamline 2.14.16 在测试机上对 CmdBindPipeline、CmdBindDescriptorSets、BeginCommandBuffer 三个钩子发出警告。SR 与 RR 的逐帧调用和截图可用，仍需在其他驱动上回归。

启动参数和功能说明见 [RTX.md](../../../../builtins/fish-raytracing/RTX.md)。
