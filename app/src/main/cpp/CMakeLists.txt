cmake_minimum_required(VERSION 3.22.1)
project("audiofp" LANGUAGES C CXX)

set(CHROMAPRINT_DIR ${CMAKE_CURRENT_SOURCE_DIR}/chromaprint/src)

add_library(
    audiofp
    SHARED
    algorhythm_jni.cpp
    ${CHROMAPRINT_DIR}/audio_processor.cpp
    ${CHROMAPRINT_DIR}/chroma.cpp
    ${CHROMAPRINT_DIR}/chroma_resampler.cpp
    ${CHROMAPRINT_DIR}/chroma_filter.cpp
    ${CHROMAPRINT_DIR}/spectrum.cpp
    ${CHROMAPRINT_DIR}/fft.cpp
    ${CHROMAPRINT_DIR}/fft_lib_kissfft.cpp
    ${CHROMAPRINT_DIR}/fingerprinter.cpp
    ${CHROMAPRINT_DIR}/fingerprinter_configuration.cpp
    ${CHROMAPRINT_DIR}/image_builder.cpp
    ${CHROMAPRINT_DIR}/simhash.cpp
    ${CHROMAPRINT_DIR}/silence_remover.cpp
    ${CHROMAPRINT_DIR}/fingerprint_calculator.cpp
    ${CHROMAPRINT_DIR}/fingerprint_compressor.cpp
    ${CHROMAPRINT_DIR}/fingerprint_decompressor.cpp
    ${CHROMAPRINT_DIR}/fingerprint_matcher.cpp
    ${CHROMAPRINT_DIR}/chromaprint.cpp
    ${CHROMAPRINT_DIR}/utils/base64.cpp
    ${CHROMAPRINT_DIR}/avresample/resample2.c
    ${CHROMAPRINT_DIR}/3rdparty/kissfft/kiss_fft.c
    ${CHROMAPRINT_DIR}/3rdparty/kissfft/tools/kiss_fftr.c
)

target_include_directories(
    audiofp
    PRIVATE
    ${CHROMAPRINT_DIR}
    ${CHROMAPRINT_DIR}/3rdparty/kissfft
)

target_compile_definitions(
    audiofp
    PRIVATE
    HAVE_ROUND=1
    HAVE_LRINTF=1
    USE_KISSFFT=1
    NDEBUG
)

find_library(log-lib log)

target_link_libraries(
    audiofp
    ${log-lib}
)

# ------------------------------------------------------------------
# On-device intelligence runtime: official Cactus 4.2.2 prebuilt static
# libraries (Apache-2.0), vendored per ABI at a pinned upstream
# revision. ARM ABIs link the real engine; all other ABIs get a
# binary-compatible stub so Kotlin can always load the library.
# ------------------------------------------------------------------
set(CACTUS_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/cactus)
if(ANDROID_ABI STREQUAL "arm64-v8a" OR ANDROID_ABI STREQUAL "armeabi-v7a")
    add_library(cactuskit SHARED cactuskit_jni.cpp)
    target_include_directories(cactuskit PRIVATE ${CACTUS_ROOT})
    target_link_libraries(cactuskit ${CACTUS_ROOT}/${ANDROID_ABI}/libcactus.a ${log-lib})
    target_link_options(cactuskit PRIVATE -Wl,-z,max-page-size=16384)
else()
    add_library(cactuskit SHARED cactuskit_jni.cpp)
    target_link_libraries(cactuskit ${log-lib})
endif()
