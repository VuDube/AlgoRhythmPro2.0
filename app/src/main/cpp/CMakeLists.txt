cmake_minimum_required(VERSION 3.22.1)
project("audiofp")

# Build the native library
add_library(
    audiofp
    SHARED
    audiofp.cpp
)

# Search and link Android NDK logging system
find_library(
    log-lib
    log
)

target_link_libraries(
    audiofp
    ${log-lib}
)
