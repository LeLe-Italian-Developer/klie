cmake_minimum_required(VERSION 3.22.1)
project(klie_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(LLAMA_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../desktop/src-tauri/vendor/llama.cpp")

include_directories(
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${LLAMA_DIR}/include
    ${LLAMA_DIR}/ggml/include
    ${LLAMA_DIR}/common
)

add_library(klie-llama SHARED
    klie_llama.cpp
)

find_library(log-lib log)

# Prebuilt libllama and libggml or desktop vendor
target_link_libraries(klie-llama
    ${log-lib}
)
