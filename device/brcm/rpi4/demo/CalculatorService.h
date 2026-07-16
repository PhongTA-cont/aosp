#include <android/binder_manager.h>
#include <android/binder_process.h>
#include <android/binder_auto_utils.h>
#include <android/binder_libbinder.h>
#include "BnCalculator.h"

namespace aidl::navis::calculator
{
    class CalculatorService : public BnCalculator
    {
        ndk::ScopedAStatus init() override;
        ndk::ScopedAStatus add(double in_x, double in_y, double* _aidl_return) override;
        ndk::ScopedAStatus sub(double in_x, double in_y, double* _aidl_return) override;
        ndk::ScopedAStatus mul(double in_x, double in_y, double* _aidl_return) override;
        ndk::ScopedAStatus div(double in_x, double in_y, double* _aidl_return) override;
    };
}