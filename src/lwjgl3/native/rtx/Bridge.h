#pragma once
#include <cstdint>
#include <vulkan/vulkan.h>
#define EXPORT extern "C" __declspec(dllexport)

// ABI shared with RtxReconstruction. Matrices use JOML column-major storage.
struct FrameInput {
    VkCommandBuffer cmd;
    uint32_t slot, reset, width, height, outputWidth, outputHeight;
    VkImage images[9];
    VkImageView views[9];
    float projection[16], inverseProjection[16], view[16], inverseView[16];
    float prevProjection[16], prevView[16], clipToPrevious[16], previousToClip[16];
    float jitter[2], previousJitter[2];
};
static_assert(sizeof(FrameInput) == 704);
