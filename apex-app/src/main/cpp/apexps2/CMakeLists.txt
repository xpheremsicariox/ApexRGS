cmake_minimum_required(VERSION 3.22)
project(ps2disc LANGUAGES C CXX)

# The scanner runs outside the emulator. Read only the hunks needed to verify BOOT2.
set(CHDR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../../third_party/libchdr")
add_library(apexchd SHARED chd_probe.cpp "${CHDR}/unity.c")
target_include_directories(apexchd PRIVATE "${CHDR}/include")
target_compile_features(apexchd PRIVATE cxx_std_17)
target_compile_options(apexchd PRIVATE -fvisibility=hidden)
target_link_options(apexchd PRIVATE "-Wl,-z,max-page-size=16384")
