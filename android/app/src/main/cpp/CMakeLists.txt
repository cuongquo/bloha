# CMakeLists.txt for ProotRunner native library
#
# Manages the Proot container lifecycle on Android via JNI

cmake_minimum_required(VERSION 3.22.1)
project(proot_runner CXX)

# Use C++17
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)

# ProotRunner core library (no JNI)
add_library(proot_runner_core STATIC
    proot_runner.cpp
)

target_include_directories(proot_runner_core PUBLIC
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(proot_runner_core PRIVATE
    -Wall
    -Wextra
    -Wpedantic
    -fexceptions
    -frtti
)

# JNI library (shared)
add_library(proot_runner SHARED
    proot_jni.cpp
)

# Link against proot core and Android logging
target_link_libraries(proot_runner
    PRIVATE
    proot_runner_core
    log  # Android NDK logging library
)

target_include_directories(proot_runner PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

target_compile_options(proot_runner PRIVATE
    -Wall
    -Wextra
    -Wpedantic
    -fexceptions
    -frtti
)

# Size optimization in release builds
if(CMAKE_BUILD_TYPE STREQUAL "Release")
    target_compile_options(proot_runner PRIVATE -Os -DNDEBUG)
    target_compile_options(proot_runner_core PRIVATE -Os -DNDEBUG)
else()
    # Debug symbols in debug builds
    target_compile_options(proot_runner PRIVATE -g)
    target_compile_options(proot_runner_core PRIVATE -g)
endif()

# Strip symbols in release
set_target_properties(proot_runner PROPERTIES
    LINK_FLAGS_RELEASE "-s"
)
