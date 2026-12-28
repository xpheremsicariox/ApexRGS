// SPDX-License-Identifier: GPL-3.0-or-later
#include <jni.h>
#include <libchdr/chd.h>
#include <cstdio>
#include <memory>
#include <unistd.h>

namespace {
struct Reader {
    FILE* file = nullptr;
    chd_file* chd = nullptr;
    ~Reader() {
        if (chd) chd_close(chd);
        if (file) std::fclose(file);
    }
};
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_pheremsicario_apexrgs_lib_library_Ps2Chd_open(JNIEnv* env, jobject, jint descriptor, jlongArray geometry) {
    if (!geometry || env->GetArrayLength(geometry) != 3) return 0;
    auto reader = std::make_unique<Reader>();
    const auto fd = dup(descriptor);
    if (fd < 0) return 0;
    reader->file = fdopen(fd, "rb");
    if (!reader->file) {
        ::close(fd);
        return 0;
    }
    if (chd_open_file(reader->file, CHD_OPEN_READ, nullptr, &reader->chd) != CHDERR_NONE) return 0;
    const auto* h = chd_get_header(reader->chd);
    if (!h || h->logicalbytes > (10ULL << 30) || h->unitbytes < 2048 || h->hunkbytes > (1u << 20) ||
        h->hunkbytes < h->unitbytes || h->hunkbytes % h->unitbytes) return 0;
    const jlong info[] = {static_cast<jlong>(h->logicalbytes), h->hunkbytes, h->unitbytes};
    env->SetLongArrayRegion(geometry, 0, 3, info);
    if (env->ExceptionCheck()) return 0;
    return reinterpret_cast<jlong>(reader.release());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pheremsicario_apexrgs_lib_library_Ps2Chd_read(JNIEnv* env, jobject, jlong handle, jint block, jbyteArray bytes) {
    auto* reader = reinterpret_cast<Reader*>(handle);
    if (!reader || block < 0 || !bytes) return JNI_FALSE;
    const auto* h = chd_get_header(reader->chd);
    if (static_cast<unsigned>(block) >= h->totalhunks ||
        static_cast<unsigned>(env->GetArrayLength(bytes)) != h->hunkbytes) return JNI_FALSE;
    auto* buffer = env->GetByteArrayElements(bytes, nullptr);
    if (!buffer) return JNI_FALSE;
    const auto status = chd_read(reader->chd, block, buffer);
    env->ReleaseByteArrayElements(bytes, buffer, status == CHDERR_NONE ? 0 : JNI_ABORT);
    return status == CHDERR_NONE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_pheremsicario_apexrgs_lib_library_Ps2Chd_close(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<Reader*>(handle);
}
