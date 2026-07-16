/*
 * This file is auto-generated.  DO NOT MODIFY.
 * Using: out/host/linux-x86/bin/aidl --lang=ndk -Weverything -Wno-missing-permission-annotation -t --min_sdk_version current --ninja -d out/soong/.intermediates/device/brcm/rpi4/demo/navis.calculator-ndk-source/gen/staging/navis/calculator/ICalculator.cpp.d -h out/soong/.intermediates/device/brcm/rpi4/demo/navis.calculator-ndk-source/gen/include/staging -o out/soong/.intermediates/device/brcm/rpi4/demo/navis.calculator-ndk-source/gen/staging -Ndevice/brcm/rpi4/demo/aidl device/brcm/rpi4/demo/aidl/navis/calculator/ICalculator.aidl
 *
 * DO NOT CHECK THIS FILE INTO A CODE TREE (e.g. git, etc..).
 * ALWAYS GENERATE THIS FILE FROM UPDATED AIDL COMPILER
 * AS A BUILD INTERMEDIATE ONLY. THIS IS NOT SOURCE CODE.
 */
#pragma once

#include "aidl/navis/calculator/ICalculator.h"

#include <android/binder_ibinder.h>
#include <cassert>

#ifndef __BIONIC__
#ifndef __assert2
#define __assert2(a,b,c,d) ((void)0)
#endif
#endif

namespace aidl {
namespace navis {
namespace calculator {
class BnCalculator : public ::ndk::BnCInterface<ICalculator> {
public:
  BnCalculator();
  virtual ~BnCalculator();
protected:
  ::ndk::SpAIBinder createBinder() override;
private:
};
class ICalculatorDelegator : public BnCalculator {
public:
  explicit ICalculatorDelegator(const std::shared_ptr<ICalculator> &impl) : _impl(impl) {
  }

  ::ndk::ScopedAStatus init() override {
    return _impl->init();
  }
  ::ndk::ScopedAStatus add(double in_x, double in_y, double* _aidl_return) override {
    return _impl->add(in_x, in_y, _aidl_return);
  }
  ::ndk::ScopedAStatus sub(double in_x, double in_y, double* _aidl_return) override {
    return _impl->sub(in_x, in_y, _aidl_return);
  }
  ::ndk::ScopedAStatus mul(double in_x, double in_y, double* _aidl_return) override {
    return _impl->mul(in_x, in_y, _aidl_return);
  }
  ::ndk::ScopedAStatus div(double in_x, double in_y, double* _aidl_return) override {
    return _impl->div(in_x, in_y, _aidl_return);
  }
protected:
private:
  std::shared_ptr<ICalculator> _impl;
};

}  // namespace calculator
}  // namespace navis
}  // namespace aidl
