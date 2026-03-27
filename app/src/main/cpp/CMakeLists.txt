cmake_minimum_required(VERSION 3.22.1)
project(androidshine)

# libopus — vendor the source or use a prebuilt
# For a real build, place opus source in third_party/opus/
# and uncomment: add_subdirectory(third_party/opus)
# For now we declare the JNI library without opus dependency
# so the project compiles; add opus later.

add_library(androidshine SHARED
    opus_encoder.cpp
    uinput_helper.cpp
    crypto_utils.cpp
)

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(androidshine
    ${log-lib}
    ${android-lib}
)
