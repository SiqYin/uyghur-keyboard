cmake_minimum_required(VERSION 3.18)
project(uykenlmjni CXX)

set(CMAKE_CXX_STANDARD 14)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# KenLM sources are NOT vendored in git (see cpp/.gitignore). CI clones
# https://github.com/kpu/kenlm into this directory before building.
set(KENLM_MAX_ORDER 6)
set(KENLM_DIR "${CMAKE_CURRENT_SOURCE_DIR}/kenlm")
if(NOT EXISTS "${KENLM_DIR}/lm/model.hh")
    message(FATAL_ERROR "KenLM sources not found at ${KENLM_DIR}. Clone https://github.com/kpu/kenlm there before building.")
endif()

# Inference-only source set: verified boost-free (no lm/common model_buffer/size_option,
# no util/stream, no thread_pool/pcqueue/parallel_read). See STATUS 1.0.3 notes.
set(KENLM_LM_SOURCES
    ${KENLM_DIR}/lm/bhiksha.cc
    ${KENLM_DIR}/lm/binary_format.cc
    ${KENLM_DIR}/lm/config.cc
    ${KENLM_DIR}/lm/lm_exception.cc
    ${KENLM_DIR}/lm/model.cc
    ${KENLM_DIR}/lm/quantize.cc
    ${KENLM_DIR}/lm/read_arpa.cc
    ${KENLM_DIR}/lm/search_hashed.cc
    ${KENLM_DIR}/lm/search_trie.cc
    ${KENLM_DIR}/lm/sizes.cc
    ${KENLM_DIR}/lm/trie.cc
    ${KENLM_DIR}/lm/trie_sort.cc
    ${KENLM_DIR}/lm/value_build.cc
    ${KENLM_DIR}/lm/virtual_interface.cc
    ${KENLM_DIR}/lm/vocab.cc
)
set(KENLM_UTIL_SOURCES
    ${KENLM_DIR}/util/bit_packing.cc
    ${KENLM_DIR}/util/ersatz_progress.cc
    ${KENLM_DIR}/util/exception.cc
    ${KENLM_DIR}/util/file.cc
    ${KENLM_DIR}/util/file_piece.cc
    ${KENLM_DIR}/util/float_to_string.cc
    ${KENLM_DIR}/util/integer_to_string.cc
    ${KENLM_DIR}/util/mmap.cc
    ${KENLM_DIR}/util/murmur_hash.cc
    ${KENLM_DIR}/util/pool.cc
    ${KENLM_DIR}/util/read_compressed.cc
    ${KENLM_DIR}/util/scoped.cc
    ${KENLM_DIR}/util/spaces.cc
    ${KENLM_DIR}/util/string_piece.cc
    ${KENLM_DIR}/util/usage.cc
    ${KENLM_DIR}/util/double-conversion/bignum-dtoa.cc
    ${KENLM_DIR}/util/double-conversion/bignum.cc
    ${KENLM_DIR}/util/double-conversion/cached-powers.cc
    ${KENLM_DIR}/util/double-conversion/double-to-string.cc
    ${KENLM_DIR}/util/double-conversion/fast-dtoa.cc
    ${KENLM_DIR}/util/double-conversion/fixed-dtoa.cc
    ${KENLM_DIR}/util/double-conversion/string-to-double.cc
    ${KENLM_DIR}/util/double-conversion/strtod.cc
)

add_library(kenlm STATIC ${KENLM_LM_SOURCES} ${KENLM_UTIL_SOURCES})
target_include_directories(kenlm PUBLIC ${KENLM_DIR} ${KENLM_DIR}/util)
target_compile_definitions(kenlm PUBLIC -DKENLM_MAX_ORDER=${KENLM_MAX_ORDER})
target_compile_options(kenlm PRIVATE -fexceptions -frtti -w)

add_library(uykenlmjni SHARED kenlm_jni.cpp)
target_include_directories(uykenlmjni PRIVATE ${KENLM_DIR})
target_compile_options(uykenlmjni PRIVATE -fexceptions -frtti)

find_library(log-lib log)
target_link_libraries(uykenlmjni kenlm ${log-lib} z)