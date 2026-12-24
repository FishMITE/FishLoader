#include "Bridge.h"
#include "NRD.h"
#include <cstdio>
#include <string>
#include <cstring>
#include <vector>
#include <memory>
#include <stdexcept>

namespace {
void check(VkResult result) {
    if (result != VK_SUCCESS) throw std::runtime_error("Vulkan error " + std::to_string(result));
}
void check(nrd::Result result) {
    if (result != nrd::Result::SUCCESS) throw std::runtime_error("NRD error " + std::to_string(int(result)));
}

struct Texture {
    VkImage image{};
    VkImageView view{};
    VkDeviceMemory memory{};
};
struct Slot {
    VkDescriptorPool pool{};
    VkBuffer buffer{};
    VkDeviceMemory memory{};
    void* data{};
};
struct Relax {
    VkDevice device{};
    VkPhysicalDeviceMemoryProperties memory{};
    VkDescriptorSetLayout sets[2]{};
    VkPipelineLayout layout{};
    VkSampler samplers[2]{};
    Slot slots[2]{};
    std::vector<VkPipeline> pipelines;
    std::vector<Texture> textures;
    nrd::Instance* instance{};
    const nrd::InstanceDesc* desc{};
    uint32_t frame{}, stride{};
    nrd::Identifier id = 1;
    bool failed{}, split{};
    VkImageView specInput{};

