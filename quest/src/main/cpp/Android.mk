LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := stormlighthands
LOCAL_SRC_FILES := hands.cpp
# Only OpenXR's headers, unpacked by the unpackOpenxr task: Meta's SDK brings the library and the session.
LOCAL_C_INCLUDES := $(LOCAL_PATH)/../../../build/openxr/prefab/modules/headers/include
LOCAL_CPPFLAGS := -std=c++17 -Wall
LOCAL_CFLAGS := -O2
LOCAL_LDLIBS := -llog
include $(BUILD_SHARED_LIBRARY)
