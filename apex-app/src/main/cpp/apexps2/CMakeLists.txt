cmake_minimum_required(VERSION 3.22)
project(apexps2 LANGUAGES C CXX)
add_library(apexps2_libretro_android SHARED machine.cpp libretro.cpp)
target_compile_features(apexps2_libretro_android PRIVATE cxx_std_17)
target_compile_options(apexps2_libretro_android PRIVATE -Wall -Wextra)
target_link_options(apexps2_libretro_android PRIVATE "-Wl,-z,max-page-size=16384")

# The scanner runs outside the emulator. Read only the hunks needed to verify BOOT2.
set(CHDR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../../third_party/libchdr")
add_library(apexchd SHARED chd_probe.cpp "${CHDR}/unity.c")
target_include_directories(apexchd PRIVATE "${CHDR}/include")
target_compile_features(apexchd PRIVATE cxx_std_17)
target_compile_options(apexchd PRIVATE -fvisibility=hidden)
target_link_options(apexchd PRIVATE "-Wl,-z,max-page-size=16384")