    VkDeviceMemory allocate(VkMemoryRequirements req, VkMemoryPropertyFlags flags) {
        VkMemoryAllocateInfo info{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        info.allocationSize = req.size;
        for (uint32_t i=0; i<memory.memoryTypeCount; ++i) {
            if ((req.memoryTypeBits & (1u<<i)) && (memory.memoryTypes[i].propertyFlags & flags) == flags) {
                info.memoryTypeIndex = i;
                VkDeviceMemory out;
                check(vkAllocateMemory(device,&info,nullptr,&out));
                return out;
            }
        }
        throw std::runtime_error("No compatible memory");
    }

    void texture(nrd::TextureDesc t, unsigned w, unsigned h) {
        Texture& dst = textures.emplace_back();
        VkImageCreateInfo info{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
        info.imageType = VK_IMAGE_TYPE_2D;
        switch (t.format) {
        case nrd::Format::RGBA16_SFLOAT: info.format = VK_FORMAT_R16G16B16A16_SFLOAT; break;
        case nrd::Format::R8_UNORM: info.format = VK_FORMAT_R8_UNORM; break;
        case nrd::Format::RGBA8_UNORM: info.format = VK_FORMAT_R8G8B8A8_UNORM; break;
        case nrd::Format::R16_SFLOAT: info.format = VK_FORMAT_R16_SFLOAT; break;
        case nrd::Format::R32_SFLOAT: info.format = VK_FORMAT_R32_SFLOAT; break;
        default: throw std::runtime_error("Unknown pool format");
        }
        unsigned d = t.downsampleFactor;
        info.extent = {(w+d-1)/d,(h+d-1)/d,1};
        info.mipLevels = info.arrayLayers = 1;
        info.samples = VK_SAMPLE_COUNT_1_BIT;
        info.usage = VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
        check(vkCreateImage(device,&info,nullptr,&dst.image));
        VkMemoryRequirements req;
        vkGetImageMemoryRequirements(device,dst.image,&req);
        dst.memory = allocate(req,VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        check(vkBindImageMemory(device,dst.image,dst.memory,0));
        VkImageViewCreateInfo vi{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
        vi.viewType = VK_IMAGE_VIEW_TYPE_2D;
        vi.format = info.format;
        vi.image = dst.image;
        vi.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
        check(vkCreateImageView(device,&vi,nullptr,&dst.view));
    }

    void init(VkPhysicalDevice gpu, VkDevice dev, unsigned w, unsigned h) {
        device = dev;
        vkGetPhysicalDeviceMemoryProperties(gpu,&memory);
        nrd::DenoiserDesc d{id,split ? nrd::Denoiser::RELAX_DIFFUSE_SPECULAR : nrd::Denoiser::RELAX_DIFFUSE};
        check(nrd::CreateInstance({{},&d,1},instance));
        desc = nrd::GetInstanceDesc(*instance);
        for (unsigned i=0;i<desc->permanentPoolSize;i++) texture(desc->permanentPool[i],w,h);
        for (unsigned i=0;i<desc->transientPoolSize;i++) texture(desc->transientPool[i],w,h);
        pipelines.resize(desc->pipelinesNum);
        const auto& pool = desc->descriptorPoolDesc;
        const auto& offsets = nrd::GetLibraryDesc()->spirvBindingOffsets;
        if (offsets.textureOffset!=20 || offsets.storageTextureAndBufferOffset!=3 ||
            offsets.samplerOffset!=0 || offsets.constantBufferOffset!=2)
            throw std::runtime_error("Unexpected SPIR-V offsets");
        std::vector<VkDescriptorSetLayoutBinding> b;
        auto add = [&](unsigned start, VkDescriptorType type, unsigned count) {
            for (unsigned i=0;i<count;++i) b.push_back({start+i,type,1,VK_SHADER_STAGE_COMPUTE_BIT,nullptr});
        };
        auto createSet = [&](unsigned index) {
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = unsigned(b.size());
            info.pBindings = b.data();
            check(vkCreateDescriptorSetLayout(device,&info,nullptr,sets+index));
            b.clear();
        };
        add(20,VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE,pool.perSetTexturesMaxNum);
        add(3,VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,pool.perSetStorageTexturesMaxNum);
        createSet(0);
        add(0,VK_DESCRIPTOR_TYPE_SAMPLER,2);
        add(2,VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER,1);
        createSet(1);
        VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
        info.setLayoutCount = 2;
        info.pSetLayouts = sets;
        check(vkCreatePipelineLayout(device,&info,nullptr,&layout));
        for (int i=0; i<2; i++) {
            VkSamplerCreateInfo s{VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO};
            s.addressModeU = s.addressModeV = s.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
            s.minFilter = s.magFilter = i ? VK_FILTER_LINEAR : VK_FILTER_NEAREST;
            check(vkCreateSampler(device,&s,nullptr,samplers+i));
        }
        unsigned n = pool.setsMaxNum;
        VkDescriptorPoolSize sizes[] = {{VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE,n*pool.perSetTexturesMaxNum},
            {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE,n*pool.perSetStorageTexturesMaxNum},
            {VK_DESCRIPTOR_TYPE_SAMPLER,2*n},{VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER,n}};
        stride = (desc->constantBufferMaxDataSize+255)&~255u;
        for (auto& slot : slots) {
            VkDescriptorPoolCreateInfo p{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            p.poolSizeCount = 4;
            p.pPoolSizes = sizes;
            p.maxSets = 2*n;
            check(vkCreateDescriptorPool(device,&p,nullptr,&slot.pool));
            VkBufferCreateInfo bi{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
            bi.size = stride*n;
            bi.usage = VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
            check(vkCreateBuffer(device,&bi,nullptr,&slot.buffer));
            VkMemoryRequirements req;
            vkGetBufferMemoryRequirements(device,slot.buffer,&req);
            slot.memory = allocate(req,VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
            check(vkBindBufferMemory(device,slot.buffer,slot.memory,0));
            check(vkMapMemory(device,slot.memory,0,VK_WHOLE_SIZE,0,&slot.data));
        }
    }

    VkPipeline pipeline(unsigned index) {
        auto& p = pipelines.at(index);
        if (p) return p;
        auto shader = desc->pipelines[index].computeShaderSPIRV;
        VkShaderModuleCreateInfo mod{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
        mod.pCode = static_cast<const uint32_t*>(shader.bytecode);
        mod.codeSize = shader.size;
        VkComputePipelineCreateInfo ci{VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO};
        ci.layout = layout;
        ci.stage.sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        ci.stage.stage = VK_SHADER_STAGE_COMPUTE_BIT;
        ci.stage.pName = desc->shaderEntryPoint;
        check(vkCreateShaderModule(device,&mod,nullptr,&ci.stage.module));
        auto result = vkCreateComputePipelines(device,VK_NULL_HANDLE,1,&ci,nullptr,&p);
        vkDestroyShaderModule(device,ci.stage.module,nullptr);
        check(result);
        return p;
    }

    VkImageView view(const FrameInput& f,const nrd::ResourceDesc& r) {
        using T = nrd::ResourceType;
        switch (r.type) {
        case T::IN_MV: return f.views[3];
        case T::IN_NORMAL_ROUGHNESS: return f.views[4];
        case T::IN_VIEWZ: return f.views[8];
        case T::IN_DIFF_RADIANCE_HITDIST: return f.views[0];
        case T::OUT_DIFF_RADIANCE_HITDIST: return f.views[1];
        case T::IN_SPEC_RADIANCE_HITDIST: return specInput;
        // NRD does not consume the RR F0 and specular-distance views.
        case T::OUT_SPEC_RADIANCE_HITDIST: return f.views[6];
        case T::IN_DIFF_CONFIDENCE:
        case T::IN_SPEC_CONFIDENCE: return f.views[7];
        case T::PERMANENT_POOL: return textures.at(r.indexInPool).view;
        case T::TRANSIENT_POOL: return textures.at(desc->permanentPoolSize+r.indexInPool).view;
        default: throw std::runtime_error(nrd::GetResourceTypeString(r.type));
        }
    }

    void run(const FrameInput& f) {
        auto& slot = slots[f.slot];
        check(vkResetDescriptorPool(device,slot.pool,0));
        nrd::CommonSettings c{};
        memcpy(c.viewToClipMatrix,f.projection,64);
        memcpy(c.worldToViewMatrix,f.view,64);
        memcpy(c.viewToClipMatrixPrev,f.prevProjection,64);
        memcpy(c.worldToViewMatrixPrev,f.prevView,64);
        c.resourceSize[0] = c.resourceSizePrev[0] = c.rectSize[0] = c.rectSizePrev[0] = uint16_t(f.width);
        c.resourceSize[1] = c.resourceSizePrev[1] = c.rectSize[1] = c.rectSizePrev[1] = uint16_t(f.height);
        c.isHistoryConfidenceAvailable = split;
        c.frameIndex = frame++;
        if (f.reset) c.accumulationMode = nrd::AccumulationMode::CLEAR_AND_RESTART;
        check(nrd::SetCommonSettings(*instance,c));
        const nrd::DispatchDesc* list{};
        unsigned count{};
        check(nrd::GetComputeDispatches(*instance,&id,1,list,count));
        if (!count || count>desc->descriptorPoolDesc.setsMaxNum) throw std::runtime_error("Unexpected dispatch count");
        if (frame == 1) {
            for (auto t : textures) {
                VkImageMemoryBarrier b{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
                b.image = t.image;
                b.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
                b.srcQueueFamilyIndex = b.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                b.newLayout = VK_IMAGE_LAYOUT_GENERAL;
                b.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
                vkCmdPipelineBarrier(f.cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                    0,0,nullptr,0,nullptr,1,&b);
            }
        }
        for (unsigned i=0;i<count;i++) {
            const auto& d = list[i];
            VkDescriptorSetAllocateInfo alloc{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            alloc.descriptorPool = slot.pool;
            alloc.descriptorSetCount = 2;
            alloc.pSetLayouts = sets;
            VkDescriptorSet ds[2];
            check(vkAllocateDescriptorSets(device,&alloc,ds));
            VkDescriptorImageInfo images[40]{};
            VkWriteDescriptorSet writes[40]{};
            if (d.resourcesNum>37 || d.constantBufferDataSize>stride) throw std::runtime_error("Dispatch overflow");
            unsigned n=0, srv=20, uav=3;
            auto write = [&](unsigned set,unsigned binding,VkDescriptorType type) -> VkWriteDescriptorSet& {
                auto& w = writes[n++];
                w.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
                w.dstSet = ds[set];
                w.dstBinding = binding;
                w.descriptorCount = 1;
                w.descriptorType = type;
                return w;
            };
            for (unsigned j=0;j<d.resourcesNum;j++) {
                const auto& r = d.resources[j];
                bool storage = r.descriptorType==nrd::DescriptorType::STORAGE_TEXTURE;
                images[j] = {VK_NULL_HANDLE,view(f,r),VK_IMAGE_LAYOUT_GENERAL};
                write(0,storage ? uav++ : srv++,storage ? VK_DESCRIPTOR_TYPE_STORAGE_IMAGE :
                        VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE).pImageInfo = images+j;
            }
            for (unsigned j=0;j<2;j++) {
                auto& image = images[n];
                image.sampler = samplers[j];
                write(1,j,VK_DESCRIPTOR_TYPE_SAMPLER).pImageInfo = &image;
            }
            VkDescriptorBufferInfo data{slot.buffer,i*stride,stride};
            if (d.constantBufferDataSize) {
                memcpy(static_cast<char*>(slot.data)+data.offset,d.constantBufferData,d.constantBufferDataSize);
                write(1,2,VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).pBufferInfo = &data;
            }
            vkUpdateDescriptorSets(device,n,writes,0,nullptr);
            VkMemoryBarrier b{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            b.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            b.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
            vkCmdPipelineBarrier(f.cmd,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                    0,1,&b,0,nullptr,0,nullptr);
            vkCmdBindPipeline(f.cmd,VK_PIPELINE_BIND_POINT_COMPUTE,pipeline(d.pipelineIndex));
            vkCmdBindDescriptorSets(f.cmd,VK_PIPELINE_BIND_POINT_COMPUTE,layout,0,2,ds,0,nullptr);
            vkCmdDispatch(f.cmd,d.gridWidth,d.gridHeight,1);
        }
    }

    ~Relax() {
        for (auto& slot : slots) {
            if (slot.data) vkUnmapMemory(device,slot.memory);
            vkDestroyDescriptorPool(device,slot.pool,nullptr);
            vkDestroyBuffer(device,slot.buffer,nullptr);
            vkFreeMemory(device,slot.memory,nullptr);
        }
        for (auto p : pipelines) vkDestroyPipeline(device,p,nullptr);
        vkDestroyPipelineLayout(device,layout,nullptr);
        for (auto set : sets) vkDestroyDescriptorSetLayout(device,set,nullptr);
        for (auto s : samplers) vkDestroySampler(device,s,nullptr);
        for (auto t : textures) {
            vkDestroyImageView(device,t.view,nullptr);
            vkDestroyImage(device,t.image,nullptr);
            vkFreeMemory(device,t.memory,nullptr);
        }
        if (instance) nrd::DestroyInstance(*instance);
    }
};
std::unique_ptr<Relax> relax;
}

static int create(VkPhysicalDevice gpu,VkDevice device,unsigned w,unsigned h,bool split) {
    try {
        relax = std::make_unique<Relax>();
        relax->split = split;
        relax->init(gpu,device,w,h);
        return 1;
    } catch (const std::exception& e) {
        fprintf(stderr,"FishLoader NRD init: %s\n",e.what());
        relax.reset();
        return 0;
    }
}
EXPORT int fishNrdCreate(VkPhysicalDevice gpu,VkDevice device,unsigned w,unsigned h) {
    return create(gpu,device,w,h,false);
}
EXPORT int fishNrdCreateSplit(VkPhysicalDevice gpu,VkDevice device,unsigned w,unsigned h) {
    return create(gpu,device,w,h,true);
}
static int run(const FrameInput* input,VkImageView specInput) {
    if (!relax || relax->failed || input->slot>=2) return 0;
    try {
        if (relax->split != (specInput != VK_NULL_HANDLE)) return 0;
        relax->specInput = specInput;
        relax->run(*input);
        return 1;
    } catch (const std::exception& e) {
        fprintf(stderr,"FishLoader NRD dispatch: %s\n",e.what());
        relax->failed = true;
        return 0;
    }
}
EXPORT int fishNrdRun(const FrameInput* input) {
    return run(input,VK_NULL_HANDLE);
}
EXPORT int fishNrdRunSplit(const FrameInput* input,VkImageView specInput) {
    return run(input,specInput);
}
EXPORT int fishNrdDestroy() {
    relax.reset();
    return 1;
}
