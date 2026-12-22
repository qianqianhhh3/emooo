cmake_minimum_required(VERSION 3.22.1)
project("emooo_python" C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)

add_library(emooo_python SHARED pocketpy.c pocketpy_jni.cpp)

# 关闭文件/网络相关 OS 模块，保留语言核心与内置安全模块
target_compile_definitions(emooo_python PRIVATE PK_ENABLE_OS=0 PK_ENABLE_WATCHDOG=1)
target_compile_options(emooo_python PRIVATE -O2 -fvisibility=hidden -Wall -Wextra -Wno-unused-parameter)

find_library(log-lib log)
target_link_libraries(emooo_python ${log-lib} m)
