/*
 * This file is auto-generated.  DO NOT MODIFY.
 * Using: out/host/linux-x86/bin/aidl --lang=ndk -Weverything -Wno-missing-permission-annotation -t --min_sdk_version current --ninja -d out/soong/.intermediates/device/brcm/rpi4/demo/navis.gpio-ndk-source/gen/staging/navis/gpio/IGpioService.cpp.d -h out/soong/.intermediates/device/brcm/rpi4/demo/navis.gpio-ndk-source/gen/include/staging -o out/soong/.intermediates/device/brcm/rpi4/demo/navis.gpio-ndk-source/gen/staging -Ndevice/brcm/rpi4/demo/aidl device/brcm/rpi4/demo/aidl/navis/gpio/IGpioService.aidl
 *
 * DO NOT CHECK THIS FILE INTO A CODE TREE (e.g. git, etc..).
 * ALWAYS GENERATE THIS FILE FROM UPDATED AIDL COMPILER
 * AS A BUILD INTERMEDIATE ONLY. THIS IS NOT SOURCE CODE.
 */
#pragma once

#include "aidl/navis/gpio/IGpioService.h"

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
class BnGpioService : public ::ndk::BnCInterface<IGpioService> {
public:
  BnGpioService();
  virtual ~BnGpioService();
protected:
  ::ndk::SpAIBinder createBinder() override;
private:
};
class IGpioServiceDelegator : public BnGpioService {
public:
  explicit IGpioServiceDelegator(const std::shared_ptr<IGpioService> &impl) : _impl(impl) {
  }

  ::ndk::ScopedAStatus gpioRead(int32_t in_gpioID, int32_t* _aidl_return) override {
    return _impl->gpioRead(in_gpioID, _aidl_return);
  }
  ::ndk::ScopedAStatus gpioWriteHigh(int32_t in_gpioID) override {
    return _impl->gpioWriteHigh(in_gpioID);
  }
  ::ndk::ScopedAStatus gpioWriteLow(int32_t in_gpioID) override {
    return _impl->gpioWriteLow(in_gpioID);
  }
protected:
private:
  std::shared_ptr<IGpioService> _impl;
};

}  // namespace gpio
}  // namespace navis
}  // namespace aidl
