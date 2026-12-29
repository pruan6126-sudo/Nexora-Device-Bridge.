cmake_minimum_required(VERSION 3.22.1)
project(nexora_tunnel_jni C)

add_library(qttunnel_jni SHARED qttunnel_jni.c)

set(RUST_LIB_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")
target_link_directories(qttunnel_jni PRIVATE "${RUST_LIB_DIR}")
target_link_libraries(qttunnel_jni dl_cloudflare_quick_tunnel log)
