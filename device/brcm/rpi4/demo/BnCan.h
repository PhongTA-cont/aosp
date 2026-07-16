/*
 * This file is auto-generated.  DO NOT MODIFY.
 * Using: out/host/linux-x86/bin/aidl --lang=ndk -Weverything -Wno-missing-permission-annotation -t --min_sdk_version current --ninja -d out/soong/.intermediates/device/brcm/rpi4/demo/navis.can-ndk-source/gen/staging/navis/can/ICan.cpp.d -h out/soong/.intermediates/device/brcm/rpi4/demo/navis.can-ndk-source/gen/include/staging -o out/soong/.intermediates/device/brcm/rpi4/demo/navis.can-ndk-source/gen/staging -Ndevice/brcm/rpi4/demo/aidl device/brcm/rpi4/demo/aidl/navis/can/ICan.aidl
 *
 * DO NOT CHECK THIS FILE INTO A CODE TREE (e.g. git, etc..).
 * ALWAYS GENERATE THIS FILE FROM UPDATED AIDL COMPILER
 * AS A BUILD INTERMEDIATE ONLY. THIS IS NOT SOURCE CODE.
 */
#pragma once

#include "aidl/navis/can/ICan.h"

#include <android/binder_ibinder.h>
#include <cassert>

#ifndef __BIONIC__
#ifndef __assert2
#define __assert2(a,b,c,d) ((void)0)
#endif
#endif

namespace aidl {
namespace navis {
namespace can {
class BnCan : public ::ndk::BnCInterface<ICan> {
public:
  BnCan();
  virtual ~BnCan();
protected:
  ::ndk::SpAIBinder createBinder() override;
private:
};
class ICanDelegator : public BnCan {
public:
  explicit ICanDelegator(const std::shared_ptr<ICan> &impl) : _impl(impl) {
  }

  ::ndk::ScopedAStatus canOpen(const std::string& in_ifName, int32_t in_bitrate, bool* _aidl_return) override {
    return _impl->canOpen(in_ifName, in_bitrate, _aidl_return);
  }
  ::ndk::ScopedAStatus canClose() override {
    return _impl->canClose();
  }
  ::ndk::ScopedAStatus canWrite(int32_t in_canId, const std::vector<uint8_t>& in_data, bool in_extended, bool* _aidl_return) override {
    return _impl->canWrite(in_canId, in_data, in_extended, _aidl_return);
  }
  ::ndk::ScopedAStatus canRead(std::vector<uint8_t>* out_data, int32_t* _aidl_return) override {
    return _impl->canRead(out_data, _aidl_return);
  }
protected:
private:
  std::shared_ptr<ICan> _impl;
};

}  // namespace can
}  // namespace navis
}  // namespace aidl
