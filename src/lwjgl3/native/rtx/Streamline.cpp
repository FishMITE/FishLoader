#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include "sl_security.h"
#include <cmath>
#include <cstdio>
#include <cstring>
#include <type_traits>
#include "Bridge.h"
#include "sl.h"
#include "sl_dlss_d.h"
#include "sl_dlss_g.h"
#include "sl_reflex.h"

// Load only from the explicit SDK directory. NRD has no Streamline dependency.
static HMODULE sdk;
static sl::FrameToken* token;
static sl::ViewportHandle viewport(0);
static bool frames, generating;
static unsigned frameIndex;
static sl::DLSSOptions sr;
static sl::DLSSDOptions rr;
static sl::Feature feature;
static PFun_slInit* init;
static PFun_slShutdown* shutdownSL;
static PFun_slIsFeatureSupported* supported;
static PFun_slGetFeatureFunction* function;
static PFun_slGetNewFrameToken* newFrame;
static PFun_slSetConstants* constants;
static PFun_slSetTagForFrame* tag;
static PFun_slEvaluateFeature* evaluate;
static PFun_slFreeResources* release;

sl::Result slGetFeatureFunction(sl::Feature f, const char* name, void*& out) {
    return function(f,name,out);
}
static bool ok(sl::Result r, const char* stage) {
    if (r != sl::Result::eOk) fprintf(stderr,"FishLoader Streamline %s result=%d\n",stage,int(r));
    return r == sl::Result::eOk;
}
EXPORT int fishInit(const wchar_t* path, int fg) {
    if (!sl::security::verifyEmbeddedSignature(path)) return 0;
    sdk = LoadLibraryExW(path,nullptr,LOAD_LIBRARY_SEARCH_DLL_LOAD_DIR | LOAD_LIBRARY_SEARCH_DEFAULT_DIRS);
    if (!sdk) return 0;
#define LOAD(target,name) target = reinterpret_cast<decltype(target)>(GetProcAddress(sdk,#name)); if (!target) return 0
    LOAD(init,slInit); LOAD(shutdownSL,slShutdown); LOAD(supported,slIsFeatureSupported);
    LOAD(function,slGetFeatureFunction); LOAD(newFrame,slGetNewFrameToken); LOAD(constants,slSetConstants);
    LOAD(tag,slSetTagForFrame); LOAD(evaluate,slEvaluateFeature); LOAD(release,slFreeResources);
#undef LOAD
    static const sl::Feature plugins[] = {sl::kFeatureDLSS,sl::kFeatureDLSS_RR,sl::kFeaturePCL,
                                          sl::kFeatureReflex,sl::kFeatureDLSS_G};
    sl::Preferences p{};
    p.renderAPI = sl::RenderAPI::eVulkan;
    p.flags = sl::PreferenceFlags::eDisableCLStateTracking | sl::PreferenceFlags::eUseFrameBasedResourceTagging;
    p.engineVersion = "4.1.0";
    p.projectId = "5844b783-251d-463c-b20d-3c3d4bf5c7fa";
    p.featuresToLoad = plugins;
    p.numFeaturesToLoad = fg ? 5 : 2;
    p.logMessageCallback = [](sl::LogType type,const char* text) {
        if (type != sl::LogType::eInfo) fprintf(stderr,"Streamline: %s\n",text);
    };
    frames = fg;
    return ok(init(p,sl::kSDKVersion),"init");
}

EXPORT int fishSupport(void* gpu) {
    sl::AdapterInfo info{};
    info.vkPhysicalDevice = gpu;
    int flags = ok(supported(sl::kFeatureDLSS,info),"SR") ? 1 : 0;
    if (ok(supported(sl::kFeatureDLSS_RR,info),"RR")) flags |= 2;
    frames = frames && ok(supported(sl::kFeatureDLSS_G,info),"FG")
            && ok(supported(sl::kFeatureReflex,info),"Reflex") && ok(supported(sl::kFeaturePCL,info),"PCL");
    if (frames) {
        sl::ReflexOptions o{};
        o.mode = sl::ReflexMode::eLowLatency;
        frames = ok(slReflexSetOptions(o),"Reflex init");
    }
    return flags | (frames ? 4 : 0);
}

EXPORT uint64_t fishSize(int ray, int preset, int w, int h) {
    feature = ray ? sl::kFeatureDLSS_RR : sl::kFeatureDLSS;
    sr.mode = rr.mode = static_cast<sl::DLSSMode>(preset);
    sr.outputWidth = rr.outputWidth = w;
    sr.outputHeight = rr.outputHeight = h;
    sr.useAutoExposure = sl::eTrue;
    rr.normalRoughnessMode = sl::DLSSDNormalRoughnessMode::ePacked;
    if (ray) {
        sl::DLSSDOptimalSettings size{};
        if (!ok(slDLSSDGetOptimalSettings(rr,size),"RR size")) return 0;
        return (uint64_t(size.optimalRenderWidth)<<32) | size.optimalRenderHeight;
    }
    sl::DLSSOptimalSettings size{};
    if (!ok(slDLSSGetOptimalSettings(sr,size),"SR size")) return 0;
    return (uint64_t(size.optimalRenderWidth)<<32) | size.optimalRenderHeight;
}

static bool enableFrames(bool on) {
    if (on == generating) return true;
    sl::DLSSGOptions opt{};
    opt.mode = on ? sl::DLSSGMode::eOn : sl::DLSSGMode::eOff;
    if (!ok(slDLSSGSetOptions(viewport,opt),"FG options")) return false;
    generating = on;
    return true;
}

