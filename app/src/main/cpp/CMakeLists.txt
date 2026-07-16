cmake_minimum_required(VERSION 3.22.1)

project(navis_can_binder)

add_library(navis_can_binder SHARED native_service_manager.cpp)

find_library(log-lib log)
find_library(dl-lib dl)

target_link_libraries(
        navis_can_binder
        binder_ndk
        ${log-lib}
        ${dl-lib}
)
