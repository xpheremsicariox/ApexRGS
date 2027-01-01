/*
 * ApexRGS Vulkan frontend for libretro hardware cores (ARMSX2).
 *
 * Copyright (C) 2027 ApexRGS contributors
 * Licensed under GPL-3.0, same as ApexRGS and LibretroDroid.
 *
 * The core renders with Vulkan into its own image and hands it back
 * through retro_hw_render_interface_vulkan::set_image. This frontend
 * owns the VkInstance, negotiates the VkDevice with the core (the
 * core's create_device callback when it provides one, otherwise a
 * frontend-created device), copies the finished image to a
 * host-visible buffer, and presents it through the existing GLES
 * image renderer. No Vulkan swapchain is created and the Android
 * surface stays owned by GLSurfaceView, so the OpenGL and Software
 * paths are untouched. Vulkan code only runs when the user selects
 * the Vulkan renderer for a PS2 game.
 */
#ifndef APEXRGS_VULKAN_FRONTEND_H
#define APEXRGS_VULKAN_FRONTEND_H

#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

// No link-time Vulkan dependency: entry points are resolved from
// libvulkan.so at runtime (see vulkan-frontend.cpp), so devices
// without Vulkan still load the frontend and fall back to OpenGL.
#ifndef VK_NO_PROTOTYPES
#define VK_NO_PROTOTYPES
#endif
#include <vulkan/vulkan.h>

// libretro.h environment commands for HW render interfaces; defined
// here in case the vendored libretro-common predates them.
#ifndef RETRO_ENVIRONMENT_EXPERIMENTAL
#define RETRO_ENVIRONMENT_EXPERIMENTAL 0x10000
#endif
#ifndef RETRO_ENVIRONMENT_GET_HW_RENDER_INTERFACE
#define RETRO_ENVIRONMENT_GET_HW_RENDER_INTERFACE (41 | RETRO_ENVIRONMENT_EXPERIMENTAL)
#endif
#ifndef RETRO_ENVIRONMENT_SET_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE
#define RETRO_ENVIRONMENT_SET_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE (43 | RETRO_ENVIRONMENT_EXPERIMENTAL)
#endif

namespace apexvk {

// libretro_vulkan.h ABI (interface version 3), declared locally so the
// frontend does not depend on which libretro-common vintage is vendored.
struct RetroVulkanImage {
    VkImageView image_view;
    VkImageLayout image_layout;
    VkImageViewCreateInfo create_info;
};

struct RetroVulkanContext {
    VkPhysicalDevice gpu;
    VkDevice device;
    VkQueue queue;
    uint32_t queue_family_index;
    VkQueue presentation_queue;
    uint32_t presentation_queue_family_index;
};

using GetApplicationInfoFn = const VkApplicationInfo *(*)();
using CreateDeviceFn = bool (*)(RetroVulkanContext *context, VkInstance instance,
                                VkPhysicalDevice gpu, VkSurfaceKHR surface,
                                PFN_vkGetInstanceProcAddr get_instance_proc_addr,
                                const char **required_device_extensions,
                                unsigned num_required_device_extensions,
                                const char **required_device_layers,
                                unsigned num_required_device_layers,
                                const VkPhysicalDeviceFeatures *required_features);
using DestroyDeviceFn = void (*)();

struct NegotiationInterface {
    unsigned interface_type;
    unsigned interface_version;
    GetApplicationInfoFn get_application_info;
    CreateDeviceFn create_device;
    DestroyDeviceFn destroy_device;
};

struct RenderInterface {
    unsigned interface_type;
    unsigned interface_version;
    void *handle;
    VkInstance instance;
    VkPhysicalDevice gpu;
    VkDevice device;
    PFN_vkGetDeviceProcAddr get_device_proc_addr;
    VkQueue queue;
    uint32_t queue_family_index;
    void (*set_image)(void *handle, const RetroVulkanImage *image, uint32_t num_semaphores,
                      const VkSemaphore *semaphores, uint32_t src_queue_family);
    uint32_t (*get_sync_index)(void *handle);
    uint32_t (*get_sync_index_mask)(void *handle);
    void (*set_command_buffers)(void *handle, uint32_t num_cmd, const VkCommandBuffer *cmd);
    void (*wait_sync_index)(void *handle);
    void (*lock_queue)(void *handle);
    void (*unlock_queue)(void *handle);
};

class VulkanFrontend {
public:
    // Instance + physical device + graphics queue check, run before a
    // game launches so an unusable Vulkan stack falls back to OpenGL
    // instead of reaching the core.
    static bool probe(std::string *reason);

    bool initialize(const NegotiationInterface *negotiation, std::string *reason);
    void shutdown(const NegotiationInterface *negotiation);
    bool ready() const { return device != VK_NULL_HANDLE; }
    RenderInterface *renderInterface() { return &interface; }

    // Copies the last set_image frame into `out` as BGRA8888 rows of
    // `pitch` bytes. Returns false when no frame is pending.
    bool readback(unsigned width, unsigned height, std::vector<uint8_t> &out, unsigned &pitch);

private:
    static void setImage(void *handle, const RetroVulkanImage *image, uint32_t num_semaphores,
                         const VkSemaphore *semaphores, uint32_t src_queue_family);
    static uint32_t getSyncIndex(void *handle);
    static uint32_t getSyncIndexMask(void *handle);
    static void setCommandBuffers(void *handle, uint32_t num_cmd, const VkCommandBuffer *cmd);
    static void waitSyncIndex(void *handle);
    static void lockQueue(void *handle);
    static void unlockQueue(void *handle);

    bool createInstance(const NegotiationInterface *negotiation, std::string *reason);
    bool createOwnDevice(std::string *reason);
    bool ensureStaging(VkDeviceSize size);
    void destroyStaging();

    VkInstance instance = VK_NULL_HANDLE;
    VkPhysicalDevice gpu = VK_NULL_HANDLE;
    VkDevice device = VK_NULL_HANDLE;
    VkQueue queue = VK_NULL_HANDLE;
    uint32_t queueFamily = 0;
    bool deviceFromCore = false;

    VkCommandPool commandPool = VK_NULL_HANDLE;
    VkBuffer stagingBuffer = VK_NULL_HANDLE;
    VkDeviceMemory stagingMemory = VK_NULL_HANDLE;
    VkDeviceSize stagingSize = 0;

    std::mutex queueMutex;
    RenderInterface interface{};

    // Last frame handed over by the core.
    VkImage pendingImage = VK_NULL_HANDLE;
    VkFormat pendingFormat = VK_FORMAT_UNDEFINED;
    VkImageLayout pendingLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    uint32_t pendingSrcFamily = 0;
    std::vector<VkSemaphore> pendingSemaphores;
    std::vector<VkCommandBuffer> pendingCommandBuffers;
    bool framePending = false;
    uint32_t syncIndex = 0;
};

} // namespace apexvk

#endif
