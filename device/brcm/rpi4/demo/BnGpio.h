/*
 * This file is auto-generated.  DO NOT MODIFY.
 * Using: out/host/linux-x86/bin/aidl --lang=ndk -Weverything -Wno-missing-permission-annotation -t --min_sdk_version current --ninja -d out/soong/.intermediates/device/brcm/rpi4/demo/navis.gpio-ndk-source/gen/staging/navis/gpio/IGpio.cpp.d -h out/soong/.intermediates/device/brcm/rpi4/demo/navis.gpio-ndk-source/gen/include/staging -o out/soong/.intermediates/device/brcm/rpi4/demo/navis.gpio-ndk-source/gen/staging -Ndevice/brcm/rpi4/demo/aidl device/brcm/rpi4/demo/aidl/navis/gpio/IGpio.aidl
 *
 * DO NOT CHECK THIS FILE INTO A CODE TREE (e.g. git, etc..).
 * ALWAYS GENERATE THIS FILE FROM UPDATED AIDL COMPILER
 * AS A BUILD INTERMEDIATE ONLY. THIS IS NOT SOURCE CODE.
 */
#pragma once

#include "aidl/navis/gpio/IGpio.h"

#include <android/binder_ibinder.h>
#include <cassert>

#ifndef __BIONIC__
#ifndef __assert2
#define __assert2(a,b,c,d) ((void)0)
#endif
#endif

namespace aidl {
namespace navis {
namespace gpio {
class BnGpio : public ::ndk::BnCInterface<IGpio> {
public:
  BnGpio();
  virtual ~BnGpio();
protected:
  ::ndk::SpAIBinder createBinder() override;
private:
};
class IGpioDelegator : public BnGpio {
public:
  explicit IGpioDelegator(const std::shared_ptr<IGpio> &impl) : _impl(impl) {
  }

  ::ndk::ScopedAStatus gpioOpen(int32_t in_gpioID) override {
    return _impl->gpioOpen(in_gpioID);
  }
  ::ndk::ScopedAStatus gpioRead(int32_t* _aidl_return) override {
    return _impl->gpioRead(_aidl_return);
  }
  ::ndk::ScopedAStatus gpioWriteLow() override {
    return _impl->gpioWriteLow();
  }
  ::ndk::ScopedAStatus gpioWriteHigh() override {
    return _impl->gpioWriteHigh();
  }
  ::ndk::ScopedAStatus gpioClose() override {
    return _impl->gpioClose();
  }
protected:
private:
  std::shared_ptr<IGpio> _impl;
};

}  // namespace gpio
}  // namespace navis
}  // namespace aidl