EXPORT int fishMarker(int phase) {
    if (phase == -1) {
        token = nullptr;
        ++frameIndex;
        if (!ok(newFrame(token,&frameIndex),"frame token") || !token) return 0;
        if (frames && !ok(slReflexSleep(*token),"Reflex sleep")) {
            enableFrames(false);
            frames = false;
        }
        phase = 0;
    }
    if (!token || !frames) return 0;
    if (phase == 6) return enableFrames(false);
    if (!ok(slPCLSetMarker(static_cast<sl::PCLMarker>(phase),*token),"marker")) {
        enableFrames(false);
        frames = false;
        return 0;
    }
    if (phase == 5 && generating) {
        sl::DLSSGState state{};
        if (!ok(slDLSSGGetState(viewport,state,nullptr),"FG state") || state.status != sl::DLSSGStatus::eOk) {
            fprintf(stderr,"FishLoader FG unavailable status=%u\n",unsigned(state.status));
            enableFrames(false);
            frames = false;
            return 0;
        } else {
            if (frameIndex%60 == 0) fprintf(stderr,"FishLoader FG presented=%u\n",state.numFramesActuallyPresented);
            return state.numFramesActuallyPresented > 1 ? 2 : 1;
        }
    }
    return 1;
}

EXPORT int fishEvaluate(const FrameInput* f) {
    if (!token) return 0;
    sl::Constants c{};
    // SL uses row vectors, so contiguous JOML columns are SL rows.
    memcpy(&c.cameraViewToClip,f->projection,64);
    memcpy(&c.clipToCameraView,f->inverseProjection,64);
    memcpy(&c.clipToPrevClip,f->clipToPrevious,64);
    memcpy(&c.prevClipToClip,f->previousToClip,64);
    auto m = f->inverseView;
    c.cameraPinholeOffset = {0,0};
    c.cameraPos = {m[12],m[13],m[14]};
    c.cameraUp = {m[4],m[5],m[6]};
    c.cameraRight = {m[0],m[1],m[2]};
    c.cameraFwd = {-m[8],-m[9],-m[10]};
    c.cameraNear = f->projection[14]/f->projection[10];
    c.cameraFar = f->projection[14]/(1.f+f->projection[10]);
    c.cameraFOV = 2.f*atanf(1.f/f->projection[5]);
    c.cameraAspectRatio = float(f->outputWidth)/f->outputHeight;
    c.jitterOffset = {f->jitter[0],f->jitter[1]};
    c.mvecScale = {1.f,1.f};
    c.depthInverted = c.motionVectors3D = sl::eFalse;
    c.cameraMotionIncluded = sl::eTrue;
    c.reset = f->reset ? sl::eTrue : sl::eFalse;
    bool ray = feature == sl::kFeatureDLSS_RR;
    memcpy(&rr.cameraViewToWorld,f->inverseView,64);
    memcpy(&rr.worldToCameraView,f->view,64);
    if (!ok(ray ? slDLSSDSetOptions(viewport,rr) : slDLSSSetOptions(viewport,sr),"options")
            || !ok(constants(c,*token,viewport),"constants")) return 0;
    constexpr sl::BufferType types[] = {sl::kBufferTypeScalingInputColor,sl::kBufferTypeScalingOutputColor,
        sl::kBufferTypeDepth,sl::kBufferTypeMotionVectors,sl::kBufferTypeNormalRoughness,
        sl::kBufferTypeAlbedo,sl::kBufferTypeSpecularAlbedo,sl::kBufferTypeSpecularHitDistance};
    sl::Resource res[8]{};
    sl::ResourceTag tags[8]{};
    unsigned count = ray ? 8 : 4;
    for (unsigned i=0;i<count;i++) {
        auto& r = res[i];
        r.native = f->images[i]; r.view = f->views[i];
        r.width = i==1 ? f->outputWidth : f->width;
        r.height = i==1 ? f->outputHeight : f->height;
        r.nativeFormat = (i==2 || i==7) ? VK_FORMAT_R32_SFLOAT : VK_FORMAT_R16G16B16A16_SFLOAT;
        r.state = VK_IMAGE_LAYOUT_GENERAL;
        r.usage = VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
        r.flags = 0;
        r.mipLevels = r.arrayLayers = 1;
        tags[i] = sl::ResourceTag(&r,types[i],sl::eValidUntilPresent);
    }
    const sl::BaseStructure* inputs[] = {&viewport};
    if (!ok(tag(*token,viewport,tags,count,f->cmd),"tag") ||
        !ok(evaluate(feature,*token,inputs,1,f->cmd),"evaluate")) return 0;
    return 1;
}

// The SDK consumes this copy at present. It must outlive the render submission.
EXPORT int fishHudless(VkCommandBuffer cmd,VkImage image,VkImageView view,unsigned w,unsigned h,unsigned format) {
    if (!frames || !token) return 0;
    sl::Resource res(sl::ResourceType::eTex2d,image,nullptr,view,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
    res.width = w;
    res.height = h;
    res.nativeFormat = format;
    res.usage = VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT;
    res.mipLevels = res.arrayLayers = 1;
    res.flags = 0;
    sl::ResourceTag scene(&res,sl::kBufferTypeHUDLessColor,sl::eValidUntilPresent);
    if (!ok(tag(*token,viewport,&scene,1,cmd),"HUD-less color") || !enableFrames(true)) {
        enableFrames(false);
        return 0;
    }
    return 1;
}
EXPORT int fishRelease() {
    enableFrames(false);
    return ok(release(feature,viewport),"release");
}
EXPORT int fishShutdown() {
    return ok(shutdownSL(),"shutdown");
}
