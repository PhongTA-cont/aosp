#include "CalculatorService.h"
#include "android/binder_auto_utils.h"
#include "android/binder_status.h"

namespace aidl::navis::calculator
{
    ndk::ScopedAStatus CalculatorService::init()
    {
        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus CalculatorService::add(double in_x, double in_y, double* _aidl_return)
    {
        *_aidl_return = in_x + in_y;
        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus CalculatorService::sub(double in_x, double in_y, double* _aidl_return)
    {
        *_aidl_return = in_x - in_y;
        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus CalculatorService::mul(double in_x, double in_y, double* _aidl_return) 
    {
        *_aidl_return = in_x * in_y;
        return ndk::ScopedAStatus::ok();
    }

    ndk::ScopedAStatus CalculatorService::div(double in_x, double in_y, double* _aidl_return) 
    {
        if (in_y != 0)
        {
            *_aidl_return = in_x / in_y;
            return ndk::ScopedAStatus::ok();
        }else
        {
            *_aidl_return = 0;
            binder_exception_t e = EX_ILLEGAL_ARGUMENT;
            return ndk::ScopedAStatus::fromExceptionCodeWithMessage(e,"Devide by ZERO");
        }
    }
}