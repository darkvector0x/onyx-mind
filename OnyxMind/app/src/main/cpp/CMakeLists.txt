cmake_minimum_required(VERSION 3.31.6)

project(onyxmind_native LANGUAGES C CXX)

set(ONYXMIND_LLAMA_COMMIT "115deee8ecfbbacb1ab8a6137b62aac1f2f0724d")
set(ONYXMIND_LLAMA_ARCHIVE_SHA256 "04fb290ab53a93fc02e62120cde558f1e60d96bef869732cf4cc3cf4877c25f3")
get_filename_component(ONYXMIND_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../.." ABSOLUTE)
set(ONYXMIND_LLAMA_ARCHIVE
    "${ONYXMIND_ROOT}/third_party/llama.cpp-${ONYXMIND_LLAMA_COMMIT}-core.tar.gz")

if(ANDROID AND NOT ANDROID_ABI STREQUAL "arm64-v8a")
    message(FATAL_ERROR "Onyx Mind supports only arm64-v8a for the initial Android build")
endif()
if(ANDROID)
    set(ONYXMIND_TARGET "${ANDROID_ABI}")
else()
    set(ONYXMIND_TARGET "host-test")
endif()

if(NOT EXISTS "${ONYXMIND_LLAMA_ARCHIVE}")
    message(FATAL_ERROR "Pinned llama.cpp source archive is missing")
endif()
file(SHA256 "${ONYXMIND_LLAMA_ARCHIVE}" ONYXMIND_LLAMA_ACTUAL_SHA256)
if(NOT ONYXMIND_LLAMA_ACTUAL_SHA256 STREQUAL ONYXMIND_LLAMA_ARCHIVE_SHA256)
    message(FATAL_ERROR "Pinned llama.cpp source archive has an invalid SHA-256")
endif()

set(ONYXMIND_LLAMA_SOURCE_DIR
    "${CMAKE_CURRENT_BINARY_DIR}/llama.cpp-${ONYXMIND_LLAMA_COMMIT}-source")
if(NOT EXISTS "${ONYXMIND_LLAMA_SOURCE_DIR}/CMakeLists.txt")
    file(MAKE_DIRECTORY "${ONYXMIND_LLAMA_SOURCE_DIR}")
    file(ARCHIVE_EXTRACT
        INPUT "${ONYXMIND_LLAMA_ARCHIVE}"
        DESTINATION "${ONYXMIND_LLAMA_SOURCE_DIR}")
endif()

set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_UI OFF CACHE BOOL "" FORCE)
set(LLAMA_USE_PREBUILT_UI OFF CACHE BOOL "" FORCE)
set(LLAMA_CONNECT OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_MTMD OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(LLAMA_SUBPROCESS OFF CACHE BOOL "" FORCE)
set(LLAMA_LLGUIDANCE OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMIT "${ONYXMIND_LLAMA_COMMIT}")

set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL OFF CACHE BOOL "" FORCE)
set(GGML_CPU_ALL_VARIANTS OFF CACHE BOOL "" FORCE)
set(GGML_CPU_KLEIDIAI OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP_FETCH OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE OFF CACHE BOOL "" FORCE)
set(GGML_CPU_HBM OFF CACHE BOOL "" FORCE)
set(GGML_ACCELERATE OFF CACHE BOOL "" FORCE)
set(GGML_BLAS OFF CACHE BOOL "" FORCE)
set(GGML_CUDA OFF CACHE BOOL "" FORCE)
set(GGML_MUSA OFF CACHE BOOL "" FORCE)
set(GGML_HIP OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
set(GGML_WEBGPU OFF CACHE BOOL "" FORCE)
set(GGML_ZDNN OFF CACHE BOOL "" FORCE)
set(GGML_VIRTGPU OFF CACHE BOOL "" FORCE)
set(GGML_VIRTGPU_BACKEND OFF CACHE BOOL "" FORCE)
set(GGML_METAL OFF CACHE BOOL "" FORCE)
set(GGML_RPC OFF CACHE BOOL "" FORCE)
set(GGML_SYCL OFF CACHE BOOL "" FORCE)
set(GGML_OPENVINO OFF CACHE BOOL "" FORCE)
set(GGML_ET OFF CACHE BOOL "" FORCE)
set(GGML_ET_SYSEMU OFF CACHE BOOL "" FORCE)
set(GGML_OPENCL OFF CACHE BOOL "" FORCE)
set(GGML_HEXAGON OFF CACHE BOOL "" FORCE)

add_subdirectory(
    "${ONYXMIND_LLAMA_SOURCE_DIR}"
    "${CMAKE_CURRENT_BINARY_DIR}/llama.cpp-build")

option(ONYXMIND_BUILD_HOST_SMOKE_TEST "Build the host-side native smoke test" OFF)
if(ONYXMIND_BUILD_HOST_SMOKE_TEST AND NOT ANDROID)
    find_package(JNI REQUIRED COMPONENTS JVM)
endif()

add_library(onyxmind_native SHARED
    onyxmind_info.cpp
    onyxmind_model.cpp
    onyxmind_generation.cpp
    onyxmind_jni.cpp
    onyxmind_generation_jni.cpp)

target_compile_features(onyxmind_native PRIVATE cxx_std_17)
if(ONYXMIND_BUILD_HOST_SMOKE_TEST AND NOT ANDROID)
    target_include_directories(onyxmind_native PRIVATE ${JNI_INCLUDE_DIRS})
endif()
target_compile_options(onyxmind_native PRIVATE
    $<$<COMPILE_LANGUAGE:CXX>:-Wall;-Wextra;-Wpedantic;-Werror>)
target_compile_definitions(onyxmind_native PRIVATE
    ONYXMIND_LLAMA_COMMIT="${ONYXMIND_LLAMA_COMMIT}"
    ONYXMIND_TARGET="${ONYXMIND_TARGET}")
target_link_libraries(onyxmind_native PRIVATE llama)

if(ONYXMIND_BUILD_HOST_SMOKE_TEST AND NOT ANDROID)
    enable_testing()
    add_executable(onyxmind_native_smoke_test
        onyxmind_info.cpp
        onyxmind_model.cpp
        onyxmind_generation.cpp
        "${CMAKE_CURRENT_SOURCE_DIR}/../../test/cpp/native_smoke_test.cpp")
    target_compile_features(onyxmind_native_smoke_test PRIVATE cxx_std_17)
    target_include_directories(onyxmind_native_smoke_test PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}")
    target_compile_definitions(onyxmind_native_smoke_test PRIVATE
        ONYXMIND_LLAMA_COMMIT="${ONYXMIND_LLAMA_COMMIT}"
        ONYXMIND_TARGET="host-test")
    target_link_libraries(onyxmind_native_smoke_test PRIVATE llama)
    add_test(NAME onyxmind_native_smoke_test COMMAND onyxmind_native_smoke_test)
endif()
