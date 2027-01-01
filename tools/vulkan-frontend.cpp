/*
 * ApexRGS Vulkan frontend for libretro hardware cores (ARMSX2).
 * Copyright (C) 2027 ApexRGS contributors. GPL-3.0.
 * See vulkan-frontend.h for the design. Only runs when the user
 * selects the Vulkan renderer for a PS2 game.
 */
#include "vulkan-frontend.h"
#include "log.h"

#include <cstring>

namespace apexvk {
namespace {

bool fail(std::string *reason, const char *message) {
    LOGE("Vulkan frontend: %s", message);
    if (reason) *reason = message;
    return false;
}

VkPhysicalDevice pickGpu(VkInstance instance, uint32_t *graphicsFamily) {
    uint32_t count = 0;
    if (vkEnumeratePhysicalDevices(instance, &count, nullptr) != VK_SUCCESS || count == 0)
        return VK_NULL_HANDLE;
    std::vector<VkPhysicalDevice> devices(count);
    if (vkEnumeratePhysicalDevices(instance, &count, devices.data()) != VK_SUCCESS)
        return VK_NULL_HANDLE;
    for (VkPhysicalDevice candidate : devices) {
        uint32_t families = 0;
        vkGetPhysicalDeviceQueueFamilyProperties(candidate, &families, nullptr);
        std::vector<VkQueueFamilyProperties> props(families);
        vkGetPhysicalDeviceQueueFamilyProperties(candidate, &families, props.data());
        for (uint32_t i = 0; i < families; ++i) {
            if (props[i].queueFlags & VK_QUEUE_GRAPHICS_BIT) {
                *graphicsFamily = i;
                return candidate;
            }
        }
    }
    return VK_NULL_HANDLE;
}

VkInstance makeInstance(const VkApplicationInfo *appInfo) {
    VkApplicationInfo fallback{};
    fallback.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    fallback.pApplicationName = "ApexRGS";
    fallback.pEngineName = "ApexRGS";
    fallback.apiVersion = VK_API_VERSION_1_1;
    VkInstanceCreateInfo info{};
    info.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    info.pApplicationInfo = appInfo ? appInfo : &fallback;
    VkInstance instance = VK_NULL_HANDLE;
    if (vkCreateInstance(&info, nullptr, &instance) != VK_SUCCESS) return VK_NULL_HANDLE;
    return instance;
}

} // namespace

bool VulkanFrontend::probe(std::string *reason) {
    VkInstance instance = makeInstance(nullptr);
    if (instance == VK_NULL_HANDLE) return fail(reason, "vkCreateInstance failed");
    uint32_t family = 0;
    VkPhysicalDevice gpu = pickGpu(instance, &family);
    vkDestroyInstance(instance, nullptr);
    if (gpu == VK_NULL_HANDLE) return fail(reason, "no Vulkan graphics queue on this device");
    return true;
}

bool VulkanFrontend::createInstance(const NegotiationInterface *negotiation, std::string *reason) {
    const VkApplicationInfo *appInfo =
        negotiation && negotiation->get_application_info ? negotiation->get_application_info()
                                                        : nullptr;
    instance = makeInstance(appInfo);
    if (instance == VK_NULL_HANDLE) return fail(reason, "vkCreateInstance failed");
    gpu = pickGpu(instance, &queueFamily);
    if (gpu == VK_NULL_HANDLE) return fail(reason, "no Vulkan graphics queue on this device");
    VkPhysicalDeviceProperties props{};
    vkGetPhysicalDeviceProperties(gpu, &props);
    LOGI("Vulkan frontend: %s (API %u.%u.%u)", props.deviceName,
         VK_VERSION_MAJOR(props.apiVersion), VK_VERSION_MINOR(props.apiVersion),
         VK_VERSION_PATCH(props.apiVersion));
    return true;
}

bool VulkanFrontend::createOwnDevice(std::string *reason) {
    const float priority = 1.0f;
    VkDeviceQueueCreateInfo queueInfo{};
    queueInfo.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    queueInfo.queueFamilyIndex = queueFamily;
    queueInfo.queueCount = 1;
    queueInfo.pQueuePriorities = &priority;
    VkPhysicalDeviceFeatures features{};
    vkGetPhysicalDeviceFeatures(gpu, &features);
    VkDeviceCreateInfo info{};
    info.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    info.queueCreateInfoCount = 1;
    info.pQueueCreateInfos = &queueInfo;
    info.pEnabledFeatures = &features;
    if (vkCreateDevice(gpu, &info, nullptr, &device) != VK_SUCCESS)
        return fail(reason, "vkCreateDevice failed");
    vkGetDeviceQueue(device, queueFamily, 0, &queue);
    deviceFromCore = false;
    return true;
}

bool VulkanFrontend::initialize(const NegotiationInterface *negotiation, std::string *reason) {
    if (ready()) return true;
    if (!createInstance(negotiation, reason)) {
        shutdown(negotiation);
        return false;
    }
    // The core gets first say on device creation: ARMSX2/PCSX2 needs
    // specific extensions and features for its GS device. Surface is
    // VK_NULL_HANDLE because presentation is a readback into the GLES
    // image renderer, never a Vulkan swapchain.
    if (negotiation && negotiation->create_device) {
        RetroVulkanContext context{};
        context.gpu = gpu;
        VkPhysicalDeviceFeatures features{};
        vkGetPhysicalDeviceFeatures(gpu, &features);
        if (negotiation->create_device(&context, instance, gpu, VK_NULL_HANDLE,
                                       &vkGetInstanceProcAddr, nullptr, 0, nullptr, 0,
                                       &features) &&
            context.device != VK_NULL_HANDLE && context.queue != VK_NULL_HANDLE) {
            gpu = context.gpu != VK_NULL_HANDLE ? context.gpu : gpu;
            device = context.device;
            queue = context.queue;
            queueFamily = context.queue_family_index;
            deviceFromCore = true;
            LOGI("Vulkan frontend: device created by core negotiation");
        } else {
            LOGW("Vulkan frontend: core create_device declined, creating frontend device");
        }
    }
    if (device == VK_NULL_HANDLE && !createOwnDevice(reason)) {
        shutdown(negotiation);
        return false;
    }
    VkCommandPoolCreateInfo poolInfo{};
    poolInfo.sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
    poolInfo.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
    poolInfo.queueFamilyIndex = queueFamily;
    if (vkCreateCommandPool(device, &poolInfo, nullptr, &commandPool) != VK_SUCCESS) {
        shutdown(negotiation);
        return fail(reason, "vkCreateCommandPool failed");
    }
    interface = RenderInterface{};
    interface.interface_type = 0; // RETRO_HW_RENDER_INTERFACE_VULKAN
    interface.interface_version = 3;
    interface.handle = this;
    interface.instance = instance;
    interface.gpu = gpu;
    interface.device = device;
    interface.get_device_proc_addr = &vkGetDeviceProcAddr;
    interface.queue = queue;
    interface.queue_family_index = queueFamily;
    interface.set_image = &VulkanFrontend::setImage;
    interface.get_sync_index = &VulkanFrontend::getSyncIndex;
    interface.get_sync_index_mask = &VulkanFrontend::getSyncIndexMask;
    interface.set_command_buffers = &VulkanFrontend::setCommandBuffers;
    interface.wait_sync_index = &VulkanFrontend::waitSyncIndex;
    interface.lock_queue = &VulkanFrontend::lockQueue;
    interface.unlock_queue = &VulkanFrontend::unlockQueue;
    return true;
}

void VulkanFrontend::shutdown(const NegotiationInterface *negotiation) {
    if (device != VK_NULL_HANDLE) {
        vkDeviceWaitIdle(device);
        destroyStaging();
        if (commandPool != VK_NULL_HANDLE) vkDestroyCommandPool(device, commandPool, nullptr);
        commandPool = VK_NULL_HANDLE;
        // The negotiated device is owned by the frontend per the
        // libretro contract; destroy_device frees the core's extra
        // resources first, then the device itself is ours to destroy.
        if (deviceFromCore && negotiation && negotiation->destroy_device)
            negotiation->destroy_device();
        vkDestroyDevice(device, nullptr);
        device = VK_NULL_HANDLE;
        queue = VK_NULL_HANDLE;
        deviceFromCore = false;
    }
    if (instance != VK_NULL_HANDLE) vkDestroyInstance(instance, nullptr);
    instance = VK_NULL_HANDLE;
    gpu = VK_NULL_HANDLE;
    framePending = false;
    pendingSemaphores.clear();
    pendingCommandBuffers.clear();
}

void VulkanFrontend::setImage(void *handle, const RetroVulkanImage *image, uint32_t num_semaphores,
                              const VkSemaphore *semaphores, uint32_t src_queue_family) {
    auto *self = static_cast<VulkanFrontend *>(handle);
    if (!self || !image) return;
    self->pendingImage = image->create_info.image;
    self->pendingFormat = image->create_info.format;
    self->pendingLayout = image->image_layout;
    self->pendingSrcFamily = src_queue_family;
    self->pendingSemaphores.assign(semaphores, semaphores + num_semaphores);
    self->framePending = self->pendingImage != VK_NULL_HANDLE;
}

uint32_t VulkanFrontend::getSyncIndex(void *handle) {
    return static_cast<VulkanFrontend *>(handle)->syncIndex;
}

uint32_t VulkanFrontend::getSyncIndexMask(void *) { return 0; }

void VulkanFrontend::setCommandBuffers(void *handle, uint32_t num_cmd,
                                       const VkCommandBuffer *cmd) {
    auto *self = static_cast<VulkanFrontend *>(handle);
    self->pendingCommandBuffers.assign(cmd, cmd + num_cmd);
}

void VulkanFrontend::waitSyncIndex(void *) {}

void VulkanFrontend::lockQueue(void *handle) {
    static_cast<VulkanFrontend *>(handle)->queueMutex.lock();
}

void VulkanFrontend::unlockQueue(void *handle) {
    static_cast<VulkanFrontend *>(handle)->queueMutex.unlock();
}

bool VulkanFrontend::ensureStaging(VkDeviceSize size) {
    if (stagingBuffer != VK_NULL_HANDLE && stagingSize >= size) return true;
    destroyStaging();
    VkBufferCreateInfo bufferInfo{};
    bufferInfo.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    bufferInfo.size = size;
    bufferInfo.usage = VK_BUFFER_USAGE_TRANSFER_DST_BIT;
    bufferInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    if (vkCreateBuffer(device, &bufferInfo, nullptr, &stagingBuffer) != VK_SUCCESS) return false;
    VkMemoryRequirements requirements{};
    vkGetBufferMemoryRequirements(device, stagingBuffer, &requirements);
    VkPhysicalDeviceMemoryProperties memoryProps{};
    vkGetPhysicalDeviceMemoryProperties(gpu, &memoryProps);
    uint32_t typeIndex = UINT32_MAX;
    for (uint32_t i = 0; i < memoryProps.memoryTypeCount; ++i) {
        const VkMemoryPropertyFlags wanted =
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
        if ((requirements.memoryTypeBits & (1u << i)) &&
            (memoryProps.memoryTypes[i].propertyFlags & wanted) == wanted) {
            typeIndex = i;
            break;
        }
    }
    if (typeIndex == UINT32_MAX) return false;
    VkMemoryAllocateInfo allocInfo{};
    allocInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    allocInfo.allocationSize = requirements.size;
    allocInfo.memoryTypeIndex = typeIndex;
    if (vkAllocateMemory(device, &allocInfo, nullptr, &stagingMemory) != VK_SUCCESS) return false;
    if (vkBindBufferMemory(device, stagingBuffer, stagingMemory, 0) != VK_SUCCESS) return false;
    stagingSize = size;
    return true;
}

void VulkanFrontend::destroyStaging() {
    if (stagingBuffer != VK_NULL_HANDLE) vkDestroyBuffer(device, stagingBuffer, nullptr);
    if (stagingMemory != VK_NULL_HANDLE) vkFreeMemory(device, stagingMemory, nullptr);
    stagingBuffer = VK_NULL_HANDLE;
    stagingMemory = VK_NULL_HANDLE;
    stagingSize = 0;
}

bool VulkanFrontend::readback(unsigned width, unsigned height, std::vector<uint8_t> &out,
                              unsigned &pitch) {
    if (!ready() || !framePending || width == 0 || height == 0) return false;
    framePending = false;
    pitch = width * 4;
    const VkDeviceSize size = static_cast<VkDeviceSize>(pitch) * height;
    if (!ensureStaging(size)) return fail(nullptr, "staging buffer allocation failed");

    VkCommandBufferAllocateInfo allocInfo{};
    allocInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
    allocInfo.commandPool = commandPool;
    allocInfo.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
    allocInfo.commandBufferCount = 1;
    VkCommandBuffer cmd = VK_NULL_HANDLE;
    if (vkAllocateCommandBuffers(device, &allocInfo, &cmd) != VK_SUCCESS) return false;

    VkCommandBufferBeginInfo beginInfo{};
    beginInfo.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
    beginInfo.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    vkBeginCommandBuffer(cmd, &beginInfo);

    auto barrier = [&](VkImageLayout from, VkImageLayout to, VkAccessFlags srcAccess,
                       VkAccessFlags dstAccess, VkPipelineStageFlags srcStage,
                       VkPipelineStageFlags dstStage) {
        VkImageMemoryBarrier imageBarrier{};
        imageBarrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
        imageBarrier.oldLayout = from;
        imageBarrier.newLayout = to;
        imageBarrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        imageBarrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        imageBarrier.image = pendingImage;
        imageBarrier.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        imageBarrier.subresourceRange.levelCount = 1;
        imageBarrier.subresourceRange.layerCount = 1;
        imageBarrier.srcAccessMask = srcAccess;
        imageBarrier.dstAccessMask = dstAccess;
        vkCmdPipelineBarrier(cmd, srcStage, dstStage, 0, 0, nullptr, 0, nullptr, 1, &imageBarrier);
    };

    const VkImageLayout sourceLayout = pendingLayout == VK_IMAGE_LAYOUT_UNDEFINED
                                           ? VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
                                           : pendingLayout;
    barrier(sourceLayout, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_ACCESS_SHADER_READ_BIT,
            VK_ACCESS_TRANSFER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            VK_PIPELINE_STAGE_TRANSFER_BIT);
    VkBufferImageCopy region{};
    region.bufferRowLength = width;
    region.bufferImageHeight = height;
    region.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
    region.imageSubresource.layerCount = 1;
    region.imageExtent = {width, height, 1};
    vkCmdCopyImageToBuffer(cmd, pendingImage, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, stagingBuffer,
                           1, &region);
    // Hand the image back in the layout the core left it in.
    barrier(VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, sourceLayout, VK_ACCESS_TRANSFER_READ_BIT,
            VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
            VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
    vkEndCommandBuffer(cmd);

    std::vector<VkCommandBuffer> submits = pendingCommandBuffers;
    submits.push_back(cmd);
    pendingCommandBuffers.clear();
    std::vector<VkPipelineStageFlags> waitStages(pendingSemaphores.size(),
                                                 VK_PIPELINE_STAGE_TRANSFER_BIT);
    VkSubmitInfo submitInfo{};
    submitInfo.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO;
    submitInfo.waitSemaphoreCount = static_cast<uint32_t>(pendingSemaphores.size());
    submitInfo.pWaitSemaphores = pendingSemaphores.empty() ? nullptr : pendingSemaphores.data();
    submitInfo.pWaitDstStageMask = waitStages.empty() ? nullptr : waitStages.data();
    submitInfo.commandBufferCount = static_cast<uint32_t>(submits.size());
    submitInfo.pCommandBuffers = submits.data();
    VkFence fence = VK_NULL_HANDLE;
    VkFenceCreateInfo fenceInfo{};
    fenceInfo.sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
    vkCreateFence(device, &fenceInfo, nullptr, &fence);
    VkResult result;
    {
        std::lock_guard<std::mutex> lock(queueMutex);
        result = vkQueueSubmit(queue, 1, &submitInfo, fence);
    }
    pendingSemaphores.clear();
    bool ok = result == VK_SUCCESS &&
              vkWaitForFences(device, 1, &fence, VK_TRUE, UINT64_MAX) == VK_SUCCESS;
    if (fence != VK_NULL_HANDLE) vkDestroyFence(device, fence, nullptr);
    vkFreeCommandBuffers(device, commandPool, 1, &cmd);
    if (!ok) return fail(nullptr, "frame readback submit failed");

    void *mapped = nullptr;
    if (vkMapMemory(device, stagingMemory, 0, size, 0, &mapped) != VK_SUCCESS) return false;
    out.assign(static_cast<uint8_t *>(mapped), static_cast<uint8_t *>(mapped) + size);
    vkUnmapMemory(device, stagingMemory);
    // The GLES image renderer expects BGRA memory order (XRGB8888).
    if (pendingFormat == VK_FORMAT_R8G8B8A8_UNORM || pendingFormat == VK_FORMAT_R8G8B8A8_SRGB) {
        for (size_t i = 0; i + 3 < out.size(); i += 4) std::swap(out[i], out[i + 2]);
    }
    syncIndex = (syncIndex + 1) % 4;
    return true;
}

} // namespace apexvk
