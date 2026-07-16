LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := navis_calculator_client
LOCAL_SRC_FILES := client_jni.cpp
LOCAL_CPPFLAGS := -std=c++17 -Wall -Wextra -Werror
LOCAL_LDLIBS := -lbinder_ndk -ldl -llog
include $(BUILD_SHARED_LIBRARY)
